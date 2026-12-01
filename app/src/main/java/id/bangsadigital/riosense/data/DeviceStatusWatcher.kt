package id.bangsadigital.riosense.data

import id.bangsadigital.riosense.model.OdometerSource
import id.bangsadigital.riosense.ui.components.DeviceStatusEvent
import id.bangsadigital.riosense.ui.components.DeviceStatusType
import id.bangsadigital.riosense.ui.components.IslandSignals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Turns hardware state changes into short Dynamic Island status events (shown ~3 s, then gone):
 * OBD-II connected / disconnected, TPMS active, a tire sensor going silent, odometer synced from OBD.
 * Only transitions are reported (never the initial state at app start), so the island stays quiet.
 */
class DeviceStatusWatcher(
    private val repository: VehicleRepository,
    private val context: android.content.Context
) {

    private val reportedSilentTires = mutableSetOf<String>()

    fun start(scope: CoroutineScope) {
        // Low internal storage: the most common reason a head unit gets slower over time.
        // Shown once per low episode; re-arms only after free space recovers above 15 %.
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            delay(20_000L) // stay out of the way during startup
            val prefs = context.getSharedPreferences("riosense_persistent_state", android.content.Context.MODE_PRIVATE)
            while (true) {
                val health = SystemHealth.snapshot(context)
                val notified = prefs.getBoolean(KEY_STORAGE_LOW_NOTIFIED, false)
                if (health.isStorageLow && !notified) {
                    prefs.edit().putBoolean(KEY_STORAGE_LOW_NOTIFIED, true).apply()
                    emit(DeviceStatusType.STORAGE_LOW, detail = health.freeStoragePercent.toString())
                } else if (notified && health.freeStoragePercent >= SystemHealth.STORAGE_RECOVERED_PERCENT) {
                    prefs.edit().putBoolean(KEY_STORAGE_LOW_NOTIFIED, false).apply()
                }

                // Many head units only "sleep" when the engine stops; after weeks without a real reboot,
                // leaks in vendor system services pile up. Suggest a restart once per boot after 14 days.
                val uptimeMs = android.os.SystemClock.elapsedRealtime()
                val bootId = (System.currentTimeMillis() - uptimeMs) / 60_000L // boot time, minute precision
                if (uptimeMs > RESTART_SUGGEST_MS && prefs.getLong(KEY_RESTART_NOTIFIED_BOOT, -1L) != bootId) {
                    prefs.edit().putLong(KEY_RESTART_NOTIFIED_BOOT, bootId).apply()
                    emit(DeviceStatusType.RESTART_SUGGESTED, detail = (uptimeMs / (24 * 60 * 60_000L)).toString())
                }
                delay(6 * 60 * 60_000L)
            }
        }

        // OBD transitions
        scope.launch {
            var prevObd: Boolean? = null
            repository.telemetry.collect { t ->
                if (prevObd != null && prevObd != t.obdConnected) {
                    emit(if (t.obdConnected) DeviceStatusType.OBD_CONNECTED else DeviceStatusType.OBD_DISCONNECTED)
                }
                prevObd = t.obdConnected
            }
        }

        // TPMS: ONE summary per activation. Sensors report one by one (and many sleep while parked), so:
        // all 4 seen -> "TPMS active · 4 tires" right away; otherwise, after ~2 min of real driving,
        // name the tires that never reported ("rear right sensor not detected").
        scope.launch {
            var wasActive = repository.telemetry.value.tpmsSignalAvailable // initial state is never reported
            var pending = false
            var drivenMs = 0L
            while (true) {
                delay(TPMS_TICK_MS)
                val t = repository.telemetry.value
                if (!t.tpmsSignalAvailable) {
                    wasActive = false
                    pending = false
                    continue
                }
                if (!wasActive) {
                    wasActive = true
                    pending = true
                    drivenMs = 0L
                }
                if (!pending) continue
                if (t.speedKmh > 20) drivenMs += TPMS_TICK_MS
                val seen = repository.tireLastSeenSnapshot().keys
                val missing = ALL_TIRES.filter { it !in seen }
                when {
                    missing.isEmpty() -> {
                        emit(DeviceStatusType.TPMS_ACTIVE, detail = ALL_TIRES.size.toString())
                        pending = false
                    }
                    drivenMs >= TPMS_CHECK_DRIVE_MS -> {
                        emit(DeviceStatusType.TIRE_NOT_DETECTED, detail = missing.joinToString(","))
                        pending = false
                    }
                }
            }
        }

        // Odometer auto-synced from OBD (source switches to OBD)
        scope.launch {
            var prevSource: OdometerSource? = null
            repository.maintenance.collect { m ->
                if (prevSource != null && prevSource != OdometerSource.OBD &&
                    m.odometerSource == OdometerSource.OBD && m.odometerSynced
                ) {
                    emit(DeviceStatusType.ODO_SYNCED, detail = m.currentOdometerKm.toString())
                }
                prevSource = m.odometerSource
            }
        }

        // A tire sensor that went silent while driving (sensors legitimately sleep when parked)
        scope.launch {
            while (true) {
                delay(30_000L)
                val t = repository.telemetry.value
                if (!t.tpmsSignalAvailable) continue
                val now = System.currentTimeMillis()
                repository.tireLastSeenSnapshot().forEach { (code, lastSeen) ->
                    val silent = now - lastSeen > TIRE_SILENT_MS
                    if (silent && t.speedKmh > 20 && code !in reportedSilentTires) {
                        reportedSilentTires += code
                        emit(DeviceStatusType.TIRE_SIGNAL_LOST, detail = code)
                    } else if (!silent) {
                        reportedSilentTires -= code
                    }
                }
            }
        }
    }

    private fun emit(type: DeviceStatusType, detail: String = "") {
        IslandSignals.deviceStatus.value = DeviceStatusEvent(type = type, detail = detail)
    }

    private companion object {
        const val TIRE_SILENT_MS = 10 * 60_000L
        const val TPMS_TICK_MS = 5_000L
        /** Real driving (> 20 km/h) before a never-seen tire sensor is reported (sleeping sensors wake on rolling). */
        const val TPMS_CHECK_DRIVE_MS = 2 * 60_000L
        val ALL_TIRES = listOf("FL", "FR", "RL", "RR")
        const val KEY_STORAGE_LOW_NOTIFIED = "storage_low_notified"
        const val KEY_RESTART_NOTIFIED_BOOT = "restart_suggest_boot_id"
        const val RESTART_SUGGEST_MS = 14L * 24 * 60 * 60_000L
    }
}
