package dev.anxkhn.localscale.data.export

import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.data.model.ProfileEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Backup {
    fun toJson(profiles: List<ProfileEntity>, measurements: List<MeasurementEntity>): String {
        val root = JSONObject()
        root.put("app", "LocalScale")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val pArr = JSONArray()
        profiles.forEach { p ->
            pArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("slot", p.slot)
                    .put("name", p.name)
                    .put("sex", p.sex.name)
                    .put("birthdayEpochDay", p.birthdayEpochDay)
                    .put("heightCm", p.heightCm)
                    .put("mode", p.mode.name)
                    .put("goalWeightKg", p.goalWeightKg)
                    .put("colorIndex", p.colorIndex),
            )
        }
        val mArr = JSONArray()
        measurements.forEach { m ->
            mArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("profileId", m.profileId)
                    .put("takenAt", m.takenAt)
                    .put("weightKg", m.weightKg)
                    .put("impedance", m.impedance)
                    .put("algorithmId", m.algorithmId)
                    .put("heartRate", m.heartRate)
                    .put("temperatureC", m.temperatureC)
                    .put("bmi", m.bmi)
                    .put("bodyFatPercent", m.bodyFatPercent)
                    .put("subcutaneousFatPercent", m.subcutaneousFatPercent)
                    .put("visceralFat", m.visceralFat)
                    .put("musclePercent", m.musclePercent)
                    .put("bmrKcal", m.bmrKcal)
                    .put("boneMassKg", m.boneMassKg)
                    .put("waterPercent", m.waterPercent)
                    .put("bodyAge", m.bodyAge)
                    .put("proteinPercent", m.proteinPercent)
                    .put("source", m.source)
                    .put("note", m.note),
            )
        }
        root.put("profiles", pArr)
        root.put("measurements", mArr)
        return root.toString(2)
    }

    fun toCsv(profiles: List<ProfileEntity>, measurements: List<MeasurementEntity>): String {
        val names = profiles.associate { it.id to it.name }
        val header = listOf(
            "profile", "taken_at", "weight_kg", "bmi", "body_fat_percent", "subcutaneous_fat_percent",
            "visceral_fat", "muscle_percent", "water_percent", "protein_percent", "bone_mass_kg",
            "bmr_kcal", "body_age", "heart_rate", "impedance", "temperature_c", "note",
        ).joinToString(",")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val rows = measurements.sortedBy { it.takenAt }.map { m ->
            listOf(
                csv(names[m.profileId] ?: m.profileId.toString()),
                csv(fmt.format(Date(m.takenAt))),
                m.weightKg, m.bmi, m.bodyFatPercent, m.subcutaneousFatPercent,
                m.visceralFat, m.musclePercent, m.waterPercent, m.proteinPercent,
                m.boneMassKg, m.bmrKcal, m.bodyAge, m.heartRate, m.impedance,
                m.temperatureC, csv(m.note.orEmpty()),
            ).joinToString(",")
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    private fun csv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
