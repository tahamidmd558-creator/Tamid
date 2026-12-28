package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ApexRepository
import com.example.data.signOutUser
import com.example.model.PlayerProfile
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CareerScreen
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaderboardTournamentsScreen
import com.example.ui.screens.RaceScreen
import com.example.ui.screens.TrackSetupScreen
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexVelocityTheme
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.MidnightAsphalt
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ApexViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class ApexDestination(val label: String, val icon: ImageVector) {
    HOME("Hub", Icons.Filled.Home),
    GARAGE("Garage", Icons.Filled.DirectionsCar),
    TRACKS("Race", Icons.Filled.Map),
    CAREER("Career", Icons.Filled.Flag),
    EVENTS("Ranks", Icons.Filled.EmojiEvents),
    ACTIVE_RACE("Racing", Icons.Filled.Flag)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexVelocityTheme {
                ApexAppRoot()
            }
        }
    }
}

@Composable
private fun ApexAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val vm: ApexViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        ApexViewModel(
                            repository = ApexRepository(db),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName ?: "ApexDriver"
                        )
                    }
                }
            )
            MainGameShell(vm = vm)
        }
    }
}

@Composable
private fun MainGameShell(vm: ApexViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val playerState by vm.playerState.collectAsStateWithLifecycle()
    val leaderboardState by vm.leaderboardState.collectAsStateWithLifecycle()
    val selectedTournamentId by vm.selectedTournamentId.collectAsStateWithLifecycle()
    val tournamentEntriesState by vm.tournamentEntriesState.collectAsStateWithLifecycle()
    val activeRaceConfig by vm.activeRaceConfig.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()

    var destination by remember { mutableStateOf(ApexDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearMessage()
        }
    }

    val profile = (playerState as? UiState.Success)?.data ?: PlayerProfile(userId = vm.currentUserId)

    // Full-bleed race screen bypasses bottom bar & scaffold chrome
    if (destination == ApexDestination.ACTIVE_RACE) {
        RaceScreen(
            config = activeRaceConfig,
            profile = profile,
            remoteRacers = emptyList(),
            onSyncTelemetry = { _, _, _, _, _, _, _ -> },
            onRaceFinished = { res -> vm.recordRaceResult(res) },
            onChangeControlMode = { vm.setControlMode(it) },
            onExit = { destination = ApexDestination.HOME }
        )
        return
    }

    if (destination != ApexDestination.HOME) {
        BackHandler { destination = ApexDestination.HOME }
    }

    val bottomTabs = remember {
        listOf(
            ApexDestination.HOME,
            ApexDestination.GARAGE,
            ApexDestination.TRACKS,
            ApexDestination.CAREER,
            ApexDestination.EVENTS
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ObsidianVoid, MidnightAsphalt))
            ),
        containerColor = MidnightAsphalt,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = ObsidianVoid,
                contentColor = TextPrimary,
                windowInsets = WindowInsets.navigationBars
            ) {
                bottomTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = destination == tab,
                        onClick = { destination = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ObsidianVoid,
                            selectedTextColor = ApexCyan,
                            indicatorColor = ApexCyan,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (playerState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ApexCyan)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = (playerState as UiState.Error).message,
                        color = TextSecondary
                    )
                }
                is UiState.Success -> {
                    val liveProfile = (playerState as UiState.Success).data
                    when (destination) {
                        ApexDestination.HOME -> HomeScreen(
                            profile = liveProfile,
                            onQuickRace = { cfg ->
                                vm.setRaceConfig(cfg)
                                destination = ApexDestination.ACTIVE_RACE
                            },
                            onOpenGarage = { destination = ApexDestination.GARAGE },
                            onOpenTracks = { destination = ApexDestination.TRACKS },
                            onOpenCareer = { destination = ApexDestination.CAREER },
                            onOpenTournaments = { destination = ApexDestination.EVENTS },
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                        ApexDestination.GARAGE -> GarageScreen(
                            profile = liveProfile,
                            onSelectCar = { vm.selectCar(it) },
                            onBuyCar = { vm.purchaseCar(it) },
                            onUpgradeStat = { carId, stat -> vm.upgradeStat(carId, stat) },
                            onSetPaint = { p, a -> vm.setPaint(p, a) }
                        )
                        ApexDestination.TRACKS -> TrackSetupScreen(
                            profile = liveProfile,
                            onUpdateControlMode = { vm.setControlMode(it) },
                            onLaunchRace = { cfg ->
                                vm.setRaceConfig(cfg)
                                destination = ApexDestination.ACTIVE_RACE
                            }
                        )
                        ApexDestination.CAREER -> CareerScreen(
                            profile = liveProfile,
                            onLaunchEvent = { cfg ->
                                vm.setRaceConfig(cfg)
                                destination = ApexDestination.ACTIVE_RACE
                            }
                        )
                        ApexDestination.EVENTS -> LeaderboardTournamentsScreen(
                            profile = liveProfile,
                            leaderboardState = leaderboardState,
                            selectedTournamentId = selectedTournamentId,
                            tournamentEntriesState = tournamentEntriesState,
                            onSelectTournament = { vm.selectTournament(it) },
                            onClaimReward = { id, cr -> vm.claimSeasonalReward(id, cr) },
                            onLaunchTournament = { cfg ->
                                vm.setRaceConfig(cfg)
                                destination = ApexDestination.ACTIVE_RACE
                            }
                        )
                        ApexDestination.ACTIVE_RACE -> Unit
                    }
                }
            }
        }
    }
}
