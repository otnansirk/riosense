package id.bangsadigital.riosense.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class NavLatLng(val lat: Double, val lng: Double)

data class NavSearchPlace(
    val name: String,
    val subtitle: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int?,
    val osmType: String? = null,
    val osmId: Long? = null,
    val category: String? = null,
    /** Known opening hours from the offline POI index (e.g. "24/7", SPBU Siaga), shown before online details. */
    val knownHours: String? = null
)

data class NavPlaceDetails(
    val categoryLabel: String? = null,
    val fullAddress: String? = null,
    val openingHours: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val overview: String? = null,
    val imageUrl: String? = null
)

enum class NavManeuverType {
    STRAIGHT,
    LEFT,
    RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    ARRIVE,
    DEPART
}

data class NavStep(
    val instructionId: String,
    val instructionEn: String,
    val roadName: String,
    val maneuver: NavManeuverType,
    val distanceMeters: Double,
    val lat: Double,
    val lng: Double,
    val startPolyIndex: Int
)

data class LiveMapNavState(
    val active: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val destinationName: String = "",
    val destinationSubtitle: String = "",
    val destinationLat: Double? = null,
    val destinationLng: Double? = null,
    val routePoints: List<NavLatLng> = emptyList(),
    val remainingPoints: List<NavLatLng> = emptyList(),
    val steps: List<NavStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val nextTurnDistanceMeters: Int = 0,
    val remainingDistanceMeters: Int = 0,
    val remainingDurationSec: Int = 0,
    val arrived: Boolean = false,
    val avoidTolls: Boolean = false,
    val offRouteRerouting: Boolean = false
)

data class NavVoiceCue(
    val textId: String,
    val textEn: String,
    val token: Long = System.currentTimeMillis()
)

data class NavRoutePreview(
    val place: NavSearchPlace,
    val avoidTolls: Boolean,
    val routePoints: List<NavLatLng>,
    val steps: List<NavStep>,
    val totalDistanceMeters: Int,
    val totalDurationSec: Int
)

/**
 * In-backdrop turn-by-turn navigation engine for RioSense Live Map (Phase 2).
 * - Geocoding: OpenStreetMap Photon (primary) with Nominatim fallback — zero API key.
 * - Routing: OSRM public driving server (`overview=full`, `geometries=geojson`, `steps=true`).
 * - Live tracking: segment projection, route ribbon trimming, spoken turn cues, and auto-reroute.
 */
object LiveMapNavigationEngine {

    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val USER_AGENT = "RioSense-Android-HU/1.0"
    private const val OFF_ROUTE_THRESHOLD_M = 80.0
    private const val OFF_ROUTE_HOLD_MS = 5_000L
    private const val REROUTE_COOLDOWN_MS = 15_000L
    private const val ARRIVAL_THRESHOLD_M = 35

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var rerouteJob: Job? = null
    private val placeDetailsCache = ConcurrentHashMap<String, NavPlaceDetails>()

    private val _state = MutableStateFlow(LiveMapNavState())
    val state: StateFlow<LiveMapNavState> = _state.asStateFlow()

    private val _voiceCues = MutableSharedFlow<NavVoiceCue>(extraBufferCapacity = 4)
    val voiceCues: SharedFlow<NavVoiceCue> = _voiceCues.asSharedFlow()

    private var initialTotalDistanceM: Double = 1.0
    private var initialTotalDurationSec: Double = 0.0
    private var offRouteSinceMs: Long = 0L
    private var lastRerouteMs: Long = 0L
    private var activeWaypointLatLng: NavLatLng? = null
    private val preCuedSteps = HashSet<Int>()
    private val finalCuedSteps = HashSet<Int>()
    private var arrivalCued = false

    suspend fun searchPlaces(
        query: String,
        nearLat: Double?,
        nearLng: Double?,
        limit: Int = 6
    ): List<NavSearchPlace> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()

        // 1) Own offline index first: "SPBU terdekat", "ATM BCA", "masjid terdekat" are category lookups that
        //    text geocoders (Photon/Nominatim) answer badly, and our data needs no network or quota.
        val categoryQuery = PoiCategoryMatcher.detect(clean)
        if (categoryQuery != null && nearLat != null && nearLng != null) {
            val offline = runCatching {
                OfflinePoiDatabase.nearest(categoryQuery, nearLat, nearLng, limit = limit.coerceAtLeast(5))
            }.getOrDefault(emptyList())
            if (id.bangsadigital.riosense.BuildConfig.DEBUG) {
                android.util.Log.d(
                    "RioSensePoi",
                    "category=${categoryQuery.category} filter=\"${categoryQuery.nameFilter}\" toll=${categoryQuery.tollOnly} " +
                        "offline=${offline.size} nearest=${offline.firstOrNull()?.let { "${it.name} ${it.distanceMeters}m" }}"
                )
            }
            if (offline.isNotEmpty()) return@withContext offline.map { it.toNavSearchPlace() }
        }
        // Named places: the offline index only holds driver-relevant categories (no landmarks, streets or
        // offices), so it complements the online geocoder instead of replacing it.
        val offlineNamed = if (categoryQuery == null && nearLat != null && nearLng != null && !looksLikeAddress(clean)) {
            runCatching { OfflinePoiDatabase.searchByName(clean, nearLat, nearLng, limit = limit) }
                .getOrDefault(emptyList())
                .map { it.toNavSearchPlace() }
        } else {
            emptyList()
        }

        // 2) Free online geocoders.
        val photon = runCatching { searchPhoton(clean, nearLat, nearLng, limit) }
            .getOrDefault(emptyList())
        val rawResults = if (photon.isNotEmpty()) {
            photon
        } else {
            runCatching { searchNominatim(clean, nearLat, nearLng, limit) }
                .getOrDefault(emptyList())
        }

