package id.anargya.veacontrol.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.anargya.veacontrol.core.designsystem.ConnectionBar
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.session.ConnectionState
import id.anargya.veacontrol.data.ServerProfile

data class VeaTab(val route: String, val label: String, val icon: ImageVector, val title: String)

/** Four task-based tabs (PRD v2 §2.2). Settings is the top-bar gear, servers is the switcher. */
val veaTabs = listOf(
    VeaTab("home", "Beranda", Icons.Default.Home, "Beranda"),
    VeaTab("bot", "Bot", Icons.Default.SmartToy, "Bot"),
    VeaTab("logs", "Log", Icons.Default.ReceiptLong, "Log"),
    VeaTab("tools", "Remote", Icons.Default.Bolt, "Remote")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeaAppShell(
    connectionState: ConnectionState = ConnectionState.Idle,
    onReconnect: () -> Unit = {},
    profiles: List<ServerProfile> = emptyList(),
    activeProfileId: String? = null,
    onSelectProfile: (String) -> Unit = {},
    onManageServers: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    content: @Composable (
        route: String,
        navigateTab: (String) -> Unit,
        openDetail: (String) -> Unit
    ) -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"
    val isDetail = route.startsWith("detail/")
    val isSettings = route == "settings"
    val currentTab = veaTabs.firstOrNull { it.route == route }
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }
    val detailTitle = when (route) {
        "detail/management" -> "Manajemen"
        "detail/history" -> "Riwayat aksi"
        "settings" -> "Pengaturan"
        else -> "Detail"
    }
    var showSwitcher by remember { mutableStateOf(false) }
    val tokens = LocalVeaTokens.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (!isDetail && !isSettings) {
                        // Server switcher as the title.
                        Text(
                            activeProfile?.displayName ?: "Pilih server",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.clickableNoRipple { showSwitcher = true }
                        )
                    } else {
                        Text(detailTitle)
                    }
                },
                navigationIcon = {
                    if (isDetail || isSettings) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    ConnectionBar(state = connectionState, onClick = onReconnect)
                    IconButton(onClick = {
                        navController.navigate("settings") { launchSingleTop = true }
                    }) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (!isDetail && !isSettings) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    veaTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = tokens.elevated,
                                unselectedIconColor = tokens.textSecondary,
                                unselectedTextColor = tokens.textSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding)
        ) {
            veaTabs.forEach { tab ->
                composable(tab.route) {
                    content(
                        tab.route,
                        navController::navigateTab,
                        { detail -> navController.navigate("detail/$detail") }
                    )
                }
            }
            composable("settings") {
                content(
                    "settings",
                    navController::navigateTab,
                    { detail -> navController.navigate("detail/$detail") }
                )
            }
            composable("console") {
                content(
                    "console",
                    navController::navigateTab,
                    { detail -> navController.navigate("detail/$detail") }
                )
            }
            composable("detail/{kind}") { entry ->
                content(
                    "detail/" + (entry.arguments?.getString("kind") ?: "logs"),
                    navController::navigateTab,
                    {}
                )
            }
        }
    }

    if (showSwitcher) {
        ServerSwitcherSheet(
            profiles = profiles,
            activeProfileId = activeProfileId,
            onSelect = { id -> onSelectProfile(id); showSwitcher = false },
            onManage = { showSwitcher = false; onManageServers() },
            onDismiss = { showSwitcher = false }
        )
    }
}

private fun androidx.navigation.NavHostController.navigateTab(tab: String) {
    navigate(tab) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
