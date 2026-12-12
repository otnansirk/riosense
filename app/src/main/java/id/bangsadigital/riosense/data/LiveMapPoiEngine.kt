package id.bangsadigital.riosense.data

import id.bangsadigital.riosense.model.MapPoiCategory
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class MapPoi(
    val id: String,
    val name: String,
    val shortLabel: String,
    val category: MapPoiCategory,
    val lat: Double,
    val lng: Double,
    val priority: Int
)

enum class PoiRoadSide {
    LEFT,
    RIGHT,
    AHEAD
}

data class AheadPoiAlert(
    val poi: MapPoi,
    val distanceMeters: Int,
    val roundedMeters: Int,
    val side: PoiRoadSide
)

data class AheadPoiSlots(
    val left: AheadPoiAlert? = null,
    val right: AheadPoiAlert? = null
)

/**
 * Extracts, classifies, deduplicates, and computes corridor-ahead alerts for POIs already
 * present inside MapLibre's decoded OpenMapTiles "poi" vector layer — zero extra network calls.
 */
object LiveMapPoiEngine {

    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val MAX_POI_RADIUS_M = 1_100.0
    private const val DEDUP_RADIUS_M = 45.0
    private const val MAX_DISPLAY_POIS = 45

    private val MINIMARKET_CHAIN_KEYWORDS = listOf(
        "indomaret",
        "alfamart",
        "alfamidi",
        "circle k",
        "lawson",
        "familymart",
        "super indo",
        "alfa express",
        "212 mart",
        "mirota"
    )

