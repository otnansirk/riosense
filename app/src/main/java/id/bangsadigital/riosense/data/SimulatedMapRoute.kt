package id.bangsadigital.riosense.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SimRoutePoint(val lat: Double, val lng: Double)

data class SimMapRoutePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val distanceKm: Float,
    val defaultSpeedKmh: Int,
    val points: List<SimRoutePoint>
)

data class SimMapDriveState(
    val activePresetId: String? = null,
    val activeTitle: String = "",
    val isPlaying: Boolean = false,
    val arrivedAtDestination: Boolean = false,
    val progressFraction: Float = 0f,
    val traveledMeters: Float = 0f,
    val totalMeters: Float = 0f,
    val lat: Double? = null,
    val lng: Double? = null,
    val bearingDeg: Float = 0f
)

/**
 * Indoor Live Map road simulator using real OpenStreetMap/OSRM polylines in Yogyakarta
 * (Point A -> Point B) so the user can test live road camera movement and turning without driving.
 */
object SimulatedMapDriveController {

    private val malioboroPoints = listOf(
        SimRoutePoint(-7.790527, 110.366117),
        SimRoutePoint(-7.79055, 110.366114),
        SimRoutePoint(-7.790828, 110.366079),
        SimRoutePoint(-7.791149, 110.366039),
        SimRoutePoint(-7.791332, 110.366016),
        SimRoutePoint(-7.791646, 110.365976),
        SimRoutePoint(-7.791768, 110.365961),
        SimRoutePoint(-7.792043, 110.365927),
        SimRoutePoint(-7.79234, 110.365889),
        SimRoutePoint(-7.792643, 110.365851),
        SimRoutePoint(-7.793755, 110.365712),
        SimRoutePoint(-7.79402, 110.365678),
        SimRoutePoint(-7.794255, 110.365649),
        SimRoutePoint(-7.795218, 110.365528),
        SimRoutePoint(-7.795855, 110.365448),
        SimRoutePoint(-7.796362, 110.365385),
        SimRoutePoint(-7.797437, 110.365256),
        SimRoutePoint(-7.798352, 110.365137),
        SimRoutePoint(-7.798589, 110.365106),
        SimRoutePoint(-7.79883, 110.365074),
        SimRoutePoint(-7.799073, 110.365043),
        SimRoutePoint(-7.799486, 110.364989),
        SimRoutePoint(-7.799674, 110.364965),
        SimRoutePoint(-7.799843, 110.364944),
        SimRoutePoint(-7.800204, 110.364899),
        SimRoutePoint(-7.800244, 110.364894),
        SimRoutePoint(-7.800763, 110.364829),
        SimRoutePoint(-7.800883, 110.364814),
        SimRoutePoint(-7.80106, 110.364792),
        SimRoutePoint(-7.801083, 110.364789),
        SimRoutePoint(-7.801167, 110.364779),
        SimRoutePoint(-7.801375, 110.364753),
        SimRoutePoint(-7.801368, 110.364938),
        SimRoutePoint(-7.801365, 110.365023),
        SimRoutePoint(-7.801366, 110.365047),
        SimRoutePoint(-7.801371, 110.365197),
        SimRoutePoint(-7.801389, 110.365688),
        SimRoutePoint(-7.80143, 110.366881),
        SimRoutePoint(-7.801431, 110.366908),
        SimRoutePoint(-7.80144, 110.367155),
        SimRoutePoint(-7.801446, 110.367329),
        SimRoutePoint(-7.801447, 110.36736),
        SimRoutePoint(-7.801474, 110.36814),
        SimRoutePoint(-7.801483, 110.368375),
        SimRoutePoint(-7.801505, 110.369015),
        SimRoutePoint(-7.801506, 110.369039),
        SimRoutePoint(-7.801509, 110.369269),
        SimRoutePoint(-7.80151, 110.369343),
        SimRoutePoint(-7.801512, 110.369462),
        SimRoutePoint(-7.801512, 110.369513),
        SimRoutePoint(-7.801521, 110.370285),
        SimRoutePoint(-7.801525, 110.3707),
        SimRoutePoint(-7.801527, 110.370836),
        SimRoutePoint(-7.801527, 110.370902),
        SimRoutePoint(-7.801501, 110.370946),
        SimRoutePoint(-7.801503, 110.371065),
        SimRoutePoint(-7.801509, 110.371416),
        SimRoutePoint(-7.801512, 110.371609),
        SimRoutePoint(-7.801515, 110.371783),
        SimRoutePoint(-7.801519, 110.372048),
        SimRoutePoint(-7.801527, 110.372524),
        SimRoutePoint(-7.80158, 110.372625),
        SimRoutePoint(-7.801582, 110.372719),
        SimRoutePoint(-7.801587, 110.373094),
        SimRoutePoint(-7.80159, 110.37322),
        SimRoutePoint(-7.801615, 110.373968),
        SimRoutePoint(-7.801618, 110.374062),
        SimRoutePoint(-7.801621, 110.374152),
        SimRoutePoint(-7.801623, 110.374331),
        SimRoutePoint(-7.801624, 110.3745)
    )

