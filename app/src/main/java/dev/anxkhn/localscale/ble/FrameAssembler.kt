package dev.anxkhn.localscale.ble

class FrameAssembler {
    private val buffer = ArrayList<Int>()

    fun push(chunk: ByteArray): List<ByteArray> {
        chunk.forEach { buffer.add(it.toInt() and 0xFF) }
        val frames = mutableListOf<ByteArray>()
        while (true) {
            val frame = takeFrame() ?: break
            frames += frame
        }
        if (buffer.size > 512) buffer.clear()
        return frames
    }

    fun reset() {
        buffer.clear()
    }

    private fun takeFrame(): ByteArray? {
        val start = buffer.indexOfFirst { it == AilinkFrames.A6_START || it == AilinkFrames.A7_START }
        if (start < 0) {
            buffer.clear()
            return null
        }
        if (start > 0) repeat(start) { buffer.removeAt(0) }
        if (buffer.size < 4) return null
        val head = buffer[0]
        val complete = when (head) {
            AilinkFrames.A6_START -> {
                val len = buffer[1]
                val handshake = len == 17 && buffer.size >= 3 && (buffer[2] == 0x23 || buffer[2] == 0x24)
                if (handshake) {
                    if (buffer.size < 20) return null
                    20
                } else {
                    val total = len + 4
                    if (buffer.size < total) return null
                    if (buffer[total - 1] != AilinkFrames.A6_END) {
                        buffer.removeAt(0)
                        return takeFrame()
                    }
                    total
                }
            }
            AilinkFrames.A7_START -> {
                if (buffer.size < 6) return null
                val len = buffer[3]
                val total = len + 6
                if (buffer.size < total) return null
                if (buffer[total - 1] != AilinkFrames.A7_END) {
                    buffer.removeAt(0)
                    return takeFrame()
                }
                total
            }
            else -> {
                buffer.removeAt(0)
                return takeFrame()
            }
        }
        val frame = ByteArray(complete) { buffer[it].toByte() }
        repeat(complete) { buffer.removeAt(0) }
        return frame
    }
}
