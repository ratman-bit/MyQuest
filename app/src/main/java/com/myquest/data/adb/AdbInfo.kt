package com.myquest.data.adb

import com.myquest.protocol.proto.AdbPairingInfoResponse
import kotlinx.coroutines.delay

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

data class ResolvedAdbPairing(
    val info: AdbPairingInfoResponse,
    val fallbackConnectPort: Int? = null,
) {
    val preferredConnectPort: Int?
        get() = info.connectPort?.takeIf { it > 0 } ?: fallbackConnectPort?.takeIf { it > 0 }
}

suspend fun resolveWirelessPairing(
    readDetails: suspend () -> AdbPairingInfoResponse?,
    startPairing: suspend () -> AdbPairingInfoResponse,
    cachedConnectPort: Int? = null,
    pairingPolls: Int = 15,
    pairingPollDelayMs: Long = 1_000L,
    connectPortPolls: Int = 4,
    connectPortPollDelayMs: Long = 500L,
    sleep: suspend (Long) -> Unit = ::delay,
): ResolvedAdbPairing? {
    val priorPort = readDetails()?.connectPort?.takeIf { it > 0 }
    var info = startPairing()
    var attempts = 0
    while (!info.canPair && attempts < pairingPolls) {
        sleep(pairingPollDelayMs)
        info = readDetails() ?: info
        attempts++
    }
    if (!info.canPair) return null
    var portAttempts = 0
    while ((info.connectPort ?: 0) <= 0 && portAttempts < connectPortPolls) {
        sleep(connectPortPollDelayMs)
        val updated = readDetails()
        if (updated != null && updated.canPair) {
            info = updated
        } else if (updated != null && (updated.connectPort ?: 0) > 0) {
            info = info.copy(connectPort = updated.connectPort)
        }
        portAttempts++
    }
    val freshPort = info.connectPort?.takeIf { it > 0 }
    val fallbackPort = if (freshPort == null) {
        priorPort ?: cachedConnectPort?.takeIf { it > 0 }
    } else {
        null
    }
    return ResolvedAdbPairing(info = info, fallbackConnectPort = fallbackPort)
}
