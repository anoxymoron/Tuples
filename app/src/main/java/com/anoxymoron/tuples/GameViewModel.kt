package com.anoxymoron.tuples

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anoxymoron.tuples.core.GameCommand
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameSession
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.LeaderboardEntry
import com.anoxymoron.tuples.core.LocalGameSession
import com.anoxymoron.tuples.core.ModeLeaderboard
import com.anoxymoron.tuples.core.multiplayer.MultiDeviceRules
import com.anoxymoron.tuples.core.multiplayer.RoomSnapshot
import com.anoxymoron.tuples.core.multiplayer.RoomStage
import com.anoxymoron.tuples.data.TuplesStorage
import com.anoxymoron.tuples.network.ClientConnectionStatus
import com.anoxymoron.tuples.network.DiscoveredLanRoom
import com.anoxymoron.tuples.network.LanClientSession
import com.anoxymoron.tuples.network.LanDiscoveryManager
import com.anoxymoron.tuples.network.LanHostSession
import com.anoxymoron.tuples.network.LanNetworkUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

sealed interface AppScreenMode {
    data object SingleDevice : AppScreenMode

    data object MultiplayerHub : AppScreenMode

    data class HostLobby(
        val snapshot: RoomSnapshot,
        val boundAddress: String?,
        val errorMessage: String?,
    ) : AppScreenMode

    data class ClientLobby(
        val hostLabel: String,
        val connectionStatus: ClientConnectionStatus,
        val snapshot: RoomSnapshot?,
        val errorMessage: String?,
    ) : AppScreenMode

