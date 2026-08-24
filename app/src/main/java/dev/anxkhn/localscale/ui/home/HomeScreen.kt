package dev.anxkhn.localscale.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.data.model.ProfileEntity
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.ReadingReport
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.MeasurementRow
import dev.anxkhn.localscale.ui.components.MetricGrid
import dev.anxkhn.localscale.ui.components.ProfileDot
import dev.anxkhn.localscale.ui.components.Sparkline
import dev.anxkhn.localscale.ui.profiles.ProfileEditor

@Composable
fun HomeScreen(state: HomeState, vm: AppViewModel, onWeigh: () -> Unit) {
    val unit = state.settings.weightUnit
    val latest = state.latest
    val previous = state.history.getOrNull(1)
    var adding by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Who is this for?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            state.profiles.forEach { profile ->
                ProfileBubble(
                    profile = profile,
                    selected = profile.id == state.active?.id,
                    onClick = { vm.selectProfile(profile.id) },
                )
            }
            if (state.profiles.size < 8) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { adding = true }
                        .padding(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add person")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Add", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (adding) {
            ProfileEditor(
                existing = null,
                onDismiss = { adding = false },
                onSave = { n, s, b, h, m, g, c ->
                    vm.saveProfile(null, n, s, b, h, m, g, c)
                    adding = false
                },
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(state.active?.name ?: "You", style = MaterialTheme.typography.headlineMedium)
        if (latest == null) {
            Spacer(Modifier.height(8.dp))
            Text("No weigh-ins for this person yet.", color = MaterialTheme.colorScheme.onSurface)
        } else {
            Spacer(Modifier.height(4.dp))
            Text(MetricMath.formatWeight(latest.weightKg, unit), style = MaterialTheme.typography.displayLarge)
            previous?.let {
                val delta = latest.weightKg - it.weightKg
                Text(
                    if (delta == 0.0) "Same as last time" else "${MetricMath.formatSignedKg(delta, unit)} since last",
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(16.dp))
            Sparkline(state.history.take(14).reversed().map { it.weightKg })
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = onWeigh, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Weigh ${state.active?.name ?: "now"}")
        }
        if (latest != null && state.active != null) {
            Spacer(Modifier.height(24.dp))
            MetricGrid(
                ReadingReport.build(
                    weightKg = latest.weightKg,
                    sex = state.active.sex,
                    age = MetricMath.ageFromBirthday(state.active.birthdayEpochDay, latest.takenAt),
                    heightCm = state.active.heightCm,
                    composition = latest.composition,
                    heartRate = latest.heartRate,
                    impedance = latest.impedance,
                    unit = unit,
                ).tiles.take(4),
            )
        }
        if (state.history.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text("Recent for ${state.active?.name ?: "you"}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.history.take(5).forEach { MeasurementRow(it, unit) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileBubble(profile: ProfileEntity, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(4.dp),
    ) {
        ProfileDot(
            profile = profile,
            size = 72,
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .border(if (selected) 3.dp else 1.dp, ring, CircleShape)
                .padding(4.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            profile.name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