    private val STATION_CODE_REGEX = Regex("""\b\d{2}\.\d{3}\.\d{2}\b""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun iconIdFor(category: MapPoiCategory): String = when (category) {
        MapPoiCategory.FUEL -> "poi_fuel"
        MapPoiCategory.MINIMARKET -> "poi_minimarket"
        MapPoiCategory.MOSQUE -> "poi_mosque"
        MapPoiCategory.REST_AREA -> "poi_rest_area"
        MapPoiCategory.WORKSHOP -> "poi_workshop"
    }

    fun extractPoisFromFeatures(
        features: List<Feature>,
        enabledCategories: Set<MapPoiCategory>,
        refLat: Double,
        refLng: Double
    ): List<MapPoi> {
        if (enabledCategories.isEmpty() || features.isEmpty()) return emptyList()

        val candidates = ArrayList<Pair<MapPoi, Double>>(64)

        for (feature in features) {
            val pt = feature.geometry() as? Point ?: continue
            val lat = pt.latitude()
            val lng = pt.longitude()
            val distM = distanceMeters(refLat, refLng, lat, lng)
            if (distM > MAX_POI_RADIUS_M) continue

            val cls = readStringProp(feature, "class")?.lowercase(Locale.ROOT).orEmpty()
            val sub = readStringProp(feature, "subclass")?.lowercase(Locale.ROOT).orEmpty()
            val rawName = (readStringProp(feature, "name:latin") ?: readStringProp(feature, "name"))
                ?.trim()
                .orEmpty()
            val lowerName = rawName.lowercase(Locale.ROOT)

            val classified = classifyPoi(cls, sub, rawName, lowerName) ?: continue
            val (category, displayName, priority) = classified
            if (category !in enabledCategories) continue

            val shortLabel = truncateLabel(displayName, 18)
            val idLat = (lat * 100_000.0).roundToInt()
            val idLng = (lng * 100_000.0).roundToInt()
            val poi = MapPoi(
                id = "${category.name}_${idLat}_${idLng}_${shortLabel}",
                name = displayName,
                shortLabel = shortLabel,
                category = category,
                lat = lat,
                lng = lng,
                priority = priority
            )
            candidates.add(poi to distM)
        }

        if (candidates.isEmpty()) return emptyList()

        // Prefer higher-priority and richer names first when deduplicating tile-boundary overlaps
        val sortedForDedup = candidates.sortedWith(
            compareByDescending<Pair<MapPoi, Double>> { it.first.priority }
                .thenByDescending { it.first.name.length }
                .thenBy { it.second }
        )

        val kept = ArrayList<Pair<MapPoi, Double>>(MAX_DISPLAY_POIS)
        for (entry in sortedForDedup) {
            val poi = entry.first
            val duplicateExists = kept.any { (existing, _) ->
                existing.category == poi.category &&
                    distanceMeters(existing.lat, existing.lng, poi.lat, poi.lng) <= DEDUP_RADIUS_M
            }
            if (!duplicateExists) {
                kept.add(entry)
            }
        }

        return kept
            .sortedBy { it.second }
            .take(MAX_DISPLAY_POIS)
            .map { it.first }
    }

    fun computeAheadPois(
        pois: List<MapPoi>,
        carLat: Double,
        carLng: Double,
        carBearingDeg: Float
    ): AheadPoiSlots {
        if (pois.isEmpty()) return AheadPoiSlots()

        val leftCandidates = ArrayList<AheadPoiAlert>()
        val rightCandidates = ArrayList<AheadPoiAlert>()
        val aheadCandidates = ArrayList<AheadPoiAlert>()

        for (poi in pois) {
            val distM = distanceMeters(carLat, carLng, poi.lat, poi.lng)
            if (distM < 35.0) continue

            val poiBearing = bearingDegrees(carLat, carLng, poi.lat, poi.lng)
            val relDeg = ((poiBearing - carBearingDeg + 540.0) % 360.0) - 180.0
            if (abs(relDeg) > 50.0) continue

            val relRad = Math.toRadians(relDeg)
            val forwardM = distM * cos(relRad)
            val lateralM = distM * sin(relRad)

            val maxForwardM = if (poi.category == MapPoiCategory.FUEL || poi.category == MapPoiCategory.REST_AREA) {
                650.0
            } else {
                480.0
            }
            val maxLateralM = if (poi.category == MapPoiCategory.FUEL || poi.category == MapPoiCategory.REST_AREA) {
                95.0
            } else {
                65.0
            }

            if (forwardM < 35.0 || forwardM > maxForwardM || abs(lateralM) > maxLateralM) continue

            val side = when {
                lateralM <= -8.0 -> PoiRoadSide.LEFT
                lateralM >= 8.0 -> PoiRoadSide.RIGHT
                else -> PoiRoadSide.AHEAD
            }

            val rawMeters = distM.roundToInt()
            val rounded = smoothRoundMeters(rawMeters)
            val alert = AheadPoiAlert(
                poi = poi,
                distanceMeters = rawMeters,
                roundedMeters = rounded,
                side = side
            )
            when (side) {
                PoiRoadSide.LEFT -> leftCandidates.add(alert)
                PoiRoadSide.RIGHT -> rightCandidates.add(alert)
                PoiRoadSide.AHEAD -> aheadCandidates.add(alert)
            }
        }

        var leftSlot = pickBestAlert(leftCandidates)
        var rightSlot = pickBestAlert(rightCandidates)
        val centerBest = pickBestAlert(aheadCandidates)

        if (centerBest != null) {
            if (leftSlot == null) {
                leftSlot = centerBest
            } else if (rightSlot == null) {
                rightSlot = centerBest
            }
        }

        return AheadPoiSlots(left = leftSlot, right = rightSlot)
    }

    fun buildPoiGeoJson(pois: List<MapPoi>): FeatureCollection {
        if (pois.isEmpty()) return FeatureCollection.fromFeatures(emptyArray())
        val features = pois.map { poi ->
            Feature.fromGeometry(Point.fromLngLat(poi.lng, poi.lat)).apply {
                addStringProperty("icon", iconIdFor(poi.category))
                addStringProperty("label", poi.shortLabel)
            }
        }
        return FeatureCollection.fromFeatures(features)
    }

    private fun pickBestAlert(candidates: List<AheadPoiAlert>): AheadPoiAlert? {
        if (candidates.isEmpty()) return null
        val sortedByDist = candidates.sortedBy { it.distanceMeters }
        val closest = sortedByDist.first()
        // If there's a higher-priority POI within 40 m of the closest one, prefer the landmark
        return sortedByDist
            .takeWhile { it.distanceMeters <= closest.distanceMeters + 40 }
            .maxWithOrNull(
                compareBy<AheadPoiAlert> { it.poi.priority }
                    .thenBy { -it.distanceMeters }
            )
    }

    private fun classifyPoi(
        cls: String,
        sub: String,
        rawName: String,
        lowerName: String
    ): Triple<MapPoiCategory, String, Int>? {
        val isFuel = cls == "fuel" ||
            sub == "fuel" ||
            lowerName.startsWith("spbu") ||
            lowerName.contains("pertamina") ||
            lowerName.contains("shell") ||
            lowerName.contains("vivo")
        if (isFuel) {
            val cleaned = cleanFuelName(rawName)
            val isMajorBrand = lowerName.contains("pertamina") ||
                lowerName.contains("shell") ||
                lowerName.contains("bp") ||
                lowerName.contains("vivo")
            return Triple(MapPoiCategory.FUEL, cleaned, if (isMajorBrand) 3 else 2)
        }

        val isKnownChain = MINIMARKET_CHAIN_KEYWORDS.any { lowerName.contains(it) }
        val isMinimarket = rawName.isNotBlank() && (
            sub == "convenience" ||
                sub == "supermarket" ||
                ((cls == "grocery" || cls == "shop") && isKnownChain)
            )
        if (isMinimarket) {
            val cleaned = cleanWhitespace(rawName)
            return Triple(MapPoiCategory.MINIMARKET, cleaned, if (isKnownChain) 3 else 1)
        }

        val isMosque = rawName.isNotBlank() &&
            cls == "place_of_worship" &&
            (sub == "muslim" ||
                lowerName.contains("masjid") ||
                lowerName.contains("musholla") ||
                lowerName.contains("mushola") ||
                lowerName.contains("mosque"))
        if (isMosque) {
            return Triple(MapPoiCategory.MOSQUE, cleanWhitespace(rawName), 1)
        }

        val isRestArea = sub == "rest_area" ||
            sub == "services" ||
            lowerName.contains("rest area")
        if (isRestArea) {
            val name = if (rawName.isNotBlank()) cleanWhitespace(rawName) else "Rest Area"
            return Triple(MapPoiCategory.REST_AREA, name, 3)
        }

        val isWorkshop = rawName.isNotBlank() && (
            sub == "car_repair" ||
                cls == "car_repair" ||
                (lowerName.contains("bengkel") && !lowerName.contains("sepeda"))
            )
        if (isWorkshop) {
            return Triple(MapPoiCategory.WORKSHOP, cleanWhitespace(rawName), 1)
        }

        return null
    }

    private fun cleanFuelName(rawName: String): String {
        if (rawName.isBlank()) return "SPBU"
        val stripped = rawName
            .replace(STATION_CODE_REGEX, " ")
            .let(::cleanWhitespace)
        return stripped.ifBlank { "SPBU" }
    }

    private fun cleanWhitespace(text: String): String =
        text.trim().replace(MULTI_SPACE_REGEX, " ")

    private fun truncateLabel(text: String, maxLen: Int): String {
        if (text.length <= maxLen) return text
        return text.take((maxLen - 1).coerceAtLeast(1)).trimEnd() + "…"
    }

    private fun smoothRoundMeters(meters: Int): Int = when {
        meters < 100 -> ((meters + 5) / 10 * 10).coerceAtLeast(40)
        meters < 300 -> (meters + 10) / 20 * 20
        else -> (meters + 25) / 50 * 50
    }

    private fun readStringProp(feature: Feature, key: String): String? {
        if (!feature.hasProperty(key)) return null
        return runCatching { feature.getStringProperty(key) }.getOrNull()
    }

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lng2 - lng1)
        val a = sin(dPhi / 2.0) * sin(dPhi / 2.0) +
            cos(phi1) * cos(phi2) * sin(dLambda / 2.0) * sin(dLambda / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_M * c
    }

    private fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
