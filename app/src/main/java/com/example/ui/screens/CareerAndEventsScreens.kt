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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CURRENT_SEASON_LABEL
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.LeaderboardEntry
import com.example.model.MultiplayerRacer
import com.example.model.MultiplayerRoom
import com.example.model.PlayerProfile
import com.example.model.RaceConfig
import com.example.model.TimeOfDay
import com.example.model.TournamentEntry
import com.example.model.UiState
import com.example.model.WeatherType
import com.example.ui.components.GlassCard
import com.example.ui.components.HudPill
import com.example.ui.components.formatCredits
import com.example.ui.components.formatRaceTimeMs
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexEmerald
import com.example.ui.theme.BronzeMedal
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.GoldMedal
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMedal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

// ============================================================================
// 1. CAREER MODE SCREEN (4 Seasons · 12 Events · Stars & Progression)
// ============================================================================
@Composable
fun CareerScreen(
    profile: PlayerProfile,
    onLaunchEvent: (RaceConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalStars = profile.totalStars
    val grouped = remember { GameCatalog.careerEvents.groupBy { it.seasonTitle } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = ApexAmber.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("CAREER CHAMPIONSHIP", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text("Earn stars across 4 global seasons to unlock finals", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = GoldMedal, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$totalStars/36", style = MaterialTheme.typography.headlineMedium, color = GoldMedal)
                    }
                }
            }
        }

        grouped.forEach { (seasonTitle, events) ->
            item {
                Text(seasonTitle, style = MaterialTheme.typography.labelLarge, color = ApexCyan, modifier = Modifier.padding(top = 6.dp))
            }
            items(events, key = { it.id }) { ev ->
                val earned = (profile.careerStars[ev.id] ?: 0L).toInt()
                val unlocked = totalStars >= ev.requiredStars
                val track = GameCatalog.trackById(ev.trackId)

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = unlocked) {
                            onLaunchEvent(
                                RaceConfig(
                                    mode = ev.mode,
                                    trackId = ev.trackId,
                                    weather = ev.weather,
                                    timeOfDay = ev.timeOfDay,
                                    laps = ev.laps,
                                    aiDifficulty = ev.difficulty,
                                    careerEventId = ev.id
                                )
                            )
                        }
                        .testTag("career_${ev.id}"),
                    borderColor = if (unlocked) ApexCyan.copy(alpha = 0.42f) else TextSecondary.copy(alpha = 0.2f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                HudPill(ev.mode.shortLabel, if (unlocked) ApexAmber else TextSecondary)
                                HudPill(ev.weather.label, ApexCyan)
                                HudPill(ev.timeOfDay.label, TextSecondary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(ev.title, style = MaterialTheme.typography.titleLarge, color = if (unlocked) TextPrimary else TextSecondary)
                            Text("${track.name} · +${formatCredits(ev.creditReward.toLong())} CR", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }

                        if (!unlocked) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = TextSecondary)
                                Text("${ev.requiredStars}★", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.End) {
                                Row {
                                    for (s in 1..3) {
                                        Icon(
                                            imageVector = if (s <= earned) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                            contentDescription = null,
                                            tint = if (s <= earned) GoldMedal else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Start event", tint = ApexCyan)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. LEADERBOARD, TOURNAMENTS & SEASONAL REWARDS
// ============================================================================
@Composable
fun LeaderboardTournamentsScreen(
    profile: PlayerProfile,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    selectedTournamentId: String,
    tournamentEntriesState: UiState<List<TournamentEntry>>,
    onSelectTournament: (String) -> Unit,
    onClaimReward: (String, Int) -> Unit,
    onLaunchTournament: (RaceConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = ObsidianVoid,
            contentColor = ApexCyan
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("TOURNAMENTS", style = MaterialTheme.typography.labelSmall) }, icon = { Icon(Icons.Filled.EmojiEvents, null, Modifier.size(18.dp)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("LEADERBOARD", style = MaterialTheme.typography.labelSmall) }, icon = { Icon(Icons.Filled.Leaderboard, null, Modifier.size(18.dp)) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("REWARDS", style = MaterialTheme.typography.labelSmall) }, icon = { Icon(Icons.Filled.CardGiftcard, null, Modifier.size(18.dp)) })
        }

        when (tab) {
            0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(GameCatalog.tournaments) { tour ->
                            val sel = tour.id == selectedTournamentId
                            Surface(
                                modifier = Modifier.clickable { onSelectTournament(tour.id) }.height(48.dp),
                                color = if (sel) ApexAmber.copy(alpha = 0.2f) else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) ApexAmber else ApexAmber.copy(alpha = 0.2f))
                            ) {
                                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                    Text(tour.title, style = MaterialTheme.typography.labelSmall, color = if (sel) ApexAmber else TextPrimary)
                                }
                            }
                        }
                    }
                }
                val activeTour = GameCatalog.tournaments.firstOrNull { it.id == selectedTournamentId } ?: GameCatalog.tournaments.first()
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = ApexAmber.copy(alpha = 0.55f)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                HudPill("ENDS IN ${activeTour.endsInHours}H", ApexAmber)
                                HudPill("+${activeTour.seasonPointsPrize} SP", ApexCyan)
                            }
                            Text(activeTour.title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Text(activeTour.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Button(
                                onClick = {
                                    onLaunchTournament(
                                        RaceConfig(
                                            mode = GameMode.TOURNAMENT,
                                            trackId = activeTour.trackId,
                                            weather = activeTour.weather,
                                            timeOfDay = activeTour.timeOfDay,
                                            laps = activeTour.laps,
                                            tournamentId = activeTour.id
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("enter_tournament_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = ObsidianVoid)
                            ) {
                                Text("ENTER TOURNAMENT · +${formatCredits(activeTour.prizeCredits.toLong())} CR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
                item { Text("LIVE STANDINGS", style = MaterialTheme.typography.labelMedium, color = TextSecondary) }
                when (val s = tournamentEntriesState) {
                    UiState.Loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ApexCyan) } }
                    is UiState.Error -> item { Text(s.message, color = TextSecondary) }
                    is UiState.Success -> if (s.data.isEmpty()) {
                        item { Text("No entries yet — be the first racer on the board!", color = TextSecondary, modifier = Modifier.padding(8.dp)) }
                    } else {
                        itemsIndexed(s.data) { idx, e ->
                            RankRow(idx + 1, e.driverName, GameCatalog.carById(e.carId).name, "${e.score} PTS", formatRaceTimeMs(e.bestTimeMs))
                        }
                    }
                }
            }

            1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Text(CURRENT_SEASON_LABEL, style = MaterialTheme.typography.labelLarge, color = ApexCyan) }
                when (val s = leaderboardState) {
                    UiState.Loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ApexCyan) } }
                    is UiState.Error -> item { Text(s.message, color = TextSecondary) }
                    is UiState.Success -> if (s.data.isEmpty()) {
                        item { Text("Finish a race to post your first global rank!", color = TextSecondary, modifier = Modifier.padding(8.dp)) }
                    } else {
                        itemsIndexed(s.data) { idx, e ->
                            RankRow(idx + 1, e.driverName, "${GameCatalog.trackById(e.trackId).name} · ${e.mode}", "${e.score}", formatRaceTimeMs(e.bestTimeMs))
                        }
                    }
                }
            }

            2 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = ApexCyan.copy(alpha = 0.5f)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("SEASONAL REWARDS", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                                Text(CURRENT_SEASON_LABEL, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            HudPill("${profile.seasonPoints} PTS", ApexAmber)
                        }
                    }
                }
                items(GameCatalog.seasonalRewards) { tier ->
                    val unlocked = profile.seasonPoints >= tier.requiredPoints
                    val claimed = profile.claimedRewards.contains(tier.id)
                    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = if (unlocked) ApexEmerald.copy(alpha = 0.5f) else TextSecondary.copy(alpha = 0.2f)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                HudPill(tier.badgeLabel, if (unlocked) ApexEmerald else TextSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(tier.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                Text("${tier.requiredPoints} Season Pts · +${formatCredits(tier.creditReward.toLong())} CR", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            Button(
                                onClick = { onClaimReward(tier.id, tier.creditReward) },
                                enabled = unlocked && !claimed,
                                modifier = Modifier.height(48.dp).testTag("claim_${tier.id}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ApexEmerald, contentColor = ObsidianVoid)
                            ) {
                                Text(if (claimed) "CLAIMED" else if (unlocked) "CLAIM" else "LOCKED", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankRow(rank: Int, name: String, subtitle: String, score: String, time: String) {
    val medal = when (rank) {
        1 -> GoldMedal; 2 -> SilverMedal; 3 -> BronzeMedal; else -> ApexCyan
    }
    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = medal.copy(alpha = 0.35f)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(medal.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Text("#$rank", style = MaterialTheme.typography.labelSmall, color = medal, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(score, style = MaterialTheme.typography.labelMedium, color = medal)
                Text(time, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

// ============================================================================
// 3. ONLINE MULTIPLAYER LOBBY SCREEN
// ============================================================================
@Composable
fun MultiplayerLobbyScreen(
    profile: PlayerProfile,
    roomsState: UiState<List<MultiplayerRoom>>,
    activeRoomId: String?,
    activeRacers: List<MultiplayerRacer>,
    onCreateRoom: (String, String, WeatherType, TimeOfDay, Int) -> Unit,
    onJoinRoom: (MultiplayerRoom) -> Unit,
    onLeaveRoom: () -> Unit,
    onStartRoom: (MultiplayerRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    var roomName by remember { mutableStateOf("${profile.displayName}'s Circuit") }
    var trackId by remember { mutableStateOf("red_mesa") }

    val rooms = (roomsState as? UiState.Success)?.data ?: emptyList()
    val activeRoom = rooms.firstOrNull { it.id == activeRoomId }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Groups, contentDescription = null, tint = ApexCyan, modifier = Modifier.size(26.dp))
                Text("ONLINE MULTIPLAYER", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            }
        }

        if (activeRoom != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = ApexCyan) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            HudPill("CODE: ${activeRoom.roomCode}", ApexAmber)
                            HudPill("${activeRoom.memberUids.size}/${activeRoom.maxPlayers} RACERS", ApexCyan)
                        }
                        Text(activeRoom.roomName, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text("${GameCatalog.trackById(activeRoom.trackId).name} · ${activeRoom.weather} · ${activeRoom.timeOfDay}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        activeRacers.forEach { r ->
                            Text("• ${r.driverName} (${GameCatalog.carById(r.carId).name})", style = MaterialTheme.typography.bodyMedium, color = ApexCyan)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onStartRoom(activeRoom) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mp_start_race_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
                            ) {
                                Text(if (activeRoom.hostId == profile.userId) "LAUNCH RACE" else "ENTER RACE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                            }
                            Button(
                                onClick = onLeaveRoom,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CarbonElevated, contentColor = TextPrimary)
                            ) {
                                Text("LEAVE", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        } else {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("CREATE RACE LOBBY", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        OutlinedTextField(
                            value = roomName,
                            onValueChange = { roomName = it.take(32) },
                            label = { Text("Room Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mp_room_name_input")
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GameCatalog.tracks) { t ->
                                val sel = t.id == trackId
                                Surface(
                                    modifier = Modifier.height(48.dp).clickable { trackId = t.id },
                                    color = if (sel) ApexCyan.copy(alpha = 0.2f) else CarbonElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (sel) ApexCyan else ApexCyan.copy(alpha = 0.2f))
                                ) {
                                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                        Text(t.name, style = MaterialTheme.typography.labelSmall, color = if (sel) ApexCyan else TextPrimary)
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { onCreateRoom(roomName, trackId, WeatherType.SUNNY, TimeOfDay.SUNSET, 2) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_room_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CREATE LIVE LOBBY", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        item { Text("OPEN PUBLIC ROOMS", style = MaterialTheme.typography.labelMedium, color = TextSecondary) }

        when (roomsState) {
            UiState.Loading -> item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ApexCyan) } }
            is UiState.Error -> item { Text(roomsState.message, color = TextSecondary) }
            is UiState.Success -> if (roomsState.data.isEmpty()) {
                item { Text("No open rooms right now. Create one above to race online!", color = TextSecondary) }
            } else {
                items(roomsState.data, key = { it.id }) { room ->
                    GlassCard(modifier = Modifier.fillMaxWidth().clickable { onJoinRoom(room) }.testTag("join_room_${room.roomCode}")) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(room.roomName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("${GameCatalog.trackById(room.trackId).name} · ${room.weather} · ${room.status}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                HudPill(room.roomCode, ApexAmber)
                                Text("${room.memberUids.size}/${room.maxPlayers}", style = MaterialTheme.typography.labelSmall, color = ApexCyan)
                            }
                        }
                    }
                }
            }
        }
    }
}
