package id.bangsadigital.riosense.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

enum class UsbChipType {
    CH340,
    FTDI,
    CP210X,
    PL2303,
    CDC_ACM
}

/**
 * Pure-Kotlin USB-to-Serial transport built on Android's native [UsbManager] Host API.
 * Supports CH340/CH341, FTDI FT232R/FT231X, Silicon Labs CP210x, Prolific PL2303, and CDC-ACM
 * without requiring external AAR/JitPack dependencies.
 */
class UsbSerialPort private constructor(
    val device: UsbDevice,
    val chipType: UsbChipType,
    private val connection: UsbDeviceConnection,
    private val dataInterface: UsbInterface,
    private val controlInterface: UsbInterface?,
    private val inEndpoint: UsbEndpoint,
    private val outEndpoint: UsbEndpoint
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val ftdiRawBuffer = ByteArray(4096)

    companion object {
        private const val VENDOR_CH340 = 0x1A86
        private const val VENDOR_FTDI = 0x0403
        private const val VENDOR_CP210X = 0x10C4
        private const val VENDOR_PL2303 = 0x067B

        private val CH340_PIDS = setOf(0x7523, 0x7522, 0x5523, 0x5512)
        private val FTDI_PIDS = setOf(0x6001, 0x6010, 0x6011, 0x6014, 0x6015)
        private val CP210X_PIDS = setOf(0xEA60, 0xEA70, 0xEA71, 0xEA61)
        private val PL2303_PIDS = setOf(0x2303, 0x23A3, 0x23B3, 0x23C3, 0x23D3, 0x23E3, 0x23F3)

        fun detectChipType(device: UsbDevice): UsbChipType? {
            return when (device.vendorId) {
                VENDOR_CH340 -> if (device.productId in CH340_PIDS || findBulkDataEndpoints(device) != null) UsbChipType.CH340 else null
                VENDOR_FTDI -> if (device.productId in FTDI_PIDS || findBulkDataEndpoints(device) != null) UsbChipType.FTDI else null
                VENDOR_CP210X -> if (device.productId in CP210X_PIDS || findBulkDataEndpoints(device) != null) UsbChipType.CP210X else null
                VENDOR_PL2303 -> if (device.productId in PL2303_PIDS || findBulkDataEndpoints(device) != null) UsbChipType.PL2303 else null
                else -> {
                    val hasCdcInterface = (0 until device.interfaceCount).any { idx ->
                        val cls = device.getInterface(idx).interfaceClass
                        cls == UsbConstants.USB_CLASS_COMM || cls == UsbConstants.USB_CLASS_CDC_DATA
                    }
                    if (hasCdcInterface && findBulkDataEndpoints(device) != null) {
                        UsbChipType.CDC_ACM
                    } else {
                        null
                    }
                }
            }
        }

        fun isSupported(device: UsbDevice): Boolean = detectChipType(device) != null

        fun open(usbManager: UsbManager, device: UsbDevice): UsbSerialPort? {
            val chipType = detectChipType(device) ?: return null
            val endpoints = findBulkDataEndpoints(device) ?: return null
            val (dataIface, inEp, outEp) = endpoints

            val controlIface = (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull { iface ->
                    iface.id != dataIface.id && iface.interfaceClass == UsbConstants.USB_CLASS_COMM
                }

            val conn = usbManager.openDevice(device) ?: return null
            if (!conn.claimInterface(dataIface, true)) {
                conn.close()
                return null
            }
            if (controlIface != null && !conn.claimInterface(controlIface, true)) {
                conn.releaseInterface(dataIface)
                conn.close()
                return null
            }

            return UsbSerialPort(
                device = device,
                chipType = chipType,
                connection = conn,
                dataInterface = dataIface,
                controlInterface = controlIface,
                inEndpoint = inEp,
                outEndpoint = outEp
            )
        }

        private fun findBulkDataEndpoints(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
            // Prefer explicit CDC Data / vendor-specific interface first
            val interfaces = (0 until device.interfaceCount).map { device.getInterface(it) }
            val ordered = interfaces.sortedBy { iface ->
                when (iface.interfaceClass) {
                    UsbConstants.USB_CLASS_CDC_DATA -> 0
                    UsbConstants.USB_CLASS_VENDOR_SPEC -> 1
                    else -> 2
                }
            }
            for (iface in ordered) {
                var bulkIn: UsbEndpoint? = null
                var bulkOut: UsbEndpoint? = null
                for (i in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(i)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN && bulkIn == null) {
                            bulkIn = ep
                        } else if (ep.direction == UsbConstants.USB_DIR_OUT && bulkOut == null) {
                            bulkOut = ep
                        }
                    }
                }
                if (bulkIn != null && bulkOut != null) {
                    return Triple(iface, bulkIn, bulkOut)
                }
            }
            return null
        }
    }

    /** Configures 8N1 serial framing, asserts DTR+RTS, and applies [baudRate]. */
    fun configure(baudRate: Int): Boolean {
        if (closed.get()) return false
        return when (chipType) {
            UsbChipType.CH340 -> configureCh340(baudRate)
            UsbChipType.FTDI -> configureFtdi(baudRate)
            UsbChipType.CP210X -> configureCp210x(baudRate)
            UsbChipType.PL2303, UsbChipType.CDC_ACM -> configureCdcOrPl2303(baudRate)
        }
    }

    private fun configureCh340(baudRate: Int): Boolean {
        // Basic CH340/CH341 init + 8N1 LCR + DTR/RTS handshake
        if (controlOut(0x40, 0xA1, 0x0000, 0x0000) < 0) return false
        controlOut(0x40, 0x9A, 0x2518, 0x00C3)

        // Exact 12 MHz CH340 baudrate divisor calculation
        var factor = 1532620800L / baudRate.coerceAtLeast(300)
        var divisor = 3
        while (factor > 0xFFF0L && divisor > 0) {
            factor = factor shr 3
            divisor--
        }
        if (factor > 0xFFF0L) return false
        factor = 0x10000L - factor
        val a = (((factor and 0xFF00L) or divisor.toLong()) or 0x80L).toInt()
        val b = (factor and 0xFFL).toInt()
        if (controlOut(0x40, 0x9A, 0x1312, a) < 0) return false
        if (controlOut(0x40, 0x9A, 0x0F2C, b) < 0) return false

        // Assert DTR + RTS (active low bits 5 & 6 -> 0x9F or 0x60; 0x9F keeps CTS/DSR/DCD enabled)
        controlOut(0x40, 0xA4, 0x009F, 0x0000)
        return true
    }

    private fun configureFtdi(baudRate: Int): Boolean {
        val portIndex = dataInterface.id + 1
        // Reset UART
        if (controlOut(0x40, 0x00, 0x0000, portIndex) < 0) return false
        // 8 data bits, No parity, 1 stop bit
        controlOut(0x40, 0x04, 0x0008, portIndex)
        // Standard integer baud divisor from 3 MHz base clock
        val divisor = (3_000_000 / baudRate.coerceAtLeast(300)).coerceIn(1, 0x3FFF)
        controlOut(0x40, 0x03, divisor and 0xFFFF, portIndex)
        // Assert DTR + RTS
        controlOut(0x40, 0x01, 0x0303, portIndex)
        return true
    }

    private fun configureCp210x(baudRate: Int): Boolean {
        val ifaceNum = dataInterface.id
        // Enable UART
        if (controlOut(0x41, 0x00, 0x0001, ifaceNum) < 0) return false
        // 8N1 line control
        controlOut(0x41, 0x03, 0x0800, ifaceNum)
        // DTR + RTS
        controlOut(0x41, 0x07, 0x0303, ifaceNum)
        // Set baudrate (4-byte little endian)
        val baudBytes = byteArrayOf(
            (baudRate and 0xFF).toByte(),
            ((baudRate shr 8) and 0xFF).toByte(),
            ((baudRate shr 16) and 0xFF).toByte(),
            ((baudRate shr 24) and 0xFF).toByte()
        )
        return controlOut(0x41, 0x1E, 0x0000, ifaceNum, baudBytes) >= 0
    }

    private fun configureCdcOrPl2303(baudRate: Int): Boolean {
        val ctrlIface = controlInterface?.id ?: dataInterface.id
        if (chipType == UsbChipType.PL2303) {
            // PL2303 vendor init control sequence (best-effort)
            val scratch = ByteArray(1)
            connection.controlTransfer(0xC0, 0x01, 0x8484, 0, scratch, 1, 300)
            controlOut(0x40, 0x01, 0x0404, 0)
            connection.controlTransfer(0xC0, 0x01, 0x8484, 0, scratch, 1, 300)
            connection.controlTransfer(0xC0, 0x01, 0x8383, 0, scratch, 1, 300)
            connection.controlTransfer(0xC0, 0x01, 0x8484, 0, scratch, 1, 300)
            controlOut(0x40, 0x01, 0x0404, 1)
            connection.controlTransfer(0xC0, 0x01, 0x8484, 0, scratch, 1, 300)
            connection.controlTransfer(0xC0, 0x01, 0x8383, 0, scratch, 1, 300)
            controlOut(0x40, 0x01, 0x0000, 1)
            controlOut(0x40, 0x01, 0x0001, 0)
            controlOut(0x40, 0x01, 0x0002, 0x0044)
        }

        // Standard USB CDC SET_LINE_CODING (7 bytes: 4-byte LE baudrate, 1 stop bit, no parity, 8 data bits)
        val lineCoding = byteArrayOf(
            (baudRate and 0xFF).toByte(),
            ((baudRate shr 8) and 0xFF).toByte(),
            ((baudRate shr 16) and 0xFF).toByte(),
            ((baudRate shr 24) and 0xFF).toByte(),
            0x00, // 1 stop bit
            0x00, // None parity
            0x08  // 8 data bits
        )
        val ok = controlOut(0x21, 0x20, 0x0000, ctrlIface, lineCoding) >= 0
        // SET_CONTROL_LINE_STATE: DTR (0x01) | RTS (0x02)
        controlOut(0x21, 0x22, 0x0003, ctrlIface)
        return ok
    }

    private fun controlOut(
        requestType: Int,
        request: Int,
        value: Int,
        index: Int,
        payload: ByteArray? = null
    ): Int {
        return connection.controlTransfer(
            requestType,
            request,
            value,
            index,
            payload,
            payload?.size ?: 0,
            500
        )
    }

    fun write(data: ByteArray, timeoutMs: Int = 500): Int {
        if (closed.get()) return -1
        var offset = 0
        val maxChunk = outEndpoint.maxPacketSize.coerceAtLeast(64)
        while (offset < data.size) {
            val len = minOf(maxChunk, data.size - offset)
            val slice = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
            val sent = connection.bulkTransfer(outEndpoint, slice, len, timeoutMs)
            if (sent < 0) return -1
            offset += sent
            if (sent == 0) break
        }
        return offset
    }

    /**
     * Reads up to [buffer].size payload bytes.
     * Returns `0` on normal USB read timeout, or `-1` if the port is closed or disconnected.
     */
    fun read(buffer: ByteArray, timeoutMs: Int = 300): Int {
        if (closed.get() || buffer.isEmpty()) return -1
        if (chipType != UsbChipType.FTDI) {
            val readLen = connection.bulkTransfer(inEndpoint, buffer, buffer.size, timeoutMs)
            if (readLen < 0) {
                return if (closed.get()) -1 else 0
            }
            return readLen
        }

        // FTDI prepends 2 modem-status bytes to every IN USB packet (inEndpoint.maxPacketSize)
        val packetSize = inEndpoint.maxPacketSize.coerceIn(16, 512)
        val requestLen = minOf(ftdiRawBuffer.size, buffer.size + ((buffer.size / packetSize) + 2) * 2)
        val rawLen = connection.bulkTransfer(inEndpoint, ftdiRawBuffer, requestLen, timeoutMs)
        if (rawLen <= 0) {
            return if (closed.get()) -1 else 0
        }

        var outPos = 0
        var inPos = 0
        while (inPos < rawLen && outPos < buffer.size) {
            val chunkEnd = minOf(rawLen, inPos + packetSize)
            val payloadStart = inPos + 2
            if (payloadStart < chunkEnd) {
                val copyLen = minOf(chunkEnd - payloadStart, buffer.size - outPos)
                System.arraycopy(ftdiRawBuffer, payloadStart, buffer, outPos, copyLen)
                outPos += copyLen
            }
            inPos = chunkEnd
        }
        return outPos
    }

    fun purgeInput() {
        if (closed.get()) return
        if (chipType == UsbChipType.FTDI) {
            controlOut(0x40, 0x00, 0x0001, dataInterface.id + 1)
        } else if (chipType == UsbChipType.CP210X) {
            controlOut(0x41, 0x12, 0x0003, dataInterface.id)
        }
        val drain = ByteArray(256)
        repeat(4) {
            if (read(drain, timeoutMs = 25) <= 0) return
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { controlInterface?.let { connection.releaseInterface(it) } }
        runCatching { connection.releaseInterface(dataInterface) }
        runCatching { connection.close() }
    }
}
