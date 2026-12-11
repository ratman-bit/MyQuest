package com.myquest.protocol.client

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.myquest.protocol.ble.QuestGatt
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.proto.AdbPairingInfoResponse
import com.myquest.protocol.proto.AdbStatusResponse
import com.myquest.protocol.proto.BatteryStatusResponse
import com.myquest.protocol.proto.BoolResponse
import com.myquest.protocol.proto.BuildInfoResponse
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.ConnectStoredWifiRequest
import com.myquest.protocol.proto.ControllerStatusRequest
import com.myquest.protocol.proto.DevicePinRequest
import com.myquest.protocol.proto.DevicePinStatusResponse
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.proto.FeatureAvailabilityResponse
import com.myquest.protocol.proto.ForgetWifiRequest
import com.myquest.protocol.proto.IntResponse
import com.myquest.protocol.proto.ManagedModeLevelRequest
import com.myquest.protocol.proto.MetaAccessTokenRequest
import com.myquest.protocol.proto.OculusAccessTokenRequest
import com.myquest.protocol.proto.OtaStatusResponse
import com.myquest.protocol.proto.WipeDataRequest
import com.myquest.protocol.proto.RetailNuxConfigurationRequest
import com.myquest.protocol.proto.SetBoolRequest
import com.myquest.protocol.proto.SetDeveloperModeRequest
import com.myquest.protocol.proto.SetDeviceNameRequest
import com.myquest.protocol.proto.SetExperimentGroupRequest
import com.myquest.protocol.proto.SetSafetyWarningRequest
import com.myquest.protocol.proto.SetSystemTimeRequest
import com.myquest.protocol.proto.WifiConnectionRequest
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.protocol.proto.WifiScanResponse
import com.myquest.protocol.proto.WifiStatusResponse

