package com.myquest.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PairedHeadsetDao {

    @Query("SELECT * FROM paired_headsets ORDER BY lastConnectedEpochMs DESC")
    fun observeAll(): Flow<List<PairedHeadset>>

    @Query("SELECT * FROM paired_headsets ORDER BY lastConnectedEpochMs DESC")
    suspend fun getAll(): List<PairedHeadset>

    @Query("SELECT * FROM paired_headsets WHERE address = :address LIMIT 1")
    suspend fun findByAddress(address: String): PairedHeadset?

    @Upsert
    suspend fun upsert(headset: PairedHeadset)

    @Delete
    suspend fun delete(headset: PairedHeadset)

    @Query("DELETE FROM paired_headsets WHERE address = :address")
    suspend fun deleteByAddress(address: String)
}