    private val magelangPoints = listOf(
        SimRoutePoint(-7.752434, 110.361803),
        SimRoutePoint(-7.752439, 110.361891),
        SimRoutePoint(-7.752451, 110.362174),
        SimRoutePoint(-7.752311, 110.36218),
        SimRoutePoint(-7.751411, 110.362217),
        SimRoutePoint(-7.750893, 110.362239),
        SimRoutePoint(-7.750401, 110.362282),
        SimRoutePoint(-7.750011, 110.362302),
        SimRoutePoint(-7.749764, 110.362317),
        SimRoutePoint(-7.749601, 110.362325),
        SimRoutePoint(-7.749567, 110.36232),
        SimRoutePoint(-7.749533, 110.362311),
        SimRoutePoint(-7.749503, 110.362293),
        SimRoutePoint(-7.749473, 110.362273),
        SimRoutePoint(-7.749456, 110.362204),
        SimRoutePoint(-7.74942, 110.362142),
        SimRoutePoint(-7.749369, 110.362094),
        SimRoutePoint(-7.749306, 110.362062),
        SimRoutePoint(-7.749262, 110.362051),
        SimRoutePoint(-7.749218, 110.362049),
        SimRoutePoint(-7.749174, 110.362055),
        SimRoutePoint(-7.749131, 110.362069),
        SimRoutePoint(-7.749092, 110.36209),
        SimRoutePoint(-7.749057, 110.362119),
        SimRoutePoint(-7.749028, 110.362153),
        SimRoutePoint(-7.749006, 110.362192),
        SimRoutePoint(-7.748992, 110.362229),
        SimRoutePoint(-7.748983, 110.362307),
        SimRoutePoint(-7.748998, 110.362384),
        SimRoutePoint(-7.749037, 110.362452),
        SimRoutePoint(-7.749066, 110.362481),
        SimRoutePoint(-7.749095, 110.362505),
        SimRoutePoint(-7.749128, 110.36252),
        SimRoutePoint(-7.749156, 110.362532),
        SimRoutePoint(-7.749213, 110.362544),
        SimRoutePoint(-7.749274, 110.36254),
        SimRoutePoint(-7.749332, 110.362521),
        SimRoutePoint(-7.749384, 110.362488),
        SimRoutePoint(-7.74942, 110.362454),
        SimRoutePoint(-7.749447, 110.362408),
        SimRoutePoint(-7.749863, 110.362388),
        SimRoutePoint(-7.750711, 110.362345),
        SimRoutePoint(-7.751366, 110.362312),
        SimRoutePoint(-7.752323, 110.362264),
        SimRoutePoint(-7.75319, 110.36222),
        SimRoutePoint(-7.753303, 110.362215),
        SimRoutePoint(-7.753422, 110.362206),
        SimRoutePoint(-7.753561, 110.362197),
        SimRoutePoint(-7.753721, 110.36219),
        SimRoutePoint(-7.75416, 110.36217),
        SimRoutePoint(-7.755147, 110.362127),
        SimRoutePoint(-7.755437, 110.362117),
        SimRoutePoint(-7.758169, 110.361986),
        SimRoutePoint(-7.758419, 110.361975),
        SimRoutePoint(-7.758435, 110.361974),
        SimRoutePoint(-7.758745, 110.361957),
        SimRoutePoint(-7.759264, 110.361937),
        SimRoutePoint(-7.759418, 110.361927),
        SimRoutePoint(-7.761161, 110.361836),
        SimRoutePoint(-7.76124, 110.361832),
        SimRoutePoint(-7.761255, 110.361831),
        SimRoutePoint(-7.761283, 110.36183),
        SimRoutePoint(-7.761348, 110.361827),
        SimRoutePoint(-7.762627, 110.361767),
        SimRoutePoint(-7.763337, 110.361736),
        SimRoutePoint(-7.763693, 110.36172),
        SimRoutePoint(-7.763809, 110.361717),
        SimRoutePoint(-7.76393, 110.36171),
        SimRoutePoint(-7.764247, 110.3617),
        SimRoutePoint(-7.764438, 110.361692),
        SimRoutePoint(-7.764705, 110.361683),
        SimRoutePoint(-7.764806, 110.361676),
        SimRoutePoint(-7.766018, 110.361625),
        SimRoutePoint(-7.766256, 110.361615),
        SimRoutePoint(-7.766482, 110.361606),
        SimRoutePoint(-7.766572, 110.361602),
        SimRoutePoint(-7.766808, 110.361589),
        SimRoutePoint(-7.767249, 110.36157),
        SimRoutePoint(-7.767924, 110.361543),
        SimRoutePoint(-7.768453, 110.361517),
        SimRoutePoint(-7.768602, 110.361508),
        SimRoutePoint(-7.769355, 110.361461),
        SimRoutePoint(-7.769973, 110.36143),
        SimRoutePoint(-7.770299, 110.361414),
        SimRoutePoint(-7.770367, 110.361368),
        SimRoutePoint(-7.770379, 110.361367),
        SimRoutePoint(-7.7704, 110.361366),
        SimRoutePoint(-7.770484, 110.361361),
        SimRoutePoint(-7.771163, 110.361329),
        SimRoutePoint(-7.771429, 110.361323),
        SimRoutePoint(-7.771511, 110.361348),
        SimRoutePoint(-7.771552, 110.361352),
        SimRoutePoint(-7.772428, 110.361294),
        SimRoutePoint(-7.772779, 110.361281),
        SimRoutePoint(-7.773354, 110.361259),
        SimRoutePoint(-7.774099, 110.361235),
        SimRoutePoint(-7.774551, 110.361213),
        SimRoutePoint(-7.774772, 110.361203),
        SimRoutePoint(-7.774904, 110.361196),
        SimRoutePoint(-7.7754, 110.361179),
        SimRoutePoint(-7.776383, 110.361113),
        SimRoutePoint(-7.776766, 110.361098),
        SimRoutePoint(-7.777246, 110.361073),
        SimRoutePoint(-7.77744, 110.361069),
        SimRoutePoint(-7.7781, 110.361059),
        SimRoutePoint(-7.778132, 110.361057),
        SimRoutePoint(-7.778153, 110.361056),
        SimRoutePoint(-7.778293, 110.361049),
        SimRoutePoint(-7.778508, 110.361039),
        SimRoutePoint(-7.779241, 110.361003),
        SimRoutePoint(-7.779645, 110.360982),
        SimRoutePoint(-7.779909, 110.360971),
        SimRoutePoint(-7.780061, 110.360964),
        SimRoutePoint(-7.780064, 110.360898),
        SimRoutePoint(-7.779909, 110.360904),
        SimRoutePoint(-7.779837, 110.360907),
        SimRoutePoint(-7.779768, 110.36091),
        SimRoutePoint(-7.779688, 110.360914),
        SimRoutePoint(-7.779292, 110.360935),
        SimRoutePoint(-7.778928, 110.360955),
        SimRoutePoint(-7.778631, 110.360958),
        SimRoutePoint(-7.778508, 110.360963),
        SimRoutePoint(-7.778419, 110.360967),
        SimRoutePoint(-7.778294, 110.360972),
        SimRoutePoint(-7.77813, 110.360985),
        SimRoutePoint(-7.777705, 110.360996),
        SimRoutePoint(-7.777449, 110.361003),
        SimRoutePoint(-7.777245, 110.361007),
        SimRoutePoint(-7.776776, 110.361026),
        SimRoutePoint(-7.776766, 110.361098),
        SimRoutePoint(-7.777246, 110.361073),
        SimRoutePoint(-7.77744, 110.361069),
        SimRoutePoint(-7.7781, 110.361059),
        SimRoutePoint(-7.778132, 110.361057),
        SimRoutePoint(-7.778153, 110.361056),
        SimRoutePoint(-7.778293, 110.361049),
        SimRoutePoint(-7.778508, 110.361039),
        SimRoutePoint(-7.779241, 110.361003),
        SimRoutePoint(-7.779645, 110.360982),
        SimRoutePoint(-7.779909, 110.360971),
        SimRoutePoint(-7.780061, 110.360964),
        SimRoutePoint(-7.780733, 110.360939),
        SimRoutePoint(-7.781447, 110.360889),
        SimRoutePoint(-7.782089, 110.36086),
        SimRoutePoint(-7.782538, 110.360845),
        SimRoutePoint(-7.782564, 110.360843),
        SimRoutePoint(-7.782717, 110.360837),
        SimRoutePoint(-7.782765, 110.360836),
        SimRoutePoint(-7.782769, 110.360846),
        SimRoutePoint(-7.782781, 110.360863),
        SimRoutePoint(-7.782797, 110.360875),
        SimRoutePoint(-7.782816, 110.360881),
        SimRoutePoint(-7.782836, 110.360881),
        SimRoutePoint(-7.782856, 110.360875),
        SimRoutePoint(-7.782872, 110.360863),
        SimRoutePoint(-7.782879, 110.360854),
        SimRoutePoint(-7.782885, 110.360844),
        SimRoutePoint(-7.78289, 110.360822),
        SimRoutePoint(-7.782889, 110.3608),
        SimRoutePoint(-7.782886, 110.36079),
        SimRoutePoint(-7.782879, 110.360779),
        SimRoutePoint(-7.782863, 110.360764),
        SimRoutePoint(-7.782843, 110.360754),
        SimRoutePoint(-7.782821, 110.360752),
        SimRoutePoint(-7.782811, 110.360754),
        SimRoutePoint(-7.782799, 110.360758),
        SimRoutePoint(-7.782785, 110.360767),
        SimRoutePoint(-7.782781, 110.360771),
        SimRoutePoint(-7.782769, 110.360787),
        SimRoutePoint(-7.782763, 110.360807),
        SimRoutePoint(-7.782763, 110.360827),
        SimRoutePoint(-7.782765, 110.360836),
        SimRoutePoint(-7.782767, 110.360931),
        SimRoutePoint(-7.782771, 110.361029),
        SimRoutePoint(-7.782798, 110.362327),
        SimRoutePoint(-7.782803, 110.362541),
        SimRoutePoint(-7.78282, 110.363318),
        SimRoutePoint(-7.782828, 110.36367),
        SimRoutePoint(-7.782867, 110.36374),
        SimRoutePoint(-7.782869, 110.364051),
        SimRoutePoint(-7.782882, 110.364977),
        SimRoutePoint(-7.782891, 110.365686),
        SimRoutePoint(-7.782898, 110.366246),
        SimRoutePoint(-7.78286, 110.366317),
        SimRoutePoint(-7.782873, 110.366747),
        SimRoutePoint(-7.782875, 110.366823),
        SimRoutePoint(-7.782875, 110.366852),
        SimRoutePoint(-7.782877, 110.366943)
    )

