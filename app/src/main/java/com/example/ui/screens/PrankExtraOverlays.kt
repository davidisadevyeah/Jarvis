package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.system.PrankEffectsHelper
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Ecran glumă „Sticlă crăpată” desenat cu Canvas — 100% inofensiv, ieșire cu tap triplu sau Înapoi.
 */
@Composable
fun FakeCrackedScreenOverlay(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    var tapCount by remember { mutableIntStateOf(0) }
    var showHint by remember { mutableStateOf(true) }

    BackHandler { onDismiss() }

    LaunchedEffect(Unit) {
        PrankEffectsHelper.vibratePulse(context, longArrayOf(0, 60, 40, 120))
        delay(2200L)
        showHint = false
    }

    val cracks = remember {
        val rng = Random(42)
        val origins = listOf(Offset(0.38f, 0.42f), Offset(0.68f, 0.65f))
        buildList {
            origins.forEach { origin ->
                repeat(16) { idx ->
                    val baseAngle = (idx * 22.5f + rng.nextFloat() * 14f) * Math.PI / 180.0
                    var px = origin.x
                    var py = origin.y
                    val segments = rng.nextInt(3, 6)
                    for (seg in 0 until segments) {
                        val len = 0.08f + rng.nextFloat() * 0.14f
                        val jitter = (rng.nextFloat() - 0.5f) * 0.42
                        val nx = px + kotlin.math.cos(baseAngle + jitter).toFloat() * len
                        val ny = py + kotlin.math.sin(baseAngle + jitter).toFloat() * len
                        add(Triple(Offset(px, py), Offset(nx, ny), if (seg == 0) 3.4f else (2.4f - seg * 0.35f).coerceAtLeast(0.8f)))
                        // ramificație secundară
                        if (rng.nextFloat() > 0.45f) {
                            val bAngle = baseAngle + if (rng.nextBoolean()) 0.7 else -0.7
                            val blen = 0.05f + rng.nextFloat() * 0.09f
                            val bx = nx + kotlin.math.cos(bAngle).toFloat() * blen
                            val by = ny + kotlin.math.sin(bAngle).toFloat() * blen
                            add(Triple(Offset(nx, ny), Offset(bx, by), 1.1f))
                        }
                        px = nx
                        py = ny
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F18))
            .clickable {
                tapCount++
                showHint = true
                if (tapCount >= 3) onDismiss()
            }
            .testTag("fake_cracked_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // reflexie ușoară pe ecran
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.38f, size.height * 0.42f),
                    radius = size.minDimension * 0.45f
                )
            )
            // umbră neagră subtire sub fiecare fisură
            cracks.forEach { (a, b, stroke) ->
                val p1 = Offset(a.x * size.width, a.y * size.height)
                val p2 = Offset(b.x * size.width, b.y * size.height)
                drawLine(
                    color = Color.Black.copy(alpha = 0.7f),
                    start = p1 + Offset(1.5f, 1.5f),
                    end = p2 + Offset(1.5f, 1.5f),
                    strokeWidth = stroke + 1.4f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFEAF6FF).copy(alpha = 0.88f),
                    start = p1,
                    end = p2,
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        if (showHint) {
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, colors.glassBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 24.dp)
                    .heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Glumă • Apasă de 3× pentru ieșire",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Ecran glumă „Baterie critică 1%”.
 */
@Composable
fun FakeLowBatteryOverlay(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    var secondsLeft by remember { mutableIntStateOf(15) }

    BackHandler { onDismiss() }

    LaunchedEffect(Unit) {
        PrankEffectsHelper.playSystemAlert()
        PrankEffectsHelper.vibratePulse(context, longArrayOf(0, 200, 120, 200))
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
    }

    val pulse = rememberInfiniteTransition(label = "battery_pulse")
    val iconScale by pulse.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "bat_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1F0609), Color(0xFF060203))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(28.dp)
            .testTag("fake_battery_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.BatteryAlert,
                contentDescription = null,
                tint = colors.statusError,
                modifier = Modifier
                    .size(76.dp)
                    .scale(iconScale)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "BATERIE 1%",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.statusError
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (secondsLeft > 0) {
                    "Telefonul (chipurile) se închide în $secondsLeft secunde…"
                } else {
                    "GLUMĂ! Bateria ta e în siguranță. Pune-l totuși la încărcat când apuci!"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.statusError)
            ) {
                Text("Închide gluma", color = Color.White)
            }
        }
    }
}

/**
 * Scanner amuzant „Detector de Adevăr / Zâmbet” — apasă și ține pentru scanare!
 */
@Composable
fun FakeLieDetectorOverlay(
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var resultPositive by remember { mutableStateOf(true) }

    val verdicts = remember {
        listOf(
            Triple(true, "100% ADEVĂR!", "Detectorul zice că spui purul adevăr!"),
            Triple(false, "HMMMM… SUSPECT!", "Senzorul a clipit de trei ori. Mai încearcă!"),
            Triple(true, "ZÂMBET DETECTAT!", "E clar că pregătești o glumă bună!"),
            Triple(false, "BIP-BIP! FARSĂ!", "Detectorul a prins o mică păcăleală!"),
            Triple(true, "CONCENTRARE MAXIMĂ!", "Nivel de sinceritate peste medie azi!"),
            Triple(false, "NECESITĂ CAFEA!", "Datele sunt neclare. Recomand o pauză de cafea.")
        )
    }

    BackHandler { onDismiss() }

    LaunchedEffect(scanning) {
        if (scanning) {
            resultText = null
            progress = 0f
            val totalSteps = 22
            for (step in 1..totalSteps) {
                delay(80L)
                progress = step / totalSteps.toFloat()
                if (step % 5 == 0) {
                    PrankEffectsHelper.playCountdownBeep(finalBeep = false)
                    PrankEffectsHelper.vibratePulse(context, longArrayOf(0, 50))
                }
            }
            val pick = verdicts[Random.nextInt(verdicts.size)]
            resultPositive = pick.first
            resultText = "${pick.second}\n${pick.third}"
            PrankEffectsHelper.playCountdownBeep(finalBeep = true)
            PrankEffectsHelper.vibratePulse(context, longArrayOf(0, 140, 80, 140))
            onSpeak("${pick.second} ${pick.third}")
            scanning = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF041320), Color(0xFF02060E))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("fake_lie_detector_overlay")
    ) {
        Surface(
            onClick = onDismiss,
            shape = CircleShape,
            color = colors.glassSurface,
            border = BorderStroke(1.dp, colors.glassBorder),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, contentDescription = "Închide detectorul", tint = colors.textPrimary)
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Detector de Adevăr",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Mod amuzant • Pune degetul și ține apăsat sau atinge senzorul",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))

            val ringColor = when {
                scanning -> colors.accent
                resultText != null && resultPositive -> colors.statusOnline
                resultText != null -> colors.statusWarning
                else -> colors.glassBorder
            }

            Box(
                modifier = Modifier
                    .size(164.dp)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = if (scanning) 0.25f else 0.14f))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { if (!scanning) scanning = true },
                            onPress = {
                                if (!scanning) scanning = true
                                tryAwaitRelease()
                            }
                        )
                    }
                    .testTag("lie_detector_scan_pad"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = "Scanează amprenta (glumă)",
                    tint = ringColor,
                    modifier = Modifier.size(92.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            if (scanning) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = colors.accent,
                    trackColor = colors.glassSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Se analizează pulsul imaginar…", style = MaterialTheme.typography.labelMedium, color = colors.accent)
            } else if (resultText != null) {
                Text(
                    text = resultText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (resultPositive) colors.statusOnline else colors.statusWarning,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = "Atinge cercul ca să începi scanarea!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}
