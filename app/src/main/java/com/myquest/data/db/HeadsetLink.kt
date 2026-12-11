package com.myquest.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

@Entity(tableName = "headset_links")
data class HeadsetLink(
    @PrimaryKey val address: String,
    val primaryAddress: String,
    val lastUsedEpochMs: Long,
)

@Dao
interface HeadsetLinkDao {

    @Query("SELECT * FROM headset_links WHERE address = :address LIMIT 1")
    suspend fun find(address: String): HeadsetLink?

    @Query("SELECT * FROM headset_links WHERE primaryAddress = :primary ORDER BY lastUsedEpochMs DESC LIMIT 1")
    suspend fun latestFor(primary: String): HeadsetLink?

    @Upsert
    suspend fun upsert(link: HeadsetLink)

    @Query("UPDATE headset_links SET primaryAddress = :to WHERE primaryAddress = :from")
    suspend fun repoint(from: String, to: String)

    @Query("DELETE FROM headset_links WHERE primaryAddress = :primary")
    suspend fun deleteFor(primary: String)
}
