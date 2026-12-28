package com.example.engine

import com.example.model.CarSpec
import com.example.model.CarUpgrades
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.MultiplayerRacer
import com.example.model.RaceConfig
import com.example.model.RaceResult
import com.example.model.TrackBiome
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class RacerState(
    val id: String,
    val name: String,
    val isPlayer: Boolean,
    val carSpec: CarSpec,
    val paintHex: String,
    val accentHex: String,
    var progress: Float, // total track progress: laps + fraction (e.g. 1.35 = lap 2, 35%)
    var lateral: Float, // -halfW..+halfW meters from centerline
    var speedMs: Float,
    var lateralVel: Float,
    var driftAngle: Float,
    var headingYaw: Float,
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f,
    var nitroCharge: Float = 100f,
    var nitroActive: Boolean = false,
    var braking: Boolean = false,
    var finished: Boolean = false,
    var finishTimeMs: Long = 0L,
    var eliminated: Boolean = false,
    var aiTargetLane: Float = 0f,
    var aiLaneTimer: Float = 1.5f,
    var aiSkill: Float = 0.9f
)

data class RaceHudSnapshot(
    val countdownSec: Int = 3,
    val racing: Boolean = false,
    val paused: Boolean = false,
    val speedKmh: Int = 0,
    val gear: Int = 1,
    val rpmNormalized: Float = 0.2f,
    val placement: Int = 1,
    val totalRacers: Int = 6,
    val lap: Int = 1,
    val totalLaps: Int = 2,
    val elapsedMs: Long = 0L,
    val bestLapMs: Long = 0L,
    val nitroCharge: Float = 100f,
    val nitroActive: Boolean = false,
    val drifting: Boolean = false,
    val driftScore: Int = 0,
    val currentDriftCombo: Int = 0,
    val eliminationTimerSec: Int = 25,
    val driftTimeLeftSec: Int = 90,
    val playerProgressNorm: Float = 0f,
    val racerMinimapDots: List<Triple<Float, Float, Boolean>> = emptyList(),
    val finishedResult: RaceResult? = null,
    val statusBanner: String? = null
)

