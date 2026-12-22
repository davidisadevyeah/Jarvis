package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JarvisTokens
import kotlin.math.PI
import kotlin.math.sin

private data class SnowFlakeSpec(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val alpha: Float,
    val isGoldSparkle: Boolean
)

@Composable
fun JarvisHudBackground(
    reduceAnimations: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = JarvisTokens.colors
    val holiday = JarvisTokens.holiday
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.backdropTop, colors.backdropBottom)
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hud_backdrop_1797877011324),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (holiday.isActive) 0.36f else 0.55f)
        )
        if (holiday.hasSnow) {
            WinterSnowOverlay(
                hasGoldSparkles = holiday.hasGoldSparkles,
                goldColor = colors.accentSecondary,
                reduceAnimations = reduceAnimations
            )
        }
        content()
    }
}

@Composable
private fun WinterSnowOverlay(
    hasGoldSparkles: Boolean,
    goldColor: Color,
    reduceAnimations: Boolean
) {
    val flakeCount = if (reduceAnimations) 16 else 42
    val flakes = remember(flakeCount, hasGoldSparkles) {
        List(flakeCount) { i ->
            val seed = (i * 73 + 19) % 997
            val x = ((seed * 37) % 1000) / 1000f
            val y = ((seed * 53) % 1000) / 1000f
            val speed = 0.55f + ((seed * 11) % 100) / 140f
            val radius = 1.6f + ((seed * 17) % 32) / 10f
            val drift = 8f + ((seed * 23) % 18)
            val alpha = 0.25f + ((seed * 29) % 55) / 100f
            val isGold = hasGoldSparkles && i % 5 == 0
            SnowFlakeSpec(x, y, radius, speed, drift, i * 0.7f, alpha, isGold)
        }
    }

    val progress = if (reduceAnimations) {
        0.2f
    } else {
        val transition = rememberInfiniteTransition(label = "winter_snow")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "snow_progress"
        )
        anim
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val density = this.density
        flakes.forEach { flake ->
            val yFrac = (flake.yOffset + progress * flake.speedFactor) % 1f
            val driftX = sin((yFrac * 2f * PI + flake.phase).toDouble()).toFloat() * flake.driftAmplitude * density
            val x = (flake.xFraction * w + driftX).coerceIn(0f, w)
            val y = yFrac * h
            val color = if (flake.isGoldSparkle) {
                val shimmer = 0.6f + 0.4f * sin((progress * 10f * PI + flake.phase).toDouble()).toFloat()
                goldColor.copy(alpha = (flake.alpha * shimmer).coerceIn(0.15f, 0.9f))
            } else {
                Color.White.copy(alpha = flake.alpha)
            }
            drawCircle(
                color = color,
                radius = flake.radiusDp * density,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strongBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = JarvisTokens.colors
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .border(
                width = 1.dp,
                color = if (strongBorder) colors.glassBorderStrong else colors.glassBorder,
                shape = shape
            ),
        shape = shape,
        color = colors.glassSurface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    val alpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "pill_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
        anim
    } else 1f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = colors.glassSurfaceSubtle,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = alpha))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TypingIndicatorBubble(modifier: Modifier = Modifier) {
    val colors = JarvisTokens.colors
    val transition = rememberInfiniteTransition(label = "typing")
    val p1 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "d1")
    val p2 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(480, delayMillis = 150), RepeatMode.Reverse), label = "d2")
    val p3 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(480, delayMillis = 300), RepeatMode.Reverse), label = "d3")

    Surface(
        modifier = modifier
            .border(1.dp, colors.glassBorder, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = colors.glassSurface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "JARVIS gândește",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent
            )
            listOf(p1, p2, p3).forEach { a ->
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = a))
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
fun BiometricLockedCard(
    title: String,
    subtitle: String,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .testTag("biometric_locked_card"),
        strongBorder = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = colors.accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "Amprentă necesară",
                        tint = colors.accent,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onUnlockClick,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("unlock_biometric_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Deblochează cu amprenta",
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
