package dev.anxkhn.localscale.ble

import dev.anxkhn.localscale.domain.BodyComposition
import dev.anxkhn.localscale.domain.Sex
import dev.anxkhn.localscale.domain.UserMode
import dev.anxkhn.localscale.domain.WeightUnit
import kotlin.math.pow

data class ScaleUserPacket(
    val id: Int,
    val sex: Sex,
    val age: Int,
    val heightCm: Int,
    val mode: UserMode = UserMode.Ordinary,
    val lastWeightKg: Double = 0.0,
    val lastAdc: Int = 0,
)

sealed class ScaleEvent {
    data class LiveWeight(val kg: Double, val unit: WeightUnit, val decimals: Int) : ScaleEvent()
    data class StableWeight(val kg: Double, val unit: WeightUnit, val decimals: Int) : ScaleEvent()
    data class Temperature(val celsius: Double) : ScaleEvent()
    data object ImpedanceMeasuring : ScaleEvent()
    data class Impedance(val adc: Int, val algorithmId: Int) : ScaleEvent()
    data object ImpedanceFailed : ScaleEvent()
    data object RequestUser : ScaleEvent()
    data class BodyFatPart(val composition: PartialFat) : ScaleEvent()
    data object HeartMeasuring : ScaleEvent()
    data class HeartRate(val bpm: Int) : ScaleEvent()
    data object HeartFailed : ScaleEvent()
    data object MeasurementComplete : ScaleEvent()
    data class UnitResult(val code: Int) : ScaleEvent()
    data class Error(val code: Int) : ScaleEvent()
    data class HistoryStatus(val code: Int) : ScaleEvent()
    data class UserListAck(val code: Int) : ScaleEvent()
    data class HistoryRecord(val record: OfflineRecord) : ScaleEvent()
    data class ModuleVersion(val raw: ByteArray) : ScaleEvent()
    data object HandshakeOk : ScaleEvent()
    data object HandshakeFailed : ScaleEvent()
}

data class PartialFat(
    val bodyFatPercent: Double? = null,
    val subcutaneousFatPercent: Double? = null,
    val visceralFat: Int? = null,
    val musclePercent: Double? = null,
    val bmrKcal: Int? = null,
    val bodyAge: Int? = null,
    val boneMassKg: Double? = null,
    val waterPercent: Double? = null,
    val proteinPercent: Double? = null,
    val heartRate: Int? = null,
)

data class OfflineRecord(
    val timestampMillis: Long,
    val userId: Int,
    val sex: Sex,
    val age: Int,
    val heightCm: Int,
    val mode: UserMode,
    val weightKg: Double,
    val unit: WeightUnit,
    val adc: Int?,
    val algorithmId: Int?,
    val heartRate: Int?,
    val composition: BodyComposition?,
)

object AilinkCommands {
    fun userReply(user: ScaleUserPacket): ByteArray {
        return byteArrayOf(
            0x08,
            0x02,
            (((user.mode.protocol and 0xFF) shl 4) or (user.id and 0x0F)).toByte(),
            (((user.sex.protocol and 0x01) shl 7) or (user.age and 0x7F)).toByte(),
            (user.heightCm and 0xFF).toByte(),
        )
    }

    fun setUnit(unit: WeightUnit): ByteArray = byteArrayOf(0x81.toByte(), unit.protocol.toByte())

    fun userListEntry(user: ScaleUserPacket): ByteArray {
        val weightX10 = (user.lastWeightKg * 10).toInt().coerceAtLeast(0)
        val bytes = ByteArray(16)
        bytes[0] = 0x2B
        bytes[1] = 0x01
        bytes[2] = (((user.mode.protocol and 0xFF) shl 4) or (user.id and 0x0F)).toByte()
        bytes[3] = (((user.sex.protocol and 0x01) shl 7) or (user.age and 0x7F)).toByte()
        bytes[4] = (user.heightCm and 0xFF).toByte()
        bytes[5] = ((weightX10 shr 8) and 0xFF).toByte()
        bytes[6] = (weightX10 and 0xFF).toByte()
        bytes[7] = ((user.lastAdc shr 8) and 0xFF).toByte()
        bytes[8] = (user.lastAdc and 0xFF).toByte()
        return bytes
    }

    fun userListDone(): ByteArray = byteArrayOf(0x2B, 0x02)

    fun updateCurrentUser(user: ScaleUserPacket): ByteArray {
        val weightX10 = (user.lastWeightKg * 10).toInt().coerceAtLeast(0)
        return byteArrayOf(
            0x2B,
            0x03,
            (((user.mode.protocol and 0xFF) shl 4) or (user.id and 0x0F)).toByte(),
            (((user.sex.protocol and 0x01) shl 7) or (user.age and 0x7F)).toByte(),
            (user.heightCm and 0xFF).toByte(),
            ((weightX10 shr 8) and 0xFF).toByte(),
            (weightX10 and 0xFF).toByte(),
            ((user.lastAdc shr 8) and 0xFF).toByte(),
            (user.lastAdc and 0xFF).toByte(),
        )
    }

