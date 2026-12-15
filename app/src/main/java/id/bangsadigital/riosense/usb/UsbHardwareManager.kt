package id.bangsadigital.riosense.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.data.ObdCommandEngine
import id.bangsadigital.riosense.data.VehicleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent opt-in configuration for external USB-to-Serial hardware (OBD-II & TPMS).
 * Defaulting both OFF avoids claiming factory DVR/TPMS serial ports on unfamiliar Head Units
 * until the user explicitly enables the hardware they plugged in.
 */
object UsbHardwarePolicy {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_USB_OBD_ENABLED = "usb_obd_enabled"
    private const val KEY_USB_TPMS_ENABLED = "usb_tpms_enabled"

    private val _obdEnabled = MutableStateFlow(false)
    val obdEnabled: StateFlow<Boolean> = _obdEnabled.asStateFlow()

    private val _tpmsEnabled = MutableStateFlow(false)
    val tpmsEnabled: StateFlow<Boolean> = _tpmsEnabled.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _obdEnabled.value = prefs.getBoolean(KEY_USB_OBD_ENABLED, false)
        _tpmsEnabled.value = prefs.getBoolean(KEY_USB_TPMS_ENABLED, false)
    }

    fun setObdEnabled(context: Context, value: Boolean) {
        _obdEnabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USB_OBD_ENABLED, value)
            .apply()
    }

    fun setTpmsEnabled(context: Context, value: Boolean) {
        _tpmsEnabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USB_TPMS_ENABLED, value)
            .apply()
    }
}

/**
 * Coordinates automatic plug-and-play detection and concurrent streaming for dual USB serial
 * hardware on Android Head Units:
 *  - USB OBD-II adapters (ELM327 / STN1170 at 38400 / 115200 / 9600 bps)
 *  - External USB TPMS receivers (`0x55 0xAA` protocol at 19200 bps)
 *
 * Both devices can run simultaneously even when both use the same USB-UART bridge chip (e.g. CH340).
 */
