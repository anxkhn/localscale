package dev.anxkhn.localscale.domain

import kotlin.math.abs
import kotlin.math.roundToInt

enum class Sex(val protocol: Int) {
    Female(0),
    Male(1);

    companion object {
        fun fromProtocol(value: Int) = if (value == 1) Male else Female
    }
}

enum class UserMode(val protocol: Int) {
    Ordinary(0),
    Athlete(1),
    Pregnant(2);

    companion object {
        fun fromProtocol(value: Int) = entries.firstOrNull { it.protocol == value } ?: Ordinary
    }
}

enum class WeightUnit(val protocol: Int, val label: String) {
    Kg(0, "kg"),
    Jin(1, "jin"),
    StLb(4, "st"),
    Lb(6, "lb");

    companion object {
        fun fromProtocol(value: Int) = entries.firstOrNull { it.protocol == value } ?: Kg
    }
}

enum class HeightUnit { Cm, FtIn }

enum class WeighContext(val label: String) {
    AfterToilet("After toilet"),
    AfterLunch("After lunch"),
    AfterDinner("After dinner"),
    BeforeBed("Before bed"),
}

enum class ObesityLevel(val label: String) {
    Underweight("Underweight"),
    Thin("Lean"),
    Standard("Standard"),
    Biased("Slightly high"),
    Overweight("Overweight"),
}

data class BodyComposition(
    val bmi: Double,
    val bodyFatPercent: Double,
    val subcutaneousFatPercent: Double,
    val visceralFat: Int,
    val musclePercent: Double,
    val bmrKcal: Int,
    val boneMassKg: Double,
    val waterPercent: Double,
    val bodyAge: Int,
    val proteinPercent: Double,
) {
    fun fatMassKg(weightKg: Double) = weightKg * bodyFatPercent / 100.0
    fun leanMassKg(weightKg: Double) = weightKg - fatMassKg(weightKg)
    fun muscleMassKg(weightKg: Double) = weightKg * musclePercent / 100.0
    fun proteinMassKg(weightKg: Double) = weightKg * proteinPercent / 100.0
}

data class DerivedMetrics(
    val standardWeightKg: Double,
    val weightControlKg: Double,
    val fatMassKg: Double,
    val leanMassKg: Double,
    val muscleMassKg: Double,
    val proteinMassKg: Double,
    val obesity: ObesityLevel,
)

object MetricMath {
    fun bmi(weightKg: Double, heightCm: Int): Double {
        val h = heightCm / 100.0
        if (h <= 0) return 0.0
        return weightKg / (h * h)
    }

    fun standardWeightKg(sex: Sex, heightCm: Int): Double {
        return ReferenceRanges.idealWeightKg(heightCm)
    }

    fun obesity(weightKg: Double, sex: Sex, heightCm: Int): ObesityLevel {
        val standard = standardWeightKg(sex, heightCm)
        if (standard <= 0) return ObesityLevel.Standard
        val ratio = (weightKg - standard) / standard
        return when {
            ratio < -0.2 -> ObesityLevel.Underweight
            ratio < -0.1 -> ObesityLevel.Thin
            ratio <= 0.1 -> ObesityLevel.Standard
            ratio <= 0.2 -> ObesityLevel.Biased
            else -> ObesityLevel.Overweight
        }
    }

    fun derived(weightKg: Double, sex: Sex, heightCm: Int, composition: BodyComposition): DerivedMetrics {
        val standard = standardWeightKg(sex, heightCm)
        return DerivedMetrics(
            standardWeightKg = standard,
            weightControlKg = weightKg - standard,
            fatMassKg = composition.fatMassKg(weightKg),
            leanMassKg = composition.leanMassKg(weightKg),
            muscleMassKg = composition.muscleMassKg(weightKg),
            proteinMassKg = composition.proteinMassKg(weightKg),
            obesity = obesity(weightKg, sex, heightCm),
        )
    }

    fun kgToDisplay(kg: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.Kg -> kg
        WeightUnit.Jin -> kg * 2.0
        WeightUnit.Lb -> kg * 2.2046226218
        WeightUnit.StLb -> kg * 2.2046226218
    }

    fun displayToKg(value: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.Kg -> value
        WeightUnit.Jin -> value / 2.0
        WeightUnit.Lb -> value / 2.2046226218
        WeightUnit.StLb -> value / 2.2046226218
    }

    fun formatWeight(kg: Double, unit: WeightUnit): String {
        return when (unit) {
            WeightUnit.Kg -> "%.1f kg".format(kg)
            WeightUnit.Jin -> "%.1f jin".format(kg * 2.0)
            WeightUnit.Lb -> "%.1f lb".format(kg * 2.2046226218)
            WeightUnit.StLb -> {
                val totalLb = kg * 2.2046226218
                val st = (totalLb / 14).toInt()
                val lb = totalLb - st * 14
                "%dst %.1flb".format(st, lb)
            }
        }
    }

    fun formatSignedKg(kg: Double, unit: WeightUnit): String {
        val display = kgToDisplay(kg, unit)
        val sign = if (display > 0) "+" else if (display < 0) "−" else ""
        val suffix = if (unit == WeightUnit.StLb) "lb" else unit.label
        return "%s%.1f %s".format(sign, abs(display), suffix)
    }

    fun ageFromBirthday(birthdayEpochDay: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val birth = java.time.LocalDate.ofEpochDay(birthdayEpochDay)
        return java.time.Period.between(birth, now).years.coerceIn(0, 120)
    }

    fun oneDecimal(value: Double): Double = kotlin.math.floor(value * 10.0) / 10.0
    fun oneDecimalUp(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    fun cmToFeetInches(cm: Int): Pair<Int, Int> {
        val totalIn = (cm / 2.54).roundToInt().coerceAtLeast(0)
        return (totalIn / 12) to (totalIn % 12)
    }

    fun feetInchesToCm(feet: Int, inches: Int): Int {
        return ((feet * 12 + inches.coerceIn(0, 11)) * 2.54).roundToInt().coerceIn(80, 250)
    }
}
