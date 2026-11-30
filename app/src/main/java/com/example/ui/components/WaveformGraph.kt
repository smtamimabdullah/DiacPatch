package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SensorGridLine
import com.example.ui.theme.SensorGridSubLine

@Composable
fun WaveformGraph(
    points: List<Float>,
    traceColor: Color,
    fillColor: Color,
    channelLabel: String,
    modifier: Modifier = Modifier,
    heightDp: androidx.compose.ui.unit.Dp = 105.dp,
    showGrid: Boolean = true,
    emptyMessage: String = "Waiting for optical data stream..."
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFFAFCFF))
    ) {
        if (points.isEmpty()) {
            // Empty / Waiting State
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                // Subtle flatline grid
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (showGrid) {
                        drawMedicalGrid(size.width, size.height)
                    }
                    // Flatline in center
                    drawLine(
                        color = traceColor.copy(alpha = 0.35f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                }
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B),
                    fontSize = 12.sp
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                // Draw medical grid paper
                if (showGrid) {
                    drawMedicalGrid(canvasWidth, canvasHeight)
                }

                // Zero line (midpoint)
                val midY = canvasHeight / 2f
                drawLine(
                    color = SensorGridLine,
                    start = Offset(0f, midY),
                    end = Offset(canvasWidth, midY),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )

                // Calculate dynamic min/max with margin for autoscale
                var minVal = Float.MAX_VALUE
                var maxVal = -Float.MAX_VALUE
                for (v in points) {
                    if (v < minVal) minVal = v
                    if (v > maxVal) maxVal = v
                }
                val range = (maxVal - minVal).coerceAtLeast(30f)
                val paddedMin = minVal - range * 0.15f
                val paddedRange = range * 1.3f

                val n = points.size
                if (n < 2) return@Canvas

                val stepX = canvasWidth / (n - 1).coerceAtLeast(1)

                val tracePath = Path()
                val fillPath = Path()

                var startY = canvasHeight - ((points[0] - paddedMin) / paddedRange * canvasHeight)
                startY = startY.coerceIn(4f, canvasHeight - 4f)

                tracePath.moveTo(0f, startY)
                fillPath.moveTo(0f, canvasHeight)
                fillPath.lineTo(0f, startY)

                for (i in 1 until n) {
                    val x = i * stepX
                    var y = canvasHeight - ((points[i] - paddedMin) / paddedRange * canvasHeight)
                    y = y.coerceIn(4f, canvasHeight - 4f)

                    val prevX = (i - 1) * stepX
                    var prevY = canvasHeight - ((points[i - 1] - paddedMin) / paddedRange * canvasHeight)
                    prevY = prevY.coerceIn(4f, canvasHeight - 4f)

                    // Smooth cubic bezier connection
                    val cX1 = prevX + (x - prevX) / 2f
                    val cX2 = prevX + (x - prevX) / 2f
                    tracePath.cubicTo(cX1, prevY, cX2, y, x, y)
                    fillPath.cubicTo(cX1, prevY, cX2, y, x, y)
                }

                fillPath.lineTo(canvasWidth, canvasHeight)
                fillPath.close()

                // Draw gradient under-curve
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(fillColor.copy(alpha = 0.28f), fillColor.copy(alpha = 0.02f)),
                        startY = 0f,
                        endY = canvasHeight
                    )
                )

                // Draw waveform trace line
                drawPath(
                    path = tracePath,
                    color = traceColor,
                    style = Stroke(
                        width = 2.4f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Draw leading edge indicator dot
                val lastX = (n - 1) * stepX
                val lastY = (canvasHeight - ((points.last() - paddedMin) / paddedRange * canvasHeight)).coerceIn(4f, canvasHeight - 4f)
                drawCircle(
                    color = traceColor,
                    radius = 4.5f,
                    center = Offset(lastX, lastY)
                )
                drawCircle(
                    color = traceColor.copy(alpha = 0.25f),
                    radius = 8.5f,
                    center = Offset(lastX, lastY)
                )
            }

            // Channel watermark label in top-left
            Text(
                text = channelLabel,
                style = MaterialTheme.typography.labelSmall,
                color = traceColor.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMedicalGrid(width: Float, height: Float) {
    val subGridSize = 16f
    var x = 0f
    var col = 0
    while (x <= width) {
        val isMajor = col % 4 == 0
        drawLine(
            color = if (isMajor) SensorGridLine else SensorGridSubLine,
            start = Offset(x, 0f),
            end = Offset(x, height),
            strokeWidth = if (isMajor) 1f else 0.5f
        )
        x += subGridSize
        col++
    }

    var y = 0f
    var row = 0
    while (y <= height) {
        val isMajor = row % 4 == 0
        drawLine(
            color = if (isMajor) SensorGridLine else SensorGridSubLine,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = if (isMajor) 1f else 0.5f
        )
        y += subGridSize
        row++
    }
}
