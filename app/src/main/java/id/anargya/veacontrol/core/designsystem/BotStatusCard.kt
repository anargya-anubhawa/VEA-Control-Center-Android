package id.anargya.veacontrol.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The gradient "bot status hero" card from the Bot tab, reused across Beranda / Log / Alat
 * so every screen shows one consistent connection+bot status card (PRD v2 visual language).
 *
 * @param running true=running, false=stopped, null=unknown
 * @param subtitle optional line (e.g. uptime / profile name)
 * @param actions optional action row (buttons)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotStatusCard(
    title: String,
    running: Boolean?,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null
) {
    val tone = when (running) {
        true -> VeaTone.Ok
        false -> VeaTone.Warn
        null -> VeaTone.Neutral
    }
    val accent = tone.color()
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.22f), MaterialTheme.colorScheme.surface))
            )
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(12.dp).clip(CircleShape)
                        .background(if (running == true) VeaTone.Ok.color() else accent)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = LocalVeaTokens.current.textSecondary)
            }
            actions?.let {
                // FlowRow so action/status chips WRAP instead of squeezing children off the
                // right edge when a label gets longer (e.g. Refresh -> "Reading…").
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { it() }
            }
        }
    }
}
