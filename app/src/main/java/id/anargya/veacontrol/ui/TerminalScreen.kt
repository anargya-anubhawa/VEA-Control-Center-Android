package id.anargya.veacontrol.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.StatusPill

/** Live SSH terminal: transcript + a line input that sends bytes straight to the PTY. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(
    profileName: String?,
    lines: List<String>,
    status: String,
    connected: Boolean,
    autoScroll: Boolean,
    monoFont: Boolean = true,
    fontSize: Float = 12f,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onClear: () -> Unit,
    onSend: (String) -> Unit,
    onSendRaw: (ByteArray) -> Unit
) {
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(lines.size, autoScroll) {
        if (autoScroll && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }

    fun submit() {
        if (!connected) return
        onSend(input + "\n")
        input = ""
        keyboard?.hide()
    }

    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (profileName != null) Text(profileName, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                when {
                    connected -> "Connected"
                    status.startsWith("Connecting") -> "Connecting"
                    status.startsWith("Failed") -> "Failed"
                    else -> "Disconnected"
                },
                when {
                    connected -> VeaTone.Ok
                    status.startsWith("Connecting") -> VeaTone.Warn
                    status.startsWith("Failed") -> VeaTone.Error
                    else -> VeaTone.Neutral
                }
            )
            OutlinedButton(onClick = onReconnect) { Text("Reconnect") }
            OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
            OutlinedButton(onClick = onClear) { Text("Clear") }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(lines.joinToString("\n"))) }) {
                Text("Copy")
            }
        }
        if (status.startsWith("Failed")) {
            Text(status, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            itemsIndexed(lines) { _, line ->
                Text(
                    line.ifEmpty { " " },
                    fontFamily = if (monoFont) FontFamily.Monospace else FontFamily.Default,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize + 3).sp
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Type command…") },
                singleLine = true,
                enabled = connected,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() })
            )
            IconButton(onClick = { submit() }, enabled = connected) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Send")
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = { onSendRaw(byteArrayOf(0x03)) }, enabled = connected) { Text("Ctrl-C") }
            OutlinedButton(onClick = { onSendRaw(byteArrayOf(0x04)) }, enabled = connected) { Text("Ctrl-D") }
            OutlinedButton(onClick = { onSend("\u001b") }, enabled = connected) { Text("Esc") }
            OutlinedButton(onClick = { onSend("\t") }, enabled = connected) { Text("Tab") }
            OutlinedButton(onClick = { onSend("\u001b[A") }, enabled = connected) { Text("Up") }
            OutlinedButton(onClick = { onSend("\u001b[B") }, enabled = connected) { Text("Down") }
            OutlinedButton(onClick = { onSend("\u001b[D") }, enabled = connected) { Text("Left") }
            OutlinedButton(onClick = { onSend("\u001b[C") }, enabled = connected) { Text("Right") }
            Button(onClick = { submit() }, enabled = connected) { Text("Send") }
        }
    }
}
