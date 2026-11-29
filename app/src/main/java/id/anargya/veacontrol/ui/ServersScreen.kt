package id.anargya.veacontrol.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.VeaPanel
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.core.designsystem.color
import kotlinx.coroutines.launch
import id.anargya.veacontrol.data.ServerProfile
import id.anargya.veacontrol.core.ssh.testConnection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServersScreen(
    session: ServerSessionViewModel,
    onOpenConsole: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenManagement: () -> Unit,
    onOpenBotControl: () -> Unit = {}
) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ServerProfile?>(null) }
    var pendingDelete by remember { mutableStateOf<ServerProfile?>(null) }
    var fingerprintTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var testResult by remember { mutableStateOf<Pair<String, String>?>(null) }
    var discoveryTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var discoveryResult by remember { mutableStateOf<Pair<ServerProfile, List<id.anargya.veacontrol.core.bot.BotCandidate>>?>(null) }
    var discoveryError by remember { mutableStateOf<String?>(null) }
    val ssh = remember { id.anargya.veacontrol.core.ssh.createSshClient() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tokens = LocalVeaTokens.current

    if (showEditor) {
        ServerEditorScreen(
            existing = editing,
            onCancel = { showEditor = false; editing = null },
            onSave = { profile, password ->
                val saved = session.saveProfile(profile)
                if (saved && password != null) {
                    session.storeCredential(profile.credentialRef!!, password)
                    session.saveProfile(profile)
                }
                if (saved) { showEditor = false; editing = null }
            }
        )
        return
    }

    if (session.profileList.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No servers yet", style = MaterialTheme.typography.titleLarge)
            Text(
                "Add a server profile to get started.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
            Button(onClick = { editing = null; showEditor = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Add server")
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(onClick = { editing = null; showEditor = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Add server")
            }
        }
        testResult?.let { (id, message) ->
            item {
                VeaPanel {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message.startsWith("SSH connected")) VeaTone.Ok.color() else VeaTone.Error.color()
                    )
                }
            }
        }
        item { SectionHeader("Saved servers") }
        items(session.profileList, key = { it.id }) { profile ->
            val selected = profile.id == session.activeProfileId
            VeaPanel(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { session.selectServer(profile.id) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            profile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${profile.username}@${profile.host}:${profile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                    if (selected) StatusPill("Active", VeaTone.Ok)
                    IconButton(onClick = { pendingDelete = profile }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = tokens.textSecondary)
                    }
                }
                if (profile.hostKeyFingerprint == null) {
                    Text(
                        "Host key not pinned — connect once to confirm",
                        style = MaterialTheme.typography.labelSmall,
                        color = VeaTone.Warn.color()
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { editing = profile; showEditor = true }) { Text("Edit") }
                    OutlinedButton(onClick = {
                        session.selectServer(profile.id)
                        val password = session.passwordFor(profile)
                        if (password == null) {
                            testResult = profile.id to "Save a password first (Edit → Encrypt and remember)."
                        } else {
                            scope.launch {
                                testResult = profile.id to "Testing…"
                                val result = ssh.testConnection(profile, password)
                                testResult = profile.id to result.message
                                if (!result.success && result.fingerprint != null && profile.hostKeyFingerprint == null) {
                                    fingerprintTarget = profile.copy(hostKeyFingerprint = result.fingerprint)
                                }
                            }
                        }
                    }) { Text("Test SSH") }
                    OutlinedButton(onClick = {
                        session.selectServer(profile.id)
                        fingerprintTarget = profile
                    }) { Text(if (profile.hostKeyFingerprint == null) "Pin key" else "Review pin") }
                    OutlinedButton(onClick = {
                        session.selectServer(profile.id)
                        onOpenConsole()
                    }) { Text("Open console") }
                    OutlinedButton(onClick = {
                        session.selectServer(profile.id)
                        val password = session.passwordFor(profile)
                        if (password == null) {
                            testResult = profile.id to "Save a password first to detect the bot."
                        } else {
                            discoveryError = null
                            discoveryResult = null
                            discoveryTarget = profile
                            scope.launch {
                                val conn = ssh.open(profile, password)
                                try {
                                    conn.connect()
                                    val candidates = id.anargya.veacontrol.core.bot.BotDiscovery.discover(conn)
                                    discoveryResult = profile to candidates
                                } catch (e: Exception) {
                                    discoveryError = e.message ?: "Detection failed."
                                } finally {
                                    runCatching { conn.disconnect() }
                                }
                            }
                        }
                    }) { Text("Detect bot") }
                }
            }
        }
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${profile.displayName}?") },
            text = { Text("The profile and its saved credential will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { session.deleteProfile(profile); pendingDelete = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    fingerprintTarget?.let { profile ->
        FingerprintDialog(
            profile = profile,
            onDismiss = { fingerprintTarget = null },
            onPin = { value ->
                session.setFingerprint(profile, value)
                fingerprintTarget = null
            }
        )
    }

    if (discoveryTarget != null) {
        DiscoverySheet(
            loading = discoveryResult == null && discoveryError == null,
            error = discoveryError,
            candidates = discoveryResult?.second.orEmpty(),
            onPick = { path ->
                val base = discoveryTarget
                if (base != null) {
                    val updated = base.copy(console = base.console.copy(socketPath = path))
                    session.saveProfile(updated)
                    testResult = base.id to "Socket path diset ke $path"
                }
                discoveryTarget = null
                discoveryResult = null
                discoveryError = null
            },
            onDismiss = {
                discoveryTarget = null
                discoveryResult = null
                discoveryError = null
            }
        )
    }
}

@Composable
private fun DiscoverySheet(
    loading: Boolean,
    error: String?,
    candidates: List<id.anargya.veacontrol.core.bot.BotCandidate>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Deteksi bot") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when {
                    loading -> Text("Memindai server…", style = MaterialTheme.typography.bodySmall)
                    error != null -> Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    candidates.isEmpty() -> Text(
                        "Tidak ada kandidat socket ditemukan. Atur jalur socket manual di editor.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Pilih endpoint bot:", style = MaterialTheme.typography.bodySmall)
                        candidates.forEach { candidate ->
                            OutlinedButton(
                                onClick = { onPick(candidate.socketPath) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(candidate.socketPath, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        candidate.evidences.joinToString(" · ") + "  (skor ${candidate.score})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun FingerprintDialog(
    profile: ServerProfile,
    onDismiss: () -> Unit,
    onPin: (String) -> Unit
) {
    var value by remember(profile.id) { mutableStateOf(profile.hostKeyFingerprint ?: "") }
    val valid = value.matches(Regex("SHA256:[A-Za-z0-9+/]{43}"))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm host fingerprint") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Compare this SHA256 value with the server (ssh-keygen -lf) before pinning. A wrong value blocks the connection.",
                    style = MaterialTheme.typography.bodySmall
                )
                androidx.compose.material3.OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    label = { Text("SHA256 fingerprint") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (valid) onPin(value) }, enabled = valid) { Text("Pin") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
