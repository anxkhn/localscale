package dev.anxkhn.localscale.ui.weigh

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anxkhn.localscale.ble.FoundScale
import dev.anxkhn.localscale.ble.LinkPhase
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.WeighContext
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import dev.anxkhn.localscale.ui.components.PrimaryCta
import dev.anxkhn.localscale.ui.components.TinyChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeighScreen(
    state: HomeState,
    vm: AppViewModel,
    onDone: () -> Unit = {},
    onSaved: (Long) -> Unit = {},
) {
    val scanError by vm.scanError.collectAsStateWithLifecycle()
    val pending by vm.pendingWeigh.collectAsStateWithLifecycle()
    val saved by vm.lastSaveMessage.collectAsStateWithLifecycle()
    var context by remember { mutableStateOf<WeighContext?>(null) }
    val permissions = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }.toTypedArray()
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.startScan()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val ok = if (Build.VERSION.SDK_INT >= 31) {
            granted[Manifest.permission.BLUETOOTH_SCAN] == true &&
                granted[Manifest.permission.BLUETOOTH_CONNECT] == true
        } else {
            granted[Manifest.permission.ACCESS_FINE_LOCATION] == true
        }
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
    val weight = pending?.weightKg ?: session.stableWeightKg ?: session.liveWeightKg
    val canSave = weight != null && weight in 5.0..250.0
    val searching = session.phase == LinkPhase.Idle || session.phase == LinkPhase.Failed

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Weigh-in", style = MaterialTheme.typography.headlineMedium)
        Text(
            "For ${state.active?.name ?: "the selected person"}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            when {
                saved != null -> saved!!
                canSave -> "Got a reading. Tag it if you want, then save."
                state.found.isNotEmpty() -> "Tap the scale if it appears, or just stay on it."
                state.scanning -> "Step on the scale barefoot."
                else -> "Listen, then step on the scale."
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
        scanError?.takeIf { !it.contains("cancelled", ignoreCase = true) }?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        if (canSave) {
            Text(MetricMath.formatWeight(weight!!, unit), style = MaterialTheme.typography.displayLarge)
            Text("Optional", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeighContext.entries.forEach { tag ->
                    TinyChip(
                        label = tag.label,
                        selected = context == tag,
                        onClick = { context = if (context == tag) null else tag },
                    )
                }
            }
            PrimaryCta("Save to ${state.active?.name ?: "profile"}") {
                vm.savePending(context?.label) { id -> onSaved(id) }
            }
        }

        if (state.scanning && !canSave) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        if (searching && !canSave) {
            if (state.found.isNotEmpty()) {
                Text("Found", style = MaterialTheme.typography.titleMedium)
                state.found.forEach { scale ->
                    DeviceCard(scale) { vm.connect(scale) }
                }
            }
            PrimaryCta(if (state.scanning) "Listening…" else "Listen again", onClick = beginScan)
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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(scale.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                buildString {
                    append(if (scale.broadcast) "Broadcast scale" else "Connect scale")
                    scale.reading?.let { append("  ·  ${"%.1f".format(it.weightKg)} kg") }
                },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
