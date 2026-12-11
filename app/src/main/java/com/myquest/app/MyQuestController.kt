package com.myquest.app

import android.bluetooth.BluetoothManager
import android.content.Context
import com.myquest.BuildConfig
import com.myquest.data.HeadsetRepository
import com.myquest.data.SerialMatcher
import com.myquest.data.SettingsStore
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.ble.QuestScanner
import com.myquest.protocol.client.ConnectionState
import com.myquest.protocol.client.LinkState
import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.proto.BuildInfoResponse
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupOptions
import com.myquest.protocol.setup.SetupOrchestrator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MyQuestController(
    private val context: Context,
    val repository: HeadsetRepository,
    val settings: SettingsStore,
) {

    private val scanner = QuestScanner(context)
    private val orchestrator = SetupOrchestrator()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var linkJob: Job? = null

    private val bluetoothManager by lazy {
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    }

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState = _connectionState.asStateFlow()

    var client: QuestClient? = null
        private set
    var profile: FirmwareProfile? = null
        private set
    var buildInfo: BuildInfoResponse? = null
        private set
    var deviceStatus: DeviceStatusResponse? = null
        private set

    val bluetoothEnabled: Boolean
        get() = bluetoothManager.adapter?.isEnabled == true

    fun scan(onlyQuests: Boolean): Flow<DiscoveredHeadset> = scanner.scan(onlyQuests)

    suspend fun locate(headset: PairedHeadset, timeoutMs: Long = LOCATE_TIMEOUT_MS): DiscoveredHeadset? {
        val known = repository.knownAddressesFor(headset.address)
        return withTimeoutOrNull(timeoutMs) {
            scanner.scan(onlyQuests = false).firstOrNull { found ->
                found.address in known || SerialMatcher.matches(found.serial, headset.serial)
            }
        }
    }

    suspend fun connect(
        address: String,
        name: String?,
        providedDeviceKey: ByteArray? = null,
        providedPin: String? = null,
        serial: String? = null,
    ): QuestClient {
        disconnect()
        _connectionState.value = ConnectionState.Connecting(address)
        try {
            if (settings.linkBySerial.first()) {
                repository.mergeDuplicatesBySerial()
                repository.linkToSavedBySerial(address, serial)
            }
            val stored = repository.find(address)
            val connectKey = providedDeviceKey ?: stored?.let { repository.deviceKeyFor(address) }
            val pin = providedPin ?: stored?.devicePin
            val certificateHash = repository.certificateHashFor(address)

            val connected = QuestClient.connect(
                context = context,
                device = bluetoothManager.adapter.getRemoteDevice(address),
                deviceKey = connectKey,
                devicePin = pin,
                pinnedCertificateHash = certificateHash,
                clientVersion = BuildConfig.VERSION_NAME,
            )
            client = connected

            val build = quietly { connected.buildInfo() }
            val status = quietly { connected.deviceStatus() }
            val resolvedProfile = FirmwareProfile.resolve(build)
            val reportedSerial = build?.serial ?: status?.serial ?: serial

            if (stored == null) {
                val newKey = providedDeviceKey ?: repository.generateDeviceKey()
                repository.rememberBeforeConnect(address, name, resolvedProfile.model, newKey, pin)
            }
            repository.updateAfterConnect(
                address = address,
                name = name,
                model = resolvedProfile.model,
                serial = reportedSerial,
                certificateHash = connected.serverCertificateHash,
                firmwareLabel = resolvedProfile.version.label,
            )
            repository.markUsed(address)

            profile = resolvedProfile
            buildInfo = build
            deviceStatus = status
            watchLink(connected, address, resolvedProfile)
            return connected
        } catch (error: Throwable) {
            disconnect()
            throw error
        }
    }

    private fun watchLink(target: QuestClient, address: String, targetProfile: FirmwareProfile) {
        target.onLinkLost = {
            scope.launch { quietly { target.restoreLink() } }
        }
        linkJob = scope.launch {
            target.linkState.collect { state ->
                if (client !== target) return@collect
                _connectionState.value = when (state) {
                    LinkState.Up -> ConnectionState.Connected(address, targetProfile.model, targetProfile)
                    LinkState.Reconnecting -> ConnectionState.Reconnecting(address)
                    LinkState.Lost -> ConnectionState.Lost(address)
                }
            }
        }
    }

    suspend fun reconnect() {
        client?.restoreLink()
    }

    fun runSetup(options: SetupOptions): Flow<SetupEvent> {
        val activeClient = client ?: error("Not connected")
        return orchestrator.execute(activeClient, options)
    }

    suspend fun signInOnce(options: SetupOptions) {
        val activeClient = client ?: error("Not connected")
        orchestrator.signInOnce(activeClient, options)
    }

    suspend fun deviceKeyFor(address: String): ByteArray? = repository.deviceKeyFor(address)

    suspend fun refreshStatus(): DeviceStatusResponse? {
        val activeClient = client ?: return null
        val status = quietly { activeClient.deviceStatus() }
        if (status != null) deviceStatus = status
        return status
    }

    fun disconnect() {
        linkJob?.cancel()
        linkJob = null
        client?.disconnect()
        client = null
        profile = null
        buildInfo = null
        deviceStatus = null
        if (_connectionState.value !is ConnectionState.Disconnected) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }

    private companion object {
        const val LOCATE_TIMEOUT_MS = 8_000L
    }
}
