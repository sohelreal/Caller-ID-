package com.example.callerid.ui

import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.cache.ResolvedCallerProfile
import com.example.callerid.contacts.ContactInsertHelper
import com.example.callerid.dialer.CallDialerHelper
import kotlinx.coroutines.launch
import java.security.MessageDigest

@Composable
fun LookupScreen(
    defaultRegion: String = "CA"
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var queryText by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var isReporting by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDetailSheet by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Telemarketing / Robocall") }
    var resultProfile by remember { mutableStateOf<ResolvedCallerProfile?>(null) }
    var hasSearched by remember { mutableStateOf(false) }

    val deviceHash = remember {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "unknown-device"
        MessageDigest.getInstance("SHA-256")
            .digest(androidId.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun performLookup() {
        val trimmed = queryText.trim()
        if (trimmed.isEmpty()) return
        keyboardController?.hide()
        scope.launch {
            isSearching = true
            hasSearched = true
            resultProfile = CallerLookupRepository(context).resolveCaller(
                rawNumber = trimmed,
                defaultRegion = defaultRegion
            )
            isSearching = false
        }
    }

    DisposableEffect(lifecycleOwner, resultProfile?.e164Number) {
        val currentNumber = resultProfile?.e164Number
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && currentNumber != null) {
                scope.launch {
                    val repo = CallerLookupRepository(context)
                    repo.syncSavedContactsToCache(context, defaultRegion)
                    resultProfile = repo.resolveCaller(currentNumber, defaultRegion)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun submitSpamReport(target: ResolvedCallerProfile, reason: String) {
        scope.launch {
            isReporting = true
            val ok = CallerLookupRepository(context).reportSpamNumber(
                rawNumber = target.e164Number,
                locationLabel = target.locationText,
                deviceHash = deviceHash,
                defaultRegion = defaultRegion
            )
            isReporting = false
            if (ok) {
                resultProfile = target.copy(
                    isSpam = true,
                    category = "Spam",
                    spamScore = target.spamScore + 1
                )
                snackbarHostState.showSnackbar("Reported ${target.e164Number} as spam ($reason)")
            } else {
                snackbarHostState.showSnackbar("Failed to submit spam report")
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Number Lookup",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = queryText,
                onValueChange = { queryText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Enter phone number (e.g. +13065550199)") },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (queryText.isNotEmpty()) {
                        IconButton(onClick = {
                            queryText = ""
                            resultProfile = null
                            hasSearched = false
                        }) {
                            Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { performLookup() }
                )
            )

            Button(
                onClick = { performLookup() },
                enabled = queryText.isNotBlank() && !isSearching,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Looking up...")
                } else {
                    Text("Identify Number")
                }
            }

            if (hasSearched && !isSearching) {
                resultProfile?.let { profile ->
                    LookupResultCard(
                        profile = profile,
                        isReporting = isReporting,
                        onCardClick = { showDetailSheet = true },
                        onCallClick = { CallDialerHelper.placeCall(context, profile.e164Number) },
                        onAddToContact = {
                            ContactInsertHelper.launchAddContact(
                                context = context,
                                phoneNumber = profile.e164Number,
                                suggestedName = profile.name
                            )
                        },
                        onOpenReportDialog = { showReportDialog = true }
                    )
                }
            }
        }
    }

    if (showDetailSheet && resultProfile != null) {
        CallerDetailBottomSheet(
            profile = resultProfile!!,
            isReportingSpam = isReporting,
            onDismiss = { showDetailSheet = false },
            onReportSpam = { target ->
                showDetailSheet = false
                submitSpamReport(target, reportReason)
            }
        )
    }

    if (showReportDialog && resultProfile != null) {
        val target = resultProfile!!
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Spam Number") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Flag ${target.e164Number} as spam in the directory?")
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isReporting,
                    onClick = {
                        showReportDialog = false
                        submitSpamReport(target, reportReason)
                    }
                ) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LookupResultCard(
    profile: ResolvedCallerProfile,
    isReporting: Boolean,
    onCardClick: () -> Unit,
    onCallClick: () -> Unit,
    onAddToContact: () -> Unit,
    onOpenReportDialog: () -> Unit
) {
    val locationCarrier = listOfNotNull(
        profile.locationText.takeIf { it.isNotBlank() },
        profile.carrierText.takeIf { it.isNotBlank() && it != "Unknown Carrier" }
    ).joinToString(" • ")

    Card(
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (profile.isSpam) {
                Color(0xFFFFEBEE)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (profile.isSpam) Color(0xFFB71C1C) else Color.Unspecified
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${profile.e164Number} • ${profile.category}",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (profile.isSpam) {
                    Surface(
                        color = Color(0xFFD32F2F),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "SPAM (${profile.spamScore})",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (locationCarrier.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = locationCarrier,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCallClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Call")
                }

                OutlinedButton(
                    onClick = onAddToContact,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save")
                }

                OutlinedButton(
                    onClick = onOpenReportDialog,
                    enabled = !isReporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Report,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isReporting) "..." else "Spam")
                }
            }
        }
    }
}
