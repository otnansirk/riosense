package id.bangsadigital.riosense.data

import id.bangsadigital.riosense.model.DoorState

/**
 * OBD2 Protocol Parser Engine (ELM327 / STN1170 USB Serial) for Kia Rio UB (2012-2016).
 *
 * 1. Powertrain ECU (Header 7E0 -> Response 7E8):
 *    - PID 010C : Engine RPM              -> ((A * 256) + B) / 4
 *    - PID 010D : Vehicle Speed (km/h)    -> A
 *    - PID 0105 : Engine Coolant Temp (C) -> A - 40
 *    - ATRV     : Battery Voltage         -> "14.1V"
 *
 * 2. Kia Rio UB Body Control Module / BCM (Header 770/7A0 -> Response 778/7A8):
 *    - Service 21 / 22 Extended PIDs for reading per-door bitmasks (FL, FR, RL, RR, Trunk) & Central Lock.
 */
object ObdCommandEngine {

    val INIT_SEQUENCE = listOf(
        "ATZ",      // Reset adapter
        "ATE0",     // Echo off
        "ATL0",     // Linefeeds off
        "ATS0",     // Spaces off
        "ATH1",     // Headers on (required to distinguish ECU 7E8 vs BCM 778 frames)
        "ATSP6"     // ISO 15765-4 CAN (11-bit ID, 500 kbaud - Kia Rio UB C-CAN)
    )

    fun parseRpm(hexResponse: String): Int? {
        val clean = hexResponse.replace(" ", "").uppercase()
        val idx = clean.indexOf("410C")
        if (idx == -1 || clean.length < idx + 8) return null
        val a = clean.substring(idx + 4, idx + 6).toIntOrNull(16) ?: return null
        val b = clean.substring(idx + 6, idx + 8).toIntOrNull(16) ?: return null
        return ((a * 256) + b) / 4
    }

    fun parseSpeedKmh(hexResponse: String): Int? {
        val clean = hexResponse.replace(" ", "").uppercase()
        val idx = clean.indexOf("410D")
        if (idx == -1 || clean.length < idx + 6) return null
        return clean.substring(idx + 4, idx + 6).toIntOrNull(16)
    }

    fun parseCoolantTempC(hexResponse: String): Int? {
        val clean = hexResponse.replace(" ", "").uppercase()
        val idx = clean.indexOf("4105")
        if (idx == -1 || clean.length < idx + 6) return null
        val raw = clean.substring(idx + 4, idx + 6).toIntOrNull(16) ?: return null
        return raw - 40
    }

    /**
     * Parses ELM327 `ATRV` adapter battery voltage output (e.g. `"14.1V"`) into volts.
     */
    fun parseBatteryVoltage(response: String): Float? {
        val match = Regex("""(\d{1,2}\.\d)""").find(response) ?: return null
        val volts = match.groupValues[1].toFloatOrNull() ?: return null
        return volts.takeIf { it in 6.0f..18.0f }
    }

    /**
     * Parses SAE J1979 Mode 01 PID A6 total vehicle odometer in km:
     * `((A * 2^24) + (B * 2^16) + (C * 2^8) + D) / 10`.
     */
    fun parseOdometer01A6(hexResponse: String): Int? {
        val clean = hexResponse.replace(" ", "").uppercase()
        val idx = clean.indexOf("41A6")
        if (idx == -1 || clean.length < idx + 12) return null
        val rawTenths = clean.substring(idx + 4, idx + 12).toLongOrNull(16) ?: return null
        val km = (rawTenths / 10L).toInt()
        return km.takeIf { it in 1..999_999 }
    }

    /**
     * Parses Kia/Hyundai Instrument Cluster (CLU 7C6 -> 7CE) UDS Mode 22 odometer response
     * (`62 <DID_HI> <DID_LO> <B2> <B1> <B0>` big-endian 24-bit km value).
     */
    fun parseKiaClusterOdometer(hexResponse: String): Int? {
        val clean = hexResponse.replace(" ", "").uppercase()
        val idx = clean.indexOf("62")
        if (idx == -1 || clean.length < idx + 12) return null
        val km = clean.substring(idx + 6, idx + 12).toIntOrNull(16) ?: return null
        return km.takeIf { it in 1..999_999 }
    }

    /**
     * Decodes Kia Rio UB BCM bitmasks for per-door open states & Central Lock status.
     */
    fun parseKiaRioBcmDoors(doorByte: Int, lockByte: Int): Pair<DoorState, Boolean> {
        val doors = DoorState(
            frontLeftOpen = (doorByte and 0x01) != 0,
            frontRightOpen = (doorByte and 0x02) != 0,
            rearLeftOpen = (doorByte and 0x04) != 0,
            rearRightOpen = (doorByte and 0x08) != 0,
            trunkOpen = (doorByte and 0x10) != 0
        )
        val isLocked = (lockByte and 0x01) != 0
        return doors to isLocked
    }

    /**
     * Estimates the active gear (R, N, 1..6) for a Kia Rio UB 1.4L Gamma 6-Speed Manual Transmission
     * using live OBD2 vehicle speed (PID 010D) and engine RPM (PID 010C).
     */
    fun estimateManualGear(
        speedKmh: Int,
        rpm: Int,
        isReverseSwitchOn: Boolean = false
    ): String {
        if (isReverseSwitchOn) return "R"
        if (speedKmh <= 1 || rpm < 750) return "N"
        val kmhPer1000Rpm = (speedKmh * 1000f) / rpm.toFloat()
        return when {
            kmhPer1000Rpm < 10.5f -> "1"
            kmhPer1000Rpm < 16.5f -> "2"
            kmhPer1000Rpm < 23.0f -> "3"
            kmhPer1000Rpm < 29.5f -> "4"
            kmhPer1000Rpm < 36.5f -> "5"
            else -> "6"
        }
    }
}
