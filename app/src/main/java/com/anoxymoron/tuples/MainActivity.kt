package com.anoxymoron.tuples

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anoxymoron.tuples.ui.ClientLobbyScreen
import com.anoxymoron.tuples.ui.GameScreen
import com.anoxymoron.tuples.ui.HostLobbyScreen
import com.anoxymoron.tuples.ui.MultiDeviceGameScreen
import com.anoxymoron.tuples.ui.MultiplayerHubScreen
import com.anoxymoron.tuples.ui.theme.TuplesTheme

class MainActivity : ComponentActivity() {

    private fun hasLocalNetworkPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent Android's Recents / app-switcher from snapshotting the live card board
        // while still allowing normal user screenshots.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            TuplesTheme {
                val viewModel: GameViewModel = viewModel()
                val screenMode by viewModel.screenMode.collectAsStateWithLifecycle()
                val localState by viewModel.state.collectAsStateWithLifecycle()
                val leaderboard by viewModel.leaderboard.collectAsStateWithLifecycle()
                val lastCompletionRank by viewModel.lastCompletionRank.collectAsStateWithLifecycle()
                val discoveredRooms by viewModel.discoveredRooms.collectAsStateWithLifecycle()
                val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
                val hubNoticeMessage by viewModel.hubNoticeMessage.collectAsStateWithLifecycle()

                var localNetworkGranted by remember { mutableStateOf(hasLocalNetworkPermission()) }

                val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    localNetworkGranted = granted || hasLocalNetworkPermission()
                    if (localNetworkGranted) {
                        viewModel.onLocalNetworkPermissionGranted()
                    }
                }

                // Auto-pause single-device games whenever the activity leaves the foreground;
                // also refresh permission status on resume in case it changed in System Settings.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, viewModel) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_PAUSE -> viewModel.onActivityPaused()
                            Lifecycle.Event.ON_RESUME -> {
                                val nowGranted = hasLocalNetworkPermission()
                                if (nowGranted && !localNetworkGranted) {
                                    localNetworkGranted = true
                                    viewModel.onLocalNetworkPermissionGranted()
                                } else {
                                    localNetworkGranted = nowGranted
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                when (val mode = screenMode) {
                    AppScreenMode.SingleDevice -> {
                        GameScreen(
                            state = localState,
                            leaderboard = leaderboard,
                            lastCompletionRank = lastCompletionRank,
                            onPlayerButtonPressed = viewModel::onPlayerButtonPressed,
                            onCardClicked = viewModel::onCardClicked,
                            onPauseGame = viewModel::onPauseGame,
                            onResumeGame = viewModel::onResumeGame,
                            onStartNewGame = viewModel::onStartNewGame,
                            onApplySettings = viewModel::onApplySettings,
                            onClearLeaderboard = viewModel::onClearLeaderboard,
                            onOpenMultiplayer = {
                                val granted = hasLocalNetworkPermission()
                                localNetworkGranted = granted
                                viewModel.onOpenMultiplayerHub(granted)
                                if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                                    localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                                }
                            },
                        )
                    }

                    AppScreenMode.MultiplayerHub -> {
                        MultiplayerHubScreen(
                            devicePlayerName = localState.config.nameForPlayer(0),
                            discoveredRooms = discoveredRooms,
                            isScanning = isScanningLan,
                            needsLocalNetworkPermission = !localNetworkGranted,
                            hubNoticeMessage = hubNoticeMessage,
                            onRequestLocalNetworkPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                                    localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                                }
                            },
                            onDismissNotice = viewModel::onDismissHubNotice,
                            onUpdateDisplayName = viewModel::onUpdateDeviceDisplayName,
                            onHostLocalWifi = viewModel::onStartHostingLan,
                            onJoinDiscoveredRoom = viewModel::onJoinDiscoveredLanRoom,
                            onJoinManualAddress = viewModel::onJoinManualLanAddress,
                            onRefreshDiscovery = { viewModel.onRefreshLanDiscovery(localNetworkGranted) },
                            onBackToSingleDevice = viewModel::onReturnToSingleDevice,
                        )
                    }

                    is AppScreenMode.HostLobby -> {
                        HostLobbyScreen(
                            snapshot = mode.snapshot,
                            boundAddress = mode.boundAddress,
                            errorMessage = mode.errorMessage,
                            onUpdateRules = viewModel::onHostUpdateRules,
                            onStartGame = viewModel::onHostStartMultiDeviceGame,
                            onCloseRoom = { viewModel.onLeaveMultiplayerSession(localNetworkGranted) },
                        )
                    }

                    is AppScreenMode.ClientLobby -> {
                        ClientLobbyScreen(
                            hostLabel = mode.hostLabel,
                            connectionStatus = mode.connectionStatus,
                            snapshot = mode.snapshot,
                            errorMessage = mode.errorMessage,
                            onLeave = { viewModel.onLeaveMultiplayerSession(localNetworkGranted) },
                        )
                    }

                    is AppScreenMode.MultiDeviceGame -> {
                        MultiDeviceGameScreen(
                            isHost = mode.isHost,
                            myPlayerId = mode.myPlayerId,
                            snapshot = mode.snapshot,
                            state = mode.gameState,
                            localSelectedCardIds = mode.localSelectedCardIds,
                            connectionStatus = mode.connectionStatus,
                            errorMessage = mode.errorMessage,
                            leaderboard = leaderboard,
                            lastCompletionRank = lastCompletionRank,
                            onPressBuzzer = viewModel::onMultiDeviceBuzzerPressed,
                            onCardClicked = viewModel::onMultiDeviceCardClicked,
                            onPauseGame = viewModel::onMultiDevicePause,
                            onResumeGame = viewModel::onMultiDeviceResume,
                            onHostRestartGame = viewModel::onHostRestartMultiDeviceGame,
                            onHostReturnToLobby = viewModel::onHostReturnToLobby,
                            onLeaveRoom = { viewModel.onLeaveMultiplayerSession(localNetworkGranted) },
                            onClearLeaderboard = viewModel::onClearLeaderboard,
                        )
                    }
                }
            }
        }
    }
}
