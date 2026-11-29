package id.anargya.veacontrol.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.designsystem.VeaTone
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens
import id.anargya.veacontrol.core.designsystem.StatusPill
import id.anargya.veacontrol.data.ServerProfile

/** Bottom-sheet-style server list used as the top-bar switcher (PRD v2 §2.2). */
@Composable
fun ServerSwitcherSheet(
    profiles: List<ServerProfile>,
    activeProfileId: String?,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Server") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (profiles.isEmpty()) {
                    Text("Belum ada server. Tambah satu.", style = MaterialTheme.typography.bodyMedium)
                }
                profiles.forEach { profile ->
                    val active = profile.id == activeProfileId
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(profile.id) }
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        androidx.compose.foundation.layout.Row {
                            Text(
                                profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (active) StatusPill("Aktif", VeaTone.Ok)
                        }
                        Text(
                            "${profile.username}@${profile.host}:${profile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalVeaTokens.current.textSecondary
                        )
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onManage) { Text("Kelola server") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
