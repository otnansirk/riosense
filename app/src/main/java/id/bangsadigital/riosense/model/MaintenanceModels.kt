package id.bangsadigital.riosense.model

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Health status of a scheduled vehicle maintenance / fast-moving part item.
 */
enum class MaintenanceStatus(val label: String) {
    OK("OK"),
    DUE_SOON("Due Soon"),
    OVERDUE("Overdue")
}

/**
 * Tracks how the vehicle odometer is currently synchronized.
 */
enum class OdometerSource {
    UNSYNCED,
    MANUAL_GPS,
    OBD
}

/**
 * A single permanent service history entry for a fast-moving part.
 */
data class ServiceRecord(
    val id: String,
    val dateMs: Long,
    val odometerKm: Int,
    val costIdr: Long = 0L,
    val note: String = ""
)

/**
 * Represents a single scheduled maintenance or fast-moving part with full permanent service history.
 */
data class MaintenanceItem(
    val id: String,
    val name: String,
    val category: String,
    val lastServiceDateMs: Long,
    val lastServiceOdometerKm: Int,
    val intervalMonths: Int,
    val intervalKm: Int,
    val isCustom: Boolean = false,
    val history: List<ServiceRecord> = emptyList()
) {
    val isRecorded: Boolean
        get() = lastServiceDateMs > 0L || history.isNotEmpty()

    val totalCostIdr: Long
        get() = history.sumOf { it.costIdr }

    val latestNote: String
        get() = history.firstOrNull()?.note.orEmpty()

    fun nextDueDateMs(): Long? {
        if (!isRecorded || intervalMonths <= 0) return null
        val cal = Calendar.getInstance()
        cal.timeInMillis = lastServiceDateMs
        cal.add(Calendar.MONTH, intervalMonths)
        return cal.timeInMillis
    }

    fun daysRemaining(nowMs: Long = System.currentTimeMillis()): Int? {
        val due = nextDueDateMs() ?: return null
        val diffMs = due - nowMs
        return if (diffMs >= 0L) {
            ((diffMs + TimeUnit.DAYS.toMillis(1) - 1L) / TimeUnit.DAYS.toMillis(1)).toInt()
        } else {
            (diffMs / TimeUnit.DAYS.toMillis(1)).toInt()
        }
    }

    fun nextDueOdometerKm(): Int? =
        if (isRecorded && intervalKm > 0 && lastServiceOdometerKm > 0) lastServiceOdometerKm + intervalKm else null

    fun kmRemaining(currentOdometerKm: Int): Int? {
        val dueKm = nextDueOdometerKm() ?: return null
        return dueKm - currentOdometerKm
    }

    fun evaluateStatus(
        nowMs: Long,
        currentOdometerKm: Int,
        remindDaysBefore: Int,
        remindKmBefore: Int
    ): MaintenanceStatus {
        if (!isRecorded) return MaintenanceStatus.OK
        val daysLeft = daysRemaining(nowMs)
        val kmLeft = kmRemaining(currentOdometerKm)

        val overdueByDate = daysLeft != null && daysLeft <= 0
        val overdueByKm = kmLeft != null && kmLeft <= 0
        if (overdueByDate || overdueByKm) return MaintenanceStatus.OVERDUE

        val soonByDate = daysLeft != null && daysLeft <= remindDaysBefore
        val soonByKm = kmLeft != null && kmLeft <= remindKmBefore
        if (soonByDate || soonByKm) return MaintenanceStatus.DUE_SOON

        return MaintenanceStatus.OK
    }

    fun quickSummary(nowMs: Long, currentOdometerKm: Int): String {
        if (!isRecorded) return "Not recorded yet"
        val parts = buildList {
            daysRemaining(nowMs)?.let { d ->
                when {
                    d < 0 -> add("Overdue ${-d}d")
                    d == 0 -> add("Due today")
                    else -> add("In ${d}d")
                }
            }
            kmRemaining(currentOdometerKm)?.let { km ->
                when {
                    km < 0 -> add("Over ${-km} km")
                    km == 0 -> add("0 km left")
                    else -> add("${String.format("%,d", km)} km left")
                }
            }
        }
        return if (parts.isEmpty()) "No schedule set" else parts.joinToString(" · ")
    }
}

/**
 * Aggregated maintenance reminder & spending state persisted locally on the Head Unit.
 */
