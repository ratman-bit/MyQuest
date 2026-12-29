package com.myquest.protocol.client

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.myquest.protocol.ble.QuestGatt
import com.myquest.protocol.ble.QuestTransportFactory
import com.myquest.protocol.command.LockMethod
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.command.SkipSetupType
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.proto.AdbPairingInfoResponse
import com.myquest.protocol.proto.BoolResponse
import com.myquest.protocol.proto.BuildInfoResponse
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.ConnectStoredWifiRequest
import com.myquest.protocol.proto.DevicePinRequest
import com.myquest.protocol.proto.DevicePinStatusResponse
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.proto.ForgetWifiRequest
import com.myquest.protocol.proto.IntResponse
import com.myquest.protocol.proto.MetaAccessTokenRequest
import com.myquest.protocol.proto.OculusAccessTokenRequest
import com.myquest.protocol.proto.SetBoolRequest
import com.myquest.protocol.proto.SetDeveloperModeRequest
import com.myquest.protocol.proto.SetSafetyWarningRequest
import com.myquest.protocol.proto.SkipFirstTimeSetupRequest
import com.myquest.protocol.proto.SkipFirstTimeSetupResponse
import com.myquest.protocol.proto.WifiConnectionRequest
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.protocol.proto.WifiScanResponse
import com.myquest.protocol.proto.WifiStatusResponse
import com.myquest.protocol.proto.WipeDataRequest
import com.myquest.protocol.setup.SetupTarget
import kotlinx.coroutines.flow.StateFlow