    private val sudirman_tuguPoints = listOf(
        SimRoutePoint(-7.783009, 110.3792),
        SimRoutePoint(-7.783007, 110.379062),
        SimRoutePoint(-7.783007, 110.379044),
        SimRoutePoint(-7.783005, 110.378669),
        SimRoutePoint(-7.783004, 110.378642),
        SimRoutePoint(-7.783004, 110.378589),
        SimRoutePoint(-7.783004, 110.37856),
        SimRoutePoint(-7.783004, 110.378549),
        SimRoutePoint(-7.783003, 110.378514),
        SimRoutePoint(-7.783003, 110.378397),
        SimRoutePoint(-7.783002, 110.378331),
        SimRoutePoint(-7.783002, 110.378318),
        SimRoutePoint(-7.783, 110.377991),
        SimRoutePoint(-7.782999, 110.377873),
        SimRoutePoint(-7.782997, 110.377583),
        SimRoutePoint(-7.782996, 110.377481),
        SimRoutePoint(-7.782996, 110.377461),
        SimRoutePoint(-7.782995, 110.377247),
        SimRoutePoint(-7.782993, 110.377001),
        SimRoutePoint(-7.782988, 110.376278),
        SimRoutePoint(-7.782987, 110.376126),
        SimRoutePoint(-7.782984, 110.375774),
        SimRoutePoint(-7.782983, 110.375568),
        SimRoutePoint(-7.782981, 110.375344),
        SimRoutePoint(-7.782979, 110.375097),
        SimRoutePoint(-7.782979, 110.375068),
        SimRoutePoint(-7.782979, 110.374993),
        SimRoutePoint(-7.782978, 110.374903),
        SimRoutePoint(-7.782978, 110.374828),
        SimRoutePoint(-7.782978, 110.374806),
        SimRoutePoint(-7.782977, 110.374616),
        SimRoutePoint(-7.782976, 110.374497),
        SimRoutePoint(-7.782973, 110.373783),
        SimRoutePoint(-7.782972, 110.373593),
        SimRoutePoint(-7.782972, 110.373519),
        SimRoutePoint(-7.782971, 110.373342),
        SimRoutePoint(-7.782971, 110.373242),
        SimRoutePoint(-7.78297, 110.373076),
        SimRoutePoint(-7.78297, 110.372999),
        SimRoutePoint(-7.782969, 110.37271),
        SimRoutePoint(-7.782968, 110.372688),
        SimRoutePoint(-7.782991, 110.372329),
        SimRoutePoint(-7.782994, 110.372285),
        SimRoutePoint(-7.782993, 110.372137),
        SimRoutePoint(-7.782993, 110.372068),
        SimRoutePoint(-7.782992, 110.372019),
        SimRoutePoint(-7.78299, 110.371471),
        SimRoutePoint(-7.782989, 110.371308),
        SimRoutePoint(-7.782986, 110.370649),
        SimRoutePoint(-7.782947, 110.370484),
        SimRoutePoint(-7.782944, 110.370251),
        SimRoutePoint(-7.782944, 110.370223),
        SimRoutePoint(-7.782942, 110.370068),
        SimRoutePoint(-7.782941, 110.36992),
        SimRoutePoint(-7.782939, 110.369795),
        SimRoutePoint(-7.782938, 110.36971),
        SimRoutePoint(-7.782937, 110.369593),
        SimRoutePoint(-7.782936, 110.369547),
        SimRoutePoint(-7.782935, 110.369423),
        SimRoutePoint(-7.782934, 110.369392),
        SimRoutePoint(-7.782933, 110.369321),
        SimRoutePoint(-7.782933, 110.369268),
        SimRoutePoint(-7.782932, 110.369179),
        SimRoutePoint(-7.782931, 110.369119),
        SimRoutePoint(-7.78293, 110.36902),
        SimRoutePoint(-7.782929, 110.368975),
        SimRoutePoint(-7.782928, 110.368866),
        SimRoutePoint(-7.782927, 110.368831),
        SimRoutePoint(-7.782927, 110.368763),
        SimRoutePoint(-7.782925, 110.368601),
        SimRoutePoint(-7.782923, 110.36846),
        SimRoutePoint(-7.782956, 110.368332),
        SimRoutePoint(-7.782951, 110.367899),
        SimRoutePoint(-7.782944, 110.367456),
        SimRoutePoint(-7.782943, 110.367369),
        SimRoutePoint(-7.782943, 110.367343),
        SimRoutePoint(-7.782939, 110.367215),
        SimRoutePoint(-7.782891, 110.367213),
        SimRoutePoint(-7.782846, 110.367195),
        SimRoutePoint(-7.782828, 110.367178),
        SimRoutePoint(-7.782811, 110.367162),
        SimRoutePoint(-7.782788, 110.367119),
        SimRoutePoint(-7.782785, 110.367106),
        SimRoutePoint(-7.78278, 110.367079),
        SimRoutePoint(-7.782782, 110.367052),
        SimRoutePoint(-7.782792, 110.367023),
        SimRoutePoint(-7.782817, 110.366982),
        SimRoutePoint(-7.782851, 110.366954),
        SimRoutePoint(-7.782877, 110.366943),
        SimRoutePoint(-7.782894, 110.366938),
        SimRoutePoint(-7.782915, 110.366934),
        SimRoutePoint(-7.782936, 110.366934),
        SimRoutePoint(-7.782954, 110.366937),
        SimRoutePoint(-7.782976, 110.366945),
        SimRoutePoint(-7.782995, 110.366956),
        SimRoutePoint(-7.783013, 110.36697),
        SimRoutePoint(-7.783026, 110.366982),
        SimRoutePoint(-7.783042, 110.367006),
        SimRoutePoint(-7.783053, 110.367028),
        SimRoutePoint(-7.783061, 110.367053),
        SimRoutePoint(-7.783194, 110.367037),
        SimRoutePoint(-7.783252, 110.36703),
        SimRoutePoint(-7.783452, 110.367005),
        SimRoutePoint(-7.783753, 110.366967),
        SimRoutePoint(-7.784009, 110.366935),
        SimRoutePoint(-7.784335, 110.366895),
        SimRoutePoint(-7.784392, 110.366888),
        SimRoutePoint(-7.784628, 110.366858),
        SimRoutePoint(-7.784757, 110.366842),
        SimRoutePoint(-7.784934, 110.36682),
        SimRoutePoint(-7.785488, 110.366751),
        SimRoutePoint(-7.78592, 110.366697),
        SimRoutePoint(-7.786209, 110.366661),
        SimRoutePoint(-7.786493, 110.366626),
        SimRoutePoint(-7.786781, 110.36659),
        SimRoutePoint(-7.787074, 110.366553),
        SimRoutePoint(-7.787343, 110.36652),
        SimRoutePoint(-7.787663, 110.36648),
        SimRoutePoint(-7.787687, 110.366477),
        SimRoutePoint(-7.787944, 110.366445),
        SimRoutePoint(-7.788119, 110.366423),
        SimRoutePoint(-7.788318, 110.366398),
        SimRoutePoint(-7.788468, 110.36638),
        SimRoutePoint(-7.788684, 110.366353),
        SimRoutePoint(-7.788824, 110.366335),
        SimRoutePoint(-7.7889, 110.366326),
        SimRoutePoint(-7.788978, 110.366316),
        SimRoutePoint(-7.789083, 110.366303),
        SimRoutePoint(-7.789411, 110.366262),
        SimRoutePoint(-7.789497, 110.366251),
        SimRoutePoint(-7.78952, 110.366285),
        SimRoutePoint(-7.789541, 110.366317),
        SimRoutePoint(-7.789548, 110.366329)
    )

