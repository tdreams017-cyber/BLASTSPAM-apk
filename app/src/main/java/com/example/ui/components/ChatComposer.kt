package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.media.VoiceRecordingState
import com.example.ui.ComposerContext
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

private val QUICK_EMOJIS = listOf(
    "⚡", "🔥", "💜", "💀", "👻", "😈", "🚀", "💣",
    "😂", "😭", "🤯", "👀", "🖤", "🫡", "🔒", "📡",
    "💯", "✌️", "🤝", "👏", "🎉", "⚠️", "💬", "✨",
)

@Composable
fun ChatComposerBar(
    text: String,
    composerContext: ComposerContext,
    recordingState: VoiceRecordingState,
    showEmojiDrawer: Boolean,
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
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BlastObsidian),
    ) {
        // Reply / Edit context bar
        AnimatedVisibility(visible = composerContext.replyTo != null || composerContext.editing != null) {
            Surface(
                color = BlastDarkGrey,
                border = BorderStroke(1.dp, BlastNeonPurple.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Icon(
                        imageVector = if (composerContext.editing != null) Icons.Default.Edit else Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        tint = BlastNeonPurple,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (composerContext.editing != null) {
                                stringResource(R.string.action_edit)
                            } else {
                                "${stringResource(R.string.action_reply)} • ${stringResource(R.string.sender_spam)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = BlastElectricPurple,
                        )
                        val snippet = composerContext.editing?.text ?: composerContext.replyTo?.text.orEmpty()
                            .ifBlank { composerContext.replyTo?.mediaFileName ?: "SPAM" }
                        Text(
                            text = snippet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = BlastMutedGrey,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onClearContext) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = BlastMutedGrey,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        if (recordingState.isRecording) {
            // Live Voice Recording Strip
            Surface(
                color = BlastDeepPurple,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BlastNeonPurple),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    IconButton(onClick = onCancelVoiceRecord) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Cancel recording",
                            tint = BlastRed,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        val amp = recordingState.amplitude.coerceIn(0.12f, 1f)
                        repeat(10) { idx ->
                            val factor = ((idx % 3 + 1) * 0.25f + amp).coerceIn(0.2f, 1f)
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((22 * factor).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(BlastNeonPurple),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatDuration(recordingState.elapsedMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = BlastWhite,
                        )
                    }
                    IconButton(onClick = onFinishVoiceRecord) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(BlastNeonPurple),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send),
                                tint = BlastWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        } else {
            // Standard Text & Media Composer Row
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Surface(
                    color = BlastDarkGrey,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, BlastDivider),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        IconButton(
                            onClick = onToggleEmojiDrawer,
                            modifier = Modifier.testTag("emoji_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEmotions,
                                contentDescription = stringResource(R.string.cd_emoji),
                                tint = if (showEmojiDrawer) BlastNeonPurple else BlastMutedGrey,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.message_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = BlastMutedGrey,
                                )
                            }
                            BasicTextField(
                                value = text,
                                onValueChange = onTextChange,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = BlastWhite),
                                cursorBrush = SolidColor(BlastNeonPurple),
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("message_input"),
                            )
                        }

                        IconButton(
                            onClick = onAttachClick,
                            modifier = Modifier.testTag("attach_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = stringResource(R.string.cd_attach),
                                tint = BlastMutedGrey,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val canSendText = text.isNotBlank()
                Surface(
                    color = if (canSendText) BlastNeonPurple else BlastElevatedGrey,
                    shape = CircleShape,
                    border = if (canSendText) null else BorderStroke(1.dp, BlastNeonPurple.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (canSendText) onSendClick() else onStartVoiceRecord()
                        }
                        .testTag(if (canSendText) "send_button" else "voice_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (canSendText) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                            contentDescription = if (canSendText) stringResource(R.string.cd_send) else stringResource(R.string.cd_voice),
                            tint = BlastWhite,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        // Expandable Emoji & Sticker Picker
        AnimatedVisibility(visible = showEmojiDrawer && !recordingState.isRecording) {
            EmojiAndStickerDrawer(
                onEmojiSelected = onEmojiSelected,
                onStickerSelected = onStickerSelected,
            )
        }
    }
}

@Composable
private fun EmojiAndStickerDrawer(
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .background(BlastCharcoal),
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = BlastObsidian,
            contentColor = BlastNeonPurple,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.tab_emojis), fontWeight = FontWeight.SemiBold) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.tab_stickers), fontWeight = FontWeight.SemiBold) },
            )
        }

        if (selectedTab == 0) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(QUICK_EMOJIS) { emoji ->
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onEmojiSelected(emoji) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = emoji, fontSize = 24.sp)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(SpamStickers.all) { spec ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onStickerSelected(spec.id) },
                    ) {
                        SpamStickerCard(stickerId = spec.id, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
