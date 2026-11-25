package com.myquest.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myquest.app.ServiceLocator
import com.myquest.data.adb.AdbConnectInstructions
import com.myquest.data.adb.AdbPairingInstructions
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.client.QuestAuthenticationException
import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.client.QuestRequestException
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

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = ServiceLocator.controller(application)

    val connectionState = controller.connectionState
    val savedHeadsets = controller.repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scanOnlyQuests = controller.settings.scanOnlyQuests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val dynamicColor = controller.settings.dynamicColor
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

    var connectedAddress by mutableStateOf<String?>(null)
        private set
    var wifiStatus by mutableStateOf<WifiStatusResponse?>(null)
        private set
    var wifiNetworks by mutableStateOf<List<WifiNetworkMessage>>(emptyList())
        private set
    var wifiBusy by mutableStateOf(false)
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
                    seen[headset.address] = headset
                    scanResults = seen.values.sortedByDescending { it.rssi }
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

    fun connect(address: String, name: String?) = doConnect(address, name, null, null)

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

    private fun doConnect(address: String, name: String?, deviceKey: ByteArray?, pin: String?) {
        if (busy) return
        busy = true
        stopScan()
        viewModelScope.launch {
            try {
                controller.connect(address, name, deviceKey, pin)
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

    fun loadAdbPairing() = withClient {
        if (controls.adbEnabled != true) it.setAdbEnabled(true)
        val info = it.adbPairingInfo()
        adbPairing = AdbPairingInstructions.from(info)
        adbConnect = AdbConnectInstructions.from(it.adbStatus())
        if (adbPairing == null && adbConnect?.connectCommand == null) {
            snackbar = "Headset did not return pairing details"
        }
    }

    fun reboot() = withClient {
        val pin = connectedAddress?.let { address -> controller.repository.devicePinFor(address) }
        it.reboot(pin)
        snackbar = "Reboot command sent"
    }

    fun runSetup(mode: SetupMode, options: SetupOptions) {
        if (setupRunning) return
        setupEvents = emptyList()
        setupFinished = null
        setupRunning = true
        viewModelScope.launch {
            try {
                controller.runSetup(options).collect { event ->
                    setupEvents = setupEvents + event
                    if (event is SetupEvent.Completed) {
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

    suspend fun buildSetupOptions(
        address: String,
        mode: SetupMode,
        oculusToken: String?,
        oculusUserId: String?,
        metaToken: String?,
        metaUserId: String?,
        anonymousToken: String,
        disableGuardian: Boolean,
        writeDeviceKey: Boolean,
    ): SetupOptions {
        val key = controller.deviceKeyFor(address)
        return SetupOptions(
            mode = mode,
            deviceKey = key,
            writeDeviceKey = writeDeviceKey && key != null,
            oculusAccessToken = oculusToken?.takeIf { it.isNotBlank() },
            oculusUserId = oculusUserId?.takeIf { it.isNotBlank() },
            metaAccessToken = metaToken?.takeIf { it.isNotBlank() },
            metaUserId = metaUserId?.takeIf { it.isNotBlank() },
            anonymousToken = anonymousToken.ifBlank { "0" },
            disableGuardian = disableGuardian,
        )
    }

    fun refreshWifi() {
        val client = controller.client ?: return
        wifiBusy = true
        viewModelScope.launch {
            wifiStatus = runCatching { client.wifiStatus() }.getOrNull()
            wifiBusy = false
        }
    }

    fun scanWifi() {
        val client = controller.client ?: return
        wifiBusy = true
        viewModelScope.launch {
            try {
                wifiNetworks = client.wifiScan().networks
            } catch (error: Throwable) {
                snackbar = error.message ?: "Wi-Fi scan failed"
            } finally {
                wifiBusy = false
            }
        }
    }

    fun connectWifi(ssid: String, password: String?) = withClient {
        it.wifiConnect(WifiConnectionRequest(ssid = ssid, password = password?.takeIf { p -> p.isNotBlank() }))
        snackbar = "Connecting to $ssid"
        wifiStatus = runCatching { it.wifiStatus() }.getOrNull()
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

    fun setDynamicColor(value: Boolean) {
        viewModelScope.launch { controller.settings.setDynamicColor(value) }
    }
}
