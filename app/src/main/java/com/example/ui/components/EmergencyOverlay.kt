package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.CallTarget
import com.example.domain.EmergencyStage
import com.example.domain.EmergencyState

@Composable
fun EmergencyOverlay(
    state: EmergencyState,
    onConfirmCallNow: () -> Unit,
    onCancelEmergency: () -> Unit
) {
    if (state.stage == EmergencyStage.IDLE) return

    Dialog(
        onDismissRequest = { /* Modal must be explicitly confirmed or cancelled */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Demo indicator badge if applicable
                if (state.isDemoMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFEF3C7))
                            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "DEMO SIMULATION ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                when (state.stage) {
                    EmergencyStage.PRE_CALL_ALERT -> PreCallAlertView(
                        state = state,
                        onConfirmCallNow = onConfirmCallNow,
                        onCancelEmergency = onCancelEmergency
                    )
                    EmergencyStage.DIALING -> DialingView(
                        state = state,
                        onCancelEmergency = onCancelEmergency
                    )
                    EmergencyStage.CALL_CONNECTED -> CallConnectedView(
                        state = state,
                        onEndCall = onCancelEmergency
                    )
                    EmergencyStage.CALL_UNANSWERED -> CallUnansweredView(
                        state = state,
                        onCancelEmergency = onCancelEmergency
                    )
                    EmergencyStage.IDLE -> { /* No-op */ }
                }
            }
        }
    }
}

@Composable
private fun PreCallAlertView(
    state: EmergencyState,
    onConfirmCallNow: () -> Unit,
    onCancelEmergency: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "alert_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alert_scale"
    )

    Box(
        modifier = Modifier
            .size(76.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(Color(0xFFFEE2E2)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = Color(0xFFDC2626),
            modifier = Modifier.size(42.dp)
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "CRITICAL HEALTH ALERT",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF991B1B)
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
        text = state.triggerReason,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFF1E293B),
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    // Countdown circle
    Box(
        modifier = Modifier
            .size(70.dp)
            .clip(CircleShape)
            .background(Color(0xFFFFF1F2))
            .border(2.dp, Color(0xFFFDA4AF), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${state.countdownRemainingSec}s",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFE11D48)
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = "Vibrating phone. Autocall sequence will launch in ${state.countdownRemainingSec}s unless cancelled.",
        style = MaterialTheme.typography.bodySmall,
        color = Color(0xFF64748B),
        textAlign = TextAlign.Center,
        fontSize = 11.5.sp
    )

    Spacer(modifier = Modifier.height(20.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onCancelEmergency,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("cancel_emergency_btn")
        ) {
            Text("Cancel (I'm OK)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Button(
            onClick = onConfirmCallNow,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("call_now_emergency_btn")
        ) {
            Icon(imageVector = Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Call Now", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DialingView(
    state: EmergencyState,
    onCancelEmergency: () -> Unit
) {
    CircularProgressIndicator(
        modifier = Modifier.size(48.dp),
        color = Color(0xFFDC2626),
        strokeWidth = 3.dp
    )

    Spacer(modifier = Modifier.height(14.dp))

    Text(
        text = "Emergency Autocall Dialing...",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF0F1D36)
    )

    Spacer(modifier = Modifier.height(4.dp))

    Text(
        text = "Priority: ${state.currentTarget.label} (${state.currentTargetNumber})",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFF0284C7)
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = "Priority Ladder: Ambulance ➔ Relative ➔ Emergency (Loop #${state.loopCount})",
        style = MaterialTheme.typography.labelSmall,
        color = Color(0xFF64748B),
        fontSize = 11.sp
    )

    Spacer(modifier = Modifier.height(20.dp))

    OutlinedButton(
        onClick = onCancelEmergency,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("cancel_dialing_btn")
    ) {
        Icon(imageVector = Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Stop Autocall")
    }
}

@Composable
private fun CallConnectedView(
    state: EmergencyState,
    onEndCall: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(Color(0xFFDCFCE7)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.PhoneInTalk,
            contentDescription = null,
            tint = Color(0xFF16A34A),
            modifier = Modifier.size(32.dp)
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        text = "CALL CONNECTED",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF16A34A)
    )

    Text(
        text = "${state.currentTarget.label} • 00:${String.format("%02d", state.callDurationSec)}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = Color(0xFF64748B)
    )

    Spacer(modifier = Modifier.height(14.dp))

    // Audio Broadcast Indicator
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.RecordVoiceOver,
                contentDescription = null,
                tint = Color(0xFF15803D),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Broadcasting Patient Emergency Audio",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF166534)
                )
                Text(
                    text = "Playing pre-recorded message through speaker to responder...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF15803D),
                    fontSize = 10.sp
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(18.dp))

    Button(
        onClick = onEndCall,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("end_connected_call_btn")
    ) {
        Icon(imageVector = Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("End Call & Dismiss")
    }
}

@Composable
private fun CallUnansweredView(
    state: EmergencyState,
    onCancelEmergency: () -> Unit
) {
    Icon(
        imageVector = Icons.Default.CallEnd,
        contentDescription = null,
        tint = Color(0xFFF59E0B),
        modifier = Modifier.size(40.dp)
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        text = "No Answer from ${state.currentTarget.label}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF0F1D36)
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
        text = "Advancing down priority chain to next contact...",
        style = MaterialTheme.typography.bodySmall,
        color = Color(0xFF64748B),
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    OutlinedButton(
        onClick = onCancelEmergency,
        shape = RoundedCornerShape(10.dp)
    ) {
        Text("Cancel Sequence")
    }
}
