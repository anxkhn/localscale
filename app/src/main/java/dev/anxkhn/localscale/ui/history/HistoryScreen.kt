package dev.anxkhn.localscale.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.MeasurementRow
import dev.anxkhn.localscale.ui.components.Sparkline

private enum class Range(val label: String, val days: Long?) {
    W("1W", 7), M("1M", 30), Q("3M", 90), Y("1Y", 365), All("All", null),
}

private enum class Metric(val label: String) {
    Weight("Weight"), Fat("Fat"), Muscle("Muscle"), Water("Water"), Bmi("BMI"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(state: HomeState, vm: AppViewModel, onOpen: (Long) -> Unit = {}) {
    var range by remember { mutableStateOf(Range.M) }
    var metric by remember { mutableStateOf(Metric.Weight) }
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
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text("History", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Range.entries.forEach {
                FilterChip(selected = range == it, onClick = { range = it }, label = { Text(it.label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric.entries.forEach {
                FilterChip(selected = metric == it, onClick = { metric = it }, label = { Text(it.label) })
            }
        }
        Spacer(Modifier.height(16.dp))
        if (series.size >= 2) Sparkline(series, Modifier.fillMaxWidth().height(120.dp))
        else Text(
            if (items.isEmpty()) "No saved readings for ${state.active?.name ?: "this person"} yet."
            else "Save one more reading to see a chart.",
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { item ->
                MeasurementRow(item, state.settings.weightUnit) { onOpen(item.id) }
            }
        }
    }
}