    private val ringroad_utaraPoints = listOf(
        SimRoutePoint(-7.7493, 110.368704),
        SimRoutePoint(-7.749334, 110.368681),
        SimRoutePoint(-7.749404, 110.368648),
        SimRoutePoint(-7.749645, 110.368561),
        SimRoutePoint(-7.749686, 110.368569),
        SimRoutePoint(-7.749778, 110.368561),
        SimRoutePoint(-7.749788, 110.368557),
        SimRoutePoint(-7.750019, 110.368462),
        SimRoutePoint(-7.75032, 110.368337),
        SimRoutePoint(-7.750454, 110.368281),
        SimRoutePoint(-7.750583, 110.368228),
        SimRoutePoint(-7.750632, 110.368674),
        SimRoutePoint(-7.750662, 110.368949),
        SimRoutePoint(-7.750719, 110.3693),
        SimRoutePoint(-7.750845, 110.370047),
        SimRoutePoint(-7.750881, 110.370136),
        SimRoutePoint(-7.750899, 110.370177),
        SimRoutePoint(-7.750926, 110.370206),
        SimRoutePoint(-7.750945, 110.370218),
        SimRoutePoint(-7.750979, 110.370393),
        SimRoutePoint(-7.751096, 110.370905),
        SimRoutePoint(-7.751121, 110.371014),
        SimRoutePoint(-7.751167, 110.371229),
        SimRoutePoint(-7.751229, 110.371514),
        SimRoutePoint(-7.751348, 110.372061),
        SimRoutePoint(-7.75133, 110.372145),
        SimRoutePoint(-7.751324, 110.372236),
        SimRoutePoint(-7.75141, 110.372783),
        SimRoutePoint(-7.751563, 110.373573),
        SimRoutePoint(-7.751606, 110.373789),
        SimRoutePoint(-7.751661, 110.37407),
        SimRoutePoint(-7.751704, 110.374294),
        SimRoutePoint(-7.751741, 110.374482),
        SimRoutePoint(-7.751781, 110.374684),
        SimRoutePoint(-7.751826, 110.374913),
        SimRoutePoint(-7.751925, 110.375419),
        SimRoutePoint(-7.751956, 110.375577),
        SimRoutePoint(-7.75197, 110.37579),
        SimRoutePoint(-7.751974, 110.376017),
        SimRoutePoint(-7.751916, 110.376558),
        SimRoutePoint(-7.751856, 110.377011),
        SimRoutePoint(-7.751837, 110.377172),
        SimRoutePoint(-7.751802, 110.377508),
        SimRoutePoint(-7.751801, 110.377517),
        SimRoutePoint(-7.751792, 110.377665),
        SimRoutePoint(-7.751803, 110.377769),
        SimRoutePoint(-7.751842, 110.37796),
        SimRoutePoint(-7.752029, 110.378652),
        SimRoutePoint(-7.75212, 110.378969),
        SimRoutePoint(-7.752266, 110.379381),
        SimRoutePoint(-7.752362, 110.37962),
        SimRoutePoint(-7.752519, 110.380005),
        SimRoutePoint(-7.75266, 110.380301),
        SimRoutePoint(-7.752794, 110.380552),
        SimRoutePoint(-7.752847, 110.380641),
        SimRoutePoint(-7.753218, 110.381366),
        SimRoutePoint(-7.753243, 110.381412),
        SimRoutePoint(-7.753346, 110.381601),
        SimRoutePoint(-7.753422, 110.38174),
        SimRoutePoint(-7.753497, 110.381877),
        SimRoutePoint(-7.753809, 110.382316),
        SimRoutePoint(-7.754042, 110.382595),
        SimRoutePoint(-7.754318, 110.382915),
        SimRoutePoint(-7.754585, 110.383214),
        SimRoutePoint(-7.754663, 110.383291),
        SimRoutePoint(-7.754765, 110.383387),
        SimRoutePoint(-7.754816, 110.383439),
        SimRoutePoint(-7.754897, 110.383511),
        SimRoutePoint(-7.754933, 110.383543),
        SimRoutePoint(-7.75513, 110.383737),
        SimRoutePoint(-7.755509, 110.384113),
        SimRoutePoint(-7.755877, 110.384528),
        SimRoutePoint(-7.755893, 110.384544),
        SimRoutePoint(-7.755902, 110.384552),
        SimRoutePoint(-7.75598, 110.384631),
        SimRoutePoint(-7.757057, 110.385723),
        SimRoutePoint(-7.75738, 110.386044),
        SimRoutePoint(-7.757519, 110.386175),
        SimRoutePoint(-7.757572, 110.386231),
        SimRoutePoint(-7.758066, 110.386749),
        SimRoutePoint(-7.758318, 110.38698),
        SimRoutePoint(-7.75862, 110.387271),
        SimRoutePoint(-7.758857, 110.387504),
        SimRoutePoint(-7.759021, 110.387668),
        SimRoutePoint(-7.759174, 110.387852),
        SimRoutePoint(-7.759289, 110.388017),
        SimRoutePoint(-7.75942, 110.388265),
        SimRoutePoint(-7.759488, 110.388431),
        SimRoutePoint(-7.759502, 110.388465),
        SimRoutePoint(-7.75955, 110.388605),
        SimRoutePoint(-7.759598, 110.388814),
        SimRoutePoint(-7.759633, 110.388992),
        SimRoutePoint(-7.759668, 110.389222),
        SimRoutePoint(-7.759699, 110.38947),
        SimRoutePoint(-7.759713, 110.389694),
        SimRoutePoint(-7.759715, 110.390015),
        SimRoutePoint(-7.759691, 110.390212),
        SimRoutePoint(-7.759648, 110.390401),
        SimRoutePoint(-7.759523, 110.390903),
        SimRoutePoint(-7.759428, 110.391291),
        SimRoutePoint(-7.759202, 110.392215),
        SimRoutePoint(-7.759133, 110.392497),
        SimRoutePoint(-7.759037, 110.392837),
        SimRoutePoint(-7.758811, 110.39371),
        SimRoutePoint(-7.75875, 110.39395),
        SimRoutePoint(-7.758681, 110.394219),
        SimRoutePoint(-7.758624, 110.394471),
        SimRoutePoint(-7.758619, 110.394612),
        SimRoutePoint(-7.758593, 110.394724),
        SimRoutePoint(-7.758497, 110.395099),
        SimRoutePoint(-7.758359, 110.395472),
        SimRoutePoint(-7.758339, 110.395515),
        SimRoutePoint(-7.758316, 110.395554),
        SimRoutePoint(-7.758286, 110.395591),
        SimRoutePoint(-7.758261, 110.395621),
        SimRoutePoint(-7.758234, 110.395649),
        SimRoutePoint(-7.758207, 110.395676),
        SimRoutePoint(-7.758109, 110.395748),
        SimRoutePoint(-7.757902, 110.395792),
        SimRoutePoint(-7.757882, 110.395719),
        SimRoutePoint(-7.757778, 110.395421),
        SimRoutePoint(-7.757776, 110.395389),
        SimRoutePoint(-7.757797, 110.39526),
        SimRoutePoint(-7.757738, 110.394975),
        SimRoutePoint(-7.757671, 110.394844),
        SimRoutePoint(-7.75764, 110.394808),
        SimRoutePoint(-7.757658, 110.394734),
        SimRoutePoint(-7.757668, 110.394667)
    )

