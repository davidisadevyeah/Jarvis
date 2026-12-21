package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JarvisTokens

@Composable
fun JarvisHudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = JarvisTokens.colors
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
                .alpha(0.55f)
        )
        content()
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