    fun requestHistory(): ByteArray = byteArrayOf(0x2B, 0x05)
    fun requestVersion(): ByteArray = byteArrayOf(0x0E)
}

object AilinkParser {
    fun parseA6(payload: ByteArray): ScaleEvent? {
        if (payload.isEmpty()) return null
        return when (payload[0].toInt() and 0xFF) {
            0x2B -> parseScaleMgmt(payload)
            0x0E -> ScaleEvent.ModuleVersion(payload)
            else -> null
        }
    }

    fun parseA7(payload: ByteArray): ScaleEvent? {
        if (payload.isEmpty()) return null
        return when (payload[0].toInt() and 0xFF) {
            0x01 -> parseWeight(payload, live = true)
            0x02 -> parseWeight(payload, live = false)
            0x03 -> parseTemp(payload)
            0x04 -> ScaleEvent.ImpedanceMeasuring
            0x05, 0x07 -> parseAdc(payload)
            0x06 -> ScaleEvent.ImpedanceFailed
            0x08 -> if ((payload.getOrNull(1)?.toInt() ?: 0) and 0xFF == 0x01) ScaleEvent.RequestUser else null
            0x09 -> parseFat(payload)
            0x0A -> ScaleEvent.MeasurementComplete
            0x0B -> ScaleEvent.HeartMeasuring
            0x0C -> ScaleEvent.HeartRate(payload.getOrNull(1)?.toInt()?.and(0xFF) ?: 0)
            0x0D -> ScaleEvent.HeartFailed
            0x82 -> ScaleEvent.UnitResult(payload.getOrNull(1)?.toInt()?.and(0xFF) ?: 1)
            0xFF -> ScaleEvent.Error(payload.getOrNull(1)?.toInt()?.and(0xFF) ?: 0)
            else -> null
        }
    }

    private fun parseWeight(payload: ByteArray, live: Boolean): ScaleEvent? {
        if (payload.size < 5) return null
        val raw = ((payload[1].toInt() and 0xFF) shl 16) or
            ((payload[2].toInt() and 0xFF) shl 8) or
            (payload[3].toInt() and 0xFF)
        val decimals = (payload[4].toInt() and 0xF0) shr 4
        val unit = WeightUnit.fromProtocol(payload[4].toInt() and 0x0F)
        var kg = raw / 10.0.pow(decimals)
        kg = when (unit) {
            WeightUnit.Jin -> kg / 2.0
            WeightUnit.Lb, WeightUnit.StLb -> kg / 2.2046226218
            WeightUnit.Kg -> kg
        }
        return if (live) ScaleEvent.LiveWeight(kg, unit, decimals) else ScaleEvent.StableWeight(kg, unit, decimals)
    }

    private fun parseTemp(payload: ByteArray): ScaleEvent? {
        if (payload.size < 3) return null
        val raw = ((payload[1].toInt() and 0xFF) shl 8) or (payload[2].toInt() and 0xFF)
        val signed = if ((payload[1].toInt() and 0x80) != 0) raw - 0x10000 else raw
        return ScaleEvent.Temperature(signed / 10.0)
    }

    private fun parseAdc(payload: ByteArray): ScaleEvent? {
        if (payload.size < 3) return null
        val adc = ((payload[1].toInt() and 0xFF) shl 8) or (payload[2].toInt() and 0xFF)
        if (adc == 0xFFFF || adc == 0) return ScaleEvent.ImpedanceFailed
        val alg = if (payload.size > 3) payload[3].toInt() and 0xFF else 0
        return ScaleEvent.Impedance(adc, alg)
    }

    private fun parseFat(payload: ByteArray): ScaleEvent? {
        if (payload.size < 8) return null
        val part = if ((payload[1].toInt() and 0xFF) == 1) {
            if (payload.size < 13) return null
            PartialFat(
                bodyFatPercent = be16(payload, 2) * 0.1,
                subcutaneousFatPercent = be16(payload, 4) * 0.1,
                visceralFat = be16(payload, 6),
                musclePercent = be16(payload, 8) * 0.1,
                bmrKcal = be16(payload, 10),
                bodyAge = payload[12].toInt() and 0xFF,
            )
        } else {
            PartialFat(
                boneMassKg = be16(payload, 2) * 0.1,
                waterPercent = be16(payload, 4) * 0.1,
                proteinPercent = be16(payload, 6) * 0.1,
                heartRate = payload.getOrNull(8)?.toInt()?.and(0xFF)?.takeIf { it != 255 },
            )
        }
        return ScaleEvent.BodyFatPart(part)
    }

    private fun parseScaleMgmt(payload: ByteArray): ScaleEvent? {
        if (payload.size < 2) return null
        return when (payload[1].toInt() and 0xFF) {
            0x04 -> ScaleEvent.UserListAck(payload.getOrNull(2)?.toInt()?.and(0xFF) ?: 0)
            0x05 -> ScaleEvent.HistoryStatus(payload.getOrNull(2)?.toInt()?.and(0xFF) ?: 0)
            0x06 -> parseMcuHistory(payload)
            0x07 -> parseAppHistory(payload)
            else -> null
        }
    }