class QuestClient internal constructor(
    private val connection: QuestConnection,
) : SetupTarget {

    override val authenticated: Boolean get() = connection.lastHandshake.authenticated

    override val generation: ProtocolGeneration get() = connection.lastHandshake.generation

    val serverCertificateHash: ByteArray? get() = connection.serverCertificate?.let { QuestCrypto.sha256(it) }

    val linkState: StateFlow<LinkState> get() = connection.linkState

    var onLinkLost: (() -> Unit)?
        get() = connection.onLinkLost
        set(value) {
            connection.onLinkLost = value
        }

    suspend fun restoreLink() = connection.restore()

    override suspend fun deviceStatus(): DeviceStatusResponse =
        DeviceStatusResponse.decode(connection.command(QuestCommand.DeviceStatus).orEmpty())

    suspend fun buildInfo(): BuildInfoResponse =
        BuildInfoResponse.decode(connection.command(QuestCommand.BuildInfo).orEmpty())

    suspend fun developerMode(): Boolean? =
        IntResponse.decode(connection.command(QuestCommand.GetDeveloperMode).orEmpty()).value?.let { it != 0 }

    suspend fun setDeveloperMode(enabled: Boolean) {
        connection.command(QuestCommand.SetDeveloperMode, SetDeveloperModeRequest(if (enabled) 1 else 0).encode())
    }

    suspend fun adbEnabled(): Boolean? =
        BoolResponse.decode(connection.command(QuestCommand.GetAdbEnabled).orEmpty()).enabled

    suspend fun setAdbEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetAdbEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun mtpEnabled(): Boolean? =
        BoolResponse.decode(connection.command(QuestCommand.GetMtpEnabled).orEmpty()).enabled

    suspend fun setMtpEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetMtpEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun otaUpdatesEnabled(): Boolean? =
        BoolResponse.decode(connection.command(QuestCommand.GetOtaEnabled).orEmpty()).enabled

    override suspend fun setOtaUpdatesEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetOtaEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun crashReportsEnabled(): Boolean? =
        BoolResponse.decode(connection.command(QuestCommand.GetCrashReportsEnabled).orEmpty()).enabled

    suspend fun setCrashReportsEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetCrashReportsEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun startWirelessPairing(): AdbPairingInfoResponse =
        AdbPairingInfoResponse.decode(connection.command(QuestCommand.StartWirelessPairing).orEmpty())

    suspend fun wirelessPairingDetails(): AdbPairingInfoResponse =
        AdbPairingInfoResponse.decode(connection.command(QuestCommand.WirelessPairingDetails).orEmpty())

    override suspend fun claimDevice(deviceKey: ByteArray) {
        connection.claim(deviceKey)
    }

    override suspend fun submitOculusAccessToken(accessToken: String, userId: String?) {
        connection.command(
            QuestCommand.OculusAccessToken,
            OculusAccessTokenRequest(accessToken, userId).encode(),
        )
    }

    override suspend fun submitMetaAccessToken(accessToken: String, userId: String?) {
        connection.command(
            QuestCommand.MetaAccessToken,
            MetaAccessTokenRequest(accessToken, userId).encode(),
        )
    }

    override suspend fun submitCombinedAccessToken(request: CombinedAccessTokenRequest) {
        connection.command(QuestCommand.CombinedAccessToken, request.encode())
    }

    override suspend fun setSafetyWarningAcknowledged(acknowledged: Boolean) {
        connection.command(QuestCommand.SetSafetyWarning, SetSafetyWarningRequest(acknowledged).encode())
    }

    override suspend fun markNuxCompleted() {
        connection.command(QuestCommand.NuxCompleted)
    }

    override suspend fun skipAppsDownload() {
        connection.command(QuestCommand.SkipAppsDownload)
    }

    override suspend fun skipFirstTimeSetup(restart: Boolean) {
        connection.command(
            QuestCommand.SkipFirstTimeSetup,
            SkipFirstTimeSetupRequest(type = SkipSetupType.DEFAULT, restart = restart).encode(),
            responseBudgetMs = SKIP_SETUP_BUDGET_MS,
        )
    }

    override suspend fun firstTimeSetupSkipResult(): Int? = SkipFirstTimeSetupResponse.decode(
        connection.command(
            QuestCommand.SkipFirstTimeSetup,
            SkipFirstTimeSetupRequest(statusOnly = true).encode(),
        ).orEmpty(),
    ).status

    suspend fun rebootDevice() {
        connection.command(QuestCommand.RebootDevice)
    }

    suspend fun wifiScan(): WifiScanResponse =
        WifiScanResponse.decode(connection.command(QuestCommand.WifiScan, responseBudgetMs = 60_000L).orEmpty())

    suspend fun wifiStatus(): WifiStatusResponse =
        WifiStatusResponse.decode(connection.command(QuestCommand.WifiStatus).orEmpty())

    suspend fun wifiConnect(request: WifiConnectionRequest) {
        connection.command(QuestCommand.WifiConnect, request.encode(), responseBudgetMs = 90_000L)
    }

    suspend fun wifiConnectStored(ssid: String) {
        connection.command(QuestCommand.WifiConnectStored, ConnectStoredWifiRequest(ssid).encode(), responseBudgetMs = 90_000L)
    }

    suspend fun wifiForget(network: WifiNetworkMessage) {
        connection.command(QuestCommand.WifiForget, ForgetWifiRequest(network).encode())
    }

    suspend fun wifiEnable() {
        connection.command(QuestCommand.WifiEnable, responseBudgetMs = 75_000L)
    }

    suspend fun wifiDisable() {
        connection.command(QuestCommand.WifiDisable)
    }

    suspend fun wipeData(devicePin: String? = null) {
        connection.command(QuestCommand.WipeData, WipeDataRequest(devicePin).encode())
    }

    suspend fun setDevicePin(newPin: String, oldPin: String?) {
        connection.command(QuestCommand.SetDevicePin, DevicePinRequest(newPin, oldPin, LockMethod.PIN).encode())
    }

    suspend fun devicePinStatus(): DevicePinStatusResponse =
        DevicePinStatusResponse.decode(connection.command(QuestCommand.DevicePinStatus).orEmpty())

    suspend fun removeDevicePin() {
        connection.command(QuestCommand.RemoveDevicePin)
    }

    fun disconnect() = connection.close()

    companion object {
        private const val CONNECT_ATTEMPTS = 2
        private const val SKIP_SETUP_BUDGET_MS = 30_000L

        suspend fun connect(
            context: Context,
            device: BluetoothDevice,
            deviceKey: ByteArray? = null,
            devicePin: String? = null,
            pinnedCertificateHash: ByteArray? = null,
            clientVersion: String? = null,
        ): QuestClient {
            val factory = QuestTransportFactory { onLinkLost ->
                var failure: QuestProtocolException? = null
                var opened: QuestGatt? = null
                var attempt = 0
                while (opened == null && attempt < CONNECT_ATTEMPTS) {
                    attempt++
                    val gatt = QuestGatt(context, device, onLinkLost)
                    try {
                        gatt.connect()
                        opened = gatt
                    } catch (error: QuestProtocolException) {
                        failure = error
                    }
                }
                opened ?: throw QuestDisconnectedException(
                    "Could not reach the headset over Bluetooth. Wake it up and keep it close.",
                    failure,
                )
            }
            val connection = QuestConnection(factory, clientName = "MyQuest", clientVersion = clientVersion)
            connection.open(deviceKey, devicePin, pinnedCertificateHash)
            return QuestClient(connection)
        }
    }
}

private fun ByteArray?.orEmpty(): ByteArray = this ?: ByteArray(0)
