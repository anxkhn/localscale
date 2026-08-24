package dev.anxkhn.localscale.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.ReadingReport
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.MeasurementRow
import dev.anxkhn.localscale.ui.components.MetricGrid
import dev.anxkhn.localscale.ui.components.Sparkline

private enum class Range(val label: String, val days: Long?) {
    W("1W", 7), M("1M", 30), Q("3M", 90), Y("1Y", 365), All("All", null),
}

private enum class Metric(val label: String) {
    Weight("Weight"), Fat("Fat"), Muscle("Muscle"), Water("Water"), Bmi("BMI"),
}

@Composable
fun HistoryScreen(state: HomeState, vm: AppViewModel) {
    var range by remember { mutableStateOf(Range.M) }
    var metric by remember { mutableStateOf(Metric.Weight) }
    var selected by remember { mutableStateOf<MeasurementEntity?>(null) }
    val cutoff = range.days?.let { System.currentTimeMillis() - it * 86_400_000 }
    val items = state.history.filter { cutoff == null || it.takenAt >= cutoff }
    val series = items.reversed().mapNotNull {
        when (metric) {
            Metric.Weight -> it.weightKg
            Metric.Fat -> it.bodyFatPercent
            Metric.Muscle -> it.musclePercent
            Metric.Water -> it.waterPercent
            Metric.Bmi -> it.bmi
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("History", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Range.entries.forEach {
                FilterChip(selected = range == it, onClick = { range = it }, label = { Text(it.label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric.entries.forEach {
                FilterChip(selected = metric == it, onClick = { metric = it }, label = { Text(it.label) })
            }
        }
        Spacer(Modifier.height(16.dp))
        if (series.size >= 2) Sparkline(series, Modifier.fillMaxWidth().height(120.dp))
        else Text("Not enough points for a chart yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { item ->
                MeasurementRow(item, state.settings.weightUnit) { selected = item }
            }
        }
    }
    selected?.let { item ->
        val profile = state.active
        val report = if (profile != null) {
            ReadingReport.build(
                weightKg = item.weightKg,
                sex = profile.sex,
                age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, item.takenAt),
                heightCm = profile.heightCm,
                composition = item.composition,
                heartRate = item.heartRate,
                impedance = item.impedance,
                unit = state.settings.weightUnit,
            )
        } else null
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(MetricMath.formatWeight(item.weightKg, state.settings.weightUnit)) },
            text = {
                if (report != null) {
                    Column(Modifier.fillMaxWidth()) {
                        MetricGrid(report.tiles)
                        Spacer(Modifier.height(12.dp))
                        Text(report.disclaimer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
            dismissButton = {
                TextButton(onClick = { vm.deleteMeasurement(item); selected = null }) { Text("Delete") }
            },
        )
    }
}
