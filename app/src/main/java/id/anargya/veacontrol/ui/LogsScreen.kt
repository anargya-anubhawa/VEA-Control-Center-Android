package id.anargya.veacontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.anargya.veacontrol.core.designsystem.VeaColors
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.color

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogsScreen(
    profileName: String?,
    lines: List<LogLine>,
    source: LogSource,
    paused: Boolean,
    autoScroll: Boolean,
    query: String,
    levelFilter: String?,
    status: String?,
    customCommand: String,
    logFilePath: String,
    monoFont: Boolean,
    fontSize: Float,
    onSourceChange: (LogSource) -> Unit,
    onQueryChange: (String) -> Unit,
    onLevelFilter: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onCustomCommand: (String) -> Unit,
    onLogFilePath: (String) -> Unit
) {
    val tokens = LocalVeaTokens.current
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    var editingSource by remember { mutableStateOf(false) }

    val visible = lines.filter { line ->
        (levelFilter == null || line.level == levelFilter) &&
            (query.isBlank() || line.text.contains(query, ignoreCase = true))
    }

    LaunchedEffect(visible.size, autoScroll, paused) {
        if (autoScroll && !paused && visible.isNotEmpty()) listState.scrollToItem(visible.lastIndex)
    }

    if (profileName == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Logs", style = MaterialTheme.typography.titleLarge)
            Text("Select a server first.", color = tokens.textSecondary)
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        id.anargya.veacontrol.core.designsystem.BotStatusCard(
            title = "Log",
            running = null,
            subtitle = profileName
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onTogglePause) { Text(if (paused) "Resume" else "Pause") }
            OutlinedButton(onClick = onRefresh, enabled = !paused) { Text("Refresh") }
            OutlinedButton(onClick = onToggleAutoScroll) { Text(if (autoScroll) "Auto-scroll: on" else "Auto-scroll: off") }
            OutlinedButton(onClick = { editingSource = !editingSource }) { Text("Source: ${source.label}") }
            OutlinedButton(onClick = {
                if (visible.isNotEmpty()) clipboard.setText(AnnotatedString(visible.joinToString("\n") { it.text }))
            }) { Text("Copy") }
            OutlinedButton(onClick = onClear) { Text("Clear") }
        }

        if (editingSource) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LogSource.entries.forEach { option ->
                    OutlinedButton(onClick = { onSourceChange(option) }) {
                        Text(
                            (if (option == source) "● " else "○ ") + option.label,
                            color = if (option == source) MaterialTheme.colorScheme.primary else tokens.textSecondary
                        )
                    }
                }
            }
            when (source) {
                LogSource.FILE -> OutlinedTextField(
                    value = logFilePath,
                    onValueChange = onLogFilePath,
                    label = { Text("Absolute log file path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LogSource.CUSTOM -> OutlinedTextField(
                    value = customCommand,
                    onValueChange = onCustomCommand,
                    label = { Text("Custom command") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LogSource.JOURNAL -> Text(
                    "Uses the profile's tmux field as the systemd unit name.",
                    style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary
                )
                LogSource.TMUX -> Unit
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search logs") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(null to "All", "ERROR" to "Error", "WARN" to "Warn", "SUCCESS" to "Success", "INFO" to "Info", "DEBUG" to "Debug")
                .forEach { (level, label) ->
                    val selected = levelFilter == level
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else tokens.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) tokens.elevated else MaterialTheme.colorScheme.background)
                            .clickable { onLevelFilter(level) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
        }

        status?.let { Text(it, color = VeaTone.Warn.color(), style = MaterialTheme.typography.bodySmall) }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            itemsIndexed(visible) { _, line ->
                Text(
                    line.text,
                    fontFamily = if (monoFont) FontFamily.Monospace else FontFamily.Default,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize + 4).sp,
                    color = when (line.level) {
                        "ERROR" -> VeaColors.Error
                        "WARN" -> VeaColors.Warning
                        "SUCCESS" -> VeaColors.Accent
                        "DEBUG" -> tokens.textSecondary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
        Text("${visible.size} line(s)", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
    }
}