    private var pendingHistory: OfflineRecord? = null
    private var pendingFat = PartialFat()

    private fun parseMcuHistory(payload: ByteArray): ScaleEvent? {
        when (payload.getOrNull(2)?.toInt()?.and(0xFF)) {
            1 -> {
                pendingHistory = baseHistory(payload)
                pendingFat = PartialFat()
            }
            2 -> pendingFat = pendingFat.copy(
                bodyFatPercent = be16(payload, 5) * 0.1,
                subcutaneousFatPercent = be16(payload, 7) * 0.1,
                visceralFat = be16(payload, 9),
                musclePercent = be16(payload, 11) * 0.1,
                bmrKcal = be16(payload, 13),
                bodyAge = payload.getOrNull(15)?.toInt()?.and(0xFF),
            )
            else -> {
                val rec = pendingHistory ?: return null
                val adc = pendingFat.let { null }
                val fat = pendingFat.copy(
                    boneMassKg = be16(payload, 3) * 0.1,
                    waterPercent = be16(payload, 5) * 0.1,
                    proteinPercent = be16(payload, 7) * 0.1,
                    heartRate = payload.getOrNull(9)?.toInt()?.and(0xFF),
                )
                val composition = fat.toComposition(rec.weightKg, rec.heightCm)
                return ScaleEvent.HistoryRecord(
                    rec.copy(
                        adc = adc,
                        heartRate = fat.heartRate,
                        composition = composition,
                    ),
                )
            }
        }
        return null
    }

    private fun parseAppHistory(payload: ByteArray): ScaleEvent? {
        return when (payload.getOrNull(2)?.toInt()?.and(0xFF)) {
            1 -> {
                pendingHistory = baseHistory(payload)
                null
            }
            else -> {
                val rec = pendingHistory ?: return null
                val adc = if (payload.size >= 5) be16(payload, 3) else null
                val alg = payload.getOrNull(5)?.toInt()?.and(0xFF)
                val heart = payload.getOrNull(6)?.toInt()?.and(0xFF)
                ScaleEvent.HistoryRecord(rec.copy(adc = adc, algorithmId = alg, heartRate = heart))
            }
        }
    }

    private fun baseHistory(payload: ByteArray): OfflineRecord? {
        if (payload.size < 16) return null
        val year = (payload[3].toInt() and 0xFF) + 2000
        val month = payload[4].toInt() and 0xFF
        val day = payload[5].toInt() and 0xFF
        val hour = payload[6].toInt() and 0xFF
        val min = payload[7].toInt() and 0xFF
        val sec = payload[8].toInt() and 0xFF
        val mode = UserMode.fromProtocol((payload[9].toInt() and 0xF0) shr 4)
        val id = payload[9].toInt() and 0x0F
        val sex = Sex.fromProtocol((payload[10].toInt() and 0xFF) shr 7)
        val age = payload[10].toInt() and 0x7F
        val height = payload[11].toInt() and 0xFF
        val raw = ((payload[12].toInt() and 0xFF) shl 16) or
            ((payload[13].toInt() and 0xFF) shl 8) or
            (payload[14].toInt() and 0xFF)
        val decimals = (payload[15].toInt() and 0xF0) shr 4
        val unit = WeightUnit.fromProtocol(payload[15].toInt() and 0x0F)
        var kg = raw / 10.0.pow(decimals)
        kg = when (unit) {
            WeightUnit.Jin -> kg / 2.0
            WeightUnit.Lb, WeightUnit.StLb -> kg / 2.2046226218
            WeightUnit.Kg -> kg
        }
        val time = try {
            java.time.LocalDateTime.of(year, month, day, hour, min, sec)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
        return OfflineRecord(time, id, sex, age, height, mode, kg, unit, null, null, null, null)
    }

    private fun be16(bytes: ByteArray, index: Int): Int {
        if (index + 1 >= bytes.size) return 0
        return ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
    }
}

fun PartialFat.toComposition(weightKg: Double, heightCm: Int): BodyComposition? {
    val fat = bodyFatPercent ?: return null
    val water = waterPercent ?: return null
    val muscle = musclePercent ?: return null
    val bone = boneMassKg ?: return null
    val protein = proteinPercent ?: return null
    val bmi = if (heightCm > 0) weightKg / ((heightCm / 100.0) * (heightCm / 100.0)) else 0.0
    return BodyComposition(
        bmi = MetricMathSafe.round1(bmi),
        bodyFatPercent = fat,
        subcutaneousFatPercent = subcutaneousFatPercent ?: fat,
        visceralFat = visceralFat ?: 1,
        musclePercent = muscle,
        bmrKcal = bmrKcal ?: 0,
        boneMassKg = bone,
        waterPercent = water,
        bodyAge = bodyAge ?: 0,
        proteinPercent = protein,
    )
}

private object MetricMathSafe {
    fun round1(value: Double) = kotlin.math.round(value * 10.0) / 10.0
}
