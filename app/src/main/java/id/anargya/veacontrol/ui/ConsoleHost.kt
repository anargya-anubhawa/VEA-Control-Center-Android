package id.anargya.veacontrol.ui

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import id.anargya.veacontrol.core.console.shellQuote
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens

/** Wires the shared bot console session to [ConsoleScreen] + [ConsoleViewModel]. */
@Composable
fun ConsoleHost(session: ServerSessionViewModel, settings: AppSettingsViewModel? = null, modifier: Modifier = Modifier) {
    val vm: ConsoleViewModel = hiltViewModel()
    val prefs = settings?.settings?.collectAsState()?.value
    val profile = session.activeProfile
    val tokens = LocalVeaTokens.current
    val context = LocalContext.current
    var pendingMedia by remember { mutableStateOf<Pair<String, String>?>(null) } // type to base64
    var captionFor by remember { mutableStateOf<String?>(null) }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val type = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("cannot read file")
                val bucket = when {
                    type.startsWith("image/") -> "image"
                    type.startsWith("video/") -> "video"
                    type.startsWith("audio/") -> "audio"
                    else -> "document"
                }
                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                pendingMedia = bucket to base64
                captionFor = ""
            }.onFailure { vm.reportError("Media: ${it.message}") }
        }
    }

    if (profile == null) {
        Column(
            modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Select a server first", style = MaterialTheme.typography.titleLarge)
            Text(
                "Pick a server in Servers, or add one.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
            Button(onClick = { session.selectServer(session.profileList.firstOrNull()?.id.orEmpty()) }) {
                Text("Use first server")
            }
        }
        return
    }

    ConsoleScreen(
        state = vm.state,
        lines = vm.lines,
        autoScroll = vm.autoScroll,
        profileName = profile.displayName,
        isJsonConsole = vm.isJsonConsole,
        status = vm.status,
        targets = vm.targets,
        selectedJid = vm.selectedJid,
        monoFont = prefs?.monoFontEnabled ?: true,
        fontSize = prefs?.terminalFontSize ?: 12f,
        onConnect = {
            val password = session.passwordFor(profile)
            if (password == null) {
                vm.reportError("Save a password for this profile (Edit → Encrypt and remember).")
            } else {
                vm.connect(
                    profile,
                    password,
                    "${profile.console.helperCommand} ${shellQuote(profile.console.socketPath)}"
                )
            }
        },
        onDisconnect = vm::disconnect,
        onSend = vm::send,
        onClear = vm::clear,
        onRefreshStatus = vm::refreshStatus,
        onSelectTarget = vm::selectTarget,
        onBroadcast = vm::broadcast,
        onBroadcastTargets = { text, jids -> vm.broadcast(text, jids) },
        onRestart = vm::restartBot,
        onStop = vm::stopBot,
        onAttachMedia = { pickMedia.launch("*/*") }
    )

    pendingMedia?.let { (type, base64) ->
        AlertDialog(
            onDismissRequest = { pendingMedia = null; captionFor = null },
            title = { Text("Kirim ${type}") },
            text = {
                OutlinedTextField(
                    value = captionFor ?: "",
                    onValueChange = { captionFor = it },
                    label = { Text("Caption (opsional)") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.sendMedia(base64, type, captionFor ?: "")
                    pendingMedia = null
                    captionFor = null
                }) { Text("Kirim") }
            },
            dismissButton = { TextButton(onClick = { pendingMedia = null; captionFor = null }) { Text("Batal") } }
        )
    }
}
