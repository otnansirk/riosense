package id.bangsadigital.riosense.usb

/**
 * Binary UART protocol parser for external Android USB TPMS receivers (Deelife / Jansite /
 * Careud / generic `0x55 0xAA` 19200 bps adapters).
 */
object TpmsUsbProtocol {

    const val DEFAULT_BAUD_RATE = 19200

    val QUERY_ALL_SENSORS_CMD = byteArrayOf(
        0x55,
        0xAA.toByte(),
        0x06,
        0x07,
        0x00,
        0xFE.toByte()
    )

    sealed interface TpmsUsbFrame {
        data class TireReading(
            val wheelCode: String,
            val pressurePsi: Float,
            val tempC: Int,
            val lowBattery: Boolean,
            val fastLeak: Boolean,
            val noSignal: Boolean,
            val rawHex: String
        ) : TpmsUsbFrame

        data class StatusAck(
            val rawHex: String
        ) : TpmsUsbFrame
    }

    class TpmsStreamParser {
        private val buffer = ArrayList<Byte>(256)

        companion object {
            private const val MAX_BUFFER_BYTES = 512
            private const val KPA_TO_PSI = 0.1450377f
            private const val KPA_PER_LSB = 3.44f
        }

        fun feed(bytes: ByteArray, length: Int = bytes.size): List<TpmsUsbFrame> {
            if (length <= 0) return emptyList()
            for (i in 0 until length) {
                buffer.add(bytes[i])
            }
            if (buffer.size > MAX_BUFFER_BYTES) {
                val excess = buffer.size - MAX_BUFFER_BYTES
                buffer.subList(0, excess).clear()
            }

            val frames = mutableListOf<TpmsUsbFrame>()
            while (buffer.size >= 6) {
                val h0 = buffer[0].toInt() and 0xFF
                val h1 = buffer[1].toInt() and 0xFF
                if (h0 != 0x55 || h1 != 0xAA) {
                    buffer.removeAt(0)
                    continue
                }

                val frameLen = buffer[2].toInt() and 0xFF
                if (frameLen !in 6..12) {
                    buffer.removeAt(0)
                    continue
                }
                if (buffer.size < frameLen) {
                    break
                }

                var xorSum = 0
                var addSum = 0
                for (i in 0 until frameLen - 1) {
                    val v = buffer[i].toInt() and 0xFF
                    xorSum = xorSum xor v
                    addSum = (addSum + v) and 0xFF
                }
                val expectedChecksum = buffer[frameLen - 1].toInt() and 0xFF
                if (expectedChecksum != (xorSum and 0xFF) && expectedChecksum != addSum) {
                    // Checksum mismatch: drop header byte to resync at next 0x55 0xAA boundary
                    buffer.removeAt(0)
                    continue
                }

                val packet = ByteArray(frameLen) { idx -> buffer[idx] }
                buffer.subList(0, frameLen).clear()
                decodePacket(packet)?.let { frames.add(it) }
            }
            return frames
        }

        fun reset() {
            buffer.clear()
        }

        private fun decodePacket(packet: ByteArray): TpmsUsbFrame? {
            val rawHex = packet.joinToString(" ") { b -> String.format("%02X", b.toInt() and 0xFF) }
            if (packet.size != 8) {
                return if (packet.size in setOf(6, 7, 9, 10, 11, 12)) {
                    TpmsUsbFrame.StatusAck(rawHex = rawHex)
                } else {
                    null
                }
            }

            val wheelCode = when (packet[3].toInt() and 0xFF) {
                0x00 -> "FL"
                0x01 -> "FR"
                0x10 -> "RL"
                0x11 -> "RR"
                else -> return TpmsUsbFrame.StatusAck(rawHex = rawHex)
            }

            val rawPressure = packet[4].toInt() and 0xFF
            val pressurePsi = (rawPressure * KPA_PER_LSB) * KPA_TO_PSI
            val tempC = (packet[5].toInt() and 0xFF) - 50
            val flags = packet[6].toInt() and 0xFF

            return TpmsUsbFrame.TireReading(
                wheelCode = wheelCode,
                pressurePsi = pressurePsi,
                tempC = tempC,
                lowBattery = (flags and 0x10) != 0,
                fastLeak = (flags and 0x08) != 0,
                noSignal = (flags and 0x20) != 0,
                rawHex = rawHex
            )
        }
    }
}
