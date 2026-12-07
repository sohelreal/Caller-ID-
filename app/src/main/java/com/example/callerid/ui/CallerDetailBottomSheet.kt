package com.example.callerid.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.cache.ResolvedCallerProfile
import com.example.callerid.contacts.ContactInsertHelper
import com.example.callerid.dialer.CallDialerHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallerDetailBottomSheet(
    profile: ResolvedCallerProfile,
    isSavedContact: Boolean = profile.category.equals("Saved Contact", ignoreCase = true),
    existingContactId: String? = null,
    isReportingSpam: Boolean = false,
    onDismiss: () -> Unit,
    onReportSpam: (ResolvedCallerProfile) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val repo = remember(context) { CallerLookupRepository(context) }
    val scope = rememberCoroutineScope()

    var isLocallyBlocked by remember(profile.e164Number) { mutableStateOf(false) }

    LaunchedEffect(profile.e164Number) {
        isLocallyBlocked = repo.isNumberBlocked(profile.e164Number)
    }

    val initial = profile.name
        .firstOrNull { it.isLetterOrDigit() }
        ?.uppercaseChar()
        ?.toString() ?: "#"

    val avatarBg = when {
        profile.isSpam -> Color(0xFFD32F2F)
        isSavedContact -> Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.primary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(54.dp),
                    shape = CircleShape,
                    color = avatarBg
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (profile.isSpam) Color(0xFFB71C1C) else Color.Unspecified
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = if (profile.isSpam) {
                            Color(0xFFFFEBEE)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (profile.isSpam) {
                                "SPAM • ${profile.spamScore} reports"
                            } else {
                                profile.category
                            },
                            color = if (profile.isSpam) {
                                Color(0xFFB71C1C)
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            HorizontalDivider()

            DetailInfoRow(
                icon = Icons.Default.Phone,
                label = "Phone Number (E.164)",
                value = profile.e164Number,
                trailingContent = {
                    IconButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Phone Number", profile.e164Number))
                        Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy number",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            DetailInfoRow(
                icon = Icons.Default.LocationOn,
                label = "Location / Region",
                value = profile.locationText.ifBlank { "Unknown Region" }
            )

            DetailInfoRow(
                icon = Icons.Default.CellTower,
                label = "Carrier / Network",
                value = profile.carrierText.ifBlank { "Unknown Carrier" }
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        CallDialerHelper.placeCall(context, profile.e164Number)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Call")
                }

                OutlinedButton(
                    onClick = {
                        val contactUri = existingContactId?.let {
                            Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, it)
                        }
                        onDismiss()
                        ContactInsertHelper.launchEditOrAddContact(
                            context = context,
                            phoneNumber = profile.e164Number,
                            suggestedName = profile.name,
                            existingContactLookupUri = contactUri
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isSavedContact) Icons.Default.Edit else Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSavedContact) "Edit" else "Save")
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        if (isLocallyBlocked) {
                            repo.unblockNumber(profile.e164Number)
                            isLocallyBlocked = false
                            Toast.makeText(context, "Unblocked ${profile.e164Number}", Toast.LENGTH_SHORT).show()
                        } else {
                            repo.blockNumber(
                                rawNumber = profile.e164Number,
                                displayName = profile.name
                            )
                            isLocallyBlocked = true
                            Toast.makeText(context, "Blocked ${profile.e164Number}", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isLocallyBlocked) MaterialTheme.colorScheme.primary else Color(0xFFD32F2F)
                )
            ) {
                Icon(
                    imageVector = if (isLocallyBlocked) Icons.Default.CheckCircle else Icons.Default.Block,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isLocallyBlocked) "Unblock Number" else "Block Number")
            }

            if (!isSavedContact) {
                OutlinedButton(
                    onClick = { onReportSpam(profile) },
                    enabled = !isReportingSpam,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color(0xFFD32F2F)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Report,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isReportingSpam) {
                            "Submitting Spam Report..."
                        } else if (profile.isSpam) {
                            "Confirm Spam Report"
                        } else {
                            "Report as Spam"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
        trailingContent?.invoke()
    }
}
