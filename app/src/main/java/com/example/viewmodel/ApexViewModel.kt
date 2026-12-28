package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApexRepository
import com.example.model.CURRENT_SEASON_ID
import com.example.model.ControlMode
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.LeaderboardEntry
import com.example.model.MultiplayerRacer
import com.example.model.MultiplayerRoom
import com.example.model.PlayerProfile
import com.example.model.RaceConfig
import com.example.model.RaceResult
import com.example.model.TimeOfDay
import com.example.model.TournamentEntry
import com.example.model.UiState
import com.example.model.UpgradeStat
import com.example.model.WeatherType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ApexViewModel(
    private val repository: ApexRepository,
    val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _activeRaceConfig = MutableStateFlow(RaceConfig())
    val activeRaceConfig: StateFlow<RaceConfig> = _activeRaceConfig.asStateFlow()

    private val _selectedTournamentId = MutableStateFlow(GameCatalog.tournaments.first().id)
    val selectedTournamentId: StateFlow<String> = _selectedTournamentId.asStateFlow()

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    val playerState: StateFlow<UiState<PlayerProfile>> = repository.observePlayerProfile(currentUserId)
        .map<PlayerProfile?, UiState<PlayerProfile>> { profile ->
            UiState.Success(profile ?: PlayerProfile(userId = currentUserId, displayName = initialDisplayName))
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing player profile", fsError ?: error)
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load driver profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = repository.observeLeaderboard(CURRENT_SEASON_ID)
        .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing leaderboard", fsError ?: error)
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load leaderboard"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val tournamentEntriesState: StateFlow<UiState<List<TournamentEntry>>> = _selectedTournamentId
        .flatMapLatest { tId -> repository.observeTournamentEntries(tId) }
        .map<List<TournamentEntry>, UiState<List<TournamentEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing tournament", fsError ?: error)
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load tournament"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val roomsState: StateFlow<UiState<List<MultiplayerRoom>>> = repository.observeMultiplayerRooms()
        .map<List<MultiplayerRoom>, UiState<List<MultiplayerRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing rooms", fsError ?: error)
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load multiplayer rooms"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val activeRoomRacers: StateFlow<List<MultiplayerRacer>> = _activeRoomId
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeRoomRacers(roomId)
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            repository.ensurePlayerProfile(initialDisplayName)
        }
    }

    fun currentProfile(): PlayerProfile =
        (playerState.value as? UiState.Success)?.data ?: PlayerProfile(userId = currentUserId)

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun setRaceConfig(config: RaceConfig) {
        _activeRaceConfig.value = config
    }

    fun selectTournament(tournamentId: String) {
        _selectedTournamentId.value = tournamentId
    }

    fun selectCar(carId: String) {
        val spec = GameCatalog.carById(carId)
        viewModelScope.launch {
            repository.selectCar(carId, spec.defaultPaintHex, spec.defaultAccentHex)
                .onFailure { _statusMessage.value = it.message }
        }
    }

    fun purchaseCar(carId: String) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.purchaseCar(profile, carId)
                .onSuccess { _statusMessage.value = "Unlocked ${GameCatalog.carById(carId).name}!" }
                .onFailure { _statusMessage.value = it.message ?: "Purchase failed" }
        }
    }

    fun upgradeStat(carId: String, stat: UpgradeStat) {
        val profile = currentProfile()
        val cur = profile.upgradesFor(carId)
        val cost = cur.costFor(stat)
        if (cost == 0) return
        if (profile.credits < cost) {
            _statusMessage.value = "Need ${cost} CR for ${stat.label} upgrade"
            return
        }
        viewModelScope.launch {
            repository.upgradeCarStat(profile, carId, cur.upgraded(stat), cost)
                .onSuccess { _statusMessage.value = "${stat.label} upgraded to LV ${cur.levelOf(stat) + 1}" }
                .onFailure { _statusMessage.value = it.message ?: "Upgrade failed" }
        }
    }

    fun setPaint(paintHex: String, accentHex: String) {
        viewModelScope.launch {
            repository.updateCustomization(paintHex, accentHex)
        }
    }

    fun setControlMode(mode: ControlMode) {
        viewModelScope.launch {
            repository.updateControlMode(mode)
        }
    }

    fun claimSeasonalReward(rewardId: String, credits: Int) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.claimSeasonalReward(profile, rewardId, credits)
                .onSuccess { _statusMessage.value = "Claimed +$credits CR reward!" }
                .onFailure { _statusMessage.value = it.message }
        }
    }

    fun recordRaceResult(result: RaceResult) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.recordRaceResult(profile, result)
                .onFailure { _statusMessage.value = it.message }
        }
    }

    fun createRoom(
        roomName: String,
        trackId: String,
        weather: WeatherType,
        timeOfDay: TimeOfDay,
        laps: Int
    ) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.createMultiplayerRoom(profile, roomName, trackId, weather, timeOfDay, laps)
                .onSuccess { roomId ->
                    _activeRoomId.value = roomId
                    _statusMessage.value = "Room created! Share code with friends."
                }
                .onFailure { _statusMessage.value = it.message ?: "Failed to create room" }
        }
    }

    fun joinRoom(room: MultiplayerRoom) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.joinMultiplayerRoom(room, profile)
                .onSuccess { _activeRoomId.value = room.id }
                .onFailure { _statusMessage.value = it.message ?: "Failed to join room" }
        }
    }

    fun leaveActiveRoom() {
        _activeRoomId.value = null
    }

    fun startMultiplayerRace(room: MultiplayerRoom, onLaunch: (RaceConfig) -> Unit) {
        viewModelScope.launch {
            repository.startMultiplayerRoom(room.id)
                .onSuccess {
                    val cfg = RaceConfig(
                        mode = GameMode.MULTIPLAYER,
                        trackId = room.trackId,
                        weather = WeatherType.safeParse(room.weather),
                        timeOfDay = TimeOfDay.safeParse(room.timeOfDay),
                        laps = room.laps.toInt().coerceIn(1, 5),
                        aiCount = 0,
                        multiplayerRoomId = room.id
                    )
                    _activeRaceConfig.value = cfg
                    onLaunch(cfg)
                }
                .onFailure { _statusMessage.value = it.message ?: "Failed to start race" }
        }
    }

    fun syncMultiplayerTelemetry(
        roomId: String,
        progress: Double,
        lateralOffset: Double,
        lap: Int,
        speedKmh: Int,
        finished: Boolean,
        finishTimeMs: Long
    ) {
        val profile = currentProfile()
        viewModelScope.launch {
            repository.upsertRacerTelemetry(
                roomId = roomId,
                profile = profile,
                progress = progress,
                lateralOffset = lateralOffset,
                lap = lap,
                speedKmh = speedKmh,
                finished = finished,
                finishTimeMs = finishTimeMs
            )
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "ApexVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
