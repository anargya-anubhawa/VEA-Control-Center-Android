package id.anargya.veacontrol.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.anargya.veacontrol.core.console.ConsoleState
import id.anargya.veacontrol.core.console.VeaStatus
import id.anargya.veacontrol.core.console.VeaTarget
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsoleScreen(
    state: ConsoleState,
    lines: List<String>,
    autoScroll: Boolean,
    profileName: String?,
    isJsonConsole: Boolean,
    status: VeaStatus?,
    targets: List<VeaTarget>,
    selectedJid: String?,
    monoFont: Boolean = true,
    fontSize: Float = 12f,
    onConnect: () -> Unit,
    onAttachMedia: () -> Unit = {},
    onDisconnect: () -> Unit,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
    onRefreshStatus: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onBroadcast: (String) -> Unit,
    onBroadcastTargets: (String, List<String>) -> Unit = { _, _ -> },
    onRestart: (onDone: (String) -> Unit) -> Unit,
    onStop: (onDone: (String) -> Unit) -> Unit
) {
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<String>() }
    var historyIndex by remember { mutableStateOf(-1) }
    val clipboard = LocalClipboardManager.current
    var confirmDestructive by remember { mutableStateOf<String?>(null) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var showBroadcast by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    LaunchedEffect(lines.size, autoScroll) {
        if (autoScroll && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        history.removeAll { it == text }
        history.add(text)
        historyIndex = -1
        onSend(text)
        input = ""
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun recall(up: Boolean): Boolean {
        if (history.isEmpty()) return false
        val next = when {
            up -> if (historyIndex == -1) history.lastIndex else (historyIndex - 1).coerceAtLeast(0)
            else -> if (historyIndex == -1) return false else historyIndex + 1
        }
        if (!up && next > history.lastIndex) {
            historyIndex = -1
            input = ""
            return true
        }
        historyIndex = next
        input = history[next]
        return true
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (profileName != null) Text(profileName, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                when (state) {
                    ConsoleState.Idle -> "Not connected"
                    ConsoleState.Connecting -> "Connecting"
                    ConsoleState.Connected -> "Connected"
                    is ConsoleState.Failed -> "Failed"
                },
                when (state) {
                    ConsoleState.Connected -> VeaTone.Ok
                    ConsoleState.Connecting -> VeaTone.Warn
                    is ConsoleState.Failed -> VeaTone.Error
                    else -> VeaTone.Neutral
                }
            )
            if (isJsonConsole) StatusPill("Control console", VeaTone.Info)
            if (state is ConsoleState.Connected) StatusPill(if (isJsonConsole) "Socket open" else "Byte bridge", VeaTone.Ok)
        }
        (state as? ConsoleState.Failed)?.let {
            Text(it.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onConnect, enabled = state is ConsoleState.Idle) { Text("Connect") }
            OutlinedButton(onClick = onDisconnect, enabled = state !is ConsoleState.Idle) { Text("Disconnect") }
            OutlinedButton(onClick = onClear) { Text("Clear") }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(lines.joinToString("\n"))) }) {
                Text("Copy")
            }
        }

        if (isJsonConsole && state is ConsoleState.Connected) {
            if (status != null) {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "bot=${status.bot}  tabs=${status.groups}  ping=${status.pingMs ?: "?"}ms  " +
                            "ram=${status.memoryBytes / (1024 * 1024)}MB  up=${status.uptimeMs / 60_000}min",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefreshStatus) { Text("Refresh") }
                OutlinedButton(onClick = { confirmDestructive = "restart" }) { Text("Restart bot") }
                OutlinedButton(onClick = { confirmDestructive = "stop" }) { Text("Stop bot") }
            }
            if (targets.isNotEmpty()) {
                Text("Chat target", style = MaterialTheme.typography.labelLarge)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 140.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    targets.forEach { target ->
                        val selected = target.jid == selectedJid
                        Text(
                            (if (selected) "● " else "○ ") + target.name + (target.alias?.let { " ($it)" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTarget(target.jid) }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(lines) { _, line ->
                Text(
                    line,
                    fontFamily = if (monoFont) FontFamily.Monospace else FontFamily.Default,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize + 4).sp
                )
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> recall(up = true)
                        Key.DirectionDown -> recall(up = false)
                        else -> false
                    }
                },
            label = {
                Text(
                    when {
                        isJsonConsole -> "Message (send to selected chat)"
                        history.isNotEmpty() -> "Send to console  (↑ history)"
                        else -> "Send to console"
                    }
                )
            },
            enabled = state is ConsoleState.Connected,
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = androidx.compose.ui.text.input.ImeAction.Send
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                if (isJsonConsole) {
                    if (input.isNotBlank() && selectedJid != null) submit(input)
                } else {
                    submit(input)
                }
            })
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { submit(input) },
                enabled = state is ConsoleState.Connected && (!isJsonConsole || selectedJid != null)
            ) { Text(if (isJsonConsole) "Send message" else "Send") }
            if (isJsonConsole) {
                OutlinedButton(
                    onClick = { if (input.isNotBlank()) showBroadcast = true },
                    enabled = state is ConsoleState.Connected && input.isNotBlank()
                ) { Text("Broadcast") }
                OutlinedButton(
                    onClick = onAttachMedia,
                    enabled = state is ConsoleState.Connected && selectedJid != null
                ) { Text("Media") }
            }
        }
    }

    confirmDestructive?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmDestructive = null },
            title = { Text(if (action == "restart") "Restart bot?" else "Stop bot?") },
            text = {
                Text(
                    if (action == "restart") "The bot will restart. The console connection may drop."
                    else "The bot process will shut down. You must restart it manually or via tmux."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDestructive = null
                    if (action == "restart") onRestart { resultMessage = it } else onStop { resultMessage = it }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmDestructive = null }) { Text("Cancel") } }
        )
    }
    resultMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { resultMessage = null },
            title = { Text("Result") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { resultMessage = null }) { Text("OK") } }
        )
    }

    if (showBroadcast) {
        val registered = targets.filter { it.registered }
        val selected = remember { mutableStateListOf<String>().apply { addAll(registered.map { it.jid }) } }
        AlertDialog(
            onDismissRequest = { showBroadcast = false },
            title = { Text("Broadcast (${selected.size} target)") },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(input, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    if (registered.isEmpty()) {
                        Text("Tidak ada grup terdaftar; akan broadcast ke semua target.", style = MaterialTheme.typography.bodySmall)
                    }
                    registered.forEach { t ->
                        val checked = t.jid in selected
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (checked) selected.remove(t.jid) else selected.add(t.jid)
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked, { c -> if (c) selected.add(t.jid) else selected.remove(t.jid) })
                            Text(t.name + (t.alias?.let { "  @$it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBroadcast = false
                    if (selected.isEmpty()) onBroadcast(input) else onBroadcastTargets(input, selected.toList())
                    input = ""
                    keyboard?.hide()
                    focusManager.clearFocus()
                }) { Text("Kirim") }
            },
            dismissButton = { TextButton(onClick = { showBroadcast = false }) { Text("Batal") } }
        )
    }
}
