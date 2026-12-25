package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [RoomEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(BlastTypeConverters::class)
abstract class BlastDatabase : RoomDatabase() {
    abstract fun blastDao(): BlastDao

    companion object {
        const val PUBLIC_ROOM_ID = "public"

        fun create(context: Context): BlastDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                BlastDatabase::class.java,
                "blast_spam.db",
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
