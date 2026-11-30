package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MedicalOutline
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * PatchBatteryCard:
 * Displayed in the Home Dashboard directly after the Realtime Glucose Level card.
 * Provides rich telemetry on patch charge status, visual red-to-green gradient bar
 * with a glowing magic wand tip, runtime estimation, and prominent low-battery alert (< 10%).
 */
@Composable
fun PatchBatteryCard(
    batteryPercent: Float,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    val effectivePercent = if (!isConnected) 0.9f else batteryPercent.coerceIn(0f, 100f)
    val isCritical = isConnected && effectivePercent < 10.0f

    // Pulse animation for critical warning
    val infiniteTransition = rememberInfiniteTransition(label = "battery_warning_anim")
    val warningAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "warning_pulse"
    )

    val wandGlowPulse by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wand_glow_pulse"
    )

    val wandRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wand_rotation"
    )

    val starScale by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "star_scale"
    )

    val particleCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_cycle"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isCritical) Color(0xFFEF4444) else MedicalOutline,
        label = "border_color"
    )

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(if (isCritical) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("patch_battery_level_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Row: Title & Battery State Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            !isConnected -> Icons.Default.BatteryAlert
                            isCritical -> Icons.Default.BatteryAlert
                            effectivePercent >= 90f -> Icons.Default.BatteryChargingFull
                            else -> Icons.Default.BatteryFull
                        },
                        contentDescription = "DiacPatch Battery",
                        tint = when {
                            !isConnected -> Color(0xFF64748B)
                            isCritical -> Color(0xFFEF4444)
                            effectivePercent < 30f -> Color(0xFFF59E0B)
                            else -> Color(0xFF10B981)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "DiacPatch Battery Level",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F1D36),
                        fontSize = 13.5.sp
                    )
                }

                // Status chip
                val (chipBg, chipText, chipColor) = when {
                    !isConnected -> Triple(Color(0xFFF1F5F9), "Resting 0.9% • Disconnected", Color(0xFF64748B))
                    isCritical -> Triple(Color(0xFFFEE2E2), "CRITICAL (<10%)", Color(0xFFDC2626))
                    effectivePercent < 30f -> Triple(Color(0xFFFEF3C7), "Low Charge", Color(0xFFD97706))
                    else -> Triple(Color(0xFFDCFCE7), "Optimal", Color(0xFF16A34A))
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(chipBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = chipText,
                        color = chipColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Percentage readout and remaining telemetry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (!isConnected) "0.9" else String.format(Locale.US, "%.1f", effectivePercent),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !isConnected -> Color(0xFF475569)
                            isCritical -> Color(0xFFDC2626)
                            else -> Color(0xFF0F1D36)
                        },
                        fontSize = 28.sp
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B),
                        fontSize = 16.sp
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isConnected) "Estimated Runtime: ~${(effectivePercent * 0.18).toInt()}h" else "Estimated Runtime: --",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp
                    )
                    Text(
                        text = if (isConnected) "LiPo 3.7V • 95mAh Patch" else "Connect patch to read telemetry",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Visual Gradual Red-to-Green Bar with Magic Wand Glowing Tip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFE2E8F0))
                    .clipToBounds()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height

                    val fraction = (effectivePercent / 100f).coerceIn(0.009f, 1.0f)
                    val minTipX = 14.dp.toPx()
                    val fillWidth = (width * fraction).coerceAtLeast(minTipX)

                    val gradient = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFEF4444),
                            Color(0xFFF97316),
                            Color(0xFFF59E0B),
                            Color(0xFF84CC16),
                            Color(0xFF10B981)
                        ),
                        startX = 0f,
                        endX = width
                    )

                    drawRect(
                        brush = gradient,
                        topLeft = Offset(0f, 0f),
                        size = Size(fillWidth, height)
                    )

                    // Magic Wand Glowing Tip
                    val tipCenter = Offset(fillWidth, height / 2f)
                    drawCardMagicWandGlow(
                        center = tipCenter,
                        glowPulse = wandGlowPulse,
                        rotationDeg = wandRotation,
                        starScale = starScale,
                        particleCycle = particleCycle,
                        isCritical = isCritical
                    )
                }
            }

            // Urgent Critical Warning Banner when charge < 10%
            AnimatedVisibility(visible = isCritical) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFEF2F2))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = warningAlpha), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "⚠️ CRITICAL LOW BATTERY WARNING (< 10%)",
                                    color = Color(0xFFDC2626),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                                Text(
                                    text = "Patch charge is below 10%. Connect magnetic charger immediately to avoid monitoring shutoff.",
                                    color = Color(0xFF991B1B),
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCardMagicWandGlow(
    center: Offset,
    glowPulse: Float,
    rotationDeg: Float,
    starScale: Float,
    particleCycle: Float,
    isCritical: Boolean
) {
    val auraColor = if (isCritical) Color(0xFFFF3B30) else Color(0xFF00E5FF)
    val goldColor = Color(0xFFFFD700)

    // Outer glow halo
    val outerRadius = 13.dp.toPx() * glowPulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                auraColor.copy(alpha = 0.65f * glowPulse),
                goldColor.copy(alpha = 0.3f * glowPulse),
                Color.Transparent
            ),
            center = center,
            radius = outerRadius
        ),
        radius = outerRadius,
        center = center
    )

    // Rotating 4-point primary diamond star
    val primaryRadius = 8.dp.toPx() * starScale
    val primaryInner = 1.8.dp.toPx()
    val starPath = Path()
    val radOffset = Math.toRadians(rotationDeg.toDouble())
    for (i in 0 until 8) {
        val angle = radOffset + i * Math.PI / 4.0
        val r = if (i % 2 == 0) primaryRadius else primaryInner
        val x = (center.x + r * cos(angle)).toFloat()
        val y = (center.y + r * sin(angle)).toFloat()
        if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
    }
    starPath.close()
    drawPath(path = starPath, color = Color.White)

    // Center white core
    drawCircle(
        color = Color.White,
        radius = 2.dp.toPx(),
        center = center
    )

    // 4 Orbiting Flying Stardust Sparkles
    for (i in 0 until 4) {
        val baseAngle = (i * 90f) + (rotationDeg * 0.5f)
        val rad = Math.toRadians(baseAngle.toDouble())
        val dist = (2.5.dp.toPx() + particleCycle * 9.dp.toPx())
        val pX = (center.x + dist * cos(rad)).toFloat()
        val pY = (center.y + dist * sin(rad)).toFloat()
        val pAlpha = (1f - particleCycle).coerceIn(0f, 1f) * 0.85f

        drawCircle(
            color = if (i % 2 == 0) Color.White else auraColor,
            radius = 1.2.dp.toPx(),
            center = Offset(pX, pY)
        )
    }
}
