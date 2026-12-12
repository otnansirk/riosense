package id.bangsadigital.riosense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.data.SimulatedMapDriveController
import id.bangsadigital.riosense.data.SimulatorClearReport
import id.bangsadigital.riosense.model.KiaRioPaintColor
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SimulatorAndSettingsSheet(
    telemetry: VehicleTelemetry,
    onSetSimulatorMode: (Boolean) -> Unit,
    onActivateLiveMapMode: () -> Unit = {},
    simTripCount: Int,
    simServiceCount: Int,
    simLogCount: Int,
    hasSimOdometer: Boolean,
    onSeedSimulatedTrips: () -> Unit,
    onSeedSimulatedServiceRecords: () -> Unit,
    onClearAllSimulatorData: () -> SimulatorClearReport,
    onSpeedRpmChange: (Int, Int) -> Unit,
    onCoolantChange: (Int) -> Unit,
    onToggleDoor: (String) -> Unit,
    onToggleLock: () -> Unit,
    onToggleLight: (String) -> Unit,
    onToggleTpmsSignal: (Boolean) -> Unit,
    onTirePressureChange: (String, Float) -> Unit,
    onTireTempChange: (String, Int) -> Unit,
    onPaintColorSelect: (KiaRioPaintColor) -> Unit,
    onBatteryVoltageChange: (Float) -> Unit,
    onApplyNormalPreset: () -> Unit,
    onApplyAlertPreset: () -> Unit,
    onSimulateEngineStart: () -> Unit,
    onSimulateEngineOff: () -> Unit,
    onSimulateObdOdometer: () -> Unit = {},
    onInjectDtc: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val monochromeSliderColors = SliderDefaults.colors(
        thumbColor = ObsidianColors.PureSilver,
        activeTrackColor = ObsidianColors.PureSilver,
        inactiveTrackColor = Color(0xFF1A1D24),
        disabledThumbColor = ObsidianColors.DimSilver,
        disabledActiveTrackColor = ObsidianColors.DimSilver,
        disabledInactiveTrackColor = Color(0xFF14171D)
    )
    val simEnabled = telemetry.simulatorMode
    val simRoute by SimulatedMapDriveController.state.collectAsState()
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth(0.54f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E1015))
            .padding(18.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Simulator",
                    color = ObsidianColors.PureSilver,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Kia Rio UB 2015 Telemetry, Sensors & OBD Fault Simulator",
                    color = ObsidianColors.DimSilver,
                    fontSize = 11.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF181B22))
                    .clickable { onClose() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Done", color = ObsidianColors.PureSilver, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Master ON / OFF Switch (Very Top): OFF = 100% Production Mode (GPS & Real Hardware Only)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (simEnabled) Color(0xFF141B26) else Color(0xFF13151B))
                .border(
                    width = 0.8.dp,
                    color = if (simEnabled) ObsidianColors.CobaltAccent.copy(alpha = 0.45f) else Color(0xFF232833),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable {
                    actionFeedback = null
                    onSetSimulatorMode(!simEnabled)
                }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Mode Simulator",
                        color = ObsidianColors.PureSilver,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (simEnabled) Color(0xFF152B20) else Color(0xFF1E222B))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (simEnabled) "ON" else "OFF",
                            color = if (simEnabled) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = if (simEnabled) {
                        "ON — Semua tombol simulasi aktif"
                    } else {
                        "OFF — Mode Production aktif (hanya sinyal real GPS & OBD-II)"
                    },
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.5.sp
                )
            }
            ObsidianToggle(
                checked = simEnabled,
                onCheckedChange = { next ->
                    actionFeedback = null
                    onSetSimulatorMode(next)
                }
            )
        }

        // Live Map Route Simulator (Yogyakarta Point A -> Point B)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF13151B))
                .border(0.7.dp, Color(0xFF222732), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Live Map Route Simulator (Yogyakarta A → B)",
                color = ObsidianColors.PureSilver,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Pilih jalan raya untuk langsung lompat ke titik A & jalankan simulasi tanpa harus ke lokasi.",
                color = ObsidianColors.DimSilver,
                fontSize = 10.sp
            )

            SimulatedMapDriveController.presets.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val selected = simEnabled && simRoute.activePresetId == preset.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) Color(0xFF162030) else Color(0xFF171A22))
                                .border(
                                    width = 0.8.dp,
                                    color = if (selected) ObsidianColors.CobaltAccent.copy(alpha = 0.75f) else Color(0xFF232833),
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable {
                                    actionFeedback = null
                                    if (!simEnabled) onSetSimulatorMode(true)
                                    onActivateLiveMapMode()
                                    SimulatedMapDriveController.selectPreset(preset.id, autoPlay = false)
                                    onSpeedRpmChange(0, 780)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = preset.title,
                                color = ObsidianColors.PureSilver,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${preset.subtitle} · ${String.format("%.1f", preset.distanceKm)} km",
                                color = ObsidianColors.DimSilver,
                                fontSize = 9.5.sp
                            )
                        }
                    }
                }
            }

            if (simEnabled && simRoute.activePresetId != null) {
                val activePreset = SimulatedMapDriveController.presets.firstOrNull { it.id == simRoute.activePresetId }
                val traveledKm = simRoute.traveledMeters / 1000f
                val totalKm = (simRoute.totalMeters / 1000f).coerceAtLeast(0.1f)
                val statusWord = when {
                    simRoute.arrivedAtDestination -> "Sampai di B"
                    simRoute.isPlaying -> "Berjalan (${telemetry.speedKmh} km/h)"
                    else -> "Siap di A"
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "A → B · ${String.format("%.2f", traveledKm)} / ${String.format("%.2f", totalKm)} km",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = statusWord,
                            color = if (simRoute.arrivedAtDestination) ObsidianColors.EmeraldNominal else ObsidianColors.CobaltAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF1E222B))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(simRoute.progressFraction.coerceIn(0f, 1f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (simRoute.arrivedAtDestination) ObsidianColors.EmeraldNominal
                                    else ObsidianColors.CobaltAccent
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isPlayingNow = simRoute.isPlaying
                    Box(
                        modifier = Modifier
                            .weight(1.25f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPlayingNow) Color(0xFF282015) else Color(0xFF15293A))
                            .border(
                                width = 0.8.dp,
                                color = if (isPlayingNow) ObsidianColors.AmberCaution.copy(alpha = 0.65f) else ObsidianColors.CobaltAccent.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                if (isPlayingNow) {
                                    SimulatedMapDriveController.setPlaying(false)
                                } else {
                                    onActivateLiveMapMode()
                                    if (telemetry.speedKmh <= 0) {
                                        val sp = activePreset?.defaultSpeedKmh ?: 40
                                        onSpeedRpmChange(sp, estimateSimRpmForSpeed(sp))
                                    }
                                    SimulatedMapDriveController.setPlaying(true)
                                    onClose()
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPlayingNow) "Pause" else "Jalan A → B",
                            color = ObsidianColors.PureSilver,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF191D26))
                            .border(0.7.dp, Color(0xFF2A303E), RoundedCornerShape(8.dp))
                            .clickable {
                                SimulatedMapDriveController.resetToStart()
                                onSpeedRpmChange(0, 780)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset ke A",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF191D26))
                            .border(0.7.dp, Color(0xFF2A303E), RoundedCornerShape(8.dp))
                            .clickable {
                                SimulatedMapDriveController.clear()
                                onSpeedRpmChange(0, 780)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "GPS Asli",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Data Simulator Seeder & Complete Cleanup
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF13151B))
                .border(0.7.dp, Color(0xFF222732), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = buildString {
                    append("Data simulator: $simTripCount trip · $simServiceCount servis · $simLogCount log")
                    if (hasSimOdometer) append(" · ODO")
                },
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (simEnabled) 1f else 0.35f },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181D27))
                        .border(0.7.dp, ObsidianColors.CobaltAccent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(enabled = simEnabled) {
                            onSeedSimulatedTrips()
                            actionFeedback = "Simulasi Trip History ditambahkan (3 rute)."
                        }
                        .padding(vertical = 9.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Simulasi Trip History",
                        color = ObsidianColors.PureSilver,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181D27))
                        .border(0.7.dp, Color(0xFF63B3ED).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(enabled = simEnabled) {
                            onSeedSimulatedServiceRecords()
                            actionFeedback = "Simulasi Service Record ditambahkan (termasuk Due/Overdue)."
                        }
                        .padding(vertical = 9.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Simulasi Service Record",
                        color = ObsidianColors.PureSilver,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Always clickable even when Simulator is OFF so stale simulator data can be wiped before production
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF231317))
                    .border(0.8.dp, ObsidianColors.CrimsonAlert.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .clickable {
                        val report = onClearAllSimulatorData()
                        val total = report.tripsRemoved + report.serviceRecordsRemoved + report.logsRemoved
                        actionFeedback = if (total == 0 && !report.odometerReset) {
                            "Sudah bersih — tidak ada data simulator tersisa."
                        } else {
                            buildString {
                                append("Semua data simulator dibersihkan (${report.tripsRemoved} trip · ${report.serviceRecordsRemoved} servis · ${report.logsRemoved} log")
                                if (report.odometerReset) append(" · ODO direset")
                                append(")")
                            }
                        }
                    }
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Hapus Semua Data Hasil Simulator",
                    color = ObsidianColors.CrimsonAlert,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (actionFeedback != null) {
                Text(
                    text = actionFeedback.orEmpty(),
                    color = ObsidianColors.EmeraldNominal,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // All interactive simulation triggers (locked & dimmed whenever Simulator is OFF)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (simEnabled) 1f else 0.35f },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Preset Scenarios (Borderless Matte Surfaces)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF161920))
                        .clickable(enabled = simEnabled) { onApplyNormalPreset() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "All Normal",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianColors.AlertSurface)
                        .clickable(enabled = simEnabled) { onApplyAlertPreset() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Demo Door & TPMS Warning",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Simulate Ignition START & Engine OFF to test Welcome Greeting & Voice Reminder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF15241D))
                        .border(0.7.dp, Color(0xFF68D391).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(enabled = simEnabled) { onSimulateEngineStart() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Simulate Engine START",
                        color = Color(0xFF68D391),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF151E28))
                        .border(0.7.dp, Color(0xFF63B3ED).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(enabled = simEnabled) { onSimulateEngineOff() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Simulate Engine OFF",
                        color = Color(0xFF63B3ED),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1A1E28))
                        .border(0.7.dp, ObsidianColors.MutedSilver.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable(enabled = simEnabled) { onSimulateObdOdometer() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sync OBD ODO",
                        color = ObsidianColors.PureSilver,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 1. Exterior Paint Finish
            Text(
                text = "Exterior Finish",
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KiaRioPaintColor.entries.forEach { paint ->
                    val selected = telemetry.paintColor == paint
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF1C2029) else Color(0xFF13151B))
                            .clickable(enabled = simEnabled) { onPaintColorSelect(paint) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(paint.primaryHex)
                                .then(
                                    if (selected) Modifier.border(1.5.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = paint.displayName.substringBefore(" "),
                            color = if (selected) ObsidianColors.PureSilver else ObsidianColors.DimSilver,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }

            // 2. Telemetry Sliders
            Column {
                Text(
                    text = "Speed ${telemetry.speedKmh} km/h  ·  ${telemetry.rpm} r/min  ·  Gear ${telemetry.gear} (6MT)",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp
                )
                Slider(
                    value = telemetry.speedKmh.toFloat(),
                    onValueChange = { newSpeed ->
                        val sp = newSpeed.toInt()
                        onSpeedRpmChange(sp, estimateSimRpmForSpeed(sp))
                    },
                    enabled = simEnabled,
                    valueRange = 0f..160f,
                    colors = monochromeSliderColors
                )

                Text(
                    text = "Coolant Temperature ${telemetry.coolantTempC}°C",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp
                )
                Slider(
                    value = telemetry.coolantTempC.toFloat(),
                    onValueChange = { onCoolantChange(it.toInt()) },
                    enabled = simEnabled,
                    valueRange = 50f..118f,
                    colors = monochromeSliderColors
                )
            }

            // 3. Doors & Central Lock
            Text(
                text = "Doors & Central Lock",
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "FL" to telemetry.doors.frontLeftOpen,
                    "FR" to telemetry.doors.frontRightOpen,
                    "RL" to telemetry.doors.rearLeftOpen,
                    "RR" to telemetry.doors.rearRightOpen,
                    "TRUNK" to telemetry.doors.trunkOpen
                ).forEach { (code, isOpen) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isOpen) ObsidianColors.AlertSurface else Color(0xFF161920))
                            .clickable(enabled = simEnabled) { onToggleDoor(code) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = code,
                            color = if (isOpen) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (telemetry.centralLocked) Color(0xFF1C2029) else ObsidianColors.AlertSurface)
                        .clickable(enabled = simEnabled) { onToggleLock() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (telemetry.centralLocked) "Locked" else "Unlocked",
                        color = ObsidianColors.PureSilver,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 4. Exterior Lights Simulator (Visible on Front / Back View)
            Text(
                text = "Exterior Lighting (Visible on Front / Back View)",
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            val lights = telemetry.lights
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("PARKING", "Position", lights.parkingLights),
                        Triple("LOW_BEAM", "Low Beam", lights.lowBeam),
                        Triple("HIGH_BEAM", "High Beam", lights.highBeam),
                        Triple("FOG", "Fog Lamp", lights.fogLights)
                    ).forEach { (code, label, active) ->
                        LightSimulatorPill(
                            label = label,
                            active = active,
                            activeColor = Color(0xFFE3ECFF),
                            enabled = simEnabled,
                            onClick = { onToggleLight(code) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("LEFT_TURN", "Turn L", lights.leftTurn),
                        Triple("RIGHT_TURN", "Turn R", lights.rightTurn),
                        Triple("HAZARD", "Hazard", lights.hazard),
                        Triple("BRAKE", "Brake", lights.brake)
                    ).forEach { (code, label, active) ->
                        val tint = if (code == "BRAKE") ObsidianColors.CrimsonAlert else Color(0xFFFFA726)
                        LightSimulatorPill(
                            label = label,
                            active = active,
                            activeColor = tint,
                            enabled = simEnabled,
                            onClick = { onToggleLight(code) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. External TPMS Receiver Signal & Tire Sliders
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TPMS Sensor Signal",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF13151B))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(false to "No Signal", true to "Connected").forEach { (connected, label) ->
                        val selected = telemetry.tpmsSignalAvailable == connected
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (selected) {
                                        if (connected) Color(0xFF152820) else Color(0xFF212836)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable(enabled = simEnabled) { onToggleTpmsSignal(connected) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    selected && connected -> ObsidianColors.EmeraldNominal
                                    selected -> ObsidianColors.PureSilver
                                    else -> ObsidianColors.DimSilver
                                },
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (telemetry.tpmsSignalAvailable) {
                Text(
                    text = "Rear-Left Tire Pressure ${String.format("%.1f", telemetry.tpms.rearLeft.pressurePsi)} psi",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp
                )
                Slider(
                    value = telemetry.tpms.rearLeft.pressurePsi,
                    onValueChange = { onTirePressureChange("RL", it) },
                    enabled = simEnabled,
                    valueRange = 18f..42f,
                    colors = monochromeSliderColors
                )

                Text(
                    text = "Rear-Left Tire Temp ${telemetry.tpms.rearLeft.tempC}°C",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp
                )
                Slider(
                    value = telemetry.tpms.rearLeft.tempC.toFloat(),
                    onValueChange = { onTireTempChange("RL", it.toInt()) },
                    enabled = simEnabled,
                    valueRange = 25f..60f,
                    colors = monochromeSliderColors
                )
            }

            Text(
                text = "Battery Voltage ${String.format("%.1f", telemetry.batteryVoltage)} V",
                color = if (telemetry.isBatteryAlert) ObsidianColors.CrimsonAlert else ObsidianColors.MutedSilver,
                fontSize = 11.sp
            )
            Slider(
                value = telemetry.batteryVoltage,
                onValueChange = { onBatteryVoltageChange(it) },
                enabled = simEnabled,
                valueRange = 10.5f..15.8f,
                colors = monochromeSliderColors
            )

            // 5b. Head-unit health notices (Dynamic Island) — for testing without a full disk / old head unit
            Text(
                text = "System Health (Dynamic Island)",
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp
            )
            val simContext = LocalContext.current
            val simScope = rememberCoroutineScope()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SystemHealthSimButton("Low Storage", simEnabled, Modifier.weight(1f)) {
                    IslandSignals.deviceStatus.value = DeviceStatusEvent(DeviceStatusType.STORAGE_LOW, detail = "7")
                }
                SystemHealthSimButton("Restart Hint", simEnabled, Modifier.weight(1f)) {
                    IslandSignals.deviceStatus.value = DeviceStatusEvent(DeviceStatusType.RESTART_SUGGESTED, detail = "16")
                }
                SystemHealthSimButton("Optimize RAM", simEnabled, Modifier.weight(1f)) {
                    // Runs a real optimization pass now (ignores the 10-min limit) and reports the result
                    simScope.launch {
                        val closed = withContext(Dispatchers.IO) {
                            id.bangsadigital.riosense.data.BackgroundAppTrimmer.trimIfNeeded(simContext, force = true)
                        }
                        IslandSignals.deviceStatus.value = DeviceStatusEvent(DeviceStatusType.RAM_OPTIMIZED, detail = closed.toString())
                    }
                }
            }

            // 6. Simulate OBD-II Diagnostic Trouble Codes (DTC) for Error Log testing
            Text(
                text = "Inject OBD-II Fault (DTC)",
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("P0300", "P0118", "C1202", "B1213").forEach { dtc ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A1417))
                            .border(0.7.dp, ObsidianColors.CrimsonAlert.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable(enabled = simEnabled) { onInjectDtc(dtc) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dtc,
                            color = ObsidianColors.CrimsonAlert,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemHealthSimButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1A1E28))
            .border(0.7.dp, ObsidianColors.MutedSilver.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = ObsidianColors.PureSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun LightSimulatorPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.18f) else Color(0xFF161920))
            .then(
                if (active) Modifier.border(0.8.dp, activeColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) activeColor else ObsidianColors.PureSilver,
            fontSize = 9.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun estimateSimRpmForSpeed(sp: Int): Int {
    if (sp <= 0) return 780
    val ratio = when {
        sp <= 20 -> 7.8f
        sp <= 40 -> 14.0f
        sp <= 65 -> 20.0f
        sp <= 90 -> 26.2f
        sp <= 120 -> 32.5f
        else -> 39.5f
    }
    return ((sp * 1000f) / ratio).toInt().coerceIn(900, 6600)
}
