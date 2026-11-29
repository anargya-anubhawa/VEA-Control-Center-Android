package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens

/** Logs detail: sources, filtering, level colours; polling stops when this leaves composition. */
@Composable
fun LogsHost(session: ServerSessionViewModel, settings: AppSettingsViewModel? = null) {
    val vm: LogsViewModel = hiltViewModel()
    val profile = session.activeProfile
    val password = session.passwordFor(profile)
    val prefs = settings?.settings?.collectAsState()?.value

    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("No server selected", style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    if (password == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Logs need a saved password.", style = MaterialTheme.typography.titleLarge)
            Text("Edit the profile and enable “Encrypt and remember password”.", color = LocalVeaTokens.current.textSecondary)
        }
        return
    }

    LaunchedEffect(profile.id) {
        vm.start(
            profile,
            password,
            pollSeconds = prefs?.logPollingSeconds ?: profile.logs.pollingIntervalSeconds,
            autoScrollDefault = prefs?.autoScroll ?: true
        )
    }

    LogsScreen(
        profileName = profile.displayName,
        lines = vm.lines,
        source = vm.source,
        paused = vm.paused,
        autoScroll = vm.autoScroll,
        query = vm.query,
        levelFilter = vm.levelFilter,
        status = vm.status,
        customCommand = vm.customCommand,
        logFilePath = vm.logFilePath,
        monoFont = prefs?.monoFontEnabled ?: true,
        fontSize = prefs?.terminalFontSize ?: 12f,
        onSourceChange = vm::updateSource,
        onQueryChange = vm::updateQuery,
        onLevelFilter = vm::updateLevelFilter,
        onTogglePause = vm::togglePause,
        onToggleAutoScroll = vm::toggleAutoScroll,
        onRefresh = vm::refreshNow,
        onClear = vm::clear,
        onCustomCommand = vm::updateCustomCommand,
        onLogFilePath = vm::updateLogFilePath
    )
}

/** Bot control detail: groups, owners, access, settings, schedule, stats. */
@Composable
fun BotControlHost(session: ServerSessionViewModel) {
    val vm: BotControlViewModel = hiltViewModel()
    val profile = session.activeProfile
    val password = session.passwordFor(profile)

    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("No server selected", style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    if (password == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Bot control needs a saved password.", style = MaterialTheme.typography.titleLarge)
            Text("Edit the profile and enable “Encrypt and remember password”.", color = LocalVeaTokens.current.textSecondary)
        }
        return
    }

    LaunchedEffect(profile.id) { vm.start(profile, password) }
    BotControlScreen(vm)
}

/** Management detail reusing the Phase 6 adapter through the shared session. */
@Composable
fun ManagementHost(session: ServerSessionViewModel) {
    val vm: ManagementViewModel = hiltViewModel()
    val profile = session.activeProfile
    val password = session.passwordFor(profile)

    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("No server selected", style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    if (password == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Management needs a saved password.", style = MaterialTheme.typography.titleLarge)
            Text("Edit the profile and enable “Encrypt and remember password”.", color = LocalVeaTokens.current.textSecondary)
        }
        return
    }

    LaunchedEffect(profile.id) { vm.start(profile, password) }

    ManagementScreen(
        profile = profile,
        status = vm.status,
        loading = vm.loading,
        statusError = vm.statusError,
        runningActionId = vm.runningActionId,
        outcome = vm.lastOutcome,
        onRefresh = vm::refresh,
        onRun = vm::run,
        onDismissOutcome = vm::dismissOutcome
    )
}
