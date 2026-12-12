package id.bangsadigital.riosense.model

import androidx.compose.ui.graphics.Color

enum class KiaRioPaintColor(
    val displayName: String,
    val primaryHex: Color,
    val highlightHex: Color,
    val shadowHex: Color
) {
    SNOW_WHITE_PEARL(
        displayName = "Snow White Pearl",
        primaryHex = Color(0xFFF3F5F8),
        highlightHex = Color(0xFFFFFFFF),
        shadowHex = Color(0xFFB8C0CC)
    ),
    BRIGHT_SILVER(
        displayName = "Bright Silver",
        primaryHex = Color(0xFFBFC6CF),
        highlightHex = Color(0xFFE3E8EE),
        shadowHex = Color(0xFF7D8590)
    ),
    SIGNAL_RED(
        displayName = "Signal Red",
        primaryHex = Color(0xFFC81D25),
        highlightHex = Color(0xFFFF4D58),
        shadowHex = Color(0xFF750B10)
    ),
    WENDY_BROWN(
        displayName = "Wendy Brown",
        primaryHex = Color(0xFF6E5343),
        highlightHex = Color(0xFF987662),
        shadowHex = Color(0xFF3E2D23)
    ),
    AURORA_BLACK(
        displayName = "Aurora Black",
        primaryHex = Color(0xFF23272F),
        highlightHex = Color(0xFF454C59),
        shadowHex = Color(0xFF0E1015)
    )
}

data class LightState(
    val parkingLights: Boolean = false,
    val lowBeam: Boolean = false,
    val highBeam: Boolean = false,
    val fogLights: Boolean = false,
    val leftTurn: Boolean = false,
    val rightTurn: Boolean = false,
    val hazard: Boolean = false,
    val brake: Boolean = false
)

data class DoorState(
    val frontLeftOpen: Boolean = false,
    val frontRightOpen: Boolean = false,
    val rearLeftOpen: Boolean = false,
    val rearRightOpen: Boolean = false,
    val trunkOpen: Boolean = false
) {
    val anyDoorOpen: Boolean
        get() = frontLeftOpen || frontRightOpen || rearLeftOpen || rearRightOpen || trunkOpen

    fun openDoorNames(): List<String> = buildList {
        if (frontLeftOpen) add("Front-Left Door (FL)")
        if (frontRightOpen) add("Front-Right Door (FR)")
        if (rearLeftOpen) add("Rear-Left Door (RL)")
        if (rearRightOpen) add("Rear-Right Door (RR)")
        if (trunkOpen) add("Tailgate / Trunk")
    }
}

data class TireInfo(
    val code: String,
    val label: String,
    val pressurePsi: Float,
    val tempC: Int
) {
    fun isPressureAlert(lowPsi: Float, highPsi: Float): Boolean =
        pressurePsi < lowPsi || pressurePsi > highPsi

    fun isTempAlert(highTempC: Int): Boolean =
        tempC >= highTempC

    fun isAlert(lowPsi: Float, highPsi: Float, highTempC: Int): Boolean =
        isPressureAlert(lowPsi, highPsi) || isTempAlert(highTempC)
}

data class TpmsState(
    val frontLeft: TireInfo = TireInfo("FL", "Front Left", 32.0f, 34),
    val frontRight: TireInfo = TireInfo("FR", "Front Right", 32.0f, 35),
    val rearLeft: TireInfo = TireInfo("RL", "Rear Left", 31.5f, 34),
    val rearRight: TireInfo = TireInfo("RR", "Rear Right", 31.5f, 34)
) {
    fun alertTires(lowPsi: Float, highPsi: Float, highTempC: Int): List<TireInfo> =
        listOf(frontLeft, frontRight, rearLeft, rearRight).filter {
            it.isAlert(lowPsi, highPsi, highTempC)
        }
}

enum class WelcomeSoundMode {
    OFF,
    CHIME,
    VOICE
}

