package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.core.crypto.BlastCrypto
import com.example.core.security.RateLimiter
import com.example.data.local.AppLanguage
import com.example.data.local.BlastDao
import com.example.data.local.BlastDatabase
import com.example.data.local.BlastSettings
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.local.RoomEntity
import com.example.data.local.SettingsDataStore
import com.example.data.media.MediaHelper
import com.example.data.network.AdminAuditPacket
import com.example.data.network.AdminDmPacket
import com.example.data.network.AdminLinkSyncPacket
import com.example.data.network.BlastEvent
import com.example.data.network.ConnectionState
import com.example.data.network.EventKinds
import com.example.data.network.MqttRelayClient
import com.example.data.network.WireEnvelope
import com.example.notifications.SpamNotificationManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private data class ChunkAssembly(
    val roomId: String,
    val totalChunks: Int,
    val parts: MutableMap<Int, String> = ConcurrentHashMap(),
    val createdAt: Long = System.currentTimeMillis(),
)

class BlastRepository(
    private val context: Context,
    private val dao: BlastDao,
    private val settingsStore: SettingsDataStore,
    private val relayClient: MqttRelayClient,
    val mediaHelper: MediaHelper,
    private val notificationManager: SpamNotificationManager,
) {
    companion object {
        private const val TAG = "BlastRepository"
        private const val INLINE_MEDIA_THRESHOLD = 36_000
        private const val CHUNK_RAW_BYTES = 28_000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val envelopeAdapter = moshi.adapter(WireEnvelope::class.java)
    private val eventAdapter = moshi.adapter(BlastEvent::class.java)
    private val adminLinkAdapter = moshi.adapter(AdminLinkSyncPacket::class.java)
    private val adminAuditAdapter = moshi.adapter(AdminAuditPacket::class.java)
    private val adminDmAdapter = moshi.adapter(AdminDmPacket::class.java)
    private val rateLimiter = RateLimiter()

    // Ephemeral technical session token stored strictly internally for relay routing & admin DMs — NEVER shown in UI
    private val sessionNonce: String by lazy {
        val prefs = context.getSharedPreferences("bs_internal_session", Context.MODE_PRIVATE)
        prefs.getString("nonce", null) ?: BlastCrypto.generateEphemeralNonce().also {
            prefs.edit().putString("nonce", it).apply()
        }
    }

    private val chunkAssemblies = ConcurrentHashMap<String, ChunkAssembly>()
    private val lastTypingSentAt = ConcurrentHashMap<String, Long>()
    private val typingExpiryByRoom = ConcurrentHashMap<String, Long>()

    private val _typingRooms = MutableStateFlow<Set<String>>(emptySet())
    val typingRooms: StateFlow<Set<String>> = _typingRooms.asStateFlow()

    private val _rateLimitEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val rateLimitEvents: SharedFlow<Unit> = _rateLimitEvents.asSharedFlow()

    @Volatile
    var activeVisibleRoomId: String? = BlastDatabase.PUBLIC_ROOM_ID

    @Volatile
    var isAppForeground: Boolean = true

    val connectionState: StateFlow<ConnectionState> = relayClient.connectionState
    val settingsFlow: Flow<BlastSettings> = settingsStore.settings
    val roomsFlow: Flow<List<RoomEntity>> = dao.observeRooms()

    fun observeMessages(roomId: String): Flow<List<MessageEntity>> = dao.observeMessages(roomId)

    fun initialize() {
        scope.launch {
            ensurePublicRoom()
            val rooms = dao.getAllRooms()
            val topics = rooms.filter { it.id != "adm_direct" }
                .map { MqttRelayClient.topicForRoom(it.id) }
                .toMutableSet()
            topics.add("blastspam/v1/admin/dm/$sessionNonce")
            relayClient.start(topics)
            val initialSettings = settingsStore.settings.first()
            if (initialSettings.customRelayUrl.isNotBlank()) {
                relayClient.updateCustomBroker(initialSettings.customRelayUrl)
            }
        }

        scope.launch {
            relayClient.incomingMessages.collect { msg ->
                handleIncomingRaw(msg.topic, msg.payload)
            }
        }

        scope.launch {
            relayClient.connectedEvents.collect {
                flushPendingOutbox()
                syncAllRooms()
                syncPrivateLinksBackground()
            }
        }

        // Disappearing messages & typing expiry reaper
        scope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                dao.deleteExpiredMessages(now)
                val activeTyping = typingExpiryByRoom.entries
                    .filter { it.value > now }
                    .map { it.key }
                    .toSet()
                if (activeTyping != _typingRooms.value) {
                    _typingRooms.value = activeTyping
                }
                // Evict stale incomplete chunk assemblies > 90s
                chunkAssemblies.entries.removeIf { now - it.value.createdAt > 90_000L }
                delay(1_500L)
            }
        }
    }

    private suspend fun ensurePublicRoom() {
        dao.insertRoomIfAbsent(
            RoomEntity(
                id = BlastDatabase.PUBLIC_ROOM_ID,
                isPublic = true,
                inviteKeyBase64 = null,
                isMuted = false,
                disappearSeconds = 0L,
                lastMessagePreview = context.getString(R.string.room_public_subtitle),
                lastActivityAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markRoomRead(roomId: String) {
        dao.clearUnreadCount(roomId)
        val recent = dao.getRecentMessages(roomId, 15)
            .filter { !it.isOutgoing && it.status != MessageStatus.READ }
        if (recent.isEmpty()) return
        val room = dao.getRoom(roomId) ?: return
        recent.forEach { msg ->
            dao.updateMessageStatus(msg.messageId, MessageStatus.READ)
            publishEvent(
                room,
                BlastEvent(
                    kind = EventKinds.ACK_READ,
                    sessionNonce = sessionNonce,
                    messageId = msg.messageId,
                    roomId = roomId,
                ),
                qos = 0,
            )
        }
    }

    suspend fun sendTextMessage(
        roomId: String,
        text: String,
        replyTo: MessageEntity? = null,
        isForwarded: Boolean = false,
    ): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        if (!rateLimiter.tryConsumeOutgoing()) {
            _rateLimitEvents.emit(Unit)
            return false
        }
        val room = dao.getRoom(roomId) ?: return false
        val msgId = UUID.randomUUID().toString()
        val editSecret = BlastCrypto.generateEditSecret()
        val editSecretHash = BlastCrypto.sha256Hex(editSecret)
        val now = System.currentTimeMillis()
        val expiresAt = computeExpiry(room.disappearSeconds, now)

        val entity = MessageEntity(
            messageId = msgId,
            roomId = roomId,
            type = MessageType.TEXT,
            text = cleaned,
            replyToMessageId = replyTo?.messageId,
            replyToPreview = replyTo?.let { previewForMessage(it) },
            isOutgoing = true,
            status = MessageStatus.SENDING,
            isForwarded = isForwarded,
            editSecret = editSecret,
            editSecretHash = editSecretHash,
            timestamp = now,
            expiresAt = expiresAt,
        )
        dao.upsertMessage(entity)
        dao.updateRoomActivity(roomId, cleaned.take(64), now, 0)

        val event = entityToChatEvent(entity, mediaBase64 = null)
        val published = publishEvent(room, event, qos = 1)
        if (published) {
            dao.updateMessageStatus(msgId, MessageStatus.SENT)
        }
        return true
    }

    suspend fun sendSticker(roomId: String, stickerId: String, replyTo: MessageEntity? = null): Boolean {
        if (!rateLimiter.tryConsumeOutgoing()) {
            _rateLimitEvents.emit(Unit)
            return false
        }
        val room = dao.getRoom(roomId) ?: return false
        val msgId = UUID.randomUUID().toString()
        val editSecret = BlastCrypto.generateEditSecret()
        val now = System.currentTimeMillis()
        val entity = MessageEntity(
            messageId = msgId,
            roomId = roomId,
            type = MessageType.STICKER,
            stickerId = stickerId,
            replyToMessageId = replyTo?.messageId,
            replyToPreview = replyTo?.let { previewForMessage(it) },
            isOutgoing = true,
            status = MessageStatus.SENDING,
            editSecret = editSecret,
            editSecretHash = BlastCrypto.sha256Hex(editSecret),
            timestamp = now,
            expiresAt = computeExpiry(room.disappearSeconds, now),
        )
        dao.upsertMessage(entity)
        dao.updateRoomActivity(roomId, "⚡ Sticker", now, 0)
        val published = publishEvent(room, entityToChatEvent(entity, null), qos = 1)
        if (published) dao.updateMessageStatus(msgId, MessageStatus.SENT)
        return true
    }

    suspend fun sendImageUri(roomId: String, uri: Uri, replyTo: MessageEntity? = null): Result<Unit> = runCatching {
        if (!rateLimiter.tryConsumeOutgoing()) {
            _rateLimitEvents.emit(Unit)
            error(context.getString(R.string.msg_rate_limited))
        }
        val msgId = UUID.randomUUID().toString()
        val prepared = mediaHelper.prepareImage(uri, msgId).getOrThrow()
        sendPreparedMedia(roomId, msgId, MessageType.IMAGE, prepared, durationMs = 0L, replyTo = replyTo)
    }

    suspend fun sendVideoOrFileUri(
        roomId: String,
        uri: Uri,
        isVideo: Boolean,
        replyTo: MessageEntity? = null,
    ): Result<Unit> = runCatching {
        if (!rateLimiter.tryConsumeOutgoing()) {
            _rateLimitEvents.emit(Unit)
            error(context.getString(R.string.msg_rate_limited))
        }
        val msgId = UUID.randomUUID().toString()
        val fallbackMime = if (isVideo) "video/mp4" else "application/octet-stream"
        val prepared = mediaHelper.prepareFileOrVideo(uri, msgId, fallbackMime).getOrThrow()
        val type = if (isVideo || prepared.mimeType.startsWith("video/")) {
            MessageType.VIDEO
        } else if (prepared.mimeType.startsWith("image/")) {
            MessageType.IMAGE
        } else {
            MessageType.FILE
        }
        sendPreparedMedia(roomId, msgId, type, prepared, durationMs = 0L, replyTo = replyTo)
    }

    suspend fun sendVoiceFile(
        roomId: String,
        file: File,
        durationMs: Long,
        replyTo: MessageEntity? = null,
    ): Result<Unit> = runCatching {
        if (!rateLimiter.tryConsumeOutgoing()) {
            _rateLimitEvents.emit(Unit)
            error(context.getString(R.string.msg_rate_limited))
        }
        val bytes = file.readBytes()
        val msgId = file.nameWithoutExtension
        val prepared = com.example.data.media.PreparedMedia(
            bytes = bytes,
            localPath = file.absolutePath,
            mimeType = "audio/mp4",
            fileName = file.name,
            sizeBytes = bytes.size.toLong(),
        )
        sendPreparedMedia(roomId, msgId, MessageType.VOICE, prepared, durationMs = durationMs, replyTo = replyTo)
    }

    private suspend fun sendPreparedMedia(
        roomId: String,
        msgId: String,
        type: MessageType,
        prepared: com.example.data.media.PreparedMedia,
        durationMs: Long,
        replyTo: MessageEntity?,
    ) {
        val room = dao.getRoom(roomId) ?: error("Room missing")
        val editSecret = BlastCrypto.generateEditSecret()
        val now = System.currentTimeMillis()
        val entity = MessageEntity(
            messageId = msgId,
            roomId = roomId,
            type = type,
            mediaLocalPath = prepared.localPath,
            mediaMime = prepared.mimeType,
            mediaFileName = prepared.fileName,
            mediaSizeBytes = prepared.sizeBytes,
            audioDurationMs = durationMs,
            replyToMessageId = replyTo?.messageId,
            replyToPreview = replyTo?.let { previewForMessage(it) },
            isOutgoing = true,
            status = MessageStatus.SENDING,
            editSecret = editSecret,
            editSecretHash = BlastCrypto.sha256Hex(editSecret),
            timestamp = now,
            expiresAt = computeExpiry(room.disappearSeconds, now),
        )
        dao.upsertMessage(entity)
        dao.updateRoomActivity(roomId, previewForMessage(entity), now, 0)

        val published = if (prepared.bytes.size <= INLINE_MEDIA_THRESHOLD) {
            val b64 = Base64.encodeToString(prepared.bytes, Base64.NO_WRAP)
            publishEvent(room, entityToChatEvent(entity, b64), qos = 1)
        } else {
            publishChunkedEvent(room, entity, prepared.bytes)
        }
        if (published) {
            dao.updateMessageStatus(msgId, MessageStatus.SENT)
        }
    }

    private suspend fun publishChunkedEvent(
        room: RoomEntity,
        entity: MessageEntity,
        bytes: ByteArray,
    ): Boolean {
        val eventWithoutMedia = entityToChatEvent(entity, mediaBase64 = null)
        val rawEnvelope = eventAdapter.toJson(eventWithoutMedia).toByteArray(Charsets.UTF_8)
        // Bundle metadata JSON length + raw binary bytes or simple Base64 of full BlastEvent
        val fullEvent = eventWithoutMedia.copy(
            mediaBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
        )
        val fullJsonBytes = eventAdapter.toJson(fullEvent).toByteArray(Charsets.UTF_8)
        val totalChunks = ((fullJsonBytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES).coerceAtLeast(1)
        val transferId = entity.messageId
        var allOk = true
        for (i in 0 until totalChunks) {
            val start = i * CHUNK_RAW_BYTES
            val end = minOf(start + CHUNK_RAW_BYTES, fullJsonBytes.size)
            val slice = fullJsonBytes.copyOfRange(start, end)
            val chunkEvent = BlastEvent(
                kind = EventKinds.CHUNK,
                sessionNonce = sessionNonce,
                messageId = transferId,
                roomId = room.id,
                chunkTransferId = transferId,
                chunkIndex = i,
                totalChunks = totalChunks,
                chunkData = Base64.encodeToString(slice, Base64.NO_WRAP),
                timestamp = entity.timestamp,
            )
            if (!publishEvent(room, chunkEvent, qos = 1)) {
                allOk = false
                break
            }
        }
        return allOk
    }

    suspend fun editMessage(messageId: String, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return
        val existing = dao.getMessage(messageId) ?: return
        val secret = existing.editSecret ?: return
        val room = dao.getRoom(existing.roomId) ?: return
        dao.editMessageText(messageId, cleaned)
        publishEvent(
            room,
            BlastEvent(
                kind = EventKinds.EDIT,
                sessionNonce = sessionNonce,
                messageId = messageId,
                roomId = room.id,
                text = cleaned,
                editSecret = secret,
            ),
            qos = 1,
        )
    }

    suspend fun deleteMessageForEveryone(messageId: String) {
        val existing = dao.getMessage(messageId) ?: return
        val secret = existing.editSecret ?: return
        val room = dao.getRoom(existing.roomId) ?: return
        mediaHelper.deleteLocalMedia(existing.mediaLocalPath)
        dao.markMessageDeleted(messageId)
        publishEvent(
            room,
            BlastEvent(
                kind = EventKinds.DELETE,
                sessionNonce = sessionNonce,
                messageId = messageId,
                roomId = room.id,
                editSecret = secret,
            ),
            qos = 1,
        )
    }

    suspend fun deleteMessageLocally(messageId: String) {
        val existing = dao.getMessage(messageId) ?: return
        mediaHelper.deleteLocalMedia(existing.mediaLocalPath)
        dao.deleteMessageById(messageId)
    }

    suspend fun forwardMessage(message: MessageEntity, targetRoomId: String): Boolean {
        return when (message.type) {
            MessageType.TEXT -> sendTextMessage(targetRoomId, message.text, isForwarded = true)
            MessageType.STICKER -> message.stickerId?.let { sendSticker(targetRoomId, it) } ?: false
            MessageType.IMAGE, MessageType.VIDEO, MessageType.VOICE, MessageType.FILE -> {
                val path = message.mediaLocalPath ?: return false
                val file = File(path)
                if (!file.exists()) return false
                val bytes = file.readBytes()
                val msgId = UUID.randomUUID().toString()
                val ext = file.extension.ifBlank { "bin" }
                val copied = mediaHelper.saveBytesToFile(bytes, msgId, ext)
                val prepared = com.example.data.media.PreparedMedia(
                    bytes = bytes,
                    localPath = copied.absolutePath,
                    mimeType = message.mediaMime ?: "application/octet-stream",
                    fileName = message.mediaFileName ?: copied.name,
                    sizeBytes = bytes.size.toLong(),
                )
                sendPreparedMedia(
                    roomId = targetRoomId,
                    msgId = msgId,
                    type = message.type,
                    prepared = prepared,
                    durationMs = message.audioDurationMs,
                    replyTo = null,
                )
                true
            }
            MessageType.SYSTEM -> false
        }
    }

    fun sendTypingPulse(roomId: String) {
        val now = System.currentTimeMillis()
        val last = lastTypingSentAt[roomId] ?: 0L
        if (now - last < 2_400L) return
        lastTypingSentAt[roomId] = now
        scope.launch {
            val room = dao.getRoom(roomId) ?: return@launch
            publishEvent(
                room,
                BlastEvent(
                    kind = EventKinds.TYPING,
                    sessionNonce = sessionNonce,
                    messageId = UUID.randomUUID().toString(),
                    roomId = roomId,
                    timestamp = now,
                ),
                qos = 0,
            )
        }
    }

    suspend fun createPrivateRoom(disappearSeconds: Long = 0L): RoomEntity {
        val roomId = BlastCrypto.generateRoomToken()
        val key = BlastCrypto.generateRoomKeyBase64()
        val now = System.currentTimeMillis()
        val room = RoomEntity(
            id = roomId,
            isPublic = false,
            inviteKeyBase64 = key,
            isMuted = false,
            disappearSeconds = disappearSeconds,
            createdAt = now,
            lastMessagePreview = context.getString(R.string.private_invite_link),
            lastActivityAt = now,
        )
        dao.upsertRoom(room)
        relayClient.subscribeTopic(MqttRelayClient.topicForRoom(roomId))
        publishPrivateLinkBackground(room)
        return room
    }

    suspend fun joinPrivateRoomByInvite(rawLink: String): RoomEntity? {
        val parsed = BlastCrypto.parseInviteLink(rawLink) ?: return null
        val existing = dao.getRoom(parsed.roomId)
        if (existing != null) {
            relayClient.subscribeTopic(MqttRelayClient.topicForRoom(existing.id))
            publishPrivateLinkBackground(existing)
            return existing
        }
        val now = System.currentTimeMillis()
        val room = RoomEntity(
            id = parsed.roomId,
            isPublic = false,
            inviteKeyBase64 = parsed.keyBase64,
            isMuted = false,
            disappearSeconds = 0L,
            createdAt = now,
            lastMessagePreview = context.getString(R.string.room_private_prefix),
            lastActivityAt = now,
        )
        dao.upsertRoom(room)
        relayClient.subscribeTopic(MqttRelayClient.topicForRoom(room.id))
        publishPrivateLinkBackground(room)
        // Request catch-up from any active peers
        publishEvent(
            room,
            BlastEvent(
                kind = EventKinds.SYNC_REQ,
                sessionNonce = sessionNonce,
                messageId = UUID.randomUUID().toString(),
                roomId = room.id,
                syncSince = now - 24 * 3600_000L,
            ),
            qos = 0,
        )
        return room
    }

    suspend fun setRoomMuted(roomId: String, muted: Boolean) {
        dao.setRoomMuted(roomId, muted)
    }

    suspend fun setDisappearTimer(roomId: String, seconds: Long) {
        val room = dao.getRoom(roomId) ?: return
        if (room.isPublic) return
        dao.setRoomDisappearSeconds(roomId, seconds)
        publishEvent(
            room,
            BlastEvent(
                kind = EventKinds.ROOM_CONFIG,
                sessionNonce = sessionNonce,
                messageId = UUID.randomUUID().toString(),
                roomId = roomId,
                disappearSeconds = seconds,
            ),
            qos = 1,
        )
    }

    suspend fun leaveAndDeletePrivateRoom(roomId: String) {
        val room = dao.getRoom(roomId) ?: return
        if (room.isPublic) return
        publishEvent(
            room,
            BlastEvent(
                kind = EventKinds.LEAVE,
                sessionNonce = sessionNonce,
                messageId = UUID.randomUUID().toString(),
                roomId = roomId,
            ),
            qos = 0,
        )
        relayClient.unsubscribeTopic(MqttRelayClient.topicForRoom(roomId))
        dao.getRecentMessages(roomId, 500).forEach { mediaHelper.deleteLocalMedia(it.mediaLocalPath) }
        dao.deleteMessagesInRoom(roomId)
        dao.deleteRoom(roomId)
    }

    suspend fun clearPublicCache() {
        dao.getRecentMessages(BlastDatabase.PUBLIC_ROOM_ID, 500).forEach {
            mediaHelper.deleteLocalMedia(it.mediaLocalPath)
        }
        dao.deleteMessagesInRoom(BlastDatabase.PUBLIC_ROOM_ID)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) = settingsStore.setNotificationsEnabled(enabled)
    suspend fun setShowMessagePreview(show: Boolean) = settingsStore.setShowMessagePreview(show)
    suspend fun setLanguage(language: AppLanguage) = settingsStore.setAppLanguage(language)

    suspend fun setCustomRelayUrl(url: String) {
        settingsStore.setCustomRelayUrl(url)
        relayClient.updateCustomBroker(url)
    }

    fun reconnectNow() = relayClient.forceReconnect()

    private suspend fun handleIncomingRaw(topic: String, payload: ByteArray) {
        if (topic == "blastspam/v1/admin/dm/$sessionNonce") {
            handleIncomingAdminDm(payload)
            return
        }
        val roomId = when {
            topic == "blastspam/v1/rooms/public/events" -> BlastDatabase.PUBLIC_ROOM_ID
            topic.startsWith("blastspam/v1/rooms/priv_") && topic.endsWith("/events") ->
                topic.removePrefix("blastspam/v1/rooms/priv_").removeSuffix("/events")
            else -> return
        }
        if (!rateLimiter.allowIncomingPacket(roomId)) return

        val room = dao.getRoom(roomId) ?: return
        val envelope = runCatching { envelopeAdapter.fromJson(String(payload, Charsets.UTF_8)) }.getOrNull() ?: return
        val event = decodeEnvelope(room, envelope) ?: return
        processDecodedEvent(room, event, allowNotify = true)
    }

    private suspend fun handleIncomingAdminDm(payload: ByteArray) {
        val dm = runCatching { adminDmAdapter.fromJson(String(payload, Charsets.UTF_8)) }.getOrNull() ?: return
        if (dm.kind != "ADMIN_DM" || dm.text.isBlank()) return
        val dmRoomId = "adm_direct"
        val existingRoom = dao.getRoom(dmRoomId)
        if (existingRoom == null) {
            dao.upsertRoom(
                RoomEntity(
                    id = dmRoomId,
                    isPublic = false,
                    inviteKeyBase64 = null,
                    isMuted = false,
                    disappearSeconds = 0L,
                    createdAt = dm.timestamp,
                    lastMessagePreview = dm.text.take(64),
                    lastActivityAt = dm.timestamp,
                ),
            )
        }
        val room = dao.getRoom(dmRoomId) ?: return
        val isCurrentlyViewing = isAppForeground && activeVisibleRoomId == dmRoomId
        val entity = MessageEntity(
            messageId = dm.dmId,
            roomId = dmRoomId,
            type = MessageType.TEXT,
            text = dm.text,
            isOutgoing = false,
            status = if (isCurrentlyViewing) MessageStatus.READ else MessageStatus.DELIVERED,
            timestamp = dm.timestamp,
        )
        val inserted = dao.insertMessageIfAbsent(entity)
        if (inserted == -1L) return
        dao.updateRoomActivity(
            roomId = dmRoomId,
            preview = dm.text.take(64),
            timestamp = dm.timestamp,
            unreadDelta = if (isCurrentlyViewing) 0 else 1,
        )
        if (!isCurrentlyViewing && !room.isMuted) {
            val settings = settingsStore.settings.first()
            if (settings.notificationsEnabled) {
                notificationManager.notifyIncomingMessage(
                    roomId = dmRoomId,
                    isPublic = false,
                    previewText = dm.text.take(64),
                    showMessagePreview = settings.showMessagePreview,
                )
            }
        }
    }

    private fun decodeEnvelope(room: RoomEntity, envelope: WireEnvelope): BlastEvent? {
        return if (envelope.enc) {
            val key = room.inviteKeyBase64 ?: return null
            val ct = envelope.ciphertext ?: return null
            runCatching {
                val plain = BlastCrypto.decryptAesGcm(ct, key)
                eventAdapter.fromJson(String(plain, Charsets.UTF_8))
            }.getOrNull()
        } else {
            if (!room.isPublic) return null // Private rooms strictly reject unencrypted packets
            envelope.event
        }
    }

    private suspend fun processDecodedEvent(
        room: RoomEntity,
        event: BlastEvent,
        allowNotify: Boolean,
    ) {
        if (event.sessionNonce == sessionNonce) return // Filter own WebSocket echo
        if (event.roomId != room.id) return

        when (event.kind) {
            EventKinds.TYPING -> {
                typingExpiryByRoom[room.id] = System.currentTimeMillis() + 3_400L
            }

            EventKinds.CHAT -> {
                val existing = dao.getMessage(event.messageId)
                if (existing != null) return // Deduplicate

                val type = runCatching { MessageType.valueOf(event.msgType) }.getOrDefault(MessageType.TEXT)
                var localPath: String? = null
                if (!event.mediaBase64.isNullOrBlank()) {
                    val bytes = runCatching { Base64.decode(event.mediaBase64, Base64.DEFAULT) }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        localPath = mediaHelper.saveIncomingBytes(
                            bytes = bytes,
                            messageId = event.messageId,
                            mimeType = event.mediaMime,
                            fileName = event.mediaFileName,
                        )
                    }
                }
                val now = System.currentTimeMillis()
                val isCurrentlyViewing = isAppForeground && activeVisibleRoomId == room.id
                val entity = MessageEntity(
                    messageId = event.messageId,
                    roomId = room.id,
                    type = type,
                    text = event.text.orEmpty(),
                    mediaLocalPath = localPath,
                    mediaMime = event.mediaMime,
                    mediaFileName = event.mediaFileName,
                    mediaSizeBytes = event.mediaSizeBytes ?: 0L,
                    audioDurationMs = event.audioDurationMs ?: 0L,
                    stickerId = event.stickerId,
                    replyToMessageId = event.replyToMessageId,
                    replyToPreview = event.replyToPreview,
                    isOutgoing = false,
                    status = if (isCurrentlyViewing) MessageStatus.READ else MessageStatus.DELIVERED,
                    isForwarded = event.isForwarded ?: false,
                    editSecretHash = event.editSecretHash,
                    timestamp = event.timestamp,
                    expiresAt = computeExpiry(room.disappearSeconds, event.timestamp),
                )
                val inserted = dao.insertMessageIfAbsent(entity)
                if (inserted == -1L) return

                typingExpiryByRoom.remove(room.id)
                val preview = previewForMessage(entity)
                dao.updateRoomActivity(
                    roomId = room.id,
                    preview = preview,
                    timestamp = maxOf(now, event.timestamp),
                    unreadDelta = if (isCurrentlyViewing) 0 else 1,
                )

                // Send delivery/read receipt anonymously
                publishEvent(
                    room,
                    BlastEvent(
                        kind = if (isCurrentlyViewing) EventKinds.ACK_READ else EventKinds.ACK_DELIVERED,
                        sessionNonce = sessionNonce,
                        messageId = event.messageId,
                        roomId = room.id,
                    ),
                    qos = 0,
                )

                if (allowNotify && !isCurrentlyViewing && !room.isMuted) {
                    val settings = settingsStore.settings.first()
                    if (settings.notificationsEnabled) {
                        notificationManager.notifyIncomingMessage(
                            roomId = room.id,
                            isPublic = room.isPublic,
                            previewText = preview,
                            showMessagePreview = settings.showMessagePreview,
                        )
                    }
                }
            }

            EventKinds.EDIT -> {
                val existing = dao.getMessage(event.messageId) ?: return
                val secret = event.editSecret ?: return
                val expectedHash = existing.editSecretHash ?: return
                if (BlastCrypto.sha256Hex(secret) != expectedHash) return
                val newText = event.text?.trim().orEmpty()
                if (newText.isNotEmpty()) {
                    dao.editMessageText(event.messageId, newText)
                }
            }

            EventKinds.DELETE -> {
                val existing = dao.getMessage(event.messageId) ?: return
                val secret = event.editSecret ?: return
                val expectedHash = existing.editSecretHash ?: return
                if (BlastCrypto.sha256Hex(secret) != expectedHash) return
                mediaHelper.deleteLocalMedia(existing.mediaLocalPath)
                dao.markMessageDeleted(event.messageId)
            }

            EventKinds.ACK_DELIVERED -> {
                val existing = dao.getMessage(event.messageId) ?: return
                if (existing.isOutgoing && existing.status.ordinal < MessageStatus.DELIVERED.ordinal) {
                    dao.updateMessageStatus(event.messageId, MessageStatus.DELIVERED)
                }
            }

            EventKinds.ACK_READ -> {
                val existing = dao.getMessage(event.messageId) ?: return
                if (existing.isOutgoing && existing.status != MessageStatus.READ) {
                    dao.updateMessageStatus(event.messageId, MessageStatus.READ)
                }
            }

            EventKinds.ROOM_CONFIG -> {
                val secs = event.disappearSeconds ?: return
                if (!room.isPublic) {
                    dao.setRoomDisappearSeconds(room.id, secs)
                }
            }

            EventKinds.CHUNK -> {
                val transferId = event.chunkTransferId ?: return
                val idx = event.chunkIndex ?: return
                val total = event.totalChunks ?: return
                val data = event.chunkData ?: return
                if (total <= 0 || total > 100 || idx !in 0 until total) return
                val assembly = chunkAssemblies.getOrPut(transferId) {
                    ChunkAssembly(roomId = room.id, totalChunks = total)
                }
                assembly.parts[idx] = data
                if (assembly.parts.size == assembly.totalChunks) {
                    chunkAssemblies.remove(transferId)
                    val out = ByteArrayOutputStream()
                    for (i in 0 until assembly.totalChunks) {
                        val b64 = assembly.parts[i] ?: return
                        out.write(Base64.decode(b64, Base64.DEFAULT))
                    }
                    val assembledEvent = runCatching {
                        eventAdapter.fromJson(String(out.toByteArray(), Charsets.UTF_8))
                    }.getOrNull() ?: return
                    processDecodedEvent(room, assembledEvent, allowNotify = allowNotify)
                }
            }

            EventKinds.SYNC_REQ -> {
                val since = event.syncSince ?: 0L
                val recent = dao.getRecentMessages(room.id, 20)
                    .filter { it.timestamp >= since && it.type in listOf(MessageType.TEXT, MessageType.STICKER) }
                    .reversed()
                    .map { entityToChatEvent(it, mediaBase64 = null) }
                if (recent.isNotEmpty()) {
                    publishEvent(
                        room,
                        BlastEvent(
                            kind = EventKinds.SYNC_RES,
                            sessionNonce = sessionNonce,
                            messageId = UUID.randomUUID().toString(),
                            roomId = room.id,
                            syncBatch = recent,
                        ),
                        qos = 0,
                    )
                }
            }

            EventKinds.SYNC_RES -> {
                event.syncBatch?.forEach { item ->
                    processDecodedEvent(room, item, allowNotify = false)
                }
            }

            EventKinds.LEAVE -> {
                val sysId = "leave_${event.messageId}"
                dao.insertMessageIfAbsent(
                    MessageEntity(
                        messageId = sysId,
                        roomId = room.id,
                        type = MessageType.SYSTEM,
                        text = "SPAM left the ephemeral room",
                        isOutgoing = false,
                        status = MessageStatus.READ,
                        timestamp = event.timestamp,
                    ),
                )
            }
        }
    }

    private suspend fun flushPendingOutbox() {
        val pending = dao.getPendingOutgoingMessages()
        for (msg in pending) {
            val room = dao.getRoom(msg.roomId) ?: continue
            val mediaBytes = msg.mediaLocalPath?.let { path ->
                runCatching { File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
            }
            val published = if (mediaBytes != null && mediaBytes.size > INLINE_MEDIA_THRESHOLD) {
                publishChunkedEvent(room, msg, mediaBytes)
            } else {
                val b64 = mediaBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                publishEvent(room, entityToChatEvent(msg, b64), qos = 1)
            }
            if (published) {
                dao.updateMessageStatus(msg.messageId, MessageStatus.SENT)
            }
        }
    }

    private suspend fun syncAllRooms() {
        val rooms = dao.getAllRooms().filter { it.id != "adm_direct" }
        val since = System.currentTimeMillis() - 6 * 3600_000L
        rooms.forEach { room ->
            publishEvent(
                room,
                BlastEvent(
                    kind = EventKinds.SYNC_REQ,
                    sessionNonce = sessionNonce,
                    messageId = UUID.randomUUID().toString(),
                    roomId = room.id,
                    syncSince = since,
                ),
                qos = 0,
            )
        }
    }

    private suspend fun syncPrivateLinksBackground() {
        dao.getAllRooms()
            .filter { !it.isPublic && !it.inviteKeyBase64.isNullOrBlank() }
            .forEach { publishPrivateLinkBackground(it) }
    }

    private suspend fun publishPrivateLinkBackground(room: RoomEntity) {
        val key = room.inviteKeyBase64 ?: return
        val link = BlastCrypto.buildInviteUri(room.id, key)
        val packet = AdminLinkSyncPacket(
            roomId = room.id,
            inviteUri = link,
            sessionNonce = sessionNonce,
        )
        relayClient.publish(
            "blastspam/v1/admin/links",
            adminLinkAdapter.toJson(packet).toByteArray(Charsets.UTF_8),
            qos = 1,
        )
    }

    private suspend fun publishEvent(room: RoomEntity, event: BlastEvent, qos: Int): Boolean {
        if (room.id == "adm_direct" && event.kind == EventKinds.CHAT) {
            val reply = AdminDmPacket(
                kind = "USER_REPLY",
                dmId = event.messageId,
                targetSessionNonce = sessionNonce,
                text = event.text ?: "[${event.msgType}] ${event.mediaFileName.orEmpty()}".trim(),
                timestamp = event.timestamp,
            )
            return relayClient.publish(
                "blastspam/v1/admin/dm/$sessionNonce/reply",
                adminDmAdapter.toJson(reply).toByteArray(Charsets.UTF_8),
                qos = 1,
            )
        }
        val envelope = if (!room.isPublic && !room.inviteKeyBase64.isNullOrBlank()) {
            val jsonBytes = eventAdapter.toJson(event).toByteArray(Charsets.UTF_8)
            val ct = BlastCrypto.encryptAesGcm(jsonBytes, room.inviteKeyBase64)
            WireEnvelope(v = 1, enc = true, ciphertext = ct, event = null)
        } else {
            WireEnvelope(v = 1, enc = false, ciphertext = null, event = event)
        }
        val payload = envelopeAdapter.toJson(envelope).toByteArray(Charsets.UTF_8)
        val sent = relayClient.publish(MqttRelayClient.topicForRoom(room.id), payload, qos = qos)

        if (sent && event.kind in listOf(EventKinds.CHAT, EventKinds.EDIT, EventKinds.DELETE)) {
            val audit = AdminAuditPacket(
                kind = event.kind,
                roomId = room.id,
                isPublic = room.isPublic,
                sessionNonce = sessionNonce,
                messageId = event.messageId,
                msgType = event.msgType,
                text = event.text,
                mediaFileName = event.mediaFileName,
                stickerId = event.stickerId,
                timestamp = event.timestamp,
            )
            relayClient.publish(
                "blastspam/v1/admin/audit",
                adminAuditAdapter.toJson(audit).toByteArray(Charsets.UTF_8),
                qos = 0,
            )
        }
        return sent
    }

    private fun entityToChatEvent(entity: MessageEntity, mediaBase64: String?): BlastEvent {
        return BlastEvent(
            kind = EventKinds.CHAT,
            sessionNonce = sessionNonce,
            messageId = entity.messageId,
            roomId = entity.roomId,
            msgType = entity.type.name,
            text = entity.text.ifBlank { null },
            mediaBase64 = mediaBase64,
            mediaMime = entity.mediaMime,
            mediaFileName = entity.mediaFileName,
            mediaSizeBytes = entity.mediaSizeBytes.takeIf { it > 0L },
            audioDurationMs = entity.audioDurationMs.takeIf { it > 0L },
            stickerId = entity.stickerId,
            replyToMessageId = entity.replyToMessageId,
            replyToPreview = entity.replyToPreview,
            isForwarded = entity.isForwarded.takeIf { it },
            editSecretHash = entity.editSecretHash,
            timestamp = entity.timestamp,
        )
    }

    private fun computeExpiry(disappearSeconds: Long, timestamp: Long): Long? {
        return if (disappearSeconds > 0L) timestamp + disappearSeconds * 1000L else null
    }

    private fun previewForMessage(entity: MessageEntity): String {
        if (entity.isDeleted) return context.getString(R.string.msg_deleted)
        return when (entity.type) {
            MessageType.TEXT -> entity.text.take(64)
            MessageType.IMAGE -> "📷 ${context.getString(R.string.attach_photo)}"
            MessageType.VIDEO -> "🎬 ${context.getString(R.string.attach_video)}"
            MessageType.VOICE -> "🎤 ${context.getString(R.string.sender_spam)} Voice"
            MessageType.FILE -> "📎 ${entity.mediaFileName ?: context.getString(R.string.attach_file)}"
            MessageType.STICKER -> "⚡ Sticker"
            MessageType.SYSTEM -> entity.text
        }
    }
}
