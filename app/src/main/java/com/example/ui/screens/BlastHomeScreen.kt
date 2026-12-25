package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.BlastDatabase
import com.example.data.local.MessageEntity
import com.example.data.local.RoomEntity
import com.example.ui.BlastViewModel
import com.example.ui.components.BlastSpamLogoMark
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.MessageBubbleItem
import com.example.ui.theme.BlastCharcoal
import com.example.ui.theme.BlastDarkGrey
import com.example.ui.theme.BlastDeepPurple
import com.example.ui.theme.BlastDivider
import com.example.ui.theme.BlastElectricPurple
import com.example.ui.theme.BlastMutedGrey
import com.example.ui.theme.BlastNeonPurple
import com.example.ui.theme.BlastObsidian
import com.example.ui.theme.BlastRed
import com.example.ui.theme.BlastWhite
import kotlinx.coroutines.launch

@Composable
fun BlastHomeScreen(viewModel: BlastViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rooms by viewModel.rooms.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val composerContext by viewModel.composerContext.collectAsStateWithLifecycle()
    val isTyping by viewModel.isTypingInActiveRoom.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showAttachSheet by remember { mutableStateOf(false) }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var selectedMessageForActions by remember { mutableStateOf<MessageEntity?>(null) }
    var forwardingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var lightboxMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var shareInviteUri by remember { mutableStateOf<String?>(null) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { viewModel.sendImage(it) } }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { viewModel.sendVideoOrFile(it, isVideo = true) } }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.sendVideoOrFile(it, isVideo = false) } }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            Toast.makeText(context, context.getString(R.string.voice_permission_needed), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            val display = if (msg == "RATE_LIMITED") context.getString(R.string.msg_rate_limited) else msg
            Toast.makeText(context, display, Toast.LENGTH_SHORT).show()
        }
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)

    BackHandler(enabled = drawerState.isOpen || showEmojiDrawer || activeRoom?.isPublic == false) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showEmojiDrawer -> showEmojiDrawer = false
            activeRoom?.isPublic == false -> viewModel.selectRoom(BlastDatabase.PUBLIC_ROOM_ID)
        }
    }

    val onStartVoice = {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            viewModel.startVoiceRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        Unit
    }

    val onCopyText: (String) -> Unit = { txt ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("SPAM", txt))
        Toast.makeText(context, context.getString(R.string.msg_copied), Toast.LENGTH_SHORT).show()
    }

    val onShareText: (String) -> Unit = { link ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, link)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.private_share_invite)))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        val drawerContent: @Composable () -> Unit = {
            RoomsPanel(
                rooms = rooms,
                activeRoomId = activeRoom?.id ?: BlastDatabase.PUBLIC_ROOM_ID,
                onSelectRoom = { roomId ->
                    viewModel.selectRoom(roomId)
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
                onCreatePrivateRoom = {
                    viewModel.createPrivateRoom { created ->
                        viewModel.buildInviteLink(created)?.let { shareInviteUri = it }
                    }
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
                onOpenJoinDialog = {
                    showJoinDialog = true
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
                onOpenSettings = {
                    showSettingsSheet = true
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
            )
        }

        val chatPane: @Composable () -> Unit = {
            ChatPane(
                activeRoom = activeRoom,
                messages = messages,
                connectionState = connectionState,
                composerText = composerText,
                composerContext = composerContext,
                isTyping = isTyping,
                recordingState = recordingState,
                playbackState = playbackState,
                showEmojiDrawer = showEmojiDrawer,
                showMenuIcon = !isWideScreen,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onOpenSettings = { showSettingsSheet = true },
                onReconnect = { viewModel.reconnectRelay() },
                onToggleMute = { activeRoom?.let { viewModel.toggleMuteRoom(it) } },
                onShareInvite = { activeRoom?.let { r -> viewModel.buildInviteLink(r)?.let { shareInviteUri = it } } },
                onOpenTimer = { showTimerDialog = true },
                onLeaveRoom = { activeRoom?.let { viewModel.leavePrivateRoom(it.id) } },
                onTextChange = { viewModel.onComposerTextChanged(it) },
                onSendClick = { viewModel.sendCurrentText() },
                onAttachClick = { showAttachSheet = true },
                onToggleEmojiDrawer = { showEmojiDrawer = !showEmojiDrawer },
                onEmojiSelected = { emoji -> viewModel.onComposerTextChanged(composerText + emoji) },
                onStickerSelected = { stickerId ->
                    viewModel.sendSticker(stickerId)
                    showEmojiDrawer = false
                },
                onStartVoiceRecord = onStartVoice,
                onFinishVoiceRecord = { viewModel.finishAndSendVoiceRecording() },
                onCancelVoiceRecord = { viewModel.cancelVoiceRecording() },
                onClearContext = { viewModel.clearComposerContext() },
                onLongPressMessage = { selectedMessageForActions = it },
                onImageClick = { lightboxMessage = it },
                onVideoClick = { lightboxMessage = it },
                onFileClick = { viewModel.openFile(it) },
                onVoiceToggle = { viewModel.toggleVoicePlayback(it) },
            )
        }

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize().background(BlastCharcoal)) {
                Box(modifier = Modifier.width(300.dp).fillMaxHeight()) {
                    drawerContent()
                }
                VerticalDivider(color = BlastDivider)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    chatPane()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = BlastObsidian,
                        drawerContentColor = BlastWhite,
                        modifier = Modifier.width(300.dp),
                    ) {
                        drawerContent()
                    }
                },
                content = chatPane,
            )
        }
    }

    if (showAttachSheet) {
        AttachMediaSheet(
            onDismiss = { showAttachSheet = false },
            onPickImage = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPickVideo = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            onPickFile = {
                filePicker.launch(arrayOf("*/*"))
            },
        )
    }

    selectedMessageForActions?.let { msg ->
        MessageActionsSheet(
            message = msg,
            onDismiss = { selectedMessageForActions = null },
            onReply = { viewModel.startReply(msg) },
            onEdit = { viewModel.startEdit(msg) },
            onDeleteEveryone = { viewModel.deleteForEveryone(msg.messageId) },
            onDeleteLocal = { viewModel.deleteLocally(msg.messageId) },
            onForward = { forwardingMessage = msg },
            onCopyText = { onCopyText(msg.text) },
            onSaveMedia = {
                viewModel.saveMedia(msg) { ok ->
                    if (ok) Toast.makeText(context, context.getString(R.string.msg_saved), Toast.LENGTH_SHORT).show()
                }
            },
            onOpenFile = { viewModel.openFile(msg) },
        )
    }

    forwardingMessage?.let { msg ->
        ForwardMessageDialog(
            rooms = rooms,
            onSelectRoom = { targetId -> viewModel.forwardMessage(msg, targetId) },
            onDismiss = { forwardingMessage = null },
        )
    }

    lightboxMessage?.let { msg ->
        MediaLightboxDialog(
            message = msg,
            onSave = {
                viewModel.saveMedia(msg) { ok ->
                    if (ok) Toast.makeText(context, context.getString(R.string.msg_saved), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { lightboxMessage = null },
        )
    }

    if (showJoinDialog) {
        JoinInviteDialog(
            onDismiss = { showJoinDialog = false },
            onJoin = { raw, cb -> viewModel.joinByInviteLink(raw, cb) },
        )
    }

    shareInviteUri?.let { link ->
        ShareInviteDialog(
            inviteLink = link,
            onCopy = onCopyText,
            onShare = onShareText,
            onDismiss = { shareInviteUri = null },
        )
    }

    if (showTimerDialog && activeRoom != null && activeRoom?.isPublic == false) {
        DisappearTimerDialog(
            currentSeconds = activeRoom?.disappearSeconds ?: 0L,
            onSelect = { secs -> activeRoom?.let { viewModel.setDisappearTimer(it.id, secs) } },
            onDismiss = { showTimerDialog = false },
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            settings = settings,
            onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
            onTogglePreview = { viewModel.setShowMessagePreview(it) },
            onSelectLanguage = { viewModel.setLanguage(it) },
            onSaveRelayUrl = { viewModel.setCustomRelayUrl(it) },
            onClearPublicCache = { viewModel.clearPublicCache() },
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun RoomsPanel(
    rooms: List<RoomEntity>,
    activeRoomId: String,
    onSelectRoom: (String) -> Unit,
    onCreatePrivateRoom: () -> Unit,
    onOpenJoinDialog: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val publicRooms = rooms.filter { it.isPublic }
    val privateRooms = rooms.filter { !it.isPublic }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BlastObsidian)
            .navigationBarsPadding()
            .padding(top = 40.dp, bottom = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            BlastSpamLogoMark(size = 36.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.brand_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = BlastWhite,
                )
                Text(
                    text = stringResource(R.string.brand_slogan),
                    style = MaterialTheme.typography.labelSmall,
                    color = BlastElectricPurple,
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("drawer_settings_button")) {
                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.cd_settings), tint = BlastMutedGrey)
            }
        }

        HorizontalDivider(color = BlastDivider, modifier = Modifier.padding(vertical = 8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.rooms_section_public),
                    style = MaterialTheme.typography.labelSmall,
                    color = BlastMutedGrey,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            items(publicRooms, key = { it.id }) { room ->
                RoomListCard(
                    room = room,
                    selected = room.id == activeRoomId,
                    onClick = { onSelectRoom(room.id) },
                )
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.rooms_section_private),
                    style = MaterialTheme.typography.labelSmall,
                    color = BlastMutedGrey,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            if (privateRooms.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.rooms_empty_private),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BlastMutedGrey,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            } else {
                items(privateRooms, key = { it.id }) { room ->
                    RoomListCard(
                        room = room,
                        selected = room.id == activeRoomId,
                        onClick = { onSelectRoom(room.id) },
                    )
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Button(
                onClick = onCreatePrivateRoom,
                colors = ButtonDefaults.buttonColors(containerColor = BlastNeonPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_private_room_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.private_create), fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onOpenJoinDialog,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BlastDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("join_private_room_button"),
            ) {
                Icon(Icons.Default.Link, contentDescription = null, tint = BlastElectricPurple, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.private_join), color = BlastWhite)
            }
        }
    }
}

@Composable
private fun RoomListCard(
    room: RoomEntity,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) BlastDeepPurple else BlastDarkGrey,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) BlastNeonPurple else BlastDivider),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("room_item_${room.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            Surface(
                color = if (selected) BlastNeonPurple else BlastObsidian,
                shape = CircleShape,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (room.isPublic) Icons.Default.Public else Icons.Default.Lock,
                        contentDescription = null,
                        tint = BlastWhite,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (room.isPublic) stringResource(R.string.room_public_name)
                    else "${stringResource(R.string.room_private_prefix)} • ${room.id.take(6)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = BlastWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = room.lastMessagePreview.ifBlank { stringResource(R.string.sender_spam) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = BlastMutedGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (room.isMuted) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = null,
                    tint = BlastMutedGrey,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (room.unreadCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = BlastNeonPurple,
                    shape = CircleShape,
                ) {
                    Text(
                        text = room.unreadCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = BlastWhite,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatPane(
    activeRoom: RoomEntity?,
    messages: List<MessageEntity>,
    connectionState: com.example.data.network.ConnectionState,
    composerText: String,
    composerContext: com.example.ui.ComposerContext,
    isTyping: Boolean,
    recordingState: com.example.data.media.VoiceRecordingState,
    playbackState: com.example.data.media.VoicePlaybackState,
    showEmojiDrawer: Boolean,
    showMenuIcon: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onReconnect: () -> Unit,
    onToggleMute: () -> Unit,
    onShareInvite: () -> Unit,
    onOpenTimer: () -> Unit,
    onLeaveRoom: () -> Unit,
    onTextChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onAttachClick: () -> Unit,
    onToggleEmojiDrawer: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onFinishVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onClearContext: () -> Unit,
    onLongPressMessage: (MessageEntity) -> Unit,
    onImageClick: (MessageEntity) -> Unit,
    onVideoClick: (MessageEntity) -> Unit,
    onFileClick: (MessageEntity) -> Unit,
    onVoiceToggle: (MessageEntity) -> Unit,
) {
    val listState = rememberLazyListState()
    var showRoomMenu by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size, activeRoom?.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = BlastCharcoal,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BlastObsidian,
                    titleContentColor = BlastWhite,
                ),
                navigationIcon = {
                    if (showMenuIcon) {
                        IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("open_rooms_button")) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.cd_rooms), tint = BlastWhite)
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BlastSpamLogoMark(size = 28.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.brand_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = BlastWhite,
                                maxLines = 1,
                            )
                            val roomLabel = when {
                                activeRoom == null || activeRoom.isPublic -> stringResource(R.string.room_public_name)
                                activeRoom.disappearSeconds > 0L -> "${stringResource(R.string.room_private_prefix)} • ${activeRoom.disappearSeconds}s"
                                else -> "${stringResource(R.string.room_private_prefix)} • E2EE"
                            }
                            Text(
                                text = roomLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = BlastElectricPurple,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    ConnectionStatusPill(state = connectionState, onClick = onReconnect)
                    Box {
                        IconButton(
                            onClick = { showRoomMenu = true },
                            modifier = Modifier.testTag("room_options_button"),
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_room_options), tint = BlastWhite)
                        }
                        DropdownMenu(
                            expanded = showRoomMenu,
                            onDismissRequest = { showRoomMenu = false },
                            containerColor = BlastObsidian,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (activeRoom?.isMuted == true) stringResource(R.string.private_unmute_room)
                                        else stringResource(R.string.private_mute_room),
                                        color = BlastWhite,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (activeRoom?.isMuted == true) Icons.AutoMirrored.Filled.VolumeUp
                                        else Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = null,
                                        tint = BlastNeonPurple,
                                    )
                                },
                                onClick = { showRoomMenu = false; onToggleMute() },
                            )
                            if (activeRoom?.isPublic == false) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.private_share_invite), color = BlastWhite) },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = BlastElectricPurple) },
                                    onClick = { showRoomMenu = false; onShareInvite() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.private_disappear_timer), color = BlastWhite) },
                                    leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null, tint = BlastWhite) },
                                    onClick = { showRoomMenu = false; onOpenTimer() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.private_leave_room), color = BlastRed) },
                                    leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = BlastRed) },
                                    onClick = { showRoomMenu = false; onLeaveRoom() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cd_settings), color = BlastWhite) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = BlastMutedGrey) },
                                onClick = { showRoomMenu = false; onOpenSettings() },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BlastSpamLogoMark(size = 72.dp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.empty_chat_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = BlastWhite,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_chat_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BlastMutedGrey,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("messages_list"),
                    contentPadding = PaddingValues(vertical = 10.dp),
                ) {
                    items(messages, key = { it.messageId }) { msg ->
                        MessageBubbleItem(
                            message = msg,
                            playbackState = playbackState,
                            onLongPress = onLongPressMessage,
                            onImageClick = onImageClick,
                            onVideoClick = onVideoClick,
                            onFileClick = onFileClick,
                            onVoiceToggle = onVoiceToggle,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isTyping) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(BlastNeonPurple),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.typing_spam),
                        style = MaterialTheme.typography.labelSmall,
                        color = BlastElectricPurple,
                        fontSize = 11.sp,
                    )
                }
            }

            HorizontalDivider(color = BlastDivider)

            ChatComposerBar(
                text = composerText,
                composerContext = composerContext,
                recordingState = recordingState,
                showEmojiDrawer = showEmojiDrawer,
                onTextChange = onTextChange,
                onSendClick = onSendClick,
                onAttachClick = onAttachClick,
                onToggleEmojiDrawer = onToggleEmojiDrawer,
                onEmojiSelected = onEmojiSelected,
                onStickerSelected = onStickerSelected,
                onStartVoiceRecord = onStartVoiceRecord,
                onFinishVoiceRecord = onFinishVoiceRecord,
                onCancelVoiceRecord = onCancelVoiceRecord,
                onClearContext = onClearContext,
            )
        }
    }
}
