package dev.anxkhn.localscale.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.ReadingReport
import dev.anxkhn.localscale.domain.ReferenceRanges
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.IdealScale
import dev.anxkhn.localscale.ui.components.MetricGrid
import dev.anxkhn.localscale.ui.components.statusColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingScreen(
    measurementId: Long,
    state: HomeState,
    vm: AppViewModel,
    onBack: () -> Unit,
    onMetric: (String) -> Unit,
) {
    var item by remember { mutableStateOf<MeasurementEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(measurementId) {
        item = vm.measurement(measurementId)
        loaded = true
    }
    val reading = item ?: state.history.firstOrNull { it.id == measurementId }
    val profile = state.active
    if (reading == null || profile == null) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(profile?.name ?: "Reading") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
            if (loaded || profile == null) {
                Text("That reading is gone.", modifier = Modifier.padding(20.dp))
            }
        }
        return
    }
    val report = ReadingReport.build(
        weightKg = reading.weightKg,
        sex = profile.sex,
        age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, reading.takenAt),
        heightCm = profile.heightCm,
        composition = reading.composition,
        heartRate = reading.heartRate,
        impedance = reading.impedance,
        unit = state.settings.weightUnit,
    )
    val whenFmt = remember { SimpleDateFormat("EEE d MMM yyyy · HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(profile.name) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(MetricMath.formatWeight(reading.weightKg, state.settings.weightUnit), style = MaterialTheme.typography.displayLarge)
            Text(whenFmt.format(Date(reading.takenAt)), color = MaterialTheme.colorScheme.onSurface)
            reading.note?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }
            Text("Tap a tile for the range and what it means.", color = MaterialTheme.colorScheme.onSurface)
            MetricGrid(report.tiles, Modifier.fillMaxWidth()) { onMetric(it.id) }
            Text(report.disclaimer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = { vm.deleteMeasurement(reading); onBack() }) { Text("Delete this reading") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricScreen(
    measurementId: Long,
    metricId: String,
    state: HomeState,
    vm: AppViewModel,
    onBack: () -> Unit,
) {
    var item by remember { mutableStateOf<MeasurementEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(measurementId) {
        item = vm.measurement(measurementId)
        loaded = true
    }
    val reading = item ?: state.history.firstOrNull { it.id == measurementId }
    val profile = state.active
    if (reading == null || profile == null) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Detail") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
            if (loaded || profile == null) {
                Text("Missing reading.", modifier = Modifier.padding(20.dp))
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Detail") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            },
        )
        val report = ReadingReport.build(
            weightKg = reading.weightKg,
            sex = profile.sex,
            age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, reading.takenAt),
            heightCm = profile.heightCm,
            composition = reading.composition,
            heartRate = reading.heartRate,
            impedance = reading.impedance,
            unit = state.settings.weightUnit,
        )
        val tile = report.tiles.firstOrNull { it.id == metricId }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(tile?.title ?: metricId, style = MaterialTheme.typography.headlineMedium)
            Text(tile?.value ?: "—", style = MaterialTheme.typography.displayLarge)
            tile?.status?.let {
                Text(it.label, color = statusColor(it.tone), style = MaterialTheme.typography.titleMedium)
            }
            val age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, reading.takenAt)
            val current = when (metricId) {
                "weight" -> reading.weightKg
                "bmi" -> reading.bmi
                "fat" -> reading.bodyFatPercent
                "muscle" -> reading.musclePercent
                "water" -> reading.waterPercent
                "bone" -> reading.boneMassKg
                "protein" -> reading.proteinPercent
                "visceral" -> reading.visceralFat?.toDouble()
                "subcut" -> reading.subcutaneousFatPercent
                "bmr" -> reading.bmrKcal?.toDouble()
                "index" -> {
                    val ideal = ReferenceRanges.idealWeightKg(profile.heightCm)
                    if (ideal > 0) reading.weightKg / ideal * 100 else null
                }
                else -> null
            }
            current?.let { value ->
                ReadingReport.band(metricId, value, profile.sex, age, profile.heightCm, reading.weightKg)?.let { band ->
                    IdealScale(band, tone = tile?.status?.tone)
                }
            }
            val copy = ReadingReport.copy(metricId, profile.sex, profile.heightCm, age)
            Text(copy.range, style = MaterialTheme.typography.bodyLarge)
            Text(copy.meaning, style = MaterialTheme.typography.bodyLarge)
            Text(copy.ifOff, style = MaterialTheme.typography.bodyLarge)
            Text(copy.tryThis, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
