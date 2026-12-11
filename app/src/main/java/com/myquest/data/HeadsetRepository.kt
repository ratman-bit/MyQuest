package com.myquest.data

import android.content.Context
import com.myquest.data.db.HeadsetLink
import com.myquest.data.db.MyQuestDatabase
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.profile.QuestModel
import com.myquest.util.Hex
import kotlinx.coroutines.flow.Flow

class HeadsetRepository(context: Context) {

    private val database = MyQuestDatabase.get(context)
    private val dao = database.pairedHeadsetDao()
    private val links = database.headsetLinkDao()

    private suspend fun primaryOf(address: String): String = links.find(address)?.primaryAddress ?: address

    private fun sameSerial(first: String?, second: String?): Boolean {
        val a = first?.trim()?.uppercase().orEmpty()
        val b = second?.trim()?.uppercase().orEmpty()
        if (a.length < MIN_SERIAL_LENGTH || b.length < MIN_SERIAL_LENGTH) return false
        return a == b || a.startsWith(b) || b.startsWith(a) || a.endsWith(b) || b.endsWith(a)
    }

    suspend fun linkToSavedBySerial(address: String, serial: String?): PairedHeadset? {
        if (serial.isNullOrBlank()) return null
        if (dao.findByAddress(primaryOf(address)) != null) return null
        val saved = dao.getAll().firstOrNull { sameSerial(it.serial, serial) } ?: return null
        links.upsert(HeadsetLink(address, saved.address, System.currentTimeMillis()))
        return saved
    }

    suspend fun markUsed(address: String) {
        val primary = primaryOf(address)
        if (dao.findByAddress(primary) == null) return
        links.upsert(HeadsetLink(address, primary, System.currentTimeMillis()))
    }

    suspend fun connectAddressFor(address: String): String {
        val primary = primaryOf(address)
        return links.latestFor(primary)?.address ?: address
    }

    suspend fun mergeDuplicatesBySerial(): Int {
        var merged = 0
        val remaining = dao.getAll().filter { !it.serial.isNullOrBlank() }.toMutableList()
        while (remaining.isNotEmpty()) {
            val keep = remaining.removeAt(0)
            val duplicates = remaining.filter { sameSerial(it.serial, keep.serial) }
            remaining.removeAll(duplicates)
            for (other in duplicates) {
                links.repoint(other.address, keep.address)
                links.upsert(HeadsetLink(other.address, keep.address, other.lastConnectedEpochMs))
                dao.deleteByAddress(other.address)
                merged++
            }
        }
        return merged
    }

    fun observeAll(): Flow<List<PairedHeadset>> = dao.observeAll()

    suspend fun find(address: String): PairedHeadset? = dao.findByAddress(primaryOf(address))

    suspend fun deviceKeyFor(address: String): ByteArray? =
        dao.findByAddress(primaryOf(address))?.deviceKeyHex?.let { Hex.decodeOrNull(it) }

    suspend fun devicePinFor(address: String): String? = dao.findByAddress(primaryOf(address))?.devicePin

    suspend fun certificateHashFor(address: String): ByteArray? =
        dao.findByAddress(primaryOf(address))?.certificateHashHex?.let { Hex.decodeOrNull(it) }

    fun generateDeviceKey(): ByteArray = QuestCrypto.randomBytes(32)

    suspend fun rememberBeforeConnect(
        address: String,
        name: String?,
        model: QuestModel,
        deviceKey: ByteArray,
        devicePin: String?,
    ): PairedHeadset {
        val existing = dao.findByAddress(primaryOf(address))
        val now = System.currentTimeMillis()
        val record = (existing ?: PairedHeadset(
            address = primaryOf(address),
            name = name,
            model = model.name,
            serial = null,
            deviceKeyHex = Hex.encode(deviceKey),
            certificateHashHex = null,
            devicePin = devicePin,
            firmwareLabel = null,
            lastConnectedEpochMs = now,
            createdEpochMs = now,
        )).copy(
            name = name ?: existing?.name,
            devicePin = devicePin ?: existing?.devicePin,
        )
        dao.upsert(record)
        return record
    }

    suspend fun updateAfterConnect(
        address: String,
        name: String?,
        model: QuestModel,
        serial: String?,
        certificateHash: ByteArray?,
        firmwareLabel: String?,
    ) {
        val existing = dao.findByAddress(primaryOf(address)) ?: return
        dao.upsert(
            existing.copy(
                name = name ?: existing.name,
                model = model.name,
                serial = serial ?: existing.serial,
                certificateHashHex = certificateHash?.let { Hex.encode(it) } ?: existing.certificateHashHex,
                firmwareLabel = firmwareLabel ?: existing.firmwareLabel,
                lastConnectedEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateDevicePin(address: String, devicePin: String?) {
        val existing = dao.findByAddress(primaryOf(address)) ?: return
        dao.upsert(existing.copy(devicePin = devicePin))
    }

    suspend fun saveCredentials(
        address: String,
        name: String?,
        model: QuestModel,
        deviceKey: ByteArray?,
        devicePin: String?,
    ) {
        val existing = dao.findByAddress(primaryOf(address))
        val now = System.currentTimeMillis()
        val keyHex = deviceKey?.let { Hex.encode(it) }
            ?: existing?.deviceKeyHex
            ?: Hex.encode(generateDeviceKey())
        val base = existing ?: PairedHeadset(
            address = primaryOf(address),
            name = name,
            model = model.name,
            serial = null,
            deviceKeyHex = keyHex,
            certificateHashHex = null,
            devicePin = devicePin,
            firmwareLabel = null,
            lastConnectedEpochMs = now,
            createdEpochMs = now,
        )
        dao.upsert(
            base.copy(
                name = name ?: base.name,
                model = if (model != QuestModel.Unknown) model.name else base.model,
                deviceKeyHex = keyHex,
                devicePin = devicePin ?: base.devicePin,
            ),
        )
    }

    suspend fun forget(address: String) {
        val primary = primaryOf(address)
        links.deleteFor(primary)
        dao.deleteByAddress(primary)
    }

    private companion object {
        const val MIN_SERIAL_LENGTH = 6
    }
}
