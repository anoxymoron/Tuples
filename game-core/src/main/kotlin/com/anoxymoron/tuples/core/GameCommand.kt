package com.anoxymoron.tuples.core

sealed interface GameCommand {
    data class StartNewGame(
        val config: GameConfig,
        val seed: Long? = null,
    ) : GameCommand

    /**
     * Clicking a player's buzzer button in Buzz-In Lock mode (2-4 players):
     * - When no claim is active: locks other players and starts this player's claim timer.
     * - When a claim is already active (or in solo/direct-race mode): ignored.
     */
    data class PressPlayerButton(
        val playerId: Int,
    ) : GameCommand

    /**
     * Toggles a card selection in solo mode or during an active buzz-in claim.
     * When [playerId] is specified in multi-device buzz-in mode, only the active claimer
     * may toggle cards.
     */
    data class ToggleCardSelection(
        val cardId: Int,
        val playerId: Int? = null,
    ) : GameCommand

    /**
     * Submits 3 selected cards directly from a player in multi-device Direct Race mode.
     * If any card was already claimed by another player, no penalty is applied.
     */
    data class SubmitDirectSet(
        val playerId: Int,
        val cardIds: List<Int>,
    ) : GameCommand

    data class Tick(
        val nowMs: Long,
    ) : GameCommand

    data class UpdateConfig(
        val config: GameConfig,
    ) : GameCommand

    data class PauseGame(
        val byPlayerName: String? = null,
    ) : GameCommand

    data object ResumeGame : GameCommand
}
