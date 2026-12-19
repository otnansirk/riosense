package id.bangsadigital.riosense.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** POI categories of the offline database. Codes must match `build_poi_db.py`. */
enum class PoiCategory(val code: Int, val labelId: String, val labelEn: String) {
    FUEL(1, "SPBU", "Gas station"),
    ATM(2, "ATM", "ATM"),
    BANK(3, "Bank", "Bank"),
    MOSQUE(4, "Masjid", "Mosque"),
    PHARMACY(5, "Apotek", "Pharmacy"),
    HOSPITAL(6, "Rumah sakit", "Hospital"),
    CLINIC(7, "Klinik", "Clinic"),
    MINIMARKET(8, "Minimarket", "Convenience store"),
    WORKSHOP(9, "Bengkel", "Repair shop"),
    PARKING(10, "Parkir", "Parking"),
    HOTEL(11, "Hotel", "Hotel"),
    POLICE(12, "Kantor polisi", "Police"),
    MALL(13, "Mal", "Mall"),
    EV(14, "SPKLU", "EV charging"),
    REST_AREA(15, "Rest area", "Rest area"),
    FOOD(16, "Tempat makan", "Restaurant"),
    CAFE(17, "Kafe", "Cafe"),
    SUPERMARKET(18, "Supermarket", "Supermarket"),
    TOILET(19, "Toilet", "Toilet");

    companion object {
        fun fromCode(code: Int): PoiCategory? = entries.firstOrNull { it.code == code }
    }
}

/** A category request parsed from free text: "spbu shell terdekat" -> FUEL + name filter "shell". */
data class PoiCategoryQuery(
    val category: PoiCategory,
    /** Extra words that must appear in the name/brand (brand or specific kind), may be empty. */
    val nameFilter: String,
    /** "di tol" / "rest area": prefer stations on the toll road. */
    val tollOnly: Boolean,
    /** True when [nameFilter] is a brand (Shell, Indomaret) rather than part of a specific place name. */
    val brandOnly: Boolean = false,
    /** The request without "nearest"/toll words, e.g. "bank indonesia"; specific names must contain it. */
    val phrase: String = ""
)

/**
 * Detects "nearest <category>" style requests. Brand words (Shell, Indomaret...) keep the category but become a
 * name filter, so "pertamina terdekat" finds the nearest Pertamina station, not any station named "Pertamina".
 */
object PoiCategoryMatcher {
    private data class Rule(val category: PoiCategory, val pattern: Regex, val brandFilter: String? = null)

    private fun r(cat: PoiCategory, vararg words: String, brand: String? = null) =
        Rule(cat, Regex("\\b(?:${words.joinToString("|")})\\b"), brand)

    // Order matters: brands before generic words; more specific before broader.
    private val RULES = listOf(
        r(PoiCategory.FUEL, "pertamina", brand = "pertamina"),
        r(PoiCategory.FUEL, "shell", brand = "shell"),
        r(PoiCategory.FUEL, "spbu bp", "bp akr", brand = "bp"),
        r(PoiCategory.FUEL, "spbu vivo", brand = "vivo"),
        r(PoiCategory.EV, "spklu", "charging(?:\\s+station)?", "cas(?:\\s+mobil)?\\s+listrik", "ev\\s+charger"),
        r(PoiCategory.FUEL, "spbu", "pom\\s+bensin", "pom", "bensin", "isi\\s+bensin", "bbm", "gas\\s+station", "petrol\\s+station", "fuel"),
        r(PoiCategory.REST_AREA, "rest\\s*area", "tempat\\s+istirahat"),
        r(PoiCategory.ATM, "atm"),
        r(PoiCategory.BANK, "bank"),
        r(PoiCategory.MOSQUE, "masjid", "mesjid", "musholl?a", "mushall?a", "musala", "surau", "tempat\\s+sholat", "tempat\\s+shalat", "mosque"),
        r(PoiCategory.PHARMACY, "apotek", "apotik", "pharmacy", "drugstore"),
        r(PoiCategory.HOSPITAL, "rumah\\s+sakit", "rs", "igd", "ugd", "hospital"),
        r(PoiCategory.CLINIC, "klinik", "puskesmas", "clinic"),
        r(PoiCategory.MINIMARKET, "indomaret", brand = "indomaret"),
        r(PoiCategory.MINIMARKET, "alfamart", brand = "alfamart"),
        r(PoiCategory.MINIMARKET, "alfamidi", brand = "alfamidi"),
        r(PoiCategory.MINIMARKET, "minimarket", "mini\\s+market", "convenience\\s+store"),
        r(PoiCategory.SUPERMARKET, "supermarket", "swalayan", "hypermart", "superindo"),
        r(PoiCategory.WORKSHOP, "bengkel", "tambal\\s+ban", "tambah\\s+angin", "service\\s+mobil", "servis\\s+mobil", "repair\\s+shop", "mechanic"),
        r(PoiCategory.PARKING, "parkir(?:an)?", "parking"),
        r(PoiCategory.HOTEL, "hotel", "penginapan", "losmen", "homestay"),
        r(PoiCategory.POLICE, "polisi", "polsek", "polres", "polda", "police"),
        r(PoiCategory.MALL, "mall?", "plaza", "shopping\\s+center"),
        r(PoiCategory.CAFE, "kafe", "cafe", "coffee(?:\\s+shop)?", "kedai\\s+kopi", "warkop", "ngopi"),
        r(PoiCategory.FOOD, "restoran", "resto", "rumah\\s+makan", "tempat\\s+makan", "warung\\s+makan", "makan", "restaurant", "food"),
        r(PoiCategory.TOILET, "toilet", "wc", "kamar\\s+kecil", "restroom")
    )

