package dev.anxkhn.localscale.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.data.model.ProfileEntity
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.MetricTileData
import dev.anxkhn.localscale.domain.MetricTone
import dev.anxkhn.localscale.domain.WeightUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val ProfileColors = listOf(
    0xFFD35400, 0xFF1F6F8B, 0xFF6B4C9A, 0xFF2F7D5B,
    0xFFB23A48, 0xFF8A6A2F, 0xFF2A5F8F, 0xFF5C4A3A,
).map { androidx.compose.ui.graphics.Color(it) }

@Composable
fun ProfileDot(profile: ProfileEntity, size: Int = 36, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(ProfileColors[profile.colorIndex.mod(ProfileColors.size)], CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = profile.name.take(1).uppercase(),
            color = androidx.compose.ui.graphics.Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
fun IdealScale(band: dev.anxkhn.localscale.domain.IdealBand, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ideal for this age  ${band.idealLabel}", style = MaterialTheme.typography.titleMedium)
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val w = size.width
            val h = size.height
            val span = (band.max - band.min).takeIf { it > 0 } ?: 1.0
            fun x(v: Double) = (((v - band.min) / span).toFloat().coerceIn(0f, 1f)) * w
            drawRoundRect(track, Offset(0f, h / 2 - 6), androidx.compose.ui.geometry.Size(w, 12f), androidx.compose.ui.geometry.CornerRadius(6f, 6f))
            val left = x(band.idealLow)
            val right = x(band.idealHigh)
            drawRoundRect(accent.copy(alpha = 0.35f), Offset(left, h / 2 - 6), androidx.compose.ui.geometry.Size((right - left).coerceAtLeast(8f), 12f), androidx.compose.ui.geometry.CornerRadius(6f, 6f))
            val cx = x(band.current)
            drawCircle(accent, 10f, Offset(cx, h / 2))
            drawCircle(androidx.compose.ui.graphics.Color.White, 4f, Offset(cx, h / 2))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("%.0f%s".format(band.min, band.unit), style = MaterialTheme.typography.labelLarge, color = ink)
            Text("you  %.1f%s".format(band.current, band.unit), style = MaterialTheme.typography.labelLarge, color = accent)
            Text("%.0f%s".format(band.max, band.unit), style = MaterialTheme.typography.labelLarge, color = ink)
        }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = modifier.padding(bottom = 8.dp))
}

@Composable
fun PrimaryCta(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
    ) { Text(text) }
}

@Composable
fun statusColor(tone: MetricTone): Color = when (tone) {
    MetricTone.Good -> Color(0xFF1B7A4A)
    MetricTone.Warn -> Color(0xFFB86A12)
    MetricTone.Bad -> Color(0xFFB3261E)
    MetricTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    tone: MetricTone? = null,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium)
            if (hint != null) {
                Spacer(Modifier.height(4.dp))
                Text(hint, style = MaterialTheme.typography.bodyMedium, color = tone?.let { statusColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun MetricGrid(
    tiles: List<MetricTileData>,
    modifier: Modifier = Modifier,
    onTile: ((MetricTileData) -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    MetricTile(
                        label = tile.title,
                        value = tile.value,
                        hint = tile.status?.label,
                        tone = tile.status?.tone,
                        modifier = Modifier.weight(1f),
                        onClick = onTile?.let { { it(tile) } },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(modifier.height(56.dp).fillMaxWidth()) {
        if (values.size < 2) {
            drawLine(track, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f)
            return@Canvas
        }
        val min = values.min()
        val max = values.max()
        val span = (max - min).takeIf { it > 0.01 } ?: 1.0
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - ((v - min) / span * size.height).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}

@Composable
fun MeasurementRow(item: MeasurementEntity, unit: WeightUnit, onClick: () -> Unit = {}) {
    val fmt = SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault())
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(MetricMath.formatWeight(item.weightKg, unit), style = MaterialTheme.typography.titleMedium)
                Text(fmt.format(Date(item.takenAt)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                item.note?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                item.bodyFatPercent?.let {
                    Text("%.1f%% fat".format(it), style = MaterialTheme.typography.bodyMedium)
                }
                item.bmi?.let {
                    Text("BMI %.1f".format(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
