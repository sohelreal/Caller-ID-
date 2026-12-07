package com.example.callerid.ui

import android.os.Bundle
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.callerid.cache.ResolvedCallerProfile
import com.example.callerid.service.CallManager

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                InCallScreen(onCallEnded = { finish() })
            }
        }
    }
}

@Composable
fun InCallScreen(onCallEnded: () -> Unit) {
    val callState by CallManager.callState.collectAsState()
    val profile by CallManager.callerProfile.collectAsState()
    val isMuted by CallManager.isMuted.collectAsState()
    val isSpeakerOn by CallManager.isSpeakerOn.collectAsState()

    LaunchedEffect(callState) {
        if (callState == Call.STATE_DISCONNECTED) {
            onCallEnded()
        }
    }

    val isRinging = callState == Call.STATE_RINGING
    val statusText = when (callState) {
        Call.STATE_RINGING -> "Incoming Call"
        Call.STATE_DIALING -> "Calling..."
        Call.STATE_ACTIVE -> "Connected"
        Call.STATE_HOLDING -> "On Hold"
        else -> "Call Ended"
    }

    val containerBg = if (profile?.isSpam == true) {
        Color(0xFF3B0D0C)
    } else {
        Color(0xFF0B192C)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        CallerHeaderSection(statusText = statusText, profile = profile)

        if (isRinging) {
            IncomingCallActions(
                onDecline = { CallManager.hangUp() },
                onAnswer = { CallManager.answer() }
            )
        } else {
            ActiveCallControls(
                isMuted = isMuted,
                isSpeakerOn = isSpeakerOn,
                onToggleMute = { CallManager.toggleMute() },
                onToggleSpeaker = { CallManager.toggleSpeaker() },
                onEndCall = { CallManager.hangUp() }
            )
        }
    }
}

@Composable
private fun CallerHeaderSection(
    statusText: String,
    profile: ResolvedCallerProfile?
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = statusText,
            color = Color(0xFF90CAF9),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = profile?.name ?: "Identifying Caller...",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = profile?.e164Number.orEmpty(),
            color = Color(0xFFE0E0E0),
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        val locationCarrierLine = listOfNotNull(
            profile?.locationText?.takeIf { it.isNotBlank() },
            profile?.carrierText?.takeIf { it.isNotBlank() && it != "Unknown Carrier" }
        ).joinToString(" • ")

        if (locationCarrierLine.isNotEmpty()) {
            Surface(
                color = Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Location",
                        tint = Color(0xFF80CBC4),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = locationCarrierLine,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                }
            }
        }

        if (profile?.isSpam == true) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = Color(0xFFD32F2F),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "SPAM WARNING (${profile.spamScore} reports)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveCallControls(
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToggleControlButton(
                label = if (isMuted) "Muted" else "Mute",
                active = isMuted,
                icon = if (isMuted) Icons.Outlined.MicOff else Icons.Default.Mic,
                onClick = onToggleMute
            )
            ToggleControlButton(
                label = "Speaker",
                active = isSpeakerOn,
                icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Outlined.VolumeUp,
                onClick = onToggleSpeaker
            )
        }

        Spacer(modifier = Modifier.height(36.dp))

        FilledIconButton(
            onClick = onEndCall,
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFE53935))
        ) {
            Icon(
                imageVector = Icons.Default.CallEnd,
                contentDescription = "End Call",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
private fun ToggleControlButton(
    label: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (active) Color(0xFF1E88E5) else Color.White.copy(alpha = 0.14f),
                contentColor = Color.White
            )
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = label, color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun IncomingCallActions(
    onDecline: () -> Unit,
    onAnswer: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledIconButton(
                onClick = onDecline,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFE53935))
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = "Decline",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Decline", color = Color.White, fontSize = 14.sp)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledIconButton(
                onClick = onAnswer,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF43A047))
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "Answer",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Answer", color = Color.White, fontSize = 14.sp)
        }
    }
}