    private val NEAR_WORDS = Regex(
        "\\b(?:terdekat|paling\\s+dekat|yang\\s+dekat|dekat\\s+sini|di\\s+sekitar(?:\\s+sini)?|sekitar\\s+sini|" +
            "nearby|nearest|closest|near\\s+me|around\\s+here|cari(?:kan|in)?|ada|di\\s*mana|yang|find|the)\\b"
    )
    private val TOLL_WORDS = Regex("\\b(?:di\\s+)?(?:jalan\\s+)?tol\\b|\\btoll\\b")

    fun detect(query: String): PoiCategoryQuery? {
        val q = query.lowercase(Locale.ROOT).trim()
        for (rule in RULES) {
            val m = rule.pattern.find(q) ?: continue
            // Toll flags exist only for fuel stations (Pertamina Siaga list).
            val toll = TOLL_WORDS.containsMatchIn(q) && rule.category == PoiCategory.FUEL
            // What's left after removing the category word, "nearest" words and toll words: e.g. "bakso" in
            // "warung makan bakso terdekat". Long leftovers mean it is a named place, not a category request.
            val rest = q.removeRange(m.range)
                .replace(NEAR_WORDS, " ")
                .replace(TOLL_WORDS, " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (rest.split(' ').count { it.isNotBlank() } > 3) return null
            val filter = listOfNotNull(rule.brandFilter, rest.takeIf { it.isNotBlank() }).joinToString(" ")
            val phrase = q.replace(NEAR_WORDS, " ").replace(TOLL_WORDS, " ").replace(Regex("\\s+"), " ").trim()
            return PoiCategoryQuery(rule.category, filter, toll, brandOnly = rest.isBlank(), phrase = phrase)
        }
        return null
    }
}

data class OfflinePoi(
    val category: PoiCategory,
    val name: String,
    val brand: String?,
    val lat: Double,
    val lng: Double,
    val address: String?,
    val openingHours: String?,
    val onTollRoad: Boolean,
    val siaga24h: Boolean,
    val open24h: Boolean,
    val distanceMeters: Int
)

/**
 * Bundled offline POI index (OSM + Overture Maps + Pertamina Siaga) for instant, free, quota-less "nearest X"
 * and name lookups. Built by `scripts/poi/build_poi_db.py`; rows are bucketed into 0.05° cells so a lookup only
 * touches the few cells around the car.
 */
object OfflinePoiDatabase {
    private const val ASSET = "poi/riosense_poi.db"
    private const val CELLS_PER_DEG = 20
    private const val CELL_DEG = 1.0 / CELLS_PER_DEG

    @Volatile private var appContext: Context? = null
    @Volatile private var db: SQLiteDatabase? = null
    private val lock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val attribution: String
        get() = "© OpenStreetMap contributors · Overture Maps Foundation"

