package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.management.ActionOutcome
import id.anargya.veacontrol.core.management.CommandValidator
import id.anargya.veacontrol.core.management.ServerStatus
import id.anargya.veacontrol.core.management.StatusCheck
import id.anargya.veacontrol.core.management.StatusValue
import id.anargya.veacontrol.data.RemoteAction
import id.anargya.veacontrol.data.ServerProfile

@Composable
fun ManagementScreen(
    profile: ServerProfile?,
    status: ServerStatus?,
    loading: Boolean,
    statusError: String?,
    runningActionId: String?,
    outcome: Pair<RemoteAction, ActionOutcome>?,
    onRefresh: () -> Unit,
    onRun: (RemoteAction) -> Unit,
    onDismissOutcome: () -> Unit
) {
    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Management", style = MaterialTheme.typography.headlineSmall)
            Text("Select a server profile first.")
        }
        return
    }
    var pending by remember { mutableStateOf<RemoteAction?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(profile.displayName, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRefresh, enabled = !loading) { Text(if (loading) "Refreshing…" else "Refresh status") }
        }
        if (statusError != null) {
            Text(statusError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        status?.let {
            StatusRow("SSH", it.ssh)
            StatusRow("Console", it.console)
            StatusRow("tmux", it.tmux)
            StatusRow("Bot process", it.process)
            StatusRow("WhatsApp", it.whatsApp)
        }
        if (profile.actions.isEmpty()) {
            Text(
                "No management actions are configured for this profile. Add them in the profile editor.",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Text("Actions", style = MaterialTheme.typography.titleSmall)
            profile.actions.forEach { action ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(action.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            action.argv,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Row {
                            OutlinedButton(
                                onClick = {
                                    val needsConfirm = action.requiresConfirmation ||
                                        CommandValidator.isDestructive(action.argv)
                                    if (needsConfirm) pending = action else onRun(action)
                                },
                                enabled = runningActionId == null
                            ) {
                                Text(if (runningActionId == action.id) "Running…" else "Run")
                            }
                        }
                    }
                }
            }
        }
    }

    pending?.let { action ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Confirm: ${action.label}") },
            text = {
                Text("This runs:\n${action.argv}\n\nThis can stop or restart the bot. Continue?")
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    onRun(action)
                }) { Text("Run") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }

    outcome?.let { (action, result) ->
        AlertDialog(
            onDismissRequest = onDismissOutcome,
            title = { Text("${action.label}: ${if (result.success) "done" else "failed"}") },
            text = {
                Text(
                    buildString {
                        append("exit=")
                        append(result.exitCode ?: "?")
                        if (result.error != null) {
                            append("\n")
                            append(result.error)
                        }
                        if (result.output.isNotBlank()) {
                            append("\n")
                            append(result.output.take(2000))
                        }
                    },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = onDismissOutcome) { Text("OK") } }
        )
    }
}

@Composable
private fun StatusRow(label: String, check: StatusCheck) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            when (check.value) {
                StatusValue.OK -> "OK"
                StatusValue.DOWN -> "DOWN"
                StatusValue.UNKNOWN -> "?"
            } + " — " + check.detail,
            color = when (check.value) {
                StatusValue.OK -> MaterialTheme.colorScheme.primary
                StatusValue.DOWN -> MaterialTheme.colorScheme.error
                StatusValue.UNKNOWN -> Color.Unspecified
            },
            style = MaterialTheme.typography.bodySmall
        )
    }
}