    val presets: List<SimMapRoutePreset> = listOf(
        SimMapRoutePreset(
            id = "malioboro",
            title = "Jl. Malioboro",
            subtitle = "Malioboro → Titik Nol → Sultan Agung",
            distanceKm = 2.3f,
            defaultSpeedKmh = 35,
            points = malioboroPoints
        ),
        SimMapRoutePreset(
            id = "magelang",
            title = "Jl. Magelang",
            subtitle = "Jombor → Pingit → Tugu Jogja",
            distanceKm = 5.7f,
            defaultSpeedKmh = 50,
            points = magelangPoints
        ),
        SimMapRoutePreset(
            id = "sudirman_tugu",
            title = "Jl. Sudirman",
            subtitle = "Galeria → Tugu → Margo Utomo",
            distanceKm = 2.1f,
            defaultSpeedKmh = 40,
            points = sudirman_tuguPoints
        ),
        SimMapRoutePreset(
            id = "ringroad_utara",
            title = "Ring Road Utara",
            subtitle = "Jombor → Gejayan → Condongcatur",
            distanceKm = 3.7f,
            defaultSpeedKmh = 65,
            points = ringroad_utaraPoints
        )
    )

    private data class CompiledRoute(
        val preset: SimMapRoutePreset,
        val cumDistM: FloatArray,
        val segBearingsDeg: FloatArray,
        val totalMeters: Float
    )

