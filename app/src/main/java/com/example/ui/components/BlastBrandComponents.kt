package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.network.ConnectionState
import com.example.ui.theme.BlastAmber
import com.example.ui.theme.BlastCharcoal
import com.example.ui.theme.BlastDarkGrey
import com.example.ui.theme.BlastDeepPurple
import com.example.ui.theme.BlastElectricPurple
import com.example.ui.theme.BlastLiveGreen
import com.example.ui.theme.BlastMutedGrey
import com.example.ui.theme.BlastNeonPurple
import com.example.ui.theme.BlastObsidian
import com.example.ui.theme.BlastRed
import com.example.ui.theme.BlastWhite
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
fun BlastSpamLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Chat bubble body
        val bubbleRectW = w * 0.84f
        val bubbleRectH = h * 0.68f
        val left = w * 0.08f
        val top = h * 0.08f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(BlastNeonPurple, Color(0xFF7C3AED)),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            topLeft = Offset(left, top),
            size = Size(bubbleRectW, bubbleRectH),
            cornerRadius = CornerRadius(w * 0.2f, w * 0.2f),
        )

        // Bubble tail
        val tail = Path().apply {
            moveTo(w * 0.62f, top + bubbleRectH - 1f)
            lineTo(w * 0.82f, h * 0.94f)
            lineTo(w * 0.82f, top + bubbleRectH - 1f)
            close()
        }
        drawPath(tail, color = Color(0xFF7C3AED))

        // Crisp white lightning bolt
        val bolt = Path().apply {
            moveTo(w * 0.56f, h * 0.16f)
            lineTo(w * 0.34f, h * 0.45f)
            lineTo(w * 0.49f, h * 0.45f)
            lineTo(w * 0.40f, h * 0.72f)
            lineTo(w * 0.67f, h * 0.40f)
            lineTo(w * 0.51f, h * 0.40f)
            close()
        }
        drawPath(bolt, color = BlastWhite)

        // Subtle transmission wave arc
        drawArc(
            color = BlastElectricPurple.copy(alpha = 0.75f),
            startAngle = -45f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(w * 0.68f, h * 0.02f),
            size = Size(w * 0.30f, h * 0.30f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun BlastSplashOverlay(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(320)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(BlastDeepPurple.copy(alpha = 0.65f), BlastCharcoal),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp),
            ) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_blast_brand_1798199146873)
                } else null

                AsyncImage(
                    model = R.drawable.img_blast_brand_1798199146873,
                    contentDescription = stringResource(R.string.brand_title),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(136.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .border(1.5.dp, BlastNeonPurple.copy(alpha = 0.6f), RoundedCornerShape(32.dp)),
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.brand_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = BlastWhite,
                    letterSpacing = 2.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.brand_slogan),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BlastElectricPurple,
                )
            }
        }
    }
}

@Composable
fun ConnectionStatusPill(
    state: ConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (dotColor, label) = when (state) {
        ConnectionState.CONNECTED -> BlastLiveGreen to stringResource(R.string.status_connected)
        ConnectionState.CONNECTING -> BlastNeonPurple to stringResource(R.string.status_connecting)
        ConnectionState.RECONNECTING -> BlastAmber to stringResource(R.string.status_reconnecting)
        ConnectionState.OFFLINE -> BlastRed to stringResource(R.string.status_offline)
    }

    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Box(
        modifier = modifier
            .testTag("connection_status_pill")
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = BlastDarkGrey,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(if (state == ConnectionState.CONNECTED) 1f else pulseAlpha)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = BlastWhite,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

data class SpamStickerSpec(
    val id: String,
    val glyph: String,
    val title: String,
    val accent: Color,
)

object SpamStickers {
    val all = listOf(
        SpamStickerSpec("bolt", "⚡", "SPAM PULSE", BlastNeonPurple),
        SpamStickerSpec("blast", "💥", "BLAST!", Color(0xFFEC4899)),
        SpamStickerSpec("ghost", "👻", "ZERO ID", BlastElectricPurple),
        SpamStickerSpec("lock", "🔐", "E2EE", Color(0xFF38BDF8)),
        SpamStickerSpec("fire", "🔥", "SPAMMED", Color(0xFFF97316)),
        SpamStickerSpec("wave", "📡", "LIVE", BlastLiveGreen),
        SpamStickerSpec("devil", "😈", "NO TRACE", Color(0xFFC026D3)),
        SpamStickerSpec("rocket", "🚀", "SEND IT", Color(0xFF818CF8)),
    )

    fun find(id: String?): SpamStickerSpec = all.firstOrNull { it.id == id } ?: all.first()
}

@Composable
fun SpamStickerCard(
    stickerId: String?,
    modifier: Modifier = Modifier,
) {
    val spec = SpamStickers.find(stickerId)
    Surface(
        modifier = modifier,
        color = BlastObsidian,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, spec.accent.copy(alpha = 0.7f)),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text(text = spec.glyph, fontSize = 36.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = spec.title,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = spec.accent,
                letterSpacing = 1.sp,
            )
        }
    }
}
