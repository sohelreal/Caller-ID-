package com.example.callerid.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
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
import com.example.callerid.contacts.ContactsHelper
import com.example.callerid.contacts.SavedContactItem
import com.example.callerid.dialer.CallDialerHelper
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    defaultRegion: String = "CA"
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var contacts by remember { mutableStateOf<List<SavedContactItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<SavedContactItem?>(null) }

    fun refreshContacts() {
        if (!hasPermission) return
        scope.launch {
            isLoading = true
            CallerLookupRepository(context).syncSavedContactsToCache(context, defaultRegion)
            contacts = ContactsHelper.loadContacts(context, defaultRegion)
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) refreshContacts()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            refreshContacts()
        }
    }

    DisposableEffect(lifecycleOwner, hasPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasPermission) {
                refreshContacts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filteredContacts = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            contacts
        } else {
            contacts.filter {
                it.name.lowercase().contains(q) ||
                    it.e164Number.lowercase().contains(q) ||
                    it.rawNumber.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Contacts",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            if (hasPermission) {
                TextButton(onClick = { refreshContacts() }) {
                    Text("Refresh")
                }
            }
        }

        if (!hasPermission) {
            Text(
                text = "Allow Contacts access to view saved contacts and show contact names on incoming or recent calls.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                Text("Grant Contacts Permission")
            }
            return@Column
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search name or number") },
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            }
        )

        if (isLoading && contacts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredContacts, key = { "${it.id}_${it.e164Number}" }) { contact ->
                    ContactRowCard(
                        contact = contact,
                        onCardClick = { selectedContact = contact },
                        onCallClick = { CallDialerHelper.placeCall(context, contact.e164Number) }
                    )
                }
            }
        }
    }

    selectedContact?.let { contact ->
        CallerDetailBottomSheet(
            profile = ResolvedCallerProfile(
                e164Number = contact.e164Number,
                name = contact.name,
                category = "Saved Contact",
                locationText = contact.locationText,
                carrierText = contact.carrierText,
                isSpam = false,
                spamScore = 0
            ),
            isSavedContact = true,
            existingContactId = contact.id,
            onDismiss = { selectedContact = null },
            onReportSpam = {}
        )
    }
}

@Composable
private fun ContactRowCard(
    contact: SavedContactItem,
    onCardClick: () -> Unit,
    onCallClick: () -> Unit
) {
    val initial = contact.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
    val locationLine = listOfNotNull(
        contact.locationText.takeIf { it.isNotBlank() },
        contact.carrierText.takeIf { it.isNotBlank() && it != "Unknown Carrier" }
    ).joinToString(" • ")

    Card(
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = contact.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = contact.e164Number,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (locationLine.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = locationLine,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            FilledIconButton(
                onClick = onCallClick,
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color(0xFF2E7D32),
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "Call ${contact.name}",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
