package com.myquest.protocol.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.myquest.protocol.client.QuestDisconnectedException
import com.myquest.protocol.client.QuestProtocolException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

@SuppressLint("MissingPermission")
class QuestGatt(
    private val context: Context,
    private val device: BluetoothDevice,
) {

    private val transactionMutex = Mutex()

    private var gatt: BluetoothGatt? = null
    private var characteristic: BluetoothGattCharacteristic? = null

    @Volatile private var connectDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var writeDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var readDeferred: CompletableDeferred<ByteArray>? = null
    @Volatile private var closed = false

    val deviceAddress: String get() = device.address

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> gatt.discoverServices()
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val cause = QuestDisconnectedException()
                    connectDeferred?.completeExceptionally(cause)
                    writeDeferred?.completeExceptionally(cause)
                    readDeferred?.completeExceptionally(cause)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                connectDeferred?.completeExceptionally(QuestProtocolException("Service discovery failed ($status)"))
                return
            }
            val service = gatt.getService(BleConstants.SERVICE_UUID)
            val char = service?.getCharacteristic(BleConstants.CHARACTERISTIC_UUID)
            if (char == null) {
                connectDeferred?.completeExceptionally(QuestProtocolException("Companion service not found"))
                return
            }
            char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            characteristic = char
            connectDeferred?.complete(Unit)
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                writeDeferred?.complete(Unit)
            } else {
                writeDeferred?.completeExceptionally(QuestProtocolException("Characteristic write failed ($status)"))
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION")
            completeRead(characteristic.value, status)
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            completeRead(value, status)
        }

        private fun completeRead(value: ByteArray?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && value != null) {
                readDeferred?.complete(value)
            } else {
                readDeferred?.completeExceptionally(QuestProtocolException("Characteristic read failed ($status)"))
            }
        }
    }

    suspend fun connect(timeoutMs: Long = 20_000L) {
        val deferred = CompletableDeferred<Unit>()
        connectDeferred = deferred
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) throw QuestProtocolException("Unable to open GATT connection")
        withTimeout(timeoutMs) { deferred.await() }
    }

    suspend fun transact(
        packet: ByteArray,
        timeoutMs: Long = 15_000L,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray = transactionMutex.withLock {
        if (closed) throw QuestDisconnectedException()
        writeAll(packet, timeoutMs)
        readAll(timeoutMs, responseBudgetMs)
    }

    suspend fun receive(
        timeoutMs: Long = 15_000L,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray = transactionMutex.withLock {
        if (closed) throw QuestDisconnectedException()
        readAll(timeoutMs, responseBudgetMs)
    }

    private suspend fun writeAll(packet: ByteArray, timeoutMs: Long) {
        var offset = 0
        var sequence = 0
        while (offset < packet.size) {
            val dataLength = minOf(BleConstants.CHUNK_DATA_SIZE, packet.size - offset)
            val isFinal = offset + dataLength >= packet.size
            val chunk = ByteArray(dataLength + 2)
            val high = (sequence ushr 8) and 0x7f
            chunk[0] = (high or if (isFinal) BleConstants.FINAL_CHUNK_FLAG else 0).toByte()
            chunk[1] = (sequence and 0xff).toByte()
            System.arraycopy(packet, offset, chunk, 2, dataLength)
            awaitWrite(chunk, timeoutMs)
            offset += dataLength
            sequence++
        }
    }

    private suspend fun readAll(timeoutMs: Long, responseBudgetMs: Long): ByteArray {
        val incoming = ByteArrayOutputStream()
        var expectedSequence = 0
        val idleDeadline = System.nanoTime() + responseBudgetMs * 1_000_000L
        while (true) {
            val value = awaitRead(timeoutMs)
            val notReady = (value.size == 1 && (value[0].toInt() and 0xff) == 0xff) ||
                (expectedSequence == 0 && value.size == 4 &&
                    (value[0].toInt() and 0xff) == 0x2d && (value[1].toInt() and 0xff) == 0x2d)
            if (notReady) {
                if (System.nanoTime() > idleDeadline) {
                    throw QuestProtocolException("Headset did not return a response in time")
                }
                delay(POLL_DELAY_MS)
                continue
            }
            if (value.size < 3) throw QuestProtocolException("Malformed response chunk")
            val sequence = ((value[0].toInt() and 0x7f) shl 8) or (value[1].toInt() and 0xff)
            if (sequence != expectedSequence) throw QuestProtocolException("Out-of-order response chunk")
            incoming.write(value, 2, value.size - 2)
            expectedSequence++
            if (value[0].toInt() and BleConstants.FINAL_CHUNK_FLAG != 0) break
        }
        return incoming.toByteArray()
    }

    private suspend fun awaitWrite(value: ByteArray, timeoutMs: Long) {
        val char = characteristic ?: throw QuestProtocolException("Not connected")
        val activeGatt = gatt ?: throw QuestProtocolException("Not connected")
        val deferred = CompletableDeferred<Unit>()
        writeDeferred = deferred
        @Suppress("DEPRECATION")
        run {
            char.value = value
            if (!activeGatt.writeCharacteristic(char)) {
                throw QuestProtocolException("writeCharacteristic returned false")
            }
        }
        withTimeout(timeoutMs) { deferred.await() }
    }

    private suspend fun awaitRead(timeoutMs: Long): ByteArray {
        val char = characteristic ?: throw QuestProtocolException("Not connected")
        val activeGatt = gatt ?: throw QuestProtocolException("Not connected")
        val deferred = CompletableDeferred<ByteArray>()
        readDeferred = deferred
        if (!activeGatt.readCharacteristic(char)) {
            throw QuestProtocolException("readCharacteristic returned false")
        }
        return withTimeout(timeoutMs) { deferred.await() }
    }

    fun close() {
        closed = true
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        characteristic = null
        val cause = QuestDisconnectedException("Connection closed")
        connectDeferred?.completeExceptionally(cause)
        writeDeferred?.completeExceptionally(cause)
        readDeferred?.completeExceptionally(cause)
    }

    private companion object {
        const val POLL_DELAY_MS = 15L
    }
}
