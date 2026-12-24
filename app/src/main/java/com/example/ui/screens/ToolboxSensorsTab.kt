package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.system.DeviceSensorsMonitor
import com.example.system.LiveSensorSnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ToolboxSensorsTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    var snapshot by remember { mutableStateOf(LiveSensorSnapshot()) }

    DisposableEffect(context) {
        val monitor = DeviceSensorsMonitor(context) { snapshot = it }
        monitor.start()
        onDispose { monitor.stop() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Busolă reală HUD
        GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Busolă Live", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                val az = snapshot.azimuthDeg
                StatusPill(
                    label = if (az != null) "${az.roundToInt()}°" else if (snapshot.hasCompassSensor) "LIVE" else "N/A",
                    dotColor = if (az != null) colors.statusOnline else colors.textMuted,
                    pulsing = az != null
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (!snapshot.hasCompassSensor) {
                Text(
                    text = "Acest dispozitiv nu are senzor de busolă (magnetometru / vector rotație).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                val az = snapshot.azimuthDeg ?: 0f
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(188.dp)) {
                        Canvas(modifier = Modifier.size(180.dp)) {
                            val r = size.minDimension / 2f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(color = colors.glassSurfaceSubtle, radius = r, center = center)
                            drawCircle(color = colors.accent.copy(alpha = 0.55f), radius = r, center = center, style = Stroke(2.dp.toPx()))
                            drawCircle(color = colors.glassBorder, radius = r * 0.72f, center = center, style = Stroke(1.dp.toPx()))

                            rotate(degrees = -az, pivot = center) {
                                // Gradații cardinale
                                for (deg in 0 until 360 step 15) {
                                    rotate(degrees = deg.toFloat(), pivot = center) {
                                        val isMain = deg % 90 == 0
                                        drawLine(
                                            color = if (deg == 0) colors.statusError else if (isMain) colors.accent else colors.glassBorder,
                                            start = Offset(center.x, center.y - r + 6.dp.toPx()),
                                            end = Offset(center.x, center.y - r + if (isMain) 18.dp.toPx() else 12.dp.toPx()),
                                            strokeWidth = if (isMain) 3.dp.toPx() else 1.5.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                                // Acul nord (roșu)
                                val northPath = Path().apply {
                                    moveTo(center.x, center.y - r * 0.62f)
                                    lineTo(center.x - 10.dp.toPx(), center.y)
                                    lineTo(center.x + 10.dp.toPx(), center.y)
                                    close()
                                }
                                drawPath(northPath, color = colors.statusError)
                                // Acul sud (cyan)
                                val southPath = Path().apply {
                                    moveTo(center.x, center.y + r * 0.62f)
                                    lineTo(center.x - 10.dp.toPx(), center.y)
                                    lineTo(center.x + 10.dp.toPx(), center.y)
                                    close()
                                }
                                drawPath(southPath, color = colors.accent.copy(alpha = 0.85f))
                            }
                            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = center)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (snapshot.azimuthDeg != null) {
                            "${DeviceSensorsMonitor.cardinalDirectionRo(az)} • ${az.roundToInt()}°"
                        } else {
                            "Aștept semnal de la senzor…"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.accent
                    )
                    Text(
                        text = "Săgeata roșie indică Nordul magnetic real.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // 2. Nivelă cu bulă (Boloboc digital)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            val isLevel = abs(snapshot.tiltXDeg) < 1.8f && abs(snapshot.tiltYDeg) < 1.8f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Straighten, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Nivelă cu Bulă", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                StatusPill(
                    label = if (isLevel) "PERFECT" else "ÎNCLINAT",
                    dotColor = if (isLevel) colors.statusOnline else colors.statusWarning
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (!snapshot.hasAccelSensor) {
                Text("Telefonul nu raportează accelerometru.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Canvas(modifier = Modifier.size(120.dp)) {
                        val r = size.minDimension / 2f
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(color = colors.glassSurfaceSubtle, radius = r, center = c)
                        drawCircle(color = if (isLevel) colors.statusOnline else colors.accent.copy(alpha = 0.6f), radius = r, center = c, style = Stroke(2.dp.toPx()))
                        drawCircle(color = colors.glassBorder, radius = r * 0.25f, center = c, style = Stroke(1.5.dp.toPx()))
                        drawLine(colors.glassBorder, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.dp.toPx())
                        drawLine(colors.glassBorder, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.dp.toPx())

                        val maxTravel = r * 0.72f
                        val bx = c.x + (snapshot.tiltXDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                        val by = c.y - (snapshot.tiltYDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                        drawCircle(
                            color = if (isLevel) colors.statusOnline else colors.accent,
                            radius = 12.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Stânga / Dreapta: ${"%.1f".format(snapshot.tiltXDeg)}°",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Față / Spate: ${"%.1f".format(snapshot.tiltYDeg)}°",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isLevel) "Suprafața este dreaptă!" else "Așază telefonul plat pe suprafață.",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLevel) colors.statusOnline else colors.textSecondary
                        )
                    }
                }
            }
        }

        // 3. Senzor lumină ambientală (Luxmetru)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LightMode, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Luminometru (Lux)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                val lux = snapshot.lux
                StatusPill(
                    label = if (lux != null) "${lux.roundToInt()} lx" else "N/A",
                    dotColor = if (lux != null) colors.accentSecondary else colors.textMuted
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            val luxVal = snapshot.lux
            if (!snapshot.hasLightSensor) {
                Text("Telefonul nu are senzor de lumină ambientală.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            } else if (luxVal == null) {
                Text("Se așteaptă citirea de la senzorul de lumină…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            } else {
                Text(
                    text = DeviceSensorsMonitor.describeLuxRo(luxVal),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.accentSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (luxVal / 1200f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = colors.accentSecondary,
                    trackColor = colors.glassSurfaceSubtle
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Valoare reală măsurată de senzorul optic al telefonului.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}
