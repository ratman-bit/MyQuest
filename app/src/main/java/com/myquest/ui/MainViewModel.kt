package com.myquest.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myquest.app.ServiceLocator
import com.myquest.data.adb.AdbConnectInstructions
import com.myquest.data.adb.AdbPairingInstructions
import com.myquest.data.adb.WirelessAdb
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.client.QuestAuthenticationException
import com.myquest.protocol.client.QuestClient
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
import com.myquest.util.Hex
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data object Scan : Screen
    data class Device(val address: String, val name: String?) : Screen
    data class Setup(val address: String, val name: String?, val mode: SetupMode) : Screen
    data class Credentials(val address: String, val name: String?) : Screen
    data class Wifi(val address: String, val name: String?) : Screen
    data object Settings : Screen
}

data class DeviceControls(
    val developerMode: Boolean? = null,
    val adbEnabled: Boolean? = null,
    val mtpEnabled: Boolean? = null,
    val otaEnabled: Boolean? = null,
    val crashReportsEnabled: Boolean? = null,
)

private const val PAIRING_POLLS = 15
private const val PAIRING_POLLS_WITHOUT_CONNECT_PORT = 6

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = ServiceLocator.controller(application)

    val connectionState = controller.connectionState
    val savedHeadsets = controller.repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scanOnlyQuests = controller.settings.scanOnlyQuests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val dynamicColor = controller.settings.dynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val linkBySerial = controller.settings.linkBySerial
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    var backStack by mutableStateOf<List<Screen>>(listOf(Screen.Home))
        private set
    val currentScreen: Screen get() = backStack.last()

    var scanResults by mutableStateOf<List<DiscoveredHeadset>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var snackbar by mutableStateOf<String?>(null)

    var model by mutableStateOf(QuestModel.Unknown)
        private set
    var firmwareLabel by mutableStateOf<String?>(null)
        private set
    var deviceStatus by mutableStateOf<DeviceStatusResponse?>(null)
        private set
    var controls by mutableStateOf(DeviceControls())
        private set
    var adbPairing by mutableStateOf<AdbPairingInstructions?>(null)
        private set
    var adbConnect by mutableStateOf<AdbConnectInstructions?>(null)
        private set

    var setupEvents by mutableStateOf<List<SetupEvent>>(emptyList())
        private set
    var setupRunning by mutableStateOf(false)
        private set
    var setupFinished by mutableStateOf<Boolean?>(null)
        private set
    var setupSummary by mutableStateOf<String?>(null)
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
    var headsetUpdatesEnabled by mutableStateOf<Boolean?>(null)
        private set
    var devicePinStatus by mutableStateOf<DevicePinStatusResponse?>(null)
        private set

    private var scanJob: Job? = null

    fun navigate(screen: Screen) {
        backStack = backStack + screen
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        val leaving = backStack.last()
        backStack = backStack.dropLast(1)
        if (leaving is Screen.Device) disconnect()
        if (leaving is Screen.Scan) stopScan()
        return true
    }

    fun resetTo(screen: Screen) {
        backStack = listOf(screen)
    }

    fun dismissSnackbar() {
        snackbar = null
    }

    fun startScan() {
        if (scanning) return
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
                    scanResults = seen.values.sortedWith(
                        compareBy<DiscoveredHeadset>({ it.serial == null }, { it.serial.orEmpty() }, { it.address }),
                    )
                }
            } catch (error: Throwable) {
                snackbar = error.message ?: "Scan failed"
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
        doConnect(address, name, null, null, serial)

    fun connectSaved(headset: PairedHeadset) {
        viewModelScope.launch {
            val address = controller.repository.connectAddressFor(headset.address)
            doConnect(address, headset.name, null, null, headset.serial)
        }
    }

    fun isSaved(headset: DiscoveredHeadset, saved: List<PairedHeadset>): Boolean {
        val serial = headset.serial?.trim()?.uppercase()
        return saved.any { record ->
            record.address == headset.address ||
                (serial != null && serial.length >= 6 && record.serial?.trim()?.uppercase() == serial)
        }
    }

    fun connectWithCredentials(address: String, name: String?, deviceKeyHex: String, pin: String) {
        val trimmedKey = deviceKeyHex.trim()
        val key = if (trimmedKey.isBlank()) {
            null
        } else {
            val decoded = Hex.decodeOrNull(trimmedKey)
            if (decoded == null || decoded.size != 32) {
                snackbar = "Device key must be 64 hex characters"
                return
            }
            decoded
        }
        val devicePin = pin.trim().ifBlank { null }
        viewModelScope.launch {
            controller.repository.saveCredentials(address, name, model, key, devicePin)
            doConnect(address, name, key, devicePin)
        }
    }

    private fun doConnect(address: String, name: String?, deviceKey: ByteArray?, pin: String?, serial: String? = null) {
        if (busy) return
        busy = true
        stopScan()
        viewModelScope.launch {
            try {
                controller.connect(address, name, deviceKey, pin, serial)
                connectedAddress = address
                model = controller.profile?.model ?: QuestModel.Unknown
                firmwareLabel = controller.profile?.version?.label
                deviceStatus = controller.deviceStatus
                adbPairing = null
                adbConnect = null
                wifiStatus = null
                wifiNetworks = emptyList()
                devicePinStatus = null
                refreshControls()
                navigate(Screen.Device(address, name))
            } catch (error: Throwable) {
                val authFailure = error is QuestAuthenticationException ||
                    (error is QuestRequestException && error.errorCode == 5)
                snackbar = if (authFailure) {
                    "Factory reset your headset"
                } else {
                    error.message ?: "Connection failed"
                }
            } finally {
                busy = false
            }
        }
    }

    suspend fun storedHeadset(address: String): PairedHeadset? = controller.repository.find(address)

    fun generateDeviceKeyHex(): String = Hex.encode(controller.repository.generateDeviceKey())

    fun saveCredentials(address: String, name: String?, deviceKeyHex: String, pin: String) {
        val trimmedKey = deviceKeyHex.trim()
        val key = if (trimmedKey.isBlank()) null else Hex.decodeOrNull(trimmedKey)
        if (trimmedKey.isNotBlank() && (key == null || key.size != 32)) {
            snackbar = "Device key must be 64 hex characters"
            return
        }
        viewModelScope.launch {
            controller.repository.saveCredentials(address, name, model, key, pin.trim().ifBlank { null })
            snackbar = "Credentials saved"
        }
    }

    fun refreshControls() {
        val client = controller.client ?: return
        viewModelScope.launch {
            controls = DeviceControls(
                developerMode = runCatching { client.developerMode() }.getOrNull()?.let { it != 0 },
                adbEnabled = runCatching { client.adbEnabled() }.getOrNull(),
                mtpEnabled = runCatching { client.mtpEnabled() }.getOrNull(),
                otaEnabled = runCatching { client.otaUpdatesEnabled() }.getOrNull(),
                crashReportsEnabled = runCatching { client.crashReportsEnabled() }.getOrNull(),
            )
            deviceStatus = controller.refreshStatus()
        }
    }

    private fun withClient(block: suspend (QuestClient) -> Unit) {
        val client = controller.client ?: return
        viewModelScope.launch {
            try {
                block(client)
            } catch (error: Throwable) {
                snackbar = error.message ?: "Command failed"
            }
        }
    }

    fun setDeveloperMode(enabled: Boolean) = withClient {
        it.setDeveloperModeEnabled(enabled)
        controls = controls.copy(developerMode = runCatching { it.developerMode() }.getOrNull()?.let { m -> m != 0 } ?: enabled)
    }

    fun setAdb(enabled: Boolean) = withClient {
        it.setAdbEnabled(enabled)
        controls = controls.copy(adbEnabled = runCatching { it.adbEnabled() }.getOrNull() ?: enabled)
    }

    fun setMtp(enabled: Boolean) = withClient {
        it.setMtpEnabled(enabled)
        controls = controls.copy(mtpEnabled = runCatching { it.mtpEnabled() }.getOrNull() ?: enabled)
    }

    fun setOta(enabled: Boolean) = withClient {
        it.setOtaUpdatesEnabled(enabled)
        controls = controls.copy(otaEnabled = runCatching { it.otaUpdatesEnabled() }.getOrNull() ?: enabled)
    }

    fun setCrashReports(enabled: Boolean) = withClient {
        it.setCrashReportsEnabled(enabled)
        controls = controls.copy(crashReportsEnabled = runCatching { it.crashReportsEnabled() }.getOrNull() ?: enabled)
    }

    private suspend fun fetchAdbPairing(client: QuestClient): AdbPairingInstructions? {
        if (controls.adbEnabled != true) {
            runCatching { client.setAdbEnabled(true) }
        }
        var info = client.adbPairingInfo()
        var attempts = 0
        while ((!info.canPair || (info.connectPort ?: 0) == 0) && attempts < PAIRING_POLLS) {
            kotlinx.coroutines.delay(1_000L)
            info = runCatching { client.adbPairingDetails() }.getOrNull() ?: info
            attempts++
            if (info.canPair && attempts >= PAIRING_POLLS_WITHOUT_CONNECT_PORT) break
        }
        return AdbPairingInstructions.from(info)
    }

    private val wirelessAdb = WirelessAdb(application)

    var forceUsbBusy by mutableStateOf(false)
        private set
    var forceUsbMessage by mutableStateOf<String?>(null)
        private set

    fun forceUsbAdb() {
        val client = controller.client ?: return
        if (forceUsbBusy) return
        forceUsbBusy = true
        forceUsbMessage = "Starting wireless debugging on the headset"
        viewModelScope.launch {
            try {
                var info = client.adbPairingInfo()
                var attempts = 0
                while (!info.canPair && attempts < PAIRING_POLLS) {
                    kotlinx.coroutines.delay(1_000L)
                    info = runCatching { client.adbPairingDetails() }.getOrNull() ?: info
                    attempts++
                }
                val host = info.host
                val port = info.pairingPort
                val code = info.pairingCode
                if (!info.canPair || host == null || port == null || code == null) {
                    forceUsbMessage = "The headset did not start wireless debugging. It must be on Wi-Fi."
                    return@launch
                }
                val enabled = wirelessAdb.enableUsbDebugging(host, port, code, info.connectPort) { forceUsbMessage = it }
                forceUsbMessage = if (enabled) {
                    "USB debugging is on. Plug the headset into a computer."
                } else {
                    "The headset did not keep the setting"
                }
                refreshControls()
            } catch (error: Throwable) {
                forceUsbMessage = error.message ?: "Could not turn on USB debugging"
            } finally {
                forceUsbBusy = false
            }
        }
    }

    fun loadAdbPairing() = withClient {
        adbPairing = fetchAdbPairing(it)
        adbConnect = null
        if (adbPairing == null) {
            snackbar = "Headset did not return pairing details"
        }
    }

    fun factoryReset() = withClient {
        val pin = connectedAddress?.let { address -> controller.repository.devicePinFor(address) }
        it.wipeData(pin)
        snackbar = "Factory reset command sent"
    }

    fun runSetup(mode: SetupMode, options: SetupOptions) {
        if (setupRunning) return
        setupEvents = emptyList()
        setupFinished = null
        setupSummary = null
        lastSetupOptions = options
        setupRunning = true
        viewModelScope.launch {
            try {
                controller.runSetup(options).collect { event ->
                    setupEvents = setupEvents + event
                    if (event is SetupEvent.Completed) {
                        setupSummary = event.summary
                        setupFinished = event.success
                        setupRunning = false
                        refreshControls()
                    }
                }
            } catch (error: Throwable) {
                snackbar = error.message ?: "Setup failed"
                setupRunning = false
                setupFinished = false
            }
        }
    }

    private var lastSetupOptions: SetupOptions? = null
    var signingIn by mutableStateOf(false)
        private set

    fun signHeadsetIn() {
        val options = lastSetupOptions ?: return
        if (signingIn) return
        signingIn = true
        viewModelScope.launch {
            snackbar = try {
                controller.signInOnce(options)
                "Account sent to the headset"
            } catch (error: Throwable) {
                error.message ?: "Could not send the account"
            }
            signingIn = false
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
    ): SetupOptions {
        val key = controller.deviceKeyFor(address)
        return SetupOptions(
            mode = mode,
            deviceKey = key,
            oculusAccessToken = oculusToken?.takeIf { it.isNotBlank() },
            oculusUserId = oculusUserId?.takeIf { it.isNotBlank() },
            metaAccessToken = metaToken?.takeIf { it.isNotBlank() },
            metaUserId = metaUserId?.takeIf { it.isNotBlank() },
            anonymousToken = anonymousToken.ifBlank { "0" },
            anonymousUserId = anonymousUserId.ifBlank { "1" },
            blockSystemUpdate = blockSystemUpdate,
        )
    }

    fun refreshWifi() {
        val client = controller.client ?: return
        wifiBusy = true
        viewModelScope.launch {
            wifiStatus = runCatching { client.wifiStatus() }.getOrNull()
            deviceStatus = controller.refreshStatus() ?: deviceStatus
            wifiBusy = false
        }
    }

    fun scanWifi() {
        val client = controller.client ?: return
        wifiBusy = true
        viewModelScope.launch {
            try {
                if (wifiStatus?.enabled == false) {
                    if (updateBlockRequested && headsetUpdatesEnabled != false) {
                        applyUpdateSwitch(client, enabled = false)
                    }
                    client.wifiEnable()
                    wifiStatus = runCatching { client.wifiStatus() }.getOrNull()
                }
                wifiNetworks = client.wifiScan().networks
                wifiMessage = null
            } catch (error: QuestRequestException) {
                wifiMessage = error.details ?: error.message
            } catch (error: Throwable) {
                wifiMessage = error.message ?: "Wi-Fi scan failed"
            } finally {
                wifiBusy = false
            }
        }
    }

    private var updateBlockRequested = false

    fun setHeadsetUpdatesBlocked(blocked: Boolean) {
        val client = controller.client ?: return
        updateBlockRequested = blocked
        viewModelScope.launch { applyUpdateSwitch(client, enabled = !blocked) }
    }

    private suspend fun applyUpdateSwitch(client: QuestClient, enabled: Boolean): Boolean {
        runCatching { client.setOtaUpdatesEnabled(enabled) }
        val actual = runCatching { client.otaUpdatesEnabled() }.getOrNull()
        headsetUpdatesEnabled = actual
        return actual == enabled
    }

    fun connectWifi(network: WifiNetworkMessage, password: String?, blockUpdatesFirst: Boolean) {
        val client = controller.client ?: return
        val ssid = network.ssid ?: return
        if (wifiConnecting != null) return
        wifiConnecting = ssid
        wifiMessage = null
        viewModelScope.launch {
            val secret = password?.takeIf { it.isNotBlank() }
            val offered = network.capabilities
            if (blockUpdatesFirst && !applyUpdateSwitch(client, enabled = false)) {
                wifiMessage = "Could not confirm that system updates are off, so the headset was not connected to Wi-Fi"
                wifiConnecting = null
                return@launch
            }
            if (WifiAuth.EAP in offered) {
                wifiMessage = "$ssid is an enterprise network (username and password), which is not supported yet"
                wifiConnecting = null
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
                    "Headset joined $ssid but cannot reach Meta's servers"
                } else {
                    error.details ?: error.message
                }
            } catch (error: Throwable) {
                wifiMessage = error.message ?: "Could not connect"
            } finally {
                wifiStatus = runCatching { client.wifiStatus() }.getOrNull()
                deviceStatus = controller.refreshStatus() ?: deviceStatus
                wifiConnecting = null
            }
        }
    }

    fun connectStoredWifi(ssid: String) = withClient {
        it.wifiConnectStored(ssid)
        snackbar = "Connecting to $ssid"
    }

    fun forgetWifi(network: WifiNetworkMessage) = withClient {
        it.wifiForget(network)
        snackbar = "Network forgotten"
        wifiStatus = runCatching { it.wifiStatus() }.getOrNull()
    }

    fun setWifiEnabled(enabled: Boolean) = withClient {
        if (enabled) it.wifiEnable() else it.wifiDisable()
        wifiStatus = runCatching { it.wifiStatus() }.getOrNull()
    }

    fun refreshPinStatus() {
        val client = controller.client ?: return
        viewModelScope.launch {
            devicePinStatus = runCatching { client.devicePinStatus() }.getOrNull()
        }
    }

    fun setDevicePin(newPin: String, oldPin: String) = withClient {
        it.setDevicePin(newPin.ifBlank { null }, oldPin.ifBlank { null })
        connectedAddress?.let { address -> controller.repository.updateDevicePin(address, newPin.ifBlank { null }) }
        devicePinStatus = runCatching { it.devicePinStatus() }.getOrNull()
        snackbar = "Device PIN updated"
    }

    fun removeDevicePin() = withClient {
        it.removeDevicePin()
        connectedAddress?.let { address -> controller.repository.updateDevicePin(address, null) }
        devicePinStatus = runCatching { it.devicePinStatus() }.getOrNull()
        snackbar = "Device PIN removed"
    }

    fun disconnect() {
        controller.disconnect()
        connectedAddress = null
        model = QuestModel.Unknown
        firmwareLabel = null
        deviceStatus = null
        controls = DeviceControls()
        adbPairing = null
        adbConnect = null
        wifiStatus = null
        wifiNetworks = emptyList()
        devicePinStatus = null
        setupEvents = emptyList()
        setupFinished = null
        setupRunning = false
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
}
