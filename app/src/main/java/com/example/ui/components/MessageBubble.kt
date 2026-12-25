package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.media.VoicePlaybackState
import com.example.ui.theme.BlastCharcoal
import com.example.ui.theme.BlastDarkGrey
import com.example.ui.theme.BlastDeepPurple
import com.example.ui.theme.BlastDivider
import com.example.ui.theme.BlastElectricPurple
import com.example.ui.theme.BlastElevatedGrey
import com.example.ui.theme.BlastMutedGrey
import com.example.ui.theme.BlastNeonPurple
import com.example.ui.theme.BlastObsidian
import com.example.ui.theme.BlastRed
import com.example.ui.theme.BlastWhite
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val URL_REGEX = Regex("""https?://[^\s<>()]+""", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleItem(
    message: MessageEntity,
    playbackState: VoicePlaybackState,
    onLongPress: (MessageEntity) -> Unit,
    onImageClick: (MessageEntity) -> Unit,
    onVideoClick: (MessageEntity) -> Unit,
    onFileClick: (MessageEntity) -> Unit,
    onVoiceToggle: (MessageEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (message.type == MessageType.SYSTEM) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = BlastDarkGrey.copy(alpha = 0.7f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = BlastMutedGrey,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
        return
    }

    val isOutgoing = message.isOutgoing
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (isOutgoing) 4.dp else 18.dp,
    )

    val containerColor = if (isOutgoing) BlastDeepPurple else BlastDarkGrey
    val borderColor = if (isOutgoing) BlastNeonPurple.copy(alpha = 0.5f) else BlastDivider

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = containerColor,
            shape = bubbleShape,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .widthIn(min = 128.dp, max = 320.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {
                        when (message.type) {
                            MessageType.IMAGE -> if (!message.isDeleted) onImageClick(message)
                            MessageType.VIDEO -> if (!message.isDeleted) onVideoClick(message)
                            MessageType.FILE -> if (!message.isDeleted) onFileClick(message)
                            MessageType.VOICE -> if (!message.isDeleted) onVoiceToggle(message)
                            else -> onLongPress(message)
                        }
                    },
                    onLongClick = { onLongPress(message) },
                )
                .testTag("message_bubble_${message.messageId}"),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                // Strict invariant: EVERY message displays ONLY "SPAM"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = BlastNeonPurple,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.sender_spam),
                        style = MaterialTheme.typography.labelMedium,
                        color = BlastElectricPurple,
                    )
                    if (message.isForwarded && !message.isDeleted) {
                        Text(
                            text = "• ${stringResource(R.string.msg_forwarded)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BlastMutedGrey,
                            fontSize = 10.sp,
                        )
                    }
                }

                if (!message.replyToPreview.isNullOrBlank() && !message.isDeleted) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = BlastObsidian.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BlastNeonPurple.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = stringResource(R.string.sender_spam),
                                style = MaterialTheme.typography.labelSmall,
                                color = BlastNeonPurple,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = message.replyToPreview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BlastMutedGrey,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                if (message.isDeleted) {
                    Text(
                        text = stringResource(R.string.msg_deleted),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = BlastMutedGrey,
                    )
                } else {
                    when (message.type) {
                        MessageType.TEXT -> {
                            LinkifiedMessageText(message.text)
                        }

                        MessageType.IMAGE -> {
                            val file = message.mediaLocalPath?.let(::File)
                            val previewPainter = if (LocalInspectionMode.current) {
                                painterResource(R.drawable.img_blast_brand_1798199146873)
                            } else null
                            AsyncImage(
                                model = file,
                                contentDescription = stringResource(R.string.attach_photo),
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }

                        MessageType.VIDEO -> {
                            Surface(
                                color = BlastObsidian,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = BlastMutedGrey.copy(alpha = 0.28f),
                                        modifier = Modifier.size(64.dp),
                                    )
                                    Surface(
                                        color = BlastNeonPurple,
                                        shape = CircleShape,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = stringResource(R.string.attach_video),
                                                tint = BlastWhite,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = message.mediaFileName ?: stringResource(R.string.attach_video),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BlastWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp),
                                    )
                                }
                            }
                        }

                        MessageType.VOICE -> {
                            VoiceBubbleContent(
                                message = message,
                                playbackState = playbackState,
                                onTogglePlay = { onVoiceToggle(message) },
                            )
                        }

                        MessageType.FILE -> {
                            Surface(
                                color = BlastElevatedGrey,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp),
                                ) {
                                    Surface(
                                        color = BlastNeonPurple.copy(alpha = 0.2f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                                contentDescription = stringResource(R.string.attach_file),
                                                tint = BlastElectricPurple,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.mediaFileName ?: "SPAM_file",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = BlastWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = formatBytes(message.mediaSizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BlastMutedGrey,
                                        )
                                    }
                                }
                            }
                        }

                        MessageType.STICKER -> {
                            SpamStickerCard(stickerId = message.stickerId)
                        }

                        MessageType.SYSTEM -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    if (message.isEdited && !message.isDeleted) {
                        Text(
                            text = stringResource(R.string.msg_edited),
                            style = MaterialTheme.typography.labelSmall,
                            color = BlastMutedGrey,
                            fontSize = 10.sp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = formatClock(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = BlastMutedGrey,
                        fontSize = 10.sp,
                    )
                    if (isOutgoing) {
                        Spacer(modifier = Modifier.width(5.dp))
                        MessageStatusIcon(message.status)
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkifiedMessageText(text: String) {
    val annotated = remember(text) {
        buildAnnotatedString {
            append(text)
            URL_REGEX.findAll(text).forEach { match ->
                addLink(
                    LinkAnnotation.Url(
                        url = match.value,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = BlastElectricPurple,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                    ),
                    start = match.range.first,
                    end = match.range.last + 1,
                )
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = BlastWhite,
    )
}

@Composable
private fun VoiceBubbleContent(
    message: MessageEntity,
    playbackState: VoicePlaybackState,
    onTogglePlay: () -> Unit,
) {
    val isActive = playbackState.activeMessageId == message.messageId
    val isPlaying = isActive && playbackState.isPlaying
    val durationMs = if (isActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        message.audioDurationMs.coerceAtLeast(1000L)
    }
    val progress = if (isActive && durationMs > 0L) {
        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(BlastObsidian.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        IconButton(onClick = onTogglePlay) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(BlastNeonPurple),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = BlastWhite,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = { progress },
                color = BlastNeonPurple,
                trackColor = BlastDivider,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatDuration(if (isActive) playbackState.positionMs else durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = BlastMutedGrey,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
    }
}

@Composable
private fun MessageStatusIcon(status: MessageStatus) {
    when (status) {
        MessageStatus.SENDING -> Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Sending",
            tint = BlastMutedGrey,
            modifier = Modifier.size(13.dp),
        )
        MessageStatus.SENT -> Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Sent",
            tint = BlastMutedGrey,
            modifier = Modifier.size(14.dp),
        )
        MessageStatus.DELIVERED -> Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = "Delivered",
            tint = BlastMutedGrey,
            modifier = Modifier.size(14.dp),
        )
        MessageStatus.READ -> Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = "Read",
            tint = BlastNeonPurple,
            modifier = Modifier.size(14.dp),
        )
        MessageStatus.FAILED -> Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Failed",
            tint = BlastRed,
            modifier = Modifier.size(13.dp),
        )
    }
}

fun formatClock(timestampMs: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(timestampMs))
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%02d:%02d".format(mins, secs)
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> "%.1f MB".format(bytes / (1024f * 1024f))
    }
}
