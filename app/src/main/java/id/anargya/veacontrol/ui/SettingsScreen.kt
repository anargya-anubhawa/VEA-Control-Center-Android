package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.VeaDivider
import id.anargya.veacontrol.core.designsystem.VeaPanel
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.core.designsystem.VeaTone

@Composable
fun SettingsScreen(settingsViewModel: AppSettingsViewModel, session: ServerSessionViewModel) {
    val settings by settingsViewModel.settings.collectAsState()
    val tokens = LocalVeaTokens.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader("Appearance")
        VeaPanel {
            ToggleRow("Dark theme", "Graphite surface, emerald accent", settings.darkTheme) {
                settingsViewModel.setDarkTheme(it)
            }
            VeaDivider()
            ToggleRow("Monospace terminal", "JetBrains Mono for console and logs", settings.monoFontEnabled) {
                settingsViewModel.setMonoFont(it)
            }
            VeaDivider()
            Column {
                Text("Terminal font size", style = MaterialTheme.typography.bodyMedium)
                Text("${settings.terminalFontSize.toInt()} sp", color = tokens.textSecondary, style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.terminalFontSize,
                    onValueChange = { settingsViewModel.setTerminalFontSize(it) },
                    valueRange = 9f..20f,
                    steps = 10
                )
            }
        }

        SectionHeader("Console & logs")
        VeaPanel {
            ToggleRow("Auto scroll", "Follow new output automatically", settings.autoScroll) {
                settingsViewModel.setAutoScroll(it)
            }
            VeaDivider()
            StepperRow("Log refresh interval", "${settings.logPollingSeconds}s", min = 2, max = 30, value = settings.logPollingSeconds) {
                settingsViewModel.setLogPollingSeconds(it)
            }
            VeaDivider()
            StepperRow("Connection timeout", "${settings.connectTimeoutSeconds}s", min = 5, max = 60, value = settings.connectTimeoutSeconds, step = 5) {
                settingsViewModel.setConnectTimeoutSeconds(it)
            }
        }

        SectionHeader("Device")
        VeaPanel {
            ToggleRow("Keep screen awake", "Only while the app is open", settings.keepScreenAwake) {
                settingsViewModel.setKeepScreenAwake(it)
            }
        }

        SectionHeader("Default server")
        VeaPanel {
            if (session.profileList.isEmpty()) {
                Text("No servers yet", color = tokens.textSecondary, style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    session.profileList.forEach { profile ->
                        val selected = settings.defaultServerId == profile.id
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(profile.displayName, modifier = Modifier.weight(1f))
                            if (selected) StatusPill("Default", VeaTone.Ok)
                            else androidx.compose.material3.TextButton(onClick = {
                                settingsViewModel.setDefaultServer(profile.id)
                                session.selectServer(profile.id)
                            }) { Text("Set") }
                        }
                    }
                }
            }
        }

        SectionHeader("Security")
        VeaPanel {
            Text("Passwords are encrypted with an Android Keystore key. Host keys are pinned per server; a changed key blocks the connection.", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StepperRow(
    title: String,
    valueText: String,
    min: Int,
    max: Int,
    value: Int,
    step: Int = 1,
    onChange: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.OutlinedButton(onClick = { onChange((value - step).coerceAtLeast(min)) }) { Text("−") }
        Text(valueText, modifier = Modifier.padding(horizontal = 10.dp))
        androidx.compose.material3.OutlinedButton(onClick = { onChange((value + step).coerceAtMost(max)) }) { Text("+") }
    }
}
