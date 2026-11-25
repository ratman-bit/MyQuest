package com.myquest.data

import android.content.Context
import com.myquest.data.db.MyQuestDatabase
import com.myquest.data.db.PairedHeadset
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.profile.QuestModel
import com.myquest.util.Hex
import kotlinx.coroutines.flow.Flow

class HeadsetRepository(context: Context) {

    private val dao = MyQuestDatabase.get(context).pairedHeadsetDao()

    fun observeAll(): Flow<List<PairedHeadset>> = dao.observeAll()

    suspend fun find(address: String): PairedHeadset? = dao.findByAddress(address)

    suspend fun deviceKeyFor(address: String): ByteArray? =
        dao.findByAddress(address)?.deviceKeyHex?.let { Hex.decodeOrNull(it) }

    suspend fun devicePinFor(address: String): String? = dao.findByAddress(address)?.devicePin

    suspend fun certificateHashFor(address: String): ByteArray? =
        dao.findByAddress(address)?.certificateHashHex?.let { Hex.decodeOrNull(it) }

    fun generateDeviceKey(): ByteArray = QuestCrypto.randomBytes(32)

    suspend fun rememberBeforeConnect(
        address: String,
        name: String?,
        model: QuestModel,
        deviceKey: ByteArray,
        devicePin: String?,
    ): PairedHeadset {
        val existing = dao.findByAddress(address)
        val now = System.currentTimeMillis()
        val record = (existing ?: PairedHeadset(
            address = address,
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
        val existing = dao.findByAddress(address) ?: return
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
        val existing = dao.findByAddress(address) ?: return
        dao.upsert(existing.copy(devicePin = devicePin))
    }

    suspend fun saveCredentials(
        address: String,
        name: String?,
        model: QuestModel,
        deviceKey: ByteArray?,
        devicePin: String?,
    ) {
        val existing = dao.findByAddress(address)
        val now = System.currentTimeMillis()
        val keyHex = deviceKey?.let { Hex.encode(it) }
            ?: existing?.deviceKeyHex
            ?: Hex.encode(generateDeviceKey())
        val base = existing ?: PairedHeadset(
            address = address,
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

    suspend fun forget(address: String) = dao.deleteByAddress(address)
}
