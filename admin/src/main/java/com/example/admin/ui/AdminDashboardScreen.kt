package com.example.admin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.admin.R
import com.example.admin.data.local.AdminDmEntity
import com.example.admin.data.local.AdminLanguage
import com.example.admin.data.local.AdminSettings
import com.example.admin.data.local.ObservedUserEntity
import com.example.admin.data.local.PrivateRoomLinkEntity
import com.example.admin.data.local.UserEventEntity
import com.example.admin.data.network.AdminConnectionState
import com.example.admin.ui.theme.AdminAmber
import com.example.admin.ui.theme.AdminCharcoal
import com.example.admin.ui.theme.AdminDarkGrey
import com.example.admin.ui.theme.AdminDeepPurple
import com.example.admin.ui.theme.AdminDivider
import com.example.admin.ui.theme.AdminElectricPurple
import com.example.admin.ui.theme.AdminLiveGreen
import com.example.admin.ui.theme.AdminMutedGrey
import com.example.admin.ui.theme.AdminNeonPurple
import com.example.admin.ui.theme.AdminObsidian
import com.example.admin.ui.theme.AdminRed
import com.example.admin.ui.theme.AdminWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(viewModel: AdminViewModel) {
    val context = LocalContext.current
    val tab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val links by viewModel.privateLinks.collectAsStateWithLifecycle()
    val selectedUser by viewModel.selectedUser.collectAsStateWithLifecycle()
    val selectedEvents by viewModel.selectedUserEvents.collectAsStateWithLifecycle()
    val selectedDms by viewModel.selectedUserDms.collectAsStateWithLifecycle()
    val dmDraft by viewModel.dmDraft.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    BackHandler(enabled = tab == AdminTab.USERS && selectedUser != null) {
        viewModel.selectUser(null)
    }

    val copyText: (String) -> Unit = { txt ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("BLAST_ADMIN", txt))
        Toast.makeText(context, context.getString(R.string.links_copied), Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        containerColor = AdminCharcoal,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AdminObsidian,
                    titleContentColor = AdminWhite,
                ),
                navigationIcon = {
                    if (tab == AdminTab.USERS && selectedUser != null) {
                        IconButton(onClick = { viewModel.selectUser(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AdminWhite)
                        }
                    } else {
                        Box(modifier = Modifier.padding(start = 12.dp)) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = AdminNeonPurple,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.brand_admin),
                            style = MaterialTheme.typography.titleLarge,
                            color = AdminWhite,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.brand_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminElectricPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    AdminConnectionPill(state = connectionState, onClick = { viewModel.reconnect() })
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = AdminObsidian,
                contentColor = AdminWhite,
            ) {
                NavigationBarItem(
                    selected = tab == AdminTab.USERS,
                    onClick = { viewModel.selectTab(AdminTab.USERS) },
                    icon = { Icon(Icons.Default.Group, contentDescription = stringResource(R.string.tab_users)) },
                    label = { Text("${stringResource(R.string.tab_users)} (${users.size})") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AdminWhite,
                        selectedTextColor = AdminElectricPurple,
                        indicatorColor = AdminDeepPurple,
                        unselectedIconColor = AdminMutedGrey,
                        unselectedTextColor = AdminMutedGrey,
                    ),
                    modifier = Modifier.testTag("tab_users"),
                )
                NavigationBarItem(
                    selected = tab == AdminTab.PRIVATE_LINKS,
                    onClick = { viewModel.selectTab(AdminTab.PRIVATE_LINKS) },
                    icon = { Icon(Icons.Default.Link, contentDescription = stringResource(R.string.tab_links)) },
                    label = { Text("${stringResource(R.string.tab_links)} (${links.size})") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AdminWhite,
                        selectedTextColor = AdminElectricPurple,
                        indicatorColor = AdminDeepPurple,
                        unselectedIconColor = AdminMutedGrey,
                        unselectedTextColor = AdminMutedGrey,
                    ),
                    modifier = Modifier.testTag("tab_links"),
                )
                NavigationBarItem(
                    selected = tab == AdminTab.SETTINGS,
                    onClick = { viewModel.selectTab(AdminTab.SETTINGS) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.tab_settings)) },
                    label = { Text(stringResource(R.string.tab_settings)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AdminWhite,
                        selectedTextColor = AdminElectricPurple,
                        indicatorColor = AdminDeepPurple,
                        unselectedIconColor = AdminMutedGrey,
                        unselectedTextColor = AdminMutedGrey,
                    ),
                    modifier = Modifier.testTag("tab_settings"),
                )
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            val isWide = maxWidth >= 720.dp
            when (tab) {
                AdminTab.USERS -> {
                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            UsersListPane(
                                users = users,
                                selectedNonce = selectedUser?.sessionNonce,
                                onSelectUser = { viewModel.selectUser(it.sessionNonce) },
                                modifier = Modifier.width(340.dp).fillMaxHeight(),
                            )
                            VerticalDivider(color = AdminDivider)
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                val u = selectedUser
                                if (u != null) {
                                    UserDetailAndDmPane(
                                        user = u,
                                        events = selectedEvents,
                                        dms = selectedDms,
                                        dmDraft = dmDraft,
                                        onDmDraftChange = viewModel::onDmDraftChange,
                                        onSendDm = viewModel::sendDmToSelectedUser,
                                    )
                                } else {
                                    EmptyCenterNotice(stringResource(R.string.users_empty))
                                }
                            }
                        }
                    } else {
                        val u = selectedUser
                        if (u == null) {
                            UsersListPane(
                                users = users,
                                selectedNonce = null,
                                onSelectUser = { viewModel.selectUser(it.sessionNonce) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            UserDetailAndDmPane(
                                user = u,
                                events = selectedEvents,
                                dms = selectedDms,
                                dmDraft = dmDraft,
                                onDmDraftChange = viewModel::onDmDraftChange,
                                onSendDm = viewModel::sendDmToSelectedUser,
                            )
                        }
                    }
                }

                AdminTab.PRIVATE_LINKS -> {
                    PrivateLinksDirectoryPane(
                        links = links,
                        onCopy = copyText,
                    )
                }

                AdminTab.SETTINGS -> {
                    AdminSettingsPane(
                        settings = settings,
                        onSelectLanguage = viewModel::setLanguage,
                        onSaveRelay = viewModel::setCustomRelayUrl,
                        onClearLogs = viewModel::clearLogs,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminConnectionPill(state: AdminConnectionState, onClick: () -> Unit) {
    val (color, text) = when (state) {
        AdminConnectionState.CONNECTED -> AdminLiveGreen to stringResource(R.string.status_connected)
        AdminConnectionState.CONNECTING -> AdminNeonPurple to stringResource(R.string.status_connecting)
        AdminConnectionState.RECONNECTING -> AdminAmber to stringResource(R.string.status_reconnecting)
        AdminConnectionState.OFFLINE -> AdminRed to stringResource(R.string.status_offline)
    }
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = AdminDarkGrey,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text, style = MaterialTheme.typography.labelSmall, color = AdminWhite, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun UsersListPane(
    users: List<ObservedUserEntity>,
    selectedNonce: String?,
    onSelectUser: (ObservedUserEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (users.isEmpty()) {
        Box(modifier = modifier) {
            EmptyCenterNotice(stringResource(R.string.users_empty))
        }
        return
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(users, key = { it.sessionNonce }) { user ->
            val selected = user.sessionNonce == selectedNonce
            Surface(
                color = if (selected) AdminDeepPurple else AdminDarkGrey,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (selected) AdminNeonPurple else AdminDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectUser(user) }
                    .testTag("admin_user_${user.adminUserId}"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp),
                ) {
                    Surface(
                        color = AdminNeonPurple.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = AdminElectricPurple)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = user.adminUserId,
                                style = MaterialTheme.typography.titleMedium,
                                color = AdminElectricPurple,
                            )
                            Text(
                                text = formatClock(user.lastSeenAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminMutedGrey,
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = user.lastMessageSnippet.ifBlank { "Active session" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = AdminWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${stringResource(R.string.user_messages_count)}: ${user.messageCount} • ${user.lastRoomId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminMutedGrey,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserDetailAndDmPane(
    user: ObservedUserEntity,
    events: List<UserEventEntity>,
    dms: List<AdminDmEntity>,
    dmDraft: String,
    onDmDraftChange: (String) -> Unit,
    onSendDm: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Admin-only User Header
        Surface(
            color = AdminObsidian,
            border = BorderStroke(1.dp, AdminDivider),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${stringResource(R.string.user_admin_id)}: ${user.adminUserId}",
                        style = MaterialTheme.typography.titleLarge,
                        color = AdminElectricPurple,
                    )
                    Surface(
                        color = AdminDeepPurple,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "${user.messageCount} msgs",
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminWhite,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${stringResource(R.string.user_last_seen)}: ${formatClock(user.lastSeenAt)} • Session: ${user.sessionNonce.take(10)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminMutedGrey,
                )
            }
        }

        // Combined Activity + Sent Admin DMs list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dms.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.user_dm_history),
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminNeonPurple,
                    )
                }
                items(dms, key = { it.dmId }) { dm ->
                    Surface(
                        color = AdminDeepPurple,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AdminNeonPurple.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(dm.text, style = MaterialTheme.typography.bodyLarge, color = AdminWhite)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${formatClock(dm.timestamp)} • " + if (dm.dispatched) {
                                    stringResource(R.string.user_dm_sent_badge)
                                } else {
                                    stringResource(R.string.user_dm_queued_badge)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dm.dispatched) AdminLiveGreen else AdminAmber,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.user_activity_log),
                    style = MaterialTheme.typography.labelMedium,
                    color = AdminMutedGrey,
                )
            }

            items(events, key = { it.eventId }) { ev ->
                Surface(
                    color = AdminDarkGrey,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AdminDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${ev.adminUserId} • ${ev.msgType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminElectricPurple,
                            )
                            Text(
                                text = formatClock(ev.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminMutedGrey,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(ev.previewText, style = MaterialTheme.typography.bodyMedium, color = AdminWhite)
                    }
                }
            }
        }

        // Send Private Message Bar
        HorizontalDivider(color = AdminDivider)
        Surface(color = AdminObsidian, modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                OutlinedTextField(
                    value = dmDraft,
                    onValueChange = onDmDraftChange,
                    placeholder = { Text(stringResource(R.string.user_dm_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_dm_input"),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = if (dmDraft.isNotBlank()) AdminNeonPurple else AdminDarkGrey,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = dmDraft.isNotBlank(), onClick = onSendDm)
                        .testTag("admin_dm_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.user_dm_send),
                            tint = AdminWhite,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateLinksDirectoryPane(
    links: List<PrivateRoomLinkEntity>,
    onCopy: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Explicit Read-Only Enforcement Banner (Admin CANNOT enter private rooms)
        Surface(
            color = AdminDeepPurple,
            border = BorderStroke(1.dp, AdminNeonPurple.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp),
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = AdminElectricPurple)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.links_readonly_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AdminWhite,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (links.isEmpty()) {
            EmptyCenterNotice(stringResource(R.string.links_empty))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(links, key = { it.roomId }) { link ->
                    Surface(
                        color = AdminDarkGrey,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, AdminDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("private_link_${link.roomId}"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "${stringResource(R.string.links_room_id)}: ${link.roomId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AdminElectricPurple,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${link.packetCount} pkts • ${formatClock(link.lastActivityAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AdminMutedGrey,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val displayLink = link.inviteUri ?: "blastspam://join/${link.roomId}"
                            Surface(
                                color = AdminObsidian,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AdminDivider),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (link.inviteUri != null) displayLink else "$displayLink\n${stringResource(R.string.links_key_missing)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (link.inviteUri != null) AdminWhite else AdminMutedGrey,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onCopy(displayLink) },
                                border = BorderStroke(1.dp, AdminNeonPurple.copy(alpha = 0.6f)),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = AdminElectricPurple, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.links_copy), color = AdminWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsPane(
    settings: AdminSettings,
    onSelectLanguage: (AdminLanguage) -> Unit,
    onSaveRelay: (String) -> Unit,
    onClearLogs: () -> Unit,
) {
    var relayDraft by remember(settings.customRelayUrl) { mutableStateOf(settings.customRelayUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            color = AdminDeepPurple,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AdminNeonPurple.copy(alpha = 0.45f)),
        ) {
            Text(
                text = stringResource(R.string.settings_note),
                style = MaterialTheme.typography.bodyMedium,
                color = AdminWhite,
                modifier = Modifier.padding(14.dp),
            )
        }

        Text(stringResource(R.string.settings_language), color = AdminWhite, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                AdminLanguage.SYSTEM to "System",
                AdminLanguage.ARABIC to "العربية",
                AdminLanguage.ENGLISH to "English",
            ).forEach { (lang, label) ->
                val selected = settings.language == lang
                Surface(
                    color = if (selected) AdminDeepPurple else AdminDarkGrey,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (selected) AdminNeonPurple else AdminDivider),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { onSelectLanguage(lang) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(label, color = AdminWhite, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        HorizontalDivider(color = AdminDivider)

        Text(stringResource(R.string.settings_relay), color = AdminWhite, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = relayDraft,
            onValueChange = { relayDraft = it },
            placeholder = { Text("wss://broker.emqx.io:8084/mqtt") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { relayDraft = ""; onSaveRelay("") },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.settings_relay_reset))
            }
            Button(
                onClick = { onSaveRelay(relayDraft) },
                colors = ButtonDefaults.buttonColors(containerColor = AdminNeonPurple),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("Apply")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onClearLogs,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, tint = AdminRed, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.settings_clear_logs), color = AdminRed)
        }
    }
}

@Composable
private fun EmptyCenterNotice(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = AdminMutedGrey,
        )
    }
}

private fun formatClock(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
