package dev.anxkhn.localscale.ui.weigh

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anxkhn.localscale.ble.FoundScale
import dev.anxkhn.localscale.ble.LinkPhase
import dev.anxkhn.localscale.domain.JinghuaweiAlgorithm
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.ReadingReport
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.MetricGrid

@Composable
fun WeighScreen(state: HomeState, vm: AppViewModel, onDone: () -> Unit = {}) {
    val scanError by vm.scanError.collectAsStateWithLifecycle()
    val permissions = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        add(Manifest.permission.ACCESS_FINE_LOCATION)
    }.toTypedArray()
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.startScan()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val ok = granted[Manifest.permission.BLUETOOTH_SCAN] != false &&
            granted[Manifest.permission.BLUETOOTH_CONNECT] != false
        if (ok) {
            if (vm.bluetoothOn()) vm.startScan()
            else enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } else {
            vm.scanError.value = "Bluetooth permission denied."
        }
    }

    val beginScan = { launcher.launch(permissions) }
    LaunchedEffect(Unit) { beginScan() }

    val session = state.session
    val unit = state.settings.weightUnit
    val weight = session.stableWeightKg ?: session.liveWeightKg
    val profile = state.active
    val age = profile?.let { MetricMath.ageFromBirthday(it.birthdayEpochDay) } ?: 0
    val composition = session.composition ?: if (session.adc != null && weight != null && profile != null) {
        JinghuaweiAlgorithm.calculate(weight, session.adc, profile.sex, age, profile.heightCm)
    } else null
    val searching = session.phase == LinkPhase.Idle || session.phase == LinkPhase.Failed

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Weigh-in", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Saving to ${state.active?.name ?: "the selected person"}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            when {
                weight != null -> session.status
                state.found.isNotEmpty() -> "Tap your scale to connect."
                state.scanning -> "Step on the scale barefoot. It only advertises for a few seconds."
                else -> "Find the scale, then step on it."
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
        scanError?.takeIf { !it.contains("cancelled", ignoreCase = true) }?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        session.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (weight != null && weight in 5.0..250.0) {
            Text(MetricMath.formatWeight(weight, unit), style = MaterialTheme.typography.displayLarge)
        }

        if (session.phase == LinkPhase.Connecting || session.phase == LinkPhase.Discovering ||
            session.phase == LinkPhase.Handshaking || session.phase == LinkPhase.Measuring
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(session.status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = vm::disconnect, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }

        if (searching) {
            if (state.scanning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.found.isNotEmpty()) {
                Text("Found", style = MaterialTheme.typography.titleMedium)
                state.found.forEach { scale ->
                    DeviceCard(scale) { vm.connect(scale) }
                }
            }
            Button(onClick = beginScan, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (state.scanning) "Listening…" else "Listen again")
            }
        }

        if (session.phase == LinkPhase.Done) {
            if (weight != null && profile != null) {
                MetricGrid(
                    ReadingReport.build(
                        weightKg = weight,
                        sex = profile.sex,
                        age = age,
                        heightCm = profile.heightCm,
                        composition = composition,
                        heartRate = session.heartRate,
                        impedance = session.adc,
                        unit = unit,
                    ).tiles,
                )
            }
            OutlinedButton(onClick = { vm.disconnect(); beginScan() }, modifier = Modifier.fillMaxWidth()) {
                Text("Weigh again")
            }
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Back to ${state.active?.name ?: "home"}")
            }
        } else if (searching) {
            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text("Back to home")
            }
        }
    }
}

@Composable
private fun DeviceCard(scale: FoundScale, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(scale.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                buildString {
                    append(if (scale.broadcast) "Broadcast scale" else "Connect scale")
                    append("  ·  ${scale.rssi} dBm")
                    scale.reading?.let { append("  ·  ${"%.1f".format(it.weightKg)} kg") }
                },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
