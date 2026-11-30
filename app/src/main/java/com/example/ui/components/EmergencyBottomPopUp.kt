package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.RecordVoiceOver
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.EmergencyStage
import com.example.domain.EmergencyState

@Composable
fun EmergencyBottomPopUp(
    state: EmergencyState,
    onConfirmCallNow: () -> Unit,
    onCancelEmergency: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVisible = state.stage != EmergencyStage.IDLE

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(400, easing = FastOutSlowInEasing)
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(350, easing = FastOutSlowInEasing)
        ),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = Color.White,
            tonalElevation = 16.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.5.dp, Color(0xFFFDA4AF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Drag handle bar
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFCBD5E1))
                        .align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(10.dp))

                when (state.stage) {
                    EmergencyStage.PRE_CALL_ALERT -> PreCallBottomView(
                        state = state,
                        onConfirmCallNow = onConfirmCallNow,
                        onCancelEmergency = onCancelEmergency
                    )
                    EmergencyStage.DIALING -> DialingBottomView(
                        state = state,
                        onCancelEmergency = onCancelEmergency
                    )
                    EmergencyStage.CALL_CONNECTED -> ConnectedBottomView(
                        state = state,
                        onEndCall = onCancelEmergency
                    )
                    EmergencyStage.CALL_UNANSWERED -> UnansweredBottomView(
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
private fun PreCallBottomView(
    state: EmergencyState,
    onConfirmCallNow: () -> Unit,
    onCancelEmergency: () -> Unit
) {
    // Ringing bell animation
    val infiniteTransition = rememberInfiniteTransition(label = "bell_ring")
    val bellAngle by infiniteTransition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(120, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bell_rotation"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            // Ringing Bell Icon with glowing alert background
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFEE2E2))
                    .border(1.5.dp, Color(0xFFDC2626), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = "Emergency Bell Alert",
                    tint = Color(0xFFDC2626),
                    modifier = Modifier
                        .size(26.dp)
                        .rotate(bellAngle)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "EMERGENCY CALL NOW",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF991B1B),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFDC2626))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${state.countdownRemainingSec}s",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = state.triggerReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1E293B),
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Alarm ringing & vibrating • Autocalling Ambulance in ${state.countdownRemainingSec}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B),
                    fontSize = 10.sp
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Interactive Action Buttons
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onCancelEmergency,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF16A34A)),
            border = BorderStroke(1.5.dp, Color(0xFF16A34A)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .testTag("popup_cancel_emergency_btn")
        ) {
            Text("Cancel (I'm OK)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        Button(
            onClick = onConfirmCallNow,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .testTag("popup_call_now_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Call Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DialingBottomView(
    state: EmergencyState,
    onCancelEmergency: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = Color(0xFFDC2626),
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Dialing: ${state.currentTarget.label} (${state.currentTargetNumber})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F1D36),
                    fontSize = 13.sp
                )
                Text(
                    text = "Priority 1. Ambulance ➔ 2. Relative ➔ 3. Emergency (Loop #${state.loopCount})",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B),
                    fontSize = 10.sp
                )
            }
        }

        Button(
            onClick = onCancelEmergency,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.height(38.dp)
        ) {
            Icon(imageVector = Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Stop", fontSize = 11.sp)
        }
    }
}

@Composable
private fun ConnectedBottomView(
    state: EmergencyState,
    onEndCall: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDCFCE7)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhoneInTalk,
                    contentDescription = null,
                    tint = Color(0xFF16A34A),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "CALL CONNECTED • 00:${String.format("%02d", state.callDurationSec)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF16A34A),
                        fontSize = 12.5.sp
                    )
                }
                Text(
                    text = "Broadcasting Patient Emergency Voice Message to responder...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF166534),
                    fontSize = 10.sp
                )
            }
        }

        Button(
            onClick = onEndCall,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.height(38.dp)
        ) {
            Icon(imageVector = Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("End", fontSize = 11.sp)
        }
    }
}

@Composable
private fun UnansweredBottomView(
    state: EmergencyState,
    onCancelEmergency: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "No Answer from ${state.currentTarget.label}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB45309),
                fontSize = 12.5.sp
            )
            Text(
                text = "Advancing priority ladder to next contact...",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
                fontSize = 10.sp
            )
        }

        OutlinedButton(
            onClick = onCancelEmergency,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text("Cancel", fontSize = 11.sp)
        }
    }
}
