package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CURRENT_SEASON_ID
import com.example.model.CarUpgrades
import com.example.model.ControlMode
import com.example.model.GameCatalog
import com.example.model.LeaderboardEntry
import com.example.model.MultiplayerRacer
import com.example.model.MultiplayerRoom
import com.example.model.PlayerProfile
import com.example.model.RaceResult
import com.example.model.TimeOfDay
import com.example.model.TournamentEntry
import com.example.model.WeatherType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class ApexRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- PLAYER PROFILE ---

    fun observePlayerProfile(userId: String): Flow<PlayerProfile?> = flow {
        val docRef = db.collection("players").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        PlayerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensurePlayerProfile(displayNameFallback: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "players/$uid"
        return try {
            val docRef = db.collection("players").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayNameFallback
                    .replace(Regex("[^a-zA-Z0-9_ ]"), "")
                    .trim()
                    .take(20)
                    .ifBlank { "Driver_${uid.take(4)}" }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "credits" to 20000L,
                    "xp" to 0L,
                    "seasonPoints" to 0L,
                    "wins" to 0L,
                    "racesCompleted" to 0L,
                    "bestDriftScore" to 0L,
                    "selectedCarId" to "apex_gtr",
                    "ownedCarIds" to listOf("apex_gtr", "kuro_shiden"),
                    "equippedPaintHex" to "#00E5FF",
                    "equippedAccentHex" to "#FF9F0A",
                    "controlMode" to ControlMode.TOUCH.name,
                    "carUpgrades" to mapOf("apex_gtr" to "1,1,1,1,1", "kuro_shiden" to "1,1,1,1,1"),
                    "careerStars" to emptyMap<String, Long>(),
                    "claimedRewards" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun selectCar(carId: String, paintHex: String, accentHex: String): Result<Unit> =
        updatePlayerFields(
            mapOf(
                "selectedCarId" to carId,
                "equippedPaintHex" to paintHex,
                "equippedAccentHex" to accentHex
            )
        )

    suspend fun updateCustomization(paintHex: String, accentHex: String): Result<Unit> =
        updatePlayerFields(
            mapOf(
                "equippedPaintHex" to paintHex,
                "equippedAccentHex" to accentHex
            )
        )

    suspend fun updateControlMode(mode: ControlMode): Result<Unit> =
        updatePlayerFields(mapOf("controlMode" to mode.name))

    suspend fun updateDriverName(newName: String): Result<Unit> {
        val clean = newName.trim().take(24)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Name cannot be empty"))
        return updatePlayerFields(mapOf("displayName" to clean))
    }

    suspend fun purchaseCar(profile: PlayerProfile, carId: String): Result<Unit> {
        val spec = GameCatalog.carById(carId)
        if (profile.ownedCarIds.contains(carId)) return Result.success(Unit)
        if (profile.credits < spec.price) {
            return Result.failure(IllegalStateException("Not enough credits"))
        }
        val newOwned = (profile.ownedCarIds + carId).distinct().take(16)
        val newUpgrades = profile.carUpgrades.toMutableMap().apply {
            putIfAbsent(carId, "1,1,1,1,1")
        }
        return updatePlayerFields(
            mapOf(
                "credits" to (profile.credits - spec.price),
                "ownedCarIds" to newOwned,
                "selectedCarId" to carId,
                "equippedPaintHex" to spec.defaultPaintHex,
                "equippedAccentHex" to spec.defaultAccentHex,
                "carUpgrades" to newUpgrades
            )
        )
    }

    suspend fun upgradeCarStat(
        profile: PlayerProfile,
        carId: String,
        newUpgrades: CarUpgrades,
        cost: Int
    ): Result<Unit> {
        if (profile.credits < cost) {
            return Result.failure(IllegalStateException("Not enough credits"))
        }
        val upgradesMap = profile.carUpgrades.toMutableMap().apply {
            put(carId, newUpgrades.encode())
        }
        return updatePlayerFields(
            mapOf(
                "credits" to (profile.credits - cost),
                "carUpgrades" to upgradesMap
            )
        )
    }

    suspend fun claimSeasonalReward(profile: PlayerProfile, rewardId: String, credits: Int): Result<Unit> {
        if (profile.claimedRewards.contains(rewardId)) return Result.success(Unit)
        val updated = (profile.claimedRewards + rewardId).distinct().take(40)
        return updatePlayerFields(
            mapOf(
                "credits" to (profile.credits + credits),
                "claimedRewards" to updated
            )
        )
    }

    suspend fun recordRaceResult(profile: PlayerProfile, result: RaceResult): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val updatedStars = profile.careerStars.toMutableMap()
        result.config.careerEventId?.let { eventId ->
            val prev = updatedStars[eventId] ?: 0L
            if (result.starsEarned > prev) {
                updatedStars[eventId] = result.starsEarned.toLong()
            }
        }
        val wonIncrement = if (result.placement == 1 && !result.eliminated) 1L else 0L
        val profileResult = updatePlayerFields(
            mapOf(
                "credits" to (profile.credits + result.creditsEarned),
                "xp" to (profile.xp + result.xpEarned),
                "seasonPoints" to (profile.seasonPoints + result.seasonPointsEarned),
                "wins" to (profile.wins + wonIncrement),
                "racesCompleted" to (profile.racesCompleted + 1L),
                "bestDriftScore" to maxOf(profile.bestDriftScore, result.driftScore.toLong()),
                "careerStars" to updatedStars
            )
        )

        // Post to Global Leaderboard (sanitize document ID strictly)
        val safeTrack = result.config.trackId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        val entryId = "${uid}_${safeTrack}_${result.config.mode.name}".take(120)
        try {
            val lbRef = db.collection("leaderboard").document(entryId)
            val existing = lbRef.get().await()
            if (!existing.exists()) {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "driverName" to profile.displayName.take(32).ifBlank { "Driver" },
                        "carId" to profile.selectedCarId,
                        "trackId" to result.config.trackId,
                        "mode" to result.config.mode.name,
                        "seasonId" to CURRENT_SEASON_ID,
                        "visibility" to "PUBLIC",
                        "bestTimeMs" to result.totalTimeMs.coerceIn(0L, 3600000L),
                        "score" to result.score.toLong().coerceIn(0L, 10000000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val prevScore = existing.getLong("score") ?: 0L
                val prevTime = existing.getLong("bestTimeMs") ?: Long.MAX_VALUE
                if (result.score > prevScore || result.totalTimeMs < prevTime) {
                    lbRef.update(
                        mapOf(
                            "driverName" to profile.displayName.take(32).ifBlank { "Driver" },
                            "carId" to profile.selectedCarId,
                            "bestTimeMs" to minOf(prevTime, result.totalTimeMs).coerceIn(0L, 3600000L),
                            "score" to maxOf(prevScore, result.score.toLong()).coerceIn(0L, 10000000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "leaderboard/$entryId")
        }

        // Post to Tournament standing if applicable
        result.config.tournamentId?.let { tourId ->
            try {
                val tRef = db.collection("tournaments").document(tourId)
                    .collection("entries").document(uid)
                val existing = tRef.get().await()
                if (!existing.exists()) {
                    tRef.set(
                        mapOf(
                            "userId" to uid,
                            "tournamentId" to tourId,
                            "driverName" to profile.displayName.take(32).ifBlank { "Driver" },
                            "carId" to profile.selectedCarId,
                            "visibility" to "PUBLIC",
                            "score" to result.score.toLong().coerceIn(0L, 10000000L),
                            "bestTimeMs" to result.totalTimeMs.coerceIn(0L, 3600000L),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val prevScore = existing.getLong("score") ?: 0L
                    val prevTime = existing.getLong("bestTimeMs") ?: Long.MAX_VALUE
                    if (result.score > prevScore || result.totalTimeMs < prevTime) {
                        tRef.update(
                            mapOf(
                                "driverName" to profile.displayName.take(32).ifBlank { "Driver" },
                                "carId" to profile.selectedCarId,
                                "score" to maxOf(prevScore, result.score.toLong()).coerceIn(0L, 10000000L),
                                "bestTimeMs" to minOf(prevTime, result.totalTimeMs).coerceIn(0L, 3600000L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "tournaments/$tourId/entries/$uid")
            }
        }

        return profileResult
    }

    private suspend fun updatePlayerFields(fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "players/$uid"
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("players").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- GLOBAL LEADERBOARD ---

    fun observeLeaderboard(seasonId: String = CURRENT_SEASON_ID): Flow<List<LeaderboardEntry>> = flow {
        val query = db.collection("leaderboard")
            .whereEqualTo("visibility", "PUBLIC")
            .whereEqualTo("seasonId", seasonId)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.score }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "leaderboard")
                    }
                    throw error
                }
        )
    }

    // --- TOURNAMENTS ---

    fun observeTournamentEntries(tournamentId: String): Flow<List<TournamentEntry>> = flow {
        val path = "tournaments/$tournamentId/entries"
        val query = db.collection("tournaments").document(tournamentId)
            .collection("entries")
            .whereEqualTo("visibility", "PUBLIC")
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(
                        TournamentEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.score }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- ONLINE MULTIPLAYER ROOMS ---

    fun observeMultiplayerRooms(): Flow<List<MultiplayerRoom>> = flow {
        val query = db.collection("multiplayer_rooms")
            .whereEqualTo("visibility", "PUBLIC")
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(
                        MultiplayerRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.status != "FINISHED" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "multiplayer_rooms")
                    }
                    throw error
                }
        )
    }

    fun observeRoomRacers(roomId: String): Flow<List<MultiplayerRacer>> = flow {
        val path = "multiplayer_rooms/$roomId/racers"
        val query = db.collection("multiplayer_rooms").document(roomId)
            .collection("racers")
            .whereEqualTo("visibility", "PUBLIC")
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(
                        MultiplayerRacer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.trackProgress }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createMultiplayerRoom(
        profile: PlayerProfile,
        roomName: String,
        trackId: String,
        weather: WeatherType,
        timeOfDay: TimeOfDay,
        laps: Int
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val roomCode = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[Random.nextInt(32)] }.joinToString("")
            val roomId = "room_${roomCode}_${uid.take(6)}".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            val roomRef = db.collection("multiplayer_rooms").document(roomId)
            roomRef.set(
                mapOf(
                    "hostId" to uid,
                    "roomName" to roomName.trim().take(36).ifBlank { "${profile.displayName}'s Lobby" },
                    "roomCode" to roomCode,
                    "trackId" to trackId,
                    "weather" to weather.name,
                    "timeOfDay" to timeOfDay.name,
                    "laps" to laps.coerceIn(1, 5).toLong(),
                    "status" to "WAITING",
                    "visibility" to "PUBLIC",
                    "memberUids" to listOf(uid),
                    "maxPlayers" to 6L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            upsertRacerTelemetry(
                roomId = roomId,
                profile = profile,
                progress = 0.0,
                lateralOffset = 0.0,
                lap = 1,
                speedKmh = 0,
                finished = false,
                finishTimeMs = 0L
            )
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "multiplayer_rooms")
            Result.failure(e)
        }
    }

    suspend fun joinMultiplayerRoom(room: MultiplayerRoom, profile: PlayerProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("multiplayer_rooms").document(room.id)
            if (!room.memberUids.contains(uid)) {
                val updated = (room.memberUids + uid).distinct().take(room.maxPlayers.toInt())
                roomRef.update(
                    mapOf(
                        "memberUids" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            upsertRacerTelemetry(
                roomId = room.id,
                profile = profile,
                progress = 0.0,
                lateralOffset = 0.0,
                lap = 1,
                speedKmh = 0,
                finished = false,
                finishTimeMs = 0L
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "multiplayer_rooms/${room.id}")
            Result.failure(e)
        }
    }

    suspend fun startMultiplayerRoom(roomId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("multiplayer_rooms").document(roomId).update(
                mapOf(
                    "status" to "RACING",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "multiplayer_rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun upsertRacerTelemetry(
        roomId: String,
        profile: PlayerProfile,
        progress: Double,
        lateralOffset: Double,
        lap: Int,
        speedKmh: Int,
        finished: Boolean,
        finishTimeMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "multiplayer_rooms/$roomId/racers/$uid"
        return try {
            val docRef = db.collection("multiplayer_rooms").document(roomId)
                .collection("racers").document(uid)
            val payload = mapOf(
                "userId" to uid,
                "driverName" to profile.displayName.take(32).ifBlank { "Driver" },
                "carId" to profile.selectedCarId,
                "paintHex" to profile.equippedPaintHex.take(12),
                "visibility" to "PUBLIC",
                "trackProgress" to progress.coerceIn(0.0, 9.9),
                "lateralOffset" to lateralOffset.coerceIn(-2.8, 2.8),
                "lap" to lap.coerceIn(1, 6).toLong(),
                "speedKmh" to speedKmh.coerceIn(0, 600).toLong(),
                "finished" to finished,
                "finishTimeMs" to finishTimeMs.coerceIn(0L, 3600000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(payload).await()
            } else {
                docRef.update(payload.filterKeys { it != "userId" && it != "visibility" }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