class UsbHardwareManager(
    context: Context,
    private val repository: VehicleRepository
) {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private enum class UsbDeviceRole {
        PROBING,
        OBD2,
        TPMS
    }

    private data class ActiveUsbSession(
        val deviceName: String,
        @Volatile var role: UsbDeviceRole,
        @Volatile var port: UsbSerialPort? = null,
        val job: Job
    )

    private val sessions = ConcurrentHashMap<String, ActiveUsbSession>()
    private val pendingPermissions = Collections.synchronizedSet(HashSet<String>())
    private var started = false
    @Volatile private var allowObd: Boolean = false
    @Volatile private var allowTpms: Boolean = false

    companion object {
        private const val ACTION_USB_PERMISSION = "id.bangsadigital.riosense.USB_PERMISSION"
        private val OBD_BAUD_CANDIDATES = listOf(38400, 115200, 9600)
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val device = extractUsbDevice(intent)

            when (action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    if (device != null) {
                        handleAttachedDevice(device)
                    } else {
                        scanConnectedDevices()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    if (device != null) {
                        closeSession(device.deviceName)
                    }
                }
                ACTION_USB_PERMISSION -> {
                    if (device != null) {
                        pendingPermissions.remove(device.deviceName)
                        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                        if (granted || usbManager?.hasPermission(device) == true) {
                            startDeviceSession(device)
                        }
                    }
                }
            }
        }
    }

    fun syncConfig(obdEnabled: Boolean, tpmsEnabled: Boolean) {
        allowObd = obdEnabled
        allowTpms = tpmsEnabled
        if (!obdEnabled && !tpmsEnabled) {
            pause()
            return
        }
        sessions.entries
            .filter { (_, session) ->
                (!obdEnabled && session.role == UsbDeviceRole.OBD2) ||
                    (!tpmsEnabled && session.role == UsbDeviceRole.TPMS)
            }
            .map { it.key }
            .forEach { closeSession(it) }
        if (!started) {
            start()
        } else {
            scanConnectedDevices()
        }
    }

    fun start() {
        if (started) return
        if (!allowObd && !allowTpms) return
        started = true

        val usbEventsFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            appContext,
            usbReceiver,
            usbEventsFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        val permissionFilter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(
            appContext,
            usbReceiver,
            permissionFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        scanConnectedDevices()
    }

    fun scanConnectedDevices() {
        if (!allowObd && !allowTpms) return
        val mgr = usbManager ?: return
        val devices = runCatching { mgr.deviceList.values }.getOrNull() ?: return
        for (device in devices) {
            handleAttachedDevice(device)
        }
    }

    private fun pause() {
        if (started) {
            started = false
            runCatching { appContext.unregisterReceiver(usbReceiver) }
        }
        pendingPermissions.clear()
        sessions.keys.toList().forEach { closeSession(it) }
    }

    fun stop() {
        pause()
        scope.cancel()
    }

    private fun handleAttachedDevice(device: UsbDevice) {
        if (!allowObd && !allowTpms) return
        val mgr = usbManager ?: return
        if (!UsbSerialPort.isSupported(device)) return
        if (sessions.containsKey(device.deviceName)) return

        if (mgr.hasPermission(device)) {
            startDeviceSession(device)
        } else if (pendingPermissions.add(device.deviceName)) {
            val permIntent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(appContext, device.deviceId, permIntent, flags)
            runCatching { mgr.requestPermission(device, pi) }
                .onFailure { pendingPermissions.remove(device.deviceName) }
        }
    }

    private fun startDeviceSession(device: UsbDevice) {
        if (sessions.containsKey(device.deviceName)) return
        lateinit var session: ActiveUsbSession
        val job = scope.launch {
            try {
                probeAndRun(device, session)
            } finally {
                sessions.remove(device.deviceName, session)
                runCatching { session.port?.close() }
            }
        }
        session = ActiveUsbSession(
            deviceName = device.deviceName,
            role = UsbDeviceRole.PROBING,
            job = job
        )
        val existing = sessions.putIfAbsent(device.deviceName, session)
        if (existing != null) {
            job.cancel()
        }
    }

    private fun closeSession(deviceName: String) {
        pendingPermissions.remove(deviceName)
        val session = sessions.remove(deviceName) ?: return
        runCatching { session.port?.close() }
        session.job.cancel()
    }

    private fun hasClaimedRole(role: UsbDeviceRole): Boolean =
        sessions.values.any { it.role == role }

    private suspend fun probeAndRun(device: UsbDevice, session: ActiveUsbSession) {
        val mgr = usbManager ?: return
        val port = UsbSerialPort.open(mgr, device) ?: return
        session.port = port

        // 1. Probe External USB TPMS (19200 bps, binary 0x55 0xAA frame)
        val tpmsParser = TpmsUsbProtocol.TpmsStreamParser()
        if (allowTpms && !hasClaimedRole(UsbDeviceRole.TPMS) && port.configure(TpmsUsbProtocol.DEFAULT_BAUD_RATE)) {
            port.purgeInput()
            port.write(TpmsUsbProtocol.QUERY_ALL_SENSORS_CMD)
            val initialFrames = readTpmsWindow(port, tpmsParser, windowMs = 750L)
            if (initialFrames.isNotEmpty()) {
                session.role = UsbDeviceRole.TPMS
                runTpmsLoop(
                    port = port,
                    parser = tpmsParser,
                    initialFrames = initialFrames,
                    standbyUntilFirstFrame = false
                )
                return
            }
        }

        // 2. Probe ELM327 / STN1170 USB OBD-II across common baud rates
        if (allowObd && !hasClaimedRole(UsbDeviceRole.OBD2)) {
            for (baud in OBD_BAUD_CANDIDATES) {
                if (!scope.isActive || !allowObd) return
                if (!port.configure(baud)) continue
                port.purgeInput()
                val atzResp = sendObdCommand(port, "ATZ\r", timeoutMs = 1200L) ?: continue
                if (looksLikeElmAdapter(atzResp)) {
                    session.role = UsbDeviceRole.OBD2
                    for (cmd in ObdCommandEngine.INIT_SEQUENCE) {
                        if (cmd == "ATZ") continue
                        sendObdCommand(port, "$cmd\r", timeoutMs = 500L)
                    }
                    repository.onLiveObdConnected("${port.chipType.name} @ $baud bps")
                    runObdLoop(port)
                    return
                }
            }
        }

        // 3. Parked TPMS passive standby fallback (only when TPMS USB is explicitly enabled)
        if (allowTpms && !hasClaimedRole(UsbDeviceRole.TPMS) && port.configure(TpmsUsbProtocol.DEFAULT_BAUD_RATE)) {
            tpmsParser.reset()
            port.purgeInput()
            session.role = UsbDeviceRole.TPMS
            runTpmsLoop(
                port = port,
                parser = tpmsParser,
                initialFrames = emptyList(),
                standbyUntilFirstFrame = true
            )
        }
    }

    private suspend fun runObdLoop(port: UsbSerialPort) {
        try {
            // Attempt initial odometer read from Mode 01 PID A6 or Kia Cluster UDS 7C6
            readInitialOdometer(port)?.let { odoKm ->
                repository.onObdOdometerSignalReceived(odoKm)
            }

            var cycle = 0
            while (scope.isActive) {
                val rpmResp = sendObdCommand(port, "010C\r", timeoutMs = 450L) ?: break
                val rpm = ObdCommandEngine.parseRpm(rpmResp)

                val speedResp = sendObdCommand(port, "010D\r", timeoutMs = 450L) ?: break
                val speed = ObdCommandEngine.parseSpeedKmh(speedResp)

                var coolant: Int? = null
                var battery: Float? = null
                var auxPid: String? = null
                var auxFrame: String? = null

                if (cycle % 6 == 0) {
                    val coolantResp = sendObdCommand(port, "0105\r", timeoutMs = 450L) ?: break
                    coolant = ObdCommandEngine.parseCoolantTempC(coolantResp)
                    if (coolant != null) {
                        auxPid = "0105"
                        auxFrame = cleanRawFrame(coolantResp)
                    }

                    val voltResp = sendObdCommand(port, "ATRV\r", timeoutMs = 450L) ?: break
                    battery = ObdCommandEngine.parseBatteryVoltage(voltResp)
                    if (battery != null && auxPid == null) {
                        auxPid = "ATRV"
                        auxFrame = cleanRawFrame(voltResp)
                    }
                }

                if (rpm != null || speed != null || coolant != null || battery != null) {
                    val primaryPid = when {
                        speed != null -> "010D"
                        rpm != null -> "010C"
                        else -> auxPid
                    }
                    val primaryFrame = when {
                        speed != null -> cleanRawFrame(speedResp)
                        rpm != null -> cleanRawFrame(rpmResp)
                        else -> auxFrame
                    }
                    repository.applyLiveObdTelemetry(
                        speedKmh = speed,
                        rpm = rpm,
                        coolantTempC = coolant,
                        batteryVoltage = battery,
                        rawFrame = primaryFrame,
                        pid = primaryPid
                    )
                }

                cycle++
                delay(300L)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Port disconnected or I/O error
        } finally {
            repository.onLiveObdDisconnected()
        }
    }

    private suspend fun readInitialOdometer(port: UsbSerialPort): Int? {
        val pidA6 = sendObdCommand(port, "01A6\r", timeoutMs = 700L)
        val fromA6 = pidA6?.let { ObdCommandEngine.parseOdometer01A6(it) }
        if (fromA6 != null) return fromA6

        sendObdCommand(port, "ATSH7C6\r", timeoutMs = 400L)
        val cluResp = sendObdCommand(port, "22B001\r", timeoutMs = 700L)
        sendObdCommand(port, "ATSH7E0\r", timeoutMs = 400L)
        return cluResp?.let { ObdCommandEngine.parseKiaClusterOdometer(it) }
    }

    private suspend fun runTpmsLoop(
        port: UsbSerialPort,
        parser: TpmsUsbProtocol.TpmsStreamParser,
        initialFrames: List<TpmsUsbProtocol.TpmsUsbFrame>,
        standbyUntilFirstFrame: Boolean
    ) {
        var announcedConnected = !standbyUntilFirstFrame
        var hasTireReading = false
        val deviceLabel = "${port.chipType.name} USB TPMS"

        if (announcedConnected) {
            repository.onLiveTpmsConnected(deviceLabel)
        }

        fun handleFrames(frames: List<TpmsUsbProtocol.TpmsUsbFrame>) {
            if (frames.isEmpty()) return
            if (!announcedConnected) {
                announcedConnected = true
                repository.onLiveTpmsConnected(deviceLabel)
            }
            for (frame in frames) {
                if (frame is TpmsUsbProtocol.TpmsUsbFrame.TireReading && !frame.noSignal) {
                    hasTireReading = true
                    repository.applyLiveTpmsReading(
                        code = frame.wheelCode,
                        pressurePsi = frame.pressurePsi,
                        tempC = frame.tempC,
                        rawHex = frame.rawHex
                    )
                }
            }
        }

        try {
            handleFrames(initialFrames)
            val buf = ByteArray(128)
            var lastQueryAtMs = SystemClock.elapsedRealtime()

            while (scope.isActive) {
                val readLen = port.read(buf, timeoutMs = 500)
                if (readLen < 0) break

                if (readLen > 0) {
                    val frames = parser.feed(buf, readLen)
                    handleFrames(frames)
                } else {
                    val nowMs = SystemClock.elapsedRealtime()
                    val requeryIntervalMs = if (!announcedConnected) 10_000L else 15_000L
                    if ((!announcedConnected || !hasTireReading) && nowMs - lastQueryAtMs >= requeryIntervalMs) {
                        if (port.write(TpmsUsbProtocol.QUERY_ALL_SENSORS_CMD) < 0) break
                        lastQueryAtMs = nowMs
                    }
                    delay(40L)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Port disconnected or I/O error
        } finally {
            if (announcedConnected) {
                repository.onLiveTpmsDisconnected()
            }
        }
    }

    private fun readTpmsWindow(
        port: UsbSerialPort,
        parser: TpmsUsbProtocol.TpmsStreamParser,
        windowMs: Long
    ): List<TpmsUsbProtocol.TpmsUsbFrame> {
        val collected = mutableListOf<TpmsUsbProtocol.TpmsUsbFrame>()
        val buf = ByteArray(128)
        val deadline = SystemClock.elapsedRealtime() + windowMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val readLen = port.read(buf, timeoutMs = 150)
            if (readLen < 0) break
            if (readLen > 0) {
                collected += parser.feed(buf, readLen)
                if (collected.isNotEmpty()) break
            }
        }
        return collected
    }

    private fun sendObdCommand(
        port: UsbSerialPort,
        command: String,
        timeoutMs: Long = 500L
    ): String? {
        val bytes = command.toByteArray(Charsets.US_ASCII)
        if (port.write(bytes, timeoutMs = 400) < 0) return null

        val sb = StringBuilder()
        val buf = ByteArray(128)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val readLen = port.read(buf, timeoutMs = 120)
            if (readLen < 0) return null
            if (readLen > 0) {
                for (i in 0 until readLen) {
                    val c = (buf[i].toInt() and 0xFF).toChar()
                    if (c != '\u0000') {
                        sb.append(c)
                    }
                }
                if (sb.indexOf('>') >= 0) break
            }
        }
        return sb.toString()
    }

    private fun looksLikeElmAdapter(response: String): Boolean {
        val upper = response.uppercase()
        return upper.contains("ELM") ||
            upper.contains("STN") ||
            upper.contains("OBD") ||
            upper.contains(">")
    }

    private fun cleanRawFrame(response: String): String {
        return response
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(">", "")
            .trim()
            .replace(Regex("\\s+"), " ")
            .ifEmpty { "OK" }
    }

    private fun extractUsbDevice(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) as? UsbDevice
        }
    }
}
