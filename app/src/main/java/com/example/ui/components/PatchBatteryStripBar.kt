package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * PatchBatteryStripBar:
 * A wide but thin strip bar displaying the patch battery level with:
 * - Gradual Red-to-Green horizontal gradient fill.
 * - Battery percentage readout.
 * - An animated Magic Wand Tip at the progress end featuring rotating rays, pulsing halo,
 *   and orbiting flying stardust particle sparks.
 * - Rests at exactly 0.9% when disconnected.
 */
@Composable
fun PatchBatteryStripBar(
    batteryPercent: Float,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    val effectivePercent = if (!isConnected) 0.9f else batteryPercent.coerceIn(0f, 100f)
    val isLowBattery = isConnected && effectivePercent < 10.0f

    // Highly active, continuous infinite animations
    val infiniteTransition = rememberInfiniteTransition(label = "magic_wand_fx")

    // 1. Continuous 360-degree rotation of the magic star flare
    val wandRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wand_rotation"
    )

    // 2. Visible breathing pulse of the magical glowing aura
    val auraPulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    // 3. Dynamic scale of star sparkles (twinkling starburst)
    val starScale by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "star_scale"
    )

    // 4. Continual cycle of emitting stardust sparks (flying particles)
    val particleCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_cycle"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(Color(0xFF090D16))
            .testTag("patch_battery_strip_bar")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            // Calculate fill fraction; exactly 0.9% when disconnected
            val fraction = (effectivePercent / 100f).coerceIn(0.009f, 1.0f)
            val minTipX = 20.dp.toPx()
            val fillWidth = (width * fraction).coerceAtLeast(minTipX)

            // 1. Full-width Gradual Red to Green Gradient
            val fullGradient = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFEF4444), // Red (critical)
                    Color(0xFFF97316), // Orange
                    Color(0xFFF59E0B), // Amber
                    Color(0xFF84CC16), // Lime
                    Color(0xFF10B981)  // Emerald Green (full)
                ),
                startX = 0f,
                endX = width
            )

            // Draw filled progress strip
            drawRect(
                brush = fullGradient,
                topLeft = Offset(0f, 0f),
                size = Size(fillWidth, height)
            )

            // Glass top-sheen line
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(0f, 1.dp.toPx()),
                end = Offset(fillWidth, 1.dp.toPx()),
                strokeWidth = 2f
            )

            // 2. Magic Wand Tip at the progress edge
            val tipCenter = Offset(fillWidth, height / 2f)

            drawLivingMagicWand(
                center = tipCenter,
                rotationDeg = wandRotation,
                auraPulse = auraPulse,
                starScale = starScale,
                particleCycle = particleCycle,
                isLowBattery = isLowBattery
            )
        }

        // Overlay status text with subtle drop-shadow background for optimal contrast
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusLabel = when {
                !isConnected -> "Patch: 0.9% (Disconnected)"
                isLowBattery -> "⚠️ Patch: ${String.format(Locale.US, "%.1f", effectivePercent)}% CRITICAL LOW"
                else -> "⚡ Patch: ${String.format(Locale.US, "%.1f", effectivePercent)}%"
            }

            Text(
                text = statusLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 0.2.sp
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = if (!isConnected) "Resting 0.9%" else if (effectivePercent >= 90f) "100% Charged" else "Active Monitoring",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * Renders the enchanted Magic Wand at the energy bar tip:
 * - Angled golden wand shaft
 * - Concentrated multi-color radial aura
 * - Rotating twinkling 4-point primary and secondary diamond star flare
 * - Active orbiting and flying stardust sparks
 */
private fun DrawScope.drawLivingMagicWand(
    center: Offset,
    rotationDeg: Float,
    auraPulse: Float,
    starScale: Float,
    particleCycle: Float,
    isLowBattery: Boolean
) {
    val auraColor = if (isLowBattery) Color(0xFFFF3B30) else Color(0xFF00E5FF)
    val goldColor = Color(0xFFFFD700)

    // 1. Concentrated Magic Wand Energy Beam (extending into the progress bar)
    val beamWidth = 24.dp.toPx()
    val beamHeight = 4.dp.toPx() * auraPulse
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, auraColor.copy(alpha = 0.8f * auraPulse), Color.White),
            startX = center.x - beamWidth,
            endX = center.x
        ),
        topLeft = Offset(center.x - beamWidth, center.y - beamHeight / 2f),
        size = Size(beamWidth, beamHeight)
    )

    // 2. Stylized Magic Wand Shaft / Handle leading to the tip
    val shaftLength = 10.dp.toPx()
    val shaftAngle = Math.toRadians(135.0) // Pointing up-left into the bar
    val shaftEnd = Offset(
        (center.x + shaftLength * cos(shaftAngle)).toFloat(),
        (center.y + shaftLength * sin(shaftAngle)).toFloat()
    )
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFE2E8F0), goldColor),
            start = shaftEnd,
            end = center
        ),
        start = shaftEnd,
        end = center,
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round
    )

    // 3. Multi-layer Radiant Pulsing Halo
    val outerRadius = 15.dp.toPx() * auraPulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                auraColor.copy(alpha = 0.7f * auraPulse),
                goldColor.copy(alpha = 0.35f * auraPulse),
                Color.Transparent
            ),
            center = center,
            radius = outerRadius
        ),
        radius = outerRadius,
        center = center
    )

    // 4. Primary Rotating 4-Point Diamond Star Flare (High Contrast)
    val primaryRadius = 11.dp.toPx() * starScale
    val primaryInner = 2.2.dp.toPx()
    drawStarShape(
        center = center,
        outerRadius = primaryRadius,
        innerRadius = primaryInner,
        points = 4,
        rotationDeg = rotationDeg,
        color = Color.White
    )

    // Secondary 45-degree offset star (Golden sparkle, breathing inversely)
    val secRadius = 6.dp.toPx() * (1.6f - starScale * 0.5f)
    drawStarShape(
        center = center,
        outerRadius = secRadius,
        innerRadius = 1.5.dp.toPx(),
        points = 4,
        rotationDeg = rotationDeg + 45f,
        color = goldColor.copy(alpha = 0.9f)
    )

    // Bright intense white orb center
    drawCircle(
        color = Color.White,
        radius = 2.5.dp.toPx(),
        center = center
    )
    drawCircle(
        color = goldColor,
        radius = 3.2.dp.toPx(),
        center = center,
        style = Stroke(width = 1.2.dp.toPx())
    )

    // 5. Active Emitting Stardust Sparks (6 particles flying outward in a continuous cycle)
    val particleCount = 6
    for (i in 0 until particleCount) {
        val baseAngle = (i * (360f / particleCount)) + (rotationDeg * 0.4f)
        val rad = Math.toRadians(baseAngle.toDouble())

        // Particle travels from 3dp to 15dp outward
        val dist = (3.dp.toPx() + particleCycle * 12.dp.toPx())
        val pX = (center.x + dist * cos(rad)).toFloat()
        val pY = (center.y + dist * sin(rad)).toFloat()

        // Size and alpha fade as particle moves away
        val pAlpha = (1f - particleCycle).coerceIn(0f, 1f) * 0.9f
        val pRadius = (1.8.dp.toPx() * (1f - particleCycle * 0.4f)).coerceAtLeast(0.8.dp.toPx())

        val pColor = if (i % 2 == 0) Color.White else auraColor

        drawCircle(
            color = pColor.copy(alpha = pAlpha),
            radius = pRadius,
            center = Offset(pX, pY)
        )
    }
}

/**
 * Draws a sharp, crisp star shape with exact mathematical points.
 */
private fun DrawScope.drawStarShape(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    points: Int,
    rotationDeg: Float,
    color: Color
) {
    val path = Path()
    val totalVertices = points * 2
    val rotRad = Math.toRadians(rotationDeg.toDouble())

    for (i in 0 until totalVertices) {
        val angle = rotRad + i * (2.0 * Math.PI / totalVertices)
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = (center.x + r * cos(angle)).toFloat()
        val y = (center.y + r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}