class QuestClient internal constructor(
    private val gatt: QuestGatt,
    private val connection: QuestConnection,
) {

    val handshake: HandshakeResult get() = connection.lastHandshake

    val serverCertificate: ByteArray? get() = connection.serverCertificate

    val serverCertificateHash: ByteArray? get() = connection.serverCertificate?.let { QuestCrypto.sha256(it) }

    suspend fun deviceStatus(): DeviceStatusResponse =
        DeviceStatusResponse.decode(connection.command(QuestCommand.DeviceStatus).orEmpty())

    suspend fun buildInfo(): BuildInfoResponse =
        BuildInfoResponse.decode(connection.command(QuestCommand.BuildInfo).orEmpty())

    suspend fun featureAvailability(): FeatureAvailabilityResponse =
        FeatureAvailabilityResponse.decode(connection.command(QuestCommand.FeatureAvailability).orEmpty())

    suspend fun batteryStatus(): BatteryStatusResponse =
        BatteryStatusResponse.decode(connection.command(QuestCommand.BatteryStatus).orEmpty())

    suspend fun otaStatus(): OtaStatusResponse =
        OtaStatusResponse.decode(connection.command(QuestCommand.OtaStatus).orEmpty())

    suspend fun developerMode(): Int? =
        IntResponse.decode(connection.command(QuestCommand.GetDeveloperMode).orEmpty()).value

    suspend fun setDeveloperMode(mode: Int) {
        connection.command(QuestCommand.SetDeveloperMode, SetDeveloperModeRequest(mode).encode())
    }

    suspend fun setDeveloperModeEnabled(enabled: Boolean) = setDeveloperMode(if (enabled) 1 else 0)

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

    suspend fun setOtaUpdatesEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetOtaEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun crashReportsEnabled(): Boolean? =
        BoolResponse.decode(connection.command(QuestCommand.GetCrashReportsEnabled).orEmpty()).enabled

    suspend fun setCrashReportsEnabled(enabled: Boolean) {
        connection.command(QuestCommand.SetCrashReportsEnabled, SetBoolRequest(enabled).encode())
    }

    suspend fun adbStatus(): AdbStatusResponse =
        AdbStatusResponse.decode(connection.command(QuestCommand.GetAdbStatus).orEmpty())

    suspend fun adbPairingDetails(): AdbPairingInfoResponse =
        AdbPairingInfoResponse.decode(connection.command(QuestCommand.AdbPairingInfoAlt).orEmpty())

    suspend fun adbPairingInfo(): AdbPairingInfoResponse =
        AdbPairingInfoResponse.decode(connection.command(QuestCommand.AdbPairingInfo).orEmpty())

    suspend fun claimDevice(deviceKey: ByteArray) {
        connection.claim(deviceKey)
    }

    suspend fun submitOculusAccessToken(accessToken: String, userId: String? = null) {
        connection.command(
            QuestCommand.OculusAccessToken,
            OculusAccessTokenRequest(accessToken, userId).encode(),
        )
    }

    suspend fun submitMetaAccessToken(accessToken: String, userId: String? = null) {
        connection.command(
            QuestCommand.MetaAccessToken,
            MetaAccessTokenRequest(accessToken, userId).encode(),
        )
    }

    suspend fun submitCombinedAccessToken(request: CombinedAccessTokenRequest) {
        connection.command(QuestCommand.CombinedAccessToken, request.encode())
    }

    suspend fun setSafetyWarningAcknowledged(acknowledged: Boolean) {
        connection.command(QuestCommand.SetSafetyWarning, SetSafetyWarningRequest(acknowledged).encode())
    }

    suspend fun markNuxCompleted() {
        connection.command(QuestCommand.NuxCompleted)
    }

    suspend fun skipAppsDownload() {
        connection.command(QuestCommand.SkipAppsDownload)
    }

    suspend fun applyRetailNuxConfiguration(request: RetailNuxConfigurationRequest) {
        connection.command(QuestCommand.RetailNuxConfiguration, request.encode())
    }

    suspend fun setExperimentGroup(name: String?) {
        connection.command(QuestCommand.SetExperimentGroup, SetExperimentGroupRequest(name).encode())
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

    suspend fun setDevicePin(newPin: String?, oldPin: String?, method: Int? = null) {
        connection.command(QuestCommand.SetDevicePin, DevicePinRequest(newPin, oldPin, method).encode())
    }

    suspend fun devicePinStatus(): DevicePinStatusResponse =
        DevicePinStatusResponse.decode(connection.command(QuestCommand.DevicePinStatus).orEmpty())

    suspend fun removeDevicePin() {
        connection.command(QuestCommand.RemoveDevicePin)
    }

    suspend fun managedModeLevel(): Int? =
        IntResponse.decode(connection.command(QuestCommand.GetManagedModeLevel).orEmpty()).value

    suspend fun setManagedModeLevel(level: Int) {
        connection.command(QuestCommand.SetManagedModeLevel, ManagedModeLevelRequest(level).encode())
    }

    suspend fun setDeviceName(name: String) {
        connection.command(QuestCommand.SetDeviceName, SetDeviceNameRequest(name).encode())
    }

    suspend fun setSystemTime(timeMillis: Long, timeZoneId: String? = null) {
        connection.command(QuestCommand.SetSystemTime, SetSystemTimeRequest(timeMillis, timeZoneId).encode())
    }

    suspend fun controllerStatus(timeoutMillis: Int? = null): ByteArray? =
        connection.command(QuestCommand.ControllerStatus, ControllerStatusRequest(timeoutMillis).encode())

    fun disconnect() = gatt.close()

    companion object {
        suspend fun connect(
            context: Context,
            device: BluetoothDevice,
            deviceKey: ByteArray? = null,
            devicePin: String? = null,
            pinnedCertificateHash: ByteArray? = null,
            clientVersion: String? = null,
        ): QuestClient {
            val gatt = QuestGatt(context, device)
            gatt.connect()
            val connection = QuestConnection(gatt, clientName = "MyQuest", clientVersion = clientVersion)
            try {
                connection.handshake(deviceKey, devicePin, pinnedCertificateHash)
                return QuestClient(gatt, connection)
            } catch (t: Throwable) {
                gatt.close()
                throw t
            }
        }
    }
}

private fun ByteArray?.orEmpty(): ByteArray = this ?: ByteArray(0)
