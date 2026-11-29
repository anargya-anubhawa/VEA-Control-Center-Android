package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.BotStatusCard
import id.anargya.veacontrol.core.designsystem.ConfirmSheet
import id.anargya.veacontrol.core.designsystem.VeaDivider
import id.anargya.veacontrol.core.designsystem.VeaPanel
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.color
import id.anargya.veacontrol.core.designsystem.KeyValueRow
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.MetricTile
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.core.ssh.SshState
import id.anargya.veacontrol.core.system.SystemMetrics

@Composable
fun DashboardScreen(
    profileName: String?,
    sshState: SshState,
    metrics: SystemMetrics?,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onOpenServers: () -> Unit,
    actionBusy: Boolean = false,
    actionMessage: String? = null,
    botRunning: Boolean? = null,
    onRestartBot: () -> Unit = {},
    onStopBot: () -> Unit = {},
    onStartBot: () -> Unit = {}
) {
    var confirmAction by remember { mutableStateOf<String?>(null) }
    if (profileName == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No server selected", style = MaterialTheme.typography.titleLarge)
            Text(
                "Add a server profile to see live status.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalVeaTokens.current.textSecondary
            )
            Button(onClick = onOpenServers) { Text("Go to Servers") }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BotStatusCard(
            title = profileName,
            running = when {
                sshState is SshState.Connected -> true
                sshState is SshState.Failed -> false
                else -> null
            },
            subtitle = sshStateLabel(sshState)
        ) {
            Button(onClick = onRefresh, enabled = !loading) { Text(if (loading) "Reading…" else "Refresh") }
            OutlinedButton(onClick = onOpenServers) { Text("Switch server") }
            StatusPill(if (sshState is SshState.Connected) "Online" else "Offline", sshStateTone(sshState))
        }

        // Bot start/stop/restart lives in the Bot tab; dashboard is status-only.

        if (error != null) {
            VeaPanel {
                Text("Could not read metrics", style = MaterialTheme.typography.titleSmall, color = VeaTone.Error.color())
                Text(error, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
            }
        }

        SectionHeader("Resources")
        VeaPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MetricTile(
                    label = "CPU",
                    value = metrics?.cpuPercent?.let { "%.0f%%".format(it) },
                    fraction = metrics?.cpuPercent?.div(100f),
                    tone = toneFor(metrics?.cpuPercent),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Memory",
                    value = metrics?.memUsedPercent?.let { "%.0f%%".format(it) },
                    fraction = metrics?.memUsedPercent?.div(100f),
                    tone = toneFor(metrics?.memUsedPercent),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Disk",
                    value = metrics?.diskUsedPercent?.let { "%.0f%%".format(it) },
                    fraction = metrics?.diskUsedPercent?.div(100f),
                    tone = toneFor(metrics?.diskUsedPercent),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            VeaDivider()
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                KeyValueRowCompact("RAM used", formatKb(metrics?.memTotalKb?.minus(metrics.memAvailableKb ?: 0)), Modifier.weight(1f))
                KeyValueRowCompact("Disk used", formatKb(metrics?.diskUsedKb), Modifier.weight(1f))
                KeyValueRowCompact("Load", metrics?.loadAverage?.let { "%.2f".format(it) } ?: "—", Modifier.weight(1f))
            }
        }

        SectionHeader("System")
        VeaPanel {
            KeyValueRow("Hostname", metrics?.hostname ?: "Unavailable")
            VeaDivider()
            KeyValueRow("OS", metrics?.osPretty ?: "Unavailable")
            VeaDivider()
            KeyValueRow("Kernel", metrics?.kernel ?: "Unavailable")
            VeaDivider()
            KeyValueRow("Uptime", formatUptime(metrics?.uptimeSeconds))
            VeaDivider()
            KeyValueRow("Cores", metrics?.cores?.toString() ?: "Unavailable")
            if (metrics?.ipAddresses?.isNotEmpty() == true) {
                VeaDivider()
                KeyValueRow("IP", metrics.ipAddresses.joinToString(", "))
            }
        }
    }

    confirmAction?.let { action ->
        ConfirmSheet(
            title = if (action == "restart") "Restart bot?" else "Stop bot?",
            impact = if (action == "restart")
                "Bot akan di-restart lewat control socket. Koneksi console bisa terputus."
            else "Proses bot akan dimatikan. Kamu harus menyalakannya lagi secara manual.",
            confirmLabel = if (action == "restart") "Restart" else "Stop",
            typedConfirmation = if (action == "stop") "STOP" else null,
            onConfirm = {
                confirmAction = null
                if (action == "restart") onRestartBot() else onStopBot()
            },
            onDismiss = { confirmAction = null }
        )
    }
}

@Composable
private fun KeyValueRowCompact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalVeaTokens.current.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

private fun sshStateLabel(state: SshState): String = when (state) {
    SshState.Connected -> "SSH connected"
    SshState.Connecting -> "Connecting…"
    SshState.Authenticating -> "Authenticating…"
    SshState.HostKeyConfirmationRequired -> "Host key not confirmed"
    SshState.Disconnected -> "Not connected"
    is SshState.Failed -> state.reason
}

private fun sshStateTone(state: SshState): VeaTone = when (state) {
    SshState.Connected -> VeaTone.Ok
    SshState.Connecting, SshState.Authenticating, SshState.HostKeyConfirmationRequired -> VeaTone.Warn
    SshState.Disconnected, is SshState.Failed -> VeaTone.Warn
}

private fun toneFor(percent: Float?): VeaTone = when {
    percent == null -> VeaTone.Neutral
    percent >= 90f -> VeaTone.Error
    percent >= 75f -> VeaTone.Warn
    else -> VeaTone.Ok
}

internal fun formatKb(kb: Long?): String {
    if (kb == null || kb <= 0) return "—"
    val mb = kb / 1024.0
    return if (mb >= 1024) "%.1f GB".format(mb / 1024) else "%.0f MB".format(mb)
}

internal fun formatUptime(seconds: Long?): String {
    if (seconds == null) return "Unavailable"
    val d = seconds / 86_400
    val h = (seconds % 86_400) / 3_600
    val m = (seconds % 3_600) / 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}
