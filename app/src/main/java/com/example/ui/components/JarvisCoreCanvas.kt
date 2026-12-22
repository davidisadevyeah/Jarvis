package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.CoreVisualState
import com.example.ui.theme.ActiveHoliday
import com.example.ui.theme.JarvisTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisCoreCanvas(
    state: CoreVisualState,
    rmsLevel: Float,
    reduceAnimations: Boolean,
    modifier: Modifier = Modifier,
    coreSize: Dp = 188.dp
) {
    val colors = JarvisTokens.colors
    val holiday = JarvisTokens.holiday
    val primaryColor = when (state) {
        CoreVisualState.ERROR -> colors.statusError
        CoreVisualState.THINKING -> colors.accentSecondary
        CoreVisualState.LISTENING -> colors.accent
        CoreVisualState.SPEAKING -> colors.accent
        CoreVisualState.WAKE_ACTIVE -> colors.statusOnline
        CoreVisualState.IDLE -> colors.accent
    }
    val secondaryColor = when (state) {
        CoreVisualState.ERROR -> colors.statusError.copy(alpha = 0.6f)
        CoreVisualState.WAKE_ACTIVE -> colors.accent
        else -> colors.accentSecondary
    }

    val stateLabel = when (state) {
        CoreVisualState.IDLE -> "PREGĂTIT"
        CoreVisualState.LISTENING -> "ASCULT…"
        CoreVisualState.THINKING -> "PROCESEZ"
        CoreVisualState.SPEAKING -> "VORBESC"
        CoreVisualState.WAKE_ACTIVE -> "VASEA ACTIV"
        CoreVisualState.ERROR -> "EROARE"
    }

    val transition = rememberInfiniteTransition(label = "jarvis_core_anim")
    val outerAngle by if (reduceAnimations) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        CoreVisualState.THINKING -> 4200
                        CoreVisualState.LISTENING, CoreVisualState.SPEAKING -> 7000
                        else -> 18000
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "outer_angle"
        )
    }

    val innerAngle by if (reduceAnimations) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        CoreVisualState.THINKING -> 2800
                        CoreVisualState.SPEAKING -> 4500
                        else -> 12000
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "inner_angle"
        )
    }

    val pulse by if (reduceAnimations) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        CoreVisualState.LISTENING, CoreVisualState.SPEAKING -> 700
                        CoreVisualState.THINKING -> 900
                        else -> 2400
                    },
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "core_pulse"
        )
    }

    Box(
        modifier = modifier.size(coreSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val baseRadius = size.minDimension / 2f
            val voiceBoost = if (state == CoreVisualState.LISTENING) rmsLevel * 0.14f else 0f
            val glowRadius = baseRadius * (0.85f + pulse * 0.12f + voiceBoost)

            // 1. Halo radial extern (simplificat pe dispozitive slabe)
            if (!reduceAnimations) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.24f + pulse * 0.14f),
                            secondaryColor.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = center
                )
            }

            // 2. Grilă fină de marcaje radiale (telemetrie HUD)
            val tickOuter = baseRadius * 0.94f
            val tickCount = if (reduceAnimations) 24 else 48
            for (i in 0 until tickCount) {
                val angleRad = (i * (360f / tickCount)) * PI.toFloat() / 180f
                val isMajor = i % 6 == 0
                val innerR = tickOuter - if (isMajor) baseRadius * 0.08f else baseRadius * 0.04f
                drawLine(
                    color = primaryColor.copy(alpha = if (isMajor) 0.65f else 0.22f),
                    start = Offset(
                        center.x + cos(angleRad) * innerR,
                        center.y + sin(angleRad) * innerR
                    ),
                    end = Offset(
                        center.x + cos(angleRad) * tickOuter,
                        center.y + sin(angleRad) * tickOuter
                    ),
                    strokeWidth = if (isMajor) 2.2f else 1.2f,
                    cap = StrokeCap.Round
                )
            }

            // 3. Inel segmentat exterior (rotație orară)
            val outerRingR = baseRadius * 0.80f
            val outerArcSize = Size(outerRingR * 2f, outerRingR * 2f)
            val outerTopLeft = Offset(center.x - outerRingR, center.y - outerRingR)
            rotate(degrees = outerAngle, pivot = center) {
                val segments = listOf(0f to 62f, 90f to 74f, 185f to 58f, 270f to 68f)
                segments.forEachIndexed { idx, (start, sweep) ->
                    val segColor = if (holiday.holiday == ActiveHoliday.CHRISTMAS && idx % 2 == 1) {
                        secondaryColor
                    } else {
                        primaryColor
                    }
                    drawArc(
                        color = segColor.copy(alpha = 0.86f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = outerTopLeft,
                        size = outerArcSize,
                        style = Stroke(width = baseRadius * 0.036f, cap = StrokeCap.Round)
                    )
                }
            }

            // 3b. Stea / sclipire festivă discreta în partea de sus în timpul sărbătorilor
            if (holiday.isActive) {
                val starCenter = Offset(center.x, center.y - baseRadius * 0.94f)
                val starArm = baseRadius * (0.055f + pulse * 0.02f)
                drawLine(
                    color = secondaryColor.copy(alpha = 0.9f),
                    start = Offset(starCenter.x, starCenter.y - starArm),
                    end = Offset(starCenter.x, starCenter.y + starArm),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = secondaryColor.copy(alpha = 0.9f),
                    start = Offset(starCenter.x - starArm, starCenter.y),
                    end = Offset(starCenter.x + starArm, starCenter.y),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 2.5f,
                    center = starCenter
                )
            }

            // 4. Inel intermediar secundar (contra-rotație)
            val midRingR = baseRadius * 0.66f
            val midArcSize = Size(midRingR * 2f, midRingR * 2f)
            val midTopLeft = Offset(center.x - midRingR, center.y - midRingR)
            rotate(degrees = innerAngle, pivot = center) {
                val sweeps = listOf(15f to 95f, 140f to 85f, 255f to 75f)
                sweeps.forEach { (start, sweep) ->
                    drawArc(
                        color = secondaryColor.copy(alpha = 0.72f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = midTopLeft,
                        size = midArcSize,
                        style = Stroke(width = baseRadius * 0.028f, cap = StrokeCap.Round)
                    )
                }
            }

            // 5. Undă reactivă pentru ascultare sau vorbire
            if (state == CoreVisualState.LISTENING || state == CoreVisualState.SPEAKING) {
                val waveR = baseRadius * (0.56f + voiceBoost * 0.6f + pulse * 0.05f)
                drawCircle(
                    color = primaryColor.copy(alpha = 0.48f),
                    radius = waveR,
                    center = center,
                    style = Stroke(width = 2.8f)
                )
            }

            // 6. Disc interior semi-transparent cu margine luminoasă
            val innerDiscR = baseRadius * (0.48f + pulse * 0.025f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.34f),
                        secondaryColor.copy(alpha = 0.16f),
                        Color(0xCC040B18)
                    ),
                    center = center,
                    radius = innerDiscR
                ),
                radius = innerDiscR,
                center = center
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.68f),
                radius = innerDiscR,
                center = center,
                style = Stroke(width = 2.4f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "JARVIS",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.6.sp
                ),
                color = primaryColor
            )
        }
    }
}
