package com.myquest.data.adb

import com.myquest.protocol.proto.AdbPairingInfoResponse
import com.myquest.protocol.proto.AdbStatusResponse

data class AdbPairingInstructions(
    val pairCommand: String,
    val connectCommand: String?,
) {
    companion object {
        fun from(info: AdbPairingInfoResponse): AdbPairingInstructions? {
            if (!info.canPair) return null
            return AdbPairingInstructions(
                pairCommand = "adb pair ${info.host}:${info.pairingPort} ${info.pairingCode}",
                connectCommand = info.connectPort?.takeIf { it > 0 }?.let { "adb connect ${info.host}:$it" },
            )
        }
    }
}

data class AdbConnectInstructions(val connectCommand: String?) {
    companion object {
        fun from(status: AdbStatusResponse): AdbConnectInstructions {
            val endpoint = status.ipAddress?.let { ip ->
                status.port?.let { port -> "$ip:$port" }
            }
            return AdbConnectInstructions(endpoint?.let { "adb connect $it" })
        }
    }
}
