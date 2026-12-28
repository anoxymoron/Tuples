package com.anoxymoron.tuples.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

fun interface GameClock {
    fun nowMs(): Long
}

object SystemGameClock : GameClock {
    override fun nowMs(): Long = System.currentTimeMillis()
}

/**
 * Transport-agnostic session boundary between UI and game logic.
 * Single-device play uses [LocalGameSession]; future networked multiplayer
 * can implement HostGameSession / ClientGameSession behind this exact interface.
 */
interface GameSession {
    val state: StateFlow<GameState>
    fun send(command: GameCommand)
    fun close()
}

class LocalGameSession(
    private val scope: CoroutineScope,
    initialConfig: GameConfig = GameConfig(),
    private val clock: GameClock = SystemGameClock,
    private val fastTickIntervalMs: Long = 50L,
    private val gameClockTickIntervalMs: Long = 250L,
) : GameSession {

    private val engine = SetGameEngine(
        initialConfig = initialConfig,
        initialNowMs = clock.nowMs(),
    )

    private val _state = MutableStateFlow(engine.state)
    override val state: StateFlow<GameState> = _state.asStateFlow()

    private var tickerJob: Job? = null

    init {
        syncTicker(engine.state)
    }

    override fun send(command: GameCommand) {
        val updated = engine.dispatch(command, clock.nowMs())
        _state.value = updated
        syncTicker(updated)
    }

    override fun close() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun syncTicker(currentState: GameState) {
        val shouldTick = currentState.phase == GamePhase.PLAYING && !currentState.isPaused
        if (shouldTick) {
            if (tickerJob?.isActive != true) {
                tickerJob = scope.launch {
                    while (isActive) {
                        val interval = if (_state.value.hasActiveTimers()) {
                            fastTickIntervalMs
                        } else {
                            gameClockTickIntervalMs
                        }
                        delay(interval)
                        val now = clock.nowMs()
                        val ticked = engine.dispatch(GameCommand.Tick(now), now)
                        _state.value = ticked
                        if (ticked.phase != GamePhase.PLAYING || ticked.isPaused) {
                            break
                        }
                    }
                }
            }
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }
}
