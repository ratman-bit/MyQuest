package com.myquest.protocol.ble

import java.util.UUID

object BleConstants {
    val SERVICE_UUID: UUID = UUID.fromString("0000feb8-0000-1000-8000-00805f9b34fb")
    val CHARACTERISTIC_UUID: UUID = UUID.fromString("7a442881-509c-47fa-ac02-b06a37d9eb76")
    val STATUS_CHARACTERISTIC_UUID: UUID = UUID.fromString("7a442666-509c-47fa-ac02-b06a37d9eb76")
    val CLIENT_CONFIG_DESCRIPTOR: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val CHUNK_DATA_SIZE = 18
    const val FINAL_CHUNK_FLAG = 0x80
    const val RESPONSE_BUDGET_MS = 30_000L
}
