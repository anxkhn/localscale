package dev.anxkhn.localscale.ble

import android.bluetooth.le.ScanRecord
import com.elinkthings.ailinksecretlib.AiLinkBleCheckUtil
import com.pinwang.ailinkble.AiLinkPwdUtil
import kotlin.math.pow

data class BroadcastReading(
    val address: String,
    val cid: Int,
    val status: Int,
    val stable: Boolean,
    val weightKg: Double,
    val adc: Int,
    val algorithmId: Int,
)

object BroadcastCodec {
    private val VALID_STATUS = setOf(0x00, 0x01, 0x02, 0x03, 0xFF)

    fun manufacturerPayloads(record: ScanRecord?): List<ByteArray> {
        if (record == null) return emptyList()
        val out = ArrayList<ByteArray>()
        val sparse = record.manufacturerSpecificData
        if (sparse != null) {
            for (i in 0 until sparse.size()) {
                val key = sparse.keyAt(i)
                val value = sparse.valueAt(i) ?: continue
                val headed = byteArrayOf((key and 0xFF).toByte(), ((key shr 8) and 0xFF).toByte()) + value
                out += headed
                out += value
            }
        }
        ffPayload(record.bytes)?.let { out += it }
        return out
    }

    fun decode(address: String, name: String, record: ScanRecord?): BroadcastReading? {
        for (payload in manufacturerPayloads(record)) {
            val hit = decodePayload(address, name, payload)
            if (hit != null) return hit
        }
        return null
    }

    fun decodePayload(address: String, name: String, payload: ByteArray): BroadcastReading? {
        if (payload.size < 20) return null
        val maxOff = payload.size - 20
        for (off in 0..maxOff) {
            decodeFrame(address, name, payload.copyOfRange(off, off + 20))?.let { return it }
        }
        return null
    }

    private fun decodeFrame(address: String, name: String, data: ByteArray): BroadcastReading? {
        val cid = data[0].toInt() and 0xFF
        val vid = data[1].toInt() and 0xFF
        val pid = data[2].toInt() and 0xFF
        val sum = data[9]
        val enc = data.copyOfRange(10, 20)
        if (checksum(enc) != sum) return null
        val plains = buildList {
            if (cid == 0x16 || BroadcastCodec.isBroadcastName(name)) {
                runCatching { AiLinkPwdUtil.decryptLingYang(enc) }.getOrNull()?.let(::add)
            }
            runCatching { AiLinkBleCheckUtil.decryptBroadcast(cid, vid, pid, enc) }.getOrNull()?.let(::add)
            runCatching { AiLinkPwdUtil.decryptLingYang(enc) }.getOrNull()?.let(::add)
        }
        for (plain in plains) {
            parsePlain(address, name, cid, data, plain)?.let {
                return it
            }
        }
        return null
    }

    private fun parsePlain(
        address: String,
        name: String,
        cid: Int,
        data: ByteArray,
        plain: ByteArray,
    ): BroadcastReading? {
        if (plain.size < 10) return null
        val status = plain[1].toInt() and 0xFF
        if (status !in VALID_STATUS) return null
        val weightUnit = bits(plain[2], 3, 4)
        val decimals = bits(plain[2], 1, 2)
        val stable = bits(plain[2], 0, 1) == 1
        val rawWeight = ((plain[3].toInt() and 0x7F) shl 8) or (plain[4].toInt() and 0xFF)
        val adc = ((plain[5].toInt() and 0xFF) shl 8) or (plain[6].toInt() and 0xFF)
        val alg = plain[7].toInt() and 0xFF
        var kg = rawWeight / 10.0.pow(decimals)
        kg = when (weightUnit) {
            1 -> kg / 2.0
            4, 6 -> kg / 2.2046226218
            else -> kg
        }
        if (kg !in 5.0..250.0) return null
        if (adc != 0 && adc != 0xFFFF && adc !in 1..1000) return null
        return BroadcastReading(
            address = address,
            cid = cid,
            status = status,
            stable = stable,
            weightKg = kg,
            adc = adc,
            algorithmId = alg,
        )
    }

    fun isBroadcastName(name: String): Boolean {
        val n = name.lowercase()
        return n.startsWith("lye") || n.contains("lingyang") || n.startsWith("t6")
    }

    private fun checksum(data: ByteArray): Byte {
        var sum = 0
        data.forEach { sum += it }
        return sum.toByte()
    }

    private fun bits(b: Byte, start: Int, length: Int): Int {
        return ((b.toInt() and 0xFF) shr start) and ((1 shl length) - 1)
    }

    private fun ffPayload(raw: ByteArray?): ByteArray? {
        if (raw == null) return null
        var i = 0
        while (i + 1 < raw.size) {
            val len = raw[i].toInt() and 0xFF
            if (len == 0) break
            if (i + len >= raw.size) break
            val type = raw[i + 1].toInt() and 0xFF
            if (type == 0xFF && len >= 3) {
                return raw.copyOfRange(i + 2, i + 1 + len)
            }
            i += len + 1
        }
        return null
    }
}
