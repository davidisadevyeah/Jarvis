package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.system.PrankEffectsHelper
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Ecran simulat de apel intrat (100% local, doar pentru glume inofensive).
 */
@Composable
fun FakeIncomingCallOverlay(
    callerName: String,
    callerSubtitle: String,
    spokenLineOnAnswer: String,
    onSpeakLine: (String) -> Unit,
    onStopVoice: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    var answered by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    BackHandler {
        PrankEffectsHelper.stopIncomingCallRing(context)
        onStopVoice()
        onDismiss()
    }

    DisposableEffect(Unit) {
        PrankEffectsHelper.startIncomingCallRing(context)
        onDispose {
            PrankEffectsHelper.stopIncomingCallRing(context)
            onStopVoice()
        }
    }

    LaunchedEffect(answered) {
        if (answered) {
            PrankEffectsHelper.stopIncomingCallRing(context)
            if (spokenLineOnAnswer.isNotBlank()) {
                delay(350L)
                onSpeakLine(spokenLineOnAnswer)
            }
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "fake_call_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "ring_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.backdropTop, Color(0xFF061524), Color.Black)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("fake_incoming_call_overlay")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Antet subtil
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (answered) {
                        val m = elapsedSec / 60
                        val s = elapsedSec % 60
                        String.format(Locale.US, "%02d:%02d", m, s)
                    } else {
                        "Apel intrat"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (answered) colors.statusOnline else colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = callerSubtitle.ifBlank { "Număr Privat" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent
                )
            }

            // Avatar + nume apelant
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .scale(if (answered) 1f else ringScale)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(colors.glassSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = callerName.ifBlank { "Număr Necunoscut" },
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (answered) "Apel conectat • Difuzor simulat" else "Sună…",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // Butoane jos
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (answered) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = CircleShape,
                                color = colors.glassSurface,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.MicOff, contentDescription = "Mut", tint = Color.White)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Mut", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = {
                                    if (spokenLineOnAnswer.isNotBlank()) onSpeakLine(spokenLineOnAnswer)
                                },
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.25f),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Repetă replica", tint = colors.accent)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Repetă", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                        }
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                    Surface(
                        onClick = {
                            PrankEffectsHelper.stopIncomingCallRing(context)
                            onStopVoice()
                            onDismiss()
                        },
                        shape = CircleShape,
                        color = colors.statusError,
                        modifier = Modifier
                            .size(72.dp)
                            .testTag("fake_call_hangup_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.CallEnd,
                                contentDescription = "Închide apelul simulat",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = {
                                    PrankEffectsHelper.stopIncomingCallRing(context)
                                    onDismiss()
                                },
                                shape = CircleShape,
                                color = colors.statusError,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("fake_call_decline_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.CallEnd,
                                        contentDescription = "Respinge",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Respinge", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = { answered = true },
                                shape = CircleShape,
                                color = colors.statusOnline,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("fake_call_answer_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Call,
                                        contentDescription = "Răspunde",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Răspunde", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Mod simulare / farsă • Apasă Înapoi pentru ieșire",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}

/**
 * Ecran glumă „Actualizare sistem 99%…” — inofensiv, ieșire imediată cu tap triplu sau Înapoi.
 */
@Composable
fun FakeUpdateOverlay(onDismiss: () -> Unit) {
    val colors = JarvisTokens.colors
    var tapCount by remember { mutableIntStateOf(0) }
    var messageIdx by remember { mutableIntStateOf(0) }
    val funnyMessages = listOf(
        "Se descarcă mai multă răbdare…",
        "Se verifică dacă ai fost cuminte…",
        "Se șterg glumele slabe…",
        "Încă 1% (de vreo 3 ore)…",
        "Aproape gata… sau poate nu."
    )

    BackHandler { onDismiss() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2800L)
            messageIdx = (messageIdx + 1) % funnyMessages.size
        }
    }

    val pulse = rememberInfiniteTransition(label = "fake_update_bar")
    val barProgress by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 0.995f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020812))
            .clickable {
                tapCount++
                if (tapCount >= 3) onDismiss()
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(28.dp)
            .testTag("fake_update_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Actualizare Sistem 99%",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = funnyMessages[messageIdx],
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accent,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            LinearProgressIndicator(
                progress = { barProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = colors.accent,
                trackColor = colors.glassSurface
            )
            Spacer(modifier = Modifier.height(28.dp))
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                color = colors.glassSurfaceSubtle,
                border = BorderStroke(1.dp, colors.glassBorder),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Oprește gluma (sau apasă de 3×)", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Ecran glumă „Pauză de cafea”.
 */
@Composable
fun FakeCoffeeBreakOverlay(onDismiss: () -> Unit) {
    val colors = JarvisTokens.colors
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1220), Color(0xFF02060D))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(28.dp)
            .testTag("fake_coffee_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Coffee,
                contentDescription = null,
                tint = colors.statusWarning,
                modifier = Modifier.size(68.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "TELEFON ÎN PAUZĂ",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.statusWarning,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "JARVIS a detectat că ai nevoie urgentă de o pauză de cafea sau de un zâmbet. Nu te îngrijora, nu s-a stricat nimic!",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(26.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) {
                Text("Ok, revin la treabă!", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

/**
 * Overlay mare pentru numărătoarea inversă „3, 2, 1”.
 */
@Composable
fun PrankCountdownOverlay(
    secondsLeft: Int,
    label: String,
    onCancel: () -> Unit
) {
    val colors = JarvisTokens.colors
    BackHandler { onCancel() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("prank_countdown_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = secondsLeft.coerceAtLeast(1).toString(),
                fontSize = 104.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(28.dp))
            Surface(
                onClick = onCancel,
                shape = RoundedCornerShape(50),
                color = colors.statusError.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, colors.statusError),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Anulează", color = colors.statusError, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
