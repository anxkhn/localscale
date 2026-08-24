package dev.anxkhn.localscale.domain

import kotlin.math.abs
import kotlin.math.roundToInt

enum class MetricTone { Good, Warn, Bad, Neutral }

data class MetricStatus(
    val label: String,
    val tone: MetricTone,
    val detail: String? = null,
)

data class MetricTileData(
    val id: String,
    val title: String,
    val value: String,
    val status: MetricStatus?,
    val source: MetricSource,
)

enum class MetricSource { Scale, Profile, Derived }

/**
 * Cutoffs used for labels only. They do not change the numbers.
 *
 * BMI: WHO Asian adult cutoffs (WHO Expert Consultation 2004; still used
 * by ICMR / Indian clinical practice). South Asian risk rises below the
 * global 25/30 lines.
 *
 * Body fat: ACE / ACSM adult categories by sex.
 *
 * Water: typical BIA adult TBW bands (ACSM; ~60% men / ~50–55% women,
 * falling with age and adiposity).
 *
 * Visceral index: consumer BIA convention (Tanita-style 1–59). Not a WHO
 * measure.
 *
 * Ideal weight: BMI 22 × height² (often cited as the mid-normal target,
 * including in East/South Asian guidance). Mifflin–St Jeor (1990; AND
 * still prefers it over Harris–Benedict) is the BMR comparison.
 *
 * Muscle %, bone kg, protein %, body age: scale estimates. Bands are
 * typical BIA ranges, not DXA diagnosis.
 */
data class MetricCopy(
    val range: String,
    val meaning: String,
    val ifOff: String,
    val tryThis: String,
)

data class IdealBand(
    val min: Double,
    val idealLow: Double,
    val idealHigh: Double,
    val max: Double,
    val unit: String,
    val current: Double,
    val idealLabel: String,
)

object ReferenceRanges {

    fun idealWeightKg(heightCm: Int): Double {
        val h = heightCm / 100.0
        return 22.0 * h * h
    }

    fun mifflinStJeor(weightKg: Double, heightCm: Int, age: Int, sex: Sex): Int {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age
        return (if (sex == Sex.Male) base + 5 else base - 161).roundToInt()
    }

    fun bmi(value: Double): MetricStatus = when {
        value < 18.5 -> MetricStatus("Underweight", MetricTone.Warn, "WHO Asian < 18.5")
        value < 23.0 -> MetricStatus("Standard", MetricTone.Good, "WHO Asian 18.5–22.9")
        value < 25.0 -> MetricStatus("Overweight", MetricTone.Warn, "WHO Asian 23–24.9")
        value < 30.0 -> MetricStatus("Obese I", MetricTone.Bad, "WHO Asian 25–29.9")
        else -> MetricStatus("Obese II+", MetricTone.Bad, "WHO Asian ≥ 30")
    }

    fun weightVsIdeal(weightKg: Double, heightCm: Int): MetricStatus {
        val ideal = idealWeightKg(heightCm)
        if (ideal <= 0) return MetricStatus("—", MetricTone.Neutral)
        val ratio = weightKg / ideal
        return when {
            ratio < 0.90 -> MetricStatus("Below target", MetricTone.Warn)
            ratio <= 1.10 -> MetricStatus("Near target", MetricTone.Good)
            ratio <= 1.20 -> MetricStatus("Above target", MetricTone.Warn)
            else -> MetricStatus("Well above target", MetricTone.Bad)
        }
    }

    fun bodyFat(percent: Double, sex: Sex): MetricStatus {
        return if (sex == Sex.Male) {
            when {
                percent < 6 -> MetricStatus("Essential", MetricTone.Warn, "ACE men < 6%")
                percent < 14 -> MetricStatus("Athletic", MetricTone.Good, "ACE 6–13%")
                percent < 18 -> MetricStatus("Fitness", MetricTone.Good, "ACE 14–17%")
                percent < 25 -> MetricStatus("Average", MetricTone.Neutral, "ACE 18–24%")
                else -> MetricStatus("High", MetricTone.Bad, "ACE ≥ 25%")
            }
        } else {
            when {
                percent < 14 -> MetricStatus("Essential", MetricTone.Warn, "ACE women < 14%")
                percent < 21 -> MetricStatus("Athletic", MetricTone.Good, "ACE 14–20%")
                percent < 25 -> MetricStatus("Fitness", MetricTone.Good, "ACE 21–24%")
                percent < 32 -> MetricStatus("Average", MetricTone.Neutral, "ACE 25–31%")
                else -> MetricStatus("High", MetricTone.Bad, "ACE ≥ 32%")
            }
        }
    }

