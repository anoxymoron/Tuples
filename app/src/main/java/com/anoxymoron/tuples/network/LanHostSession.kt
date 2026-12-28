package com.anoxymoron.tuples.network

import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.GameClock
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.SystemGameClock
import com.anoxymoron.tuples.core.multiplayer.ClientMessage
import com.anoxymoron.tuples.core.multiplayer.HostRoomController
import com.anoxymoron.tuples.core.multiplayer.JoinResult
import com.anoxymoron.tuples.core.multiplayer.MultiDeviceRules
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
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import java.net.InetSocketAddress
import java.net.ServerSocket

/**
 * Host-side LAN multiplayer session:
 * - Runs an embedded WebSocket server on the host device
 * - Owns the authoritative [HostRoomController]
 * - Broadcasts clock-skew-safe [RoomSnapshot] updates to all connected clients
 * - Supports local private selection in Direct Race mode and host-side actions
 */
class LanHostSession(
    private val scope: CoroutineScope,
    private val discoveryManager: LanDiscoveryManager,
    val hostClientId: String,
    hostPlayerName: String,
    initialRules: MultiDeviceRules,
    private val clock: GameClock = SystemGameClock,
) {
    private val lock = Any()
    private val controller = HostRoomController(
        hostClientId = hostClientId,
        hostPlayerName = hostPlayerName,
        initialRules = initialRules,
    )

    private val connectionsByClientId = mutableMapOf<String, WebSocket>()
    private val clientIdByConnection = mutableMapOf<WebSocket, String>()

    private var server: TuplesWebSocketServer? = null
    private var tickerJob: Job? = null
    private var lastHeartbeatBroadcastMs: Long = 0L

    private val _roomSnapshot = MutableStateFlow(controller.snapshot(clock.nowMs()))
    val roomSnapshot: StateFlow<RoomSnapshot> = _roomSnapshot.asStateFlow()

    private val _hostGameState = MutableStateFlow<GameState?>(null)
    val hostGameState: StateFlow<GameState?> = _hostGameState.asStateFlow()

    private val _localSelectedCardIds = MutableStateFlow<List<Int>>(emptyList())
    val localSelectedCardIds: StateFlow<List<Int>> = _localSelectedCardIds.asStateFlow()

    private val _boundAddress = MutableStateFlow<String?>(null)
    val boundAddress: StateFlow<String?> = _boundAddress.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var activeGameInstanceId: Long = 0L

    fun startHosting() {
        scope.launch(Dispatchers.IO) {
            val port = findAvailablePort()
            val wsServer = TuplesWebSocketServer(InetSocketAddress(port)).apply {
                isReuseAddr = true
            }
            server = wsServer
            runCatching {
                wsServer.start()
            }.onFailure { err ->
                _errorMessage.value = "Failed to start Wi-Fi host: ${err.message}"
            }
        }
    }

    fun updateRules(newRules: MultiDeviceRules) {
        val snapshot = synchronized(lock) {
            controller.updateRules(newRules, clock.nowMs())
        }
        publishSnapshot(snapshot, broadcast = true)
    }

    fun startGame() {
        val snapshot = synchronized(lock) {
            controller.startGame(clock.nowMs())
        } ?: return
        _localSelectedCardIds.value = emptyList()
        publishSnapshot(snapshot, broadcast = true)
        syncTicker()
    }

    fun restartGame() {
        val snapshot = synchronized(lock) {
            controller.restartGame(clock.nowMs())
        } ?: return
        _localSelectedCardIds.value = emptyList()
        publishSnapshot(snapshot, broadcast = true)
        syncTicker()
    }

    fun returnToLobby() {
        val snapshot = synchronized(lock) {
            controller.returnToLobby(clock.nowMs())
        }
        _localSelectedCardIds.value = emptyList()
        publishSnapshot(snapshot, broadcast = true)
        syncTicker()
    }

    fun onHostPressBuzzer() {
        handleLocalMessage(ClientMessage.PressBuzzer(hostClientId))
    }

    fun onHostCardClicked(cardId: Int) {
        val snapshot = _roomSnapshot.value
        val game = _hostGameState.value ?: return
        if (game.phase != GamePhase.PLAYING || game.isPaused) return

        if (snapshot.rules.claimMode == ClaimMode.DIRECT_RACE) {
            val hostPlayer = game.players.firstOrNull { it.id == 0 } ?: return
            if (hostPlayer.isOnCooldown(clock.nowMs())) return

            val current = _localSelectedCardIds.value
            val updated = if (cardId in current) current - cardId else current + cardId
            if (updated.size == 3) {
                _localSelectedCardIds.value = emptyList()
                handleLocalMessage(ClientMessage.SubmitDirectSet(hostClientId, updated))
            } else {
                _localSelectedCardIds.value = updated
            }
        } else {
            handleLocalMessage(ClientMessage.ToggleClaimCard(hostClientId, cardId))
        }
    }

    fun onHostPause() {
        handleLocalMessage(ClientMessage.RequestPause(hostClientId))
    }

    fun onHostResume() {
        handleLocalMessage(ClientMessage.RequestResume(hostClientId))
    }

    fun close() {
        tickerJob?.cancel()
        tickerJob = null
        discoveryManager.unregisterHostService()

        val closedPayload = MultiplayerJson.encodeServer(
            ServerMessage.RoomClosed("Host closed the room.")
        )
        val socketsToNotify = synchronized(lock) {
            val copy = connectionsByClientId.values.toList()
            connectionsByClientId.clear()
            clientIdByConnection.clear()
            copy
        }
        scope.launch(Dispatchers.IO) {
            socketsToNotify.forEach { ws ->
                runCatching {
                    if (ws.isOpen) ws.send(closedPayload)
                    ws.close()
                }
            }
            runCatching { server?.stop(500) }
            server = null
        }
    }

    private fun handleLocalMessage(message: ClientMessage) {
        val updated = synchronized(lock) {
            controller.onClientMessage(message, clock.nowMs())
        } ?: return
        publishSnapshot(updated, broadcast = true)
        syncTicker()
    }

    private fun publishSnapshot(snapshot: RoomSnapshot, broadcast: Boolean) {
        val gameState = synchronized(lock) { controller.currentGameState() }
        _roomSnapshot.value = snapshot
        _hostGameState.value = gameState

        // Prune local Direct Race selections if cards were claimed or a new game started
        val instanceId = snapshot.game?.gameInstanceId ?: 0L
        if (instanceId != activeGameInstanceId) {
            activeGameInstanceId = instanceId
            _localSelectedCardIds.value = emptyList()
        } else if (gameState != null && _localSelectedCardIds.value.isNotEmpty()) {
            val onBoardIds = gameState.cardsOnBoard.map { it.id }.toSet()
            val pruned = _localSelectedCardIds.value.filter { it in onBoardIds }
            if (pruned != _localSelectedCardIds.value) {
                _localSelectedCardIds.value = pruned
            }
        }

        if (broadcast) {
            lastHeartbeatBroadcastMs = clock.nowMs()
            broadcastMessage(ServerMessage.RoomStateUpdate(snapshot))
        }
    }

    private fun broadcastMessage(message: ServerMessage) {
        val encoded = MultiplayerJson.encodeServer(message)
        val targets = synchronized(lock) { connectionsByClientId.values.toList() }
        if (targets.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            targets.forEach { ws ->
                runCatching {
                    if (ws.isOpen) ws.send(encoded)
                }
            }
        }
    }

    private fun syncTicker() {
        val shouldTick = synchronized(lock) { controller.isPlayingUnpaused() }
        if (shouldTick) {
            if (tickerJob?.isActive != true) {
                tickerJob = scope.launch {
                    while (isActive) {
                        val fast = synchronized(lock) { controller.hasActiveTimers() }
                        delay(if (fast) 50L else 250L)

                        val now = clock.nowMs()
                        val tickResult = synchronized(lock) {
                            val transitionSnapshot = controller.onTick(now)
                            val liveGameState = controller.currentGameState()
                            val needsHeartbeat = (now - lastHeartbeatBroadcastMs) >= 2_000L
                            val heartbeatSnapshot = if (transitionSnapshot == null && needsHeartbeat) {
                                controller.snapshot(now)
                            } else {
                                null
                            }
                            Triple(transitionSnapshot, heartbeatSnapshot, liveGameState)
                        }

                        val transitionSnapshot = tickResult.first
                        val heartbeatSnapshot = tickResult.second
                        val liveGameState = tickResult.third

                        if (transitionSnapshot != null) {
                            publishSnapshot(transitionSnapshot, broadcast = true)
                        } else if (heartbeatSnapshot != null) {
                            publishSnapshot(heartbeatSnapshot, broadcast = true)
                        } else {
                            _hostGameState.value = liveGameState
                        }

                        val stillPlaying = synchronized(lock) { controller.isPlayingUnpaused() }
                        if (!stillPlaying) break
                    }
                }
            }
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun findAvailablePort(): Int {
        return runCatching {
            ServerSocket(LanNetworkUtils.DEFAULT_PORT).use { it.localPort }
        }.getOrElse {
            ServerSocket(0).use { it.localPort }
        }
    }

    private inner class TuplesWebSocketServer(address: InetSocketAddress) : WebSocketServer(address) {

        override fun onStart() {
            val actualPort = port
            val ip = LanNetworkUtils.getLocalIpv4Address() ?: "127.0.0.1"
            _boundAddress.value = "$ip:$actualPort"
            discoveryManager.registerHostService(controller.roomName, actualPort)
        }

        override fun onOpen(conn: WebSocket, handshake: ClientHandshake) = Unit

        override fun onMessage(conn: WebSocket, message: String) {
            val parsed = runCatching { MultiplayerJson.decodeClient(message) }.getOrNull() ?: return
            when (parsed) {
                is ClientMessage.JoinRoom -> {
                    val result = synchronized(lock) {
                        val res = controller.onClientJoin(parsed.clientId, parsed.playerName, clock.nowMs())
                        if (res is JoinResult.Accepted) {
                            // Replace any stale socket for a reconnecting clientId
                            val previous = connectionsByClientId.put(parsed.clientId, conn)
                            if (previous != null && previous != conn) {
                                clientIdByConnection.remove(previous)
                                runCatching { previous.close() }
                            }
                            clientIdByConnection[conn] = parsed.clientId
                        }
                        res
                    }
                    when (result) {
                        is JoinResult.Accepted -> {
                            val welcome = MultiplayerJson.encodeServer(
                                ServerMessage.Welcome(result.assignedPlayerId, result.snapshot)
                            )
                            runCatching { if (conn.isOpen) conn.send(welcome) }
                            publishSnapshot(result.snapshot, broadcast = true)
                        }

                        is JoinResult.Rejected -> {
                            val err = MultiplayerJson.encodeServer(ServerMessage.RoomError(result.reason))
                            runCatching {
                                if (conn.isOpen) conn.send(err)
                                conn.close()
                            }
                        }
                    }
                }

                else -> {
                    val updated = synchronized(lock) {
                        controller.onClientMessage(parsed, clock.nowMs())
                    }
                    if (updated != null) {
                        publishSnapshot(updated, broadcast = true)
                        syncTicker()
                    }
                }
            }
        }

        override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
            val updated = synchronized(lock) {
                val clientId = clientIdByConnection.remove(conn) ?: return@synchronized null
                if (connectionsByClientId[clientId] == conn) {
                    connectionsByClientId.remove(clientId)
                    controller.onClientDisconnected(clientId, clock.nowMs())
                } else {
                    null
                }
            }
            if (updated != null) {
                publishSnapshot(updated, broadcast = true)
            }
        }

        override fun onError(conn: WebSocket?, ex: Exception) {
            if (conn == null) {
                _errorMessage.value = "Host network error: ${ex.message}"
            }
        }
    }
}
