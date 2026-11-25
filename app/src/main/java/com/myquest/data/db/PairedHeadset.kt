package com.myquest.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "paired_headsets")
data class PairedHeadset(
    @PrimaryKey val address: String,
    val name: String?,
    val model: String,
    val serial: String?,
    val deviceKeyHex: String,
    val certificateHashHex: String?,
    val devicePin: String?,
    val firmwareLabel: String?,
    val lastConnectedEpochMs: Long,
    val createdEpochMs: Long,
)
