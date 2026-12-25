package com.example.admin.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "observed_users")
data class ObservedUserEntity(
    @PrimaryKey val sessionNonce: String,
    val adminUserId: String,
    val messageCount: Int = 0,
    val lastSeenAt: Long = System.currentTimeMillis(),
    val lastRoomId: String = "public",
    val lastMessageSnippet: String = "",
)

@Entity(tableName = "private_room_links")
data class PrivateRoomLinkEntity(
    @PrimaryKey val roomId: String,
    val isPublic: Boolean = false,
    val inviteUri: String? = null,
    val packetCount: Int = 0,
    val lastMessagePreview: String = "",
    val firstSeenAt: Long = System.currentTimeMillis(),
    val lastActivityAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "user_events",
    indices = [
        Index(value = ["sessionNonce", "timestamp"]),
        Index(value = ["roomId", "timestamp"]),
    ],
)
data class UserEventEntity(
    @PrimaryKey val eventId: String,
    val sessionNonce: String,
    val adminUserId: String,
    val roomId: String,
    val isPublicRoom: Boolean = true,
    val msgType: String,
    val previewText: String,
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val timestamp: Long,
)

@Entity(
    tableName = "admin_dms",
    indices = [Index(value = ["targetSessionNonce", "timestamp"])],
)
data class AdminDmEntity(
    @PrimaryKey val dmId: String,
    val targetSessionNonce: String,
    val targetAdminUserId: String,
    val text: String,
    val fromAdmin: Boolean = true,
    val dispatched: Boolean,
    val timestamp: Long,
)
