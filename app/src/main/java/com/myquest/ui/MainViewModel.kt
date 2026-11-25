package com.myquest.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myquest.app.ServiceLocator
import com.myquest.data.adb.AdbConnectInstructions
import com.myquest.data.adb.AdbPairingInstructions
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.client.ConnectionState
import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.profile.QuestModel
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.proto.WifiConnectionRequest
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupMode
import com.myquest.protocol.setup.SetupOptions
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
            val onlyQuests = scanOnlyQuests.value
            val seen = linkedMapOf<String, DiscoveredHeadset>()
            controller.scan(onlyQuests).collect { headset ->
                seen[headset.address] = headset
                scanResults = seen.values.sortedByDescending { it.rssi }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scanning = false
    }

    fun connect(address: String, name: String?) {
        if (busy) return
        busy = true
        stopScan()
        viewModelScope.launch {
            try {
                controller.connect(address, name)
                model = controller.profile?.model ?: QuestModel.Unknown
                firmwareLabel = controller.profile?.version?.label
                deviceStatus = controller.deviceStatus
                adbPairing = null
                adbConnect = null
                refreshControls()
                navigate(Screen.Device(address, name))
            } catch (error: Throwable) {
                snackbar = error.message ?: "Connection failed"
            } finally {
                busy = false
            }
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
        it.reboot(controller.repository.devicePinFor(it.deviceAddressSafe()))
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

    fun connectWifi(ssid: String, password: String?) = withClient {
        it.wifiConnect(WifiConnectionRequest(ssid = ssid, password = password?.takeIf { p -> p.isNotBlank() }))
        snackbar = "Wi-Fi request sent"
    }

    fun disconnect() {
        controller.disconnect()
        model = QuestModel.Unknown
        firmwareLabel = null
        deviceStatus = null
        controls = DeviceControls()
        adbPairing = null
        adbConnect = null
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

    private fun QuestClient.deviceAddressSafe(): String {
        val state = connectionState.value
        return if (state is ConnectionState.Connected) state.address else ""
    }
}
