package dev.anxkhn.localscale.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.anxkhn.localscale.domain.HeightUnit
import dev.anxkhn.localscale.domain.MetricMath

@Composable
fun HeightFields(
    heightCm: Int,
    onHeightCm: (Int) -> Unit,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
    initialUnit: HeightUnit = HeightUnit.Cm,
) {
    var unit by remember { mutableStateOf(initialUnit) }
    val (feet, inches) = MetricMath.cmToFeetInches(heightCm)
    var cmText by remember { mutableStateOf(if (heightCm == 0) "" else heightCm.toString()) }
    var ftText by remember { mutableStateOf(feet.toString()) }
    var inText by remember { mutableStateOf(inches.toString()) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = unit == HeightUnit.Cm,
            onClick = {
                unit = HeightUnit.Cm
                cmText = heightCm.toString()
            },
            label = { Text("cm") },
        )
        FilterChip(
            selected = unit == HeightUnit.FtIn,
            onClick = {
                unit = HeightUnit.FtIn
                val (f, i) = MetricMath.cmToFeetInches(heightCm)
                ftText = f.toString()
                inText = i.toString()
            },
            label = { Text("ft / in") },
        )
    }
    if (unit == HeightUnit.Cm) {
        OutlinedTextField(
            value = cmText,
            onValueChange = { raw ->
                cmText = raw.filter(Char::isDigit).take(3)
                cmText.toIntOrNull()?.takeIf { it in 80..250 }?.let(onHeightCm)
            },
            label = { Text("Height") },
            suffix = { Text("cm") },
            singleLine = true,
            colors = colors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = ftText,
                onValueChange = { raw ->
                    ftText = raw.filter(Char::isDigit).take(1)
                    val ft = ftText.toIntOrNull() ?: return@OutlinedTextField
                    val inch = inText.toIntOrNull() ?: inches
                    if (ft in 3..8) onHeightCm(MetricMath.feetInchesToCm(ft, inch.coerceIn(0, 11)))
                },
                label = { Text("Feet") },
                suffix = { Text("ft") },
                singleLine = true,
                colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = inText,
                onValueChange = { raw ->
                    inText = raw.filter(Char::isDigit).take(2)
                    val inch = inText.toIntOrNull() ?: return@OutlinedTextField
                    val ft = ftText.toIntOrNull() ?: feet
                    if (inch in 0..11) onHeightCm(MetricMath.feetInchesToCm(ft.coerceIn(3, 8), inch))
                },
                label = { Text("Inches") },
                suffix = { Text("in") },
                singleLine = true,
                colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