    data class MultiDeviceGame(
        val isHost: Boolean,
        val myPlayerId: Int,
        val snapshot: RoomSnapshot,
        val gameState: GameState,
        val localSelectedCardIds: List<Int>,
        val connectionStatus: ClientConnectionStatus,
        val errorMessage: String?,
    ) : AppScreenMode
}

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = TuplesStorage(application)
    private val clientId = storage.getOrCreateClientId()
    private val initialConfig = storage.loadConfig()
    private val discoveryManager = LanDiscoveryManager(application)

    private val localSession: GameSession = LocalGameSession(
        scope = viewModelScope,
        initialConfig = initialConfig,
    )

    val state: StateFlow<GameState> = localSession.state

    private val _screenMode = MutableStateFlow<AppScreenMode>(AppScreenMode.SingleDevice)
    val screenMode: StateFlow<AppScreenMode> = _screenMode.asStateFlow()

    val discoveredRooms: StateFlow<List<DiscoveredLanRoom>> = discoveryManager.discoveredRooms
    val isScanningLan: StateFlow<Boolean> = discoveryManager.isScanning

    private val _hubNoticeMessage = MutableStateFlow<String?>(null)
    val hubNoticeMessage: StateFlow<String?> = _hubNoticeMessage.asStateFlow()

    private val _leaderboard = MutableStateFlow(storage.loadLeaderboard(initialConfig.playerCount))
    val leaderboard: StateFlow<List<LeaderboardEntry>> = _leaderboard.asStateFlow()

    private val _lastCompletionRank = MutableStateFlow<Int?>(null)
    val lastCompletionRank: StateFlow<Int?> = _lastCompletionRank.asStateFlow()

    private var lastRecordedSingleDeviceStartMs: Long? = null
    private var lastRecordedHostedGameId: Long? = null

    private var hostSession: LanHostSession? = null
    private var clientSession: LanClientSession? = null
    private var multiplayerObserverJob: Job? = null

    init {
        viewModelScope.launch {
            localSession.state.collect { gameState ->
                if (_screenMode.value is AppScreenMode.SingleDevice) {
                    maybeRecordSingleDeviceCompletion(gameState)
                }
            }
        }
    }

    // --- Single-device actions ---

    fun onPlayerButtonPressed(playerId: Int) {
        localSession.send(GameCommand.PressPlayerButton(playerId))
    }

    fun onCardClicked(cardId: Int) {
        localSession.send(GameCommand.ToggleCardSelection(cardId))
    }

    fun onPauseGame() {
        localSession.send(GameCommand.PauseGame())
    }

    fun onResumeGame() {
        localSession.send(GameCommand.ResumeGame)
    }

    fun onActivityPaused() {
        // Only auto-pause on background in single-device mode; in multi-device rooms,
        // any player can explicitly tap Pause without one phone's notification freezing everyone.
        if (_screenMode.value is AppScreenMode.SingleDevice) {
            localSession.send(GameCommand.PauseGame())
        }
    }

    fun onStartNewGame(config: GameConfig = state.value.config) {
        _lastCompletionRank.value = null
        localSession.send(GameCommand.StartNewGame(config))
    }

    fun onApplySettings(config: GameConfig) {
        storage.saveConfig(config)
        if (config.playerCount != state.value.config.playerCount) {
            _lastCompletionRank.value = null
            _leaderboard.value = storage.loadLeaderboard(config.playerCount)
        }
        localSession.send(GameCommand.UpdateConfig(config))
    }

    fun onClearLeaderboard() {
        val modePlayerCount = when (val mode = _screenMode.value) {
            is AppScreenMode.MultiDeviceGame -> mode.gameState.config.playerCount
            else -> state.value.config.playerCount
        }
        storage.clearLeaderboard(modePlayerCount)
        _leaderboard.value = emptyList()
        _lastCompletionRank.value = null
    }

    // --- Multi-device hub & LAN actions ---

    fun onOpenMultiplayerHub(hasLocalNetworkPermission: Boolean) {
        localSession.send(GameCommand.PauseGame())
        teardownMultiplayerSessions()
        _hubNoticeMessage.value = null
        _screenMode.value = AppScreenMode.MultiplayerHub
        if (hasLocalNetworkPermission) {
            discoveryManager.startDiscovery()
        }
    }

    fun onLocalNetworkPermissionGranted() {
        if (_screenMode.value is AppScreenMode.MultiplayerHub) {
            discoveryManager.startDiscovery()
        }
    }

    fun onRefreshLanDiscovery(hasLocalNetworkPermission: Boolean) {
        if (hasLocalNetworkPermission) {
            discoveryManager.startDiscovery()
        }
    }

    fun onDismissHubNotice() {
        _hubNoticeMessage.value = null
    }

    fun onReturnToSingleDevice() {
        discoveryManager.stopDiscovery()
        teardownMultiplayerSessions()
        _hubNoticeMessage.value = null
        _lastCompletionRank.value = null
        _leaderboard.value = storage.loadLeaderboard(state.value.config.playerCount)
        _screenMode.value = AppScreenMode.SingleDevice
    }

    fun onUpdateDeviceDisplayName(newName: String) {
        val current = state.value.config
        val updatedNames = current.playerNames.toMutableList().apply {
            while (size < GameConfig.MAX_PLAYERS) add("Player ${size + 1}")
            this[0] = newName.take(18)
        }
        val updated = current.copy(playerNames = updatedNames)
        storage.saveConfig(updated)
        localSession.send(GameCommand.UpdateConfig(updated))
    }

    fun onStartHostingLan() {
        discoveryManager.stopDiscovery()
        teardownMultiplayerSessions()
        _lastCompletionRank.value = null

        val cfg = state.value.config
        val hostName = cfg.nameForPlayer(0)
        val initialRules = MultiDeviceRules(
            claimDurationSeconds = cfg.claimDurationSeconds,
            invalidClaimPenalty = cfg.invalidClaimPenalty,
            cooldownSeconds = cfg.cooldownSeconds,
        )

        val session = LanHostSession(
            scope = viewModelScope,
            discoveryManager = discoveryManager,
            hostClientId = clientId,
            hostPlayerName = hostName,
            initialRules = initialRules,
        )
        hostSession = session
        session.startHosting()

        multiplayerObserverJob = viewModelScope.launch {
            combine(
                session.roomSnapshot,
                session.hostGameState,
                session.localSelectedCardIds,
                session.boundAddress,
                session.errorMessage,
            ) { snapshot, gameState, localSelected, address, error ->
                if (snapshot.stage == RoomStage.IN_GAME && gameState != null) {
                    maybeRecordHostedMultiDeviceCompletion(snapshot, gameState)
                    AppScreenMode.MultiDeviceGame(
                        isHost = true,
                        myPlayerId = 0,
                        snapshot = snapshot,
                        gameState = gameState,
                        localSelectedCardIds = localSelected,
                        connectionStatus = ClientConnectionStatus.CONNECTED,
                        errorMessage = error,
                    )
                } else {
                    AppScreenMode.HostLobby(
                        snapshot = snapshot,
                        boundAddress = address,
                        errorMessage = error,
                    )
                }
            }.collect { mode ->
                _screenMode.value = mode
            }
        }
    }

    fun onJoinDiscoveredLanRoom(room: DiscoveredLanRoom) {
        onJoinManualLanAddress("${room.hostAddress}:${room.port}", displayLabel = room.displayName)
    }

    fun onJoinManualLanAddress(rawAddress: String, displayLabel: String? = null) {
        val trimmed = rawAddress.trim()
        if (trimmed.isEmpty()) return

        val parts = trimmed.split(":")
        val host = parts[0].trim()
        val port = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: LanNetworkUtils.DEFAULT_PORT
        if (host.isEmpty() || port !in 1..65535) return

        discoveryManager.stopDiscovery()
        teardownMultiplayerSessions()
        _lastCompletionRank.value = null

        val playerName = state.value.config.nameForPlayer(0)
        val label = displayLabel ?: "$host:$port"
        val session = LanClientSession(
            scope = viewModelScope,
            clientId = clientId,
            playerName = playerName,
            hostAddress = host,
            port = port,
        )
        clientSession = session
        session.connect()

        multiplayerObserverJob = viewModelScope.launch {
            launch {
                session.roomClosedReason.collect { reason ->
                    if (reason != null) {
                        handleHostClosedRoom(reason)
                    }
                }
            }
            combine(
                session.connectionStatus,
                session.assignedPlayerId,
                session.roomSnapshot,
                session.gameState,
                session.localSelectedCardIds,
                session.errorMessage,
            ) { values ->
                val status = values[0] as ClientConnectionStatus
                val myId = values[1] as Int?
                val snapshot = values[2] as RoomSnapshot?
                val gameState = values[3] as GameState?
                @Suppress("UNCHECKED_CAST")
                val localSelected = values[4] as List<Int>
                val error = values[5] as String?

                if (snapshot != null && snapshot.stage == RoomStage.IN_GAME && gameState != null && myId != null) {
                    AppScreenMode.MultiDeviceGame(
                        isHost = false,
                        myPlayerId = myId,
                        snapshot = snapshot,
                        gameState = gameState,
                        localSelectedCardIds = localSelected,
                        connectionStatus = status,
                        errorMessage = error,
                    )
                } else {
                    AppScreenMode.ClientLobby(
                        hostLabel = label,
                        connectionStatus = status,
                        snapshot = snapshot,
                        errorMessage = error,
                    )
                }
            }.collect { mode ->
                _screenMode.value = mode
            }
        }
    }

    fun onHostUpdateRules(rules: MultiDeviceRules) {
        hostSession?.updateRules(rules)
    }

    fun onHostStartMultiDeviceGame() {
        _lastCompletionRank.value = null
        val participantCount = hostSession?.roomSnapshot?.value?.participants?.size ?: return
        if (participantCount >= 2) {
            _leaderboard.value = storage.loadLeaderboard(participantCount)
            hostSession?.startGame()
        }
    }

    fun onHostRestartMultiDeviceGame() {
        _lastCompletionRank.value = null
        hostSession?.restartGame()
    }

    fun onHostReturnToLobby() {
        _lastCompletionRank.value = null
        hostSession?.returnToLobby()
    }

    fun onMultiDeviceBuzzerPressed() {
        hostSession?.onHostPressBuzzer()
        clientSession?.onPressBuzzer()
    }

    fun onMultiDeviceCardClicked(cardId: Int) {
        hostSession?.onHostCardClicked(cardId)
        clientSession?.onCardClicked(cardId)
    }

    fun onMultiDevicePause() {
        hostSession?.onHostPause()
        clientSession?.onRequestPause()
    }

    fun onMultiDeviceResume() {
        hostSession?.onHostResume()
        clientSession?.onRequestResume()
    }

    fun onLeaveMultiplayerSession(hasLocalNetworkPermission: Boolean) {
        teardownMultiplayerSessions()
        _lastCompletionRank.value = null
        _hubNoticeMessage.value = null
        _screenMode.value = AppScreenMode.MultiplayerHub
        if (hasLocalNetworkPermission) {
            discoveryManager.startDiscovery()
        }
    }

    private fun handleHostClosedRoom(reason: String) {
        teardownMultiplayerSessions()
        _lastCompletionRank.value = null
        _hubNoticeMessage.value = reason
        _screenMode.value = AppScreenMode.MultiplayerHub
        discoveryManager.startDiscovery()
    }

    private fun teardownMultiplayerSessions() {
        multiplayerObserverJob?.cancel()
        multiplayerObserverJob = null
        hostSession?.close()
        hostSession = null
        clientSession?.close()
        clientSession = null
    }

    private fun maybeRecordSingleDeviceCompletion(gameState: GameState) {
        if (gameState.phase != GamePhase.FINISHED) return
        if (lastRecordedSingleDeviceStartMs == gameState.gameStartedAtMs) return

        val finishedAtMs = gameState.gameFinishedAtMs ?: return
        val elapsedMs = gameState.elapsedMs(finishedAtMs)
        val playerCount = gameState.config.playerCount
        val playerNames = gameState.players.map { it.name }.ifEmpty {
            List(playerCount) { idx -> gameState.config.nameForPlayer(idx) }
        }

        lastRecordedSingleDeviceStartMs = gameState.gameStartedAtMs
        recordHostedLeaderboardEntry(playerCount, playerNames, elapsedMs, finishedAtMs)
    }

    private fun maybeRecordHostedMultiDeviceCompletion(
        snapshot: RoomSnapshot,
        gameState: GameState,
    ) {
        if (gameState.phase != GamePhase.FINISHED) return
        val instanceId = snapshot.game?.gameInstanceId ?: return
        if (lastRecordedHostedGameId == instanceId) return

        val finishedAtMs = gameState.gameFinishedAtMs ?: return
        val elapsedMs = gameState.elapsedMs(finishedAtMs)
        val playerCount = gameState.players.size
            .coerceIn(GameConfig.MIN_PLAYERS, GameConfig.MAX_PLAYERS)
        val playerNames = gameState.players.map { it.name }

        lastRecordedHostedGameId = instanceId
        recordHostedLeaderboardEntry(playerCount, playerNames, elapsedMs, finishedAtMs)
    }

    private fun recordHostedLeaderboardEntry(
        playerCount: Int,
        playerNames: List<String>,
        elapsedMs: Long,
        finishedAtMs: Long,
    ) {
        val entry = LeaderboardEntry(
            id = finishedAtMs,
            playerNames = playerNames,
            elapsedMs = elapsedMs,
            recordedAtMs = finishedAtMs,
        )
        val currentEntries = storage.loadLeaderboard(playerCount)
        val (updatedList, rank) = ModeLeaderboard.record(currentEntries, entry)
        _leaderboard.value = updatedList
        _lastCompletionRank.value = rank
        storage.saveLeaderboard(playerCount, updatedList)
    }

    override fun onCleared() {
        teardownMultiplayerSessions()
        discoveryManager.release()
        localSession.close()
    }
}
