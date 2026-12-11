package com.myquest.protocol.proto

import com.myquest.protocol.wire.decodeFields

data class BoolResponse(val enabled: Boolean?) {
    companion object {
        fun decode(data: ByteArray): BoolResponse {
            var enabled: Boolean? = null
            decodeFields(data) { field, _, reader ->
                if (field == 1) { enabled = reader.readBool(); true } else false
            }
            return BoolResponse(enabled)
        }
    }
}

data class IntResponse(val value: Int?) {
    companion object {
        fun decode(data: ByteArray): IntResponse {
            var value: Int? = null
            decodeFields(data) { field, _, reader ->
                if (field == 1) { value = reader.readUInt32(); true } else false
            }
            return IntResponse(value)
        }
    }
}

data class RequestErrorResponse(
    val errorCode: Int?,
    val details: String?,
    val description: String?,
) {
    companion object {
        fun decode(data: ByteArray): RequestErrorResponse {
            var code: Int? = null
            var details: String? = null
            var description: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { code = reader.readInt32(); true }
                    2 -> { details = reader.readString(); true }
                    3 -> { description = reader.readString(); true }
                    else -> false
                }
            }
            return RequestErrorResponse(code, details, description)
        }
    }
}

data class AdbPairingInfoResponse(
    val host: String?,
    val pairingPort: Int?,
    val pairingCode: String?,
    val connectPort: Int?,
) {
    val canPair: Boolean
        get() = !host.isNullOrBlank() && (pairingPort ?: 0) > 0 && !pairingCode.isNullOrBlank()

    companion object {
        fun decode(data: ByteArray): AdbPairingInfoResponse {
            var host: String? = null
            var pairingPort: Int? = null
            var pairingCode: String? = null
            var connectPort: Int? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { host = reader.readString(); true }
                    2 -> { pairingPort = reader.readUInt32(); true }
                    3 -> { pairingCode = reader.readString(); true }
                    4 -> { connectPort = reader.readUInt32(); true }
                    else -> false
                }
            }
            return AdbPairingInfoResponse(host, pairingPort, pairingCode, connectPort)
        }
    }
}

data class AdbStatusResponse(
    val running: Boolean?,
    val hostname: String?,
    val ipAddress: String?,
    val port: String?,
    val uri: String?,
) {
    companion object {
        fun decode(data: ByteArray): AdbStatusResponse {
            var running: Boolean? = null
            var hostname: String? = null
            var ipAddress: String? = null
            var port: String? = null
            var uri: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { running = reader.readBool(); true }
                    2 -> { hostname = reader.readString(); true }
                    3 -> { ipAddress = reader.readString(); true }
                    4 -> { port = reader.readString(); true }
                    5 -> { uri = reader.readString(); true }
                    else -> false
                }
            }
            return AdbStatusResponse(running, hostname, ipAddress, port, uri)
        }
    }
}

data class DevicePinStatusResponse(
    val pinSet: Boolean?,
    val deviceLocked: Boolean?,
    val method: Int?,
) {
    companion object {
        fun decode(data: ByteArray): DevicePinStatusResponse {
            var pinSet: Boolean? = null
            var deviceLocked: Boolean? = null
            var method: Int? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { pinSet = reader.readBool(); true }
                    2 -> { deviceLocked = reader.readBool(); true }
                    3 -> { method = reader.readInt32(); true }
                    else -> false
                }
            }
            return DevicePinStatusResponse(pinSet, deviceLocked, method)
        }
    }
}

data class BatteryStatusResponse(
    val chargerPlugged: Boolean?,
    val batteryLevel: Long?,
    val combinedBatteryLevel: Long?,
    val chargingStatus: Int?,
) {
    companion object {
        fun decode(data: ByteArray): BatteryStatusResponse {
            var chargerPlugged: Boolean? = null
            var batteryLevel: Long? = null
            var combinedBatteryLevel: Long? = null
            var chargingStatus: Int? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { chargerPlugged = reader.readBool(); true }
                    2 -> { batteryLevel = reader.readUInt64(); true }
                    3 -> { combinedBatteryLevel = reader.readUInt64(); true }
                    4 -> { chargingStatus = reader.readInt32(); true }
                    else -> false
                }
            }
            return BatteryStatusResponse(chargerPlugged, batteryLevel, combinedBatteryLevel, chargingStatus)
        }
    }
}

data class FeatureAvailabilityResponse(
    val chromecastAvailable: Boolean?,
    val multiUserAvailable: Boolean?,
    val manualOtaVersion: Int?,
    val chromecastNativeReceiverAvailable: Boolean?,
    val tourGuideV2Available: Boolean?,
) {
    companion object {
        fun decode(data: ByteArray): FeatureAvailabilityResponse {
            var chromecast: Boolean? = null
            var multiUser: Boolean? = null
            var manualOta: Int? = null
            var chromecastNative: Boolean? = null
            var tourGuide: Boolean? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { chromecast = reader.readBool(); true }
                    11 -> { multiUser = reader.readBool(); true }
                    12 -> { manualOta = reader.readInt32(); true }
                    13 -> { chromecastNative = reader.readBool(); true }
                    14 -> { tourGuide = reader.readBool(); true }
                    else -> false
                }
            }
            return FeatureAvailabilityResponse(chromecast, multiUser, manualOta, chromecastNative, tourGuide)
        }
    }
}

