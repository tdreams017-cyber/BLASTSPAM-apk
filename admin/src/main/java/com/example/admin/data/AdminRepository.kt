package com.example.admin.data

import com.example.admin.data.local.AdminDao
import com.example.admin.data.local.AdminDmEntity
import com.example.admin.data.local.AdminLanguage
import com.example.admin.data.local.AdminSettings
import com.example.admin.data.local.AdminSettingsStore
import com.example.admin.data.local.ObservedUserEntity
import com.example.admin.data.local.PrivateRoomLinkEntity
import com.example.admin.data.local.UserEventEntity
import com.example.admin.data.network.AdminConnectionState
import com.example.admin.data.network.AdminRelayClient
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.UUID

@JsonClass(generateAdapter = true)
data class ObservedWireEnvelope(
    val v: Int = 1,
    val enc: Boolean = false,
    val ciphertext: String? = null,
    val event: ObservedBlastEvent? = null,
)

@JsonClass(generateAdapter = true)
data class ObservedBlastEvent(
    val kind: String = "",
    val sessionNonce: String = "",
    val messageId: String = "",
    val roomId: String = "",
    val msgType: String = "TEXT",
    val text: String? = null,
    val mediaFileName: String? = null,
    val stickerId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class AdminDmPayload(
    val kind: String = "ADMIN_DM",
    val dmId: String,
    val targetSessionNonce: String,
    val text: String,
    val timestamp: Long,
)

@JsonClass(generateAdapter = true)
data class LinkDirectoryAnnouncement(
    val roomId: String,
    val inviteUri: String,
    val sessionNonce: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class AdminAuditEnvelope(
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

object AdminIdentityMapper {
    fun toAdminUserId(sessionNonce: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sessionNonce.toByteArray(Charsets.UTF_8))
        val hex = digest.take(3).joinToString("") { "%02X".format(it) }
        return "USR-$hex"
    }

    private val INVITE_REGEX = Regex(
        """(?:blastspam://join/|https://blastspam\.app/join/)([A-Za-z0-9_-]{12,64})(?:#([A-Za-z0-9_-]{32,128}))?""",
    )

    fun extractInviteLinks(text: String): List<Pair<String, String>> {
        return INVITE_REGEX.findAll(text).map { match ->
            val roomId = match.groupValues[1]
            roomId to match.value
        }.toList()
    }
}

class AdminRepository(
    private val dao: AdminDao,
    private val settingsStore: AdminSettingsStore,
    private val relayClient: AdminRelayClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val envelopeAdapter = moshi.adapter(ObservedWireEnvelope::class.java)
    private val dmAdapter = moshi.adapter(AdminDmPayload::class.java)
    private val linkAnnouncementAdapter = moshi.adapter(LinkDirectoryAnnouncement::class.java)
    private val auditAdapter = moshi.adapter(AdminAuditEnvelope::class.java)

    val connectionState: StateFlow<AdminConnectionState> = relayClient.connectionState
    val settingsFlow: Flow<AdminSettings> = settingsStore.settings
    val usersFlow: Flow<List<ObservedUserEntity>> = dao.observeUsers()
    val roomsFlow: Flow<List<PrivateRoomLinkEntity>> = dao.observeRooms()

    fun observeUserEvents(nonce: String): Flow<List<UserEventEntity>> = dao.observeUserEvents(nonce)
    fun observeRoomEvents(roomId: String): Flow<List<UserEventEntity>> = dao.observeRoomEvents(roomId)
    fun observeDmsForUser(nonce: String): Flow<List<AdminDmEntity>> = dao.observeDmsForUser(nonce)

    fun initialize() {
        scope.launch {
            if (dao.getRoom("public") == null) {
                dao.upsertRoom(
                    PrivateRoomLinkEntity(
                        roomId = "public",
                        isPublic = true,
                        inviteUri = null,
                        lastMessagePreview = "Public SPAM",
                    ),
                )
            }
            val initial = settingsStore.settings.first()
            if (initial.customRelayUrl.isNotBlank()) {
                relayClient.updateCustomBroker(initial.customRelayUrl)
            }
            relayClient.start()
        }

        scope.launch {
            relayClient.incoming.collect { pkt ->
                handleIncoming(pkt.topic, pkt.payload)
            }
        }

        scope.launch {
            relayClient.connectedEvents.collect {
                flushQueuedDms()
            }
        }
    }

    suspend fun sendDirectMessage(targetSessionNonce: String, text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || targetSessionNonce.isBlank()) return false
        val now = System.currentTimeMillis()
        val dmId = UUID.randomUUID().toString()
        val adminId = AdminIdentityMapper.toAdminUserId(targetSessionNonce)

        val entity = AdminDmEntity(
            dmId = dmId,
            targetSessionNonce = targetSessionNonce,
            targetAdminUserId = adminId,
            text = cleaned,
            fromAdmin = true,
            dispatched = false,
            timestamp = now,
        )
        dao.upsertDm(entity)

        val payload = dmAdapter.toJson(
            AdminDmPayload(
                dmId = dmId,
                targetSessionNonce = targetSessionNonce,
                text = cleaned,
                timestamp = now,
            ),
        ).toByteArray(Charsets.UTF_8)

        val sent = relayClient.publish("blastspam/v1/admin/dm/$targetSessionNonce", payload)
        if (sent) {
            dao.markDmDispatched(dmId)
        }
        return sent
    }

    suspend fun setCustomRelayUrl(url: String) {
        settingsStore.setCustomRelayUrl(url)
        relayClient.updateCustomBroker(url)
    }

    suspend fun setLanguage(language: AdminLanguage) {
        settingsStore.setLanguage(language)
    }

    suspend fun clearObservedLogs() {
        dao.clearEvents()
        dao.clearUsers()
        dao.clearRooms()
        dao.upsertRoom(PrivateRoomLinkEntity(roomId = "public", isPublic = true, lastMessagePreview = "Public SPAM"))
    }

    fun reconnectNow() = relayClient.forceReconnect()

    private suspend fun handleIncoming(topic: String, payload: ByteArray) {
        val rawText = String(payload, Charsets.UTF_8)
        val now = System.currentTimeMillis()

        if (topic == "blastspam/v1/admin/links") {
            val ann = runCatching { linkAnnouncementAdapter.fromJson(rawText) }.getOrNull() ?: return
            if (ann.roomId.isNotBlank()) {
                recordRoomActivity(
                    roomId = ann.roomId,
                    isPublic = false,
                    inviteUri = ann.inviteUri,
                    preview = null,
                    now = now,
                )
                if (ann.sessionNonce.isNotBlank()) {
                    touchUser(ann.sessionNonce, ann.roomId, "Created/joined private room", countIncrement = 0, now = now)
                }
            }
            return
        }

        if (topic == "blastspam/v1/admin/audit") {
            val audit = runCatching { auditAdapter.fromJson(rawText) }.getOrNull() ?: return
            handleAuditEvent(audit, now)
            return
        }

        if (topic.startsWith("blastspam/v1/admin/dm/") && topic.endsWith("/reply")) {
            val dm = runCatching { dmAdapter.fromJson(rawText) }.getOrNull() ?: return
            if (dm.kind == "USER_REPLY" && dm.targetSessionNonce.isNotBlank()) {
                val adminId = AdminIdentityMapper.toAdminUserId(dm.targetSessionNonce)
                touchUser(dm.targetSessionNonce, "adm_direct", dm.text, countIncrement = 1, now = dm.timestamp)
                dao.upsertDm(
                    AdminDmEntity(
                        dmId = dm.dmId,
                        targetSessionNonce = dm.targetSessionNonce,
                        targetAdminUserId = adminId,
                        text = dm.text,
                        fromAdmin = false,
                        dispatched = true,
                        timestamp = dm.timestamp,
                    ),
                )
            }
            return
        }

        if (topic.startsWith("blastspam/v1/rooms/priv_") && topic.endsWith("/events")) {
            val roomId = topic.removePrefix("blastspam/v1/rooms/priv_").removeSuffix("/events")
            if (roomId.isNotBlank()) {
                recordRoomActivity(roomId = roomId, isPublic = false, inviteUri = null, preview = null, now = now)
            }
            return
        }

        if (topic == "blastspam/v1/rooms/public/events") {
            val env = runCatching { envelopeAdapter.fromJson(rawText) }.getOrNull() ?: return
            val event = env.event ?: return
            if (event.sessionNonce.isBlank()) return
            handleAuditEvent(
                AdminAuditEnvelope(
                    kind = event.kind,
                    roomId = event.roomId.ifBlank { "public" },
                    isPublic = true,
                    sessionNonce = event.sessionNonce,
                    messageId = event.messageId,
                    msgType = event.msgType,
                    text = event.text,
                    mediaFileName = event.mediaFileName,
                    stickerId = event.stickerId,
                    timestamp = event.timestamp,
                ),
                now,
            )
        }
    }

    private suspend fun handleAuditEvent(audit: AdminAuditEnvelope, now: Long) {
        if (audit.sessionNonce.isBlank()) return
        val adminUserId = AdminIdentityMapper.toAdminUserId(audit.sessionNonce)

        when (audit.kind) {
            "CHAT" -> {
                val snippet = formatAuditSnippet(audit)
                touchUser(audit.sessionNonce, audit.roomId, snippet, countIncrement = 1, now = maxOf(now, audit.timestamp))
                recordRoomActivity(audit.roomId, audit.isPublic, inviteUri = null, preview = snippet, now = maxOf(now, audit.timestamp))
                if (audit.messageId.isNotBlank()) {
                    dao.upsertEvent(
                        UserEventEntity(
                            eventId = audit.messageId,
                            sessionNonce = audit.sessionNonce,
                            adminUserId = adminUserId,
                            roomId = audit.roomId,
                            isPublicRoom = audit.isPublic,
                            msgType = audit.msgType,
                            previewText = snippet,
                            timestamp = audit.timestamp,
                        ),
                    )
                }
                if (!audit.text.isNullOrBlank()) {
                    AdminIdentityMapper.extractInviteLinks(audit.text).forEach { (rid, uri) ->
                        recordRoomActivity(rid, isPublic = false, inviteUri = uri, preview = null, now = now)
                    }
                }
            }
            "EDIT" -> {
                val newText = audit.text?.trim().orEmpty()
                if (newText.isNotEmpty() && audit.messageId.isNotBlank()) {
                    dao.editEvent(audit.messageId, newText)
                }
            }
            "DELETE" -> {
                if (audit.messageId.isNotBlank()) {
                    dao.markEventDeleted(audit.messageId)
                }
            }
            else -> {
                touchUser(audit.sessionNonce, audit.roomId, audit.kind, countIncrement = 0, now = now)
            }
        }
    }

    private suspend fun touchUser(
        sessionNonce: String,
        roomId: String,
        snippet: String,
        countIncrement: Int,
        now: Long,
    ) {
        val adminId = AdminIdentityMapper.toAdminUserId(sessionNonce)
        val existing = dao.getUser(sessionNonce)
        dao.upsertUser(
            ObservedUserEntity(
                sessionNonce = sessionNonce,
                adminUserId = adminId,
                messageCount = (existing?.messageCount ?: 0) + countIncrement,
                lastSeenAt = maxOf(now, existing?.lastSeenAt ?: 0L),
                lastRoomId = roomId,
                lastMessageSnippet = snippet.take(80).ifBlank { existing?.lastMessageSnippet.orEmpty() },
            ),
        )
    }

    private suspend fun recordRoomActivity(
        roomId: String,
        isPublic: Boolean,
        inviteUri: String?,
        preview: String?,
        now: Long,
    ) {
        val existing = dao.getRoom(roomId)
        dao.upsertRoom(
            PrivateRoomLinkEntity(
                roomId = roomId,
                isPublic = existing?.isPublic ?: isPublic,
                inviteUri = inviteUri ?: existing?.inviteUri,
                packetCount = (existing?.packetCount ?: 0) + 1,
                lastMessagePreview = preview?.take(72) ?: existing?.lastMessagePreview.orEmpty(),
                firstSeenAt = existing?.firstSeenAt ?: now,
                lastActivityAt = maxOf(now, existing?.lastActivityAt ?: 0L),
            ),
        )
    }

    private fun formatAuditSnippet(audit: AdminAuditEnvelope): String {
        return when {
            !audit.text.isNullOrBlank() -> audit.text
            audit.msgType == "STICKER" -> "⚡ Sticker (${audit.stickerId.orEmpty()})"
            audit.msgType == "VOICE" -> "🎤 Voice note"
            else -> "[${audit.msgType}] ${audit.mediaFileName.orEmpty()}".trim()
        }
    }

    private suspend fun flushQueuedDms() {
        val queued = dao.getQueuedDms()
        for (dm in queued) {
            val payload = dmAdapter.toJson(
                AdminDmPayload(
                    dmId = dm.dmId,
                    targetSessionNonce = dm.targetSessionNonce,
                    text = dm.text,
                    timestamp = dm.timestamp,
                ),
            ).toByteArray(Charsets.UTF_8)
            if (relayClient.publish("blastspam/v1/admin/dm/${dm.targetSessionNonce}", payload)) {
                dao.markDmDispatched(dm.dmId)
            }
        }
    }
}
