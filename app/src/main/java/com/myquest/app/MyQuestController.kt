package com.myquest.app

import android.bluetooth.BluetoothManager
import android.content.Context
import com.myquest.BuildConfig
import com.myquest.data.HeadsetRepository
import com.myquest.data.SettingsStore
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.ble.QuestScanner
import com.myquest.protocol.client.ConnectionState
import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.profile.QuestModel
import com.myquest.protocol.proto.BuildInfoResponse
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupOptions
import com.myquest.protocol.setup.SetupOrchestrator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class MyQuestController(
    private val context: Context,
    val repository: HeadsetRepository,
    val settings: SettingsStore,
) {

    private val scanner = QuestScanner(context)
    private val orchestrator = SetupOrchestrator()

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

    fun scan(onlyQuests: Boolean): Flow<DiscoveredHeadset> = scanner.scan(onlyQuests)

    suspend fun connect(
        address: String,
        name: String?,
        providedDeviceKey: ByteArray? = null,
        providedPin: String? = null,
        serial: String? = null,
    ): QuestClient {
        disconnect()
        _connectionState.value = ConnectionState.Connecting(address)
        if (settings.linkBySerial.first()) {
            repository.mergeDuplicatesBySerial()
            repository.linkToSavedBySerial(address, serial)
        }
        val stored = repository.find(address)
        val connectKey = providedDeviceKey ?: stored?.let { repository.deviceKeyFor(address) }
        val pin = providedPin ?: stored?.devicePin
        val certificateHash = repository.certificateHashFor(address)

        try {
            _connectionState.value = ConnectionState.Handshaking(address)
            val connected = QuestClient.connect(
                context = context,
                device = bluetoothManager.adapter.getRemoteDevice(address),
                deviceKey = connectKey,
                devicePin = pin,
                pinnedCertificateHash = certificateHash,
                clientVersion = BuildConfig.VERSION_NAME,
            )

            val build = runCatching { connected.buildInfo() }.getOrNull()
            val status = runCatching { connected.deviceStatus() }.getOrNull()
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

            client = connected
            profile = resolvedProfile
            buildInfo = build
            deviceStatus = status
            _connectionState.value = ConnectionState.Connected(address, resolvedProfile.model, resolvedProfile)
            return connected
        } catch (error: Throwable) {
            _connectionState.value = ConnectionState.Failed(address, error.message ?: "Connection failed")
            throw error
        }
    }

    fun runSetup(options: SetupOptions): Flow<SetupEvent> {
        val activeClient = client ?: error("Not connected")
        val activeProfile = profile ?: error("Not connected")
        return orchestrator.execute(activeClient, activeProfile, options)
    }

    suspend fun signInOnce(options: SetupOptions) {
        val activeClient = client ?: error("Not connected")
        val activeProfile = profile ?: error("Not connected")
        orchestrator.signInOnce(activeClient, activeProfile, options)
    }

    suspend fun deviceKeyFor(address: String): ByteArray? = repository.deviceKeyFor(address)

    suspend fun refreshStatus(): DeviceStatusResponse? {
        val activeClient = client ?: return null
        val status = runCatching { activeClient.deviceStatus() }.getOrNull()
        deviceStatus = status
        return status
    }

    fun modelForName(name: String?): QuestModel = QuestModel.identifyByName(name)

    fun disconnect() {
        client?.disconnect()
        client = null
        profile = null
        buildInfo = null
        deviceStatus = null
        if (_connectionState.value !is ConnectionState.Disconnected) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }
}