data class OtaStatusResponse(
    val status: Int?,
    val updatePercent: Int?,
    val errorCode: Int?,
    val internalErrorCode: Int?,
    val errorMessage: String?,
) {
    companion object {
        fun decode(data: ByteArray): OtaStatusResponse {
            var status: Int? = null
            var updatePercent: Int? = null
            var errorCode: Int? = null
            var internalErrorCode: Int? = null
            var errorMessage: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { status = reader.readInt32(); true }
                    2 -> { updatePercent = reader.readUInt32(); true }
                    3 -> { errorCode = reader.readInt32(); true }
                    4 -> { internalErrorCode = reader.readInt32(); true }
                    5 -> { errorMessage = reader.readString(); true }
                    else -> false
                }
            }
            return OtaStatusResponse(status, updatePercent, errorCode, internalErrorCode, errorMessage)
        }
    }
}

data class WifiScanResponse(
    val networks: List<WifiNetworkMessage>,
    val deviceMacAddress: String?,
) {
    companion object {
        fun decode(data: ByteArray): WifiScanResponse {
            val networks = mutableListOf<WifiNetworkMessage>()
            var deviceMacAddress: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { networks.add(WifiNetworkMessage.decode(reader.readBytes())); true }
                    2 -> { deviceMacAddress = reader.readString(); true }
                    else -> false
                }
            }
            return WifiScanResponse(networks, deviceMacAddress)
        }
    }
}

data class WifiStatusResponse(
    val enabled: Boolean?,
    val currentNetwork: WifiNetworkMessage?,
    val reachability: Int?,
    val storedNetworks: List<WifiNetworkMessage>,
) {
    companion object {
        fun decode(data: ByteArray): WifiStatusResponse {
            var enabled: Boolean? = null
            var currentNetwork: WifiNetworkMessage? = null
            var reachability: Int? = null
            val stored = mutableListOf<WifiNetworkMessage>()
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { enabled = reader.readBool(); true }
                    2 -> { currentNetwork = WifiNetworkMessage.decode(reader.readBytes()); true }
                    3 -> { reachability = reader.readInt32(); true }
                    4 -> { stored.add(WifiNetworkMessage.decode(reader.readBytes())); true }
                    else -> false
                }
            }
            return WifiStatusResponse(enabled, currentNetwork, reachability, stored)
        }
    }
}

data class BuildInfoResponse(
    val board: String? = null,
    val brand: String? = null,
    val device: String? = null,
    val display: String? = null,
    val fingerprint: String? = null,
    val hardware: String? = null,
    val id: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val product: String? = null,
    val serial: String? = null,
    val type: String? = null,
    val baseOsVersion: String? = null,
    val versionIncremental: String? = null,
    val versionRelease: String? = null,
    val securityPatch: String? = null,
) {
    companion object {
        fun decode(data: ByteArray): BuildInfoResponse {
            var board: String? = null
            var brand: String? = null
            var device: String? = null
            var display: String? = null
            var fingerprint: String? = null
            var hardware: String? = null
            var id: String? = null
            var manufacturer: String? = null
            var model: String? = null
            var product: String? = null
            var serial: String? = null
            var type: String? = null
            var baseOsVersion: String? = null
            var versionIncremental: String? = null
            var versionRelease: String? = null
            var securityPatch: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { board = reader.readString(); true }
                    3 -> { brand = reader.readString(); true }
                    4 -> { device = reader.readString(); true }
                    5 -> { display = reader.readString(); true }
                    6 -> { fingerprint = reader.readString(); true }
                    7 -> { hardware = reader.readString(); true }
                    9 -> { id = reader.readString(); true }
                    10 -> { manufacturer = reader.readString(); true }
                    11 -> { model = reader.readString(); true }
                    12 -> { product = reader.readString(); true }
                    13 -> { serial = reader.readString(); true }
                    16 -> { type = reader.readString(); true }
                    31 -> { baseOsVersion = reader.readString(); true }
                    33 -> { versionIncremental = reader.readString(); true }
                    34 -> { versionRelease = reader.readString(); true }
                    35 -> { securityPatch = reader.readString(); true }
                    else -> false
                }
            }
            return BuildInfoResponse(
                board, brand, device, display, fingerprint, hardware, id, manufacturer,
                model, product, serial, type, baseOsVersion, versionIncremental, versionRelease, securityPatch,
            )
        }
    }
}