    private fun compilePreset(preset: SimMapRoutePreset): CompiledRoute {
        val n = preset.points.size
        val cum = FloatArray(n)
        val bearings = FloatArray((n - 1).coerceAtLeast(1))
        var acc = 0f
        for (i in 0 until n - 1) {
            val a = preset.points[i]
            val b = preset.points[i + 1]
            val segM = distanceMeters(a.lat, a.lng, b.lat, b.lng)
            acc += segM
            cum[i + 1] = acc
            bearings[i] = if (segM > 0.3f) bearingDegrees(a.lat, a.lng, b.lat, b.lng) else if (i > 0) bearings[i - 1] else 0f
        }
        return CompiledRoute(preset, cum, bearings, acc.coerceAtLeast(1f))
    }

    const val CUSTOM_ROUTE_ID = "live_nav_custom"

    private val compiledById: Map<String, CompiledRoute> = presets.associate { it.id to compilePreset(it) }

    @Volatile
    private var customCompiledRoute: CompiledRoute? = null

    private fun findCompiled(id: String?): CompiledRoute? =
        if (id == CUSTOM_ROUTE_ID) customCompiledRoute else compiledById[id]

    private val _state = MutableStateFlow(SimMapDriveState())
    val state: StateFlow<SimMapDriveState> = _state.asStateFlow()

