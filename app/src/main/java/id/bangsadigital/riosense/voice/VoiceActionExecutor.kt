package id.bangsadigital.riosense.voice

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import id.bangsadigital.riosense.data.LiveMapNavigationEngine
import id.bangsadigital.riosense.data.NavSearchPlace
import id.bangsadigital.riosense.data.SimRoutePoint
import id.bangsadigital.riosense.data.SimulatedMapDriveController
import id.bangsadigital.riosense.data.VehicleRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.ScreenBlackoutController
import id.bangsadigital.riosense.launcher.WeatherRepository
import id.bangsadigital.riosense.model.HomeStageBackdropMode
import id.bangsadigital.riosense.ui.components.ControlsTab
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Executes parsed [VoiceCommand] intents natively on the Android Head Unit
 * (Google Maps, Spotify, Media Keys, Volume, RioSense UI & Vehicle Telemetry).
 */
class VoiceActionExecutor(
    private val context: Context,
    private val repository: VehicleRepository
) {
    @Volatile
    private var lastUnmutedVolumeIndex: Int = -1

    private data class VolumeApplyResult(
        val beforePct: Int,
        val afterPct: Int,
        val moved: Boolean,
        val fixedBySystem: Boolean
    )
    suspend fun execute(
        command: VoiceCommand,
        language: AppLanguage,
        onOpenControls: (ControlsTab?) -> Unit,
        onCloseMenus: () -> Unit,
        onOpenLiveMapSearch: (query: String, places: List<NavSearchPlace>, avoidTolls: Boolean) -> Unit = { _, _, _ -> }
    ): VoiceFeedbackCard {
        val isId = language == AppLanguage.ID
        val telemetry = repository.telemetry.value
        val maintenance = repository.maintenance.value
        val errorLogs = repository.errorLogs.value

        return when (command) {
            is VoiceCommand.NavigateMaps -> {
                if (!isDeviceOnline()) {
                    return offlineRequiredCard(
                        isId = isId,
                        featureLabel = if (isId) "Navigasi & pencarian lokasi" else "Navigation & location search"
                    )
                }
                if (telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP) {
                    val simState = SimulatedMapDriveController.state.value
                    val originLat = when {
                        telemetry.simulatorMode && simState.lat != null -> simState.lat
                        telemetry.liveLatitude != null -> telemetry.liveLatitude
                        telemetry.simulatorMode -> -7.7928
                        else -> -6.193125
                    }
                    val originLng = when {
                        telemetry.simulatorMode && simState.lng != null -> simState.lng
                        telemetry.liveLongitude != null -> telemetry.liveLongitude
                        telemetry.simulatorMode -> 110.3658
                        else -> 106.823214
                    }
                    val rawPlaces = LiveMapNavigationEngine.searchPlaces(
                        query = command.query,
                        nearLat = originLat,
                        nearLng = originLng,
                        limit = 8
                    )
                    if (rawPlaces.isEmpty()) {
                        return VoiceFeedbackCard(
                            title = if (isId) "Navigasi Live Map" else "Live Map Navigation",
                            subtitle = if (isId) {
                                "Lokasi \"${command.query}\" tidak ditemukan."
                            } else {
                                "Location \"${command.query}\" not found."
                            },
                            isError = true
                        )
                    }
                    val distinctPlaces = LiveMapNavigationEngine.filterDistinctPlaces(
                        places = rawPlaces,
                        minSeparationMeters = 350.0
                    )
                    val qLower = command.query.lowercase()
                    val wantsNearest = qLower.contains("terdekat") ||
                        qLower.contains("paling dekat") ||
                        qLower.contains("nearest") ||
                        qLower.contains("closest")
                    if (distinctPlaces.size >= 2 && !wantsNearest) {
                        onOpenLiveMapSearch(command.query, distinctPlaces, command.avoidTolls)
                        return VoiceFeedbackCard(
                            title = if (isId) "Pilih Tujuan" else "Choose Destination",
                            subtitle = if (isId) {
                                "Ditemukan ${distinctPlaces.size} lokasi untuk ${command.query}. Silakan pilih di layar."
                            } else {
                                "Found ${distinctPlaces.size} locations for ${command.query}. Please select on screen."
                            }
                        )
                    }
                    val nav = LiveMapNavigationEngine.startNavigationToPlace(
                        originLat = originLat,
                        originLng = originLng,
                        place = distinctPlaces.first(),
                        waypoint = command.waypoint,
                        avoidTolls = command.avoidTolls,
                        isId = isId
                    )
                    return if (nav.active && nav.routePoints.size >= 2) {
                        if (telemetry.simulatorMode) {
                            SimulatedMapDriveController.startCustomRoute(
                                title = nav.destinationName,
                                points = nav.routePoints.map { SimRoutePoint(it.lat, it.lng) },
                                defaultSpeedKmh = 45,
                                autoPlay = true
                            )
                            if (telemetry.speedKmh <= 0) {
                                repository.setSpeedAndRpm(45, 1950)
                            }
                        }
                        onCloseMenus()
                        val etaStr = LiveMapNavigationEngine.formatEta(nav.remainingDurationSec, isId)
                        val distStr = LiveMapNavigationEngine.formatDistance(nav.remainingDistanceMeters, isId)
                        val firstStep = nav.steps.getOrNull(nav.currentStepIndex)
                        val stepSummary = firstStep?.let {
                            if (isId) it.instructionId else it.instructionEn
                        }
                        VoiceFeedbackCard(
                            title = if (isId) "Navigasi Live Map" else "Live Map Navigation",
                            subtitle = "${nav.destinationName} · $distStr ($etaStr)",
                            detailLines = listOfNotNull(stepSummary)
                        )
                    } else {
                        VoiceFeedbackCard(
                            title = if (isId) "Navigasi Live Map" else "Live Map Navigation",
                            subtitle = nav.errorMessage ?: if (isId) {
                                "Lokasi tidak ditemukan atau rute gagal dimuat."
                            } else {
                                "Destination not found or failed to load route."
                            },
                            isError = true
                        )
                    }
                }
                val ok = launchGoogleMaps(
                    query = command.query,
                    isSearchOnly = command.isSearchOnly,
                    waypoint = command.waypoint,
                    avoidTolls = command.avoidTolls
                )
                if (ok) {
                    val viaSuffix = command.waypoint?.let { " (via $it)" }.orEmpty()
                    val tollSuffix = if (command.avoidTolls) {
                        if (isId) " · tanpa tol" else " · no tolls"
                    } else ""
                    VoiceFeedbackCard(
                        title = "Google Maps",
                        subtitle = if (isId) {
                            if (command.isSearchOnly) "Mencari: ${command.query}"
                            else "Mengarahkan ke: ${command.query}$viaSuffix$tollSuffix"
                        } else {
                            if (command.isSearchOnly) "Searching: ${command.query}"
                            else "Navigating to: ${command.query}$viaSuffix$tollSuffix"
                        }
                    )
                } else {
                    VoiceFeedbackCard(
                        title = "Google Maps",
                        subtitle = if (isId) "Aplikasi Maps tidak ditemukan." else "Maps app not found.",
                        isError = true
                    )
                }
            }

            VoiceCommand.StopNavigation -> {
                val hadRoute = LiveMapNavigationEngine.state.value.active
                LiveMapNavigationEngine.stopNavigation()
                VoiceFeedbackCard(
                    title = if (isId) "Navigasi Live Map" else "Live Map Navigation",
                    subtitle = if (hadRoute) {
                        if (isId) "Navigasi dihentikan." else "Navigation stopped."
                    } else {
                        if (isId) "Tidak ada rute aktif saat ini." else "No active route right now."
                    }
                )
            }

            VoiceCommand.OpenMaps -> {
                val ok = launchPackage("com.google.android.apps.maps")
                VoiceFeedbackCard(
                    title = "Google Maps",
                    subtitle = if (ok) {
                        if (isId) "Membuka Google Maps" else "Opening Google Maps"
                    } else {
                        if (isId) "Google Maps belum terpasang." else "Google Maps is not installed."
                    },
                    isError = !ok
                )
            }

            is VoiceCommand.PlayMusic -> {
                if (!isDeviceOnline()) {
                    return offlineRequiredCard(
                        isId = isId,
                        featureLabel = if (isId) "Pencarian musik online" else "Online music search"
                    )
                }
                val launchedApp = launchMusicWithFallback(
                    query = command.query,
                    isPlaylist = command.isPlaylist,
                    preferredApp = command.preferredApp
                )
                if (launchedApp != null) {
                    VoiceFeedbackCard(
                        title = launchedApp,
                        subtitle = if (isId) {
                            if (command.isPlaylist) "Memutar playlist: ${command.query}" else "Memutar: ${command.query}"
                        } else {
                            if (command.isPlaylist) "Playing playlist: ${command.query}" else "Playing: ${command.query}"
                        }
                    )
                } else {
                    VoiceFeedbackCard(
                        title = if (isId) "Pemutar Musik" else "Music Player",
                        subtitle = if (isId) {
                            "Aplikasi pemutar musik tidak ditemukan di Head Unit."
                        } else {
                            "No compatible music player found on this Head Unit."
                        },
                        isError = true
                    )
                }
            }

            is VoiceCommand.PlayVideo -> {
                if (!isDeviceOnline()) {
                    return offlineRequiredCard(isId = isId, featureLabel = "YouTube")
                }
                val ok = launchYouTubeVideoSearch(command.query)
                VoiceFeedbackCard(
                    title = "YouTube",
                    subtitle = if (ok) {
                        if (isId) "Memutar video: ${command.query}" else "Playing video: ${command.query}"
                    } else {
                        if (isId) "YouTube tidak ditemukan di Head Unit." else "YouTube is not installed on this Head Unit."
                    },
                    isError = !ok
                )
            }

            VoiceCommand.OpenSpotify -> {
                val ok = launchPackage("com.spotify.music")
                VoiceFeedbackCard(
                    title = "Spotify",
                    subtitle = if (ok) {
                        if (isId) "Membuka Spotify" else "Opening Spotify"
                    } else {
                        if (isId) "Spotify belum terpasang." else "Spotify is not installed."
                    },
                    isError = !ok
                )
            }

            is VoiceCommand.OpenApp -> {
                val openedLabel = launchInstalledAppByName(command.appName)
                if (openedLabel != null) {
                    VoiceFeedbackCard(
                        title = openedLabel,
                        subtitle = if (isId) "Membuka $openedLabel" else "Opening $openedLabel"
                    )
                } else {
                    VoiceFeedbackCard(
                        title = if (isId) "Aplikasi Tidak Ditemukan" else "App Not Found",
                        subtitle = if (isId) {
                            "\"${command.appName}\" belum terpasang di perangkat ini."
                        } else {
                            "\"${command.appName}\" is not installed on this device."
                        },
                        isError = true
                    )
                }
            }

            is VoiceCommand.MediaControl -> {
                when (command.action) {
                    MediaAction.NEXT -> MediaSessionBridge.skipNext(context)
                    MediaAction.PREVIOUS -> MediaSessionBridge.skipPrevious(context)
                    MediaAction.PLAY -> {
                        // Playing again while muted would look broken: bring the sound back too
                        unmuteMediaIfMuted()
                        MediaSessionBridge.play(context)
                    }
                    MediaAction.PAUSE -> {
                        MediaSessionBridge.pause(context)
                        delay(350L)
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        if (runCatching { am?.isMusicActive == true }.getOrDefault(false)) {
                            MediaSessionBridge.pause(context)
                            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                        }
                    }
                }
                val what = if (command.isVideo) (if (isId) "Video" else "Video") else (if (isId) "Musik" else "Music")
                val label = when (command.action) {
                    MediaAction.NEXT -> if (isId) "Lagu berikutnya" else "Next track"
                    MediaAction.PREVIOUS -> if (isId) "Lagu sebelumnya" else "Previous track"
                    MediaAction.PLAY -> if (isId) "$what diputar lagi" else "$what resumed"
                    MediaAction.PAUSE -> if (isId) "$what dijeda" else "$what paused"
                }
                VoiceFeedbackCard(title = "Media", subtitle = label)
            }

            is VoiceCommand.VolumeControl -> {
                val res = adjustMediaVolume(command.action)
                val label = when {
                    res.fixedBySystem -> if (isId) {
                        "Volume media dikunci sistem/MCU Head Unit (${res.afterPct}%)"
                    } else {
                        "Media volume locked by Head Unit system/MCU (${res.afterPct}%)"
                    }
                    command.action == VolumeAction.UP -> when {
                        !res.moved && res.beforePct >= 100 ->
                            if (isId) "Volume sudah maksimal (${res.afterPct}%)" else "Volume already at max (${res.afterPct}%)"
                        !res.moved ->
                            if (isId) "Volume media dikunci sistem/MCU Head Unit (${res.afterPct}%)" else "Media volume locked by Head Unit system/MCU (${res.afterPct}%)"
                        else ->
                            if (isId) "Volume dinaikkan (${res.afterPct}%)" else "Volume raised (${res.afterPct}%)"
                    }
                    command.action == VolumeAction.DOWN -> when {
                        !res.moved && res.beforePct <= 0 ->
                            if (isId) "Volume sudah minimum (${res.afterPct}%)" else "Volume already at minimum (${res.afterPct}%)"
                        !res.moved ->
                            if (isId) "Volume media dikunci sistem/MCU Head Unit (${res.afterPct}%)" else "Media volume locked by Head Unit system/MCU (${res.afterPct}%)"
                        else ->
                            if (isId) "Volume diturunkan (${res.afterPct}%)" else "Volume lowered (${res.afterPct}%)"
                    }
                    command.action == VolumeAction.MUTE ->
                        if (isId) "Suara dibisukan" else "Sound muted"
                    else ->
                        if (isId) "Suara dinyalakan (${res.afterPct}%)" else "Sound on (${res.afterPct}%)"
                }
                VoiceFeedbackCard(title = "Volume", subtitle = label)
            }

            is VoiceCommand.SetVolumePercent -> {
                val (appliedPercent, fixedBySystem) = setMediaVolumePercent(command.percent)
                VoiceFeedbackCard(
                    title = "Volume",
                    subtitle = if (fixedBySystem) {
                        if (isId) "Volume media dikunci sistem/MCU Head Unit ($appliedPercent%)" else "Media volume locked by Head Unit system/MCU ($appliedPercent%)"
                    } else {
                        if (isId) "Volume diatur ke $appliedPercent%" else "Volume set to $appliedPercent%"
                    }
                )
            }

            is VoiceCommand.QueryStatus -> buildStatusCard(
                topic = command.topic,
                isId = isId,
                telemetry = telemetry,
                maintenance = maintenance,
                errorCount = errorLogs.size,
                latestErrorTitle = errorLogs.firstOrNull()?.let { "${it.code} · ${it.title}" }
            )

            is VoiceCommand.QueryTime -> buildTimeCard(command.replyLanguage ?: language)

            is VoiceCommand.QueryWeather -> buildWeatherCard(
                city = command.city,
                dayOffset = command.dayOffset,
                replyLang = command.replyLanguage ?: language
            )

            is VoiceCommand.OpenControls -> {
                onOpenControls(command.tab)
                val tabLabel = command.tab?.label ?: "Controls"
                VoiceFeedbackCard(
                    title = "RioSense",
                    subtitle = if (isId) "Membuka $tabLabel" else "Opening $tabLabel"
                )
            }

            VoiceCommand.CloseMenus -> {
                onCloseMenus()
                VoiceFeedbackCard(
                    title = "RioSense",
                    subtitle = if (isId) "Kembali ke Dashboard" else "Back to Dashboard"
                )
            }

            VoiceCommand.MinimizeApp -> {
                repository.setMinimized(true)
                VoiceFeedbackCard(
                    title = "RioSense",
                    subtitle = if (isId) "Mode mini aktif" else "Minimized mode active"
                )
            }

            is VoiceCommand.SetScreenOff -> {
                if (command.off) {
                    ScreenBlackoutController.turnOff()
                    VoiceFeedbackCard(
                        title = if (isId) "Layar Mati" else "Screen Off",
                        subtitle = if (isId) "Sentuh layar untuk menyalakan kembali" else "Tap anywhere to wake screen",
                        spokenText = if (isId) "Layar dimatikan" else "Screen turned off"
                    )
                } else {
                    ScreenBlackoutController.turnOn()
                    VoiceFeedbackCard(
                        title = if (isId) "Layar Nyala" else "Screen On",
                        subtitle = if (isId) "Layar kembali aktif" else "Screen is back on",
                        spokenText = if (isId) "Layar dinyalakan" else "Screen turned on"
                    )
                }
            }

            is VoiceCommand.SetAlarmMute -> {
                if (telemetry.audioAlarmMuted != command.muted) {
                    repository.toggleAudioMute()
                }
                VoiceFeedbackCard(
                    title = if (isId) "Alarm" else "Chime",
                    subtitle = if (command.muted) {
                        if (isId) "Suara alarm disenyapkan" else "Alarm chime muted"
                    } else {
                        if (isId) "Suara alarm diaktifkan" else "Alarm chime enabled"
                    }
                )
            }

            is VoiceCommand.SetLanguage -> {
                repository.setAppLanguage(command.language)
                VoiceFeedbackCard(
                    title = if (command.language == AppLanguage.ID) "Bahasa" else "Language",
                    subtitle = if (command.language == AppLanguage.ID) "Diubah ke Bahasa Indonesia" else "Switched to English"
                )
            }

            is VoiceCommand.Unknown -> VoiceFeedbackCard(
                title = if (isId) "Perintah Tidak Dikenali" else "Command Not Recognized",
                subtitle = "\"${command.rawText}\"",
                detailLines = listOf(
                    if (isId) {
                        "Coba: \"Arahkan ke...\", \"Putar lagu... di Spotify\", \"Next song\", \"Cek kondisi mobil\""
                    } else {
                        "Try: \"Navigate to...\", \"Play ... on Spotify\", \"Next song\", \"Check car status\""
                    }
                ),
                isError = true,
                speakDetails = false
            )
        }
    }

    private fun buildStatusCard(
        topic: StatusTopic,
        isId: Boolean,
        telemetry: id.bangsadigital.riosense.model.VehicleTelemetry,
        maintenance: id.bangsadigital.riosense.model.MaintenanceState,
        errorCount: Int,
        latestErrorTitle: String?
    ): VoiceFeedbackCard {
        val nowMs = System.currentTimeMillis()
        val dueItems = maintenance.dueOrOverdueItems(nowMs)

        return when (topic) {
            StatusTopic.COOLANT -> if (!telemetry.obdConnected) {
                VoiceFeedbackCard(
                    title = if (isId) "Suhu Mesin (Coolant)" else "Engine Coolant",
                    subtitle = if (isId) "OBD-II belum terhubung" else "OBD-II not connected",
                    detailLines = listOf(
                        if (isId) {
                            "Hubungkan adapter OBD-II untuk membaca suhu mesin."
                        } else {
                            "Connect an OBD-II adapter to read coolant temperature."
                        }
                    ),
                    isError = false
                )
            } else {
                VoiceFeedbackCard(
                    title = if (isId) "Suhu Mesin (Coolant)" else "Engine Coolant",
                    subtitle = "${telemetry.coolantTempC} °C · ${
                        if (telemetry.isCoolantOverheat) {
                            if (isId) "OVERHEAT" else "OVERHEAT"
                        } else {
                            if (isId) "Normal" else "Normal"
                        }
                    }",
                    isError = telemetry.isCoolantOverheat
                )
            }

            StatusTopic.BATTERY -> if (!telemetry.obdConnected) {
                VoiceFeedbackCard(
                    title = if (isId) "Tegangan Aki" else "Battery Voltage",
                    subtitle = if (isId) "OBD-II belum terhubung" else "OBD-II not connected",
                    detailLines = listOf(
                        if (isId) {
                            "Hubungkan adapter OBD-II untuk membaca tegangan aki."
                        } else {
                            "Connect an OBD-II adapter to read battery voltage."
                        }
                    ),
                    isError = false
                )
            } else {
                VoiceFeedbackCard(
                    title = if (isId) "Tegangan Aki" else "Battery Voltage",
                    subtitle = "${String.format("%.1f", telemetry.batteryVoltage)} V · ${
                        if (telemetry.isBatteryAlert) {
                            if (isId) "Perlu Dicek" else "Warning"
                        } else {
                            if (isId) "Normal" else "Normal"
                        }
                    }",
                    isError = telemetry.isBatteryAlert
                )
            }

            StatusTopic.TIRES -> {
                if (!telemetry.tpmsSignalAvailable) {
                    VoiceFeedbackCard(
                        title = if (isId) "Status Ban (TPMS)" else "Tire Status (TPMS)",
                        subtitle = if (isId) "Sensor TPMS tidak terhubung" else "TPMS sensor not connected",
                        detailLines = listOf(
                            if (isId) {
                                "Hubungkan receiver TPMS eksternal untuk memantau tekanan ban."
                            } else {
                                "Connect an external TPMS receiver to monitor tire pressure."
                            }
                        ),
                        isError = false
                    )
                } else {
                    val t = telemetry.tpms
                    val problems = telemetry.alertTires
                    if (problems.isEmpty()) {
                        // All fine: a compact readout of the four tires
                        VoiceFeedbackCard(
                            title = if (isId) "Status Ban (TPMS)" else "Tire Status (TPMS)",
                            subtitle = if (isId) "Semua ban normal" else "All tires normal",
                            detailLines = listOf(
                                "FL ${String.format("%.1f", t.frontLeft.pressurePsi)}  ·  FR ${String.format("%.1f", t.frontRight.pressurePsi)}  ·  " +
                                    "RL ${String.format("%.1f", t.rearLeft.pressurePsi)}  ·  RR ${String.format("%.1f", t.rearRight.pressurePsi)} PSI"
                            )
                        )
                    } else {
                        // Problem: name only the affected tire(s) by position, with what is wrong
                        val lines = problems.map { tire -> tireProblemText(tire, telemetry, isId) }
                        VoiceFeedbackCard(
                            title = if (isId) "Status Ban (TPMS)" else "Tire Status (TPMS)",
                            subtitle = lines.first(),
                            detailLines = lines.drop(1) + listOf(
                                if (isId) "Ban lainnya normal" else "Other tires normal"
                            ).filter { problems.size < 4 },
                            isError = true
                        )
                    }
                }
            }

            StatusTopic.SERVICE -> VoiceFeedbackCard(
                title = if (isId) "Jadwal Servis" else "Maintenance Status",
                subtitle = if (dueItems.isEmpty()) {
                    if (isId) "Semua part masih aman" else "All maintenance schedules OK"
                } else {
                    val top = dueItems.first()
                    "${top.name} (${top.quickSummary(nowMs, maintenance.currentOdometerKm)})"
                },
                detailLines = dueItems.drop(1).take(2).map { item ->
                    "${item.name} · ${item.quickSummary(nowMs, maintenance.currentOdometerKm)}"
                }
            )

            StatusTopic.ERRORS -> if (!telemetry.obdConnected && errorCount == 0) {
                VoiceFeedbackCard(
                    title = "OBD Error Log",
                    subtitle = if (isId) "OBD-II belum terhubung" else "OBD-II not connected",
                    detailLines = listOf(
                        if (isId) {
                            "Hubungkan adapter OBD-II untuk memindai kode error."
                        } else {
                            "Connect an OBD-II adapter to scan fault codes."
                        }
                    ),
                    isError = false
                )
            } else {
                VoiceFeedbackCard(
                    title = "OBD Error Log",
                    subtitle = if (errorCount == 0) {
                        if (isId) "Tidak ada error terdeteksi" else "No OBD faults detected"
                    } else {
                        if (isId) "$errorCount error terdeteksi" else "$errorCount fault(s) detected"
                    },
                    detailLines = listOfNotNull(latestErrorTitle),
                    isError = errorCount > 0
                )
            }

            StatusTopic.SPEED -> if (!telemetry.obdConnected) {
                VoiceFeedbackCard(
                    title = if (isId) "Kecepatan" else "Speed",
                    subtitle = if (telemetry.gpsSignalActive) {
                        "${telemetry.gpsSpeedKmh} km/h (GPS)"
                    } else if (isId) {
                        "Menunggu sinyal GPS"
                    } else {
                        "Waiting for GPS"
                    },
                    detailLines = listOf(
                        if (isId) {
                            "RPM & indikator gigi membutuhkan OBD-II"
                        } else {
                            "RPM & gear indicator require OBD-II"
                        }
                    )
                )
            } else {
                VoiceFeedbackCard(
                    title = if (isId) "Kecepatan" else "Speed",
                    subtitle = "${telemetry.speedKmh} km/h",
                    detailLines = listOfNotNull(
                        "${telemetry.rpm} RPM  ·  ${if (isId) "Gigi" else "Gear"} ${telemetry.gear}",
                        obdHint(telemetry, isId)
                    )
                )
            }

            StatusTopic.DOORS -> if (!telemetry.obdConnected) {
                VoiceFeedbackCard(
                    title = if (isId) "Pintu & Kunci" else "Doors & Lock",
                    subtitle = if (isId) "Sensor pintu belum terhubung" else "Door sensors not connected",
                    detailLines = listOf(
                        if (isId) {
                            "Status pintu dan central lock membutuhkan koneksi OBD-II."
                        } else {
                            "Door and central lock status requires OBD-II."
                        }
                    ),
                    isError = false
                )
            } else {
                val open = telemetry.doors.openDoorNames()
                VoiceFeedbackCard(
                    title = if (isId) "Pintu & Kunci" else "Doors & Lock",
                    subtitle = if (open.isEmpty()) {
                        if (isId) "Semua pintu tertutup" else "All doors closed"
                    } else {
                        if (isId) "${open.size} terbuka" else "${open.size} open"
                    },
                    detailLines = open.take(3) + listOf(
                        if (telemetry.centralLocked) {
                            if (isId) "Central lock: terkunci" else "Central lock: locked"
                        } else {
                            if (isId) "Central lock: belum terkunci" else "Central lock: unlocked"
                        }
                    ),
                    isError = open.isNotEmpty() || telemetry.isSpeedUnlockAlarm
                )
            }

            StatusTopic.ENGINE -> if (!telemetry.obdConnected) {
                VoiceFeedbackCard(
                    title = if (isId) "Kondisi Mesin" else "Engine",
                    subtitle = if (isId) "OBD-II belum terhubung" else "OBD-II not connected",
                    detailLines = listOf(
                        if (isId) {
                            "Hubungkan OBD-II untuk memantau RPM dan suhu mesin."
                        } else {
                            "Connect OBD-II to monitor RPM and coolant temperature."
                        }
                    ),
                    isError = false
                )
            } else {
                VoiceFeedbackCard(
                    title = if (isId) "Kondisi Mesin" else "Engine",
                    subtitle = "${telemetry.rpm} RPM  ·  Coolant ${telemetry.coolantTempC}°C",
                    detailLines = listOfNotNull(
                        if (telemetry.isCoolantOverheat) {
                            if (isId) "Suhu mesin OVERHEAT" else "Engine OVERHEAT"
                        } else {
                            if (isId) "Suhu mesin normal" else "Engine temperature normal"
                        },
                        if (errorCount > 0) {
                            if (isId) "$errorCount error OBD tercatat" else "$errorCount OBD fault(s) logged"
                        } else null,
                        obdHint(telemetry, isId)
                    ),
                    isError = telemetry.isCoolantOverheat || errorCount > 0
                )
            }

            StatusTopic.ODOMETER -> VoiceFeedbackCard(
                title = "Odometer",
                subtitle = if (maintenance.odometerSynced) {
                    "${java.text.NumberFormat.getIntegerInstance(if (isId) java.util.Locale("in", "ID") else java.util.Locale.US).format(maintenance.currentOdometerKm)} km"
                } else {
                    if (isId) "Belum diisi" else "Not set yet"
                },
                detailLines = listOf(
                    when (maintenance.odometerSource) {
                        id.bangsadigital.riosense.model.OdometerSource.OBD -> if (isId) "Sumber: OBD-II" else "Source: OBD-II"
                        id.bangsadigital.riosense.model.OdometerSource.MANUAL_GPS -> if (isId) "Sumber: input manual + GPS" else "Source: manual + GPS"
                        id.bangsadigital.riosense.model.OdometerSource.UNSYNCED -> if (isId) "Isi ODO di menu Servis" else "Set the ODO in the Service menu"
                    }
                )
            )

            StatusTopic.OVERVIEW -> {
                val serviceHint = dueItems.firstOrNull()?.let {
                    "${it.name}: ${it.quickSummary(nowMs, maintenance.currentOdometerKm)}"
                } ?: if (isId) "Jadwal servis aman" else "Service OK"
                val tireHint = when {
                    !telemetry.tpmsSignalAvailable -> null
                    telemetry.alertTires.isEmpty() -> if (isId) "Ban: semua normal" else "Tires: all normal"
                    else -> if (isId) "Ban: ${telemetry.alertTires.size} perlu perhatian" else "Tires: ${telemetry.alertTires.size} alert(s)"
                }

                if (!telemetry.obdConnected) {
                    val gpsLine = if (telemetry.gpsSignalActive) {
                        if (isId) "Kecepatan GPS: ${telemetry.gpsSpeedKmh} km/h" else "GPS Speed: ${telemetry.gpsSpeedKmh} km/h"
                    } else null
                    val hasTpmsAlert = telemetry.tpmsSignalAvailable && telemetry.alertTires.isNotEmpty()
                    VoiceFeedbackCard(
                        title = if (isId) "Kondisi Kia Rio" else "Kia Rio Status",
                        subtitle = when {
                            hasTpmsAlert -> if (isId) "Ada peringatan ban (TPMS)" else "TPMS tire alert active"
                            isId -> "Mode Siaga · OBD-II belum terhubung"
                            else -> "Standby · OBD-II not connected"
                        },
                        detailLines = listOfNotNull(gpsLine, tireHint, serviceHint),
                        isError = hasTpmsAlert
                    )
                } else {
                    val doorStateText = if (telemetry.doors.anyDoorOpen) {
                        if (isId) "Ada pintu terbuka" else "Door ajar"
                    } else if (telemetry.centralLocked) {
                        if (isId) "Terkunci" else "Locked"
                    } else {
                        if (isId) "Belum terkunci" else "Unlocked"
                    }
                    VoiceFeedbackCard(
                        title = if (isId) "Kondisi Kia Rio" else "Kia Rio Status",
                        subtitle = if (telemetry.hasAnyCriticalAlert) {
                            if (isId) "Ada peringatan aktif" else "Active alerts present"
                        } else {
                            if (isId) "Semua sistem normal" else "All systems normal"
                        },
                        detailLines = listOfNotNull(
                            "${telemetry.speedKmh} km/h  ·  ${telemetry.rpm} RPM  ·  ${if (isId) "Gigi" else "Gear"} ${telemetry.gear}",
                            "Coolant ${telemetry.coolantTempC}°C  ·  ${if (isId) "Aki" else "Battery"} ${String.format("%.1f", telemetry.batteryVoltage)}V  ·  $doorStateText",
                            tireHint,
                            serviceHint
                        ),
                        isError = telemetry.hasAnyCriticalAlert
                    )
                }
            }
        }
    }

    /** "Ban belakang kiri (RL) kempes · 24.0 PSI" — position spelled out so it's clear which tire. */
    private fun tireProblemText(
        tire: id.bangsadigital.riosense.model.TireInfo,
        telemetry: id.bangsadigital.riosense.model.VehicleTelemetry,
        isId: Boolean
    ): String {
        val position = tirePositionName(tire.code, isId)
        val psi = String.format("%.1f", tire.pressurePsi)
        val issue = when {
            tire.pressurePsi < telemetry.tpmsLowThresholdPsi -> if (isId) "kempes · $psi PSI" else "low · $psi PSI"
            tire.pressurePsi > telemetry.tpmsHighThresholdPsi -> if (isId) "terlalu keras · $psi PSI" else "over-inflated · $psi PSI"
            else -> if (isId) "panas · ${tire.tempC}°C" else "hot · ${tire.tempC}°C"
        }
        return if (isId) "Ban $position (${tire.code}) $issue" else "$position tire (${tire.code}) $issue"
    }

    /** Reminder that live numbers are 0 until an OBD-II adapter is connected. */
    private fun obdHint(telemetry: id.bangsadigital.riosense.model.VehicleTelemetry, isId: Boolean): String? =
        if (telemetry.obdConnected) null else if (isId) "OBD-II belum terhubung" else "OBD-II not connected"

    private fun buildTimeCard(replyLang: AppLanguage): VoiceFeedbackCard {
        val replyIsId = replyLang == AppLanguage.ID
        val cal = Calendar.getInstance()
        val now = cal.time
        return if (replyIsId) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
            val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(now)
            val hour24 = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val spokenTime = if (minute == 0) {
                "Sekarang pukul $hour24 tepat, $dateStr"
            } else {
                "Sekarang pukul $hour24 lewat $minute menit, $dateStr"
            }
            VoiceFeedbackCard(
                title = "Jam Sekarang",
                subtitle = "Pukul $timeStr",
                detailLines = listOf(dateStr),
                spokenText = spokenTime,
                replyLanguage = AppLanguage.ID
            )
        } else {
            val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(now)
            val fullDateStr = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US).format(now)
            val shortDateStr = SimpleDateFormat("EEEE, MMMM d", Locale.US).format(now)
            VoiceFeedbackCard(
                title = "Current Time",
                subtitle = timeStr,
                detailLines = listOf(fullDateStr),
                spokenText = "It's $timeStr, $shortDateStr",
                replyLanguage = AppLanguage.EN
            )
        }
    }

    private suspend fun buildWeatherCard(
        city: String?,
        dayOffset: Int,
        replyLang: AppLanguage
    ): VoiceFeedbackCard {
        val replyIsId = replyLang == AppLanguage.ID
        val prettyCity = city?.trim()?.split(Regex("\\s+"))?.joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        val snapshot = WeatherRepository.queryWeatherForVoice(context, city)

        if (snapshot == null) {
            return if (replyIsId) {
                val sub = if (prettyCity != null) {
                    "Data cuaca untuk $prettyCity belum tersedia."
                } else {
                    "Data cuaca lokasi saat ini belum tersedia."
                }
                val hint = if (prettyCity != null) {
                    "Pastikan koneksi internet aktif."
                } else {
                    "Pastikan izin lokasi dan koneksi internet aktif."
                }
                VoiceFeedbackCard(
                    title = "Cuaca",
                    subtitle = sub,
                    detailLines = listOf(hint),
                    spokenText = "$sub $hint",
                    replyLanguage = AppLanguage.ID
                )
            } else {
                val sub = if (prettyCity != null) {
                    "Weather data for $prettyCity isn't available yet."
                } else {
                    "Weather data for your current location isn't available yet."
                }
                val hint = if (prettyCity != null) {
                    "Please check your internet connection."
                } else {
                    "Please check location permission and internet connection."
                }
                VoiceFeedbackCard(
                    title = "Weather",
                    subtitle = sub,
                    detailLines = listOf(hint),
                    spokenText = "$sub $hint",
                    replyLanguage = AppLanguage.EN
                )
            }
        }

        val resolvedPlace = snapshot.locationName.takeIf { it.isNotBlank() }
            ?: prettyCity
            ?: if (replyIsId) "Lokasi saat ini" else "Current location"

        if (dayOffset == 0) {
            val condLabel = if (replyIsId) {
                snapshot.conditionLabelId.ifBlank { WeatherRepository.conditionLabel(snapshot.condition, isId = true) }
            } else {
                snapshot.conditionLabelEn.ifBlank { WeatherRepository.conditionLabel(snapshot.condition, isId = false) }
            }
            return if (replyIsId) {
                VoiceFeedbackCard(
                    title = "Cuaca · $resolvedPlace",
                    subtitle = "$condLabel · ${snapshot.tempC} °C",
                    detailLines = listOf("Terendah ${snapshot.lowC}°C · Tertinggi ${snapshot.highC}°C"),
                    spokenText = "Cuaca hari ini di $resolvedPlace $condLabel, suhu ${snapshot.tempC} derajat, dengan perkiraan ${snapshot.lowC} sampai ${snapshot.highC} derajat.",
                    replyLanguage = AppLanguage.ID
                )
            } else {
                VoiceFeedbackCard(
                    title = "Weather · $resolvedPlace",
                    subtitle = "$condLabel · ${snapshot.tempC} °C",
                    detailLines = listOf("Low ${snapshot.lowC}°C · High ${snapshot.highC}°C"),
                    spokenText = "Today's weather in $resolvedPlace is $condLabel, ${snapshot.tempC} degrees, with a low of ${snapshot.lowC} and a high of ${snapshot.highC} degrees.",
                    replyLanguage = AppLanguage.EN
                )
            }
        }

        val forecast = snapshot.daily.getOrNull(dayOffset - 1)
        val dayNameId = if (dayOffset == 1) "besok" else "lusa"
        val dayNameEn = if (dayOffset == 1) "tomorrow" else "the day after tomorrow"
        val dayTitleId = if (dayOffset == 1) "Besok" else "Lusa"
        val dayTitleEn = if (dayOffset == 1) "Tomorrow" else "In 2 Days"

        if (forecast == null) {
            return if (replyIsId) {
                val msg = "Prakiraan cuaca $dayNameId untuk $resolvedPlace belum tersedia."
                VoiceFeedbackCard(
                    title = "Prakiraan Cuaca",
                    subtitle = msg,
                    spokenText = msg,
                    replyLanguage = AppLanguage.ID
                )
            } else {
                val msg = "Weather forecast for $resolvedPlace $dayNameEn isn't available yet."
                VoiceFeedbackCard(
                    title = "Weather Forecast",
                    subtitle = msg,
                    spokenText = msg,
                    replyLanguage = AppLanguage.EN
                )
            }
        }

        val forecastCond = WeatherRepository.conditionLabel(forecast.condition, isId = replyIsId)
        return if (replyIsId) {
            VoiceFeedbackCard(
                title = "Prakiraan $dayTitleId · $resolvedPlace",
                subtitle = "$forecastCond · ${forecast.lowC}–${forecast.highC} °C",
                detailLines = listOf("Hari ${forecast.dayLabel}"),
                spokenText = "Prakiraan cuaca $dayNameId di $resolvedPlace adalah $forecastCond, suhu ${forecast.lowC} sampai ${forecast.highC} derajat.",
                replyLanguage = AppLanguage.ID
            )
        } else {
            VoiceFeedbackCard(
                title = "$dayTitleEn's Forecast · $resolvedPlace",
                subtitle = "$forecastCond · ${forecast.lowC}–${forecast.highC} °C",
                detailLines = listOf("${forecast.dayLabel}"),
                spokenText = "The forecast for $resolvedPlace $dayNameEn is $forecastCond, with temperatures from ${forecast.lowC} to ${forecast.highC} degrees.",
                replyLanguage = AppLanguage.EN
            )
        }
    }

    private fun launchGoogleMaps(
        query: String,
        isSearchOnly: Boolean,
        waypoint: String? = null,
        avoidTolls: Boolean = false
    ): Boolean {
        val encoded = Uri.encode(query)
        val uri = when {
            isSearchOnly -> Uri.parse("geo:0,0?q=$encoded")
            !waypoint.isNullOrBlank() -> {
                val wpEncoded = Uri.encode(waypoint)
                Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encoded&waypoints=$wpEncoded&travelmode=driving")
            }
            avoidTolls -> Uri.parse("google.navigation:q=$encoded&avoid=t")
            else -> Uri.parse("google.navigation:q=$encoded")
        }
        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(mapsIntent)
            true
        }.getOrElse {
            // Fallback to any installed map app
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Plays music with deterministic fallback priority:
     * Default (AUTO): Spotify -> YouTube Music -> Any other installed music player -> YouTube.
     * Explicit preference honors the requested app first, then falls back cleanly.
     */
    private fun launchMusicWithFallback(
        query: String,
        isPlaylist: Boolean,
        preferredApp: MusicAppPreference
    ): String? {
        val focus = if (isPlaylist) {
            @Suppress("DEPRECATION")
            MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE
        } else {
            MediaStore.Audio.Media.ENTRY_CONTENT_TYPE
        }

        val order = when (preferredApp) {
            MusicAppPreference.SPOTIFY -> listOf("SPOTIFY", "YT_MUSIC", "OTHER_MUSIC", "YOUTUBE")
            MusicAppPreference.YOUTUBE_MUSIC -> listOf("YT_MUSIC", "SPOTIFY", "OTHER_MUSIC", "YOUTUBE")
            MusicAppPreference.YOUTUBE -> listOf("YOUTUBE", "YT_MUSIC", "SPOTIFY", "OTHER_MUSIC")
            MusicAppPreference.AUTO -> listOf("SPOTIFY", "YT_MUSIC", "OTHER_MUSIC", "YOUTUBE")
        }

        for (step in order) {
            when (step) {
                "SPOTIFY" -> {
                    if (isPackageInstalled(PKG_SPOTIFY) &&
                        launchMediaSearchForPackage(PKG_SPOTIFY, query, focus)
                    ) {
                        return "Spotify"
                    }
                }
                "YT_MUSIC" -> {
                    if (isPackageInstalled(PKG_YOUTUBE_MUSIC) &&
                        launchMediaSearchForPackage(PKG_YOUTUBE_MUSIC, query, focus)
                    ) {
                        return "YouTube Music"
                    }
                }
                "OTHER_MUSIC" -> {
                    val generic = launchAnyOtherMusicPlayer(query, focus)
                    if (generic != null) return generic
                }
                "YOUTUBE" -> {
                    if (launchYouTubeVideoSearch(query)) {
                        return "YouTube"
                    }
                }
            }
        }
        return null
    }

    private fun launchMediaSearchForPackage(
        packageName: String,
        query: String,
        focus: String
    ): Boolean {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage(packageName)
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, focus)
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun launchAnyOtherMusicPlayer(query: String, focus: String): String? {
        val probe = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, focus)
            putExtra(SearchManager.QUERY, query)
        }
        val pm = context.packageManager
        val handlers = runCatching { pm.queryIntentActivities(probe, 0) }.getOrDefault(emptyList())
        val other = handlers.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName
            pkg != null &&
                pkg != context.packageName &&
                pkg != PKG_SPOTIFY &&
                pkg != PKG_YOUTUBE_MUSIC &&
                pkg != PKG_YOUTUBE
        } ?: return null

        val pkg = other.activityInfo.packageName
        val label = runCatching { other.loadLabel(pm).toString() }.getOrDefault("Music")
        return if (launchMediaSearchForPackage(pkg, query, focus)) label else null
    }

    private fun launchYouTubeVideoSearch(query: String): Boolean {
        if (isPackageInstalled(PKG_YOUTUBE)) {
            val ytSearch = Intent(Intent.ACTION_SEARCH).apply {
                setPackage(PKG_YOUTUBE)
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(ytSearch); true }.getOrDefault(false)) {
                return true
            }
        }
        // Fallback via YouTube web/deep-link URL
        val encoded = Uri.encode(query)
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Searches all launcher-installed applications on the Head Unit (zero background cost)
     * and opens the best match by app label or common alias.
     */
    private fun launchInstalledAppByName(rawQuery: String): String? {
        val query = normalizeAppQuery(rawQuery)
        if (query.isEmpty()) return null

        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = runCatching { pm.queryIntentActivities(launcherIntent, 0) }
            .getOrDefault(emptyList())
            .filter { it.activityInfo?.packageName != context.packageName }

        // Common Indonesian/English shorthand aliases
        val aliasCandidates = when (query) {
            "yt", "yutub", "yutup" -> listOf("youtube")
            "yt music", "yutub musik", "youtube musik" -> listOf("youtube music", "yt music")
            "wa" -> listOf("whatsapp")
            "ig" -> listOf("instagram")
            "maps", "peta", "google map" -> listOf("maps", "google maps")
            "pengaturan android", "settings android", "setting hp" -> listOf("settings", "setelan", "pengaturan")
            else -> listOf(query)
        }

        var bestPkg: String? = null
        var bestLabel: String? = null
        var bestScore = 0

        for (info in apps) {
            val pkg = info.activityInfo?.packageName ?: continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault("")
            val normLabel = normalizeAppQuery(label)
            if (normLabel.isEmpty()) continue

            for (candidate in aliasCandidates) {
                val score = when {
                    normLabel == candidate -> 100
                    normLabel.startsWith(candidate) -> 85
                    normLabel.contains(candidate) -> 70
                    candidate.contains(normLabel) && normLabel.length >= 3 -> 60
                    else -> 0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestPkg = pkg
                    bestLabel = label
                }
            }
        }

        val targetPkg = bestPkg ?: return null
        return if (launchPackage(targetPkg)) bestLabel ?: rawQuery else null
    }

    private fun normalizeAppQuery(input: String): String =
        input.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun isPackageInstalled(packageName: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(packageName) != null

    companion object {
        private const val PKG_SPOTIFY = "com.spotify.music"
        private const val PKG_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
        private const val PKG_YOUTUBE = "com.google.android.youtube"
    }

    private fun launchPackage(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun adjustMediaVolume(action: VolumeAction): VolumeApplyResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return VolumeApplyResult(beforePct = 0, afterPct = 0, moved = false, fixedBySystem = false)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0).coerceIn(0, maxVol)
        } else {
            0
        }
        val span = (maxVol - minVol).coerceAtLeast(1)
        val before = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val wasMuted = runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        val isFixed = runCatching { audioManager.isVolumeFixed }.getOrDefault(false)
        val step = maxOf(2, kotlin.math.ceil(maxVol * 0.12f).toInt())

        fun toPct(idx: Int): Int = kotlin.math.round(((idx - minVol).toFloat() / span) * 100f).toInt().coerceIn(0, 100)

        if (!isFixed) {
            when (action) {
                VolumeAction.UP -> {
                    if (wasMuted) {
                        runCatching {
                            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                        }
                    }
                    val target = (before + step).coerceAtMost(maxVol)
                    runCatching {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                    }
                    val mid = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (mid == before && before < maxVol) {
                        runCatching {
                            audioManager.adjustSuggestedStreamVolume(
                                AudioManager.ADJUST_RAISE,
                                AudioManager.USE_DEFAULT_STREAM_TYPE,
                                AudioManager.FLAG_SHOW_UI
                            )
                            audioManager.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                        }
                    }
                }
                VolumeAction.DOWN -> {
                    val target = (before - step).coerceAtLeast(minVol)
                    runCatching {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                    }
                    val mid = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (mid == before && before > minVol) {
                        runCatching {
                            audioManager.adjustSuggestedStreamVolume(
                                AudioManager.ADJUST_LOWER,
                                AudioManager.USE_DEFAULT_STREAM_TYPE,
                                AudioManager.FLAG_SHOW_UI
                            )
                            audioManager.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                        }
                    }
                }
                VolumeAction.MUTE -> {
                    if (before > minVol) lastUnmutedVolumeIndex = before
                    runCatching {
                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                    }
                    val nowMuted = runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
                    if (!nowMuted && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > minVol) {
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, minVol, AudioManager.FLAG_SHOW_UI)
                        }
                    }
                }
                VolumeAction.UNMUTE -> {
                    runCatching {
                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                    }
                    if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) <= minVol) {
                        val restore = lastUnmutedVolumeIndex.takeIf { it > minVol }
                            ?: maxOf(minVol + step, maxVol / 3).coerceAtMost(maxVol)
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, AudioManager.FLAG_SHOW_UI)
                        }
                    }
                }
            }
        }

        val after = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val nowMuted = runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        return VolumeApplyResult(
            beforePct = toPct(before),
            afterPct = toPct(after),
            moved = after != before || nowMuted != wasMuted,
            fixedBySystem = isFixed
        )
    }

    private fun unmuteMediaIfMuted() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }
    }

    private fun setMediaVolumePercent(percent: Int): Pair<Int, Boolean> {
        val clamped = percent.coerceIn(0, 100)
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return clamped to false
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0).coerceIn(0, maxVol)
        } else {
            0
        }
        val span = (maxVol - minVol).coerceAtLeast(1)
        val isFixed = runCatching { audioManager.isVolumeFixed }.getOrDefault(false)
        val targetIndex = minVol + kotlin.math.round((clamped / 100f) * span).toInt().coerceIn(0, span)
        if (!isFixed) {
            if (targetIndex > minVol) unmuteMediaIfMuted()
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, AudioManager.FLAG_SHOW_UI)
            }
        }
        val actual = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val actualPct = kotlin.math.round(((actual - minVol).toFloat() / span) * 100f).toInt().coerceIn(0, 100)
        return actualPct to isFixed
    }

    private fun isDeviceOnline(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    private fun offlineRequiredCard(isId: Boolean, featureLabel: String): VoiceFeedbackCard =
        VoiceFeedbackCard(
            title = if (isId) "Perangkat Sedang Offline" else "Device Is Offline",
            subtitle = if (isId) {
                "$featureLabel membutuhkan koneksi internet."
            } else {
                "$featureLabel requires an internet connection."
            },
            isError = true
        )
}

/** Human position of a tire code: FL -> "depan kiri" / "Front left". */
internal fun tirePositionName(code: String, isId: Boolean): String = when (code) {
    "FL" -> if (isId) "depan kiri" else "Front left"
    "FR" -> if (isId) "depan kanan" else "Front right"
    "RL" -> if (isId) "belakang kiri" else "Rear left"
    "RR" -> if (isId) "belakang kanan" else "Rear right"
    else -> code
}
