package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.VeaDivider
import id.anargya.veacontrol.core.designsystem.VeaPanel
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.KeyValueRow
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.core.designsystem.color

/** Control areas, grouped so a user can find one without swiping through 16 chips. */
private data class ControlSection(val title: String, val tabs: List<String>)

private val CONTROL_SECTIONS = listOf(
    ControlSection("Grup", listOf("Groups", "Security", "Registry")),
    ControlSection("Konten", listOf("Notes", "Filters", "Blacklist", "Schedule")),
    ControlSection("Akses", listOf("Owners", "Access", "Banned", "Federation")),
    ControlSection("Bot", listOf("Settings", "Env", "Stats", "Plugins", "Log"))
)

private val CONTROL_TABS = CONTROL_SECTIONS.flatMap { it.tabs }

@Composable
fun BotControlScreen(vm: BotControlViewModel) {
    var tab by rememberSaveable { mutableStateOf(CONTROL_TABS.first()) }
    val tokens = LocalVeaTokens.current

    // Load only the active tab's data (first visit or when it becomes active again).
    LaunchedEffect(tab, vm.connected) {
        if (vm.connected) vm.refreshFor(tab)
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(if (vm.connected) "Connected" else "Disconnected", if (vm.connected) VeaTone.Ok else VeaTone.Error)
            Spacer(Modifier.weight(1f))
            if (!vm.connected) {
                Button(onClick = vm::reconnect, enabled = !vm.loading) { Text(if (vm.loading) "…" else "Reconnect") }
            } else {
                OutlinedButton(onClick = { vm.refreshFor(tab) }, enabled = vm.connected && !vm.loading) {
                    Text(if (vm.loading) "…" else "Refresh")
                }
            }
        }
        vm.error?.let { Text(it, color = VeaTone.Error.color(), style = MaterialTheme.typography.bodySmall) }
        vm.actionMessage?.let { message ->
            Text(
                message,
                color = if (message.startsWith("Gagal")) VeaTone.Error.color() else VeaTone.Ok.color(),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // One horizontally scrolling line per section: pick "Grup", "Konten", "Akses" or
        // "Bot" first, then the specific area — far fewer back-and-forth swipes.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(CONTROL_SECTIONS.size) { index ->
                val section = CONTROL_SECTIONS[index]
                FilterChip(
                    selected = section.tabs.contains(tab),
                    onClick = { tab = section.tabs.first(); vm.onTabSelected(tab) },
                    label = { Text(section.title) }
                )
            }
        }
        val activeSection = CONTROL_SECTIONS.firstOrNull { it.tabs.contains(tab) }
        if (activeSection != null && activeSection.tabs.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(activeSection.tabs) { name ->
                    FilterChip(
                        selected = tab == name,
                        onClick = { tab = name; vm.onTabSelected(tab) },
                        label = { Text(name) }
                    )
                }
            }
        }

        when (tab) {
            "Groups" -> GroupsTab(vm)
            "Security" -> SecurityTab(vm)
            "Registry" -> RegistryTab(vm)
            "Notes" -> NotesTab(vm)
            "Filters" -> FiltersTab(vm)
            "Blacklist" -> BlacklistTab(vm)
            "Owners" -> OwnersTab(vm)
            "Access" -> AccessTab(vm)
            "Banned" -> BannedTab(vm)
            "Federation" -> FederationTab(vm)
            "Settings" -> SettingsTab(vm, tokens.textSecondary)
            "Env" -> EnvTab(vm)
            "Schedule" -> ScheduleTab(vm)
            "Stats" -> StatsTab(vm)
            "Plugins" -> PluginsTab(vm)
            "Log" -> EventLogTab(vm)
        }
    }
}

