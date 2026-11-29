package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.SectionHeader
import id.anargya.veacontrol.core.designsystem.color
import id.anargya.veacontrol.data.ConsoleConfig
import id.anargya.veacontrol.data.ConsoleTransport
import id.anargya.veacontrol.data.ServerProfile
import id.anargya.veacontrol.data.StatusConfig
import id.anargya.veacontrol.data.TmuxConfig
import id.anargya.veacontrol.data.WhatsAppStatus
import id.anargya.veacontrol.data.validationError
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerEditorScreen(
    existing: ServerProfile?,
    onCancel: () -> Unit,
    onSave: (ServerProfile, String?) -> Unit
) {
    val key = existing?.id
    var name by rememberSaveable(key) { mutableStateOf(existing?.displayName.orEmpty()) }
    var host by rememberSaveable(key) { mutableStateOf(existing?.host.orEmpty()) }
    var port by rememberSaveable(key) { mutableStateOf(existing?.port?.toString() ?: "22") }
    var username by rememberSaveable(key) { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember(key) { mutableStateOf("") }
    var rememberPassword by rememberSaveable(key) { mutableStateOf(existing?.credentialRef != null) }
    var useKeyAuth by rememberSaveable(key) {
        mutableStateOf(existing?.authMethod == id.anargya.veacontrol.data.AuthMethod.PRIVATE_KEY)
    }
    var transport by rememberSaveable(key) {
        mutableStateOf((existing?.console?.transport ?: ConsoleTransport.VEA_JSON).name)
    }
    var socketPath by rememberSaveable(key) {
        mutableStateOf(existing?.console?.socketPath ?: "/tmp/vea-console.sock")
    }
    var startCommand by rememberSaveable(key) { mutableStateOf(existing?.startCommand.orEmpty()) }
    var session by rememberSaveable(key) { mutableStateOf(existing?.logs?.sessionName.orEmpty()) }
    var processName by rememberSaveable(key) { mutableStateOf(existing?.status?.processName.orEmpty()) }
    var processStatus by rememberSaveable(key) { mutableStateOf(existing?.status?.processStatusCommand.orEmpty()) }
    var whatsapp by rememberSaveable(key) {
        mutableStateOf((existing?.status?.whatsApp as? WhatsAppStatus.Command)?.argv.orEmpty())
    }
    var error by remember(key) { mutableStateOf<String?>(null) }
    val tokens = LocalVeaTokens.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (existing == null) "New server" else "Edit server",
            style = MaterialTheme.typography.titleLarge
        )

        SectionHeader("Connection")
        Field(name, { name = it }, "Display name")
        Field(host, { host = it }, "Host or IP")
        Field(port, { port = it.filter(Char::isDigit) }, "SSH port", keyboardType = KeyboardType.Number)
        Field(username, { username = it }, "Username")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceChip("Password", !useKeyAuth) { useKeyAuth = false }
            ChoiceChip("SSH Key", useKeyAuth) { useKeyAuth = true }
        }
        if (useKeyAuth) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (existing?.credentialRef != null) "New private key PEM (empty to keep)" else "Private key (PEM/OpenSSH)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp)
            )
        } else {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (existing?.credentialRef != null) "New password (leave empty to keep)" else "Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(rememberPassword, { rememberPassword = it })
            Text("Encrypt and remember credential", style = MaterialTheme.typography.bodyMedium)
        }

        SectionHeader("Console")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceChip("VEA JSON", transport == ConsoleTransport.VEA_JSON.name) {
                transport = ConsoleTransport.VEA_JSON.name
            }
            ChoiceChip("Raw socket bridge", transport == ConsoleTransport.SSH_EXEC_SOCKET_PROXY.name) {
                transport = ConsoleTransport.SSH_EXEC_SOCKET_PROXY.name
            }
        }
        Text(
            if (transport == ConsoleTransport.VEA_JSON.name)
                "VEA control console: status, chat targets, send, broadcast, live logs."
            else "Byte-transparent bridge for other bots; needs the proxy helper on the VPS.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary
        )
        Field(socketPath, { socketPath = it }, "Unix socket path")

        SectionHeader("Bot start")
        Field(startCommand, { startCommand = it }, "Start command (e.g. npm start)")
        Text(
            "Dijalankan di dalam tmux session di bawah saat menekan Start bot.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary
        )

        SectionHeader("Logs & status")
        Field(session, { session = it }, "tmux session (optional)")
        Field(processName, { processName = it }, "Process name (optional)")
        Field(processStatus, { processStatus = it }, "Process status command (exit 0 = running)")
        Field(whatsapp, { whatsapp = it }, "WhatsApp status command (empty = not configured)")

        val err = error
        if (err != null) Text(err, color = VeaTone.Error.color(), style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(
                onClick = {
                    val parsedPort = port.toIntOrNull()
                    val base = existing ?: ServerProfile(
                        id = UUID.randomUUID().toString(),
                        displayName = "",
                        host = "",
                        username = ""
                    )
                    val profile = base.copy(
                        displayName = name.trim(),
                        host = host.trim(),
                        port = parsedPort ?: -1,
                        username = username.trim(),
                        authMethod = if (useKeyAuth) id.anargya.veacontrol.data.AuthMethod.PRIVATE_KEY
                        else id.anargya.veacontrol.data.AuthMethod.PASSWORD,
                        hostKeyFingerprint = if (existing != null &&
                            (existing.host != host.trim() || existing.port != parsedPort)) null
                        else existing?.hostKeyFingerprint,
                        console = (existing?.console ?: ConsoleConfig()).copy(
                            transport = ConsoleTransport.valueOf(transport),
                            socketPath = socketPath.trim()
                        ),
                        logs = (existing?.logs ?: TmuxConfig()).copy(sessionName = session.trim()),
                        status = StatusConfig(
                            processName = processName.trim(),
                            processStatusCommand = processStatus.trim(),
                            whatsApp = whatsapp.trim().let {
                                if (it.isEmpty()) WhatsAppStatus.UNCONFIGURED else WhatsAppStatus.Command(it)
                            }
                        ),
                        actions = existing?.actions.orEmpty(),
                        startCommand = startCommand.trim()
                    )
                    error = when {
                        parsedPort == null -> "SSH port must be 1-65535."
                        else -> profile.validationError()
                    }
                    if (error == null) {
                        val shouldStore = rememberPassword && password.isNotEmpty()
                        val finalProfile = if (shouldStore) {
                            val ref = profile.credentialRef ?: "password:${profile.id}:${UUID.randomUUID()}"
                            profile.copy(credentialRef = ref)
                        } else if (!rememberPassword) {
                            profile.copy(credentialRef = null)
                        } else {
                            profile
                        }
                        onSave(finalProfile, if (shouldStore) password else null)
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (existing == null) "Create" else "Save") }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Text(
            (if (selected) "● " else "○ ") + label,
            color = if (selected) MaterialTheme.colorScheme.primary else LocalVeaTokens.current.textSecondary
        )
    }
}