    fun selectPreset(presetId: String, autoPlay: Boolean = false) {
        val route = compiledById[presetId] ?: return
        customCompiledRoute = null
        val first = route.preset.points.first()
        val initialBearing = route.segBearingsDeg.firstOrNull() ?: 0f
        _state.value = SimMapDriveState(
            activePresetId = route.preset.id,
            activeTitle = route.preset.title,
            isPlaying = autoPlay,
            arrivedAtDestination = false,
            progressFraction = 0f,
            traveledMeters = 0f,
            totalMeters = route.totalMeters,
            lat = first.lat,
            lng = first.lng,
            bearingDeg = initialBearing
        )
    }

    fun startCustomRoute(
        title: String,
        points: List<SimRoutePoint>,
        defaultSpeedKmh: Int = 45,
        autoPlay: Boolean = true
    ) {
        if (points.size < 2) return
        val preset = SimMapRoutePreset(
            id = CUSTOM_ROUTE_ID,
            title = title,
            subtitle = title,
            distanceKm = 0f,
            defaultSpeedKmh = defaultSpeedKmh,
            points = points
        )
        val compiled = compilePreset(preset)
        customCompiledRoute = compiled
        val first = points.first()
        val initialBearing = compiled.segBearingsDeg.firstOrNull() ?: 0f
        _state.value = SimMapDriveState(
            activePresetId = CUSTOM_ROUTE_ID,
            activeTitle = title,
            isPlaying = autoPlay,
            arrivedAtDestination = false,
            progressFraction = 0f,
            traveledMeters = 0f,
            totalMeters = compiled.totalMeters,
            lat = first.lat,
            lng = first.lng,
            bearingDeg = initialBearing
        )
    }

