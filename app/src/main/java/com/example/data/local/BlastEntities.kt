package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageType {
    TEXT,
    IMAGE,
    VIDEO,
    VOICE,
    FILE,
    STICKER,
    SYSTEM,
}

enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED,
}

@Entity(tableName = "rooms")
data class RoomEntity(
    @PrimaryKey val id: String,
    val isPublic: Boolean,
    val inviteKeyBase64: String? = null,
    val isMuted: Boolean = false,
    val disappearSeconds: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val lastMessagePreview: String = "",
    val lastActivityAt: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["roomId", "timestamp"]),
        Index(value = ["expiresAt"]),
    ],
)
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val roomId: String,
    val type: MessageType,
    val text: String = "",
    val mediaLocalPath: String? = null,
    val mediaMime: String? = null,
    val mediaFileName: String? = null,
    val mediaSizeBytes: Long = 0L,
    val audioDurationMs: Long = 0L,
    val stickerId: String? = null,
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val isOutgoing: Boolean,
    val status: MessageStatus,
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val isForwarded: Boolean = false,
    val editSecret: String? = null,
    val editSecretHash: String? = null,
    val timestamp: Long,
    val expiresAt: Long? = null,
)
