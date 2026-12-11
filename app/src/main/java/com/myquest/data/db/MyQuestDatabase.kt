package com.myquest.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PairedHeadset::class, HeadsetLink::class], version = 2, exportSchema = false)
abstract class MyQuestDatabase : RoomDatabase() {

    abstract fun pairedHeadsetDao(): PairedHeadsetDao

    abstract fun headsetLinkDao(): HeadsetLinkDao

    companion object {
        @Volatile
        private var instance: MyQuestDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `headset_links` (" +
                        "`address` TEXT NOT NULL, " +
                        "`primaryAddress` TEXT NOT NULL, " +
                        "`lastUsedEpochMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`address`))",
                )
            }
        }

        fun get(context: Context): MyQuestDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MyQuestDatabase::class.java,
                    "myquest.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
