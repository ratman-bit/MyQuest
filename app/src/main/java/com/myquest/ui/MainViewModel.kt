package com.myquest.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myquest.BuildConfig
import com.myquest.app.ServiceLocator
import com.myquest.data.SerialMatcher
import com.myquest.data.SettingsStore
import com.myquest.data.adb.AdbSession
import com.myquest.data.adb.AdbPairingInstructions
import com.myquest.data.adb.ResolvedAdbPairing
import com.myquest.data.adb.WirelessAdb
import com.myquest.data.adb.resolveWirelessPairing
import com.myquest.data.db.PairedHeadset
import com.myquest.data.remote.HeadsetDiagnostics
import com.myquest.data.remote.HeadsetRemote
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.client.ConnectionState
import com.myquest.protocol.client.ProtocolGeneration
import com.myquest.protocol.client.QuestAuthenticationException
import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.client.QuestDisconnectedException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.command.RequestError
import com.myquest.protocol.command.WifiAuth
import com.myquest.protocol.profile.QuestModel
import com.myquest.protocol.proto.DevicePinStatusResponse
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.proto.WifiConnectionRequest
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.protocol.proto.WifiStatusResponse
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupMode
import com.myquest.protocol.setup.SetupOptions
import com.myquest.protocol.setup.StepStatus
import com.myquest.util.Hex
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface Screen {
    data object Home : Screen
    data object Scan : Screen
    data class Device(val address: String, val name: String?) : Screen
    data class Setup(val address: String, val name: String?, val mode: SetupMode) : Screen
    data class Credentials(val address: String, val name: String?) : Screen
    data class Wifi(val address: String, val name: String?) : Screen
    data class Remote(val address: String, val name: String?) : Screen
    data object Settings : Screen
}

data class DeviceControls(
    val developerMode: Boolean? = null,
    val adbEnabled: Boolean? = null,
    val mtpEnabled: Boolean? = null,
    val otaEnabled: Boolean? = null,
    val crashReportsEnabled: Boolean? = null,
) {
    val developerAccess: Boolean
        get() = listOfNotNull(developerMode, adbEnabled).let { it.isNotEmpty() && it.all { on -> on } }
}

private data class RemoteEndpoint(val address: String, val host: String, val port: Int)

data class Notice(
    val title: String,
    val text: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
)

