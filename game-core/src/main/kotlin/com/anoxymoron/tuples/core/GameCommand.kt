package com.anoxymoron.tuples.core

sealed interface GameCommand {
    data class StartNewGame(
        val config: GameConfig,
        val seed: Long? = null,
    ) : GameCommand

    /**
     * Clicking a player's buzzer button in multi-player games (2-4 players):
     * - When no claim is active: locks other players and starts this player's claim timer.
     * - When a claim is already active (or in solo mode): ignored; selecting 3 cards submits automatically.
     */
    data class PressPlayerButton(
        val playerId: Int,
    ) : GameCommand

    data class ToggleCardSelection(
        val cardId: Int,
    ) : GameCommand

    data class Tick(
        val nowMs: Long,
    ) : GameCommand

    data class UpdateConfig(
        val config: GameConfig,
    ) : GameCommand

    data object PauseGame : GameCommand

    data object ResumeGame : GameCommand
}
