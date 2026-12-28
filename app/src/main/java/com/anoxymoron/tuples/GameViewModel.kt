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
import com.anoxymoron.tuples.data.TuplesStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = TuplesStorage(application)
    private val initialConfig = storage.loadConfig()

    private val session: GameSession = LocalGameSession(
        scope = viewModelScope,
        initialConfig = initialConfig,
    )

    val state: StateFlow<GameState> = session.state

    private val _leaderboard = MutableStateFlow(storage.loadLeaderboard(initialConfig.playerCount))
    val leaderboard: StateFlow<List<LeaderboardEntry>> = _leaderboard.asStateFlow()

    private val _lastCompletionRank = MutableStateFlow<Int?>(null)
    val lastCompletionRank: StateFlow<Int?> = _lastCompletionRank.asStateFlow()

    private var lastRecordedGameStartMs: Long? = null

    init {
        viewModelScope.launch {
            session.state.collect { gameState ->
                maybeRecordCompletion(gameState)
            }
        }
    }

    fun onPlayerButtonPressed(playerId: Int) {
        session.send(GameCommand.PressPlayerButton(playerId))
    }

    fun onCardClicked(cardId: Int) {
        session.send(GameCommand.ToggleCardSelection(cardId))
    }

    fun onPauseGame() {
        session.send(GameCommand.PauseGame)
    }

    fun onResumeGame() {
        session.send(GameCommand.ResumeGame)
    }

    fun onStartNewGame(config: GameConfig = state.value.config) {
        _lastCompletionRank.value = null
        session.send(GameCommand.StartNewGame(config))
    }

    fun onApplySettings(config: GameConfig) {
        storage.saveConfig(config)
        if (config.playerCount != state.value.config.playerCount) {
            _lastCompletionRank.value = null
            _leaderboard.value = storage.loadLeaderboard(config.playerCount)
        }
        session.send(GameCommand.UpdateConfig(config))
    }

    fun onClearLeaderboard() {
        val currentMode = state.value.config.playerCount
        storage.clearLeaderboard(currentMode)
        _leaderboard.value = emptyList()
        _lastCompletionRank.value = null
    }

    private fun maybeRecordCompletion(gameState: GameState) {
        if (gameState.phase != GamePhase.FINISHED) return
        if (lastRecordedGameStartMs == gameState.gameStartedAtMs) return

        val finishedAtMs = gameState.gameFinishedAtMs ?: return
        val elapsedMs = gameState.elapsedMs(finishedAtMs)
        val playerCount = gameState.config.playerCount
        val playerNames = gameState.players.map { it.name }.ifEmpty {
            List(playerCount) { idx -> gameState.config.nameForPlayer(idx) }
        }

        lastRecordedGameStartMs = gameState.gameStartedAtMs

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
        session.close()
    }
}
