package dev.anxkhn.localscale.ble

import com.elinkthings.ailinksecretlib.AiLinkBleCheckUtil
import com.elinkthings.ailinksecretlib.CmdConfig
import com.pinwang.ailinkble.AiLinkPwdUtil

object AilinkUuids {
    const val SERVICE = "0000ffe0-0000-1000-8000-00805f9b34fb"
    const val WRITE_A7 = "0000ffe1-0000-1000-8000-00805f9b34fb"
    const val NOTIFY_A7 = "0000ffe2-0000-1000-8000-00805f9b34fb"
    const val A6 = "0000ffe3-0000-1000-8000-00805f9b34fb"
    const val CCCD = "00002902-0000-1000-8000-00805f9b34fb"
    const val ADV_CONNECT = "0000ffe0-0000-1000-8000-00805f9b34fb"
    const val COMPANY_ID = 0x496E
}

object AilinkFrames {
    const val A6_START = 0xA6
    const val A6_END = 0x6A
    const val A7_START = 0xA7
    const val A7_END = 0x7A

    fun checksum(bytes: ByteArray, from: Int, toExclusive: Int): Int {
        var sum = 0
        for (i in from until toExclusive) sum += bytes[i].toInt() and 0xFF
        return sum and 0xFF
    }

    fun wrapA6(payload: ByteArray): ByteArray {
        val out = ByteArray(payload.size + 4)
        out[0] = A6_START.toByte()
        out[1] = payload.size.toByte()
        System.arraycopy(payload, 0, out, 2, payload.size)
        out[out.size - 2] = checksum(out, 1, out.size - 2).toByte()
        out[out.size - 1] = A6_END.toByte()
        return out
    }

    fun wrapA7(cid: Int, encryptedPayload: ByteArray): ByteArray {
        val out = ByteArray(encryptedPayload.size + 6)
        out[0] = A7_START.toByte()
        out[1] = ((cid shr 8) and 0xFF).toByte()
        out[2] = (cid and 0xFF).toByte()
        out[3] = encryptedPayload.size.toByte()
        System.arraycopy(encryptedPayload, 0, out, 4, encryptedPayload.size)
        out[out.size - 2] = checksum(out, 1, out.size - 2).toByte()
        out[out.size - 1] = A7_END.toByte()
        return out
    }

    fun a6Payload(frame: ByteArray): ByteArray? {
        if (frame.size < 4 || (frame[0].toInt() and 0xFF) != A6_START) return null
        val len = frame[1].toInt() and 0xFF
        if (frame.size < len + 2) return null
        return frame.copyOfRange(2, 2 + len)
    }

    fun a7EncryptedPayload(frame: ByteArray): ByteArray? {
        if (frame.size < 6 || (frame[0].toInt() and 0xFF) != A7_START) return null
        val len = frame[3].toInt() and 0xFF
        if (frame.size < len + 4) return null
        return frame.copyOfRange(4, 4 + len)
    }

    fun a7Cid(frame: ByteArray): Int {
        return ((frame[1].toInt() and 0xFF) shl 8) or (frame[2].toInt() and 0xFF)
    }

    fun handshakeInit(key: ByteArray): ByteArray {
        return AiLinkBleCheckUtil.sendHandshakeFormat(key, CmdConfig.SET_HANDSHAKE)
    }

    fun handshakeReply(deviceChallengeFrame: ByteArray): ByteArray? {
        val challenge = AiLinkBleCheckUtil.returnHandshakeDataFormat(deviceChallengeFrame) ?: return null
        val encrypted = AiLinkPwdUtil.encrypt(challenge, false) ?: return null
        return AiLinkBleCheckUtil.sendHandshakeFormat(encrypted, CmdConfig.GET_HANDSHAKE)
    }

    fun handshakeOk(originalKey: ByteArray, deviceConfirmFrame: ByteArray): Boolean {
        val devicePayload = AiLinkBleCheckUtil.returnHandshakeDataFormat(deviceConfirmFrame) ?: return false
        val expected = AiLinkPwdUtil.encrypt(originalKey.copyOf(), false) ?: return false
        return expected.contentEquals(devicePayload)
    }

    fun encryptA7(cid: Int, macDisplay: String, payload: ByteArray): ByteArray {
        val cidBytes = byteArrayOf(((cid shr 8) and 0xFF).toByte(), (cid and 0xFF).toByte())
        return AiLinkBleCheckUtil.mcuEncrypt(cidBytes, payload, macDisplay)
    }

    fun decryptA7(frame: ByteArray, macDisplay: String): ByteArray? {
        val encrypted = a7EncryptedPayload(frame) ?: return null
        val cidBytes = byteArrayOf(frame[1], frame[2])
        return AiLinkBleCheckUtil.mcuEncrypt(cidBytes, encrypted, macDisplay)
    }

    fun timeSyncPayload(): ByteArray {
        val now = java.util.Calendar.getInstance()
        val weekday = ((now.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        return byteArrayOf(
            0x37,
            (now.get(java.util.Calendar.YEAR) - 2000).toByte(),
            (now.get(java.util.Calendar.MONTH) + 1).toByte(),
            now.get(java.util.Calendar.DAY_OF_MONTH).toByte(),
            now.get(java.util.Calendar.HOUR_OF_DAY).toByte(),
            now.get(java.util.Calendar.MINUTE).toByte(),
            now.get(java.util.Calendar.SECOND).toByte(),
            weekday.toByte(),
        )
    }

    fun randomKey(): ByteArray = AiLinkBleCheckUtil.getRandomKey(16)
}
