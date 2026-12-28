package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WeatherType(val label: String, val gripFactor: Float, val fogDensity: Float, val cloudCoverage: Float) {
    SUNNY("Sunny", 1.0f, 0.0022f, 0.38f),
    FOG("Foggy", 0.90f, 0.0115f, 0.72f),
    RAIN("Rain", 0.78f, 0.0068f, 0.88f),
    SNOW("Snow", 0.68f, 0.0085f, 0.82f);

    companion object {
        fun safeParse(raw: String?): WeatherType = entries.firstOrNull { it.name == raw } ?: SUNNY
    }
}

enum class TimeOfDay(
    val label: String,
    val sunElevationDeg: Float,
    val sunAzimuthDeg: Float,
    val headlightsOn: Boolean
) {
    DAWN("Dawn", 12f, 65f, true),
    NOON("Noon", 64f, 150f, false),
    SUNSET("Sunset", 10f, 255f, true),
    DUSK("Dusk", 2f, 275f, true),
    NIGHT("Night", -18f, 210f, true);

    companion object {
        fun safeParse(raw: String?): TimeOfDay = entries.firstOrNull { it.name == raw } ?: SUNSET
    }
}

enum class GameMode(val label: String, val shortLabel: String, val description: String) {
    QUICK_RACE("Quick Race", "RACE", "Custom laps, weather & AI grid"),
    CAREER("Career Mode", "CAREER", "Championship seasons & star goals"),
    AI_DUEL("AI Duel", "DUEL", "1v1 rival showdown for bonus credits"),
    TIME_TRIAL("Time Trial", "TRIAL", "Pure lap speed against the clock"),
    DRIFT_RUSH("Drift Rush", "DRIFT", "Chain extreme drifts before time ends"),
    ELIMINATION("Elimination", "ELIM", "Last car knocked out every 25 seconds"),
    TOURNAMENT("Tournament", "TOURNEY", "Ranked seasonal championship"),
    LIMITED_EVENT("Limited Event", "EVENT", "Rotating extreme weather challenge"),
    MULTIPLAYER("Multiplayer", "ONLINE", "Live head-to-head online rooms");

    companion object {
        fun safeParse(raw: String?): GameMode = entries.firstOrNull { it.name == raw } ?: QUICK_RACE
    }
}

enum class ControlMode(val label: String) {
    TOUCH("Touch"),
    TILT("Tilt"),
    HYBRID("Hybrid");

    companion object {
        fun safeParse(raw: String?): ControlMode = entries.firstOrNull { it.name == raw } ?: TOUCH
    }
}

enum class AiDifficulty(val label: String, val skillFactor: Float) {
    ROOKIE("Rookie", 0.78f),
    PRO("Pro", 0.93f),
    APEX("Apex", 1.07f)
}

enum class CameraMode(val label: String) {
    CHASE("Chase"),
    FAR_CHASE("Wide"),
    HOOD("Hood"),
    COCKPIT("Cockpit")
}

