package com.example.data.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WireEnvelope(
    val v: Int = 1,
    val enc: Boolean = false,
    val ciphertext: String? = null,
    val event: BlastEvent? = null,
)

@JsonClass(generateAdapter = true)
data class BlastEvent(
    val kind: String,
    val sessionNonce: String,
    val messageId: String,
    val roomId: String,
    val msgType: String = "TEXT",
    val text: String? = null,
    val mediaBase64: String? = null,
    val mediaMime: String? = null,
    val mediaFileName: String? = null,
    val mediaSizeBytes: Long? = null,
    val audioDurationMs: Long? = null,
    val stickerId: String? = null,
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val isForwarded: Boolean? = null,
    val editSecret: String? = null,
    val editSecretHash: String? = null,
    val disappearSeconds: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val chunkTransferId: String? = null,
    val chunkIndex: Int? = null,
    val totalChunks: Int? = null,
    val chunkData: String? = null,
    val syncSince: Long? = null,
    val syncBatch: List<BlastEvent>? = null,
)

object EventKinds {
    const val CHAT = "CHAT"
    const val EDIT = "EDIT"
    const val DELETE = "DELETE"
    const val TYPING = "TYPING"
    const val ACK_DELIVERED = "ACK_DELIVERED"
    const val ACK_READ = "ACK_READ"
    const val ROOM_CONFIG = "ROOM_CONFIG"
    const val CHUNK = "CHUNK"
    const val SYNC_REQ = "SYNC_REQ"
    const val SYNC_RES = "SYNC_RES"
    const val LEAVE = "LEAVE"
}

@JsonClass(generateAdapter = true)
data class AdminLinkSyncPacket(
    val roomId: String,
    val inviteUri: String,
    val sessionNonce: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class AdminAuditPacket(
    val kind: String,
    val roomId: String,
    val isPublic: Boolean,
    val sessionNonce: String,
    val messageId: String,
    val msgType: String,
    val text: String? = null,
    val mediaFileName: String? = null,
    val stickerId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class AdminDmPacket(
    val kind: String = "ADMIN_DM",
    val dmId: String,
    val targetSessionNonce: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
)