/** Picks the active group (or global) for scope-based tabs (notes/filters/blacklist). */
@Composable
private fun ScopePicker(vm: BotControlViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val label = vm.scopeJid?.let { jid -> vm.groups.firstOrNull { it.jid == jid }?.name ?: jid } ?: "Global"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Scope:", style = MaterialTheme.typography.labelMedium, color = LocalVeaTokens.current.textSecondary)
        OutlinedButton(onClick = { expanded = true }) { Text(label) }
    }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("Pilih scope") },
            text = {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { vm.selectScope(null); expanded = false }) { Text("Global") }
                    vm.groups.forEach { g ->
                        TextButton(onClick = { vm.selectScope(g.jid); expanded = false }) {
                            Text("${g.name}${g.alias?.let { "  @$it" } ?: ""}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Tutup") } }
        )
    }
}

@Composable
private fun SecurityTab(vm: BotControlViewModel) {
    var selected by remember { mutableStateOf<GroupSummary?>(vm.groups.firstOrNull()) }
    var flags by remember { mutableStateOf<GroupFlags?>(null) }
    LaunchedEffect(selected, vm.groups) {
        val g = selected ?: vm.groups.firstOrNull()
        if (g != null) vm.loadGroupFlags(g.jid) { flags = it }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var expanded by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { expanded = true }) { Text("Grup: ${selected?.name ?: "—"}") }
        if (expanded) {
            AlertDialog(
                onDismissRequest = { expanded = false },
                title = { Text("Pilih grup") },
                text = {
                    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        vm.groups.forEach { g ->
                            TextButton(onClick = { selected = g; expanded = false }) { Text(g.name) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { expanded = false }) { Text("Tutup") } }
            )
        }
        flags?.let { f ->
            VeaPanel {
                FlagRow("Anti link", f.antilink) { vm.setGroupFlag(f.jid, "antilink", it); flags = f.copy(antilink = it) }
                VeaDivider(); FlagRow("Anti virtex", f.antivirtex) { vm.setGroupFlag(f.jid, "antivirtex", it); flags = f.copy(antivirtex = it) }
                VeaDivider(); FlagRow("Anti NSFW", f.antinsfw) { vm.setGroupFlag(f.jid, "antinsfw", it); flags = f.copy(antinsfw = it) }
                VeaDivider(); FlagRow("Anti bot", f.antibot) { vm.setGroupFlag(f.jid, "antibot", it); flags = f.copy(antibot = it) }
                VeaDivider(); FlagRow("Allow admin commands", f.allowAdminCommands) { vm.setGroupFlag(f.jid, "allowAdminCommands", it); flags = f.copy(allowAdminCommands = it) }
                VeaDivider(); FlagRow("Terdaftar", f.registered) { vm.setGroupFlag(f.jid, "registered", it); flags = f.copy(registered = it) }
            }
        }
    }
}

