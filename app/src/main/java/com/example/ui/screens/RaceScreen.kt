package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.opengl.GLSurfaceView
import android.view.Display
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.audio.RaceAudioEngine
import com.example.engine.ApexGlRenderer
import com.example.engine.ParticleSystem
import com.example.engine.RaceHudSnapshot
import com.example.engine.RaceSimulation
import com.example.engine.TrackSpline
import com.example.model.CameraMode
import com.example.model.ControlMode
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.MultiplayerRacer
import com.example.model.PlayerProfile
import com.example.model.RaceConfig
import com.example.model.RaceResult
import com.example.ui.components.GlassCard
import com.example.ui.components.HudPill
import com.example.ui.components.formatCredits
import com.example.ui.components.formatRaceTimeMs
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCrimson
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexEmerald
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.GoldMedal
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun RaceScreen(
    config: RaceConfig,
    profile: PlayerProfile,
    remoteRacers: List<MultiplayerRacer>,
    onSyncTelemetry: (roomId: String, progress: Double, lateral: Double, lap: Int, speedKmh: Int, finished: Boolean, finishTimeMs: Long) -> Unit,
    onRaceFinished: (RaceResult) -> Unit,
    onChangeControlMode: (ControlMode) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val trackSpec = remember(config.trackId) { GameCatalog.trackById(config.trackId) }
    val carSpec = remember(profile.selectedCarId) { GameCatalog.carById(profile.selectedCarId) }
    val upgrades = remember(profile.carUpgrades, profile.selectedCarId) { profile.upgradesFor(profile.selectedCarId) }
    val controlMode = remember(profile.controlMode) { ControlMode.safeParse(profile.controlMode) }

    var raceSeed by remember { mutableStateOf(0) }
    val spline = remember(trackSpec.id) { TrackSpline(trackSpec) }
    val particles = remember(raceSeed) { ParticleSystem() }
    val sim = remember(config, raceSeed) {
        RaceSimulation(
            config = config,
            spline = spline,
            playerCar = carSpec,
            playerUpgrades = upgrades,
            playerPaintHex = profile.equippedPaintHex,
            playerAccentHex = profile.equippedAccentHex,
            playerName = profile.displayName,
            particles = particles
        )
    }

    val renderer = remember { ApexGlRenderer(isShowcase = false) }
    val audio = remember { RaceAudioEngine() }

    var hud by remember { mutableStateOf(sim.buildHudSnapshot()) }
    var muted by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var resultRecorded by remember(raceSeed) { mutableStateOf(false) }

    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }
    var brakeHeld by remember { mutableStateOf(false) }
    var nitroHeld by remember { mutableStateOf(false) }
    var tiltSteer by remember { mutableFloatStateOf(0f) }

    // Wire renderer callbacks
    LaunchedEffect(sim) {
        renderer.simulation = sim
        renderer.onHudTick = { snap ->
            hud = snap
            if (snap.finishedResult != null && !resultRecorded) {
                resultRecorded = true
                onRaceFinished(snap.finishedResult)
            }
        }
        renderer.onAudioTick = { rpm, drift, nitro, col, lap, beep ->
            audio.updateTelemetry(rpm, drift, nitro)
            if (col > 0.05f) audio.triggerCollision(col)
            if (lap) audio.triggerBeep(high = true)
            if (beep == 1) audio.triggerBeep(high = false)
            if (beep == 2) audio.triggerBeep(high = true)
        }
    }

    // Apply live multiplayer remote racers
    LaunchedEffect(remoteRacers, sim) {
        if (config.mode == GameMode.MULTIPLAYER) {
            sim.applyRemoteRacers(remoteRacers, profile.userId)
        }
    }

    // Periodic multiplayer telemetry upload (every 250ms)
    LaunchedEffect(config.multiplayerRoomId, sim) {
        val roomId = config.multiplayerRoomId ?: return@LaunchedEffect
        while (true) {
            val ps = sim.playerState()
            onSyncTelemetry(
                roomId,
                ps.progress.toDouble(),
                (ps.lateral / 3.5f).toDouble(),
                (ps.progress.toInt() + 1).coerceIn(1, config.laps),
                (ps.speedMs * 3.6f).toInt(),
                hud.finishedResult != null,
                hud.finishedResult?.totalTimeMs ?: 0L
            )
            delay(250L)
        }
    }

    // Combine Touch + Tilt steering
    LaunchedEffect(leftHeld, rightHeld, tiltSteer, brakeHeld, nitroHeld, controlMode) {
        val touchSteer = (if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f)
        sim.steerInput = when (controlMode) {
            ControlMode.TOUCH -> touchSteer
            ControlMode.TILT -> tiltSteer
            ControlMode.HYBRID -> if (touchSteer != 0f) touchSteer else tiltSteer
        }
        sim.brakeHeld = brakeHeld
        sim.nitroHeld = nitroHeld
    }

    // Accelerometer Tilt Sensor with DisplayManager rotation remapping
    DisposableEffect(context, controlMode) {
        if (controlMode == ControlMode.TOUCH) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val dm = context.getSystemService(DisplayManager::class.java)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                val rawX = event.values[0]
                val rawY = event.values[1]
                val lateral = when (rotation) {
                    Surface.ROTATION_90 -> rawY
                    Surface.ROTATION_270 -> -rawY
                    Surface.ROTATION_180 -> rawX
                    else -> -rawX
                }
                val normalized = (lateral / 4.2f).coerceIn(-1f, 1f)
                tiltSteer = if (kotlin.math.abs(normalized) < 0.08f) 0f else normalized
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accel != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sm?.unregisterListener(listener)
        }
    }

    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(glView) {
        glView.onResume()
        audio.start()
        onDispose {
            audio.stop()
            glView.onPause()
        }
    }

    BackHandler {
        if (hud.finishedResult != null) {
            onExit()
        } else {
            paused = !paused
            sim.paused = paused
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        // Full-bleed OpenGL ES 3D Viewport
        AndroidView(factory = { glView }, modifier = Modifier.fillMaxSize())

        // Live Glass HUD Overlay (Aero Strike inspired!)
        if (hud.finishedResult == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // TOP ROW: Position, Lap, Timer, Mini-map & Action Icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = CarbonGlass,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("POS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text("${hud.placement}/${hud.totalRacers}", style = MaterialTheme.typography.headlineMedium, color = ApexAmber)
                                }
                                Column {
                                    Text("LAP", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text("${hud.lap}/${hud.totalLaps}", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                                }
                                Column {
                                    Text("TIME", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(formatRaceTimeMs(hud.elapsedMs), style = MaterialTheme.typography.labelMedium, color = ApexCyan)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (config.mode == GameMode.ELIMINATION) {
                                HudPill("KO IN ${hud.eliminationTimerSec}s", ApexCrimson)
                            }
                            if (config.mode == GameMode.DRIFT_RUSH) {
                                HudPill("LEFT ${hud.driftTimeLeftSec}s", ApexAmber)
                            }
                            if (hud.driftScore > 0) {
                                HudPill("DRIFT ${hud.driftScore}", ApexCyan)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                        // Mini-map Radar
                        Surface(
                            color = CarbonGlass,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.size(74.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                val pts = spline.miniMapPoints
                                if (pts.size > 2) {
                                    val path = Path()
                                    pts.forEachIndexed { idx, (px, py) ->
                                        val x = px * size.width
                                        val y = py * size.height
                                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    path.close()
                                    drawPath(path, color = ApexCyan.copy(alpha = 0.45f), style = Stroke(width = 3f))
                                }
                                hud.racerMinimapDots.forEach { (dx, dy, isP) ->
                                    drawCircle(
                                        color = if (isP) ApexAmber else Color.White,
                                        radius = if (isP) 6f else 4f,
                                        center = Offset(dx * size.width, dy * size.height)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row {
                                IconButton(
                                    onClick = {
                                        val modes = CameraMode.entries
                                        sim.cameraMode = modes[(sim.cameraMode.ordinal + 1) % modes.size]
                                    },
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CarbonGlass).testTag("camera_toggle_button")
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = "Switch camera", tint = TextPrimary)
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { muted = !muted; audio.muted = muted },
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CarbonGlass)
                                ) {
                                    Icon(
                                        imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Toggle audio",
                                        tint = if (muted) TextSecondary else ApexCyan
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { paused = true; sim.paused = true },
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CarbonGlass).testTag("pause_race_button")
                                ) {
                                    Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = TextPrimary)
                                }
                            }
                        }
                    }
                }

                // Center Countdown / Status Banner
                AnimatedVisibility(
                    visible = hud.countdownSec > 0 || hud.statusBanner != null,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    val label = if (hud.countdownSec > 0) "${hud.countdownSec}" else (hud.statusBanner ?: "")
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, ApexCyan)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = if (hud.countdownSec > 0) 56.sp else 28.sp),
                            color = if (hud.countdownSec > 0) ApexAmber else ApexCyan,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
                        )
                    }
                }

                // BOTTOM CONTROLS: Steer Pads | Speedometer/RPM Arc | Brake & Curved Nitro Ring
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Left Steering Controls (Touch or Tilt readout)
                    if (controlMode == ControlMode.TILT) {
                        Surface(
                            color = CarbonGlass,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("TILT STEER", style = MaterialTheme.typography.labelSmall, color = ApexCyan)
                                Text(
                                    text = if (tiltSteer < -0.15f) "◀ LEFT" else if (tiltSteer > 0.15f) "RIGHT ▶" else "CENTER",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HoldPadButton(
                                icon = Icons.Filled.ChevronLeft,
                                contentDescription = "Steer Left",
                                active = leftHeld,
                                onHoldChange = { leftHeld = it },
                                modifier = Modifier.size(68.dp).testTag("steer_left_button")
                            )
                            HoldPadButton(
                                icon = Icons.Filled.ChevronRight,
                                contentDescription = "Steer Right",
                                active = rightHeld,
                                onHoldChange = { rightHeld = it },
                                modifier = Modifier.size(68.dp).testTag("steer_right_button")
                            )
                        }
                    }

                    // Center Speedometer & RPM Arc
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(112.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 8.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.14f),
                                startAngle = 145f,
                                sweepAngle = 250f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                                size = Size(size.width - stroke, size.height - stroke),
                                topLeft = Offset(stroke / 2f, stroke / 2f)
                            )
                            drawArc(
                                color = if (hud.nitroActive) ApexAmber else ApexCyan,
                                startAngle = 145f,
                                sweepAngle = 250f * hud.rpmNormalized,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                                size = Size(size.width - stroke, size.height - stroke),
                                topLeft = Offset(stroke / 2f, stroke / 2f)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${hud.speedKmh}",
                                style = MaterialTheme.typography.displayMedium,
                                color = if (hud.nitroActive) ApexAmber else TextPrimary
                            )
                            Text(
                                text = "KM/H · G${hud.gear}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // Right Action Cluster: Drift/Brake + Curved Nitro Ring Button (Aero Strike style!)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(if (brakeHeld) ApexCrimson.copy(alpha = 0.85f) else CarbonGlass)
                                .pointerInput(Unit) {
                                    detectTapGestures(onPress = {
                                        brakeHeld = true
                                        tryAwaitRelease()
                                        brakeHeld = false
                                    })
                                }
                                .testTag("brake_drift_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("DRIFT", style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.Black)
                        }

                        // Curved Nitro Gauge Ring Button
                        val nitroPct = (hud.nitroCharge / 100f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.78f))
                                .pointerInput(Unit) {
                                    detectTapGestures(onPress = {
                                        nitroHeld = true
                                        tryAwaitRelease()
                                        nitroHeld = false
                                    })
                                }
                                .testTag("nitro_boost_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                                drawArc(
                                    color = Color.White.copy(alpha = 0.16f),
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = if (hud.nitroActive) ApexAmber else ApexCyan,
                                    startAngle = -90f,
                                    sweepAngle = 360f * nitroPct,
                                    useCenter = false,
                                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Bolt, contentDescription = "Nitro Boost", tint = if (hud.nitroActive) ApexAmber else ApexCyan, modifier = Modifier.size(22.dp))
                                Text("NITRO", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Pause Overlay
        if (paused && hud.finishedResult == null) {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianVoid.copy(alpha = 0.76f)),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth(0.84f)) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("RACE PAUSED", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ControlMode.entries.forEach { m ->
                                Surface(
                                    modifier = Modifier.height(48.dp).weight(1f)
                                        .pointerInput(m) { detectTapGestures { onChangeControlMode(m) } },
                                    color = if (m == controlMode) ApexCyan.copy(alpha = 0.22f) else ObsidianVoid,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (m == controlMode) ApexCyan else TextSecondary.copy(alpha = 0.25f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(m.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (m == controlMode) ApexCyan else TextPrimary)
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { paused = false; sim.paused = false },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("RESUME", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
                        }
                        Button(
                            onClick = { paused = false; raceSeed++ },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = ObsidianVoid),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("RESTART RACE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                        }
                        Button(
                            onClick = onExit,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = TextPrimary),
                            border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("EXIT TO HUB", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Post-Race Results Overlay
        val result = hud.finishedResult
        if (result != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianVoid.copy(alpha = 0.84f)),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(0.9f),
                    borderColor = if (result.placement == 1) GoldMedal else ApexCyan
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (result.eliminated) "ELIMINATED" else "FINISH · #${result.placement} / ${result.totalRacers}",
                            style = MaterialTheme.typography.displayMedium,
                            color = if (result.placement == 1) GoldMedal else ApexCyan,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (s in 1..3) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = if (s <= result.starsEarned) GoldMedal else TextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResultStatTile("TOTAL", formatRaceTimeMs(result.totalTimeMs), ApexCyan, Modifier.weight(1f))
                            ResultStatTile("BEST LAP", formatRaceTimeMs(result.bestLapMs), TextPrimary, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResultStatTile("TOP SPEED", "${result.maxSpeedKmh} KM/H", ApexAmber, Modifier.weight(1f))
                            ResultStatTile("DRIFT", "${result.driftScore}", ApexEmerald, Modifier.weight(1f))
                        }
                        Surface(
                            color = ApexAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApexAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Text("+${formatCredits(result.creditsEarned.toLong())} CR", style = MaterialTheme.typography.labelMedium, color = ApexAmber)
                                Text("+${result.xpEarned} XP", style = MaterialTheme.typography.labelMedium, color = ApexCyan)
                                Text("+${result.seasonPointsEarned} SP", style = MaterialTheme.typography.labelMedium, color = ApexEmerald)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { raceSeed++ },
                                modifier = Modifier.weight(1f).height(50.dp).testTag("race_again_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = ObsidianVoid)
                            ) {
                                Text("RACE AGAIN", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                            }
                            Button(
                                onClick = onExit,
                                modifier = Modifier.weight(1f).height(50.dp).testTag("results_done_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
                            ) {
                                Text("CONTINUE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldPadButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onHoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) ApexCyan.copy(alpha = 0.45f) else CarbonGlass)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onHoldChange(true)
                    tryAwaitRelease()
                    onHoldChange(false)
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (active) ObsidianVoid else ApexCyan, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun ResultStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = ObsidianVoid.copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}