    fun water(percent: Double, sex: Sex): MetricStatus {
        val (low, high) = if (sex == Sex.Male) 50.0 to 65.0 else 45.0 to 60.0
        return when {
            percent < low -> MetricStatus("Low", MetricTone.Warn, "Typical ${low.toInt()}–${high.toInt()}%")
            percent <= high -> MetricStatus("Standard", MetricTone.Good, "Typical ${low.toInt()}–${high.toInt()}%")
            else -> MetricStatus("High", MetricTone.Warn)
        }
    }

    fun muscle(percent: Double, sex: Sex): MetricStatus {
        val (low, high) = if (sex == Sex.Male) 40.0 to 54.0 else 30.0 to 47.0
        return when {
            percent < low -> MetricStatus("Low", MetricTone.Warn, "BIA band ${low.toInt()}–${high.toInt()}%")
            percent <= high -> MetricStatus("Standard", MetricTone.Good)
            else -> MetricStatus("High", MetricTone.Good)
        }
    }

    fun visceral(index: Int): MetricStatus = when {
        index <= 9 -> MetricStatus("Standard", MetricTone.Good, "BIA index 1–9")
        index <= 14 -> MetricStatus("High", MetricTone.Warn, "BIA index 10–14")
        else -> MetricStatus("Very high", MetricTone.Bad, "BIA index ≥ 15")
    }

    fun subcutaneous(percent: Double, sex: Sex): MetricStatus {
        val high = if (sex == Sex.Male) 20.0 else 25.0
        return when {
            percent < 10 -> MetricStatus("Low", MetricTone.Warn)
            percent <= high -> MetricStatus("Standard", MetricTone.Good)
            else -> MetricStatus("A little high", MetricTone.Warn)
        }
    }

    fun bone(kg: Double, weightKg: Double): MetricStatus {
        val pct = if (weightKg > 0) kg / weightKg * 100 else 0.0
        return when {
            pct < 3.0 -> MetricStatus("Low", MetricTone.Warn, "Typical BIA bone ~3–5% of weight")
            pct <= 5.5 -> MetricStatus("Standard", MetricTone.Good)
            else -> MetricStatus("High", MetricTone.Neutral)
        }
    }

    fun protein(percent: Double): MetricStatus = when {
        percent < 14 -> MetricStatus("Low", MetricTone.Warn, "Typical BIA protein ~14–18%")
        percent <= 18 -> MetricStatus("Standard", MetricTone.Good)
        else -> MetricStatus("High", MetricTone.Neutral)
    }

    fun bmr(measured: Int, predicted: Int): MetricStatus {
        if (predicted <= 0) return MetricStatus("—", MetricTone.Neutral)
        val ratio = measured.toDouble() / predicted
        return when {
            ratio < 0.90 -> MetricStatus("Below predicted", MetricTone.Warn, "Mifflin–St Jeor $predicted kcal")
            ratio <= 1.10 -> MetricStatus("Near predicted", MetricTone.Good, "Mifflin–St Jeor $predicted kcal")
            else -> MetricStatus("Above predicted", MetricTone.Neutral, "Mifflin–St Jeor $predicted kcal")
        }
    }

    fun bodyAge(bodyAge: Int, chronoAge: Int): MetricStatus {
        val delta = bodyAge - chronoAge
        return when {
            delta <= -3 -> MetricStatus("Younger", MetricTone.Good, "Chronological $chronoAge")
            delta >= 3 -> MetricStatus("Older", MetricTone.Warn, "Chronological $chronoAge")
            else -> MetricStatus("Similar", MetricTone.Good, "Chronological $chronoAge")
        }
    }

    fun obesityIndex(weightKg: Double, heightCm: Int): Pair<Int, MetricStatus> {
        val ideal = idealWeightKg(heightCm)
        val index = if (ideal > 0) ((weightKg / ideal) * 100).roundToInt() else 0
        val status = when {
            index < 90 -> MetricStatus("Low", MetricTone.Warn)
            index <= 110 -> MetricStatus("Standard", MetricTone.Good)
            index <= 120 -> MetricStatus("High", MetricTone.Warn)
            else -> MetricStatus("Overweight", MetricTone.Bad)
        }
        return index to status
    }

