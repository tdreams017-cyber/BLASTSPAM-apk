package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppLanguage
import com.example.data.local.BlastSettings
import com.example.data.local.MessageEntity
import com.example.data.local.MessageType
import com.example.data.local.RoomEntity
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
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachMediaSheet(
    onDismiss: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickFile: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        contentColor = BlastWhite,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            SheetActionRow(
                icon = Icons.Default.Image,
                title = stringResource(R.string.attach_photo),
                tint = BlastNeonPurple,
                onClick = { onDismiss(); onPickImage() },
            )
            SheetActionRow(
                icon = Icons.Default.Videocam,
                title = stringResource(R.string.attach_video),
                tint = BlastElectricPurple,
                onClick = { onDismiss(); onPickVideo() },
            )
            SheetActionRow(
                icon = Icons.AutoMirrored.Filled.InsertDriveFile,
                title = stringResource(R.string.attach_file),
                tint = BlastWhite,
                onClick = { onDismiss(); onPickFile() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: MessageEntity,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDeleteEveryone: () -> Unit,
    onDeleteLocal: () -> Unit,
    onForward: () -> Unit,
    onCopyText: () -> Unit,
    onSaveMedia: () -> Unit,
    onOpenFile: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        contentColor = BlastWhite,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            if (!message.isDeleted) {
                SheetActionRow(
                    icon = Icons.AutoMirrored.Filled.Reply,
                    title = stringResource(R.string.action_reply),
                    tint = BlastNeonPurple,
                    onClick = { onDismiss(); onReply() },
                )
                if (message.type == MessageType.TEXT && message.text.isNotBlank()) {
                    SheetActionRow(
                        icon = Icons.Default.ContentCopy,
                        title = stringResource(R.string.action_copy),
                        tint = BlastWhite,
                        onClick = { onDismiss(); onCopyText() },
                    )
                }
                if (message.isOutgoing && message.editSecret != null && message.type == MessageType.TEXT) {
                    SheetActionRow(
                        icon = Icons.Default.Edit,
                        title = stringResource(R.string.action_edit),
                        tint = BlastElectricPurple,
                        onClick = { onDismiss(); onEdit() },
                    )
                }
                SheetActionRow(
                    icon = Icons.AutoMirrored.Filled.Forward,
                    title = stringResource(R.string.action_forward),
                    tint = BlastWhite,
                    onClick = { onDismiss(); onForward() },
                )
                if (message.mediaLocalPath != null) {
                    SheetActionRow(
                        icon = Icons.Default.Download,
                        title = stringResource(R.string.action_save),
                        tint = BlastWhite,
                        onClick = { onDismiss(); onSaveMedia() },
                    )
                    if (message.type == MessageType.FILE) {
                        SheetActionRow(
                            icon = Icons.Default.OpenInNew,
                            title = stringResource(R.string.action_open_file),
                            tint = BlastWhite,
                            onClick = { onDismiss(); onOpenFile() },
                        )
                    }
                }
                if (message.isOutgoing && message.editSecret != null) {
                    SheetActionRow(
                        icon = Icons.Default.DeleteForever,
                        title = stringResource(R.string.action_delete_everyone),
                        tint = BlastRed,
                        onClick = { onDismiss(); onDeleteEveryone() },
                    )
                }
            }
            SheetActionRow(
                icon = Icons.Default.Delete,
                title = stringResource(R.string.action_delete_local),
                tint = BlastMutedGrey,
                onClick = { onDismiss(); onDeleteLocal() },
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    title: String,
    tint: Color,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title, color = if (tint == BlastRed) BlastRed else BlastWhite) },
        leadingContent = { Icon(icon, contentDescription = title, tint = tint) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    )
}

@Composable
fun JoinInviteDialog(
    onDismiss: () -> Unit,
    onJoin: (String, (Boolean) -> Unit) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var showInvalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        titleContentColor = BlastWhite,
        textContentColor = BlastMutedGrey,
        title = { Text(stringResource(R.string.private_join)) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; showInvalid = false },
                    placeholder = { Text(stringResource(R.string.private_invite_hint)) },
                    singleLine = false,
                    maxLines = 3,
                    isError = showInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_link_input"),
                )
                if (showInvalid) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.private_invalid_link),
                        color = BlastRed,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onJoin(input) { ok ->
                        if (ok) onDismiss() else showInvalid = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BlastNeonPurple),
                modifier = Modifier.testTag("confirm_join_button"),
            ) {
                Text(stringResource(R.string.private_join_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cd_close), color = BlastMutedGrey)
            }
        },
    )
}

@Composable
fun ShareInviteDialog(
    inviteLink: String,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        titleContentColor = BlastWhite,
        title = { Text(stringResource(R.string.private_invite_link)) },
        text = {
            Column {
                Surface(
                    color = BlastDarkGrey,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BlastNeonPurple.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = inviteLink,
                        style = MaterialTheme.typography.labelSmall,
                        color = BlastElectricPurple,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { onCopy(inviteLink) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_copy))
                    }
                    Button(
                        onClick = { onShare(inviteLink) },
                        colors = ButtonDefaults.buttonColors(containerColor = BlastNeonPurple),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.private_share_invite))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cd_close), color = BlastMutedGrey)
            }
        },
    )
}

