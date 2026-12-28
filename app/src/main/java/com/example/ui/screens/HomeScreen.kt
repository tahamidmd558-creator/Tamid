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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CURRENT_SEASON_LABEL
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.PlayerProfile
import com.example.model.RaceConfig
import com.example.ui.components.AsyncDrawableBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.HudPill
import com.example.ui.components.formatCredits
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCrimson
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexEmerald
import com.example.ui.theme.ApexViolet
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    profile: PlayerProfile,
    onQuickRace: (RaceConfig) -> Unit,
    onOpenGarage: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenCareer: () -> Unit,
    onOpenTournaments: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCar = remember(profile.selectedCarId) { GameCatalog.carById(profile.selectedCarId) }
    val limitedEvent = GameCatalog.limitedEvent
    var eventTick by remember { mutableIntStateOf(limitedEvent.endsInHours * 3600 + 2418) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            if (eventTick > 0) eventTick--
        }
    }

    val hrs = eventTick / 3600
    val mins = (eventTick % 3600) / 60
    val secs = eventTick % 60

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Driver HUD Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = profile.displayName.uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        HudPill("LV ${profile.level}", ApexCyan)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { profile.xpInLevel },
                        modifier = Modifier.width(150.dp).height(4.dp).clip(CircleShape),
                        color = ApexCyan,
                        trackColor = CarbonElevated
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = ApexAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ApexAmber.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "${formatCredits(profile.credits)} CR",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApexAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // Hero Race Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9.2f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.45f)),
                color = ObsidianVoid
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncDrawableBanner(
                        resId = R.drawable.img_hero_race_1798460475319,
                        contentDescription = "Featured race scene",
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to ObsidianVoid.copy(alpha = 0.2f),
                                    0.45f to ObsidianVoid.copy(alpha = 0.35f),
                                    1f to ObsidianVoid.copy(alpha = 0.92f)
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HudPill(CURRENT_SEASON_LABEL, ApexCyan)
                            HudPill("${profile.seasonPoints} PTS", ApexAmber)
                        }
                        Column {
                            Text(
                                text = activeCar.name.uppercase(),
                                style = MaterialTheme.typography.displayMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Tier ${activeCar.tier} · ${activeCar.effectiveTopSpeedKmh(profile.upgradesFor(activeCar.id)).toInt()} KM/H · ${profile.wins} Wins",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onOpenTracks,
                                    modifier = Modifier.height(48.dp).weight(1.3f).testTag("race_now_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("RACE NOW", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
                                }
                                Button(
                                    onClick = onOpenGarage,
                                    modifier = Modifier.height(48.dp).weight(1f).testTag("open_garage_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CarbonElevated, contentColor = TextPrimary),
                                    border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.4f))
                                ) {
                                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("GARAGE", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Time-Limited Live Event Banner
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onQuickRace(
                            RaceConfig(
                                mode = GameMode.LIMITED_EVENT,
                                trackId = limitedEvent.trackId,
                                weather = limitedEvent.weather,
                                timeOfDay = limitedEvent.timeOfDay,
                                laps = limitedEvent.laps,
                                tournamentId = limitedEvent.id
                            )
                        )
                    }
                    .testTag("limited_event_card"),
                borderColor = ApexCrimson.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                .background(ApexCrimson.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Whatshot, contentDescription = null, tint = ApexCrimson, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("LIMITED EVENT", style = MaterialTheme.typography.labelSmall, color = ApexCrimson)
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = ApexAmber, modifier = Modifier.size(12.dp))
                                Text("%02d:%02d:%02d".format(hrs, mins, secs), style = MaterialTheme.typography.labelSmall, color = ApexAmber)
                            }
                            Text(limitedEvent.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("2x Credits · +${formatCredits(limitedEvent.prizeCredits.toLong())} CR Pool", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Launch limited event", tint = ApexCrimson, modifier = Modifier.size(28.dp))
                }
            }
        }

        // Game Modes Grid Header
        item {
            Text("GAME MODES", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile("CAREER", "${profile.totalStars}/36 Stars", Icons.Filled.Flag, ApexAmber, onOpenCareer, Modifier.weight(1f).testTag("mode_career"))
                    ModeTile(
                        "TIME TRIAL", "Beat The Clock", Icons.Filled.Schedule, ApexCyan,
                        { onQuickRace(RaceConfig(mode = GameMode.TIME_TRIAL, trackId = GameCatalog.tracks.first().id, aiCount = 0)) },
                        Modifier.weight(1f).testTag("mode_time_trial")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile(
                        "AI DUEL 1V1", "Boss Showdown", Icons.Filled.Bolt, ApexCrimson,
                        { onQuickRace(RaceConfig(mode = GameMode.AI_DUEL, trackId = "red_mesa", aiCount = 1)) },
                        Modifier.weight(1f).testTag("mode_duel")
                    )
                    ModeTile(
                        "DRIFT RUSH", "90s Drift Chain", Icons.Filled.SportsScore, ApexViolet,
                        { onQuickRace(RaceConfig(mode = GameMode.DRIFT_RUSH, trackId = "neo_harbor", weather = com.example.model.WeatherType.RAIN, timeOfDay = com.example.model.TimeOfDay.NIGHT, laps = 3)) },
                        Modifier.weight(1f).testTag("mode_drift")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile(
                        "ELIMINATION", "Knockout Race", Icons.Filled.Timer, ApexEmerald,
                        { onQuickRace(RaceConfig(mode = GameMode.ELIMINATION, trackId = "valspire_alpine", weather = com.example.model.WeatherType.SNOW, timeOfDay = com.example.model.TimeOfDay.DUSK)) },
                        Modifier.weight(1f).testTag("mode_elimination")
                    )
                    ModeTile("TOURNAMENTS", "Rank & Rewards", Icons.Filled.EmojiEvents, ApexAmber, onOpenTournaments, Modifier.weight(1f).testTag("mode_tournaments"))
                }
            }
        }
    }
}

@Composable
private fun ModeTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.height(92.dp).clickable(onClick = onClick),
        borderColor = accent.copy(alpha = 0.40f)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
            }
        }
    }
}