data class DeviceStatusResponse(
    val batteryLevel: Int? = null,
    val chargerConnected: Boolean? = null,
    val charging: Boolean? = null,
    val wifiEnabled: Boolean? = null,
    val wifiConfigured: Boolean? = null,
    val wifiConnected: Boolean? = null,
    val wifiOculusReachable: Boolean? = null,
    val wifiIpAddress: String? = null,
    val wifiDeviceName: String? = null,
    val otaAvailable: Boolean? = null,
    val otaReady: Boolean? = null,
    val headsetUpdatePercent: Int? = null,
    val pinConfigured: Boolean? = null,
    val pinLocked: Boolean? = null,
    val horizonLoggedIn: Boolean? = null,
    val horizonMetaLoggedIn: Boolean? = null,
    val developerMode: Boolean? = null,
    val adbEnabled: Boolean? = null,
    val systemSoftwareLocked: Boolean? = null,
    val hswCompleted: Boolean? = null,
    val nuxCompleted: Boolean? = null,
    val nuxStatusCode: Int? = null,
    val nuxTwfActive: Boolean? = null,
    val headsetStateCode: Int? = null,
    val provisionTypeCode: Int? = null,
    val serial: String? = null,
    val deviceId: String? = null,
) {
    companion object {
        fun decode(data: ByteArray): DeviceStatusResponse {
            var batteryLevel: Int? = null
            var chargerConnected: Boolean? = null
            var charging: Boolean? = null
            var wifiEnabled: Boolean? = null
            var wifiConfigured: Boolean? = null
            var wifiConnected: Boolean? = null
            var wifiOculusReachable: Boolean? = null
            var wifiIpAddress: String? = null
            var wifiDeviceName: String? = null
            var otaAvailable: Boolean? = null
            var otaReady: Boolean? = null
            var headsetUpdatePercent: Int? = null
            var pinConfigured: Boolean? = null
            var pinLocked: Boolean? = null
            var horizonLoggedIn: Boolean? = null
            var horizonMetaLoggedIn: Boolean? = null
            var developerMode: Boolean? = null
            var adbEnabled: Boolean? = null
            var systemSoftwareLocked: Boolean? = null
            var hswCompleted: Boolean? = null
            var nuxCompleted: Boolean? = null
            var nuxStatusCode: Int? = null
            var nuxTwfActive: Boolean? = null
            var headsetStateCode: Int? = null
            var provisionTypeCode: Int? = null
            var serial: String? = null
            var deviceId: String? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { batteryLevel = reader.readUInt32(); true }
                    2 -> { chargerConnected = reader.readBool(); true }
                    4 -> { charging = reader.readBool(); true }
                    11 -> { wifiEnabled = reader.readBool(); true }
                    12 -> { wifiConfigured = reader.readBool(); true }
                    13 -> { wifiConnected = reader.readBool(); true }
                    14 -> { wifiOculusReachable = reader.readBool(); true }
                    15 -> { wifiIpAddress = reader.readString(); true }
                    16 -> { wifiDeviceName = reader.readString(); true }
                    31 -> { otaAvailable = reader.readBool(); true }
                    32 -> { otaReady = reader.readBool(); true }
                    33 -> { headsetUpdatePercent = reader.readUInt32(); true }
                    41 -> { pinConfigured = reader.readBool(); true }
                    42 -> { pinLocked = reader.readBool(); true }
                    51 -> { horizonLoggedIn = reader.readBool(); true }
                    52 -> { horizonMetaLoggedIn = reader.readBool(); true }
                    61 -> { developerMode = reader.readBool(); true }
                    62 -> { adbEnabled = reader.readBool(); true }
                    63 -> { systemSoftwareLocked = reader.readBool(); true }
                    71 -> { hswCompleted = reader.readBool(); true }
                    72 -> { nuxCompleted = reader.readBool(); true }
                    73 -> { nuxStatusCode = reader.readInt32(); true }
                    74 -> { nuxTwfActive = reader.readBool(); true }
                    81 -> { headsetStateCode = reader.readInt32(); true }
                    91 -> { provisionTypeCode = reader.readInt32(); true }
                    92 -> { serial = reader.readString(); true }
                    93 -> { deviceId = reader.readString(); true }
                    else -> false
                }
            }
            return DeviceStatusResponse(
                batteryLevel, chargerConnected, charging, wifiEnabled, wifiConfigured, wifiConnected,
                wifiOculusReachable, wifiIpAddress, wifiDeviceName, otaAvailable, otaReady, headsetUpdatePercent,
                pinConfigured, pinLocked, horizonLoggedIn, horizonMetaLoggedIn, developerMode, adbEnabled,
                systemSoftwareLocked, hswCompleted, nuxCompleted, nuxStatusCode, nuxTwfActive, headsetStateCode,
                provisionTypeCode, serial, deviceId,
            )
        }
    }
}