        val deduped = ArrayList<NavSearchPlace>(rawResults.size + offlineNamed.size)
        for (item in offlineNamed + rawResults) {
            val dup = deduped.any { existing ->
                existing.name.equals(item.name, ignoreCase = true) &&
                    distanceMeters(existing.lat, existing.lng, item.lat, item.lng) < 120.0
            }
            if (!dup) deduped.add(item)
        }
        // Exact name hits first ("Monas" should not lose to "Warung Monas" 300 m closer), then nearest.
        val lc = clean.lowercase(Locale.ROOT)
        deduped.sortedWith(
            compareBy<NavSearchPlace> { if (it.name.lowercase(Locale.ROOT) == lc) 0 else 1 }
                .thenBy { it.distanceMeters ?: Int.MAX_VALUE }
        )
    }

    private val ADDRESS_HINT = Regex("^(?:jl\\.?|jln\\.?|jalan|gg\\.?|gang|komplek|komp\\.?|perum(?:ahan)?|blok)\\b|\\bno\\.?\\s*\\d", RegexOption.IGNORE_CASE)

    private fun looksLikeAddress(query: String): Boolean = ADDRESS_HINT.containsMatchIn(query.trim())

    private fun OfflinePoi.toNavSearchPlace(): NavSearchPlace {
        val isId = Locale.getDefault().language.let { it == "in" || it == "id" }
        val hours = when {
            open24h -> "24 jam"
            siaga24h -> if (isId) "24 jam (SPBU Siaga)" else "24 hours (Pertamina Siaga)"
            else -> openingHours
        }
        val subtitle = listOfNotNull(
            brand?.takeIf { b -> !name.contains(b, ignoreCase = true) },
            if (isId) category.labelId else category.labelEn,
            if (onTollRoad) (if (isId) "Jalan tol" else "Toll road") else null,
            if (open24h || siaga24h) (if (isId) "24 jam" else "24 h") else null,
            address
        ).distinct().joinToString(" · ")
        return NavSearchPlace(
            name = name,
            subtitle = subtitle,
            lat = lat,
            lng = lng,
            distanceMeters = distanceMeters,
            category = if (isId) category.labelId else category.labelEn,
            knownHours = hours
        )
    }

    suspend fun previewRoute(
        originLat: Double,
        originLng: Double,
        place: NavSearchPlace,
        avoidTolls: Boolean = false
    ): NavRoutePreview? = withContext(Dispatchers.IO) {
        val osrmResult = runCatching {
            requestOsrmRoute(originLat, originLng, place.lat, place.lng, waypoint = null, avoidTolls = avoidTolls)
        }.getOrElse {
            if (avoidTolls) {
                runCatching {
                    requestOsrmRoute(originLat, originLng, place.lat, place.lng, waypoint = null, avoidTolls = false)
                }.getOrNull()
            } else {
                null
            }
        } ?: return@withContext null

        if (osrmResult.points.size < 2) return@withContext null
        NavRoutePreview(
            place = place,
            avoidTolls = avoidTolls,
            routePoints = osrmResult.points,
            steps = osrmResult.steps,
            totalDistanceMeters = osrmResult.totalDistanceM.roundToInt(),
            totalDurationSec = osrmResult.totalDurationSec.roundToInt()
        )
    }

    fun activatePreview(preview: NavRoutePreview): LiveMapNavState {
        rerouteJob?.cancel()
        rerouteJob = null
        activeWaypointLatLng = null
        offRouteSinceMs = 0L
        preCuedSteps.clear()
        finalCuedSteps.clear()
        arrivalCued = false
        initialTotalDistanceM = preview.totalDistanceMeters.toDouble().coerceAtLeast(1.0)
        initialTotalDurationSec = preview.totalDurationSec.toDouble().coerceAtLeast(0.0)

        val steps = preview.steps
        val initialStepIdx = if (steps.size > 1 && steps[0].maneuver == NavManeuverType.DEPART) 1 else 0
        val initialNextDist = steps.getOrNull(0)?.distanceMeters?.roundToInt()
            ?: preview.totalDistanceMeters

        val nextState = LiveMapNavState(
            active = true,
            isLoading = false,
            errorMessage = null,
            destinationName = preview.place.name,
            destinationSubtitle = preview.place.subtitle,
            destinationLat = preview.place.lat,
            destinationLng = preview.place.lng,
            routePoints = preview.routePoints,
            remainingPoints = preview.routePoints,
            steps = steps,
            currentStepIndex = initialStepIdx.coerceIn(0, (steps.lastIndex).coerceAtLeast(0)),
            nextTurnDistanceMeters = initialNextDist,
            remainingDistanceMeters = preview.totalDistanceMeters,
            remainingDurationSec = preview.totalDurationSec,
            arrived = false,
            avoidTolls = preview.avoidTolls,
            offRouteRerouting = false
        )
        _state.value = nextState
        return nextState
    }

    suspend fun startNavigationToPlace(
        originLat: Double,
        originLng: Double,
        place: NavSearchPlace,
        waypoint: String? = null,
        avoidTolls: Boolean = false,
        isId: Boolean = true
    ): LiveMapNavState {
        return fetchAndActivateRoute(
            originLat = originLat,
            originLng = originLng,
            destName = place.name,
            destSubtitle = place.subtitle,
            destLat = place.lat,
            destLng = place.lng,
            waypointQuery = waypoint,
            explicitWaypoint = null,
            avoidTolls = avoidTolls,
            isId = isId,
            isReroute = false
        )
    }

    suspend fun searchAndStartNavigation(
        originLat: Double,
        originLng: Double,
        query: String,
        waypoint: String? = null,
        avoidTolls: Boolean = false,
        isId: Boolean = true
    ): LiveMapNavState {
        _state.value = _state.value.copy(
            isLoading = true,
            errorMessage = null,
            destinationName = query.trim(),
            arrived = false
        )
        val places = searchPlaces(query, originLat, originLng, limit = 5)
        val target = places.firstOrNull()
        if (target == null) {
            val err = if (isId) {
                "Lokasi \"$query\" tidak ditemukan."
            } else {
                "Location \"$query\" not found."
            }
            val failed = _state.value.copy(
                active = false,
                isLoading = false,
                errorMessage = err
            )
            _state.value = failed
            return failed
        }
        return startNavigationToPlace(
            originLat = originLat,
            originLng = originLng,
            place = target,
            waypoint = waypoint,
            avoidTolls = avoidTolls,
            isId = isId
        )
    }

    fun updateCarPosition(lat: Double, lng: Double, speedKmh: Int) {
        val cur = _state.value
        if (!cur.active || cur.isLoading || cur.arrived) return
        val poly = cur.routePoints
        if (poly.size < 2) return

        val proj = projectOntoPolyline(lat, lng, poly)
        val trimmed = ArrayList<NavLatLng>(poly.size - proj.segmentIndex + 1).apply {
            add(proj.projectedPoint)
            for (i in (proj.segmentIndex + 1) until poly.size) {
                add(poly[i])
            }
        }
        val remainingDistM = polylineLengthMeters(trimmed).roundToInt().coerceAtLeast(0)

        // Arrival check
        if (remainingDistM <= ARRIVAL_THRESHOLD_M) {
            val destLabel = cur.destinationName.ifBlank { "tujuan" }
            val arrivedIdx = (cur.steps.lastIndex).coerceAtLeast(0)
            if (!arrivalCued) {
                arrivalCued = true
                _voiceCues.tryEmit(
                    NavVoiceCue(
                        textId = "Anda telah tiba di $destLabel",
                        textEn = "You have arrived at $destLabel"
                    )
                )
            }
            _state.value = cur.copy(
                remainingPoints = trimmed,
                currentStepIndex = arrivedIdx,
                nextTurnDistanceMeters = 0,
                remainingDistanceMeters = 0,
                remainingDurationSec = 0,
                arrived = true,
                offRouteRerouting = false
            )
            return
        }

        // Advance upcoming maneuver step cleanly
        val steps = cur.steps
        var nextIdx = cur.currentStepIndex.coerceIn(0, (steps.lastIndex).coerceAtLeast(0))
        if (steps.isNotEmpty()) {
            val found = steps.indexOfFirst { it.startPolyIndex > proj.segmentIndex }
            nextIdx = if (found >= 0) found else steps.lastIndex
        }
        val activeStep = steps.getOrNull(nextIdx)
        val nextTurnDistM = if (activeStep != null) {
            val stopIdx = activeStep.startPolyIndex.coerceIn(proj.segmentIndex + 1, poly.lastIndex)
            distanceAlongRange(proj.projectedPoint, poly, proj.segmentIndex + 1, stopIdx)
                .roundToInt()
                .coerceAtLeast(0)
        } else {
            remainingDistM
        }

        val speedFactor = if (speedKmh > 12 && initialTotalDistanceM > 50.0) {
            val frac = (remainingDistM / initialTotalDistanceM).coerceIn(0.0, 1.0)
            (initialTotalDurationSec * frac).roundToInt()
        } else {
            val frac = (remainingDistM / initialTotalDistanceM.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
            (initialTotalDurationSec * frac).roundToInt()
        }.coerceAtLeast(if (remainingDistM > 60) 60 else 0)

        // Emit bilingual voice cues at <=250 m and <=60 m once per step
        if (activeStep != null && activeStep.maneuver != NavManeuverType.DEPART) {
            if (nextTurnDistM in 90..250 && activeStep.distanceMeters >= 180.0 && preCuedSteps.add(nextIdx)) {
                val rounded = ((nextTurnDistM + 25) / 50) * 50
                val distSpeakId = if (rounded >= 1000) formatDistance(rounded, isId = true) else "$rounded meter"
                val distSpeakEn = if (rounded >= 1000) formatDistance(rounded, isId = false) else "$rounded meters"
                _voiceCues.tryEmit(
                    NavVoiceCue(
                        textId = "Dalam $distSpeakId, ${activeStep.instructionId}",
                        textEn = "In $distSpeakEn, ${activeStep.instructionEn}"
                    )
                )
            } else if (nextTurnDistM in 1..60 && finalCuedSteps.add(nextIdx)) {
                _voiceCues.tryEmit(
                    NavVoiceCue(
                        textId = activeStep.instructionId,
                        textEn = activeStep.instructionEn
                    )
                )
            }
        }

        // Off-route detection + cooldown-guarded async reroute
        val nowMs = System.currentTimeMillis()
        var reroutingNow = cur.offRouteRerouting
        if (proj.crossTrackMeters > OFF_ROUTE_THRESHOLD_M) {
            if (offRouteSinceMs == 0L) offRouteSinceMs = nowMs
            val offDuration = nowMs - offRouteSinceMs
            val sinceReroute = nowMs - lastRerouteMs
            if (offDuration >= OFF_ROUTE_HOLD_MS && sinceReroute >= REROUTE_COOLDOWN_MS && !reroutingNow) {
                lastRerouteMs = nowMs
                offRouteSinceMs = 0L
                reroutingNow = true
                triggerAsyncReroute(lat, lng, cur)
            }
        } else {
            offRouteSinceMs = 0L
        }

        _state.value = cur.copy(
            remainingPoints = trimmed,
            currentStepIndex = nextIdx,
            nextTurnDistanceMeters = nextTurnDistM,
            remainingDistanceMeters = remainingDistM,
            remainingDurationSec = speedFactor,
            offRouteRerouting = reroutingNow
        )
    }

    fun stopNavigation() {
        rerouteJob?.cancel()
        rerouteJob = null
        offRouteSinceMs = 0L
        preCuedSteps.clear()
        finalCuedSteps.clear()
        arrivalCued = false
        activeWaypointLatLng = null
        _state.value = LiveMapNavState()
        SimulatedMapDriveController.clearCustomIfActive()
    }

    fun buildRouteGeoJson(points: List<NavLatLng>): FeatureCollection {
        if (points.size < 2) return FeatureCollection.fromFeatures(emptyArray())
        val coords = points.map { Point.fromLngLat(it.lng, it.lat) }
        val line = LineString.fromLngLats(coords)
        return FeatureCollection.fromFeatures(arrayOf(Feature.fromGeometry(line)))
    }

    fun buildDestGeoJson(lat: Double?, lng: Double?, label: String): FeatureCollection {
        if (lat == null || lng == null) return FeatureCollection.fromFeatures(emptyArray())
        val feature = Feature.fromGeometry(Point.fromLngLat(lng, lat)).apply {
            addStringProperty("label", truncateLabel(label, 22))
        }
        return FeatureCollection.fromFeatures(arrayOf(feature))
    }

    fun formatDistance(meters: Int, isId: Boolean): String {
        val m = meters.coerceAtLeast(0)
        return if (m < 1000) {
            "$m m"
        } else {
            val km = m / 1000.0
            val loc = if (isId) Locale("id", "ID") else Locale.US
            if (km >= 10.0) {
                String.format(loc, "%.0f km", km)
            } else {
                String.format(loc, "%.1f km", km)
            }
        }
    }

    fun formatEta(seconds: Int, isId: Boolean): String {
        val totalMin = (seconds / 60).coerceAtLeast(1)
        val h = totalMin / 60
        val m = totalMin % 60
        return if (isId) {
            when {
                h > 0 && m > 0 -> "$h j $m mnt"
                h > 0 -> "$h jam"
                else -> "$totalMin mnt"
            }
        } else {
            when {
                h > 0 && m > 0 -> "${h}h ${m}m"
                h > 0 -> "${h}h"
                else -> "$totalMin min"
            }
        }
    }

    private fun triggerAsyncReroute(carLat: Double, carLng: Double, snapshot: LiveMapNavState) {
        val dLat = snapshot.destinationLat ?: return
        val dLng = snapshot.destinationLng ?: return
        rerouteJob?.cancel()
        rerouteJob = scope.launch {
            fetchAndActivateRoute(
                originLat = carLat,
                originLng = carLng,
                destName = snapshot.destinationName,
                destSubtitle = snapshot.destinationSubtitle,
                destLat = dLat,
                destLng = dLng,
                waypointQuery = null,
                explicitWaypoint = activeWaypointLatLng,
                avoidTolls = snapshot.avoidTolls,
                isId = true,
                isReroute = true
            )
        }
    }

    private suspend fun fetchAndActivateRoute(
        originLat: Double,
        originLng: Double,
        destName: String,
        destSubtitle: String,
        destLat: Double,
        destLng: Double,
        waypointQuery: String?,
        explicitWaypoint: NavLatLng?,
        avoidTolls: Boolean,
        isId: Boolean,
        isReroute: Boolean
    ): LiveMapNavState = withContext(Dispatchers.IO) {
        rerouteJob?.cancel()
        if (!isReroute) {
            _state.value = LiveMapNavState(
                active = false,
                isLoading = true,
                destinationName = destName,
                destinationSubtitle = destSubtitle,
                destinationLat = destLat,
                destinationLng = destLng,
                avoidTolls = avoidTolls
            )
        }

        val resolvedWp = explicitWaypoint ?: if (!waypointQuery.isNullOrBlank()) {
            val midLat = (originLat + destLat) * 0.5
            val midLng = (originLng + destLng) * 0.5
            searchPlaces(waypointQuery, midLat, midLng, limit = 1)
                .firstOrNull()
                ?.let { NavLatLng(it.lat, it.lng) }
        } else {
            null
        }

        val osrmResult = runCatching {
            requestOsrmRoute(originLat, originLng, destLat, destLng, resolvedWp, avoidTolls)
        }.getOrElse {
            if (avoidTolls) {
                runCatching {
                    requestOsrmRoute(originLat, originLng, destLat, destLng, resolvedWp, false)
                }.getOrNull()
            } else {
                null
            }
        }

        if (osrmResult == null || osrmResult.points.size < 2) {
            val errMsg = if (isId) {
                "Gagal memuat rute ke $destName."
            } else {
                "Failed to load route to $destName."
            }
            val failed = if (isReroute) {
                _state.value.copy(offRouteRerouting = false, errorMessage = errMsg)
            } else {
                LiveMapNavState(
                    active = false,
                    isLoading = false,
                    errorMessage = errMsg,
                    destinationName = destName
                )
            }
            _state.value = failed
            return@withContext failed
        }

        activeWaypointLatLng = resolvedWp
        offRouteSinceMs = 0L
        preCuedSteps.clear()
        finalCuedSteps.clear()
        arrivalCued = false
        initialTotalDistanceM = osrmResult.totalDistanceM.coerceAtLeast(1.0)
        initialTotalDurationSec = osrmResult.totalDurationSec.coerceAtLeast(0.0)

        val steps = osrmResult.steps
        val initialStepIdx = if (steps.size > 1 && steps[0].maneuver == NavManeuverType.DEPART) 1 else 0
        val initialNextDist = steps.getOrNull(0)?.distanceMeters?.roundToInt()
            ?: osrmResult.totalDistanceM.roundToInt()

        val nextState = LiveMapNavState(
            active = true,
            isLoading = false,
            errorMessage = null,
            destinationName = destName,
            destinationSubtitle = destSubtitle,
            destinationLat = destLat,
            destinationLng = destLng,
            routePoints = osrmResult.points,
            remainingPoints = osrmResult.points,
            steps = steps,
            currentStepIndex = initialStepIdx.coerceIn(0, (steps.lastIndex).coerceAtLeast(0)),
            nextTurnDistanceMeters = initialNextDist,
            remainingDistanceMeters = osrmResult.totalDistanceM.roundToInt(),
            remainingDurationSec = osrmResult.totalDurationSec.roundToInt(),
            arrived = false,
            avoidTolls = avoidTolls,
            offRouteRerouting = false
        )
        _state.value = nextState
        nextState
    }

    private data class ParsedOsrmRoute(
        val points: List<NavLatLng>,
        val steps: List<NavStep>,
        val totalDistanceM: Double,
        val totalDurationSec: Double
    )

    private fun requestOsrmRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        waypoint: NavLatLng?,
        avoidTolls: Boolean
    ): ParsedOsrmRoute? {
        val coordPath = buildString {
            append(String.format(Locale.US, "%.6f,%.6f", originLng, originLat))
            if (waypoint != null) {
                append(';')
                append(String.format(Locale.US, "%.6f,%.6f", waypoint.lng, waypoint.lat))
            }
            append(';')
            append(String.format(Locale.US, "%.6f,%.6f", destLng, destLat))
        }
        val excludeParam = if (avoidTolls) "&exclude=toll" else ""
        val url = "https://router.project-osrm.org/route/v1/driving/$coordPath" +
            "?overview=full&geometries=geojson&steps=true$excludeParam"

        val body = httpGet(url) ?: return null
        val json = JSONObject(body)
        if (json.optString("code") != "Ok") return null
        val routes = json.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null

        val route0 = routes.getJSONObject(0)
        val totalDistanceM = route0.optDouble("distance", 0.0)
        val totalDurationSec = route0.optDouble("duration", 0.0)

        val coords = route0.getJSONObject("geometry").getJSONArray("coordinates")
        val points = ArrayList<NavLatLng>(coords.length())
        for (i in 0 until coords.length()) {
            val pair = coords.getJSONArray(i)
            val lng = pair.getDouble(0)
            val lat = pair.getDouble(1)
            points.add(NavLatLng(lat, lng))
        }
        if (points.size < 2) return null

        val rawSteps = ArrayList<NavStep>()
        val legs = route0.optJSONArray("legs") ?: JSONArray()
        var minPolyIdx = 0
        for (l in 0 until legs.length()) {
            val stepsJson = legs.getJSONObject(l).optJSONArray("steps") ?: continue
            for (s in 0 until stepsJson.length()) {
                val stepObj = stepsJson.getJSONObject(s)
                val maneuverObj = stepObj.getJSONObject("maneuver")
                val typeStr = maneuverObj.optString("type", "")
                val modStr = maneuverObj.optString("modifier", "")
                val exitNum = maneuverObj.optInt("exit", 0)
                val loc = maneuverObj.getJSONArray("location")
                val mLng = loc.getDouble(0)
                val mLat = loc.getDouble(1)
                val roadName = stepObj.optString("name", "").trim()
                val stepDist = stepObj.optDouble("distance", 0.0)

                val maneuverType = mapOsrmManeuver(typeStr, modStr)
                val (instrId, instrEn) = buildBilingualInstruction(
                    typeStr = typeStr,
                    modStr = modStr,
                    exitNum = exitNum,
                    roadName = roadName,
                    maneuver = maneuverType
                )
                val closestIdx = findClosestPointIndexForward(mLat, mLng, points, minPolyIdx)
                minPolyIdx = closestIdx
                rawSteps.add(
                    NavStep(
                        instructionId = instrId,
                        instructionEn = instrEn,
                        roadName = roadName,
                        maneuver = maneuverType,
                        distanceMeters = stepDist,
                        lat = mLat,
                        lng = mLng,
                        startPolyIndex = closestIdx
                    )
                )
            }
        }

        return ParsedOsrmRoute(
            points = points,
            steps = rawSteps,
            totalDistanceM = totalDistanceM,
            totalDurationSec = totalDurationSec
        )
    }

    private fun searchPhoton(
        query: String,
        nearLat: Double?,
        nearLng: Double?,
        limit: Int
    ): List<NavSearchPlace> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val bias = if (nearLat != null && nearLng != null) {
            String.format(Locale.US, "&lat=%.6f&lon=%.6f", nearLat, nearLng)
        } else {
            ""
        }
        val url = "https://photon.komoot.io/api/?q=$encoded&limit=$limit$bias"
        val body = httpGet(url) ?: return emptyList()
        val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
        val results = ArrayList<NavSearchPlace>(features.length())

        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lng = coords.getDouble(0)
            val lat = coords.getDouble(1)
            val props = feat.optJSONObject("properties") ?: continue

            val name = props.optString("name").trim().ifBlank {
                listOf(props.optString("street"), props.optString("housenumber"))
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .trim()
            }
            if (name.isBlank()) continue

            val subtitleParts = listOf(
                props.optString("street").takeIf { it.isNotBlank() && !it.equals(name, true) },
                props.optString("district").takeIf { it.isNotBlank() },
                props.optString("city").takeIf { it.isNotBlank() },
                props.optString("state").takeIf { it.isNotBlank() }
            ).filterNotNull().distinct()

            val distM = if (nearLat != null && nearLng != null) {
                distanceMeters(nearLat, nearLng, lat, lng).roundToInt()
            } else {
                null
            }
            val osmType = props.optString("osm_type").trim()
                .uppercase(Locale.US)
                .takeIf { it in setOf("N", "W", "R") }
            val osmId = props.optLong("osm_id", 0L).takeIf { it > 0L }
            val category = props.optString("osm_value").trim()
                .ifBlank { props.optString("osm_key").trim() }
                .takeIf { it.isNotBlank() }

            results.add(
                NavSearchPlace(
                    name = name,
                    subtitle = subtitleParts.take(3).joinToString(" · "),
                    lat = lat,
                    lng = lng,
                    distanceMeters = distM,
                    osmType = osmType,
                    osmId = osmId,
                    category = category
                )
            )
        }
        return results
    }

    private fun searchNominatim(
        query: String,
        nearLat: Double?,
        nearLng: Double?,
        limit: Int
    ): List<NavSearchPlace> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&q=$encoded" +
            "&limit=$limit&countrycodes=id&addressdetails=1"
        val body = httpGet(url) ?: return emptyList()
        val arr = JSONArray(body)
        val results = ArrayList<NavSearchPlace>(arr.length())

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lng = obj.optString("lon").toDoubleOrNull() ?: continue
            val displayName = obj.optString("display_name").trim()
            val shortName = obj.optString("name").trim()
                .ifBlank { displayName.substringBefore(',').trim() }
            if (shortName.isBlank()) continue

            val subtitle = displayName
                .split(',')
                .drop(1)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(3)
                .joinToString(" · ")

            val distM = if (nearLat != null && nearLng != null) {
                distanceMeters(nearLat, nearLng, lat, lng).roundToInt()
            } else {
                null
            }
            val osmType = when (obj.optString("osm_type").trim().lowercase(Locale.US)) {
                "node" -> "N"
                "way" -> "W"
                "relation" -> "R"
                else -> null
            }
            val osmId = obj.optLong("osm_id", 0L).takeIf { it > 0L }
            val category = obj.optString("type").trim()
                .ifBlank { obj.optString("category").trim() }
                .takeIf { it.isNotBlank() }

            results.add(
                NavSearchPlace(
                    name = shortName,
                    subtitle = subtitle,
                    lat = lat,
                    lng = lng,
                    distanceMeters = distM,
                    osmType = osmType,
                    osmId = osmId,
                    category = category
                )
            )
        }
        return results
    }

    suspend fun fetchPlaceDetails(
        place: NavSearchPlace,
        isIdLang: Boolean
    ): NavPlaceDetails = withContext(Dispatchers.IO) {
        val cacheKey = String.format(
            Locale.US,
            "%s:%s:%.5f,%.5f:%b",
            place.osmType ?: "",
            place.osmId?.toString() ?: "",
            place.lat,
            place.lng,
            isIdLang
        )
        placeDetailsCache[cacheKey]?.let { return@withContext it }

        var fullAddress: String? = place.subtitle.takeIf { it.isNotBlank() }
        var openingHours: String? = place.knownHours
        var phone: String? = null
        var website: String? = null
        var wikiTag: String? = null
        var osmImageUrl: String? = null
        var osmOverview: String? = null
        var rawCategory: String? = place.category

        val nominatimObj = runCatching { fetchNominatimPlaceJson(place) }.getOrNull()
        if (nominatimObj != null) {
            val display = nominatimObj.optString("display_name").trim()
            if (display.isNotBlank()) fullAddress = display

            if (rawCategory.isNullOrBlank()) {
                rawCategory = nominatimObj.optString("type").trim()
                    .ifBlank { nominatimObj.optString("category").trim() }
                    .takeIf { it.isNotBlank() }
            }

            val extra = nominatimObj.optJSONObject("extratags")
            if (extra != null) {
                val hoursRaw = extra.optString("opening_hours").trim()
                // Reverse lookups can land on a neighbouring object: keep hours we already know for this place.
                if (hoursRaw.isNotBlank() && place.knownHours == null) {
                    openingHours = if (hoursRaw.equals("24/7", ignoreCase = true)) {
                        if (isIdLang) "Buka 24 jam" else "Open 24 hours"
                    } else {
                        hoursRaw
                    }
                }
                phone = extra.optString("phone").trim()
                    .ifBlank { extra.optString("contact:phone").trim() }
                    .takeIf { it.isNotBlank() }
                website = extra.optString("website").trim()
                    .ifBlank { extra.optString("contact:website").trim() }
                    .takeIf { it.isNotBlank() }
                wikiTag = extra.optString("wikipedia").trim().takeIf { it.isNotBlank() }
                osmImageUrl = extra.optString("image").trim()
                    .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                osmOverview = extra.optString(if (isIdLang) "description:id" else "description:en").trim()
                    .ifBlank { extra.optString("description").trim() }
                    .takeIf { it.isNotBlank() }
            }
        }

        val wikiSummary = runCatching {
            fetchWikipediaSummary(place = place, wikiTag = wikiTag, isIdLang = isIdLang)
        }.getOrNull()

        val details = NavPlaceDetails(
            categoryLabel = formatOsmCategoryLabel(rawCategory, isIdLang),
            fullAddress = fullAddress,
            openingHours = openingHours,
            phone = phone,
            website = website,
            overview = wikiSummary?.first ?: osmOverview,
            imageUrl = wikiSummary?.second ?: osmImageUrl
        )
        placeDetailsCache[cacheKey] = details
        details
    }

    private fun fetchNominatimPlaceJson(place: NavSearchPlace): JSONObject? {
        if (place.osmType != null && place.osmId != null) {
            val lookupUrl = "https://nominatim.openstreetmap.org/lookup?format=jsonv2" +
                "&osm_ids=${place.osmType}${place.osmId}&extratags=1&addressdetails=1"
            val lookupBody = httpGet(lookupUrl)
            if (!lookupBody.isNullOrBlank()) {
                val obj = JSONArray(lookupBody).optJSONObject(0)
                if (obj != null) return obj
            }
        }
        val reverseUrl = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&extratags=1&addressdetails=1",
            place.lat,
            place.lng
        )
        val reverseBody = httpGet(reverseUrl) ?: return null
        return JSONObject(reverseBody)
    }

    private fun fetchWikipediaSummary(
        place: NavSearchPlace,
        wikiTag: String?,
        isIdLang: Boolean
    ): Pair<String?, String?>? {
        if (!wikiTag.isNullOrBlank()) {
            val colonIdx = wikiTag.indexOf(':')
            val lang: String
            val rawTitle: String
            if (colonIdx > 0 && colonIdx <= 5) {
                lang = wikiTag.substring(0, colonIdx).trim().lowercase(Locale.US)
                rawTitle = wikiTag.substring(colonIdx + 1).trim()
            } else {
                lang = if (isIdLang) "id" else "en"
                rawTitle = wikiTag.trim()
            }
            if (rawTitle.isNotBlank()) {
                val parsed = requestWikiRestSummary(lang, rawTitle, expectedLat = null, expectedLng = null)
                if (parsed != null) return parsed
            }
            return null
        }

        val cleanName = place.name.trim()
        if (cleanName.length < 4) return null
        val primaryLang = if (isIdLang) "id" else "en"
        val secondaryLang = if (isIdLang) "en" else "id"
        return requestWikiRestSummary(primaryLang, cleanName, place.lat, place.lng)
            ?: requestWikiRestSummary(secondaryLang, cleanName, place.lat, place.lng)
    }

    private fun requestWikiRestSummary(
        lang: String,
        title: String,
        expectedLat: Double?,
        expectedLng: Double?
    ): Pair<String?, String?>? {
        val normalized = title.replace(' ', '_')
        val encoded = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")
        val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$encoded"
        val body = httpGet(url) ?: return null
        val obj = JSONObject(body)
        if (obj.optString("type").equals("disambiguation", ignoreCase = true)) return null

        if (expectedLat != null && expectedLng != null) {
            val coords = obj.optJSONObject("coordinates") ?: return null
            val cLat = coords.optDouble("lat", Double.NaN)
            val cLng = coords.optDouble("lon", Double.NaN)
            if (cLat.isNaN() || cLng.isNaN()) return null
            if (distanceMeters(expectedLat, expectedLng, cLat, cLng) > 3_000.0) return null
        }

        val extract = obj.optString("extract").trim().takeIf { it.isNotBlank() }
        val thumb = obj.optJSONObject("thumbnail")?.optString("source")?.trim()
            ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        if (extract == null && thumb == null) return null
        return extract to thumb
    }

    private fun formatOsmCategoryLabel(raw: String?, isIdLang: Boolean): String? {
        val v = raw?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return null
        return when (v) {
            "fuel" -> if (isIdLang) "SPBU" else "Gas Station"
            "convenience", "supermarket" -> "Minimarket"
            "place_of_worship" -> if (isIdLang) "Masjid / Tempat Ibadah" else "Place of Worship"
            "car_repair" -> if (isIdLang) "Bengkel" else "Workshop"
            "restaurant", "cafe", "fast_food" -> if (isIdLang) "Kuliner" else "Dining"
            "hospital", "clinic" -> if (isIdLang) "Kesehatan" else "Medical"
            "hotel", "guest_house" -> "Hotel"
            "bank", "atm" -> "Bank & ATM"
            "mall", "department_store" -> if (isIdLang) "Pusat Belanja" else "Shopping"
            "aerodrome" -> if (isIdLang) "Bandara" else "Airport"
            "station" -> if (isIdLang) "Stasiun" else "Station"
            "services" -> "Rest Area"
            else -> v.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mapOsrmManeuver(typeStr: String, modStr: String): NavManeuverType = when (typeStr) {
        "arrive" -> NavManeuverType.ARRIVE
        "depart" -> NavManeuverType.DEPART
        "roundabout", "rotary", "roundabout turn" -> NavManeuverType.ROUNDABOUT
        else -> when (modStr) {
            "left" -> NavManeuverType.LEFT
            "right" -> NavManeuverType.RIGHT
            "slight left" -> NavManeuverType.SLIGHT_LEFT
            "slight right" -> NavManeuverType.SLIGHT_RIGHT
            "sharp left" -> NavManeuverType.SHARP_LEFT
            "sharp right" -> NavManeuverType.SHARP_RIGHT
            "uturn" -> NavManeuverType.UTURN
            else -> NavManeuverType.STRAIGHT
        }
    }

    private fun buildBilingualInstruction(
        typeStr: String,
        modStr: String,
        exitNum: Int,
        roadName: String,
        maneuver: NavManeuverType
    ): Pair<String, String> {
        val keJalan = if (roadName.isNotBlank()) " ke $roadName" else ""
        val ontoRoad = if (roadName.isNotBlank()) " onto $roadName" else ""

        if (maneuver == NavManeuverType.ARRIVE) {
            return "Tiba di tujuan" to "Arrive at destination"
        }
        if (maneuver == NavManeuverType.DEPART) {
            val dirId = if (roadName.isNotBlank()) "Mulai di $roadName" else "Mulai perjalanan"
            val dirEn = if (roadName.isNotBlank()) "Head along $roadName" else "Start driving"
            return dirId to dirEn
        }
        if (maneuver == NavManeuverType.ROUNDABOUT) {
            val exitId = if (exitNum > 0) "Ambil keluar ke-$exitNum di bundaran$keJalan" else "Masuk bundaran$keJalan"
            val exitEn = if (exitNum > 0) "Take exit $exitNum at roundabout$ontoRoad" else "Enter roundabout$ontoRoad"
            return exitId to exitEn
        }
        if (typeStr == "merge" || typeStr == "on ramp" || typeStr == "off ramp" || typeStr == "fork") {
            return when {
                modStr.contains("left") -> "Ambil lajur kiri$keJalan" to "Keep left$ontoRoad"
                modStr.contains("right") -> "Ambil lajur kanan$keJalan" to "Keep right$ontoRoad"
                else -> "Lanjut lurus$keJalan" to "Continue straight$ontoRoad"
            }
        }

        return when (maneuver) {
            NavManeuverType.LEFT -> "Belok kiri$keJalan" to "Turn left$ontoRoad"
            NavManeuverType.RIGHT -> "Belok kanan$keJalan" to "Turn right$ontoRoad"
            NavManeuverType.SLIGHT_LEFT -> "Serong kiri$keJalan" to "Bear left$ontoRoad"
            NavManeuverType.SLIGHT_RIGHT -> "Serong kanan$keJalan" to "Bear right$ontoRoad"
            NavManeuverType.SHARP_LEFT -> "Belok tajam kiri$keJalan" to "Sharp left$ontoRoad"
            NavManeuverType.SHARP_RIGHT -> "Belok tajam kanan$keJalan" to "Sharp right$ontoRoad"
            NavManeuverType.UTURN -> "Putar balik$keJalan" to "Make a U-turn$ontoRoad"
            else -> "Lurus terus$keJalan" to "Continue straight$ontoRoad"
        }
    }

    private data class SegmentProjection(
        val segmentIndex: Int,
        val projectedPoint: NavLatLng,
        val crossTrackMeters: Double
    )

    private fun projectOntoPolyline(lat: Double, lng: Double, poly: List<NavLatLng>): SegmentProjection {
        val refLatRad = Math.toRadians(lat)
        val cosLat = cos(refLatRad).coerceAtLeast(0.2)
        val mPerDegLat = 111_320.0
        val mPerDegLng = 111_320.0 * cosLat

        var bestDistSq = Double.MAX_VALUE
        var bestSeg = 0
        var bestPoint = poly[0]

        for (i in 0 until poly.size - 1) {
            val a = poly[i]
            val b = poly[i + 1]
            val ax = (a.lng - lng) * mPerDegLng
            val ay = (a.lat - lat) * mPerDegLat
            val bx = (b.lng - lng) * mPerDegLng
            val by = (b.lat - lat) * mPerDegLat

            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            val t = if (abLenSq > 1e-6) {
                ((-ax * abx - ay * aby) / abLenSq).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            val px = ax + abx * t
            val py = ay + aby * t
            val distSq = px * px + py * py
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestSeg = i
                bestPoint = NavLatLng(
                    lat = a.lat + (b.lat - a.lat) * t,
                    lng = a.lng + (b.lng - a.lng) * t
                )
            }
        }
        return SegmentProjection(
            segmentIndex = bestSeg,
            projectedPoint = bestPoint,
            crossTrackMeters = sqrt(bestDistSq)
        )
    }

    private fun findClosestPointIndexForward(
        targetLat: Double,
        targetLng: Double,
        points: List<NavLatLng>,
        startFrom: Int
    ): Int {
        var bestIdx = startFrom.coerceIn(0, points.lastIndex)
        var bestDist = Double.MAX_VALUE
        for (i in bestIdx until points.size) {
            val d = distanceMeters(targetLat, targetLng, points[i].lat, points[i].lng)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
                if (d < 5.0) break
            }
        }
        return bestIdx
    }

    private fun polylineLengthMeters(points: List<NavLatLng>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until points.size - 1) {
            sum += distanceMeters(points[i].lat, points[i].lng, points[i + 1].lat, points[i + 1].lng)
        }
        return sum
    }

    private fun distanceAlongRange(
        startPt: NavLatLng,
        poly: List<NavLatLng>,
        firstPolyIdx: Int,
        endPolyIdx: Int
    ): Double {
        if (firstPolyIdx > endPolyIdx) return distanceMeters(startPt.lat, startPt.lng, poly[endPolyIdx].lat, poly[endPolyIdx].lng)
        var sum = distanceMeters(startPt.lat, startPt.lng, poly[firstPolyIdx].lat, poly[firstPolyIdx].lng)
        for (i in firstPolyIdx until endPolyIdx) {
            sum += distanceMeters(poly[i].lat, poly[i].lng, poly[i + 1].lat, poly[i + 1].lng)
        }
        return sum
    }

    fun filterDistinctPlaces(
        places: List<NavSearchPlace>,
        minSeparationMeters: Double = 350.0
    ): List<NavSearchPlace> {
        if (places.size <= 1) return places
        val distinct = ArrayList<NavSearchPlace>(places.size)
        for (candidate in places) {
            val isDuplicate = distinct.any { kept ->
                distanceMeters(kept.lat, kept.lng, candidate.lat, candidate.lng) < minSeparationMeters
            }
            if (!isDuplicate) {
                distinct.add(candidate)
            }
        }
        return distinct
    }

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLng = (lng2 - lng1) * PI / 180.0
        val phi1 = lat1 * PI / 180.0
        val phi2 = lat2 * PI / 180.0
        val sinLat = sin(dLat / 2.0)
        val sinLng = sin(dLng / 2.0)
        val h = sinLat * sinLat + cos(phi1) * cos(phi2) * sinLng * sinLng
        return 2.0 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    private fun truncateLabel(raw: String, maxLen: Int): String =
        if (raw.length <= maxLen) raw else raw.take(maxLen - 1).trimEnd() + "…"
}