class RaceSimulation(
    val config: RaceConfig,
    val spline: TrackSpline,
    val playerCar: CarSpec,
    val playerUpgrades: CarUpgrades,
    val playerPaintHex: String,
    val playerAccentHex: String,
    val playerName: String,
    val particles: ParticleSystem
) {
    val racers: MutableList<RacerState> = mutableListOf()
    private val player: RacerState
        get() = racers.first()

    // Live inputs written from Compose UI / Tilt sensor
    @Volatile var steerInput: Float = 0f // -1 left .. +1 right
    @Volatile var brakeHeld: Boolean = false
    @Volatile var nitroHeld: Boolean = false
    @Volatile var throttleHeld: Boolean = true // Auto-accelerate default for smooth mobile flow
    @Volatile var paused: Boolean = false

    private var countdownTimer = 3.2f
    private var lastCountdownBeep = 4
    private var elapsedSec = 0f
    private var lapStartSec = 0f
    private var bestLapMs = 0L
    private var lastCompletedLap = 0
    private var maxSpeedKmh = 0
    private var totalDriftScore = 0
    private var currentDriftBuffer = 0f
    private var eliminationTimer = 25f
    private val driftRushDuration = 90f
    private var bannerText: String? = null
    private var bannerTimer = 0f
    private var finishedResult: RaceResult? = null
    private var cameraShake = 0f
    var collisionPulse = 0f
        private set
    var lapChimeTrigger = false
        private set
    var countdownBeepTrigger = 0 // 0=none, 1=low, 2=high
        private set

    // Camera smoothed state
    var camX = 0f; var camY = 5f; var camZ = -10f
    var lookX = 0f; var lookY = 1f; var lookZ = 0f

    // External multiplayer telemetry map
    private var remoteRacers: List<MultiplayerRacer> = emptyList()

    init {
        val aiCount = when (config.mode) {
            GameMode.TIME_TRIAL, GameMode.DRIFT_RUSH -> 0
            GameMode.AI_DUEL -> 1
            GameMode.MULTIPLAYER -> 0 // Remote racers injected separately
            else -> config.aiCount.coerceIn(1, 5)
        }

        // Player starts cleanly on grid
        val startLateral = if (aiCount == 0) 0f else -2.2f
        val playerState = RacerState(
            id = "player",
            name = playerName,
            isPlayer = true,
            carSpec = playerCar,
            paintHex = playerPaintHex,
            accentHex = playerAccentHex,
            progress = 0.0f,
            lateral = startLateral,
            speedMs = 0f,
            lateralVel = 0f,
            driftAngle = 0f,
            headingYaw = 0f,
            aiSkill = 1.0f
        )
        racers.add(playerState)

        val aiNames = listOf("VEX_99", "SOLARIS", "KAIRO", "DRIFTR", "NOVA_X")
        for (i in 0 until aiCount) {
            val aiCar = GameCatalog.cars[(i + 1) % GameCatalog.cars.size]
            val lane = if (i % 2 == 0) 2.2f else -2.2f
            val stagger = -0.008f * (i + 1)
            val skill = config.aiDifficulty.skillFactor + (i * 0.03f) - 0.05f
            racers.add(
                RacerState(
                    id = "ai_$i",
                    name = aiNames[i % aiNames.size],
                    isPlayer = false,
                    carSpec = aiCar,
                    paintHex = aiCar.defaultPaintHex,
                    accentHex = aiCar.defaultAccentHex,
                    progress = stagger,
                    lateral = lane,
                    speedMs = 0f,
                    lateralVel = 0f,
                    driftAngle = 0f,
                    headingYaw = 0f,
                    aiTargetLane = lane,
                    aiSkill = skill.coerceIn(0.68f, 1.16f)
                )
            )
        }

        // Position all cars immediately
        racers.forEach { syncWorldTransform(it) }
        snapCamera()
    }

    fun applyRemoteRacers(remotes: List<MultiplayerRacer>, selfUid: String) {
        remoteRacers = remotes.filter { it.userId != selfUid }
    }

    fun consumeAudioTriggers(): Pair<Boolean, Int> {
        val lap = lapChimeTrigger
        val beep = countdownBeepTrigger
        lapChimeTrigger = false
        countdownBeepTrigger = 0
        return Pair(lap, beep)
    }

    fun consumeCollisionPulse(): Float {
        val c = collisionPulse
        collisionPulse = 0f
        return c
    }

    fun step(dtRaw: Float): RaceHudSnapshot {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        if (paused) return buildHudSnapshot()

        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerText = null
        }

        if (cameraShake > 0f) cameraShake = (cameraShake - 2.6f * dt).coerceAtLeast(0f)

        // Countdown phase
        if (countdownTimer > 0f) {
            countdownTimer -= dt
            val sec = kotlin.math.ceil(countdownTimer).toInt()
            if (sec < lastCountdownBeep && sec >= 0) {
                lastCountdownBeep = sec
                countdownBeepTrigger = if (sec == 0) 2 else 1
                if (sec == 0) bannerText = "GO!"
                bannerTimer = 0.8f
            }
            updateCamera(dt)
            return buildHudSnapshot()
        }

        if (finishedResult == null) {
            elapsedSec += dt
        }

        // Update player vehicle physics
        if (finishedResult == null) {
            updatePlayer(dt)
        } else {
            // Smooth coast down on finish
            player.speedMs = (player.speedMs - 14f * dt).coerceAtLeast(18f)
            player.progress += (player.speedMs * dt) / spline.totalLength
            syncWorldTransform(player)
        }

        // Update AI racers
        for (i in 1 until racers.size) {
            val ai = racers[i]
            if (!ai.eliminated) updateAi(ai, dt)
        }

        // Merge remote multiplayer racers for rendering
        if (config.mode == GameMode.MULTIPLAYER) {
            racers.removeAll { it.id.startsWith("remote_") }
            remoteRacers.forEach { rr ->
                val rs = RacerState(
                    id = "remote_${rr.userId}",
                    name = rr.driverName,
                    isPlayer = false,
                    carSpec = GameCatalog.carById(rr.carId),
                    paintHex = rr.paintHex,
                    accentHex = "#00E5FF",
                    progress = rr.trackProgress.toFloat(),
                    lateral = rr.lateralOffset.toFloat() * 3.5f,
                    speedMs = rr.speedKmh / 3.6f,
                    lateralVel = 0f,
                    driftAngle = 0f,
                    headingYaw = 0f,
                    finished = rr.finished,
                    finishTimeMs = rr.finishTimeMs
                )
                syncWorldTransform(rs)
                racers.add(rs)
            }
        }

        // Car-to-car simple collision & sparks
        if (finishedResult == null) {
            for (i in 1 until racers.size) {
                val other = racers[i]
                if (other.eliminated) continue
                val dx = player.worldX - other.worldX
                val dz = player.worldZ - other.worldZ
                if (dx * dx + dz * dz < 11.5f) {
                    val push = if (player.lateral >= other.lateral) 1f else -1f
                    player.lateral += push * 1.1f
                    player.lateralVel += push * 5.2f
                    player.speedMs *= 0.90f
                    collisionPulse = 0.72f
                    cameraShake = 0.55f
                    particles.emitSparks(
                        (player.worldX + other.worldX) * 0.5f,
                        player.worldY + 0.8f,
                        (player.worldZ + other.worldZ) * 0.5f,
                        12
                    )
                }
            }
        }

        // Mode-specific rules
        checkLapAndFinish(dt)

        // Update dynamic camera
        updateCamera(dt)

        return buildHudSnapshot()
    }

    private fun updatePlayer(dt: Float) {
        val grip = config.weather.gripFactor * (0.94f + (playerUpgrades.tires - 1) * 0.04f)
        val topSpeedMs = (playerCar.effectiveTopSpeedKmh(playerUpgrades) / 3.6f)
        val accelMs2 = 21f * playerCar.effectiveAccel(playerUpgrades)
        val nitroBoostMult = 1.24f + (playerCar.effectiveNitro(playerUpgrades) - 0.7f) * 0.35f

        val nitroUse = nitroHeld && player.nitroCharge > 2f && !brakeHeld
        player.nitroActive = nitroUse
        if (nitroUse) {
            player.nitroCharge = (player.nitroCharge - 26f * dt).coerceAtLeast(0f)
        } else {
            // Slow passive regen + drift charge below
            player.nitroCharge = (player.nitroCharge + 2.8f * dt).coerceAtMost(100f)
        }

        val targetMax = topSpeedMs * (if (nitroUse) nitroBoostMult else 1.0f)
        player.braking = brakeHeld

        if (brakeHeld) {
            player.speedMs = (player.speedMs - 34f * dt).coerceAtLeast(8f)
        } else if (throttleHeld) {
            val accel = if (nitroUse) accelMs2 * 1.9f else accelMs2
            val dragFactor = (1f - (player.speedMs / targetMax).coerceIn(0f, 1.05f) * 0.55f)
            player.speedMs = (player.speedMs + accel * dragFactor * dt).coerceAtMost(targetMax)
        } else {
            player.speedMs = (player.speedMs - 10f * dt).coerceAtLeast(0f)
        }

        // Steering & slip-angle drift physics
        val sample = spline.sampleAtProgress(player.progress)
        val steerForce = steerInput * (14.5f + playerCar.effectiveHandling(playerUpgrades) * 6.5f)
        // Centrifugal push proportional to track curvature & speed
        val centrifugal = -sample.curvature * (player.speedMs * player.speedMs) * 0.042f

        val lateralDamping = if (brakeHeld) 2.2f * grip else 4.8f * grip
        player.lateralVel += (steerForce + centrifugal) * dt
        player.lateralVel *= (1f - (lateralDamping * dt).coerceIn(0f, 0.9f))
        player.lateral += player.lateralVel * dt

        // Drift angle & tire smoke / dust / nitro reward
        val targetDrift = (steerInput * 0.34f + player.lateralVel * 0.032f).coerceIn(-0.55f, 0.55f)
        player.driftAngle += (targetDrift - player.driftAngle) * (dt * 7.5f).coerceIn(0f, 1f)

        val isDrifting = (abs(player.driftAngle) > 0.16f || (brakeHeld && abs(steerInput) > 0.2f)) && player.speedMs > 24f
        if (isDrifting) {
            val gain = (abs(player.driftAngle) * player.speedMs * 2.1f) * dt
            currentDriftBuffer += gain
            player.nitroCharge = (player.nitroCharge + 14f * dt).coerceAtMost(100f)

            val tint = when (spline.spec.biome) {
                TrackBiome.RED_CANYON -> floatArrayOf(0.82f, 0.52f, 0.34f)
                TrackBiome.ALPINE_SNOW -> floatArrayOf(0.92f, 0.96f, 1.0f)
                else -> floatArrayOf(0.82f, 0.85f, 0.90f)
            }
            particles.emitDriftSmoke(player.worldX, player.worldY, player.worldZ, tint[0], tint[1], tint[2])
        } else if (currentDriftBuffer > 0f) {
            totalDriftScore += currentDriftBuffer.toInt()
            currentDriftBuffer = 0f
        }

        // Guardrail bounds collision
        val halfLimit = spline.spec.roadWidth * 0.5f - 0.9f
        if (abs(player.lateral) > halfLimit) {
            player.lateral = player.lateral.coerceIn(-halfLimit, halfLimit)
            player.lateralVel *= -0.35f
            player.speedMs *= 0.91f
            collisionPulse = 0.58f
            cameraShake = 0.42f
            particles.emitSparks(player.worldX, player.worldY + 0.6f, player.worldZ, 8)
        }

        player.progress += (player.speedMs * dt) / spline.totalLength
        syncWorldTransform(player)

        // Emit exhaust / nitro particles
        val exhaustX = player.worldX - sin(player.headingYaw) * 2.25f
        val exhaustZ = player.worldZ - cos(player.headingYaw) * 2.25f
        particles.emitExhaust(exhaustX, player.worldY + 0.38f, exhaustZ, sin(player.headingYaw), cos(player.headingYaw), player.nitroActive)

        val kmh = (player.speedMs * 3.6f).toInt()
        if (kmh > maxSpeedKmh) maxSpeedKmh = kmh
    }

    private fun updateAi(ai: RacerState, dt: Float) {
        val maxSpeedMs = (ai.carSpec.baseTopSpeedKmh / 3.6f) * ai.aiSkill
        // Gentle competitive rubber banding
        val gap = player.progress - ai.progress
        val rubber = (1f + gap * 0.45f).coerceIn(0.86f, 1.15f)
        val targetSpeed = maxSpeedMs * rubber * config.weather.gripFactor.coerceAtLeast(0.82f)
        ai.speedMs += (targetSpeed - ai.speedMs) * (dt * 1.8f).coerceIn(0f, 1f)

        ai.aiLaneTimer -= dt
        if (ai.aiLaneTimer <= 0f) {
            ai.aiLaneTimer = 1.8f + (ai.hashCode() % 7) * 0.25f
            val limit = spline.spec.roadWidth * 0.32f
            ai.aiTargetLane = (((ai.progress * 17f) % 2f) - 1f) * limit
        }
        ai.lateral += (ai.aiTargetLane - ai.lateral) * (dt * 1.6f).coerceIn(0f, 1f)
        ai.driftAngle = ((ai.aiTargetLane - ai.lateral) * 0.08f).coerceIn(-0.22f, 0.22f)
        ai.progress += (ai.speedMs * dt) / spline.totalLength
        syncWorldTransform(ai)
    }

    private fun checkLapAndFinish(dt: Float) {
        if (finishedResult != null) return

        val completedLaps = player.progress.toInt()
        if (completedLaps > lastCompletedLap) {
            val lapMs = ((elapsedSec - lapStartSec) * 1000f).toLong().coerceAtLeast(1000L)
            if (lastCompletedLap >= 0 && (bestLapMs == 0L || lapMs < bestLapMs)) {
                bestLapMs = lapMs
            }
            lapStartSec = elapsedSec
            lastCompletedLap = completedLaps
            if (completedLaps < config.laps) {
                bannerText = if (completedLaps == config.laps - 1) "FINAL LAP!" else "LAP ${completedLaps + 1}/${config.laps}"
                bannerTimer = 1.8f
                lapChimeTrigger = true
            }
        }

        // Elimination timer mode
        if (config.mode == GameMode.ELIMINATION) {
            eliminationTimer -= dt
            if (eliminationTimer <= 0f) {
                eliminationTimer = 25f
                val active = racers.filter { !it.eliminated }.sortedByDescending { it.progress }
                if (active.size > 1) {
                    val last = active.last()
                    last.eliminated = true
                    if (last.isPlayer) {
                        finalizeRace(eliminated = true)
                        return
                    } else {
                        bannerText = "${last.name} ELIMINATED"
                        bannerTimer = 1.9f
                    }
                }
            }
        }

        // Drift Rush mode ends on timer
        if (config.mode == GameMode.DRIFT_RUSH && elapsedSec >= driftRushDuration) {
            finalizeRace(eliminated = false)
            return
        }

        // Standard lap completion
        if (config.mode != GameMode.DRIFT_RUSH && player.progress >= config.laps.toFloat()) {
            finalizeRace(eliminated = false)
        }
    }

    private fun finalizeRace(eliminated: Boolean) {
        totalDriftScore += currentDriftBuffer.toInt()
        currentDriftBuffer = 0f

        val totalMs = (elapsedSec * 1000f).toLong().coerceAtLeast(5000L)
        val placement = computePlacement()
        val total = racers.size.coerceAtLeast(1)
        val finalBestLap = if (bestLapMs > 0L) bestLapMs else (totalMs / config.laps.coerceAtLeast(1))

        val baseCredits = when (config.mode) {
            GameMode.TOURNAMENT -> 14000
            GameMode.LIMITED_EVENT -> 16000
            GameMode.MULTIPLAYER -> 10000
            GameMode.CAREER -> GameCatalog.careerEvents.firstOrNull { it.id == config.careerEventId }?.creditReward ?: 4500
            else -> 3200
        }
        val placeMult = when {
            eliminated -> 0.4f
            placement == 1 -> 1.5f
            placement == 2 -> 1.15f
            placement == 3 -> 0.9f
            else -> 0.6f
        }
        val creditsEarned = (baseCredits * placeMult + totalDriftScore * 0.15f).toInt().coerceAtLeast(500)
        val xpEarned = (280 * placeMult + totalDriftScore * 0.05f).toInt().coerceAtLeast(100)
        val seasonPts = when {
            eliminated -> 25
            placement == 1 -> 160
            placement == 2 -> 110
            placement == 3 -> 75
            else -> 40
        } + if (config.mode == GameMode.TOURNAMENT || config.mode == GameMode.LIMITED_EVENT) 90 else 0

        val stars = when {
            eliminated -> 0
            config.mode == GameMode.DRIFT_RUSH -> if (totalDriftScore >= 6000) 3 else if (totalDriftScore >= 3000) 2 else 1
            placement == 1 -> 3
            placement == 2 -> 2
            else -> 1
        }
        val score = (seasonPts * 25 + maxSpeedKmh * 12 + totalDriftScore + (if (placement == 1) 2000 else 0))

        finishedResult = RaceResult(
            config = config,
            placement = placement,
            totalRacers = total,
            totalTimeMs = totalMs,
            bestLapMs = finalBestLap,
            maxSpeedKmh = maxSpeedKmh,
            driftScore = totalDriftScore,
            score = score,
            creditsEarned = creditsEarned,
            xpEarned = xpEarned,
            seasonPointsEarned = seasonPts,
            starsEarned = stars,
            eliminated = eliminated
        )
        bannerText = if (eliminated) "ELIMINATED" else "FINISH · #$placement"
        bannerTimer = 4f
    }

    private fun computePlacement(): Int {
        val sorted = racers.filter { !it.eliminated }.sortedByDescending { it.progress }
        val idx = sorted.indexOfFirst { it.isPlayer }
        return if (idx >= 0) idx + 1 else sorted.size + 1
    }

    private fun syncWorldTransform(r: RacerState) {
        val s = spline.sampleAtProgress(r.progress)
        r.worldX = s.x + s.rx * r.lateral
        r.worldY = s.y + s.ny * 0.08f
        r.worldZ = s.z + s.rz * r.lateral
        val baseYaw = atan2(s.tx, s.tz)
        r.headingYaw = baseYaw + r.driftAngle
    }

    var cameraMode: com.example.model.CameraMode = com.example.model.CameraMode.CHASE

    fun snapCamera() {
        val s = spline.sampleAtProgress(player.progress)
        val backX = -s.tx * 9.5f
        val backZ = -s.tz * 9.5f
        camX = player.worldX + backX
        camY = player.worldY + 4.0f
        camZ = player.worldZ + backZ
        lookX = player.worldX + s.tx * 12f
        lookY = player.worldY + 1.2f
        lookZ = player.worldZ + s.tz * 12f
    }

    private fun updateCamera(dt: Float) {
        val s = spline.sampleAtProgress(player.progress)
        val speedBoostDist = (player.speedMs / 90f) * 2.2f + if (player.nitroActive) 1.5f else 0f

        val (backDist, height, aheadDist) = when (cameraMode) {
            com.example.model.CameraMode.CHASE -> Triple(9.0f + speedBoostDist, 3.8f, 14f)
            com.example.model.CameraMode.FAR_CHASE -> Triple(13.2f + speedBoostDist, 5.4f, 18f)
            com.example.model.CameraMode.HOOD -> Triple(-0.7f, 1.55f, 26f)
            com.example.model.CameraMode.COCKPIT -> Triple(0.25f, 1.40f, 24f)
        }

        val shakeX = if (cameraShake > 0f) (sin(elapsedSec * 65f) * cameraShake * 0.35f) else 0f
        val shakeY = if (cameraShake > 0f) (cos(elapsedSec * 58f) * cameraShake * 0.25f) else 0f

        val targetX = player.worldX - s.tx * backDist + s.rx * (player.driftAngle * -1.8f) + shakeX
        val targetY = player.worldY + height + shakeY
        val targetZ = player.worldZ - s.tz * backDist + s.rz * (player.driftAngle * -1.8f)

        val smooth = if (cameraMode == com.example.model.CameraMode.HOOD || cameraMode == com.example.model.CameraMode.COCKPIT) 22f else 9.5f
        val k = (dt * smooth).coerceIn(0f, 1f)
        camX += (targetX - camX) * k
        camY += (targetY - camY) * k
        camZ += (targetZ - camZ) * k

        val tx = player.worldX + s.tx * aheadDist
        val ty = player.worldY + 1.25f
        val tz = player.worldZ + s.tz * aheadDist
        lookX += (tx - lookX) * (dt * 12f).coerceIn(0f, 1f)
        lookY += (ty - lookY) * (dt * 12f).coerceIn(0f, 1f)
        lookZ += (tz - lookZ) * (dt * 12f).coerceIn(0f, 1f)
    }

    fun playerState(): RacerState = player

    fun getSpeedNorm(): Float = (player.speedMs / 95f).coerceIn(0f, 1.25f)

    fun buildHudSnapshot(): RaceHudSnapshot {
        val kmh = (player.speedMs * 3.6f).toInt()
        val gear = (kmh / 52 + 1).coerceIn(1, 6)
        val rpm = ((kmh % 52) / 52f * 0.72f + 0.24f + if (player.nitroActive) 0.14f else 0f).coerceIn(0.18f, 1f)
        val dots = racers.filter { !it.eliminated }.map { r ->
            val p = ((r.progress % 1f) + 1f) % 1f
            val idx = (p * spline.miniMapPoints.size).toInt().coerceIn(0, spline.miniMapPoints.lastIndex)
            val pt = spline.miniMapPoints[idx]
            Triple(pt.first, pt.second, r.isPlayer)
        }
        return RaceHudSnapshot(
            countdownSec = kotlin.math.ceil(countdownTimer).toInt().coerceAtLeast(0),
            racing = countdownTimer <= 0f,
            paused = paused,
            speedKmh = kmh,
            gear = gear,
            rpmNormalized = rpm,
            placement = computePlacement(),
            totalRacers = racers.count { !it.eliminated }.coerceAtLeast(1),
            lap = (player.progress.toInt() + 1).coerceIn(1, config.laps),
            totalLaps = config.laps,
            elapsedMs = (elapsedSec * 1000f).toLong(),
            bestLapMs = bestLapMs,
            nitroCharge = player.nitroCharge,
            nitroActive = player.nitroActive,
            drifting = abs(player.driftAngle) > 0.16f && player.speedMs > 24f,
            driftScore = totalDriftScore + currentDriftBuffer.toInt(),
            currentDriftCombo = currentDriftBuffer.toInt(),
            eliminationTimerSec = kotlin.math.ceil(eliminationTimer).toInt().coerceAtLeast(0),
            driftTimeLeftSec = kotlin.math.ceil((driftRushDuration - elapsedSec).coerceAtLeast(0f)).toInt(),
            playerProgressNorm = player.progress,
            racerMinimapDots = dots,
            finishedResult = finishedResult,
            statusBanner = bannerText
        )
    }
}