    fun setPlaying(playing: Boolean) {
        val cur = _state.value
        val id = cur.activePresetId ?: return
        val route = findCompiled(id) ?: return
        if (playing && cur.arrivedAtDestination) {
            if (id == CUSTOM_ROUTE_ID) {
                startCustomRoute(route.preset.title, route.preset.points, route.preset.defaultSpeedKmh, autoPlay = true)
            } else {
                selectPreset(id, autoPlay = true)
            }
            return
        }
        _state.value = cur.copy(
            isPlaying = playing,
            arrivedAtDestination = if (playing) false else cur.arrivedAtDestination,
            totalMeters = route.totalMeters
        )
    }

    fun resetToStart() {
        val id = _state.value.activePresetId ?: return
        val route = findCompiled(id) ?: return
        if (id == CUSTOM_ROUTE_ID) {
            startCustomRoute(route.preset.title, route.preset.points, route.preset.defaultSpeedKmh, autoPlay = false)
        } else {
            selectPreset(id, autoPlay = false)
        }
    }

    fun clear() {
        customCompiledRoute = null
        _state.value = SimMapDriveState()
    }

    fun clearCustomIfActive() {
        if (_state.value.activePresetId == CUSTOM_ROUTE_ID) {
            customCompiledRoute = null
            _state.value = SimMapDriveState()
        }
    }

    fun advance(dtSec: Float, speedKmh: Int) {
        val cur = _state.value
        if (!cur.isPlaying || cur.activePresetId == null || dtSec <= 0f || speedKmh <= 0) return
        val route = findCompiled(cur.activePresetId) ?: return
        val stepM = (speedKmh / 3.6f) * dtSec
        val nextDist = (cur.traveledMeters + stepM).coerceIn(0f, route.totalMeters)
        val arrived = nextDist >= route.totalMeters - 0.5f

        val pos = sampleAtDistance(route, nextDist)
        val blendedBearing = blendBearing(cur.bearingDeg, pos.third, (dtSec * 4.5f).coerceIn(0.12f, 0.85f))
        val frac = (nextDist / route.totalMeters).coerceIn(0f, 1f)

        _state.value = cur.copy(
            isPlaying = !arrived,
            arrivedAtDestination = arrived,
            progressFraction = if (arrived) 1f else frac,
            traveledMeters = if (arrived) route.totalMeters else nextDist,
            totalMeters = route.totalMeters,
            lat = pos.first,
            lng = pos.second,
            bearingDeg = blendedBearing
        )
    }

    private fun sampleAtDistance(route: CompiledRoute, distM: Float): Triple<Double, Double, Float> {
        val pts = route.preset.points
        if (pts.size < 2) {
            val p = pts.firstOrNull() ?: SimRoutePoint(-7.7928, 110.3658)
            return Triple(p.lat, p.lng, 0f)
        }
        val d = distM.coerceIn(0f, route.totalMeters)
        val cum = route.cumDistM
        var segIdx = 0
        for (i in 0 until pts.size - 1) {
            if (d <= cum[i + 1] || i == pts.size - 2) {
                segIdx = i
                break
            }
        }
        val segStart = cum[segIdx]
        val segLen = (cum[segIdx + 1] - segStart).coerceAtLeast(0.001f)
        val t = ((d - segStart) / segLen).coerceIn(0f, 1f).toDouble()
        val a = pts[segIdx]
        val b = pts[segIdx + 1]
        val lat = a.lat + (b.lat - a.lat) * t
        val lng = a.lng + (b.lng - a.lng) * t
        return Triple(lat, lng, route.segBearingsDeg[segIdx])
    }

    private fun blendBearing(currentDeg: Float, targetDeg: Float, alpha: Float): Float {
        val delta = ((targetDeg - currentDeg + 540f) % 360f) - 180f
        return (((currentDeg + delta * alpha) % 360f) + 360f) % 360f
    }

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val r = 6_371_000.0
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLng = (lng2 - lng1) * PI / 180.0
        val phi1 = lat1 * PI / 180.0
        val phi2 = lat2 * PI / 180.0
        val sinLat = sin(dLat / 2.0)
        val sinLng = sin(dLng / 2.0)
        val h = sinLat * sinLat + cos(phi1) * cos(phi2) * sinLng * sinLng
        return (2.0 * r * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))).toFloat()
    }

    private fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val phi1 = lat1 * PI / 180.0
        val phi2 = lat2 * PI / 180.0
        val dLng = (lng2 - lng1) * PI / 180.0
        val y = sin(dLng) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLng)
        val deg = atan2(y, x) * 180.0 / PI
        return (((deg.toFloat()) % 360f) + 360f) % 360f
    }
}
