package dev.anxkhn.localscale.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.data.model.ProfileEntity
import dev.anxkhn.localscale.domain.HeightUnit
import dev.anxkhn.localscale.domain.Sex
import dev.anxkhn.localscale.domain.UserMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditor(
    existing: ProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (String, Sex, Long, Int, UserMode, Double?, Int) -> Unit,
    heightUnit: HeightUnit = HeightUnit.Cm,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sex by remember { mutableStateOf(existing?.sex ?: Sex.Male) }
    var heightCm by remember { mutableStateOf(existing?.heightCm ?: 170) }
    var birthday by remember {
        mutableStateOf(existing?.let { LocalDate.ofEpochDay(it.birthdayEpochDay) } ?: LocalDate.of(1995, 6, 15))
    }
    var mode by remember { mutableStateOf(existing?.mode ?: UserMode.Ordinary) }
    var goal by remember { mutableStateOf(existing?.goalWeightKg?.toString().orEmpty()) }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: 0) }
    var showDate by remember { mutableStateOf(false) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurface,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New person" else existing.name) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Sex", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sex == Sex.Male, onClick = { sex = Sex.Male }, label = { Text("Man") })
                    FilterChip(selected = sex == Sex.Female, onClick = { sex = Sex.Female }, label = { Text("Woman") })
                }
                HeightFields(heightCm = heightCm, onHeightCm = { heightCm = it }, colors = fieldColors, initialUnit = heightUnit)
                Text("Birthday", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showDate = true }) { Text(birthday.format(dateFmt)) }
                Text("Mode", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == UserMode.Ordinary, onClick = { mode = UserMode.Ordinary }, label = { Text("Usual") })
                    FilterChip(selected = mode == UserMode.Athlete, onClick = { mode = UserMode.Athlete }, label = { Text("Athlete") })
                    FilterChip(selected = mode == UserMode.Pregnant, onClick = { mode = UserMode.Pregnant }, label = { Text("Pregnant") })
                }
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Goal weight") },
                    suffix = { Text("kg, optional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(name.ifBlank { "Me" }, sex, birthday.toEpochDay(), heightCm, mode, goal.toDoubleOrNull(), color)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    if (showDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = birthday.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1920..LocalDate.now().year,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        birthday = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDate = false
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = picker) }
    }
}
