package dev.anxkhn.localscale.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.anxkhn.localscale.domain.BodyComposition
import dev.anxkhn.localscale.domain.JinghuaweiAlgorithm
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.Sex
import dev.anxkhn.localscale.domain.UserMode

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slot: Int,
    val name: String,
    val sex: Sex,
    val birthdayEpochDay: Long,
    val heightCm: Int,
    val mode: UserMode = UserMode.Ordinary,
    val goalWeightKg: Double? = null,
    val colorIndex: Int = 0,
    val lastAdc: Int = 0,
    val lastWeightKg: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "measurements",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profileId"), Index("takenAt")],
)
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val takenAt: Long,
    val weightKg: Double,
    val impedance: Int? = null,
    val algorithmId: Int? = null,
    val heartRate: Int? = null,
    val temperatureC: Double? = null,
    val bmi: Double? = null,
    val bodyFatPercent: Double? = null,
    val subcutaneousFatPercent: Double? = null,
    val visceralFat: Int? = null,
    val musclePercent: Double? = null,
    val bmrKcal: Int? = null,
    val boneMassKg: Double? = null,
    val waterPercent: Double? = null,
    val bodyAge: Int? = null,
    val proteinPercent: Double? = null,
    val source: String = "scale",
    val note: String? = null,
) {
    val composition: BodyComposition?
        get() {
            val fat = bodyFatPercent ?: return null
            return BodyComposition(
                bmi = bmi ?: 0.0,
                bodyFatPercent = fat,
                subcutaneousFatPercent = subcutaneousFatPercent ?: fat,
                visceralFat = visceralFat ?: 1,
                musclePercent = musclePercent ?: 0.0,
                bmrKcal = bmrKcal ?: 0,
                boneMassKg = boneMassKg ?: 0.0,
                waterPercent = waterPercent ?: 0.0,
                bodyAge = bodyAge ?: 0,
                proteinPercent = proteinPercent ?: 0.0,
            )
        }

    companion object {
        fun fromReading(
            profile: ProfileEntity,
            takenAt: Long,
            weightKg: Double,
            adc: Int?,
            algorithmId: Int?,
            heartRate: Int?,
            temperatureC: Double?,
            scaleComposition: BodyComposition?,
            note: String? = null,
        ): MeasurementEntity {
            val age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, takenAt)
            val computed = scaleComposition ?: adc?.let {
                JinghuaweiAlgorithm.calculate(weightKg, it, profile.sex, age, profile.heightCm)
            }
            val bmi = computed?.bmi ?: MetricMath.bmi(weightKg, profile.heightCm)
            return MeasurementEntity(
                profileId = profile.id,
                takenAt = takenAt,
                weightKg = weightKg,
                impedance = adc,
                algorithmId = algorithmId,
                heartRate = heartRate,
                temperatureC = temperatureC,
                bmi = bmi,
                bodyFatPercent = computed?.bodyFatPercent,
                subcutaneousFatPercent = computed?.subcutaneousFatPercent,
                visceralFat = computed?.visceralFat,
                musclePercent = computed?.musclePercent,
                bmrKcal = computed?.bmrKcal,
                boneMassKg = computed?.boneMassKg,
                waterPercent = computed?.waterPercent,
                bodyAge = computed?.bodyAge,
                proteinPercent = computed?.proteinPercent,
                note = note,
            )
        }
    }
}
