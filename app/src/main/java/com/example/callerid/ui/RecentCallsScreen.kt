package com.example.callerid.ui

import android.Manifest
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.cache.ResolvedCallerProfile
import com.example.callerid.calllog.CallLogReader
import com.example.callerid.calllog.RecentCallItem
import com.example.callerid.contacts.ContactInsertHelper
import kotlinx.coroutines.launch
import java.security.MessageDigest

@Composable
fun RecentCallsScreen(
    defaultRegion: String = "CA",
    onCallNumber: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var calls by remember { mutableStateOf<List<RecentCallItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var reportingNumber by remember { mutableStateOf<String?>(null) }
    var selectedProfile by remember { mutableStateOf<ResolvedCallerProfile?>(null) }

    val deviceHash = remember {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "unknown-device"
        MessageDigest.getInstance("SHA-256")
            .digest(androidId.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun refreshLog() {
        if (!hasPermission) return
        scope.launch {
            isLoading = true
            val repo = CallerLookupRepository(context)
            repo.syncSavedContactsToCache(context, defaultRegion)
            calls = CallLogReader.loadRecentCalls(context, defaultRegion = defaultRegion)
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) refreshLog()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            refreshLog()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
        }
    }

    DisposableEffect(lifecycleOwner, hasPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasPermission) {
                refreshLog()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun submitSpamReport(target: ResolvedCallerProfile) {
        scope.launch {
            reportingNumber = target.e164Number
            val ok = CallerLookupRepository(context).reportSpamNumber(
                rawNumber = target.e164Number,
                locationLabel = target.locationText,
                deviceHash = deviceHash,
                defaultRegion = defaultRegion
            )
            reportingNumber = null
            if (ok) {
                val updated = target.copy(
                    isSpam = true,
                    category = "Spam",
                    spamScore = target.spamScore + 1
                )
                if (selectedProfile?.e164Number == target.e164Number) {
                    selectedProfile = updated
                }
                calls = calls.map { existing ->
                    if (existing.profile.e164Number == target.e164Number) {
                        existing.copy(profile = updated)
                    } else {
                        existing
                    }
                }
                snackbarHostState.showSnackbar("Reported ${target.e164Number} as spam")
            } else {
                snackbarHostState.showSnackbar("Could not submit report. Check network.")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Calls",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                if (hasPermission) {
                    TextButton(onClick = { refreshLog() }) {
                        Text("Refresh")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!hasPermission) {
                Text(
                    text = "Call Log permission is required to display recent calls, identify callers, and report spam.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALL_LOG) }) {
                    Text("Grant Call Log Permission")
                }
                return@Column
            }

            if (isLoading && calls.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(calls, key = { it.id }) { item ->
                        CallLogRowCard(
                            item = item,
                            isReporting = reportingNumber == item.profile.e164Number,
                            onCardClick = { selectedProfile = item.profile },
                            onCallClick = { onCallNumber(item.profile.e164Number) },
                            onAddToContact = {
                                ContactInsertHelper.launchAddContact(
                                    context = context,
                                    phoneNumber = item.profile.e164Number,
                                    suggestedName = item.profile.name
                                )
                            },
                            onReportSpam = { submitSpamReport(item.profile) }
                        )
                    }
                }
            }
        }
    }

    selectedProfile?.let { profile ->
        CallerDetailBottomSheet(
            profile = profile,
            isReportingSpam = reportingNumber == profile.e164Number,
            onDismiss = { selectedProfile = null },
            onReportSpam = { submitSpamReport(it) }
        )
    }
}

@Composable
private fun CallLogRowCard(
    item: RecentCallItem,
    isReporting: Boolean,
    onCardClick: () -> Unit,
    onCallClick: () -> Unit,
    onAddToContact: () -> Unit,
    onReportSpam: () -> Unit
) {
    val directionIcon = when (item.callType) {
        CallLog.Calls.OUTGOING_TYPE -> Icons.Default.CallMade
        CallLog.Calls.MISSED_TYPE -> Icons.Default.CallMissed
        else -> Icons.Default.CallReceived
    }
    val directionTint = when (item.callType) {
        CallLog.Calls.MISSED_TYPE -> Color(0xFFD32F2F)
        CallLog.Calls.OUTGOING_TYPE -> Color(0xFF1E88E5)
        else -> Color(0xFF2E7D32)
    }

    val locationLine = listOfNotNull(
        item.profile.locationText.takeIf { it.isNotBlank() },
        item.profile.carrierText.takeIf { it.isNotBlank() && it != "Unknown Carrier" }
    ).joinToString(" • ")

    Card(
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.profile.isSpam) {
                Color(0xFFFFEBEE)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = directionIcon,
                        contentDescription = null,
                        tint = directionTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = item.profile.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = if (item.profile.isSpam) Color(0xFFB71C1C) else Color.Unspecified
                        )
                        Text(
                            text = "${item.profile.e164Number} • ${item.formattedTime}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (item.profile.isSpam) {
                    Surface(
                        color = Color(0xFFD32F2F),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "SPAM",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (locationLine.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = locationLine,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCallClick) {
                    Text("Call")
                }
                TextButton(onClick = onAddToContact) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Contact")
                }
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedButton(
                    onClick = onReportSpam,
                    enabled = !isReporting
                ) {
                    Icon(
                        imageVector = Icons.Default.Report,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isReporting) "Reporting..." else "Report Spam")
                }
            }
        }
    }
}
