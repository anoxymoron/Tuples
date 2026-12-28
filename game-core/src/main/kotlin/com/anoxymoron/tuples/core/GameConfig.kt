package com.anoxymoron.tuples.core

enum class InvalidClaimPenalty {
    NONE,
    MINUS_ONE_POINT,
}

data class GameConfig(
    val playerCount: Int = 2,
    val claimDurationSeconds: Int = 5,
    val invalidClaimPenalty: InvalidClaimPenalty = InvalidClaimPenalty.NONE,
    val cooldownSeconds: Int = 0,
    val playerNames: List<String> = DEFAULT_PLAYER_NAMES,
) {
    init {
        require(playerCount in MIN_PLAYERS..MAX_PLAYERS) {
            "playerCount must be between $MIN_PLAYERS and $MAX_PLAYERS, was $playerCount"
        }
        require(claimDurationSeconds in MIN_CLAIM_SECONDS..MAX_CLAIM_SECONDS) {
            "claimDurationSeconds must be between $MIN_CLAIM_SECONDS and $MAX_CLAIM_SECONDS"
        }
        require(cooldownSeconds >= 0) {
            "cooldownSeconds must be non-negative"
        }
    }

    val claimDurationMs: Long
        get() = claimDurationSeconds * 1_000L

    val cooldownDurationMs: Long
        get() = cooldownSeconds * 1_000L

    fun nameForPlayer(playerId: Int): String =
        playerNames.getOrNull(playerId)?.takeIf { it.isNotBlank() }
            ?: "Player ${playerId + 1}"

    companion object {
        const val MIN_PLAYERS = 1
        const val MAX_PLAYERS = 4
        const val MIN_CLAIM_SECONDS = 2
        const val MAX_CLAIM_SECONDS = 20

        val DEFAULT_PLAYER_NAMES = listOf("Player 1", "Player 2", "Player 3", "Player 4")
    }
}