@Composable
private fun FlagRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Confirmation gate for destructive actions. */
@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Lanjutkan",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = VeaTone.Error.color())
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun RegistryTab(vm: BotControlViewModel) {
    var jid by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var confirmReg by remember { mutableStateOf<RegistrationEntry?>(null) }
    var manage by remember { mutableStateOf<RegistrationEntry?>(null) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VeaPanel {
            OutlinedTextField(
                jid, { jid = it },
                label = { Text("JID grup atau link undangan") },
                placeholder = { Text("1203…@g.us / chat.whatsapp.com/…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        vm.resolveJidOrLink(jid) { resolved, resolvedName ->
                            if (resolved != null) {
                                jid = resolved
                                if (name.isBlank() && resolvedName != null) name = resolvedName
                                vm.clearActionMessage()
                            }
                        }
                    },
                    enabled = jid.isNotBlank()
                ) { Text("Cek link → JID") }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(name, { name = it }, label = { Text("Nama grup (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Button(onClick = { if (jid.isNotBlank()) vm.registerGroup(jid.trim(), name.trim()) }, modifier = Modifier.fillMaxWidth(), enabled = jid.isNotBlank()) {
                Text("Register grup")
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.registrations, key = { it.jid }) { reg ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(reg.name.ifBlank { reg.jid }, style = MaterialTheme.typography.titleSmall)
                            Text(reg.jid + (reg.alias?.let { "  @$it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
                        }
                        StatusPill(reg.status, if (reg.activated) VeaTone.Ok else VeaTone.Neutral)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Peran: ${reg.role.label}", style = MaterialTheme.typography.labelSmall, color = VeaTone.Ok.color())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { manage = reg },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("Manage", style = MaterialTheme.typography.labelLarge) }
                        OutlinedButton(
                            onClick = { confirmReg = reg },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("Unregister", style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
            if (vm.registrations.isEmpty()) item { Text("Belum ada grup terdaftar.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
    confirmReg?.let { reg ->
        ConfirmDialog(
            title = "Unregister grup?",
            message = "${reg.name.ifBlank { reg.jid }} akan dilepas dari registrasi. Data grup lain tidak terpengaruh.",
            confirmLabel = "Unregister",
            onConfirm = { vm.unregisterGroup(reg.jid) },
            onDismiss = { confirmReg = null }
        )
    }
    manage?.let { reg ->
        GroupRoleDialog(vm, reg) { manage = null }
    }
}

/** Lets a registered group act as a management (control) or log panel group. */
@Composable
private fun GroupRoleDialog(vm: BotControlViewModel, reg: RegistrationEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(reg.name.ifBlank { reg.jid }) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Peran grup menentukan fungsi di bot: grup manajemen bisa mengontrol grup lain, " +
                        "grup log menerima laporan moderasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalVeaTokens.current.textSecondary
                )
                GroupRole.entries.forEach { role ->
                    FilterChip(
                        selected = reg.role == role,
                        onClick = { vm.setGroupRole(reg.jid, role) { onDismiss() } },
                        label = { Text(role.label) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun NotesTab(vm: BotControlViewModel) {
    var name by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScopePicker(vm)
        VeaPanel {
            OutlinedTextField(name, { name = it }, label = { Text("Nama note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(content, { content = it }, label = { Text("Isi") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { if (name.isNotBlank()) { vm.addNote(name, content); name = ""; content = "" } }, modifier = Modifier.fillMaxWidth()) { Text("Simpan note") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.notes, key = { it.name }) { note ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("#${note.name}", style = MaterialTheme.typography.titleSmall)
                            Text(note.content, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary, maxLines = 3)
                        }
                        OutlinedButton(onClick = { name = note.name; content = note.content }) { Text("Edit") }
                        OutlinedButton(onClick = { vm.deleteNote(note.name) }) { Text("Hapus") }
                    }
                }
            }
            if (vm.notes.isEmpty()) item { Text("Belum ada note.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
}

@Composable
private fun FiltersTab(vm: BotControlViewModel) {
    var trigger by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScopePicker(vm)
        VeaPanel {
            OutlinedTextField(trigger, { trigger = it }, label = { Text("Trigger") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(content, { content = it }, label = { Text("Balasan") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { if (trigger.isNotBlank()) { vm.addFilter(trigger, content); trigger = ""; content = "" } }, modifier = Modifier.fillMaxWidth()) { Text("Simpan filter") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.filters, key = { it.trigger }) { f ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.trigger, style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace)
                            Text(f.content, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary, maxLines = 2)
                        }
                        OutlinedButton(onClick = { trigger = f.trigger; content = f.content }) { Text("Edit") }
                        OutlinedButton(onClick = { vm.deleteFilter(f.trigger) }) { Text("Hapus") }
                    }
                }
            }
            if (vm.filters.isEmpty()) item { Text("Belum ada filter.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
}

@Composable
private fun BlacklistTab(vm: BotControlViewModel) {
    var entry by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScopePicker(vm)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(entry, { entry = it }, label = { Text("Kata terlarang / re:regex") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { if (entry.isNotBlank()) { vm.addBlacklist(entry); entry = "" } }) { Text("Tambah") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.blacklist, key = { it }) { word ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(word, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                        OutlinedButton(onClick = { vm.removeBlacklist(word) }) { Text("Hapus") }
                    }
                }
            }
            if (vm.blacklist.isEmpty()) item { Text("Blacklist kosong.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
}

@Composable
private fun BannedTab(vm: BotControlViewModel) {
    var number by remember { mutableStateOf("") }
    var confirmBan by remember { mutableStateOf<String?>(null) }
    var confirmUnban by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(number, { number = it }, label = { Text("Nomor (62…)") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { if (number.isNotBlank()) confirmBan = number }, enabled = number.isNotBlank()) { Text("Ban") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.banned, key = { it }) { n ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                        OutlinedButton(onClick = { confirmUnban = n }) { Text("Unban") }
                    }
                }
            }
            if (vm.banned.isEmpty()) item { Text("Tidak ada user dibanned.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
    confirmBan?.let { n ->
        ConfirmDialog("Ban user?", "$n tidak akan bisa memakai bot sampai di-unban.",
            confirmLabel = "Ban", onConfirm = { vm.addBanned(n); number = "" }, onDismiss = { confirmBan = null })
    }
    confirmUnban?.let { n ->
        ConfirmDialog("Unban user?", "$n akan diizinkan lagi memakai bot.",
            confirmLabel = "Unban", onConfirm = { vm.removeBanned(n) }, onDismiss = { confirmUnban = null })
    }
}

@Composable
private fun FederationTab(vm: BotControlViewModel) {
    var fname by remember { mutableStateOf("") }
    var fedId by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VeaPanel {
            OutlinedTextField(fname, { fname = it }, label = { Text("Nama federasi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { if (fname.isNotBlank()) { vm.createFederation(fname, null); fname = "" } }, modifier = Modifier.fillMaxWidth()) { Text("Buat federasi") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.federations, key = { it.id }) { fed ->
                VeaPanel {
                    Text("${fed.name}${fed.alias?.let { "  @$it" } ?: ""}", style = MaterialTheme.typography.titleSmall)
                    Text("id: ${fed.id} · ${fed.groups.size} grup", style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            fedId, { fedId = it },
                            label = { Text("JID grup / link") }, singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            vm.resolveJidOrLink(fedId) { resolved, _ ->
                                if (resolved != null) { vm.joinFederation(fed.id, resolved); fedId = "" }
                            }
                        }, enabled = fedId.isNotBlank()) { Text("Join") }
                    }
                }
            }
            if (vm.federations.isEmpty()) item { Text("Belum ada federasi.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
}

@Composable
private fun PluginsTab(vm: BotControlViewModel) {
    val info = vm.pluginInfo
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = info?.byCategory?.mapValues { (_, cmds) ->
        if (query.isBlank()) cmds else cmds.filter { it.contains(query, ignoreCase = true) }
    }?.filter { (cat, cmds) -> query.isBlank() || cmds.isNotEmpty() || cat.contains(query, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            VeaPanel {
                KeyValueRow("Total plugin", info?.count?.toString() ?: "—")
                KeyValueRow("Konflik", info?.conflicts?.toString() ?: "0")
                KeyValueRow("Load error", info?.loadErrors?.toString() ?: "0")
            }
        }
        item {
            OutlinedTextField(
                query, { query = it },
                label = { Text("Cari command / kategori") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        filtered?.toList()?.forEach { (cat, cmds) ->
            item {
                VeaPanel {
                    Text(cat, style = MaterialTheme.typography.titleSmall, color = VeaTone.Ok.color())
                    Text(cmds.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun EventLogTab(vm: BotControlViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val lines = vm.eventLogs.filter { query.isBlank() || it.contains(query, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            OutlinedTextField(
                query, { query = it },
                label = { Text("Filter event") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(lines) { line ->
            VeaPanel { Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        }
        if (lines.isEmpty()) item { Text("Tidak ada event.", color = LocalVeaTokens.current.textSecondary) }
    }
}

@Composable
private fun GroupsTab(vm: BotControlViewModel) {
    var editing by remember { mutableStateOf<GroupSummary?>(null) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(vm.groups, key = { it.jid }) { group ->
            VeaPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(group.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            buildString {
                                append(group.jid)
                                group.alias?.let { append("  ·  @$it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalVeaTokens.current.textSecondary
                        )
                    }
                    StatusPill(if (group.registered) "Registered" else "Group", if (group.registered) VeaTone.Ok else VeaTone.Neutral)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { editing = group }) { Text("Manage") }
                }
            }
        }
        if (vm.groups.isEmpty()) item { Text("Belum ada grup.", color = LocalVeaTokens.current.textSecondary) }
    }
    editing?.let { group ->
        GroupManageDialog(vm, group) { editing = null }
    }
}

@Composable
private fun GroupManageDialog(vm: BotControlViewModel, group: GroupSummary, onDismiss: () -> Unit) {
    var alias by remember { mutableStateOf(group.alias ?: "") }
    var phone by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<String?>(null) }
    var confirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(group.name) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(group.jid, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary, fontFamily = FontFamily.Monospace)

                SectionHeader("Identitas")
                Text(
                    "Butuh kelola grup lain? Daftarkan dulu di tab Registry — JID atau link undangan diterima.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalVeaTokens.current.textSecondary
                )
                OutlinedTextField(
                    alias, { alias = it },
                    label = { Text("Alias untuk perintah") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.groupAction("Set alias") { s -> s.groupAlias(group.jid, alias) } },
                        enabled = alias.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Set alias") }
                    OutlinedButton(onClick = { vm.groupInfo(group.jid) { info = it } }, modifier = Modifier.weight(1f)) { Text("Info grup") }
                }

                SectionHeader("Anggota")
                OutlinedTextField(
                    phone, { phone = it.filter { c -> c.isDigit() || c == '+' } },
                    label = { Text("Nomor (62…)") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                val hasPhone = phone.isNotBlank()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.groupAction("Tambah") { s -> s.groupAdd(group.jid, listOf(phone)) } },
                        enabled = hasPhone, modifier = Modifier.weight(1f)) { Text("Add member") }
                    OutlinedButton(onClick = {
                        confirmAction = "Keluarkan anggota?" to { vm.groupAction("Keluarkan") { s -> s.groupRemove(group.jid, listOf(phone)) } }
                    }, enabled = hasPhone, modifier = Modifier.weight(1f)) { Text("Remove") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.groupAction("Promote") { s -> s.groupPromote(group.jid, listOf(phone)) } },
                        enabled = hasPhone, modifier = Modifier.weight(1f)) { Text("Promote") }
                    OutlinedButton(onClick = { vm.groupAction("Demote") { s -> s.groupDemote(group.jid, listOf(phone)) } },
                        enabled = hasPhone, modifier = Modifier.weight(1f)) { Text("Demote") }
                }

                SectionHeader("Pengaturan grup")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.groupAction("Tutup grup") { s -> s.groupAnnounce(group.jid, false) } },
                        modifier = Modifier.weight(1f)) { Text("Mute") }
                    OutlinedButton(onClick = { vm.groupAction("Buka grup") { s -> s.groupAnnounce(group.jid, true) } },
                        modifier = Modifier.weight(1f)) { Text("Unmute") }
                }
                OutlinedButton(onClick = {
                    confirmAction = "Keluar dari grup?" to { vm.groupAction("Keluar") { s -> s.groupLeave(group.jid) } }
                }, modifier = Modifier.fillMaxWidth()) { Text("Leave group") }

                vm.actionMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = VeaTone.Ok.color())
                }

                info?.let {
                    SectionHeader("Info")
                    Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
    confirmAction?.let { (msg, action) ->
        ConfirmDialog(
            title = msg,
            message = "Aksi ini langsung dijalankan pada grup.",
            onConfirm = action,
            onDismiss = { confirmAction = null }
        )
    }
}

@Composable
private fun OwnersTab(vm: BotControlViewModel) {
    var number by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VeaPanel {
            Text("Owner tambahan bisa kontrol penuh bot.", style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(number, { number = it }, label = { Text("Nomor owner (62…)") }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (number.isNotBlank()) { vm.addOwner(number); number = "" } }) { Text("Tambah") }
            }
        }
        val dev = vm.botInfo?.developer
        if (!dev.isNullOrBlank()) {
            SectionHeader("Dev (BOT_DEVELOPER)")
            VeaPanel {
                Text(dev, style = MaterialTheme.typography.bodyMedium)
            }
        }
        SectionHeader("Owner tambahan (database)")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.owners, key = { it.number }) { owner ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(owner.number, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                        OutlinedButton(onClick = { vm.removeOwner(owner.number) }) { Text("Hapus") }
                    }
                }
            }
            if (vm.owners.isEmpty()) item { Text("Belum ada owner tambahan.", color = LocalVeaTokens.current.textSecondary) }
        }
    }
}

@Composable
private fun AccessTab(vm: BotControlViewModel) {
    var wl by remember { mutableStateOf("") }
    val access = vm.access
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VeaPanel {
            KeyValueRow("Whitelist", if (access?.whitelistEnabled == true) "Aktif" else "Nonaktif",
                if (access?.whitelistEnabled == true) VeaTone.Ok else VeaTone.Neutral)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.setWhitelist(true) }) { Text("Aktifkan") }
                OutlinedButton(onClick = { vm.setWhitelist(false) }) { Text("Matikan") }
            }
            VeaDivider()
            KeyValueRow("Mode registrasi", access?.registrationMode ?: "—")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.setRegistrationMode("open") }) { Text("Open") }
                OutlinedButton(onClick = { vm.setRegistrationMode("closed") }) { Text("Closed") }
            }
        }
        SectionHeader("Whitelist")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(wl, { wl = it }, label = { Text("Nomor (62…)") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { if (wl.isNotBlank()) { vm.addWhitelist(wl); wl = "" } }) { Text("Tambah") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(access?.whitelist ?: emptyList(), key = { it.number }) { entry ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.number, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                        OutlinedButton(onClick = { vm.removeWhitelist(entry.number) }) { Text("Hapus") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(vm: BotControlViewModel, secondary: androidx.compose.ui.graphics.Color) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = vm.settings.entries.toList().filter { (key, _) ->
        query.isBlank() || key.contains(query, ignoreCase = true) ||
            (vm.settingsCatalog[key]?.label ?: "").contains(query, ignoreCase = true)
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            OutlinedTextField(
                query, { query = it },
                label = { Text("Cari setting") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(entries, key = { it.key }) { (key, value) ->
            val spec = vm.settingsCatalog[key]
            VeaPanel {
                SettingControl(key, value, spec, secondary) { newValue ->
                    vm.updateSetting(key, newValue)
                }
            }
        }
        if (entries.isEmpty()) item { Text(if (vm.settings.isEmpty()) "Tidak ada setting." else "Tidak cocok.", color = secondary) }
    }
}

@Composable
private fun SettingControl(
    key: String,
    value: String,
    spec: SettingSpec?,
    secondary: androidx.compose.ui.graphics.Color,
    onSave: (String) -> Unit
) {
    when (spec?.type) {
        "bool" -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spec.label, style = MaterialTheme.typography.bodyMedium)
                    Text(key, style = MaterialTheme.typography.labelSmall, color = secondary)
                }
                androidx.compose.material3.Switch(
                    checked = value == "true",
                    onCheckedChange = { onSave(it.toString()) }
                )
            }
        }
        "enum" -> {
            var expanded by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spec.label, style = MaterialTheme.typography.bodyMedium)
                    Text(key, style = MaterialTheme.typography.labelSmall, color = secondary)
                }
                OutlinedButton(onClick = { expanded = true }) { Text(value.ifBlank { "—" }) }
            }
            if (expanded) {
                AlertDialog(
                    onDismissRequest = { expanded = false },
                    title = { Text(spec.label) },
                    text = {
                        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            spec.options.forEach { opt ->
                                TextButton(onClick = { onSave(opt); expanded = false }) {
                                    Text(opt, color = if (opt == value) VeaTone.Ok.color() else androidx.compose.ui.graphics.Color.Unspecified)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { expanded = false }) { Text("Tutup") } }
                )
            }
        }
        "int" -> {
            var editing by remember { mutableStateOf(false) }
            var txt by remember { mutableStateOf(value) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spec.label, style = MaterialTheme.typography.bodyMedium)
                    Text(key + (spec.min?.let { " (${it}–${spec.max})" } ?: ""), style = MaterialTheme.typography.labelSmall, color = secondary)
                }
                OutlinedButton(onClick = { txt = value; editing = true }) { Text(value.ifBlank { "—" }) }
            }
            if (editing) {
                AlertDialog(
                    onDismissRequest = { editing = false },
                    title = { Text(spec.label) },
                    text = {
                        OutlinedTextField(txt, { input ->
                            txt = input.filter { it.isDigit() }
                        }, label = { Text("Angka") }, singleLine = true)
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val n = txt.toIntOrNull()
                            val clamped = n?.coerceIn(spec.min ?: 0, spec.max ?: Int.MAX_VALUE)
                            if (clamped != null) onSave(clamped.toString())
                            editing = false
                        }) { Text("Simpan") }
                    },
                    dismissButton = { TextButton(onClick = { editing = false }) { Text("Batal") } }
                )
            }
        }
        else -> {
            // text / jid / unknown -> free text edit
            var editing by remember { mutableStateOf(false) }
            var txt by remember { mutableStateOf(value) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spec?.label ?: key, style = MaterialTheme.typography.bodyMedium)
                    Text(value, style = MaterialTheme.typography.bodySmall, color = secondary, fontFamily = FontFamily.Monospace)
                }
                OutlinedButton(onClick = { txt = value; editing = true }) { Text("Edit") }
            }
            if (editing) {
                AlertDialog(
                    onDismissRequest = { editing = false },
                    title = { Text("Edit $key") },
                    text = { OutlinedTextField(txt, { txt = it }, label = { Text("Nilai") }, singleLine = true) },
                    confirmButton = {
                        TextButton(onClick = { onSave(txt); editing = false }) { Text("Simpan") }
                    },
                    dismissButton = { TextButton(onClick = { editing = false }) { Text("Batal") } }
                )
            }
        }
    }
}

@Composable
private fun EnvTab(vm: BotControlViewModel) {
    var editingKey by remember { mutableStateOf<String?>(null) }
    var editingValue by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Tambah variabel") }
        }
        items(vm.envEntries, key = { it.key }) { entry ->
            VeaPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.key, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        Text(
                            if (entry.secret) (if (entry.set) "********" else "(kosong)") else entry.value.ifBlank { "(kosong)" },
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalVeaTokens.current.textSecondary,
                            maxLines = 2
                        )
                    }
                    OutlinedButton(onClick = {
                        if (entry.secret) {
                            // secrets must be retyped; prefill empty
                            editingValue = ""
                        } else editingValue = entry.value
                        editingKey = entry.key
                    }) { Text("Edit") }
                }
            }
        }
        if (vm.envEntries.isEmpty()) item { Text(".env tidak ditemukan atau kosong.", color = LocalVeaTokens.current.textSecondary) }
    }
    editingKey?.let { key ->
        AlertDialog(
            onDismissRequest = { editingKey = null },
            title = { Text(key) },
            text = {
                OutlinedTextField(
                    editingValue, { editingValue = it },
                    label = { Text(if (editingValue.startsWith("****")) "Nilai baru" else "Nilai") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.saveEnv(mapOf(key to editingValue)); editingKey = null }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editingKey = null }) { Text("Batal") } }
        )
    }
    if (adding) {
        var newKey by remember { mutableStateOf("") }
        var newVal by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Variabel baru") },
            text = {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newKey, { newKey = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '_' } }, label = { Text("KEY") }, singleLine = true)
                    OutlinedTextField(newVal, { newVal = it }, label = { Text("Nilai") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newKey.isNotBlank()) vm.saveEnv(mapOf(newKey to newVal))
                    adding = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun ScheduleTab(vm: BotControlViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Jadwal baru") }
            Spacer(Modifier.height(4.dp))
        }
        items(vm.schedules, key = { it.id }) { sch ->
            VeaPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${sch.sendTime} · ${sch.recurrence}${sch.recurrenceValue?.let { " ($it)" } ?: ""}",
                            style = MaterialTheme.typography.bodyMedium)
                        Text(sch.content.take(80), style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
                        Text(sch.jid, style = MaterialTheme.typography.labelSmall, color = LocalVeaTokens.current.textSecondary)
                    }
                    OutlinedButton(onClick = { vm.deleteSchedule(sch.id) }) { Text("Hapus") }
                }
            }
        }
        if (vm.schedules.isEmpty()) item { Text("Belum ada jadwal.", color = LocalVeaTokens.current.textSecondary) }
    }
    if (showAdd) ScheduleAddDialog(vm) { showAdd = false }
}

@Composable
private fun ScheduleAddDialog(vm: BotControlViewModel, onDismiss: () -> Unit) {
    var jid by remember { mutableStateOf("") }
    var global by remember { mutableStateOf(false) }
    var content by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("08:00") }
    var recurrence by remember { mutableStateOf("daily") }
    var recurValue by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jadwal baru") },
        text = {
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = global, onClick = { global = true }, label = { Text("Semua grup") })
                    Spacer(Modifier.padding(4.dp))
                    FilterChip(selected = !global, onClick = { global = false }, label = { Text("Grup tertentu") })
                }
                if (!global) OutlinedTextField(jid, { jid = it }, label = { Text("JID / alias grup") }, singleLine = true)
                OutlinedTextField(content, { content = it }, label = { Text("Pesan") })
                OutlinedTextField(time, { time = it }, label = { Text("Jam (HH:MM)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("once", "daily", "weekly").forEach { r ->
                        FilterChip(selected = recurrence == r, onClick = { recurrence = r }, label = { Text(r) })
                    }
                }
                if (recurrence != "once") {
                    OutlinedTextField(recurValue, { recurValue = it }, label = { Text(if (recurrence == "weekly") "Hari (Senin…)" else "dd.mm.yyyy") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.addSchedule(
                    jid = jid.ifBlank { null }, content = content, sendTime = time,
                    recurrence = recurrence, recurrenceValue = recurValue.ifBlank { null }, global = global
                )
                onDismiss()
            }) { Text("Buat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun StatsTab(vm: BotControlViewModel) {
    val stats = vm.stats
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VeaPanel {
            KeyValueRow("Total command", stats?.totalUsage?.toString() ?: "—")
            KeyValueRow("Command unik", stats?.commandCount?.toString() ?: "—")
            KeyValueRow("Event log", stats?.eventLogCount?.toString() ?: "—")
        }
        SectionHeader("Top commands")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(stats?.topCommands ?: emptyList(), key = { it.name }) { entry ->
                VeaPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.name, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                        Text(entry.count.toString(), color = VeaTone.Ok.color())
                    }
                }
            }
        }
    }
}
