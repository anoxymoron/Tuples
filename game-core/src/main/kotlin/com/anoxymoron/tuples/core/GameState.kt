package com.anoxymoron.tuples.core

data class PlayerState(
    val id: Int,
    val name: String,
    val score: Int = 0,
    val cooldownUntilMs: Long = 0L,
) {
    fun isOnCooldown(nowMs: Long): Boolean = nowMs < cooldownUntilMs

    fun cooldownRemainingMs(nowMs: Long): Long = (cooldownUntilMs - nowMs).coerceAtLeast(0L)
}

data class ActiveClaim(
    val playerId: Int,
    val selectedCardIds: List<Int> = emptyList(),
    val startedAtMs: Long,
    val expiresAtMs: Long,
) {
    fun remainingMs(nowMs: Long): Long = (expiresAtMs - nowMs).coerceAtLeast(0L)

    fun remainingFraction(nowMs: Long): Float {
        val total = (expiresAtMs - startedAtMs).coerceAtLeast(1L)
        return (remainingMs(nowMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}

enum class GamePhase {
    PLAYING,
    FINISHED,
}

enum class FeedbackKind {
    INFO,
    SUCCESS,
    ERROR,
    NO_SET_DEALT,
}

data class FeedbackMessage(
    val id: Long,
    val text: String,
    val kind: FeedbackKind,
    val createdAtMs: Long,
)

data class GameState(
    val config: GameConfig = GameConfig(),
    val phase: GamePhase = GamePhase.PLAYING,
    val isPaused: Boolean = false,
    val pausedByName: String? = null,
    val boardSlots: List<Card?> = emptyList(),
    val deckRemaining: Int = 0,
    val players: List<PlayerState> = emptyList(),
    val activeClaim: ActiveClaim? = null,
    val soloSelectedCardIds: List<Int> = emptyList(),
    val feedback: FeedbackMessage? = null,
    val setsFoundCount: Int = 0,
    val gameStartedAtMs: Long = 0L,
    val accumulatedElapsedMs: Long = 0L,
    val activeSegmentStartedAtMs: Long? = 0L,
    val pausedAtMs: Long? = null,
    val gameFinishedAtMs: Long? = null,
    val nowMs: Long = 0L,
) {
    val cardsOnBoard: List<Card>
        get() = boardSlots.filterNotNull()

    val activePlayer: PlayerState?
        get() = activeClaim?.let { claim -> players.firstOrNull { it.id == claim.playerId } }

    val selectedCardIds: List<Int>
        get() = activeClaim?.selectedCardIds ?: soloSelectedCardIds

    val isSoloMode: Boolean
        get() = config.playerCount == 1

    fun elapsedMs(currentTimeMs: Long = nowMs): Long {
        val segmentStart = activeSegmentStartedAtMs ?: return accumulatedElapsedMs
        val endMs = gameFinishedAtMs ?: currentTimeMs
        return accumulatedElapsedMs + (endMs - segmentStart).coerceAtLeast(0L)
    }

    fun hasActiveTimers(): Boolean =
        !isPaused && (activeClaim != null || players.any { it.isOnCooldown(nowMs) })
}