    /** Nearest places of [query]'s category, widening the search ring up to [maxKm]. */
    fun nearest(query: PoiCategoryQuery, lat: Double, lng: Double, limit: Int = 8, maxKm: Double = 60.0): List<OfflinePoi> {
        val database = open() ?: return emptyList()
        val tokens = tokens(query.nameFilter)
        var ring = 1
        var found = emptyList<OfflinePoi>()
        while (true) {
            val rows = queryRing(database, lat, lng, ring, query.category.code, tokens)
                .let { list -> if (query.tollOnly) list.filter { it.onTollRoad } else list }
                // "Bank Indonesia" must not resolve to the nearest "Bank Rakyat Indonesia" branch.
                .let { list ->
                    if (query.brandOnly || query.nameFilter.isBlank()) list
                    else list.filter { it.name.lowercase(Locale.ROOT).contains(query.phrase) }
                }
            // Only accept results inside the ring's guaranteed radius; farther ones may be beaten by unscanned cells.
            val safeRadiusM = ring * CELL_DEG * 111_000 * cos(lat * PI / 180)
            found = rows.filter { it.distanceMeters <= safeRadiusM }.sortedBy { it.distanceMeters }
            val radiusKm = safeRadiusM / 1000
            if (found.size >= limit || radiusKm >= maxKm) {
                if (found.isEmpty()) found = rows.sortedBy { it.distanceMeters }
                break
            }
            ring = if (ring < 4) ring * 2 else ring + 4
        }
        return found.take(limit)
    }

    /** Places whose name contains every word of [text], nearest first, within ~[maxKm]. */
    fun searchByName(text: String, lat: Double, lng: Double, limit: Int = 8, maxKm: Double = 40.0): List<OfflinePoi> {
        val database = open() ?: return emptyList()
        val tokens = tokens(text)
        if (tokens.isEmpty()) return emptyList()
        val ring = (maxKm / (CELL_DEG * 111.0)).roundToInt().coerceIn(1, 8)
        return queryRing(database, lat, lng, ring, null, tokens).sortedBy { it.distanceMeters }.take(limit)
    }

    private fun tokens(text: String): List<String> =
        text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }

    private fun queryRing(
        database: SQLiteDatabase,
        lat: Double,
        lng: Double,
        ring: Int,
        categoryCode: Int?,
        tokens: List<String>
    ): List<OfflinePoi> {
        // Same formula as the builder (floor(x * 20)), so cell ids match exactly at boundaries.
        val cLat = floor(lat * CELLS_PER_DEG).toInt()
        val cLng = floor(lng * CELLS_PER_DEG).toInt()
        val cells = ArrayList<Int>((2 * ring + 1) * (2 * ring + 1))
        for (dy in -ring..ring) for (dx in -ring..ring) cells += (cLat + dy) * 10_000 + (cLng + dx)
        val where = StringBuilder("cell IN (${cells.joinToString(",")})")
        val args = ArrayList<String>()
        if (categoryCode != null) {
            where.append(" AND cat = ?")
            args += categoryCode.toString()
        }
        for (t in tokens) {
            where.append(" AND (name LIKE ? OR lower(ifnull(brand,'')) LIKE ?)")
            args += "%$t%"
            args += "%$t%"
        }
        val out = ArrayList<OfflinePoi>()
        database.rawQuery(
            "SELECT cat, name, brand, lat, lon, addr, hours, flags FROM poi WHERE $where LIMIT 4000",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                val cat = PoiCategory.fromCode(c.getInt(0)) ?: continue
                val pLat = c.getDouble(3)
                val pLng = c.getDouble(4)
                val flags = c.getInt(7)
                out += OfflinePoi(
                    category = cat,
                    name = c.getString(1),
                    brand = c.getString(2),
                    lat = pLat,
                    lng = pLng,
                    address = c.getString(5),
                    openingHours = c.getString(6),
                    onTollRoad = flags and 1 != 0,
                    siaga24h = flags and 2 != 0,
                    open24h = flags and 4 != 0,
                    distanceMeters = distanceMeters(lat, lng, pLat, pLng).roundToInt()
                )
            }
        }
        return out
    }

    /** Copies the bundled database out of the APK once per app version (SQLite cannot read inside assets). */
    private fun open(): SQLiteDatabase? {
        db?.let { return it }
        val ctx = appContext ?: return null
        synchronized(lock) {
            db?.let { return it }
            return runCatching {
                val dir = File(ctx.filesDir, "poi").apply { mkdirs() }
                val version = ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
                val target = File(dir, "riosense_poi.db")
                val stamp = File(dir, "riosense_poi.version")
                if (!target.exists() || stamp.takeIf { it.exists() }?.readText() != version.toString()) {
                    val tmp = File(dir, "riosense_poi.db.tmp")
                    ctx.assets.open(ASSET).use { input -> tmp.outputStream().use { input.copyTo(it, 256 * 1024) } }
                    target.delete()
                    tmp.renameTo(target)
                    stamp.writeText(version.toString())
                }
                SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
                    .also { db = it }
            }.getOrNull()
        }
    }

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = (lat2 - lat1) * PI / 180
        val dLng = (lng2 - lng1) * PI / 180
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * PI / 180) * cos(lat2 * PI / 180) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * asin(sqrt(a))
    }
}
