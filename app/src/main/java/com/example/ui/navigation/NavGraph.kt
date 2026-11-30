package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainViewModel
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MedicalBluePrimary
import com.example.ui.theme.MedicalOutline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.example.data.ble.BleConnectionState
import com.example.ui.components.PatchBatteryStripBar

enum class AppDestination(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Dashboard", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    HISTORY("History", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    MODELS("AI Models", Icons.Filled.Memory, Icons.Outlined.Memory, "nav_models"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun MainScreen(viewModel: MainViewModel) {
    var currentDestination by remember { mutableStateOf(AppDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val uiMessage by viewModel.uiEventMessage.collectAsState()

    val patchBatteryLevel by viewModel.patchBatteryLevel.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val demoState by viewModel.demoState.collectAsState()
    val isConnected = connectionState is BleConnectionState.Connected || demoState.isActive

    LaunchedEffect(uiMessage) {
        uiMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUiMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_bar_container")
            ) {
                // DiacPatch Battery Level Strip Bar: Gradual red-to-green gradient,
                // glowing magic wand tip at the end, resting at 0.9% when disconnected.
                PatchBatteryStripBar(
                    batteryPercent = patchBatteryLevel,
                    isConnected = isConnected
                )

                NavigationBar(
                    containerColor = Color.White,
                    tonalElevation = 8.dp
                ) {
                    AppDestination.entries.forEach { destination ->
                        val isSelected = currentDestination == destination
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { currentDestination = destination },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = destination.title
                                )
                            },
                            label = {
                                Text(
                                    text = destination.title,
                                    fontSize = 11.sp
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MedicalBluePrimary,
                                selectedTextColor = MedicalBluePrimary,
                                indicatorColor = MedicalBluePrimary.copy(alpha = 0.12f),
                                unselectedIconColor = Color(0xFF64748B),
                                unselectedTextColor = Color(0xFF64748B)
                            ),
                            modifier = Modifier.testTag(destination.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentDestination) {
                AppDestination.HOME -> HomeScreen(
                    viewModel = viewModel,
                    onNavigateToModels = { currentDestination = AppDestination.MODELS },
                    onNavigateToSettings = { currentDestination = AppDestination.SETTINGS }
                )
                AppDestination.HISTORY -> HistoryScreen(viewModel = viewModel)
                AppDestination.MODELS -> ModelManagerScreen(viewModel = viewModel)
                AppDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
            }
        }
    }
}
