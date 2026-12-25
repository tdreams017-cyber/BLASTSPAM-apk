package com.example.admin.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AdminDao {
    @Query("SELECT * FROM observed_users ORDER BY lastSeenAt DESC")
    fun observeUsers(): Flow<List<ObservedUserEntity>>

    @Query("SELECT * FROM observed_users WHERE sessionNonce = :nonce LIMIT 1")
    suspend fun getUser(nonce: String): ObservedUserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: ObservedUserEntity)

    @Query("SELECT * FROM private_room_links ORDER BY lastActivityAt DESC")
    fun observePrivateLinks(): Flow<List<PrivateRoomLinkEntity>>

    @Query("SELECT * FROM private_room_links WHERE roomId = :roomId LIMIT 1")
    suspend fun getPrivateLink(roomId: String): PrivateRoomLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrivateLink(link: PrivateRoomLinkEntity)

    @Query("SELECT * FROM user_events WHERE sessionNonce = :nonce ORDER BY timestamp DESC")
    fun observeUserEvents(nonce: String): Flow<List<UserEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUserEvent(event: UserEventEntity)

    @Query("SELECT * FROM admin_dms WHERE targetSessionNonce = :nonce ORDER BY timestamp ASC")
    fun observeDmsForUser(nonce: String): Flow<List<AdminDmEntity>>

    @Query("SELECT * FROM admin_dms WHERE dispatched = 0 ORDER BY timestamp ASC")
    suspend fun getQueuedDms(): List<AdminDmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDm(dm: AdminDmEntity)

    @Query("UPDATE admin_dms SET dispatched = 1 WHERE dmId = :dmId")
    suspend fun markDmDispatched(dmId: String)

    @Query("DELETE FROM observed_users")
    suspend fun clearUsers()

    @Query("DELETE FROM private_room_links")
    suspend fun clearLinks()

    @Query("DELETE FROM user_events")
    suspend fun clearEvents()
}

@Database(
    entities = [
        ObservedUserEntity::class,
        PrivateRoomLinkEntity::class,
        UserEventEntity::class,
        AdminDmEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AdminDatabase : RoomDatabase() {
    abstract fun adminDao(): AdminDao

    companion object {
        fun create(context: Context): AdminDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AdminDatabase::class.java,
                "blast_spam_admin.db",
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
