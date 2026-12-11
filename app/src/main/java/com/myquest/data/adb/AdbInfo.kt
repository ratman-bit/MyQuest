package com.myquest.data.adb

import com.myquest.protocol.proto.AdbPairingInfoResponse

data class AdbPairingInstructions(
    val host: String,
    val pairingPort: Int,
    val pairCommand: String,
    val connectCommand: String?,
) {
    fun withConnectPort(port: Int): AdbPairingInstructions = copy(connectCommand = "adb connect $host:$port")

    companion object {
        fun from(info: AdbPairingInfoResponse): AdbPairingInstructions? {
            val host = info.host
            val port = info.pairingPort
            if (!info.canPair || host == null || port == null) return null
            val base = AdbPairingInstructions(
                host = host,
                pairingPort = port,
                pairCommand = "adb pair $host:$port ${info.pairingCode}",
                connectCommand = null,
            )
            val connectPort = info.connectPort?.takeIf { it > 0 } ?: return base
            return base.withConnectPort(connectPort)
        }
    }
}
