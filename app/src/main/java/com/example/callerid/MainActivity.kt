package com.example.callerid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.callerid.dialer.CallDialerHelper
import com.example.callerid.ui.*

private enum class MainTab(
    val label: String,
    val icon: ImageVector
) {
    DIALPAD("Dialpad", Icons.Default.Dialpad),
    RECENTS("Recents", Icons.Default.History),
    CONTACTS("Contacts", Icons.Default.Contacts),
    LOOKUP("Lookup", Icons.Default.Search),
    SETUP("Setup", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CallerMainShell()
            }
        }
    }
}

@Composable
private fun CallerMainShell() {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(MainTab.DIALPAD) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                MainTab.DIALPAD -> DialpadScreen(defaultRegion = "CA")
                MainTab.RECENTS -> RecentCallsScreen(
                    defaultRegion = "CA",
                    onCallNumber = { numberToCall ->
                        CallDialerHelper.placeCall(context, numberToCall)
                    }
                )
                MainTab.CONTACTS -> ContactsScreen(defaultRegion = "CA")
                MainTab.LOOKUP -> LookupScreen(defaultRegion = "CA")
                MainTab.SETUP -> SetupScreen(defaultRegion = "CA")
            }
        }
    }
}
