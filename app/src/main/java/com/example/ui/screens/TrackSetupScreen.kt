package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AiDifficulty
import com.example.model.ControlMode
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.PlayerProfile
import com.example.model.RaceConfig
import com.example.model.TimeOfDay
import com.example.model.WeatherType
import com.example.ui.components.AsyncDrawableBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.HudPill
import com.example.ui.components.trackBannerDrawable
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TrackSetupScreen(
    profile: PlayerProfile,
    onUpdateControlMode: (ControlMode) -> Unit,
    onLaunchRace: (RaceConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTrackId by remember { mutableStateOf(GameCatalog.tracks.first().id) }
    var selectedMode by remember { mutableStateOf(GameMode.QUICK_RACE) }
    var selectedWeather by remember { mutableStateOf(WeatherType.SUNNY) }
    var selectedTime by remember { mutableStateOf(TimeOfDay.SUNSET) }
    var selectedLaps by remember { mutableIntStateOf(2) }
    var selectedDiff by remember { mutableStateOf(AiDifficulty.PRO) }
    val controlMode = remember(profile.controlMode) { ControlMode.safeParse(profile.controlMode) }

    val track = remember(selectedTrackId) { GameCatalog.trackById(selectedTrackId) }
    val selectableModes = remember {
        listOf(GameMode.QUICK_RACE, GameMode.AI_DUEL, GameMode.TIME_TRIAL, GameMode.DRIFT_RUSH, GameMode.ELIMINATION)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("SELECT CIRCUIT & CONDITIONS", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        }

        // Diverse Eroded Tracks Carousel
        items(GameCatalog.tracks, key = { it.id }) { t ->
            val selected = t.id == selectedTrackId
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clickable {
                        selectedTrackId = t.id
                        selectedWeather = t.defaultWeather
                        selectedTime = t.defaultTimeOfDay
                    }
                    .testTag("track_card_${t.id}"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ApexCyan else ApexCyan.copy(alpha = 0.2f)),
                color = ObsidianVoid
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncDrawableBanner(
                        resId = trackBannerDrawable(t.biome),
                        contentDescription = t.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(
                                0f to ObsidianVoid.copy(alpha = 0.92f),
                                0.65f to ObsidianVoid.copy(alpha = 0.55f),
                                1f to ObsidianVoid.copy(alpha = 0.25f)
                            )
                        )
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudPill(t.lengthLabel, ApexCyan)
                            HudPill(t.difficulty, ApexAmber)
                            if (selected) HudPill("SELECTED", ApexCyan)
                        }
                        Column {
                            Text(t.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(t.region, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }

        // Game Mode
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("GAME MODE", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectableModes) { m ->
                            val sel = m == selectedMode
                            Surface(
                                modifier = Modifier.height(48.dp).clickable { selectedMode = m }.testTag("select_mode_${m.name}"),
                                color = if (sel) ApexCyan.copy(alpha = 0.2f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexCyan else ApexCyan.copy(alpha = 0.15f))
                            ) {
                                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                    Text(m.shortLabel, style = MaterialTheme.typography.labelSmall, color = if (sel) ApexCyan else TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Weather + Time of Day
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("WEATHER CONDITIONS", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherType.entries.forEach { w ->
                            val sel = w == selectedWeather
                            val icon: ImageVector = when (w) {
                                WeatherType.SUNNY -> Icons.Filled.WbSunny
                                WeatherType.FOG -> Icons.Filled.Cloud
                                WeatherType.RAIN -> Icons.Filled.WaterDrop
                                WeatherType.SNOW -> Icons.Filled.AcUnit
                            }
                            Surface(
                                modifier = Modifier.weight(1f).height(52.dp).clickable { selectedWeather = w }.testTag("weather_${w.name}"),
                                color = if (sel) ApexCyan.copy(alpha = 0.22f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexCyan else ApexCyan.copy(alpha = 0.15f))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(icon, contentDescription = null, tint = if (sel) ApexCyan else TextSecondary, modifier = Modifier.size(18.dp))
                                    Text(w.label, style = MaterialTheme.typography.labelSmall, color = if (sel) ApexCyan else TextPrimary)
                                }
                            }
                        }
                    }

                    Text("TIME OF DAY (DYNAMIC LIGHTING)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TimeOfDay.entries) { tod ->
                            val sel = tod == selectedTime
                            Surface(
                                modifier = Modifier.height(48.dp).clickable { selectedTime = tod }.testTag("tod_${tod.name}"),
                                color = if (sel) ApexAmber.copy(alpha = 0.22f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexAmber else ApexAmber.copy(alpha = 0.18f))
                            ) {
                                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                    Text(tod.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (sel) ApexAmber else TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Laps, AI Difficulty & Controls
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("LAPS", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 3, 5).forEach { lap ->
                                val sel = lap == selectedLaps
                                Surface(
                                    modifier = Modifier.size(48.dp).clickable { selectedLaps = lap },
                                    color = if (sel) ApexCyan else CarbonElevated,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("$lap", style = MaterialTheme.typography.labelLarge, color = if (sel) ObsidianVoid else TextPrimary)
                                    }
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiDifficulty.entries.forEach { d ->
                            val sel = d == selectedDiff
                            Surface(
                                modifier = Modifier.weight(1f).height(48.dp).clickable { selectedDiff = d },
                                color = if (sel) ApexAmber.copy(alpha = 0.2f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexAmber else ApexAmber.copy(alpha = 0.15f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("AI: ${d.label.uppercase()}", style = MaterialTheme.typography.labelSmall, color = if (sel) ApexAmber else TextPrimary)
                                }
                            }
                        }
                    }

                    Text("STEERING CONTROLS", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlMode.entries.forEach { cm ->
                            val sel = cm == controlMode
                            Surface(
                                modifier = Modifier.weight(1f).height(48.dp).clickable { onUpdateControlMode(cm) }.testTag("ctrl_${cm.name}"),
                                color = if (sel) ApexCyan.copy(alpha = 0.2f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexCyan else ApexCyan.copy(alpha = 0.15f))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(
                                        imageVector = if (cm == ControlMode.TILT) Icons.Filled.Smartphone else Icons.Filled.TouchApp,
                                        contentDescription = null,
                                        tint = if (sel) ApexCyan else TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(cm.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (sel) ApexCyan else TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Launch Button
        item {
            Button(
                onClick = {
                    onLaunchRace(
                        RaceConfig(
                            mode = selectedMode,
                            trackId = track.id,
                            weather = selectedWeather,
                            timeOfDay = selectedTime,
                            laps = selectedLaps,
                            aiDifficulty = selectedDiff,
                            aiCount = 5
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("launch_race_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text("START ${selectedMode.shortLabel} · ${track.name.uppercase()}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
