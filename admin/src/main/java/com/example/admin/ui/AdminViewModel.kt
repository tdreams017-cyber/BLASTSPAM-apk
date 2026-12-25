package com.example.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.admin.data.AdminRepository
import com.example.admin.data.local.AdminDmEntity
import com.example.admin.data.local.AdminLanguage
import com.example.admin.data.local.AdminSettings
import com.example.admin.data.local.ObservedUserEntity
import com.example.admin.data.local.PrivateRoomLinkEntity
import com.example.admin.data.local.UserEventEntity
import com.example.admin.data.network.AdminConnectionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AdminTab {
    USERS,
    CHATS_AND_LINKS,
    SETTINGS,
}

class AdminViewModel(private val repository: AdminRepository) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AdminTab.USERS)
    val selectedTab: StateFlow<AdminTab> = _selectedTab.asStateFlow()

    private val _selectedUserNonce = MutableStateFlow<String?>(null)
    val selectedUserNonce: StateFlow<String?> = _selectedUserNonce.asStateFlow()

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    val selectedRoomId: StateFlow<String?> = _selectedRoomId.asStateFlow()

    private val _dmDraft = MutableStateFlow("")
    val dmDraft: StateFlow<String> = _dmDraft.asStateFlow()

    val connectionState: StateFlow<AdminConnectionState> = repository.connectionState

    val settings: StateFlow<AdminSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminSettings())

    val users: StateFlow<List<ObservedUserEntity>> = repository.usersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rooms: StateFlow<List<PrivateRoomLinkEntity>> = repository.roomsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedUser: StateFlow<ObservedUserEntity?> = combine(users, _selectedUserNonce) { list, nonce ->
        if (nonce == null) null else list.firstOrNull { it.sessionNonce == nonce }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedRoom: StateFlow<PrivateRoomLinkEntity?> = combine(rooms, _selectedRoomId) { list, rid ->
        if (rid == null) null else list.firstOrNull { it.roomId == rid }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedUserEvents: StateFlow<List<UserEventEntity>> = _selectedUserNonce
        .flatMapLatest { nonce -> if (nonce == null) flowOf(emptyList()) else repository.observeUserEvents(nonce) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedRoomEvents: StateFlow<List<UserEventEntity>> = _selectedRoomId
        .flatMapLatest { rid -> if (rid == null) flowOf(emptyList()) else repository.observeRoomEvents(rid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedUserDms: StateFlow<List<AdminDmEntity>> = _selectedUserNonce
        .flatMapLatest { nonce -> if (nonce == null) flowOf(emptyList()) else repository.observeDmsForUser(nonce) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(tab: AdminTab) {
        _selectedTab.value = tab
    }

    fun selectUser(sessionNonce: String?) {
        _selectedUserNonce.value = sessionNonce
        _dmDraft.value = ""
    }

    fun selectRoom(roomId: String?) {
        _selectedRoomId.value = roomId
    }

    fun onDmDraftChange(text: String) {
        _dmDraft.value = text
    }

    fun sendDmToSelectedUser() {
        val nonce = _selectedUserNonce.value ?: return
        val text = _dmDraft.value.trim()
        if (text.isEmpty()) return
        _dmDraft.value = ""
        viewModelScope.launch {
            repository.sendDirectMessage(nonce, text)
        }
    }

    fun setCustomRelayUrl(url: String) {
        viewModelScope.launch { repository.setCustomRelayUrl(url) }
    }

    fun setLanguage(language: AdminLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun clearLogs() {
        _selectedUserNonce.value = null
        _selectedRoomId.value = null
        viewModelScope.launch { repository.clearObservedLogs() }
    }

    fun reconnect() = repository.reconnectNow()

    class Factory(private val repository: AdminRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminViewModel(repository) as T
        }
    }
}
