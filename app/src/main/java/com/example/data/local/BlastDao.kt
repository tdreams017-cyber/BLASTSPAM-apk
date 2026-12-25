package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import kotlinx.coroutines.flow.Flow

class BlastTypeConverters {
    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType =
        runCatching { MessageType.valueOf(value) }.getOrDefault(MessageType.TEXT)

    @TypeConverter
    fun fromMessageStatus(value: MessageStatus): String = value.name

    @TypeConverter
    fun toMessageStatus(value: String): MessageStatus =
        runCatching { MessageStatus.valueOf(value) }.getOrDefault(MessageStatus.SENT)
}

@Dao
interface BlastDao {
    @Query("SELECT * FROM rooms ORDER BY isPublic DESC, lastActivityAt DESC")
    fun observeRooms(): Flow<List<RoomEntity>>

    @Query("SELECT * FROM rooms WHERE id = :roomId LIMIT 1")
    suspend fun getRoom(roomId: String): RoomEntity?

    @Query("SELECT * FROM rooms")
    suspend fun getAllRooms(): List<RoomEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRoomIfAbsent(room: RoomEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoom(room: RoomEntity)

    @Query("UPDATE rooms SET isMuted = :muted WHERE id = :roomId")
    suspend fun setRoomMuted(roomId: String, muted: Boolean)

    @Query("UPDATE rooms SET disappearSeconds = :seconds WHERE id = :roomId")
    suspend fun setRoomDisappearSeconds(roomId: String, seconds: Long)

    @Query("UPDATE rooms SET unreadCount = 0 WHERE id = :roomId")
    suspend fun clearUnreadCount(roomId: String)

    @Query("UPDATE rooms SET lastMessagePreview = :preview, lastActivityAt = :timestamp, unreadCount = unreadCount + :unreadDelta WHERE id = :roomId")
    suspend fun updateRoomActivity(roomId: String, preview: String, timestamp: Long, unreadDelta: Int)

    @Query("DELETE FROM rooms WHERE id = :roomId")
    suspend fun deleteRoom(roomId: String)

    @Query("SELECT * FROM messages WHERE roomId = :roomId ORDER BY timestamp ASC")
    fun observeMessages(roomId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE messageId = :messageId LIMIT 1")
    suspend fun getMessage(messageId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE roomId = :roomId AND isDeleted = 0 ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(roomId: String, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE isOutgoing = 1 AND status = 'SENDING' ORDER BY timestamp ASC")
    suspend fun getPendingOutgoingMessages(): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessageIfAbsent(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("UPDATE messages SET status = :status WHERE messageId = :messageId")
    suspend fun updateMessageStatus(messageId: String, status: MessageStatus)

    @Query("UPDATE messages SET text = :newText, isEdited = 1 WHERE messageId = :messageId AND isDeleted = 0")
    suspend fun editMessageText(messageId: String, newText: String)

    @Query("UPDATE messages SET isDeleted = 1, text = '', mediaLocalPath = NULL, stickerId = NULL WHERE messageId = :messageId")
    suspend fun markMessageDeleted(messageId: String)

    @Query("DELETE FROM messages WHERE messageId = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM messages WHERE roomId = :roomId")
    suspend fun deleteMessagesInRoom(roomId: String)

    @Query("DELETE FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :nowMs")
    suspend fun deleteExpiredMessages(nowMs: Long): Int
}
