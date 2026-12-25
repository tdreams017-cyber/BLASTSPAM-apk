package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.BlastCrypto
import com.example.data.local.AppLanguage
import com.example.data.local.BlastDatabase
import com.example.data.local.BlastSettings
import com.example.data.local.MessageEntity
import com.example.data.local.RoomEntity
import com.example.data.media.VoiceAudioManager
import com.example.data.media.VoicePlaybackState
import com.example.data.media.VoiceRecordingState
import com.example.data.network.ConnectionState
import com.example.data.repository.BlastRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ComposerContext(
    val replyTo: MessageEntity? = null,
    val editing: MessageEntity? = null,
)

class BlastViewModel(
    private val repository: BlastRepository,
    val voiceManager: VoiceAudioManager,
) : ViewModel() {

    private val _selectedRoomId = MutableStateFlow(BlastDatabase.PUBLIC_ROOM_ID)
    val selectedRoomId: StateFlow<String> = _selectedRoomId.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _composerContext = MutableStateFlow(ComposerContext())
    val composerContext: StateFlow<ComposerContext> = _composerContext.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    val connectionState: StateFlow<ConnectionState> = repository.connectionState

    val settings: StateFlow<BlastSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BlastSettings())

    val rooms: StateFlow<List<RoomEntity>> = repository.roomsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeRoom: StateFlow<RoomEntity?> = combine(rooms, _selectedRoomId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<MessageEntity>> = _selectedRoomId
        .flatMapLatest { roomId -> repository.observeMessages(roomId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isTypingInActiveRoom: StateFlow<Boolean> = combine(
        repository.typingRooms,
        _selectedRoomId,
    ) { typingSet, roomId -> roomId in typingSet }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val recordingState: StateFlow<VoiceRecordingState> = voiceManager.recordingState
    val playbackState: StateFlow<VoicePlaybackState> = voiceManager.playbackState

    init {
        viewModelScope.launch {
            repository.rateLimitEvents.collect {
                _toastEvents.emit("RATE_LIMITED")
            }
        }
    }

    fun setAppForeground(foreground: Boolean) {
        repository.isAppForeground = foreground
        if (foreground) {
            viewModelScope.launch { repository.markRoomRead(_selectedRoomId.value) }
        }
    }

    fun selectRoom(roomId: String) {
        _selectedRoomId.value = roomId
        repository.activeVisibleRoomId = roomId
        _composerContext.value = ComposerContext()
        viewModelScope.launch {
            repository.markRoomRead(roomId)
        }
    }

    fun onComposerTextChanged(newText: String) {
        _composerText.value = newText
        if (newText.isNotBlank() && _composerContext.value.editing == null) {
            repository.sendTypingPulse(_selectedRoomId.value)
        }
    }

    fun startReply(message: MessageEntity) {
        _composerContext.value = ComposerContext(replyTo = message, editing = null)
    }

    fun startEdit(message: MessageEntity) {
        if (!message.isOutgoing || message.editSecret == null || message.isDeleted) return
        _composerContext.value = ComposerContext(replyTo = null, editing = message)
        _composerText.value = message.text
    }

    fun clearComposerContext() {
        val wasEditing = _composerContext.value.editing != null
        _composerContext.value = ComposerContext()
        if (wasEditing) {
            _composerText.value = ""
        }
    }

    fun sendCurrentText() {
        val text = _composerText.value.trim()
        if (text.isEmpty()) return
        val ctx = _composerContext.value
        val roomId = _selectedRoomId.value
        _composerText.value = ""
        _composerContext.value = ComposerContext()

        viewModelScope.launch {
            if (ctx.editing != null) {
                repository.editMessage(ctx.editing.messageId, text)
            } else {
                repository.sendTextMessage(roomId, text, replyTo = ctx.replyTo)
            }
        }
    }

    fun sendSticker(stickerId: String) {
        val reply = _composerContext.value.replyTo
        _composerContext.value = ComposerContext()
        viewModelScope.launch {
            repository.sendSticker(_selectedRoomId.value, stickerId, replyTo = reply)
        }
    }

    fun sendImage(uri: Uri) {
        val reply = _composerContext.value.replyTo
        _composerContext.value = ComposerContext()
        viewModelScope.launch {
            repository.sendImageUri(_selectedRoomId.value, uri, replyTo = reply)
                .onFailure { _toastEvents.emit(it.message ?: "Image error") }
        }
    }

    fun sendVideoOrFile(uri: Uri, isVideo: Boolean) {
        val reply = _composerContext.value.replyTo
        _composerContext.value = ComposerContext()
        viewModelScope.launch {
            repository.sendVideoOrFileUri(_selectedRoomId.value, uri, isVideo, replyTo = reply)
                .onFailure { _toastEvents.emit(it.message ?: "File error") }
        }
    }

    fun startVoiceRecording(): Boolean {
        val msgId = java.util.UUID.randomUUID().toString()
        val file = repository.mediaHelper.newVoiceOutputFile(msgId)
        return voiceManager.startRecording(file)
    }

    fun finishAndSendVoiceRecording() {
        val result = voiceManager.finishRecording() ?: return
        val (file, durationMs) = result
        val reply = _composerContext.value.replyTo
        _composerContext.value = ComposerContext()
        viewModelScope.launch {
            repository.sendVoiceFile(_selectedRoomId.value, file, durationMs, replyTo = reply)
                .onFailure { _toastEvents.emit(it.message ?: "Voice error") }
        }
    }

    fun cancelVoiceRecording() {
        voiceManager.cancelRecording()
    }

    fun toggleVoicePlayback(message: MessageEntity) {
        val path = message.mediaLocalPath ?: return
        voiceManager.togglePlayback(message.messageId, path)
    }

    fun deleteForEveryone(messageId: String) {
        viewModelScope.launch { repository.deleteMessageForEveryone(messageId) }
    }

    fun deleteLocally(messageId: String) {
        viewModelScope.launch { repository.deleteMessageLocally(messageId) }
    }

    fun forwardMessage(message: MessageEntity, targetRoomId: String) {
        viewModelScope.launch {
            repository.forwardMessage(message, targetRoomId)
        }
    }

    fun createPrivateRoom(disappearSeconds: Long = 0L, onCreated: (RoomEntity) -> Unit = {}) {
        viewModelScope.launch {
            val room = repository.createPrivateRoom(disappearSeconds)
            selectRoom(room.id)
            onCreated(room)
        }
    }

    fun joinByInviteLink(rawLink: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val room = repository.joinPrivateRoomByInvite(rawLink)
            if (room != null) {
                selectRoom(room.id)
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun handleIncomingDeepLink(rawUri: String?) {
        if (rawUri.isNullOrBlank()) return
        if (BlastCrypto.parseInviteLink(rawUri) != null) {
            joinByInviteLink(rawUri) {}
        }
    }

    fun toggleMuteRoom(room: RoomEntity) {
        viewModelScope.launch { repository.setRoomMuted(room.id, !room.isMuted) }
    }

    fun setDisappearTimer(roomId: String, seconds: Long) {
        viewModelScope.launch { repository.setDisappearTimer(roomId, seconds) }
    }

    fun leavePrivateRoom(roomId: String) {
        viewModelScope.launch {
            repository.leaveAndDeletePrivateRoom(roomId)
            if (_selectedRoomId.value == roomId) {
                selectRoom(BlastDatabase.PUBLIC_ROOM_ID)
            }
        }
    }

    fun openFile(message: MessageEntity) {
        val path = message.mediaLocalPath ?: return
        repository.mediaHelper.openMediaWithSystem(path, message.mediaMime)
    }

    fun saveMedia(message: MessageEntity, onSaved: (Boolean) -> Unit) {
        val path = message.mediaLocalPath ?: return
        viewModelScope.launch {
            val res = repository.mediaHelper.saveToDeviceDownloads(
                localPath = path,
                fileName = message.mediaFileName ?: "spam_${message.messageId.take(6)}",
                mimeType = message.mediaMime ?: "application/octet-stream",
            )
            onSaved(res.isSuccess)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setNotificationsEnabled(enabled) }
    }

    fun setShowMessagePreview(show: Boolean) {
        viewModelScope.launch { repository.setShowMessagePreview(show) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun setCustomRelayUrl(url: String) {
        viewModelScope.launch { repository.setCustomRelayUrl(url) }
    }

    fun clearPublicCache() {
        viewModelScope.launch { repository.clearPublicCache() }
    }

    fun reconnectRelay() = repository.reconnectNow()

    fun buildInviteLink(room: RoomEntity): String? {
        val key = room.inviteKeyBase64 ?: return null
        return BlastCrypto.buildInviteUri(room.id, key)
    }

    override fun onCleared() {
        voiceManager.stopPlayback()
        voiceManager.cancelRecording()
        super.onCleared()
    }

    class Factory(
        private val repository: BlastRepository,
        private val voiceManager: VoiceAudioManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BlastViewModel(repository, voiceManager) as T
        }
    }
}
