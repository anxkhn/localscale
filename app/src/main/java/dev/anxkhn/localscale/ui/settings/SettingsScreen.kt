package dev.anxkhn.localscale.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.domain.HeightUnit
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.WeightUnit
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.HomeState
import kotlinx.coroutines.launch
import java.nio.charset.Charset

@Composable
fun SettingsScreen(state: HomeState, vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var manual by remember { mutableStateOf(false) }
    var weightText by remember { mutableStateOf("") }
    var exportCsv by remember { mutableStateOf(false) }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val body = if (exportCsv) vm.exportCsv() else vm.exportJson()
            context.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray(Charset.forName("UTF-8"))) }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Text("Weight unit", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(WeightUnit.Kg, WeightUnit.Lb, WeightUnit.StLb).forEach {
                FilterChip(selected = state.settings.weightUnit == it, onClick = { vm.setUnit(it) }, label = { Text(it.label) })
            }
        }
        Text("Height unit", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.settings.heightUnit == HeightUnit.Cm, onClick = { vm.setHeightUnit(HeightUnit.Cm) }, label = { Text("cm") })
            FilterChip(selected = state.settings.heightUnit == HeightUnit.FtIn, onClick = { vm.setHeightUnit(HeightUnit.FtIn) }, label = { Text("ft/in") })
        }
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (id, label) ->
                FilterChip(selected = state.settings.theme == id, onClick = { vm.setTheme(id) }, label = { Text(label) })
            }
        }
        Text("Scale", style = MaterialTheme.typography.titleMedium)
        Text(
            if (state.settings.pairedAddress.isBlank()) "No scale remembered"
            else "${state.settings.pairedName.ifBlank { "AiLink" }}\n${state.settings.pairedAddress}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.settings.pairedAddress.isNotBlank()) {
            OutlinedButton(onClick = vm::forgetScale) { Text("Forget scale") }
        }
        Text("Data", style = MaterialTheme.typography.titleMedium)
        Text("Everything lives in a local Room database. Export writes a file you pick. No account, no network permission.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { exportCsv = false; createDoc.launch("localscale-backup.json") }, modifier = Modifier.fillMaxWidth()) {
            Text("Export backup JSON")
        }
        OutlinedButton(onClick = { exportCsv = true; createDoc.launch("localscale-history.csv") }, modifier = Modifier.fillMaxWidth()) {
            Text("Export CSV")
        }
        OutlinedButton(onClick = { manual = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Add manual weigh-in")
        }
        Text("About", style = MaterialTheme.typography.titleMedium)
        Text(
            "LocalScale 1.0 talks to Elink/AiLink 4-electrode scales (Healthgenie HB-411). Handshake and A7 XOR use Elink’s published native library. Body composition uses the open Jinghuawei formulas when the scale only sends weight + impedance.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/elinkthings/AiLinkSecretFlutter")),
                )
            },
        ) { Text("Protocol source") }
    }

    if (manual) {
        val unit = state.settings.weightUnit
        val entryUnit = if (unit == WeightUnit.StLb) WeightUnit.Lb else unit
        AlertDialog(
            onDismissRequest = { manual = false },
            title = { Text("Manual weigh-in") },
            text = {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("Weight (${entryUnit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    weightText.toDoubleOrNull()?.let { raw ->
                        val kg = MetricMath.displayToKg(raw, entryUnit)
                        if (kg in 5.0..250.0) vm.addManual(kg, null)
                    }
                    manual = false
                    weightText = ""
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { manual = false }) { Text("Cancel") } },
        )
    }
}
