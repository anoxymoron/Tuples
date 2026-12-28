package com.anoxymoron.tuples.core

import kotlin.random.Random

/**
 * Pure, deterministic state machine for Set.
 * Keeps zero Android/UI dependencies so it can be shared directly in KMP (Web/iOS)
 * and reused on a host device or server for multi-device play.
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
            is GameCommand.ToggleCardSelection -> onToggleCardSelection(command.cardId, command.playerId, nowMs)
            is GameCommand.SubmitDirectSet -> onSubmitDirectSet(command.playerId, command.cardIds, nowMs)
            is GameCommand.Tick -> onTick(nowMs)
            is GameCommand.UpdateConfig -> onUpdateConfig(command.config, nowMs)
            is GameCommand.PauseGame -> onPauseGame(command.byPlayerName, nowMs)
            GameCommand.ResumeGame -> onResumeGame(nowMs)
        }
    }

    /**
     * Releases an active buzz-in claim cleanly without penalty (e.g., if the claiming
     * client disconnects mid-claim in multi-device mode).
     */
    fun cancelActiveClaimForPlayer(playerId: Int, nowMs: Long): GameState {
        val claim = state.activeClaim ?: return state
        if (claim.playerId != playerId) return state
        state = state.copy(
            activeClaim = null,
            nowMs = nowMs,
        )
        return state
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
            pausedByName = null,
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

    private fun onPauseGame(byPlayerName: String?, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state

        // Check if an active claim already expired right as pause occurred
        onTick(nowMs)
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state

        state = state.copy(
            isPaused = true,
            pausedByName = byPlayerName,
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
            pausedByName = null,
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
                includePlayerName = false,
            )
        }
        if (state.nowMs != nowMs) {
            state = state.copy(nowMs = nowMs)
        }
        return state
    }

    private fun onPressPlayerButton(playerId: Int, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state
        if (state.isSoloMode || state.config.claimMode == ClaimMode.DIRECT_RACE) return state

        onTick(nowMs)
        if (state.phase != GamePhase.PLAYING) return state

        val player = state.players.firstOrNull { it.id == playerId } ?: return state
        if (state.activeClaim != null) {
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

    private fun onToggleCardSelection(cardId: Int, playerId: Int?, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state
        onTick(nowMs)

        val cardExistsOnBoard = boardSlots.any { it?.id == cardId }
        if (!cardExistsOnBoard) return state

        return if (state.isSoloMode) {
            onToggleSoloCard(cardId, nowMs)
        } else {
            onToggleClaimCard(cardId, playerId, nowMs)
        }
    }

    private fun onSubmitDirectSet(playerId: Int, cardIds: List<Int>, nowMs: Long): GameState {
        if (state.phase != GamePhase.PLAYING || state.isPaused) return state
        if (state.config.claimMode != ClaimMode.DIRECT_RACE && !state.isSoloMode) return state

        val player = state.players.firstOrNull { it.id == playerId } ?: return state
        if (player.isOnCooldown(nowMs)) {
            state = state.copy(nowMs = nowMs)
            return state
        }

        val distinctIds = cardIds.distinct()
        if (distinctIds.size != 3) return state

        // In a real-time multi-device race, if another player claimed one of these cards
        // milliseconds earlier, don't penalize the late submission.
        val allPresent = distinctIds.all { id -> boardSlots.any { it?.id == id } }
        if (!allPresent) {
            state = state.copy(nowMs = nowMs)
            return state
        }

        return evaluateSelection(
            playerId = playerId,
            selectedCardIds = distinctIds,
            nowMs = nowMs,
            includePlayerName = !state.isSoloMode,
        )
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
                includePlayerName = false,
            )
        }

        state = state.copy(
            soloSelectedCardIds = updatedSelection,
            nowMs = nowMs,
        )
        return state
    }

    private fun onToggleClaimCard(cardId: Int, playerId: Int?, nowMs: Long): GameState {
        val claim = state.activeClaim ?: return state
        if (playerId != null && claim.playerId != playerId) return state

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
                includePlayerName = false,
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
        includePlayerName: Boolean,
    ): GameState {
        val selectedCards = selectedCardIds.mapNotNull { id ->
            boardSlots.firstOrNull { it?.id == id }
        }

        if (selectedCards.size != 3 || !SetDeck.isValidSet(selectedCards[0], selectedCards[1], selectedCards[2])) {
            return failAttempt(
                playerId = playerId,
                nowMs = nowMs,
                reason = "Invalid Set",
                includePlayerName = includePlayerName,
            )
        }

        val playerName = state.players.firstOrNull { it.id == playerId }?.name
        val updatedPlayers = state.players.map { player ->
            if (player.id == playerId) player.copy(score = player.score + 1) else player
        }

        replaceClaimedCards(selectedCardIds.toSet())

        val successText = if (includePlayerName && playerName != null) {
            "$playerName: Set!"
        } else {
            "Set!"
        }
        val successFeedback = nextFeedback(
            text = successText,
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
        includePlayerName: Boolean,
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

        val playerName = state.players.firstOrNull { it.id == playerId }?.name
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
        val prefix = if (includePlayerName && playerName != null) "$playerName: " else ""

        state = state.copy(
            players = updatedPlayers,
            activeClaim = null,
            soloSelectedCardIds = emptyList(),
            feedback = nextFeedback(
                text = "$prefix$reason$penaltySuffix",
                kind = FeedbackKind.ERROR,
                nowMs = nowMs,
            ),
            nowMs = nowMs,
        )
        return state
    }

    private fun replaceClaimedCards(claimedIds: Set<Int>) {
        for (i in boardSlots.indices) {
            if (boardSlots[i]?.id in claimedIds) {
                boardSlots[i] = null
            }
        }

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

        val baseLimit = minOf(SetDeck.STANDARD_BOARD_SIZE, boardSlots.size)
        for (i in 0 until baseLimit) {
            if (boardSlots[i] == null && deck.isNotEmpty()) {
                boardSlots[i] = deck.removeFirst()
            }
        }
    }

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
            pausedByName = if (stillPlayable) state.pausedByName else null,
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
