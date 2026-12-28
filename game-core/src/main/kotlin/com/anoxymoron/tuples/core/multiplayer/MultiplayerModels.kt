package com.anoxymoron.tuples.core.multiplayer

import com.anoxymoron.tuples.core.ActiveClaim
import com.anoxymoron.tuples.core.Card
import com.anoxymoron.tuples.core.CardColor
import com.anoxymoron.tuples.core.CardCount
import com.anoxymoron.tuples.core.CardShading
import com.anoxymoron.tuples.core.CardShape
import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.FeedbackKind
import com.anoxymoron.tuples.core.FeedbackMessage
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.InvalidClaimPenalty
import com.anoxymoron.tuples.core.PlayerState
import kotlinx.serialization.Serializable

@Serializable
enum class RoomStage {
    LOBBY,
    IN_GAME,
}

@Serializable
data class RoomParticipant(
    val playerId: Int,
    val clientId: String,
    val name: String,
    val isHost: Boolean,
    val isConnected: Boolean,
)

@Serializable
data class MultiDeviceRules(
    val claimMode: ClaimMode = ClaimMode.DIRECT_RACE,
    val claimDurationSeconds: Int = 5,
    val invalidClaimPenalty: InvalidClaimPenalty = InvalidClaimPenalty.NONE,
    val cooldownSeconds: Int = 0,
)

@Serializable
data class CardDto(
    val id: Int,
    val shape: Int,
    val color: Int,
    val shading: Int,
    val count: Int,
) {
    fun toCard(): Card = Card(
        id = id,
        shape = CardShape.entries[shape],
        color = CardColor.entries[color],
        shading = CardShading.entries[shading],
        count = CardCount.entries[count],
    )

    companion object {
        fun fromCard(card: Card): CardDto = CardDto(
            id = card.id,
            shape = card.shape.ordinal,
            color = card.color.ordinal,
            shading = card.shading.ordinal,
            count = card.count.ordinal,
        )
    }
}

@Serializable
data class PlayerSnapshotDto(
    val id: Int,
    val name: String,
    val score: Int,
    val cooldownRemainingMs: Long,
    val isConnected: Boolean,
)

@Serializable
data class ActiveClaimDto(
    val playerId: Int,
    val selectedCardIds: List<Int>,
    val remainingMs: Long,
    val totalDurationMs: Long,
)

@Serializable
data class FeedbackDto(
    val id: Long,
    val text: String,
    val kind: String,
)

/**
 * Clock-skew-independent snapshot of the authoritative game state.
 * All timers are transmitted as relative durations ([elapsedMs], [ActiveClaimDto.remainingMs],
 * [PlayerSnapshotDto.cooldownRemainingMs]) and anchored to the receiving device's local clock.
 */
@Serializable
data class GameSnapshotDto(
    val gameInstanceId: Long,
    val phase: String,
    val isPaused: Boolean,
    val pausedByName: String? = null,
    val boardSlots: List<CardDto?>,
    val deckRemaining: Int,
    val players: List<PlayerSnapshotDto>,
    val activeClaim: ActiveClaimDto? = null,
    val feedback: FeedbackDto? = null,
    val setsFoundCount: Int,
    val elapsedMs: Long,
) {
    fun toLocalGameState(rules: MultiDeviceRules, localNowMs: Long): GameState {
        val parsedPhase = GamePhase.entries.firstOrNull { it.name == phase } ?: GamePhase.PLAYING
        val playerNames = players.map { it.name }
        val config = GameConfig(
            playerCount = players.size.coerceIn(GameConfig.MIN_PLAYERS, GameConfig.MAX_PLAYERS),
            claimDurationSeconds = rules.claimDurationSeconds,
            invalidClaimPenalty = rules.invalidClaimPenalty,
            cooldownSeconds = rules.cooldownSeconds,
            playerNames = playerNames,
            claimMode = rules.claimMode,
        )
        val mappedPlayers = players.map { p ->
            PlayerState(
                id = p.id,
                name = p.name,
                score = p.score,
                cooldownUntilMs = if (p.cooldownRemainingMs > 0L) localNowMs + p.cooldownRemainingMs else 0L,
            )
        }
        val mappedClaim = activeClaim?.let { c ->
            val expiresAt = localNowMs + c.remainingMs
            val startedAt = expiresAt - c.totalDurationMs
            ActiveClaim(
                playerId = c.playerId,
                selectedCardIds = c.selectedCardIds,
                startedAtMs = startedAt,
                expiresAtMs = expiresAt,
            )
        }
        val mappedFeedback = feedback?.let { f ->
            FeedbackMessage(
                id = f.id,
                text = f.text,
                kind = FeedbackKind.entries.firstOrNull { it.name == f.kind } ?: FeedbackKind.INFO,
                createdAtMs = localNowMs,
            )
        }

        val isActivelyTicking = parsedPhase == GamePhase.PLAYING && !isPaused
        return GameState(
            config = config,
            phase = parsedPhase,
            isPaused = isPaused,
            pausedByName = pausedByName,
            boardSlots = boardSlots.map { it?.toCard() },
            deckRemaining = deckRemaining,
            players = mappedPlayers,
            activeClaim = mappedClaim,
            soloSelectedCardIds = emptyList(),
            feedback = mappedFeedback,
            setsFoundCount = setsFoundCount,
            gameStartedAtMs = gameInstanceId,
            accumulatedElapsedMs = elapsedMs,
            activeSegmentStartedAtMs = if (isActivelyTicking) localNowMs else null,
            pausedAtMs = if (isPaused) localNowMs else null,
            gameFinishedAtMs = if (parsedPhase == GamePhase.FINISHED) localNowMs else null,
            nowMs = localNowMs,
        )
    }

    companion object {
        fun fromEngineState(
            gameInstanceId: Long,
            state: GameState,
            participants: List<RoomParticipant>,
            nowMs: Long,
        ): GameSnapshotDto {
            val connectedByPlayerId = participants.associate { it.playerId to it.isConnected }
            val players = state.players.map { p ->
                PlayerSnapshotDto(
                    id = p.id,
                    name = p.name,
                    score = p.score,
                    cooldownRemainingMs = p.cooldownRemainingMs(nowMs),
                    isConnected = connectedByPlayerId[p.id] ?: true,
                )
            }
            val claimDto = state.activeClaim?.let { c ->
                ActiveClaimDto(
                    playerId = c.playerId,
                    selectedCardIds = c.selectedCardIds,
                    remainingMs = c.remainingMs(nowMs),
                    totalDurationMs = (c.expiresAtMs - c.startedAtMs).coerceAtLeast(1L),
                )
            }
            val feedbackDto = state.feedback?.let { f ->
                FeedbackDto(id = f.id, text = f.text, kind = f.kind.name)
            }
            return GameSnapshotDto(
                gameInstanceId = gameInstanceId,
                phase = state.phase.name,
                isPaused = state.isPaused,
                pausedByName = state.pausedByName,
                boardSlots = state.boardSlots.map { it?.let(CardDto::fromCard) },
                deckRemaining = state.deckRemaining,
                players = players,
                activeClaim = claimDto,
                feedback = feedbackDto,
                setsFoundCount = state.setsFoundCount,
                elapsedMs = state.elapsedMs(nowMs),
            )
        }
    }
}

@Serializable
data class RoomSnapshot(
    val roomName: String,
    val stage: RoomStage,
    val rules: MultiDeviceRules,
    val participants: List<RoomParticipant>,
    val game: GameSnapshotDto? = null,
    val revision: Long = 0L,
)
