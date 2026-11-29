package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.BotStatusCard
import id.anargya.veacontrol.core.designsystem.ConfirmSheet
import id.anargya.veacontrol.core.designsystem.VeaPanel
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.MetricTile
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.core.designsystem.color
import id.anargya.veacontrol.core.system.SystemMetrics

/**
 * Bot tab: a stat-focused hero layout (distinct from the dashboard) plus entry points to
 * Bot control, Console and other tools. Destructive actions use [ConfirmSheet].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotScreen(
    profileName: String?,
    info: id.anargya.veacontrol.core.bot.BotInfo?,
    metrics: SystemMetrics?,
    loading: Boolean,
    botRunning: Boolean?,
    actionBusy: Boolean,
    actionMessage: String?,
    onRefresh: () -> Unit,
    onStart: () -> Unit,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onOpenControl: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenTools: () -> Unit
) {
    var confirm by remember { mutableStateOf<String?>(null) }
    val tokens = LocalVeaTokens.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero status card (shared, same as Beranda/Log/Alat).
        val subtitle = buildString {
            append(profileName ?: "Belum ada server")
            val up = metrics?.uptimeSeconds
            if (up != null) append(" · uptime ${up / 3600}j ${(up % 3600) / 60}m")
        }
        BotStatusCard(
            title = when (botRunning) {
                true -> "Bot Berjalan"
                false -> "Bot Berhenti"
                null -> "Status tidak diketahui"
            },
            running = botRunning,
            subtitle = subtitle
        ) {
            if (botRunning == false) {
                Button(onClick = onStart, enabled = !actionBusy) { Text(if (actionBusy) "Memproses…" else "Start") }
            } else {
                OutlinedButton(onClick = { confirm = "stop" }, enabled = !actionBusy && botRunning == true) { Text("Stop") }
            }
            OutlinedButton(onClick = { confirm = "restart" }, enabled = !actionBusy && botRunning != false) { Text("Restart") }
            OutlinedButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "…" else "Refresh") }
            actionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VeaTone.Ok.color()) }
        }

        SectionHeader("Statistik bot")
        VeaPanel {
            if (info == null || !info.reachable) {
                Text(
                    info?.error?.let { "Tidak bisa membaca stat bot: $it" }
                        ?: "Menghubungkan ke bot…",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BotStat("Command dijalankan", info.totalCommands?.let { fmt(it) }, Modifier.weight(1f))
                    BotStat("Grup terdaftar", info.registeredGroups?.toString() ?: "—", Modifier.weight(1f))
                    BotStat("Owner", info.owners?.toString() ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BotStat("Versi", info.botVersion ?: "—", Modifier.weight(1f))
                    BotStat("Plugin", info.plugins?.toString() ?: "—", Modifier.weight(1f))
                    BotStat("Total grup", info.groups?.toString() ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BotStat("Ping", info.pingMs?.let { "$it ms" } ?: "—", Modifier.weight(1f))
                    BotStat("RAM", info.memoryBytes?.let { "${it / (1024 * 1024)} MB" } ?: "—", Modifier.weight(1f))
                    BotStat("Event log", info.eventLogCount?.let { fmt(it) } ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                BotStat("Dev", info.developer ?: "—", Modifier.fillMaxWidth())
            }
        }

        SectionHeader("Menu bot")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenControl) { Text("Bot Control") }
            OutlinedButton(onClick = onOpenConsole) { Text("Console") }
            OutlinedButton(onClick = onOpenLogs) { Text("Log") }
            OutlinedButton(onClick = onOpenTools) { Text("Remote") }
        }

        if (botRunning == null) {
            Text(
                "Bot belum terdeteksi. Atur start command & tmux session di Server setting.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
        }
    }

    confirm?.let { action ->
        ConfirmSheet(
            title = if (action == "restart") "Restart bot?" else "Stop bot?",
            impact = if (action == "restart") "Bot akan di-restart lewat control socket."
            else "Proses bot akan dimatikan. Nyalakan lagi dengan tombol Start.",
            confirmLabel = if (action == "restart") "Restart" else "Stop",
            typedConfirmation = if (action == "stop") "STOP" else null,
            onConfirm = { confirm = null; if (action == "restart") onRestart() else onStop() },
            onDismiss = { confirm = null }
        )
    }
}

@Composable
private fun BotStat(label: String, value: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalVeaTokens.current.textSecondary, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(
            value ?: "—",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun fmt(n: Int): String =
    if (n >= 1000) "%,d".format(n) else n.toString()
