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
import com.myquest.util.DebugLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

@SuppressLint("MissingPermission")
class QuestGatt(
    private val context: Context,
    private val device: BluetoothDevice,
    private val onLinkLost: () -> Unit = {},
) : QuestTransport {

    private val transactionMutex = Mutex()

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var characteristic: BluetoothGattCharacteristic? = null

    @Volatile private var connectDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var writeDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var readDeferred: CompletableDeferred<ByteArray>? = null
    @Volatile private var closed = false
    @Volatile private var linkUp = false

    override val deviceAddress: String get() = device.address

    override val isOpen: Boolean get() = linkUp && !closed

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            DebugLog.d { "GATT state=$newState status=$status" }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS || !gatt.discoverServices()) {
                        linkDown("Bluetooth connection failed ($status)")
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> linkDown("Headset disconnected")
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
                connectDeferred?.completeExceptionally(
                    QuestProtocolException("This device does not offer the headset setup service"),
                )
                return
            }
            char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            characteristic = char
            linkUp = true
            connectDeferred?.complete(Unit)
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                writeDeferred?.complete(Unit)
            } else {
                linkUp = false
                writeDeferred?.completeExceptionally(QuestDisconnectedException("Bluetooth transfer failed ($status)"))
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
                linkUp = false
                readDeferred?.completeExceptionally(QuestDisconnectedException("Bluetooth transfer failed ($status)"))
            }
        }
    }

    private fun linkDown(reason: String) {
        val wasUp = linkUp
        linkUp = false
        val cause = QuestDisconnectedException(reason)
        connectDeferred?.completeExceptionally(cause)
        writeDeferred?.completeExceptionally(cause)
        readDeferred?.completeExceptionally(cause)
        if (wasUp && !closed) onLinkLost()
    }

    suspend fun connect(timeoutMs: Long = CONNECT_TIMEOUT_MS) {
        val deferred = CompletableDeferred<Unit>()
        connectDeferred = deferred
        try {
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                ?: throw QuestDisconnectedException("Bluetooth could not start a connection")
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: throw QuestDisconnectedException("The headset did not answer over Bluetooth")
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override suspend fun transact(packet: ByteArray, responseBudgetMs: Long): ByteArray = transactionMutex.withLock {
        if (!isOpen) throw QuestDisconnectedException()
        writeAll(packet)
        readAll(responseBudgetMs)
    }

    override suspend fun receive(responseBudgetMs: Long): ByteArray = transactionMutex.withLock {
        if (!isOpen) throw QuestDisconnectedException()
        readAll(responseBudgetMs)
    }

    private suspend fun writeAll(packet: ByteArray) {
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
            awaitWrite(chunk)
            offset += dataLength
            sequence++
        }
    }

    private suspend fun readAll(responseBudgetMs: Long): ByteArray {
        val incoming = ByteArrayOutputStream()
        var expectedSequence = 0
        val idleDeadline = System.nanoTime() + responseBudgetMs * 1_000_000L
        while (true) {
            val value = awaitRead()
            val notReady = (value.size == 1 && (value[0].toInt() and 0xff) == 0xff) ||
                (expectedSequence == 0 && value.size == 4 &&
                    (value[0].toInt() and 0xff) == 0x2d && (value[1].toInt() and 0xff) == 0x2d)
            if (notReady) {
                if (System.nanoTime() > idleDeadline) {
                    throw QuestProtocolException("The headset did not answer in time")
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

    private fun stalled(): QuestDisconnectedException {
        linkUp = false
        return QuestDisconnectedException()
    }

    private suspend fun awaitWrite(value: ByteArray) {
        val char = characteristic ?: throw stalled()
        val activeGatt = gatt ?: throw stalled()
        val deferred = CompletableDeferred<Unit>()
        writeDeferred = deferred
        @Suppress("DEPRECATION")
        val started = run {
            char.value = value
            activeGatt.writeCharacteristic(char)
        }
        if (!started) throw stalled()
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) { deferred.await() } ?: throw stalled()
    }

    private suspend fun awaitRead(): ByteArray {
        val char = characteristic ?: throw stalled()
        val activeGatt = gatt ?: throw stalled()
        val deferred = CompletableDeferred<ByteArray>()
        readDeferred = deferred
        if (!activeGatt.readCharacteristic(char)) throw stalled()
        return withTimeoutOrNull(OPERATION_TIMEOUT_MS) { deferred.await() } ?: throw stalled()
    }

    override fun close() {
        closed = true
        linkUp = false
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
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val OPERATION_TIMEOUT_MS = 10_000L
    }
}
