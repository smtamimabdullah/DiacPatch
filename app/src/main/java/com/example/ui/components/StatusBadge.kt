package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ble.BleConnectionState
import com.example.domain.QualityLevel
import com.example.domain.SignalQuality
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnecting
import com.example.ui.theme.StatusDisconnected
import com.example.ui.theme.StatusScanning

@Composable
fun BleConnectionBadge(
    connectionState: BleConnectionState,
    modifier: Modifier = Modifier
) {
    val (statusText, statusColor, isPulsing) = when (connectionState) {
        is BleConnectionState.Connected -> Triple("Connected: ${connectionState.deviceName}", StatusConnected, false)
        is BleConnectionState.Connecting -> Triple("Connecting...", StatusConnecting, true)
        is BleConnectionState.Scanning -> Triple("Scanning (${connectionState.discoveredCount})...", StatusScanning, true)
        is BleConnectionState.Reconnecting -> Triple("Reconnecting (${connectionState.attempt})...", StatusScanning, true)
        is BleConnectionState.Error -> Triple("Error: ${connectionState.message}", StatusDisconnected, false)
        BleConnectionState.Disconnected -> Triple("Disconnected", StatusDisconnected, false)
    }

    val alphaAnim = if (isPulsing) {
        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
        val alpha by infiniteTransition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(600),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )
        alpha
    } else 1.0f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(statusColor.copy(alpha = 0.12f))
            .border(1.dp, statusColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(alphaAnim)
                .clip(CircleShape)
                .background(statusColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun SignalQualityBadge(
    quality: SignalQuality,
    modifier: Modifier = Modifier
) {
    val (badgeColor, textLabel) = when (quality.level) {
        QualityLevel.EXCELLENT -> Pair(Color(0xFF16A34A), "Signal: Good")
        QualityLevel.GOOD -> Pair(Color(0xFF0D9488), "Signal: Good")
        QualityLevel.FAIR -> Pair(Color(0xFFD97706), "Signal: Fair")
        QualityLevel.POOR -> Pair(Color(0xFFEA580C), "Signal: Low")
        QualityLevel.NO_CONTACT -> Pair(Color(0xFF94A3B8), "Signal: Inactive")
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(badgeColor.copy(alpha = 0.12f))
            .border(1.dp, badgeColor.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(badgeColor)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = textLabel,
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}
