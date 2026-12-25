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

    val connectionState: StateFlow<AdminConnectionState> = relayClient.connectionState
    val settingsFlow: Flow<AdminSettings> = settingsStore.settings
    val usersFlow: Flow<List<ObservedUserEntity>> = dao.observeUsers()
    val privateLinksFlow: Flow<List<PrivateRoomLinkEntity>> = dao.observePrivateLinks()

    fun observeUserEvents(nonce: String): Flow<List<UserEventEntity>> = dao.observeUserEvents(nonce)
    fun observeDmsForUser(nonce: String): Flow<List<AdminDmEntity>> = dao.observeDmsForUser(nonce)

    fun initialize() {
        scope.launch {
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
        dao.clearLinks()
    }

    fun reconnectNow() = relayClient.forceReconnect()

    private suspend fun handleIncoming(topic: String, payload: ByteArray) {
        val rawText = String(payload, Charsets.UTF_8)
        val now = System.currentTimeMillis()

        // 1. Check explicit private room link directory announcements
        if (topic == "blastspam/v1/admin/links") {
            val ann = runCatching { linkAnnouncementAdapter.fromJson(rawText) }.getOrNull()
            if (ann != null && ann.roomId.isNotBlank()) {
                recordPrivateRoomLink(roomId = ann.roomId, inviteUri = ann.inviteUri, now = now)
            }
            return
        }

        // 2. Discover active private room IDs on wildcard topic without ever joining/decrypting them
        if (topic.startsWith("blastspam/v1/rooms/priv_") && topic.endsWith("/events")) {
            val roomId = topic.removePrefix("blastspam/v1/rooms/priv_").removeSuffix("/events")
            if (roomId.isNotBlank()) {
                recordPrivateRoomLink(roomId = roomId, inviteUri = null, now = now)
            }
            return
        }

        // 3. Observe public room events -> map ephemeral sessionNonce to Admin-only USR-XXXXXX
        if (topic == "blastspam/v1/rooms/public/events") {
            val env = runCatching { envelopeAdapter.fromJson(rawText) }.getOrNull() ?: return
            val event = env.event ?: return
            if (event.sessionNonce.isBlank()) return

            val adminUserId = AdminIdentityMapper.toAdminUserId(event.sessionNonce)
            val existingUser = dao.getUser(event.sessionNonce)
            val isChat = event.kind == "CHAT"
            val snippet = when {
                isChat && !event.text.isNullOrBlank() -> event.text
                isChat -> "[${event.msgType}] ${event.mediaFileName.orEmpty()}".trim()
                else -> existingUser?.lastMessageSnippet ?: event.kind
            }

            dao.upsertUser(
                ObservedUserEntity(
                    sessionNonce = event.sessionNonce,
                    adminUserId = adminUserId,
                    messageCount = (existingUser?.messageCount ?: 0) + if (isChat) 1 else 0,
                    lastSeenAt = maxOf(now, event.timestamp),
                    lastRoomId = event.roomId.ifBlank { "public" },
                    lastMessageSnippet = snippet.take(80),
                ),
            )

            if (isChat && event.messageId.isNotBlank()) {
                dao.insertUserEvent(
                    UserEventEntity(
                        eventId = event.messageId,
                        sessionNonce = event.sessionNonce,
                        adminUserId = adminUserId,
                        roomId = event.roomId.ifBlank { "public" },
                        msgType = event.msgType,
                        previewText = snippet,
                        timestamp = event.timestamp,
                    ),
                )
            }

            // Extract any invite links shared in public text
            if (!event.text.isNullOrBlank()) {
                AdminIdentityMapper.extractInviteLinks(event.text).forEach { (roomId, uri) ->
                    recordPrivateRoomLink(roomId = roomId, inviteUri = uri, now = now)
                }
            }
        }
    }

    private suspend fun recordPrivateRoomLink(roomId: String, inviteUri: String?, now: Long) {
        val existing = dao.getPrivateLink(roomId)
        dao.upsertPrivateLink(
            PrivateRoomLinkEntity(
                roomId = roomId,
                inviteUri = inviteUri ?: existing?.inviteUri,
                packetCount = (existing?.packetCount ?: 0) + 1,
                firstSeenAt = existing?.firstSeenAt ?: now,
                lastActivityAt = now,
            ),
        )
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