@Composable
fun DisappearTimerDialog(
    currentSeconds: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        0L to stringResource(R.string.timer_off),
        30L to stringResource(R.string.timer_30s),
        300L to stringResource(R.string.timer_5m),
        3600L to stringResource(R.string.timer_1h),
        86400L to stringResource(R.string.timer_24h),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        titleContentColor = BlastWhite,
        title = { Text(stringResource(R.string.private_disappear_timer)) },
        text = {
            Column {
                options.forEach { (secs, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(secs); onDismiss() }
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(
                            selected = currentSeconds == secs,
                            onClick = { onSelect(secs); onDismiss() },
                            colors = RadioButtonDefaults.colors(selectedColor = BlastNeonPurple),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, color = BlastWhite)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cd_close), color = BlastMutedGrey)
            }
        },
    )
}

@Composable
fun ForwardMessageDialog(
    rooms: List<RoomEntity>,
    onSelectRoom: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        titleContentColor = BlastWhite,
        title = { Text(stringResource(R.string.forward_to_title)) },
        text = {
            LazyColumn {
                items(rooms, key = { it.id }) { room ->
                    ListItem(
                        headlineContent = {
                            Text(
                                text = if (room.isPublic) stringResource(R.string.room_public_name)
                                else "${stringResource(R.string.room_private_prefix)} • ${room.id.take(6)}",
                                color = BlastWhite,
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = if (room.isPublic) Icons.Default.Public else Icons.Default.Lock,
                                contentDescription = null,
                                tint = BlastNeonPurple,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            onSelectRoom(room.id)
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cd_close), color = BlastMutedGrey)
            }
        },
    )
}

@Composable
fun MediaLightboxDialog(
    message: MessageEntity,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BlastCharcoal),
        ) {
            if (message.type == MessageType.IMAGE && message.mediaLocalPath != null) {
                var scale by remember { mutableFloatStateOf(1f) }
                AsyncImage(
                    model = File(message.mediaLocalPath),
                    contentDescription = stringResource(R.string.attach_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 4f)
                            }
                        }
                        .graphicsLayer(scaleX = scale, scaleY = scale),
                )
            } else if (message.type == MessageType.VIDEO && message.mediaLocalPath != null) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.fromFile(File(message.mediaLocalPath)))
                            start()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = BlastWhite,
                    )
                }
                IconButton(onClick = onSave) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = stringResource(R.string.action_save),
                        tint = BlastWhite,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: BlastSettings,
    onToggleNotifications: (Boolean) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSaveRelayUrl: (String) -> Unit,
    onClearPublicCache: () -> Unit,
    onDismiss: () -> Unit,
) {
    var relayDraft by remember(settings.customRelayUrl) { mutableStateOf(settings.customRelayUrl) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlastObsidian,
        contentColor = BlastWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = BlastWhite,
            )
            HorizontalDivider(color = BlastDivider)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_notifications), color = BlastWhite, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.settings_notifications_desc), style = MaterialTheme.typography.bodyMedium, color = BlastMutedGrey)
                }
                Switch(
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onToggleNotifications,
                    colors = SwitchDefaults.colors(checkedTrackColor = BlastNeonPurple),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_preview), color = BlastWhite, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.settings_preview_desc), style = MaterialTheme.typography.bodyMedium, color = BlastMutedGrey)
                }
                Switch(
                    checked = settings.showMessagePreview,
                    onCheckedChange = onTogglePreview,
                    colors = SwitchDefaults.colors(checkedTrackColor = BlastNeonPurple),
                )
            }

            HorizontalDivider(color = BlastDivider)

            Text(stringResource(R.string.settings_language), color = BlastWhite, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AppLanguage.SYSTEM to "System",
                    AppLanguage.ARABIC to "العربية",
                    AppLanguage.ENGLISH to "English",
                ).forEach { (lang, label) ->
                    val selected = settings.language == lang
                    Surface(
                        color = if (selected) BlastDeepPurple else BlastDarkGrey,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) BlastNeonPurple else BlastDivider),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { onSelectLanguage(lang) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, color = BlastWhite, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            HorizontalDivider(color = BlastDivider)

            Text(stringResource(R.string.settings_relay), color = BlastWhite, fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = relayDraft,
                onValueChange = { relayDraft = it },
                placeholder = { Text("wss://broker.emqx.io:8084/mqtt") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        relayDraft = ""
                        onSaveRelayUrl("")
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.settings_relay_reset))
                }
                Button(
                    onClick = { onSaveRelayUrl(relayDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = BlastNeonPurple),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Apply")
                }
            }

            OutlinedButton(
                onClick = { onClearPublicCache(); onDismiss() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = BlastRed, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_clear_public), color = BlastRed)
            }
        }
    }
}
