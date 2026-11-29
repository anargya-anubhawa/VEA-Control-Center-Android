package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

enum class RemoteMode { EVAL, SHELL }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen(
    profileName: String?,
    log: List<String>,
    busy: Boolean,
    onEval: (String) -> Unit,
    onCommand: (String) -> Unit,
    onClear: () -> Unit
) {
    var mode by remember { mutableStateOf(RemoteMode.EVAL) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(log.size) {
        if (log.isNotEmpty()) listState.scrollToItem(log.lastIndex)
    }

    fun submit() {
        if (input.isBlank()) return
        if (mode == RemoteMode.EVAL) onEval(input) else onCommand(input)
    }

    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        id.anargya.veacontrol.core.designsystem.BotStatusCard(
            title = "Remote",
            running = null,
            subtitle = profileName ?: "No server"
        )
        // Mode selector: the ACTIVE mode is the filled emerald button (same accent as the
        // dashboard Refresh), the inactive one is outlined — so "which one is on" is obvious.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeButton("Eval JS (bot)", active = mode == RemoteMode.EVAL) { mode = RemoteMode.EVAL }
            ModeButton("Shell command", active = mode == RemoteMode.SHELL) { mode = RemoteMode.SHELL }
            OutlinedButton(onClick = onClear) { Text("Clear") }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(log.joinToString("\n"))) }) {
                Text("Copy")
            }
        }
        Text(
            if (mode == RemoteMode.SHELL) "Dijalankan lewat SSH di VPS."
            else "Dijalankan di dalam proses bot (control socket). Await didukung.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 140.dp),
            label = { Text(if (mode == RemoteMode.EVAL) "JS expression" else "Shell command") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = false,
            maxLines = 6
        )
        Button(onClick = { submit() }, enabled = !busy && input.isNotBlank()) {
            Text(if (busy) "Running…" else "Run")
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(log) { _, line ->
                Text(
                    line.ifEmpty { " " },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ModeButton(label: String, active: Boolean, onClick: () -> Unit) {
    if (active) {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}
