package com.myquest.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PairedHeadset::class], version = 1, exportSchema = false)
abstract class MyQuestDatabase : RoomDatabase() {

    abstract fun pairedHeadsetDao(): PairedHeadsetDao

    companion object {
        @Volatile
        private var instance: MyQuestDatabase? = null

        fun get(context: Context): MyQuestDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MyQuestDatabase::class.java,
                    "myquest.db",
                ).build().also { instance = it }
            }
    }
}