data class CarUpgrades(
    val engine: Int = 1,
    val turbo: Int = 1,
    val tires: Int = 1,
    val aero: Int = 1,
    val nitro: Int = 1
) {
    fun encode(): String = "$engine,$turbo,$tires,$aero,$nitro"

    fun totalLevel(): Int = engine + turbo + tires + aero + nitro

    fun costFor(stat: UpgradeStat): Int {
        val current = levelOf(stat)
        if (current >= 5) return 0
        return 1200 * current * current
    }

    fun levelOf(stat: UpgradeStat): Int = when (stat) {
        UpgradeStat.ENGINE -> engine
        UpgradeStat.TURBO -> turbo
        UpgradeStat.TIRES -> tires
        UpgradeStat.AERO -> aero
        UpgradeStat.NITRO -> nitro
    }

    fun upgraded(stat: UpgradeStat): CarUpgrades = when (stat) {
        UpgradeStat.ENGINE -> copy(engine = (engine + 1).coerceAtMost(5))
        UpgradeStat.TURBO -> copy(turbo = (turbo + 1).coerceAtMost(5))
        UpgradeStat.TIRES -> copy(tires = (tires + 1).coerceAtMost(5))
        UpgradeStat.AERO -> copy(aero = (aero + 1).coerceAtMost(5))
        UpgradeStat.NITRO -> copy(nitro = (nitro + 1).coerceAtMost(5))
    }

    companion object {
        fun decode(encoded: String?): CarUpgrades {
            if (encoded.isNullOrBlank()) return CarUpgrades()
            val parts = encoded.split(",").mapNotNull { it.trim().toIntOrNull()?.coerceIn(1, 5) }
            return CarUpgrades(
                engine = parts.getOrElse(0) { 1 },
                turbo = parts.getOrElse(1) { 1 },
                tires = parts.getOrElse(2) { 1 },
                aero = parts.getOrElse(3) { 1 },
                nitro = parts.getOrElse(4) { 1 }
            )
        }
    }
}

enum class UpgradeStat(val label: String, val boostHint: String) {
    ENGINE("Engine", "Top Speed"),
    TURBO("Turbo", "Acceleration"),
    TIRES("Tires", "Grip & Drift"),
    AERO("Aero", "Cornering"),
    NITRO("Nitro", "Boost Power")
}

data class CarSpec(
    val id: String,
    val name: String,
    val tier: String,
    val price: Int,
    val baseTopSpeedKmh: Float,
    val baseAccel: Float,
    val baseHandling: Float,
    val baseNitro: Float,
    val defaultPaintHex: String,
    val defaultAccentHex: String,
    val widthScale: Float = 1.0f,
    val lengthScale: Float = 1.0f,
    val heightScale: Float = 1.0f,
    val wingHeight: Float = 0.38f,
    val style: CarBodyStyle = CarBodyStyle.COUPE
) {
    fun effectiveTopSpeedKmh(u: CarUpgrades): Float = baseTopSpeedKmh + (u.engine - 1) * 14f + (u.aero - 1) * 4f
    fun effectiveAccel(u: CarUpgrades): Float = baseAccel + (u.turbo - 1) * 0.08f + (u.engine - 1) * 0.03f
    fun effectiveHandling(u: CarUpgrades): Float = baseHandling + (u.tires - 1) * 0.07f + (u.aero - 1) * 0.05f
    fun effectiveNitro(u: CarUpgrades): Float = baseNitro + (u.nitro - 1) * 0.11f
}

enum class CarBodyStyle {
    COUPE, MUSCLE, HYPER, JDM, ELECTRIC, RALLY, PROTOTYPE
}

data class TrackSpec(
    val id: String,
    val name: String,
    val region: String,
    val lengthLabel: String,
    val difficulty: String,
    val defaultWeather: WeatherType,
    val defaultTimeOfDay: TimeOfDay,
    val erosionStrength: Float,
    val ridgeHeight: Float,
    val roadWidth: Float,
    val curvatureScale: Float,
    val biome: TrackBiome,
    val seed: Int
)

enum class TrackBiome {
    RED_CANYON, ALPINE_SNOW, NEON_HARBOR, COASTAL_CLIFF, VOLCANIC_RIDGE, EMERALD_VALLEY
}

data class CareerEvent(
    val id: String,
    val seasonIndex: Int,
    val seasonTitle: String,
    val title: String,
    val trackId: String,
    val mode: GameMode,
    val weather: WeatherType,
    val timeOfDay: TimeOfDay,
    val laps: Int,
    val difficulty: AiDifficulty,
    val requiredStars: Int,
    val creditReward: Int,
    val xpReward: Int
)

data class TournamentDef(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackId: String,
    val weather: WeatherType,
    val timeOfDay: TimeOfDay,
    val laps: Int,
    val endsInHours: Int,
    val prizeCredits: Int,
    val seasonPointsPrize: Int
)