data class MaintenanceState(
    val currentOdometerKm: Int = DEFAULT_ODOMETER_KM,
    val odometerSynced: Boolean = false,
    val odometerSource: OdometerSource = OdometerSource.UNSYNCED,
    val pendingObdOdometerKm: Int? = null,
    val remindDaysBefore: Int = DEFAULT_REMIND_DAYS_BEFORE,
    val remindKmBefore: Int = DEFAULT_REMIND_KM_BEFORE,
    val items: List<MaintenanceItem> = emptyList()
) {
    val totalMaintenanceCostIdr: Long
        get() = items.sumOf { it.totalCostIdr }

    companion object {
        const val DEFAULT_ODOMETER_KM = 0
        const val DEFAULT_REMIND_DAYS_BEFORE = 7
        const val DEFAULT_REMIND_KM_BEFORE = 500

        /**
         * Returns the authoritative Kia Indonesia / Kia Rio UB (1.4L Gamma 6MT) standard preset
         * `(intervalMonths, intervalKm)` for a given part ID, based on official 10k / 20k / 40k km
         * service milestones for tropical Indonesian driving conditions.
         */
        fun standardScheduleFor(itemId: String): Pair<Int, Int> = when (itemId) {
            "engine_oil" -> 6 to 10_000
            "tire_rotation" -> 6 to 10_000
            "air_cabin_filter" -> 12 to 20_000
            "ac_service" -> 12 to 20_000
            "coolant" -> 24 to 40_000
            "battery" -> 24 to 0
            "tires" -> 48 to 50_000
            "brake_pads" -> 24 to 40_000
            "trans_oil_plugs" -> 24 to 40_000
            else -> 12 to 10_000
        }

        /**
         * Recommended Kia Rio UB (2012–2016) fast-moving maintenance schedule templates.
         * Initialized with empty service history and 0 cost for clean fresh installs.
         */
        @Suppress("UNUSED_PARAMETER")
        fun defaultKiaRioItems(
            nowMs: Long = System.currentTimeMillis(),
            baseOdometerKm: Int = DEFAULT_ODOMETER_KM
        ): List<MaintenanceItem> {
            fun templateItem(
                id: String,
                name: String,
                category: String,
                intervalMonths: Int,
                intervalKm: Int
            ): MaintenanceItem = MaintenanceItem(
                id = id,
                name = name,
                category = category,
                lastServiceDateMs = 0L,
                lastServiceOdometerKm = 0,
                intervalMonths = intervalMonths,
                intervalKm = intervalKm,
                history = emptyList()
            )

            return listOf(
                templateItem(
                    id = "engine_oil",
                    name = "Engine Oil & Filter",
                    category = "Engine",
                    intervalMonths = 6,
                    intervalKm = 10000
                ),
                templateItem(
                    id = "air_cabin_filter",
                    name = "Air & Cabin Filter",
                    category = "Intake / AC",
                    intervalMonths = 12,
                    intervalKm = 20000
                ),
                templateItem(
                    id = "ac_service",
                    name = "AC Service & Flushing",
                    category = "AC",
                    intervalMonths = 12,
                    intervalKm = 20000
                ),
                templateItem(
                    id = "coolant",
                    name = "Engine Coolant",
                    category = "Cooling",
                    intervalMonths = 24,
                    intervalKm = 40000
                ),
                templateItem(
                    id = "battery",
                    name = "Battery / Accu",
                    category = "Electrical",
                    intervalMonths = 24,
                    intervalKm = 0
                ),
                templateItem(
                    id = "tire_rotation",
                    name = "Tire Rotation, Spooring & Balancing",
                    category = "Tires / Alignment",
                    intervalMonths = 6,
                    intervalKm = 10000
                ),
                templateItem(
                    id = "tires",
                    name = "Tires (Replacement)",
                    category = "Tires",
                    intervalMonths = 48,
                    intervalKm = 50000
                ),
                templateItem(
                    id = "brake_pads",
                    name = "Brake Pads & Fluid",
                    category = "Brakes",
                    intervalMonths = 24,
                    intervalKm = 40000
                ),
                templateItem(
                    id = "trans_oil_plugs",
                    name = "6MT Gear Oil & Spark Plugs",
                    category = "Drivetrain",
                    intervalMonths = 24,
                    intervalKm = 40000
                )
            )
        }
    }

    fun dueOrOverdueItems(nowMs: Long = System.currentTimeMillis()): List<MaintenanceItem> =
        items.filter {
            it.evaluateStatus(nowMs, currentOdometerKm, remindDaysBefore, remindKmBefore) != MaintenanceStatus.OK
        }.sortedBy {
            when (it.evaluateStatus(nowMs, currentOdometerKm, remindDaysBefore, remindKmBefore)) {
                MaintenanceStatus.OVERDUE -> 0
                MaintenanceStatus.DUE_SOON -> 1
                MaintenanceStatus.OK -> 2
            }
        }
}

fun formatIdr(amount: Long): String {
    if (amount <= 0L) return "Rp 0"
    val nf = NumberFormat.getIntegerInstance(Locale("in", "ID"))
    return "Rp ${nf.format(amount)}"
}
