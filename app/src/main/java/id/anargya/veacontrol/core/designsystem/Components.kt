package id.anargya.veacontrol.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Severity sharing one visual language across status rows, metrics and logs. */
enum class VeaTone { Ok, Warn, Error, Neutral, Info }

@Composable
fun VeaTone.color(): Color = when (this) {
    VeaTone.Ok -> VeaColors.Accent
    VeaTone.Warn -> VeaColors.Warning
    VeaTone.Error -> VeaColors.Error
    VeaTone.Neutral, VeaTone.Info -> LocalVeaTokens.current.textSecondary
}

/** Hairline-bordered panel — the only "card" surface in the app. */
@Composable
fun VeaPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(BorderStroke(1.dp, LocalVeaTokens.current.border), RoundedCornerShape(14.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
fun SectionHeader(title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = LocalVeaTokens.current.textSecondary,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
fun StatusPill(text: String, tone: VeaTone, modifier: Modifier = Modifier) {
    val color = tone.color()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = if (tone == VeaTone.Neutral) 0.12f else 0.16f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Spacer(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun KeyValueRow(label: String, value: String, valueTone: VeaTone = VeaTone.Neutral) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalVeaTokens.current.textSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (valueTone == VeaTone.Neutral) MaterialTheme.colorScheme.onSurface else valueTone.color()
        )
    }
}

/** Metric with a thin progress track; [fraction] null renders "Unavailable". */
@Composable
fun MetricTile(
    label: String,
    value: String?,
    fraction: Float?,
    tone: VeaTone = VeaTone.Ok,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalVeaTokens.current.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(
            value ?: "Unavailable",
            style = MaterialTheme.typography.titleLarge,
            color = if (value == null) LocalVeaTokens.current.textSecondary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        val track = LocalVeaTokens.current.elevated
        Row(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(track)
        ) {
            val clamped = (fraction ?: 0f).coerceIn(0f, 1f)
            if (value != null && clamped > 0f) {
                Row(
                    Modifier
                        .fillMaxWidth(clamped)
                        .height(4.dp)
                        .background(tone.color())
                ) {}
            }
        }
    }
}

@Composable
fun VeaDivider() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalVeaTokens.current.border)
    )
}