enum class VoiceSttMode {
    OFFLINE,
    SYSTEM
}

enum class VoiceButtonStyle {
    TOP_BAR,
    FLOATING
}

enum class TopBarBrandLogo {
    RIOSENSE,
    KIA_CLASSIC,
    KIA_MODERN
}

enum class HomeStageBackdropMode {
    DEFAULT_STUDIO,
    LIVE_MAP
}

enum class MapPoiCategory {
    FUEL,
    MINIMARKET,
    MOSQUE,
    REST_AREA,
    WORKSHOP
}

data class VehicleTelemetry(
    val speedKmh: Int = 0,
    val gpsSpeedKmh: Int = 0,
    val gpsSignalActive: Boolean = false,
    val rpm: Int = 0,
    val coolantTempC: Int = 0,
    val batteryVoltage: Float = 0f,
    val gear: String = "N",
    val centralLocked: Boolean = true,
    val doors: DoorState = DoorState(),
    val lights: LightState = LightState(),
    val tpms: TpmsState = TpmsState(),
    val tpmsSignalAvailable: Boolean = false,
    val paintColor: KiaRioPaintColor = KiaRioPaintColor.SNOW_WHITE_PEARL,
    val speedLockAlarmThresholdKmh: Int = DEFAULT_SPEED_LOCK_THRESHOLD_KMH,
    val tpmsLowThresholdPsi: Float = DEFAULT_TPMS_LOW_PSI,
    val tpmsHighThresholdPsi: Float = DEFAULT_TPMS_HIGH_PSI,
    val tpmsHighTempC: Int = DEFAULT_TPMS_HIGH_TEMP_C,
    val coolantOverheatThresholdC: Int = DEFAULT_COOLANT_OVERHEAT_C,
    val batteryLowThresholdV: Float = DEFAULT_BATTERY_LOW_V,
    val batteryHighThresholdV: Float = DEFAULT_BATTERY_HIGH_V,
    val obdConnected: Boolean = false,
    val simulatorMode: Boolean = false,
    val isMinimized: Boolean = false,
    val audioAlarmMuted: Boolean = false,
    val engineOffVoiceReminderEnabled: Boolean = true,
    val welcomeSoundMode: WelcomeSoundMode = WelcomeSoundMode.VOICE,
    val voiceSttMode: VoiceSttMode = VoiceSttMode.OFFLINE,
    val voiceButtonStyle: VoiceButtonStyle = VoiceButtonStyle.TOP_BAR,
    val tripRecordingEnabled: Boolean = true,
    val topBarBrandLogo: TopBarBrandLogo = TopBarBrandLogo.RIOSENSE,
    val roadEffectEnabled: Boolean = true,
    val homeStageBackdropMode: HomeStageBackdropMode = HomeStageBackdropMode.DEFAULT_STUDIO,
    val liveMapPoiCategories: Set<MapPoiCategory> = DEFAULT_LIVE_MAP_POI_CATEGORIES,
    val liveLatitude: Double? = null,
    val liveLongitude: Double? = null,
    val liveBearingDeg: Float = 0f,
    val hasLiveBearing: Boolean = false
) {
    companion object {
        const val DEFAULT_SPEED_LOCK_THRESHOLD_KMH = 20
        const val DEFAULT_TPMS_LOW_PSI = 26.0f
        const val DEFAULT_TPMS_HIGH_PSI = 38.0f
        const val DEFAULT_TPMS_HIGH_TEMP_C = 40
        const val DEFAULT_COOLANT_OVERHEAT_C = 102
        const val DEFAULT_BATTERY_LOW_V = 11.8f
        const val DEFAULT_BATTERY_HIGH_V = 15.0f
        val DEFAULT_LIVE_MAP_POI_CATEGORIES: Set<MapPoiCategory> = setOf(
            MapPoiCategory.FUEL,
            MapPoiCategory.MINIMARKET
        )
    }

    val displaySpeedKmh: Int
        get() = if (obdConnected) speedKmh else gpsSpeedKmh

    val isSpeedUnlockAlarm: Boolean
        get() = obdConnected && speedKmh >= speedLockAlarmThresholdKmh && !centralLocked

    val isMovingWithDoorOpen: Boolean
        get() = obdConnected && speedKmh > 3 && doors.anyDoorOpen

    val isCoolantOverheat: Boolean
        get() = obdConnected && coolantTempC >= coolantOverheatThresholdC

    val isBatteryLow: Boolean
        get() = obdConnected && batteryVoltage > 0f && batteryVoltage <= batteryLowThresholdV

    val isBatteryHigh: Boolean
        get() = obdConnected && batteryVoltage >= batteryHighThresholdV

    val isBatteryAlert: Boolean
        get() = isBatteryLow || isBatteryHigh

    val isCustomAlertSettings: Boolean
        get() = speedLockAlarmThresholdKmh != DEFAULT_SPEED_LOCK_THRESHOLD_KMH ||
            kotlin.math.abs(tpmsLowThresholdPsi - DEFAULT_TPMS_LOW_PSI) > 0.05f ||
            kotlin.math.abs(tpmsHighThresholdPsi - DEFAULT_TPMS_HIGH_PSI) > 0.05f ||
            tpmsHighTempC != DEFAULT_TPMS_HIGH_TEMP_C ||
            coolantOverheatThresholdC != DEFAULT_COOLANT_OVERHEAT_C ||
            kotlin.math.abs(batteryLowThresholdV - DEFAULT_BATTERY_LOW_V) > 0.05f ||
            kotlin.math.abs(batteryHighThresholdV - DEFAULT_BATTERY_HIGH_V) > 0.05f

    val alertTires: List<TireInfo>
        get() = if (tpmsSignalAvailable) {
            tpms.alertTires(tpmsLowThresholdPsi, tpmsHighThresholdPsi, tpmsHighTempC)
        } else {
            emptyList()
        }

    val hasAnyCriticalAlert: Boolean
        get() = doors.anyDoorOpen || isSpeedUnlockAlarm || isCoolantOverheat || isBatteryAlert || alertTires.isNotEmpty()

    val activeAlerts: List<String>
        get() = buildList {
            doors.openDoorNames().forEach { doorName ->
                add("DOOR ALERT: $doorName Open")
            }
            if (isSpeedUnlockAlarm) {
                add("SECURITY ALERT: Doors Unlocked at $speedKmh km/h (> $speedLockAlarmThresholdKmh km/h)")
            }
            alertTires.forEach { tire ->
                val parts = buildList {
                    if (tire.pressurePsi < tpmsLowThresholdPsi) {
                        add("Low Pressure (${String.format("%.1f", tire.pressurePsi)} PSI)")
                    } else if (tire.pressurePsi > tpmsHighThresholdPsi) {
                        add("High Pressure (${String.format("%.1f", tire.pressurePsi)} PSI)")
                    }
                    if (tire.tempC >= tpmsHighTempC) {
                        add("High Temp (${tire.tempC}°C)")
                    }
                }
                add("TPMS ALERT: ${tire.label} (${tire.code}) ${parts.joinToString(" & ")}")
            }
            if (isCoolantOverheat) {
                add("ENGINE OVERHEAT: High Coolant Temp ($coolantTempC°C >= $coolantOverheatThresholdC°C)")
            }
            if (isBatteryLow) {
                add("BATTERY ALERT: Low Voltage (${String.format("%.1f", batteryVoltage)}V <= ${String.format("%.1f", batteryLowThresholdV)}V)")
            } else if (isBatteryHigh) {
                add("BATTERY ALERT: Overcharge (${String.format("%.1f", batteryVoltage)}V >= ${String.format("%.1f", batteryHighThresholdV)}V)")
            }
        }
}
