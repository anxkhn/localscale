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
) {
    var unit by remember { mutableStateOf(HeightUnit.Cm) }
    val (feet, inches) = MetricMath.cmToFeetInches(heightCm)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = unit == HeightUnit.Cm, onClick = { unit = HeightUnit.Cm }, label = { Text("cm") })
        FilterChip(selected = unit == HeightUnit.FtIn, onClick = { unit = HeightUnit.FtIn }, label = { Text("ft / in") })
    }
    if (unit == HeightUnit.Cm) {
        OutlinedTextField(
            value = if (heightCm == 0) "" else heightCm.toString(),
            onValueChange = { onHeightCm(it.filter(Char::isDigit).take(3).toIntOrNull()?.coerceIn(80, 250) ?: heightCm) },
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
                value = feet.toString(),
                onValueChange = {
                    val ft = it.filter(Char::isDigit).take(1).toIntOrNull() ?: feet
                    onHeightCm(MetricMath.feetInchesToCm(ft.coerceIn(3, 8), inches))
                },
                label = { Text("Feet") },
                suffix = { Text("ft") },
                singleLine = true,
                colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = inches.toString(),
                onValueChange = {
                    val inch = it.filter(Char::isDigit).take(2).toIntOrNull() ?: inches
                    onHeightCm(MetricMath.feetInchesToCm(feet, inch.coerceIn(0, 11)))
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
