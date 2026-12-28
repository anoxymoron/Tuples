package com.anoxymoron.tuples.core

import kotlin.random.Random

/**
 * Pure, deterministic state machine for Set.
 * Keeps zero Android/UI dependencies so it can be shared directly in KMP (Web/iOS)
 * and reused on a host device or server for future multi-device multiplayer.
 */
class SetGameEngine(
    initialConfig: GameConfig = GameConfig(),
    initialNowMs: Long = 0L,
    seed: Long? = null,
) {
    private val deck = ArrayDeque<Card>()
    private val boardSlots = mutableListOf<Card?>()
    private var feedbackCounter = 0L

    var state: GameState = GameState(config = initialConfig, nowMs = initialNowMs)
        private set

    init {
        startNewGame(initialConfig, initialNowMs, seed)
    }

    fun dispatch(command: GameCommand, nowMs: Long): GameState {
        return when (command) {
            is GameCommand.StartNewGame -> startNewGame(command.config, nowMs, command.seed)
            is GameCommand.PressPlayerButton -> onPressPlayerButton(command.playerId, nowMs)
            is GameCommand.ToggleCardSelection -> onToggleCardSelection(command.cardId, nowMs)
            is GameCommand.Tick -> onTick(nowMs)
            is GameCommand.UpdateConfig -> onUpdateConfig(command.config, nowMs)
            GameCommand.PauseGame -> onPauseGame(nowMs)
            GameCommand.ResumeGame -> onResumeGame(nowMs)
        }
    }

    fun startWithDeck(
        config: GameConfig,
        orderedDeck: List<Card>,
        nowMs: Long = 0L,
    ): GameState {
        deck.clear()
        deck.addAll(orderedDeck)
        boardSlots.clear()

        val initialDealCount = minOf(SetDeck.STANDARD_BOARD_SIZE, deck.size)
        repeat(initialDealCount) {
            boardSlots.add(deck.removeFirst())
        }

        val players = List(config.playerCount) { id ->
            PlayerState(id = id, name = config.nameForPlayer(id))
        }

        state = GameState(
            config = config,
            phase = GamePhase.PLAYING,
            isPaused = false,
            boardSlots = boardSlots.toList(),
            deckRemaining = deck.size,
            players = players,
            activeClaim = null,
            soloSelectedCardIds = emptyList(),
            feedback = null,
            setsFoundCount = 0,
            gameStartedAtMs = nowMs,
            accumulatedElapsedMs = 0L,
            activeSegmentStartedAtMs = nowMs,
            pausedAtMs = null,
            gameFinishedAtMs = null,
            nowMs = nowMs,
        )

        return ensurePlayableBoard(nowMs = nowMs, fallbackFeedback = null)
    }

    private fun startNewGame(config: GameConfig, nowMs: Long, seed: Long?): GameState {
        val random = if (seed != null) Random(seed) else Random.Default
        val shuffled = SetDeck.fullDeck().shuffled(random)
        return startWithDeck(config = config, orderedDeck = shuffled, nowMs = nowMs)
    }

    private fun onUpdateConfig(newConfig: GameConfig, nowMs: Long): GameState {
        if (newConfig.playerCount != state.config.playerCount) {
            return startNewGame(newConfig, nowMs, seed = null)
        }
        val updatedPlayers = state.players.map { player ->
            player.copy(name = newConfig.nameForPlayer(player.id))
        }
        state = state.copy(
            config = newConfig,
            players = updatedPlayers,
            nowMs = nowMs,
        )
        return state
    }

    private fun onPauseGame(nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state

        // Check if an active claim already expired right as pause occurred
        onTick(nowMs)
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state

        state = state.copy(
            isPaused = true,
            accumulatedElapsedMs = state.elapsedMs(nowMs),
            activeSegmentStartedAtMs = null,
            pausedAtMs = nowMs,
            nowMs = nowMs,
        )
        return state
    }

    private fun onResumeGame(nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || !state.isPaused) return state

        val pausedAt = state.pausedAtMs ?: nowMs
        val pauseDurationMs = (nowMs - pausedAt).coerceAtLeast(0L)

        val shiftedClaim = state.activeClaim?.let { claim ->
            claim.copy(
                startedAtMs = claim.startedAtMs + pauseDurationMs,
                expiresAtMs = claim.expiresAtMs + pauseDurationMs,
            )
        }
        val shiftedPlayers = state.players.map { player ->
            if (player.cooldownUntilMs > pausedAt) {
                player.copy(cooldownUntilMs = player.cooldownUntilMs + pauseDurationMs)
            } else {
                player
            }
        }

        state = state.copy(
            isPaused = false,
            activeSegmentStartedAtMs = nowMs,
            pausedAtMs = null,
            activeClaim = shiftedClaim,
            players = shiftedPlayers,
            nowMs = nowMs,
        )
        return state
    }

    private fun onTick(nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state

        val claim = state.activeClaim
        if (claim != null && nowMs >= claim.expiresAtMs) {
            return failAttempt(
                playerId = claim.playerId,
                nowMs = nowMs,
                reason = "Time's up!",
            )
        }
        if (state.nowMs != nowMs) {
            state = state.copy(nowMs = nowMs)
        }
        return state
    }

    private fun onPressPlayerButton(playerId: Int, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state
        if (state.isSoloMode) return state

        // Check expiration first in case a click arrives right as the timer expired
        onTick(nowMs)
        if (state.phase != GamePhase.PLAYING) return state

        val player = state.players.firstOrNull { it.id == playerId } ?: return state
        if (state.activeClaim != null) {
            // Board is already claimed (either by another player or this player);
            // selecting 3 cards submits automatically.
            return state
        }

        if (player.isOnCooldown(nowMs)) {
            state = state.copy(nowMs = nowMs)
            return state
        }

        val newClaim = ActiveClaim(
            playerId = playerId,
            selectedCardIds = emptyList(),
            startedAtMs = nowMs,
            expiresAtMs = nowMs + state.config.claimDurationMs,
        )
        state = state.copy(
            activeClaim = newClaim,
            nowMs = nowMs,
        )
        return state
    }

    private fun onToggleCardSelection(cardId: Int, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state
        onTick(nowMs)

        val cardExistsOnBoard = boardSlots.any { it?.id == cardId }
        if (!cardExistsOnBoard) return state

        return if (state.isSoloMode) {
            onToggleSoloCard(cardId, nowMs)
        } else {
            onToggleClaimCard(cardId, nowMs)
        }
    }

    private fun onToggleSoloCard(cardId: Int, nowMs: Long): GameState {
        val soloPlayer = state.players.firstOrNull() ?: return state
        if (soloPlayer.isOnCooldown(nowMs)) {
            state = state.copy(nowMs = nowMs)
            return state
        }

        val currentSelection = state.soloSelectedCardIds
        val updatedSelection = if (cardId in currentSelection) {
            currentSelection - cardId
        } else {
            currentSelection + cardId
        }

        if (updatedSelection.size == 3) {
            return evaluateSelection(
                playerId = soloPlayer.id,
                selectedCardIds = updatedSelection,
                nowMs = nowMs,
            )
        }

        state = state.copy(
            soloSelectedCardIds = updatedSelection,
            nowMs = nowMs,
        )
        return state
    }

    private fun onToggleClaimCard(cardId: Int, nowMs: Long): GameState {
        val claim = state.activeClaim ?: return state

        val currentSelection = claim.selectedCardIds
        val updatedSelection = if (cardId in currentSelection) {
            currentSelection - cardId
        } else {
            currentSelection + cardId
        }

        if (updatedSelection.size == 3) {
            return evaluateSelection(
                playerId = claim.playerId,
                selectedCardIds = updatedSelection,
                nowMs = nowMs,
            )
        }

        state = state.copy(
            activeClaim = claim.copy(selectedCardIds = updatedSelection),
            nowMs = nowMs,
        )
        return state
    }

    private fun evaluateSelection(
        playerId: Int,
        selectedCardIds: List<Int>,
        nowMs: Long,
    ): GameState {
        val selectedCards = selectedCardIds.mapNotNull { id ->
            boardSlots.firstOrNull { it?.id == id }
        }

        if (selectedCards.size != 3 || !SetDeck.isValidSet(selectedCards[0], selectedCards[1], selectedCards[2])) {
            return failAttempt(
                playerId = playerId,
                nowMs = nowMs,
                reason = "Invalid Set",
            )
        }

        val updatedPlayers = state.players.map { player ->
            if (player.id == playerId) player.copy(score = player.score + 1) else player
        }

        replaceClaimedCards(selectedCardIds.toSet())

        val successFeedback = nextFeedback(
            text = "Set!",
            kind = FeedbackKind.SUCCESS,
            nowMs = nowMs,
        )

        state = state.copy(
            boardSlots = boardSlots.toList(),
            deckRemaining = deck.size,
            players = updatedPlayers,
            activeClaim = null,
            soloSelectedCardIds = emptyList(),
            setsFoundCount = state.setsFoundCount + 1,
            nowMs = nowMs,
        )

        return ensurePlayableBoard(nowMs = nowMs, fallbackFeedback = successFeedback)
    }

    private fun failAttempt(
        playerId: Int,
        nowMs: Long,
        reason: String,
    ): GameState {
        val config = state.config
        val scoreDelta = when (config.invalidClaimPenalty) {
            InvalidClaimPenalty.NONE -> 0
            InvalidClaimPenalty.MINUS_ONE_POINT -> -1
        }
        val cooldownUntil = if (config.cooldownDurationMs > 0L) {
            nowMs + config.cooldownDurationMs
        } else {
            0L
        }

        val updatedPlayers = state.players.map { player ->
            if (player.id == playerId) {
                player.copy(
                    score = player.score + scoreDelta,
                    cooldownUntilMs = maxOf(player.cooldownUntilMs, cooldownUntil),
                )
            } else {
                player
            }
        }

        val penaltySuffix = buildString {
            if (scoreDelta != 0) append(" ($scoreDelta)")
            if (config.cooldownSeconds > 0) append(" • ${config.cooldownSeconds}s lockout")
        }

        state = state.copy(
            players = updatedPlayers,
            activeClaim = null,
            soloSelectedCardIds = emptyList(),
            feedback = nextFeedback(
                text = "$reason$penaltySuffix",
                kind = FeedbackKind.ERROR,
                nowMs = nowMs,
            ),
            nowMs = nowMs,
        )
        return state
    }

    /**
     * Removes the 3 claimed cards while preserving spatial stability for all other cards:
     * - If the board had extra cards (> 12), trailing cards shift into vacated slots in 0..11
     *   so the board shrinks back toward 12 cards cleanly.
     * - If fewer than 12 cards remain and the deck has cards, vacated slots in 0..11 are
     *   refilled in place from the deck.
     */
    private fun replaceClaimedCards(claimedIds: Set<Int>) {
        for (i in boardSlots.indices) {
            if (boardSlots[i]?.id in claimedIds) {
                boardSlots[i] = null
            }
        }

        // Move cards beyond index 11 into empty slots inside 0..11
        if (boardSlots.size > SetDeck.STANDARD_BOARD_SIZE) {
            for (i in SetDeck.STANDARD_BOARD_SIZE until boardSlots.size) {
                val extraCard = boardSlots[i] ?: continue
                val emptySlotInBase = (0 until SetDeck.STANDARD_BOARD_SIZE)
                    .firstOrNull { boardSlots[it] == null }
                if (emptySlotInBase != null) {
                    boardSlots[emptySlotInBase] = extraCard
                    boardSlots[i] = null
                }
            }
            while (boardSlots.size > SetDeck.STANDARD_BOARD_SIZE && boardSlots.last() == null) {
                boardSlots.removeAt(boardSlots.lastIndex)
            }
        }

        // Refill empty slots within the base 12 slots from the deck
        val baseLimit = minOf(SetDeck.STANDARD_BOARD_SIZE, boardSlots.size)
        for (i in 0 until baseLimit) {
            if (boardSlots[i] == null && deck.isNotEmpty()) {
                boardSlots[i] = deck.removeFirst()
            }
        }
    }

    /**
     * If no valid Set exists on the board, automatically deals one card at a time
     * until a valid Set exists or the deck is exhausted.
     */
    private fun ensurePlayableBoard(
        nowMs: Long,
        fallbackFeedback: FeedbackMessage?,
    ): GameState {
        var extraDealt = 0
        while (!SetDeck.hasValidSet(boardSlots.filterNotNull()) && deck.isNotEmpty()) {
            val nextCard = deck.removeFirst()
            val emptySlot = boardSlots.indexOfFirst { it == null }
            if (emptySlot >= 0) {
                boardSlots[emptySlot] = nextCard
            } else {
                boardSlots.add(nextCard)
            }
            extraDealt++
        }

        val stillPlayable = SetDeck.hasValidSet(boardSlots.filterNotNull())

        val resultingFeedback = when {
            !stillPlayable -> nextFeedback(
                text = "Game Over! No valid Sets remain.",
                kind = FeedbackKind.INFO,
                nowMs = nowMs,
            )

            extraDealt == 1 -> nextFeedback(
                text = "No existing Set — dealt 1 extra card",
                kind = FeedbackKind.NO_SET_DEALT,
                nowMs = nowMs,
            )

            extraDealt > 1 -> nextFeedback(
                text = "No existing Set — dealt $extraDealt extra cards",
                kind = FeedbackKind.NO_SET_DEALT,
                nowMs = nowMs,
            )

            else -> fallbackFeedback
        }

        val finishedElapsed = if (stillPlayable) state.accumulatedElapsedMs else state.elapsedMs(nowMs)
        state = state.copy(
            phase = if (stillPlayable) GamePhase.PLAYING else GamePhase.FINISHED,
            isPaused = if (stillPlayable) state.isPaused else false,
            boardSlots = boardSlots.toList(),
            deckRemaining = deck.size,
            feedback = resultingFeedback,
            accumulatedElapsedMs = finishedElapsed,
            activeSegmentStartedAtMs = if (stillPlayable) state.activeSegmentStartedAtMs else null,
            pausedAtMs = if (stillPlayable) state.pausedAtMs else null,
            gameFinishedAtMs = if (stillPlayable) null else nowMs,
            nowMs = nowMs,
        )
        return state
    }

    private fun nextFeedback(
        text: String,
        kind: FeedbackKind,
        nowMs: Long,
    ): FeedbackMessage {
        feedbackCounter++
        return FeedbackMessage(
            id = feedbackCounter,
            text = text,
            kind = kind,
            createdAtMs = nowMs,
        )
    }
}
