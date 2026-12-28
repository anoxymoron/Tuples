package com.anoxymoron.tuples.core.multiplayer

import com.anoxymoron.tuples.core.GameCommand
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.SetGameEngine

sealed interface JoinResult {
    data class Accepted(val assignedPlayerId: Int, val snapshot: RoomSnapshot) : JoinResult
    data class Rejected(val reason: String) : JoinResult
}

/**
 * Pure-Kotlin authoritative room and match coordinator for multi-device play.
 * Transport-agnostic: works identically behind LAN WebSockets or a future Firebase transport.
 */
class HostRoomController(
    val hostClientId: String,
    hostPlayerName: String,
    val roomName: String = "${hostPlayerName.trim().ifEmpty { "Host" }}'s Room",
    initialRules: MultiDeviceRules = MultiDeviceRules(),
) {
    private val participants = mutableListOf(
        RoomParticipant(
            playerId = 0,
            clientId = hostClientId,
            name = hostPlayerName.trim().ifEmpty { "Player 1" },
            isHost = true,
            isConnected = true,
        )
    )

    private var stage: RoomStage = RoomStage.LOBBY
    private var rules: MultiDeviceRules = initialRules
    private var engine: SetGameEngine? = null
    private var gameInstanceId: Long = 0L
    private var revision: Long = 1L

    fun currentGameState(): GameState? = engine?.state

    fun snapshot(nowMs: Long): RoomSnapshot {
        val currentEngine = engine
        val gameSnapshot = if (stage == RoomStage.IN_GAME && currentEngine != null) {
            GameSnapshotDto.fromEngineState(
                gameInstanceId = gameInstanceId,
                state = currentEngine.state,
                participants = participants,
                nowMs = nowMs,
            )
        } else {
            null
        }
        return RoomSnapshot(
            roomName = roomName,
            stage = stage,
            rules = rules,
            participants = participants.toList(),
            game = gameSnapshot,
            revision = revision,
        )
    }

    fun onClientJoin(clientId: String, rawPlayerName: String, nowMs: Long): JoinResult {
        val cleanName = rawPlayerName.trim().ifEmpty { "Player ${participants.size + 1}" }

        // Reconnect path: recognize existing clientId in either LOBBY or IN_GAME
        val existingIdx = participants.indexOfFirst { it.clientId == clientId }
        if (existingIdx >= 0) {
            val existing = participants[existingIdx]
            val updatedName = if (stage == RoomStage.LOBBY) cleanName else existing.name
            participants[existingIdx] = existing.copy(
                name = updatedName,
                isConnected = true,
            )
            revision++
            return JoinResult.Accepted(
                assignedPlayerId = existing.playerId,
                snapshot = snapshot(nowMs),
            )
        }

        if (stage != RoomStage.LOBBY) {
            return JoinResult.Rejected("Game is already in progress.")
        }
        if (participants.size >= GameConfig.MAX_PLAYERS) {
            return JoinResult.Rejected("Room is full (max ${GameConfig.MAX_PLAYERS} players).")
        }

        val assignedId = nextAvailablePlayerId()
        val uniqueName = disambiguateName(cleanName)
        participants.add(
            RoomParticipant(
                playerId = assignedId,
                clientId = clientId,
                name = uniqueName,
                isHost = false,
                isConnected = true,
            )
        )
        revision++
        return JoinResult.Accepted(
            assignedPlayerId = assignedId,
            snapshot = snapshot(nowMs),
        )
    }

    fun onClientDisconnected(clientId: String, nowMs: Long): RoomSnapshot? {
        val idx = participants.indexOfFirst { it.clientId == clientId }
        if (idx < 0 || participants[idx].isHost) return null

        val participant = participants[idx]
        if (stage == RoomStage.LOBBY) {
            participants.removeAt(idx)
            renumberLobbySeats()
        } else {
            participants[idx] = participant.copy(isConnected = false)
            // Release any active buzz-in claim so the table never hangs
            engine?.cancelActiveClaimForPlayer(participant.playerId, nowMs)
        }
        revision++
        return snapshot(nowMs)
    }

    fun updateRules(newRules: MultiDeviceRules, nowMs: Long): RoomSnapshot {
        rules = newRules
        engine?.dispatch(GameCommand.UpdateConfig(buildGameConfig()), nowMs)
        revision++
        return snapshot(nowMs)
    }

    fun startGame(nowMs: Long, seed: Long? = null): RoomSnapshot? {
        if (participants.size < 2) return null

        val config = buildGameConfig()
        gameInstanceId++
        engine = SetGameEngine(
            initialConfig = config,
            initialNowMs = nowMs,
            seed = seed,
        )
        stage = RoomStage.IN_GAME
        revision++
        return snapshot(nowMs)
    }

    fun restartGame(nowMs: Long, seed: Long? = null): RoomSnapshot? {
        if (participants.size < 2) return null
        val config = buildGameConfig()
        gameInstanceId++
        val current = engine
        if (current != null) {
            current.dispatch(GameCommand.StartNewGame(config = config, seed = seed), nowMs)
        } else {
            engine = SetGameEngine(initialConfig = config, initialNowMs = nowMs, seed = seed)
        }
        stage = RoomStage.IN_GAME
        revision++
        return snapshot(nowMs)
    }

    fun returnToLobby(nowMs: Long): RoomSnapshot {
        stage = RoomStage.LOBBY
        engine = null
        // Drop any permanently disconnected guests before starting a fresh lobby
        participants.removeAll { !it.isHost && !it.isConnected }
        renumberLobbySeats()
        revision++
        return snapshot(nowMs)
    }

    fun onClientMessage(message: ClientMessage, nowMs: Long): RoomSnapshot? {
        val participant = participants.firstOrNull { it.clientId == message.clientId } ?: return null
        return when (message) {
            is ClientMessage.JoinRoom -> {
                onClientJoin(message.clientId, message.playerName, nowMs)
                snapshot(nowMs)
            }

            is ClientMessage.UpdatePlayerName -> {
                val idx = participants.indexOfFirst { it.clientId == message.clientId }
                if (idx >= 0) {
                    val clean = message.playerName.trim().ifEmpty { participant.name }
                    participants[idx] = participant.copy(name = clean)
                    engine?.dispatch(GameCommand.UpdateConfig(buildGameConfig()), nowMs)
                    revision++
                    snapshot(nowMs)
                } else {
                    null
                }
            }

            is ClientMessage.PressBuzzer -> {
                val current = engine ?: return null
                if (stage != RoomStage.IN_GAME) return null
                val before = current.state
                val after = current.dispatch(GameCommand.PressPlayerButton(participant.playerId), nowMs)
                if (after.hasMeaningfulChangeFrom(before)) {
                    revision++
                    snapshot(nowMs)
                } else {
                    null
                }
            }

            is ClientMessage.ToggleClaimCard -> {
                val current = engine ?: return null
                if (stage != RoomStage.IN_GAME) return null
                val before = current.state
                val after = current.dispatch(
                    GameCommand.ToggleCardSelection(
                        cardId = message.cardId,
                        playerId = participant.playerId,
                    ),
                    nowMs,
                )
                if (after.hasMeaningfulChangeFrom(before)) {
                    revision++
                    snapshot(nowMs)
                } else {
                    null
                }
            }

            is ClientMessage.SubmitDirectSet -> {
                val current = engine ?: return null
                if (stage != RoomStage.IN_GAME) return null
                val before = current.state
                val after = current.dispatch(
                    GameCommand.SubmitDirectSet(
                        playerId = participant.playerId,
                        cardIds = message.cardIds,
                    ),
                    nowMs,
                )
                if (after.hasMeaningfulChangeFrom(before)) {
                    revision++
                    snapshot(nowMs)
                } else {
                    null
                }
            }

            is ClientMessage.RequestPause -> {
                val current = engine ?: return null
                if (stage != RoomStage.IN_GAME || current.state.isPaused) return null
                current.dispatch(GameCommand.PauseGame(byPlayerName = participant.name), nowMs)
                revision++
                snapshot(nowMs)
            }

            is ClientMessage.RequestResume -> {
                val current = engine ?: return null
                if (stage != RoomStage.IN_GAME || !current.state.isPaused) return null
                current.dispatch(GameCommand.ResumeGame, nowMs)
                revision++
                snapshot(nowMs)
            }

            is ClientMessage.LeaveRoom -> {
                onClientDisconnected(message.clientId, nowMs)
            }
        }
    }

    fun onTick(nowMs: Long): RoomSnapshot? {
        val current = engine ?: return null
        if (stage != RoomStage.IN_GAME || current.state.phase != GamePhase.PLAYING || current.state.isPaused) {
            return null
        }
        val beforeClaim = current.state.activeClaim
        val beforeFeedback = current.state.feedback?.id
        current.dispatch(GameCommand.Tick(nowMs), nowMs)
        val after = current.state
        // Broadcast whenever claim expired / feedback changed, or every tick while timers are active
        val stateTransitioned = beforeClaim != after.activeClaim || beforeFeedback != after.feedback?.id
        if (stateTransitioned) {
            revision++
            return snapshot(nowMs)
        }
        return null
    }

    fun hasActiveTimers(): Boolean {
        val current = engine ?: return false
        return stage == RoomStage.IN_GAME && current.state.hasActiveTimers()
    }

    fun isPlayingUnpaused(): Boolean {
        val current = engine ?: return false
        return stage == RoomStage.IN_GAME &&
            current.state.phase == GamePhase.PLAYING &&
            !current.state.isPaused
    }

    private fun buildGameConfig(): GameConfig {
        val orderedNames = participants.sortedBy { it.playerId }.map { it.name }
        return GameConfig(
            playerCount = participants.size.coerceIn(GameConfig.MIN_PLAYERS, GameConfig.MAX_PLAYERS),
            claimDurationSeconds = rules.claimDurationSeconds,
            invalidClaimPenalty = rules.invalidClaimPenalty,
            cooldownSeconds = rules.cooldownSeconds,
            playerNames = orderedNames,
            claimMode = rules.claimMode,
        )
    }

    private fun nextAvailablePlayerId(): Int {
        val used = participants.map { it.playerId }.toSet()
        return (0 until GameConfig.MAX_PLAYERS).first { it !in used }
    }

    private fun renumberLobbySeats() {
        val renumbered = participants.mapIndexed { idx, p -> p.copy(playerId = idx) }
        participants.clear()
        participants.addAll(renumbered)
    }

    private fun GameState.hasMeaningfulChangeFrom(previous: GameState): Boolean =
        previous.copy(nowMs = nowMs) != this

    private fun disambiguateName(desired: String): String {
        val existingNames = participants.map { it.name.lowercase() }.toSet()
        if (desired.lowercase() !in existingNames) return desired
        var suffix = 2
        while ("$desired $suffix".lowercase() in existingNames) {
            suffix++
        }
        return "$desired $suffix"
    }
}
