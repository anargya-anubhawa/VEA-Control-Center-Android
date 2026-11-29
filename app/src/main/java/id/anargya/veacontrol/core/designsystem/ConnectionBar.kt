package id.anargya.veacontrol.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.anargya.veacontrol.core.session.ConnectionState

/**
 * Single connection status line for the top bar (PRD v2 §2.4). Replaces scattered status
 * pills + stacked error text: one dot, one label, optional latency; tap for detail.
 */
@Composable
fun ConnectionBar(
    state: ConnectionState,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val (label, tone) = when (state) {
        is ConnectionState.Connected ->
            (state.latencyMs?.let { "Terhubung · ${it} ms" } ?: "Terhubung") to VeaTone.Ok
        ConnectionState.Connecting -> "Menyambungkan…" to VeaTone.Warn
        is ConnectionState.Reconnecting -> "Menyambung ulang (${state.attempt})…" to VeaTone.Warn
        is ConnectionState.HostKeyRequired -> "Kunci belum dikonfirmasi" to VeaTone.Warn
        is ConnectionState.Failed -> "Gagal terhubung" to VeaTone.Error
        ConnectionState.Idle -> "Tidak aktif" to VeaTone.Neutral
    }
    val color = tone.color()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape999())
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Fully rounded shape helper (kept local to avoid leaking a constant). */
private fun RoundedCornerShape999() = androidx.compose.foundation.shape.RoundedCornerShape(999.dp)
