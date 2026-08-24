package dev.anxkhn.localscale.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import android.util.SparseArray
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class FoundScale(
    val address: String,
    val name: String,
    val rssi: Int,
    val cid: Int,
    val vid: Int,
    val pid: Int,
    val macDisplay: String,
    val likelyScale: Boolean,
    val broadcast: Boolean = false,
    val reading: BroadcastReading? = null,
)

class ScaleScanner(context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun scan(): Flow<List<FoundScale>> = callbackFlow {
        val found = LinkedHashMap<String, FoundScale>()
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) {
            close(IllegalStateException("Turn Bluetooth on, then scan again."))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                parse(result)?.let {
                    val previous = found[it.address]
                    val merged = if (previous != null && previous.name != "AiLink scale" && it.name == "AiLink scale") {
                        it.copy(name = previous.name)
                    } else it
                    found[merged.address] = merged
                    trySend(sorted(found))
                }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { result ->
                    parse(result)?.let { found[it.address] = it }
                }
                trySend(sorted(found))
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "scan failed $errorCode")
                close(IllegalStateException("Scan failed ($errorCode). Stop other BLE apps and retry."))
            }
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .build()
        scanner.startScan(null, settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    @SuppressLint("MissingPermission")
    private fun parse(result: ScanResult): FoundScale? {
        val record = result.scanRecord
        val raw = record?.bytes
        val parsedName = record?.deviceName ?: result.device.name.orEmpty()
        val nameFromRaw = raw?.let { localName(it) }.orEmpty()
        val name = parsedName.ifBlank { nameFromRaw }
        val uuids = record?.serviceUuids.orEmpty().map { it.uuid.toString().lowercase() }
        val rawHasElinkUuid = raw != null && (containsUuid16(raw, 0xFFE0) || containsUuid16(raw, 0xF0A0))
        val elinkMfg = findElinkManufacturer(record?.manufacturerSpecificData, raw)
        val reading = BroadcastCodec.decode(result.device.address, name.ifBlank { "scale" }, record)
        val broadcast = BroadcastCodec.isBroadcastName(name) ||
            uuids.any { it.contains("f0a0") } ||
            rawHasElinkUuid && !uuids.any { it.contains("ffe0") } && containsUuid16(raw ?: ByteArray(0), 0xF0A0) ||
            (reading != null && (reading.cid == 0x16 || reading.cid == 0x09 || reading.cid == 0x01))
        val likely = isScaleName(name) ||
            BroadcastCodec.isBroadcastName(name) ||
            uuids.any { it.contains("ffe0") || it.contains("f0a0") } ||
            rawHasElinkUuid ||
            elinkMfg != null ||
            reading != null
        if (!likely) return null

        var cid = 0x000E
        var vid = 0
        var pid = 0
        var mac = result.device.address
        if (elinkMfg != null && elinkMfg.size >= 12) {
            cid = (elinkMfg[0].toInt() and 0xFF) or ((elinkMfg[1].toInt() and 0xFF) shl 8)
            vid = (elinkMfg[2].toInt() and 0xFF) or ((elinkMfg[3].toInt() and 0xFF) shl 8)
            pid = (elinkMfg[4].toInt() and 0xFF) or ((elinkMfg[5].toInt() and 0xFF) shl 8)
            mac = (5 downTo 0).joinToString(":") { "%02X".format(elinkMfg[6 + it]) }
        }
        return FoundScale(
            address = result.device.address,
            name = name.ifBlank { "AiLink scale" },
            rssi = result.rssi,
            cid = cid,
            vid = vid,
            pid = pid,
            macDisplay = mac,
            likelyScale = true,
            broadcast = broadcast || BroadcastCodec.isBroadcastName(name.ifBlank { "AiLink scale" }),
            reading = reading,
        )
    }

    private fun sorted(found: Map<String, FoundScale>): List<FoundScale> {
        return found.values.sortedByDescending { it.rssi }
    }

    companion object {
        private const val TAG = "ScaleScanner"
        private val NAME_PREFIXES = listOf(
            "ailink", "elink", "healthgenie", "hb-411", "hb411", "hb_411",
            "chipsea", "okok", "aicare", "iweight", "elinkthings", "lye", "lingyang",
        )

        fun isScaleName(name: String): Boolean {
            val n = name.lowercase()
            return NAME_PREFIXES.any { n.startsWith(it) || n.contains(it) }
        }
    }
}

private fun findElinkManufacturer(data: SparseArray<ByteArray>?, raw: ByteArray?): ByteArray? {
    if (data != null) {
        data.get(AilinkUuids.COMPANY_ID)?.let { return it }
        for (i in 0 until data.size()) {
            val key = data.keyAt(i)
            val value = data.valueAt(i)
            if (key == AilinkUuids.COMPANY_ID) return value
            if (value.size >= 2 && (value[0].toInt() and 0xFF) == 0x6E && (value[1].toInt() and 0xFF) == 0x49) {
                return value.copyOfRange(2, value.size)
            }
        }
    }
    return raw?.let { payloadAfterCompany(it, 0x496E) }
}

private fun localName(raw: ByteArray): String? {
    var i = 0
    while (i + 1 < raw.size) {
        val len = raw[i].toInt() and 0xFF
        if (len == 0) break
        if (i + len >= raw.size) break
        val type = raw[i + 1].toInt() and 0xFF
        if (type == 0x08 || type == 0x09) {
            return String(raw, i + 2, len - 1, Charsets.UTF_8).trim()
        }
        i += len + 1
    }
    return null
}

private fun containsUuid16(raw: ByteArray, uuid: Int): Boolean {
    val lo = uuid and 0xFF
    val hi = (uuid shr 8) and 0xFF
    var i = 0
    while (i + 1 < raw.size) {
        val len = raw[i].toInt() and 0xFF
        if (len == 0) break
        if (i + len >= raw.size) break
        val type = raw[i + 1].toInt() and 0xFF
        if (type == 0x02 || type == 0x03 || type == 0x14) {
            var j = i + 2
            val end = i + 1 + len
            while (j + 1 < end) {
                if ((raw[j].toInt() and 0xFF) == lo && (raw[j + 1].toInt() and 0xFF) == hi) return true
                j += 2
            }
        }
        i += len + 1
    }
    return false
}

private fun payloadAfterCompany(raw: ByteArray, companyId: Int): ByteArray? {
    val lo = companyId and 0xFF
    val hi = (companyId shr 8) and 0xFF
    var i = 0
    while (i + 3 < raw.size) {
        val len = raw[i].toInt() and 0xFF
        if (len == 0) break
        if (i + len >= raw.size) break
        val type = raw[i + 1].toInt() and 0xFF
        if (type == 0xFF && (raw[i + 2].toInt() and 0xFF) == lo && (raw[i + 3].toInt() and 0xFF) == hi) {
            return raw.copyOfRange(i + 4, i + 1 + len)
        }
        i += len + 1
    }
    return null
}