private const val PAIRING_POLLS = 15
private const val PORT_SEARCH_TIMEOUT_MS = 45_000L
private const val FORCE_USB_TIMEOUT_MS = 90_000L
private const val REMOTE_CONNECT_TIMEOUT_MS = 120_000L
private const val MIN_PIN_LENGTH = 4
private const val WIRELESS_DEBUGGING_FAILED =
    "The headset did not start wireless debugging. It has to be connected to Wi-Fi."

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = ServiceLocator.controller(application)
    private val wirelessAdb = WirelessAdb(application)

    val connectionState = controller.connectionState
    val savedHeadsets = controller.repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scanOnlyQuests = controller.settings.scanOnlyQuests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val dynamicColor = controller.settings.dynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val linkBySerial = controller.settings.linkBySerial
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val touchpadSpeed = controller.settings.touchpadSpeed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsStore.DEFAULT_SPEED)
    val motionSpeed = controller.settings.motionSpeed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsStore.DEFAULT_SPEED)

    var backStack by mutableStateOf<List<Screen>>(listOf(Screen.Home))
        private set
    val currentScreen: Screen get() = backStack.last()

    var scanResults by mutableStateOf<List<DiscoveredHeadset>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var scanProblem by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var connectingAddress by mutableStateOf<String?>(null)
        private set
    var connectStage by mutableStateOf<String?>(null)
        private set
    var snackbar by mutableStateOf<String?>(null)
    var notice by mutableStateOf<Notice?>(null)

    var model by mutableStateOf(QuestModel.Unknown)
        private set
    var firmwareLabel by mutableStateOf<String?>(null)
        private set
    var firmwareBuild by mutableStateOf<String?>(null)
        private set
    var deviceStatus by mutableStateOf<DeviceStatusResponse?>(null)
        private set
    var controls by mutableStateOf(DeviceControls())
        private set
    var modernFirmware by mutableStateOf(false)
        private set
    var headsetPaired by mutableStateOf(false)
        private set

    var adbPairing by mutableStateOf<AdbPairingInstructions?>(null)
        private set
    var adbPairingBusy by mutableStateOf(false)
        private set
    var adbPortSearching by mutableStateOf(false)
        private set
    var adbPortNote by mutableStateOf<String?>(null)
        private set
    var forceUsbBusy by mutableStateOf(false)
        private set
    var forceUsbMessage by mutableStateOf<String?>(null)
        private set

    var remote by mutableStateOf<HeadsetRemote?>(null)
        private set
    var remoteBusy by mutableStateOf(false)
        private set
    var remoteStage by mutableStateOf<String?>(null)
        private set
    var remoteProblem by mutableStateOf<String?>(null)
        private set

    var setupEvents by mutableStateOf<List<SetupEvent>>(emptyList())
        private set
    var setupRunning by mutableStateOf(false)
        private set
    var setupFinished by mutableStateOf<Boolean?>(null)
        private set
    var setupSummary by mutableStateOf<String?>(null)
        private set
    var signingIn by mutableStateOf(false)
        private set

    var connectedAddress by mutableStateOf<String?>(null)
        private set
    var wifiStatus by mutableStateOf<WifiStatusResponse?>(null)
        private set
    var wifiNetworks by mutableStateOf<List<WifiNetworkMessage>>(emptyList())
        private set
    var wifiBusy by mutableStateOf(false)
        private set
    var wifiConnecting by mutableStateOf<String?>(null)
        private set
    var wifiMessage by mutableStateOf<String?>(null)
        private set
    var devicePinStatus by mutableStateOf<DevicePinStatusResponse?>(null)
        private set

    val bluetoothEnabled: Boolean get() = controller.bluetoothEnabled

    private var scanJob: Job? = null
    private var setupJob: Job? = null
    private var refreshJob: Job? = null
    private var lastSetupOptions: SetupOptions? = null
    private var updateBlockRequested = false
    private var remoteJob: Job? = null
    private var remoteEndpoint: RemoteEndpoint? = null
    private var lastAdbConnectPort: Pair<String, Int>? = null

    init {
        viewModelScope.launch {
            var wasDown = false
            connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Reconnecting, is ConnectionState.Lost -> wasDown = true
                    is ConnectionState.Connected -> if (wasDown) {
                        wasDown = false
                        refreshControls()
                    }
                    else -> wasDown = false
                }
            }
        }
    }

    fun navigate(screen: Screen) {
        backStack = backStack + screen
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        val leaving = backStack.last()
        backStack = backStack.dropLast(1)
        when (leaving) {
            is Screen.Device -> disconnect()
            is Screen.Setup -> clearSetup()
            is Screen.Remote -> stopRemote()
            Screen.Scan -> stopScan()
            else -> Unit
        }
        return true
    }

    fun closeHeadset() {
        disconnect()
        backStack = listOf(Screen.Home)
    }

    fun dismissSnackbar() {
        snackbar = null
    }

    fun dismissNotice() {
        notice = null
    }

    fun startScan() {
        if (scanning) return
        if (!controller.bluetoothEnabled) {
            scanProblem = "Bluetooth is off. Turn it on to find your headset."
            return
        }
        scanProblem = null
        scanResults = emptyList()
        scanning = true
        scanJob = viewModelScope.launch {
            try {
                val onlyQuests = scanOnlyQuests.value
                val seen = linkedMapOf<String, DiscoveredHeadset>()
                controller.scan(onlyQuests).collect { headset ->
                    val previous = seen[headset.address]
                    seen[headset.address] = headset.copy(
                        serial = headset.serial ?: previous?.serial,
                        name = headset.name ?: previous?.name,
                    )
                    scanResults = seen.values.sortedWith(DiscoveredHeadset.stableOrder)
                }
                scanning = false
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                scanProblem = "Could not scan for headsets. Check that Bluetooth is on and allowed for MyQuest."
                scanning = false
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scanning = false
    }

    fun connect(address: String, name: String?, serial: String? = null) =
        launchConnect(address, name) { openHeadset(address, name, null, null, serial) }

    fun connectSaved(headset: PairedHeadset) {
        if (!controller.bluetoothEnabled) {
            snackbar = "Bluetooth is off. Turn it on to connect."
            return
        }
        val label = headset.name ?: "the headset"
        launchConnect(headset.address, headset.name) {
            connectStage = "Looking for $label…"
            val found = try {
                controller.locate(headset)
            } catch (error: SecurityException) {
                snackbar = "MyQuest needs the Bluetooth permission to find your headset."
                navigate(Screen.Scan)
                return@launchConnect
            }
            if (found == null) {
                notice = Notice(
                    "Headset not found",
                    "Could not find $label nearby. Wake it up (put it on or press the power button), keep it within a few metres and try again.",
                )
                return@launchConnect
            }
            openHeadset(found.address, headset.name ?: found.name, null, null, found.serial ?: headset.serial)
        }
    }

    fun isSaved(headset: DiscoveredHeadset, saved: List<PairedHeadset>): Boolean =
        saved.any { it.address == headset.address || SerialMatcher.matches(it.serial, headset.serial) }

    fun connectWithCredentials(address: String, name: String?, deviceKeyHex: String, pin: String) {
        val trimmedKey = deviceKeyHex.trim()
        val key = if (trimmedKey.isBlank()) {
            null
        } else {
            val decoded = Hex.decodeOrNull(trimmedKey)
            if (decoded == null || decoded.size != 32) {
                snackbar = "The device key has to be 64 hex characters"
                return
            }
            decoded
        }
        val devicePin = pin.trim().ifBlank { null }
        launchConnect(address, name) {
            controller.repository.saveCredentials(address, name, model, key, devicePin)
            openHeadset(address, name, key, devicePin, null)
        }
    }

    private fun launchConnect(address: String, name: String?, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        connectingAddress = address
        stopScan()
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                reportConnectFailure(address, name, error)
            } finally {
                busy = false
                connectingAddress = null
                connectStage = null
            }
        }
    }

    private suspend fun openHeadset(address: String, name: String?, deviceKey: ByteArray?, pin: String?, serial: String?) {
        connectStage = "Connecting…"
        controller.connect(address, name, deviceKey, pin, serial)
        connectedAddress = address
        model = controller.profile?.model ?: QuestModel.Unknown
        firmwareLabel = controller.profile?.version?.label
        firmwareBuild = controller.profile?.version?.incremental
        deviceStatus = controller.deviceStatus
        resetHeadsetState()
        modernFirmware = controller.client?.generation == ProtocolGeneration.Modern
        headsetPaired = controller.client?.authenticated == true
        refreshControls()
        navigate(Screen.Device(address, name))
    }

    private fun reportConnectFailure(address: String, name: String?, error: Throwable) {
        val onKeysScreen = currentScreen is Screen.Credentials
        val openKeys: (() -> Unit)? = if (onKeysScreen) null else ({ navigate(Screen.Credentials(address, name)) })
        val keysLabel = if (onKeysScreen) null else "Open keys"
        val rejected = error is QuestRequestException && error.errorCode == RequestError.AUTHENTICATION_FAILURE
        when {
            error is QuestAuthenticationException && error.lockedOnHeadset -> notice = Notice(
                "Headset is locked",
                "Put the headset on and unlock it with its PIN or pattern, then connect again. This firmware does not accept the PIN from a phone.",
            )
            error is QuestAuthenticationException && error.pinRejected -> notice = Notice(
                "Headset is locked",
                "This headset is locked with a PIN. Save the PIN under Keys & PIN, then connect again.",
                keysLabel,
                openKeys,
            )
            error is QuestAuthenticationException || rejected -> notice = Notice(
                "Paired with another device",
                "This headset was set up with another phone or app, so it does not accept this one. " +
                    "Factory reset it (power it off, hold Power and Volume down, then pick Factory reset) and scan again. " +
                    "If you have its device key, enter it under Keys & PIN instead.",
                keysLabel,
                openKeys,
            )
            else -> snackbar = error.message ?: "Could not connect to the headset"
        }
    }

    suspend fun storedHeadset(address: String): PairedHeadset? = controller.repository.find(address)

    fun generateDeviceKeyHex(): String = Hex.encode(controller.repository.generateDeviceKey())

    fun saveCredentials(address: String, name: String?, deviceKeyHex: String, pin: String) {
        val trimmedKey = deviceKeyHex.trim()
        val key = if (trimmedKey.isBlank()) null else Hex.decodeOrNull(trimmedKey)
        if (trimmedKey.isNotBlank() && (key == null || key.size != 32)) {
            snackbar = "The device key has to be 64 hex characters"
            return
        }
        viewModelScope.launch {
            controller.repository.saveCredentials(address, name, model, key, pin.trim().ifBlank { null })
            snackbar = "Saved"
        }
    }

    fun reconnect() {
        viewModelScope.launch {
            try {
                controller.reconnect()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                snackbar = error.message ?: "Could not reconnect"
            }
        }
    }

    fun refreshControls() {
        val client = controller.client ?: return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            headsetPaired = client.authenticated
            controls = DeviceControls(
                developerMode = read { client.developerMode() },
                adbEnabled = if (modernFirmware) null else read { client.adbEnabled() },
                mtpEnabled = read { client.mtpEnabled() },
                otaEnabled = read { client.otaUpdatesEnabled() },
                crashReportsEnabled = read { client.crashReportsEnabled() },
            )
            wifiStatus = read { client.wifiStatus() } ?: wifiStatus
            devicePinStatus = read { client.devicePinStatus() } ?: devicePinStatus
            deviceStatus = controller.refreshStatus() ?: deviceStatus
        }
    }

    private suspend fun <T> read(block: suspend () -> T): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }

    private suspend fun ignoringUnsupported(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: QuestRequestException) {
            if (error.errorCode != RequestError.UNSUPPORTED_METHOD) throw error
        }
    }

    private fun withClient(block: suspend (QuestClient) -> Unit) {
        val client = controller.client ?: return
        viewModelScope.launch {
            try {
                block(client)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                snackbar = error.message ?: "That did not work"
            }
        }
    }

    fun setDeveloperAccess(enabled: Boolean) = withClient { client ->
        try {
            if (enabled) {
                client.setDeveloperMode(true)
                ignoringUnsupported { client.setAdbEnabled(true) }
            } else {
                ignoringUnsupported { client.setAdbEnabled(false) }
                client.setDeveloperMode(false)
            }
        } finally {
            controls = controls.copy(
                developerMode = read { client.developerMode() },
                adbEnabled = read { client.adbEnabled() },
            )
        }
    }

    fun setMtp(enabled: Boolean) = withClient {
        it.setMtpEnabled(enabled)
        controls = controls.copy(mtpEnabled = read { it.mtpEnabled() } ?: enabled)
    }

    fun setCrashReports(enabled: Boolean) = withClient {
        it.setCrashReportsEnabled(enabled)
        controls = controls.copy(crashReportsEnabled = read { it.crashReportsEnabled() } ?: enabled)
    }

    fun setHeadsetUpdatesBlocked(blocked: Boolean) {
        val client = controller.client ?: return
        if (modernFirmware) return
        updateBlockRequested = blocked
        viewModelScope.launch {
            if (!applyUpdateSwitch(client, enabled = !blocked)) {
                snackbar = "The headset did not confirm the system update setting"
            }
        }
    }

    private suspend fun applyUpdateSwitch(client: QuestClient, enabled: Boolean): Boolean {
        read { client.setOtaUpdatesEnabled(enabled) }
        val actual = read { client.otaUpdatesEnabled() }
        controls = controls.copy(otaEnabled = actual)
        return actual == enabled
    }

    private fun rememberConnectPort(port: Int?) {
        val address = connectedAddress ?: return
        if (port != null && port > 0) {
            lastAdbConnectPort = address to port
        }
    }

    private suspend fun startWirelessPairing(client: QuestClient): ResolvedAdbPairing? {
        if (!modernFirmware && controls.adbEnabled != true) {
            read { client.setAdbEnabled(true) }
        }
        val cachedPort = lastAdbConnectPort?.takeIf { it.first == connectedAddress }?.second
        val resolved = resolveWirelessPairing(
            readDetails = { read { client.wirelessPairingDetails() } },
            startPairing = { client.startWirelessPairing() },
            cachedConnectPort = cachedPort,
            pairingPolls = PAIRING_POLLS,
        )
        rememberConnectPort(resolved?.info?.connectPort)
        return resolved
    }

    fun loadAdbPairing() {
        val client = controller.client ?: return
        if (adbPairingBusy) return
        adbPairingBusy = true
        adbPairing = null
        adbPortNote = null
        viewModelScope.launch {
            try {
                val resolved = startWirelessPairing(client)
                val instructions = resolved?.let { AdbPairingInstructions.from(it.info) }
                if (resolved == null || instructions == null) {
                    snackbar = WIRELESS_DEBUGGING_FAILED
                    return@launch
                }
                adbPairing = instructions
                if (instructions.connectCommand == null) {
                    adbPortSearching = true
                    val port = withTimeoutOrNull(PORT_SEARCH_TIMEOUT_MS) {
                        wirelessAdb.findConnectPort(
                            instructions.host,
                            instructions.pairingPort,
                            preferredPort = resolved.fallbackConnectPort,
                        )
                    }
                    if (adbPairing === instructions) {
                        if (port != null) {
                            rememberConnectPort(port)
                            adbPairing = instructions.withConnectPort(port)
                        } else {
                            adbPortNote = "Could not find the connect port. This phone has to be on the same Wi-Fi network as the headset."
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                snackbar = error.message ?: WIRELESS_DEBUGGING_FAILED
            } finally {
                adbPairingBusy = false
                adbPortSearching = false
            }
        }
    }

    fun forceUsbAdb() {
        val client = controller.client ?: return
        if (forceUsbBusy) return
        forceUsbBusy = true
        forceUsbMessage = "Starting wireless debugging on the headset"
        viewModelScope.launch {
            try {
                val resolved = startWirelessPairing(client)
                val info = resolved?.info
                val host = info?.host
                val port = info?.pairingPort
                val code = info?.pairingCode
                if (resolved == null || info == null || host == null || port == null || code == null) {
                    forceUsbMessage = WIRELESS_DEBUGGING_FAILED
                    return@launch
                }
                val enabled = withTimeoutOrNull(FORCE_USB_TIMEOUT_MS) {
                    wirelessAdb.enableUsbDebugging(
                        host = host,
                        pairingPort = port,
                        pairingCode = code,
                        knownConnectPort = resolved.preferredConnectPort,
                        refreshConnectPort = { read { client.wirelessPairingDetails() }?.connectPort?.takeIf { it > 0 } },
                        onConnectedPort = { rememberConnectPort(it) },
                    ) { forceUsbMessage = it }
                }
                forceUsbMessage = when (enabled) {
                    true -> "USB debugging is on. Plug the headset into a computer."
                    false -> "The headset did not keep the setting. Try again."
                    null -> "That took too long. Check that this phone and the headset are on the same Wi-Fi network."
                }
                refreshControls()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                forceUsbMessage = error.message ?: "Could not turn on USB debugging"
            } finally {
                forceUsbBusy = false
            }
        }
    }

    fun startRemote() {
        if (remote?.isOpen == true || remoteBusy) return
        remoteBusy = true
        remoteProblem = null
        remoteStage = "Connecting to the headset"
        remoteJob = viewModelScope.launch {
            var session: AdbSession? = null
            try {
                session = withTimeoutOrNull(REMOTE_CONNECT_TIMEOUT_MS) { openRemoteSession() }
                    ?: throw IOException("That took too long. Check that this phone and the headset are on the same Wi-Fi network.")
                remoteStage = "Creating the virtual controller"
                if (BuildConfig.DEBUG) {
                    getApplication<Application>().getExternalFilesDir(null)?.let { files ->
                        HeadsetDiagnostics(File(files, "remote-logs")).start(session, viewModelScope)
                    }
                }
                val started = HeadsetRemote.start(session, viewModelScope)
                connectedAddress?.let { remoteEndpoint = RemoteEndpoint(it, session.host, session.port) }
                started.onClosed = { onRemoteClosed(started) }
                remote = started
                if (!started.isOpen) onRemoteClosed(started)
            } catch (error: CancellationException) {
                session?.close()
                throw error
            } catch (error: Throwable) {
                session?.close()
                remoteProblem = error.message ?: "Could not start the remote"
            } finally {
                remoteBusy = false
                remoteStage = null
            }
        }
    }

    private suspend fun openRemoteSession(): AdbSession {
        val address = connectedAddress
        remoteEndpoint?.takeIf { it.address == address }?.let { endpoint ->
            remoteStage = "Reconnecting to the headset"
            wirelessAdb.reconnect(endpoint.host, endpoint.port)?.let { return it }
            remoteEndpoint = null
        }
        val client = controller.client ?: throw IOException("Connect to the headset over Bluetooth first.")
        remoteStage = "Starting wireless debugging on the headset"
        val resolved = startWirelessPairing(client)
        val info = resolved?.info
        val host = info?.host
        val port = info?.pairingPort
        val code = info?.pairingCode
        if (resolved == null || info == null || host == null || port == null || code == null) throw IOException(WIRELESS_DEBUGGING_FAILED)
        return wirelessAdb.pairAndConnect(
            host = host,
            pairingPort = port,
            pairingCode = code,
            knownConnectPort = resolved.preferredConnectPort,
            refreshConnectPort = { read { client.wirelessPairingDetails() }?.connectPort?.takeIf { it > 0 } },
        ) { remoteStage = it }.also { rememberConnectPort(it.port) }
    }

    private fun onRemoteClosed(closed: HeadsetRemote) {
        if (remote !== closed) return
        remote = null
        remoteProblem = "The remote lost its connection to the headset. The headset may have gone to sleep or left the Wi-Fi network."
    }

    fun stopRemote() {
        remoteJob?.cancel()
        remoteJob = null
        remote?.close()
        remote = null
        remoteBusy = false
        remoteStage = null
        remoteProblem = null
    }

    fun setTouchpadSpeed(value: Float) {
        viewModelScope.launch { controller.settings.setTouchpadSpeed(value) }
    }

    fun setMotionSpeed(value: Float) {
        viewModelScope.launch { controller.settings.setMotionSpeed(value) }
    }

    fun factoryReset() {
        val client = controller.client ?: return
        viewModelScope.launch {
            val pin = connectedAddress?.let { controller.repository.devicePinFor(it) }
            val started = try {
                client.wipeData(pin)
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: QuestDisconnectedException) {
                true
            } catch (error: Throwable) {
                snackbar = error.message ?: "Could not start the factory reset"
                false
            }
            if (!started) return@launch
            closeHeadset()
            notice = Notice(
                "Factory reset started",
                "The headset is erasing itself and will restart into its welcome screen. Scan for it again when it is ready.",
            )
        }
    }

    fun restartHeadset() {
        val client = controller.client ?: return
        viewModelScope.launch {
            val started = try {
                client.rebootDevice()
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: QuestDisconnectedException) {
                true
            } catch (error: Throwable) {
                snackbar = error.message ?: "Could not restart the headset"
                false
            }
            if (!started) return@launch
            closeHeadset()
            notice = Notice("Headset is restarting", "Connect to it again from the list when it is back.")
        }
    }

    fun runSetup(options: SetupOptions) {
        if (setupRunning) return
        setupEvents = emptyList()
        setupFinished = null
        setupSummary = null
        lastSetupOptions = options
        setupRunning = true
        setupJob = viewModelScope.launch {
            val self = coroutineContext.job
            try {
                var restarting = false
                controller.runSetup(options).collect { event ->
                    setupEvents = setupEvents + event
                    headsetPaired = controller.client?.authenticated == true
                    if (event is SetupEvent.Completed) {
                        setupSummary = event.summary
                        setupFinished = event.success
                        restarting = event.success && event.headsetRestarting
                    }
                }
                if (restarting) {
                    closeHeadset()
                    notice = Notice(
                        "Setup finished",
                        "The headset restarts in about 10 seconds and opens at its home screen, with no welcome screens to click through. " +
                            "Connect to it again from the list when you want to change something.",
                    )
                } else {
                    refreshControls()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                snackbar = error.message ?: "Setup failed"
                setupFinished = false
            } finally {
                if (setupJob === self) {
                    setupJob = null
                    setupRunning = false
                }
            }
        }
    }

    fun stopSetup() {
        val job = setupJob ?: return
        setupJob = null
        job.cancel()
        if (!setupRunning) return
        setupRunning = false
        setupFinished = false
        setupSummary = "Setup was stopped. You can start it again at any time."
        val finished = setupEvents.filterIsInstance<SetupEvent.StepFinished>().map { it.id }.toSet()
        val open = setupEvents.filterIsInstance<SetupEvent.StepStarted>().lastOrNull { it.id !in finished }
        if (open != null) {
            setupEvents = setupEvents + SetupEvent.StepFinished(open.id, StepStatus.Skipped, "Stopped")
        }
    }

    private fun clearSetup() {
        stopSetup()
        setupEvents = emptyList()
        setupFinished = null
        setupSummary = null
    }

    fun signHeadsetIn() {
        val options = lastSetupOptions ?: return
        if (signingIn) return
        signingIn = true
        viewModelScope.launch {
            try {
                controller.signInOnce(options)
                snackbar = "Account sent to the headset"
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                snackbar = error.message ?: "Could not send the account"
            } finally {
                signingIn = false
            }
        }
    }

    suspend fun buildSetupOptions(
        address: String,
        mode: SetupMode,
        oculusToken: String?,
        oculusUserId: String?,
        metaToken: String?,
        metaUserId: String?,
        anonymousToken: String,
        anonymousUserId: String,
        blockSystemUpdate: Boolean,
        restartWhenDone: Boolean,
    ): SetupOptions = SetupOptions(
        mode = mode,
        deviceKey = controller.deviceKeyFor(address),
        oculusAccessToken = oculusToken?.trim()?.takeIf { it.isNotEmpty() },
        oculusUserId = oculusUserId?.trim()?.takeIf { it.isNotEmpty() },
        metaAccessToken = metaToken?.trim()?.takeIf { it.isNotEmpty() },
        metaUserId = metaUserId?.trim()?.takeIf { it.isNotEmpty() },
        anonymousToken = anonymousToken.trim().ifEmpty { SetupOptions.DEFAULT_ANONYMOUS_TOKEN },
        anonymousUserId = anonymousUserId.trim().ifEmpty { SetupOptions.DEFAULT_ANONYMOUS_USER_ID },
        blockSystemUpdate = blockSystemUpdate,
        restartWhenDone = restartWhenDone,
    )

    fun refreshWifi() {
        val client = controller.client ?: return
        wifiBusy = true
        viewModelScope.launch {
            try {
                wifiStatus = read { client.wifiStatus() } ?: wifiStatus
                deviceStatus = controller.refreshStatus() ?: deviceStatus
            } finally {
                wifiBusy = false
            }
        }
    }

    fun scanWifi() {
        val client = controller.client ?: return
        if (wifiBusy) return
        if (modernFirmware && !headsetPaired) {
            wifiMessage = "This headset only takes Wi-Fi from a paired phone. Run setup first; it pairs the headset."
            return
        }
        wifiBusy = true
        viewModelScope.launch {
            try {
                if (wifiStatus?.enabled == false) {
                    if (updateBlockRequested && controls.otaEnabled != false) {
                        applyUpdateSwitch(client, enabled = false)
                    }
                    client.wifiEnable()
                    wifiStatus = read { client.wifiStatus() } ?: wifiStatus
                }
                wifiNetworks = client.wifiScan().networks
                wifiMessage = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                wifiMessage = error.message ?: "The headset could not scan for networks"
            } finally {
                wifiBusy = false
            }
        }
    }

    fun connectWifi(network: WifiNetworkMessage, password: String?, blockUpdatesFirst: Boolean) {
        val client = controller.client ?: return
        val ssid = network.ssid ?: return
        if (wifiConnecting != null) return
        wifiConnecting = ssid
        wifiMessage = null
        viewModelScope.launch {
            try {
                val secret = password?.takeIf { it.isNotBlank() }
                val offered = network.capabilities
                if (blockUpdatesFirst && !modernFirmware && !applyUpdateSwitch(client, enabled = false)) {
                    wifiMessage = "Could not confirm that system updates are off, so the headset was not connected to Wi-Fi"
                    return@launch
                }
                if (WifiAuth.EAP in offered) {
                    wifiMessage = "$ssid is an enterprise network (username and password), which is not supported yet"
                    return@launch
                }
                val auth = when {
                    WifiAuth.WPA in offered -> WifiAuth.WPA
                    WifiAuth.WEP in offered -> WifiAuth.WEP
                    secret != null -> WifiAuth.WPA
                    else -> WifiAuth.NONE
                }
                try {
                    client.wifiConnect(WifiConnectionRequest(ssid = ssid, password = secret, authenticationType = auth))
                    wifiMessage = "Headset connected to $ssid"
                } catch (error: QuestRequestException) {
                    wifiMessage = if (error.errorCode == RequestError.WIFI_NO_INTERNET) {
                        "The headset joined $ssid but cannot reach Meta's servers"
                    } else {
                        error.message
                    }
                }
                wifiStatus = read { client.wifiStatus() } ?: wifiStatus
                deviceStatus = controller.refreshStatus() ?: deviceStatus
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                wifiMessage = error.message ?: "Could not connect the headset to $ssid"
            } finally {
                wifiConnecting = null
            }
        }
    }

    fun connectStoredWifi(ssid: String) = withClient {
        snackbar = "Connecting the headset to $ssid"
        it.wifiConnectStored(ssid)
        wifiStatus = read { it.wifiStatus() } ?: wifiStatus
        deviceStatus = controller.refreshStatus() ?: deviceStatus
    }

    fun forgetWifi(network: WifiNetworkMessage) = withClient {
        it.wifiForget(network)
        snackbar = "Network forgotten"
        wifiStatus = read { it.wifiStatus() } ?: wifiStatus
    }

    fun setWifiEnabled(enabled: Boolean) = withClient {
        if (enabled) it.wifiEnable() else it.wifiDisable()
        wifiStatus = read { it.wifiStatus() } ?: wifiStatus
    }

    fun pinProblem(newPin: String): String? = when {
        newPin.length < MIN_PIN_LENGTH -> "Use at least $MIN_PIN_LENGTH digits"
        !newPin.all { it in '0'..'9' } -> "Use digits only"
        else -> null
    }

    fun setDevicePin(newPin: String, oldPin: String) {
        if (pinProblem(newPin) != null) return
        withClient {
            it.setDevicePin(newPin, oldPin.ifBlank { null })
            connectedAddress?.let { address -> controller.repository.updateDevicePin(address, newPin) }
            devicePinStatus = read { it.devicePinStatus() } ?: devicePinStatus
            snackbar = "PIN set. The headset locks now and asks for it."
        }
    }

    fun removeDevicePin() = withClient {
        try {
            it.removeDevicePin()
        } catch (error: QuestRequestException) {
            if (error.errorCode != RequestError.UNSUPPORTED_METHOD) throw error
            notice = Notice(
                "Not possible from the phone",
                "This firmware does not let the phone remove the PIN. Remove it in the headset's settings, or factory reset the headset.",
            )
            return@withClient
        }
        connectedAddress?.let { address -> controller.repository.updateDevicePin(address, null) }
        devicePinStatus = read { it.devicePinStatus() } ?: devicePinStatus
        snackbar = "PIN removed"
    }

    private fun resetHeadsetState() {
        controls = DeviceControls()
        adbPairing = null
        adbPortNote = null
        forceUsbMessage = null
        wifiStatus = null
        wifiNetworks = emptyList()
        wifiMessage = null
        devicePinStatus = null
        updateBlockRequested = false
    }

    fun disconnect() {
        stopRemote()
        remoteEndpoint = null
        lastAdbConnectPort = null
        clearSetup()
        refreshJob?.cancel()
        refreshJob = null
        controller.disconnect()
        connectedAddress = null
        model = QuestModel.Unknown
        firmwareLabel = null
        firmwareBuild = null
        deviceStatus = null
        modernFirmware = false
        headsetPaired = false
        resetHeadsetState()
    }

    fun forget(address: String) {
        viewModelScope.launch {
            controller.repository.forget(address)
        }
    }

    fun setScanOnlyQuests(value: Boolean) {
        viewModelScope.launch { controller.settings.setScanOnlyQuests(value) }
    }

    fun setLinkBySerial(value: Boolean) {
        viewModelScope.launch {
            controller.settings.setLinkBySerial(value)
            if (value) controller.repository.mergeDuplicatesBySerial()
        }
    }

    fun setDynamicColor(value: Boolean) {
        viewModelScope.launch { controller.settings.setDynamicColor(value) }
    }

    override fun onCleared() {
        stopRemote()
        super.onCleared()
    }
}
