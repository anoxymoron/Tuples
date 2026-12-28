package com.anoxymoron.tuples.network

import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.GameClock
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.SystemGameClock
import com.anoxymoron.tuples.core.multiplayer.ClientMessage
import com.anoxymoron.tuples.core.multiplayer.MultiplayerJson
import com.anoxymoron.tuples.core.multiplayer.RoomSnapshot
import com.anoxymoron.tuples.core.multiplayer.ServerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import java.net.URI

enum class ClientConnectionStatus {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
}

/**
 * Client-side LAN multiplayer session:
 * - Connects to a host device over WebSocket
 * - Automatically reconnects with the persistent [clientId] if Wi-Fi drops briefly
 * - Anchors authoritative [RoomSnapshot] durations to the local clock for smooth timers
 * - Tracks private card selections locally in Direct Race mode
 */
class LanClientSession(
    private val scope: CoroutineScope,
    val clientId: String,
    private val playerName: String,
    private val hostAddress: String,
    private val port: Int,
    private val clock: GameClock = SystemGameClock,
) {
    private val _connectionStatus = MutableStateFlow(ClientConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<ClientConnectionStatus> = _connectionStatus.asStateFlow()

    private val _assignedPlayerId = MutableStateFlow<Int?>(null)
    val assignedPlayerId: StateFlow<Int?> = _assignedPlayerId.asStateFlow()

    private val _roomSnapshot = MutableStateFlow<RoomSnapshot?>(null)
    val roomSnapshot: StateFlow<RoomSnapshot?> = _roomSnapshot.asStateFlow()

    private val _gameState = MutableStateFlow<GameState?>(null)
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()

    private val _localSelectedCardIds = MutableStateFlow<List<Int>>(emptyList())
    val localSelectedCardIds: StateFlow<List<Int>> = _localSelectedCardIds.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _roomClosedReason = MutableStateFlow<String?>(null)
    val roomClosedReason: StateFlow<String?> = _roomClosedReason.asStateFlow()

    private var socket: TuplesWebSocketClient? = null
    private var localTickerJob: Job? = null
    private var reconnectJob: Job? = null
    @Volatile private var closedByUser = false
    @Volatile private var closedByHost = false
    private var activeGameInstanceId: Long = 0L

    fun connect() {
        closedByUser = false
        closedByHost = false
        openSocket(isReconnect = false)
    }

    fun onPressBuzzer() {
        sendClientMessage(ClientMessage.PressBuzzer(clientId))
    }

    fun onCardClicked(cardId: Int) {
        val snapshot = _roomSnapshot.value ?: return
        val state = _gameState.value ?: return
        val myPlayerId = _assignedPlayerId.value ?: return
        if (state.phase != GamePhase.PLAYING || state.isPaused) return

        if (snapshot.rules.claimMode == ClaimMode.DIRECT_RACE) {
            val myPlayer = state.players.firstOrNull { it.id == myPlayerId } ?: return
            if (myPlayer.isOnCooldown(clock.nowMs())) return

            val current = _localSelectedCardIds.value
            val updated = if (cardId in current) current - cardId else current + cardId
            if (updated.size == 3) {
                _localSelectedCardIds.value = emptyList()
                sendClientMessage(ClientMessage.SubmitDirectSet(clientId, updated))
            } else {
                _localSelectedCardIds.value = updated
            }
        } else {
            sendClientMessage(ClientMessage.ToggleClaimCard(clientId, cardId))
        }
    }

    fun onRequestPause() {
        sendClientMessage(ClientMessage.RequestPause(clientId))
    }

    fun onRequestResume() {
        sendClientMessage(ClientMessage.RequestResume(clientId))
    }

    fun close() {
        closedByUser = true
        reconnectJob?.cancel()
        reconnectJob = null
        localTickerJob?.cancel()
        localTickerJob = null
        val ws = socket
        socket = null
        _connectionStatus.value = ClientConnectionStatus.DISCONNECTED
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (ws?.isOpen == true) {
                    ws.send(MultiplayerJson.encodeClient(ClientMessage.LeaveRoom(clientId)))
                }
                ws?.close()
            }
        }
    }

    private fun openSocket(isReconnect: Boolean) {
        _connectionStatus.value = if (isReconnect) {
            ClientConnectionStatus.RECONNECTING
        } else {
            ClientConnectionStatus.CONNECTING
        }
        val uri = URI("ws://$hostAddress:$port")
        val client = TuplesWebSocketClient(uri)
        socket = client
        scope.launch(Dispatchers.IO) {
            runCatching { client.connect() }.onFailure { err ->
                _errorMessage.value = "Could not connect to $hostAddress:$port (${err.message})"
                scheduleReconnect()
            }
        }
    }

    private fun sendClientMessage(message: ClientMessage) {
        val encoded = MultiplayerJson.encodeClient(message)
        val ws = socket ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (ws.isOpen) ws.send(encoded)
            }
        }
    }

    private fun applySnapshot(snapshot: RoomSnapshot) {
        val now = clock.nowMs()
        _roomSnapshot.value = snapshot

        val gameDto = snapshot.game
        if (gameDto == null) {
            _gameState.value = null
            _localSelectedCardIds.value = emptyList()
            localTickerJob?.cancel()
            localTickerJob = null
            return
        }

        val mapped = gameDto.toLocalGameState(snapshot.rules, localNowMs = now)
        _gameState.value = mapped

        if (gameDto.gameInstanceId != activeGameInstanceId) {
            activeGameInstanceId = gameDto.gameInstanceId
            _localSelectedCardIds.value = emptyList()
        } else if (_localSelectedCardIds.value.isNotEmpty()) {
            val boardIds = mapped.cardsOnBoard.map { it.id }.toSet()
            val pruned = _localSelectedCardIds.value.filter { it in boardIds }
            if (pruned != _localSelectedCardIds.value) {
                _localSelectedCardIds.value = pruned
            }
        }

        syncLocalTicker(mapped)
    }

    private fun syncLocalTicker(state: GameState) {
        val shouldTick = state.phase == GamePhase.PLAYING && !state.isPaused
        if (shouldTick) {
            if (localTickerJob?.isActive != true) {
                localTickerJob = scope.launch {
                    while (isActive) {
                        val current = _gameState.value ?: break
                        if (current.phase != GamePhase.PLAYING || current.isPaused) break
                        delay(if (current.hasActiveTimers()) 50L else 250L)
                        val latest = _gameState.value ?: break
                        if (latest.phase == GamePhase.PLAYING && !latest.isPaused) {
                            _gameState.value = latest.copy(nowMs = clock.nowMs())
                        }
                    }
                }
            }
        } else {
            localTickerJob?.cancel()
            localTickerJob = null
        }
    }

    private fun scheduleReconnect() {
        if (closedByUser || closedByHost) return
        if (reconnectJob?.isActive == true) return
        _connectionStatus.value = ClientConnectionStatus.RECONNECTING
        reconnectJob = scope.launch {
            val delays = listOf(1_000L, 2_000L, 3_000L, 5_000L, 5_000L, 5_000L)
            for (waitMs in delays) {
                if (closedByUser || closedByHost) return@launch
                delay(waitMs)
                if (_connectionStatus.value == ClientConnectionStatus.CONNECTED) return@launch
                openSocket(isReconnect = true)
            }
            if (_connectionStatus.value != ClientConnectionStatus.CONNECTED && !closedByUser) {
                _connectionStatus.value = ClientConnectionStatus.DISCONNECTED
                _errorMessage.value = "Lost connection to host."
            }
        }
    }

    private inner class TuplesWebSocketClient(uri: URI) : WebSocketClient(uri) {

        override fun onOpen(handshakedata: ServerHandshake) {
            reconnectJob?.cancel()
            reconnectJob = null
            _errorMessage.value = null
            _connectionStatus.value = ClientConnectionStatus.CONNECTED
            sendClientMessage(ClientMessage.JoinRoom(clientId = clientId, playerName = playerName))
        }

        override fun onMessage(message: String) {
            val parsed = runCatching { MultiplayerJson.decodeServer(message) }.getOrNull() ?: return
            when (parsed) {
                is ServerMessage.Welcome -> {
                    _assignedPlayerId.value = parsed.assignedPlayerId
                    _errorMessage.value = null
                    applySnapshot(parsed.snapshot)
                }

                is ServerMessage.RoomStateUpdate -> {
                    applySnapshot(parsed.snapshot)
                }

                is ServerMessage.RoomError -> {
                    closedByHost = true
                    _errorMessage.value = parsed.message
                    _connectionStatus.value = ClientConnectionStatus.DISCONNECTED
                }

                is ServerMessage.RoomClosed -> {
                    closedByHost = true
                    _roomClosedReason.value = parsed.reason
                    _connectionStatus.value = ClientConnectionStatus.DISCONNECTED
                }
            }
        }

        override fun onClose(code: Int, reason: String, remote: Boolean) {
            if (!closedByUser && !closedByHost) {
                scheduleReconnect()
            }
        }

        override fun onError(ex: Exception) {
            if (!closedByUser && !closedByHost) {
                _errorMessage.value = "Connection issue: ${ex.message ?: "unable to reach host"}"
            }
        }
    }
}
