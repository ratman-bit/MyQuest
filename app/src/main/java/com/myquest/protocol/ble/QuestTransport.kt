package com.myquest.protocol.ble

interface QuestTransport {

    val deviceAddress: String

    val isOpen: Boolean

    suspend fun transact(packet: ByteArray, responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS): ByteArray

    suspend fun receive(responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS): ByteArray

    fun close()
}

fun interface QuestTransportFactory {
    suspend fun open(onLinkLost: () -> Unit): QuestTransport
}
