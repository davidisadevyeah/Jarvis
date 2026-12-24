package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.system.CrashLogger
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisHudBackground
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.LiveCameraScreen
import com.example.ui.screens.NotesRemindersScreen
import com.example.ui.screens.PhoneAgentScreen
import com.example.ui.screens.PrankPanelScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolboxScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.JarvisTokens
import com.example.ui.theme.SeasonalHolidayManager
import com.example.voice.WakeWordService

private enum class JarvisDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    ASSISTANT("assistant", "Asistent", Icons.Rounded.AutoAwesome, Icons.Rounded.AutoAwesome, "nav_assistant"),
    NOTES("notes", "Note", Icons.Rounded.StickyNote2, Icons.Outlined.StickyNote2, "nav_notes"),
    CONTACTS("contacts", "Contacte", Icons.Rounded.Contacts, Icons.Outlined.Contacts, "nav_contacts"),
    SETTINGS("settings", "Setări", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)

        // PASUL 1 (obligatoriu): configurăm App Check cu intent-ul de lansare înainte de UI sau ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val wokeFromService = intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE_TRIGGERED, false) == true

        setContent {
            val jarvisViewModel: JarvisViewModel = viewModel()
            val settings by jarvisViewModel.settings.collectAsStateWithLifecycle()
            val holidayInfo = remember(settings.holidayMode) {
                SeasonalHolidayManager.resolve(settings.holidayMode)
            }

            LaunchedEffect(wokeFromService) {
                if (wokeFromService) {
                    jarvisViewModel.triggerWakeWordFromIntent()
                }
            }

            JarvisTheme(
                accentTheme = settings.accentTheme,
                holidayInfo = holidayInfo
            ) {
                JarvisAppRoot(
                    viewModel = jarvisViewModel,
                    reduceAnimations = settings.reduceAnimations
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun JarvisAppRoot(
    viewModel: JarvisViewModel,
    reduceAnimations: Boolean
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: JarvisDestination.ASSISTANT.route
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val liveCameraOpen by viewModel.liveCameraOpen.collectAsStateWithLifecycle()
    val prankPanelOpen by viewModel.prankPanelOpen.collectAsStateWithLifecycle()
    val toolboxOpen by viewModel.toolboxOpen.collectAsStateWithLifecycle()
    val toolboxInitialTab by viewModel.toolboxInitialTab.collectAsStateWithLifecycle()
    val phoneAgentOpen by viewModel.phoneAgentOpen.collectAsStateWithLifecycle()
    val imageStudioOpen by viewModel.imageStudioOpen.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = JarvisTokens.colors

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    JarvisHudBackground(reduceAnimations = reduceAnimations) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = colors.textPrimary,
                            actionColor = colors.accent
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = colors.backdropBottom.copy(alpha = 0.92f),
                            tonalElevation = 0.dp
                        ) {
                            JarvisDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.accent,
                                        selectedTextColor = colors.accent,
                                        unselectedIconColor = colors.textSecondary,
                                        unselectedTextColor = colors.textSecondary,
                                        indicatorColor = colors.accent.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = colors.backdropBottom.copy(alpha = 0.90f),
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            JarvisDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = colors.accent,
                                        selectedTextColor = colors.accent,
                                        unselectedIconColor = colors.textSecondary,
                                        unselectedTextColor = colors.textSecondary,
                                        indicatorColor = colors.accent.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = JarvisDestination.ASSISTANT.route
                        ) {
                            composable(JarvisDestination.ASSISTANT.route) {
                                AssistantScreen(viewModel = viewModel)
                            }
                            composable(JarvisDestination.NOTES.route) {
                                NotesRemindersScreen(viewModel = viewModel)
                            }
                            composable(JarvisDestination.CONTACTS.route) {
                                ContactsScreen(viewModel = viewModel)
                            }
                            composable(JarvisDestination.SETTINGS.route) {
                                SettingsScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }

            if (liveCameraOpen) {
                LiveCameraScreen(
                    viewModel = viewModel,
                    onClose = { viewModel.closeLiveCamera() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (prankPanelOpen) {
                PrankPanelScreen(
                    viewModel = viewModel,
                    onClose = { viewModel.closePrankPanel() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (toolboxOpen) {
                ToolboxScreen(
                    viewModel = viewModel,
                    initialTab = toolboxInitialTab,
                    onClose = { viewModel.closeToolbox() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (phoneAgentOpen) {
                PhoneAgentScreen(
                    viewModel = viewModel,
                    onClose = { viewModel.closePhoneAgent() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (imageStudioOpen) {
                com.example.ui.screens.ImageStudioScreen(
                    viewModel = viewModel,
                    onClose = { viewModel.closeImageStudio() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
