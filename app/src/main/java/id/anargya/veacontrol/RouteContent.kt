package id.anargya.veacontrol

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import id.anargya.veacontrol.ui.AppSettingsViewModel
import id.anargya.veacontrol.ui.BotControlHost
import id.anargya.veacontrol.ui.BotScreen
import id.anargya.veacontrol.ui.ConsoleHost
import id.anargya.veacontrol.ui.DashboardScreen
import id.anargya.veacontrol.ui.DashboardViewModel
import id.anargya.veacontrol.ui.LogsHost
import id.anargya.veacontrol.ui.ManagementHost
import id.anargya.veacontrol.ui.RemoteHost
import id.anargya.veacontrol.ui.ServerSessionViewModel
import id.anargya.veacontrol.ui.ServersScreen
import id.anargya.veacontrol.ui.SettingsScreen

/** Binds one navigation route to its screen and shared view models (PRD v2 IA). */
@Composable
fun RouteContent(
    route: String,
    session: ServerSessionViewModel,
    settingsViewModel: AppSettingsViewModel,
    navigateTab: (String) -> Unit,
    openDetail: (String) -> Unit
) {
    if (route.startsWith("detail/")) {
        when (route.removePrefix("detail/")) {
            "management" -> ManagementHost(session = session)
            "control" -> BotControlHost(session = session)
            "servers" -> ServersScreen(
                session = session,
                onOpenConsole = { navigateTab("bot") },
                onOpenLogs = { navigateTab("logs") },
                onOpenManagement = { openDetail("management") },
                onOpenBotControl = { openDetail("control") }
            )
            else -> LogsHost(session = session, settings = settingsViewModel)
        }
        return
    }

    val active = session.activeProfile
    val password = session.passwordFor(active)
    val dashboard: DashboardViewModel = hiltViewModel()
    val botVm: id.anargya.veacontrol.ui.BotViewModel = hiltViewModel()

    when (route) {
        "home" -> {
            LaunchedEffect(active?.id, password) {
                if (active != null && password != null) dashboard.load(active, password)
            }
            DashboardScreen(
                profileName = active?.displayName,
                sshState = dashboard.sshState,
                metrics = dashboard.metrics,
                loading = dashboard.loading,
                error = dashboard.error,
                onRefresh = { active?.let { p -> password?.let { dashboard.load(p, it) } } },
                onOpenServers = { openDetail("servers") },
                actionBusy = dashboard.actionBusy,
                actionMessage = dashboard.actionMessage,
                botRunning = dashboard.botRunning,
                onRestartBot = { active?.let { p -> password?.let { dashboard.botAction(p, it, restart = true) } } },
                onStopBot = { active?.let { p -> password?.let { dashboard.botAction(p, it, restart = false) } } },
                onStartBot = { active?.let { dashboard.startBot(it) } }
            )
        }

        "bot" -> {
            LaunchedEffect(active?.id, password) {
                if (active != null && password != null) {
                    dashboard.load(active, password)
                    botVm.load(active)
                }
            }
            BotScreen(
                profileName = active?.displayName,
                info = botVm.info,
                metrics = dashboard.metrics,
                loading = dashboard.loading,
                botRunning = dashboard.botRunning,
                actionBusy = dashboard.actionBusy,
                actionMessage = dashboard.actionMessage,
                onRefresh = { active?.let { p -> password?.let { dashboard.load(p, it) } } },
                onStart = { active?.let { dashboard.startBot(it) } },
                onRestart = { active?.let { p -> password?.let { dashboard.botAction(p, it, restart = true) } } },
                onStop = { active?.let { p -> password?.let { dashboard.botAction(p, it, restart = false) } } },
                onOpenControl = { openDetail("control") },
                onOpenConsole = { navigateTab("console") },
                onOpenLogs = { navigateTab("logs") },
                onOpenTools = { navigateTab("tools") }
            )
        }

        "console" -> ConsoleHost(session = session, settings = settingsViewModel, modifier = Modifier.fillMaxSize())

        "logs" -> LogsHost(session = session, settings = settingsViewModel)

        "tools" -> RemoteHost(session = session, modifier = Modifier.fillMaxSize())

        "settings" -> SettingsScreen(settingsViewModel = settingsViewModel, session = session)
    }
}
