package com.myquest.protocol.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class DiscoveredHeadset(
    val address: String,
    val name: String?,
    val rssi: Int,
    val advertisesCompanionService: Boolean,
) {
    val looksLikeQuest: Boolean
        get() = advertisesCompanionService ||
            (name?.let { it.contains("quest", true) || it.contains("oculus", true) } ?: false)
}

class QuestScanner(private val context: Context) {

    private val adapter by lazy {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }

    @SuppressLint("MissingPermission")
    fun scan(onlyQuests: Boolean = true): Flow<DiscoveredHeadset> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close()
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                emit(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::emit)
            }

            private fun emit(result: ScanResult) {
                val advertises = result.scanRecord
                    ?.serviceUuids
                    ?.any { it.uuid == BleConstants.SERVICE_UUID } ?: false
                val headset = DiscoveredHeadset(
                    address = result.device.address,
                    name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull(),
                    rssi = result.rssi,
                    advertisesCompanionService = advertises,
                )
                if (!onlyQuests || headset.looksLikeQuest) {
                    trySend(headset)
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(emptyList<ScanFilter>(), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }
}
