package id.anargya.veacontrol.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/**
 * Tiered confirmation for destructive actions (PRD v2 §2.5). Shows an impact summary and,
 * when [typedConfirmation] is provided, requires the user to type that exact word before
 * the confirm button enables. Device-biometric gating is layered on top by the caller.
 */
@Composable
fun ConfirmSheet(
    title: String,
    impact: String,
    confirmLabel: String,
    typedConfirmation: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var typed by remember { mutableStateOf("") }
    val ready = typedConfirmation == null || typed.trim().equals(typedConfirmation, ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(impact, style = MaterialTheme.typography.bodyMedium)
                if (typedConfirmation != null) {
                    Text(
                        "Ketik \"$typedConfirmation\" untuk melanjutkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VeaTone.Error.color()
                    )
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        label = { Text(typedConfirmation) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ready) {
                Text(confirmLabel, color = VeaTone.Error.color())
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