    fun bodyType(fat: Double, muscle: Double, sex: Sex): MetricStatus {
        val fatHigh = if (sex == Sex.Male) 25.0 else 32.0
        val muscleLow = if (sex == Sex.Male) 40.0 else 30.0
        val label = when {
            fat >= fatHigh && muscle < muscleLow -> "Hidden obese"
            fat >= fatHigh -> "Overweight"
            muscle >= muscleLow + 6 -> "Muscular"
            fat < (if (sex == Sex.Male) 14.0 else 21.0) && muscle >= muscleLow -> "Lean"
            else -> "Average"
        }
        val tone = when (label) {
            "Overweight", "Hidden obese" -> MetricTone.Bad
            "Lean", "Muscular" -> MetricTone.Good
            else -> MetricTone.Neutral
        }
        return MetricStatus(label, tone)
    }
}

data class ReadingReport(
    val tiles: List<MetricTileData>,
    val idealWeightKg: Double,
    val weightControlKg: Double,
    val obesityIndex: Int,
    val predictedBmr: Int,
    val disclaimer: String = DISCLAIMER,
) {
    companion object {
        const val DISCLAIMER =
            "The scale measures weight and electrical impedance. Everything else is estimated from that plus the height, age, and sex you entered. Use it to track change over time, not as medical data."

        fun build(
            weightKg: Double,
            sex: Sex,
            age: Int,
            heightCm: Int,
            composition: BodyComposition?,
            heartRate: Int? = null,
            impedance: Int? = null,
            unit: WeightUnit = WeightUnit.Kg,
        ): ReadingReport {
            val ideal = ReferenceRanges.idealWeightKg(heightCm)
            val predicted = ReferenceRanges.mifflinStJeor(weightKg, heightCm, age, sex)
            val bmiValue = composition?.bmi ?: MetricMath.bmi(weightKg, heightCm)
            val (obIdx, obStatus) = ReferenceRanges.obesityIndex(weightKg, heightCm)
            val tiles = mutableListOf<MetricTileData>()

            fun add(
                id: String,
                title: String,
                value: String,
                status: MetricStatus?,
                source: MetricSource,
            ) {
                tiles += MetricTileData(id, title, value, status, source)
            }

            add("weight", "Body weight", MetricMath.formatWeight(weightKg, unit), ReferenceRanges.weightVsIdeal(weightKg, heightCm), MetricSource.Scale)
            add("bmi", "BMI", "%.1f".format(bmiValue), ReferenceRanges.bmi(bmiValue), MetricSource.Derived)

            if (composition != null) {
                add("fat", "Body fat", "%.1f%%".format(composition.bodyFatPercent), ReferenceRanges.bodyFat(composition.bodyFatPercent, sex), MetricSource.Derived)
                add("muscle", "Muscle rate", "%.1f%%".format(composition.musclePercent), ReferenceRanges.muscle(composition.musclePercent, sex), MetricSource.Derived)
                add("water", "Water", "%.1f%%".format(composition.waterPercent), ReferenceRanges.water(composition.waterPercent, sex), MetricSource.Derived)
                add("bone", "Bone mass", "%.1f kg".format(composition.boneMassKg), ReferenceRanges.bone(composition.boneMassKg, weightKg), MetricSource.Derived)
                add("bmr", "BMR", "${composition.bmrKcal} kcal", ReferenceRanges.bmr(composition.bmrKcal, predicted), MetricSource.Derived)
                add("protein", "Protein rate", "%.1f%%".format(composition.proteinPercent), ReferenceRanges.protein(composition.proteinPercent), MetricSource.Derived)
                add("age", "Body age", "${composition.bodyAge}", ReferenceRanges.bodyAge(composition.bodyAge, age), MetricSource.Derived)
                add("visceral", "Visceral fat", "${composition.visceralFat}", ReferenceRanges.visceral(composition.visceralFat), MetricSource.Derived)
                add("subcut", "Subcutaneous fat", "%.1f%%".format(composition.subcutaneousFatPercent), ReferenceRanges.subcutaneous(composition.subcutaneousFatPercent, sex), MetricSource.Derived)
                add("ideal", "Ideal weight", MetricMath.formatWeight(ideal, unit), MetricStatus("BMI 22 target", MetricTone.Neutral), MetricSource.Derived)
                add("control", "Weight control", MetricMath.formatSignedKg(weightKg - ideal, unit), null, MetricSource.Derived)
                add("fatMass", "Fat mass", "%.2f kg".format(composition.fatMassKg(weightKg)), ReferenceRanges.bodyFat(composition.bodyFatPercent, sex), MetricSource.Derived)
                add("lean", "Lean mass", "%.2f kg".format(composition.leanMassKg(weightKg)), null, MetricSource.Derived)
                add("muscleMass", "Muscle mass", "%.2f kg".format(composition.muscleMassKg(weightKg)), ReferenceRanges.muscle(composition.musclePercent, sex), MetricSource.Derived)
                add("proteinMass", "Protein mass", "%.2f kg".format(composition.proteinMassKg(weightKg)), ReferenceRanges.protein(composition.proteinPercent), MetricSource.Derived)
                add("obese", "Obesity rating", ReferenceRanges.bmi(bmiValue).label, ReferenceRanges.bmi(bmiValue), MetricSource.Derived)
                add("type", "Body type", ReferenceRanges.bodyType(composition.bodyFatPercent, composition.musclePercent, sex).label, ReferenceRanges.bodyType(composition.bodyFatPercent, composition.musclePercent, sex), MetricSource.Derived)
                add("index", "Obesity index", "$obIdx%", obStatus, MetricSource.Derived)
            }

            heartRate?.takeIf { it in 30..220 }?.let {
                add("hr", "Heart rate", "$it bpm", null, MetricSource.Scale)
            }
            impedance?.takeIf { it in 1..1000 }?.let {
                add("adc", "Impedance", "$it Ω", MetricStatus("Raw from scale", MetricTone.Neutral), MetricSource.Scale)
            }

            return ReadingReport(
                tiles = tiles,
                idealWeightKg = ideal,
                weightControlKg = weightKg - ideal,
                obesityIndex = obIdx,
                predictedBmr = predicted,
            )
        }

        fun band(
            id: String,
            current: Double,
            sex: Sex,
            age: Int,
            heightCm: Int,
            weightKg: Double,
        ): IdealBand? {
            val older = age >= 50
            return when (id) {
                "weight" -> {
                    val ideal = ReferenceRanges.idealWeightKg(heightCm)
                    IdealBand(ideal * 0.7, ideal * 0.9, ideal * 1.1, ideal * 1.5, "kg", current, "${"%.1f".format(ideal * 0.9)}–${"%.1f".format(ideal * 1.1)} kg")
                }
                "bmi" -> IdealBand(15.0, 18.5, 22.9, 40.0, "", current, "18.5–22.9")
                "fat" -> if (sex == Sex.Male) {
                    if (older) IdealBand(5.0, 11.0, 22.0, 45.0, "%", current, "11–22%")
                    else IdealBand(5.0, 8.0, 20.0, 45.0, "%", current, "8–20%")
                } else {
                    if (older) IdealBand(10.0, 21.0, 34.0, 50.0, "%", current, "21–34%")
                    else IdealBand(10.0, 21.0, 33.0, 50.0, "%", current, "21–33%")
                }
                "muscle" -> if (sex == Sex.Male) {
                    IdealBand(20.0, if (older) 38.0 else 40.0, if (older) 52.0 else 54.0, 75.0, "%", current, if (older) "38–52%" else "40–54%")
                } else {
                    IdealBand(15.0, if (older) 28.0 else 30.0, if (older) 45.0 else 47.0, 70.0, "%", current, if (older) "28–45%" else "30–47%")
                }
                "water" -> if (sex == Sex.Male) {
                    IdealBand(30.0, if (older) 48.0 else 50.0, if (older) 62.0 else 65.0, 80.0, "%", current, if (older) "48–62%" else "50–65%")
                } else {
                    IdealBand(25.0, if (older) 43.0 else 45.0, if (older) 58.0 else 60.0, 75.0, "%", current, if (older) "43–58%" else "45–60%")
                }
                "bone" -> {
                    val low = weightKg * 0.03
                    val high = weightKg * 0.05
                    IdealBand(1.0, low, high, weightKg * 0.12, "kg", current, "${"%.1f".format(low)}–${"%.1f".format(high)} kg")
                }
                "protein" -> IdealBand(8.0, 14.0, 18.0, 30.0, "%", current, "14–18%")
                "visceral" -> IdealBand(1.0, 1.0, 9.0, 20.0, "", current, "1–9")
                "subcut" -> if (sex == Sex.Male) IdealBand(5.0, 10.0, 20.0, 40.0, "%", current, "10–20%")
                else IdealBand(5.0, 10.0, 25.0, 45.0, "%", current, "10–25%")
                "bmr" -> {
                    val pred = ReferenceRanges.mifflinStJeor(weightKg, heightCm, age, sex).toDouble()
                    IdealBand(pred * 0.6, pred * 0.9, pred * 1.1, pred * 1.5, "kcal", current, "${(pred * 0.9).toInt()}–${(pred * 1.1).toInt()} kcal")
                }
                "index" -> IdealBand(70.0, 90.0, 110.0, 180.0, "%", current, "90–110%")
                else -> null
            }
        }

        fun copy(id: String, sex: Sex, heightCm: Int, age: Int): MetricCopy {
            val older = age >= 50
            val man = sex == Sex.Male
            val ideal = MetricMath.formatWeight(ReferenceRanges.idealWeightKg(heightCm), WeightUnit.Kg)
            val bmr = ReferenceRanges.mifflinStJeor(ReferenceRanges.idealWeightKg(heightCm), heightCm, age, sex)
            return when (id) {
                "weight" -> MetricCopy(
                    "Healthy window for your height is about $ideal ±10%.",
                    "Weight itself is not a diagnosis. The useful part is the trend on the same scale, same time of day.",
                    "A climb that lasts weeks usually means extra energy in, not one salty dinner.",
                    "Pick one slot (after the toilet is easiest) and weigh 4 mornings a week. That beats any crash diet.",
                )
                "bmi" -> MetricCopy(
                    "For South Asian adults, 18.5–22.9 is the standard band. 23–24.9 is overweight. 25+ is obese (WHO Asian).",
                    "BMI ignores muscle. A strong person can sit high and still be fine. Combined with fat % it is more honest.",
                    "Above 23, type-2 diabetes and heart risk rise earlier in this population than the old 25 line.",
                    "If BMI is high and fat % is high, shrink portions at the last meal of the day. If fat % is low, you are probably just built dense.",
                )
                "fat" -> MetricCopy(
                    if (man) {
                        if (older) "Men around $age: about 11–22% is a common healthy BIA band (ACE / Gallagher)."
                        else "Men around $age: about 8–20% is a common healthy BIA band (ACE / Gallagher)."
                    } else {
                        if (older) "Women around $age: about 21–34% is a common healthy BIA band."
                        else "Women around $age: about 21–33% is a common healthy BIA band."
                    },
                    "Fat stores energy and hormones. Too little hurts. Too much, especially around the waist, raises metabolic risk.",
                    "High fat with a flat weight often means muscle is slipping. Low fat with fatigue or missed periods is also a problem.",
                    "Walk most days and add two short strength sessions. Fat % moves slower than weight. Give it a month.",
                )
                "muscle" -> MetricCopy(
                    if (man) "Men: roughly ${if (older) "38–52%" else "40–54%"} on this kind of scale."
                    else "Women: roughly ${if (older) "28–45%" else "30–47%"} on this kind of scale.",
                    "Muscle is the expensive tissue. It keeps BMR up and makes the next weigh-in easier.",
                    "Low muscle with high fat is the awkward combo. The scale is guessing, but the direction is useful.",
                    "Protein at each meal and a few sets of squats or push-ups twice a week. That is enough to start.",
                )
                "water" -> MetricCopy(
                    if (man) "Men around $age usually sit near ${if (older) "48–62%" else "50–65%"}."
                    else "Women around $age usually sit near ${if (older) "43–58%" else "45–60%"}.",
                    "Water follows glycogen and salt. A 1% swing overnight is normal. A week of being low is the signal.",
                    "Low water can just be a salty dinner or a hard session. Persistently low often tracks with higher fat %.",
                    "Drink with meals. Skip the heroic 4-litre challenge. If the number is high, you are probably fine.",
                )
                "bone" -> MetricCopy(
                    "These pads estimate bone at about 3–5% of body weight. For you that is a small kilogram band, not a T-score.",
                    "Real bone density needs DXA. Treat this as a rough mass estimate that should stay fairly steady.",
                    "A sudden drop is more likely a bad foot contact than osteoporosis. A slow drift down with age is expected.",
                    "Walk, lift something heavy twice a week, and keep vitamin D in the conversation with a doctor if you are older.",
                )
                "protein" -> MetricCopy(
                    "BIA protein usually lands around 14–18%. It is inferred, not a blood test.",
                    "It moves with muscle and water. Do not chase the decimal.",
                    "Stuck low with low muscle is the combo to notice.",
                    "Eggs, dal, yoghurt, or meat at two meals. That does more than any powder.",
                )
                "bmr" -> MetricCopy(
                    "Mifflin–St Jeor for your height and age is near $bmr kcal if you were around ideal weight.",
                    "BMR is the quiet burn. Muscle pulls it up. Crash diets pull it down.",
                    "Far below predicted after a cut means you have been under-eating. Far above is often just more mass.",
                    "Eat enough to train. The number follows the training, not the other way around.",
                )
                "visceral" -> MetricCopy(
                    "On this scale, 1–9 is the usual band. 10–14 is high. 15+ is very high. It is not a CT scan.",
                    "Visceral fat sits around organs. It is the one that tracks with blood sugar and lipids.",
                    "A high index with a growing waist is worth taking seriously even if weight looks “fine”.",
                    "Sleep, walks after meals, and fewer late sugary drinks move this more than sit-ups.",
                )
                "subcut" -> MetricCopy(
                    if (man) "Often around 10–20% for men." else "Often around 10–25% for women.",
                    "This is the pinchable fat. It is less risky than visceral, but it is what you see.",
                    "It rises with total fat. A jump after a week off training is mostly water in the tissue.",
                    "Same play as body fat: daily walking plus two strength days. Patience beats panic.",
                )
                "ideal" -> MetricCopy(
                    "BMI 22 × height². For you that is $ideal.",
                    "A midpoint, not a moral score. Athletes will sit above it on purpose.",
                    "Ignore it if fat % and waist are in range.",
                    "Use it as a compass, then watch the weekly average.",
                )
                "control" -> MetricCopy(
                    "Current minus that $ideal target.",
                    "Negative means you are under the midpoint. Positive means over.",
                    "A large positive with high fat % is the one to work on.",
                    "Aim at 0.25–0.5 kg a week if you choose to close the gap. Faster usually rebounds.",
                )
                "fatMass", "lean", "muscleMass", "proteinMass" -> MetricCopy(
                    "These are weight × the matching percent from the same reading.",
                    "They help you see kilograms, not just percentages.",
                    "Fat mass down and lean mass steady is the win. Both down is just a cut.",
                    "If lean is falling, eat more and lift. If only fat mass is falling, keep going.",
                )
                "obese", "index" -> MetricCopy(
                    "WHO Asian BMI. Index is current ÷ ideal × 100. 90–110% is near the midpoint.",
                    "The word “obese” here is a category, not an insult. It is also not a body-fat scan.",
                    "High index plus high fat % is the pair that matters.",
                    "One change you will still do in three months beats five you will drop next week.",
                )
                "type" -> MetricCopy(
                    "A label from fat % and muscle %. Average, lean, muscular, or overweight.",
                    "It is a snapshot of the two percents, nothing more.",
                    "“Hidden obese” means fat is high while muscle looks low. Worth a second look.",
                    "Train the missing piece. Fat high → walk and food. Muscle low → lift.",
                )
                "age" -> MetricCopy(
                    "Compared with your real age of $age. A few years either way is noise.",
                    "The scale just nudges age with BMI. It is a gimmick with a grain of truth.",
                    "Much older than you with a high BMI is the same story as the BMI tile.",
                    "Ignore the number. Keep the habits that would make a 40-year-old proud at 60.",
                )
                "hr" -> MetricCopy(
                    "Resting adult rates often sit around 60–80 if the scale sent one.",
                    "A bathroom scale is a poor heart-rate tool. Use a chest strap if you care.",
                    "Odd spikes are usually a bad contact.",
                    "If it is consistently high at rest, that is a doctor question, not an app question.",
                )
                "adc" -> MetricCopy(
                    "Typical foot-to-foot impedance is a few hundred ohms. 0 or 65535 means it failed.",
                    "This is the only extra thing the scale actually measures besides weight.",
                    "Wild jumps usually mean dry feet, socks, or shifting.",
                    "Stand still, barefoot, same spot. That is the whole trick.",
                )
                else -> MetricCopy(
                    "See the bar above for the usual band.",
                    ReadingReport.DISCLAIMER,
                    "One odd reading is not a story.",
                    "Save the next one the same way and compare the week, not the day.",
                )
            }
        }

        fun explain(id: String, sex: Sex, heightCm: Int, age: Int): String {
            val c = copy(id, sex, heightCm, age)
            return "${c.range} ${c.meaning} ${c.ifOff} ${c.tryThis}"
        }
    }
}