data class SeasonalRewardTier(
    val id: String,
    val title: String,
    val requiredPoints: Int,
    val creditReward: Int,
    val badgeLabel: String
)

data class RaceConfig(
    val mode: GameMode = GameMode.QUICK_RACE,
    val trackId: String = "red_mesa",
    val weather: WeatherType = WeatherType.SUNNY,
    val timeOfDay: TimeOfDay = TimeOfDay.SUNSET,
    val laps: Int = 2,
    val aiDifficulty: AiDifficulty = AiDifficulty.PRO,
    val aiCount: Int = 5,
    val careerEventId: String? = null,
    val tournamentId: String? = null,
    val multiplayerRoomId: String? = null
)

data class RaceResult(
    val config: RaceConfig,
    val placement: Int,
    val totalRacers: Int,
    val totalTimeMs: Long,
    val bestLapMs: Long,
    val maxSpeedKmh: Int,
    val driftScore: Int,
    val score: Int,
    val creditsEarned: Int,
    val xpEarned: Int,
    val seasonPointsEarned: Int,
    val starsEarned: Int,
    val eliminated: Boolean = false
)

// --- FIRESTORE DATA MODELS (strict defaults, @Keep, @IgnoreExtraProperties, @DocumentId) ---

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "ApexDriver",
    val credits: Long = 15000L,
    val xp: Long = 0L,
    val seasonPoints: Long = 0L,
    val wins: Long = 0L,
    val racesCompleted: Long = 0L,
    val bestDriftScore: Long = 0L,
    val selectedCarId: String = "apex_gtr",
    val ownedCarIds: List<String> = listOf("apex_gtr", "kuro_shiden"),
    val equippedPaintHex: String = "#00E5FF",
    val equippedAccentHex: String = "#FF9F0A",
    val controlMode: String = "TOUCH",
    val carUpgrades: Map<String, String> = mapOf("apex_gtr" to "1,1,1,1,1"),
    val careerStars: Map<String, Long> = emptyMap(),
    val claimedRewards: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val level: Int get() = 1 + (xp / 1000L).toInt()
    val xpInLevel: Float get() = ((xp % 1000L) / 1000f).coerceIn(0f, 1f)
    val totalStars: Int get() = careerStars.values.sumOf { it.toInt() }
    fun upgradesFor(carId: String): CarUpgrades = CarUpgrades.decode(carUpgrades[carId])
}

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val driverName: String = "",
    val carId: String = "apex_gtr",
    val trackId: String = "red_mesa",
    val mode: String = "QUICK_RACE",
    val seasonId: String = CURRENT_SEASON_ID,
    val visibility: String = "PUBLIC",
    val bestTimeMs: Long = 0L,
    val score: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TournamentEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tournamentId: String = "",
    val driverName: String = "",
    val carId: String = "apex_gtr",
    val visibility: String = "PUBLIC",
    val score: Long = 0L,
    val bestTimeMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val roomName: String = "",
    val roomCode: String = "",
    val trackId: String = "red_mesa",
    val weather: String = "SUNNY",
    val timeOfDay: String = "SUNSET",
    val laps: Long = 2L,
    val status: String = "WAITING",
    val visibility: String = "PUBLIC",
    val memberUids: List<String> = emptyList(),
    val maxPlayers: Long = 6L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRacer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val driverName: String = "",
    val carId: String = "apex_gtr",
    val paintHex: String = "#00E5FF",
    val visibility: String = "PUBLIC",
    val trackProgress: Double = 0.0,
    val lateralOffset: Double = 0.0,
    val lap: Long = 1L,
    val speedKmh: Long = 0L,
    val finished: Boolean = false,
    val finishTimeMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

const val CURRENT_SEASON_ID = "S1_2026"
const val CURRENT_SEASON_LABEL = "SEASON 1 · ERODED HORIZONS"
