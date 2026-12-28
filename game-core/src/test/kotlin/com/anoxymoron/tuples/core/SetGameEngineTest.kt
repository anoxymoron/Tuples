package com.anoxymoron.tuples.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetGameEngineTest {

    @Test
    fun fullDeckHas81UniqueCards() {
        val deck = SetDeck.fullDeck()
        assertEquals(81, deck.size)
        assertEquals(81, deck.map { it.id }.toSet().size)
        assertEquals(
            81,
            deck.map { listOf(it.shape, it.color, it.shading, it.count) }.toSet().size,
        )
    }

    @Test
    fun isValidSetValidatesAllSameOrAllDifferent() {
        val a = Card(0, CardShape.OVAL, CardColor.RED, CardShading.SOLID, CardCount.ONE)
        val b = Card(1, CardShape.OVAL, CardColor.GREEN, CardShading.STRIPED, CardCount.TWO)
        val c = Card(2, CardShape.OVAL, CardColor.PURPLE, CardShading.OPEN, CardCount.THREE)
        assertTrue(SetDeck.isValidSet(a, b, c))

        // Two RED and one PURPLE -> invalid
        val badColor = Card(3, CardShape.OVAL, CardColor.RED, CardShading.STRIPED, CardCount.TWO)
        assertFalse(SetDeck.isValidSet(a, badColor, c))

        // Duplicate card -> invalid
        assertFalse(SetDeck.isValidSet(a, a, a))
    }

    @Test
    fun multiplayerLocksOtherPlayersAndAutoSubmitsOnThirdCard() {
        val engine = SetGameEngine(
            initialConfig = GameConfig(playerCount = 2, claimDurationSeconds = 5),
            initialNowMs = 1_000L,
            seed = 42L,
        )

        val initialSlots = engine.state.boardSlots
        val validSetIds = SetDeck.findFirstSet(engine.state.cardsOnBoard)
        assertNotNull(validSetIds)
        val setIds = validSetIds!!

        // Player 0 claims
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 1_000L)
        assertEquals(0, engine.state.activeClaim?.playerId)

        // Player 1 tries to buzz in -> locked out
        engine.dispatch(GameCommand.PressPlayerButton(1), nowMs = 1_500L)
        assertEquals(0, engine.state.activeClaim?.playerId)

        // Tapping same card toggles selection
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[0]), nowMs = 1_700L)
        assertEquals(listOf(setIds[0]), engine.state.selectedCardIds)
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[0]), nowMs = 1_800L)
        assertTrue(engine.state.selectedCardIds.isEmpty())

        // Re-clicking Player 0's button does not fail or cancel the claim
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 1_900L)
        assertEquals(0, engine.state.activeClaim?.playerId)

        // Selecting 3 valid cards immediately evaluates and scores without a second button press
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[0]), nowMs = 2_000L)
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[1]), nowMs = 2_100L)
        assertEquals(2, engine.state.selectedCardIds.size)

        val afterThirdCard = engine.dispatch(GameCommand.ToggleCardSelection(setIds[2]), nowMs = 2_200L)
        assertNull(afterThirdCard.activeClaim)
        assertTrue(afterThirdCard.selectedCardIds.isEmpty())
        assertEquals(1, afterThirdCard.players[0].score)
        assertEquals(0, afterThirdCard.players[1].score)
        assertEquals(1, afterThirdCard.setsFoundCount)
        assertEquals("Set!", afterThirdCard.feedback?.text)
        assertEquals(FeedbackKind.SUCCESS, afterThirdCard.feedback?.kind)

        // Non-claimed cards stay in their exact same slot indices
        for (i in 0 until SetDeck.STANDARD_BOARD_SIZE) {
            val oldCard = initialSlots[i]
            if (oldCard != null && oldCard.id !in setIds) {
                assertEquals(oldCard.id, afterThirdCard.boardSlots[i]?.id)
            }
        }
    }

    @Test
    fun selectingThreeInvalidCardsTriggersInvalidSetNotificationAndPenalty() {
        val a = Card(0, CardShape.OVAL, CardColor.RED, CardShading.SOLID, CardCount.ONE)
        val b = Card(1, CardShape.OVAL, CardColor.RED, CardShading.STRIPED, CardCount.TWO)
        val c = Card(2, CardShape.OVAL, CardColor.PURPLE, CardShading.OPEN, CardCount.THREE)
        val validC = Card(3, CardShape.OVAL, CardColor.RED, CardShading.OPEN, CardCount.THREE)

        val engine = SetGameEngine()
        engine.startWithDeck(
            config = GameConfig(
                playerCount = 2,
                invalidClaimPenalty = InvalidClaimPenalty.MINUS_ONE_POINT,
            ),
            orderedDeck = listOf(a, b, c, validC),
            nowMs = 1_000L,
        )

        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 1_000L)
        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 1_100L)
        engine.dispatch(GameCommand.ToggleCardSelection(b.id), nowMs = 1_200L)
        val result = engine.dispatch(GameCommand.ToggleCardSelection(c.id), nowMs = 1_300L)

        assertNull(result.activeClaim)
        assertEquals(-1, result.players[0].score)
        assertEquals(FeedbackKind.ERROR, result.feedback?.kind)
        assertTrue(result.feedback?.text?.startsWith("Invalid Set") == true)
    }

    @Test
    fun soloModeAllowsDirectCardSelectionWithToggleAndAutoSubmit() {
        val a = Card(0, CardShape.OVAL, CardColor.RED, CardShading.SOLID, CardCount.ONE)
        val b = Card(1, CardShape.OVAL, CardColor.GREEN, CardShading.STRIPED, CardCount.TWO)
        val c = Card(2, CardShape.OVAL, CardColor.PURPLE, CardShading.OPEN, CardCount.THREE)
        val bad = Card(3, CardShape.DIAMOND, CardColor.RED, CardShading.SOLID, CardCount.ONE)

        val engine = SetGameEngine()
        engine.startWithDeck(
            config = GameConfig(playerCount = 1),
            orderedDeck = listOf(a, b, c, bad),
            nowMs = 1_000L,
        )

        // No PressPlayerButton needed in solo mode
        assertNull(engine.state.activeClaim)

        // First & second selection toggle works
        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 1_100L)
        assertEquals(listOf(a.id), engine.state.selectedCardIds)
        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 1_200L)
        assertTrue(engine.state.selectedCardIds.isEmpty())

        // Invalid 3-card selection shows "Invalid Set" and clears selection
        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 1_300L)
        engine.dispatch(GameCommand.ToggleCardSelection(b.id), nowMs = 1_400L)
        val invalid = engine.dispatch(GameCommand.ToggleCardSelection(bad.id), nowMs = 1_500L)
        assertTrue(invalid.selectedCardIds.isEmpty())
        assertEquals("Invalid Set", invalid.feedback?.text)
        assertEquals(FeedbackKind.ERROR, invalid.feedback?.kind)
        assertEquals(0, invalid.setsFoundCount)

        // Valid 3-card selection completes the Set directly
        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 2_000L)
        engine.dispatch(GameCommand.ToggleCardSelection(b.id), nowMs = 2_100L)
        val valid = engine.dispatch(GameCommand.ToggleCardSelection(c.id), nowMs = 2_200L)
        assertTrue(valid.selectedCardIds.isEmpty())
        assertEquals(1, valid.setsFoundCount)
        assertEquals(1, valid.players[0].score)
    }

    @Test
    fun claimTimeoutAppliesConfiguredPenaltyAndCooldown() {
        val engine = SetGameEngine(
            initialConfig = GameConfig(
                playerCount = 2,
                claimDurationSeconds = 5,
                invalidClaimPenalty = InvalidClaimPenalty.MINUS_ONE_POINT,
                cooldownSeconds = 3,
            ),
            initialNowMs = 1_000L,
            seed = 7L,
        )

        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 1_000L)
        assertNotNull(engine.state.activeClaim)

        // Tick past 5-second expiry (6_000ms)
        val afterTimeout = engine.dispatch(GameCommand.Tick(6_000L), nowMs = 6_000L)
        assertNull(afterTimeout.activeClaim)
        assertEquals(-1, afterTimeout.players[0].score)
        assertTrue(afterTimeout.players[0].isOnCooldown(6_500L))
        assertEquals(FeedbackKind.ERROR, afterTimeout.feedback?.kind)

        // Player 0 cannot buzz in during cooldown
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 7_000L)
        assertNull(engine.state.activeClaim)

        // Player 1 CAN still buzz in while Player 0 is on cooldown
        engine.dispatch(GameCommand.PressPlayerButton(1), nowMs = 7_000L)
        assertEquals(1, engine.state.activeClaim?.playerId)

        // Once cooldown expires (>= 9_000ms) and claim is cleared, Player 0 can buzz in again
        engine.dispatch(GameCommand.Tick(12_000L), nowMs = 12_000L)
        assertFalse(engine.state.players[0].isOnCooldown(12_000L))
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 12_500L)
        assertEquals(0, engine.state.activeClaim?.playerId)
    }

    @Test
    fun noExistingSetDealsOneExtraCardAutomaticallyAndShowsMessage() {
        val allCards = SetDeck.fullDeck()
        val capSet = mutableListOf<Card>()
        for (card in allCards) {
            if (capSet.size == 12) break
            val candidate = capSet + card
            if (!SetDeck.hasValidSet(candidate)) {
                capSet.add(card)
            }
        }
        assertEquals(12, capSet.size)
        assertFalse(SetDeck.hasValidSet(capSet))

        val completingCard = allCards.first { card ->
            card !in capSet && SetDeck.hasValidSet(capSet + card)
        }
        val remainingDeck = allCards.filter { it !in capSet && it != completingCard }

        val engine = SetGameEngine()
        val state = engine.startWithDeck(
            config = GameConfig(playerCount = 2),
            orderedDeck = capSet + completingCard + remainingDeck,
            nowMs = 500L,
        )

        assertEquals(13, state.cardsOnBoard.size)
        assertTrue(SetDeck.hasValidSet(state.cardsOnBoard))
        assertEquals(FeedbackKind.NO_SET_DEALT, state.feedback?.kind)
        assertTrue(state.feedback?.text?.contains("No existing Set") == true)

        // Claiming a set on a 13-card board auto-submits on the 3rd card
        val setIds = SetDeck.findFirstSet(state.cardsOnBoard)!!
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 1_000L)
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[0]), nowMs = 1_100L)
        engine.dispatch(GameCommand.ToggleCardSelection(setIds[1]), nowMs = 1_150L)
        val afterClaim = engine.dispatch(GameCommand.ToggleCardSelection(setIds[2]), nowMs = 1_200L)
        assertTrue(afterClaim.cardsOnBoard.size >= 12)
        assertEquals(1, afterClaim.players[0].score)
    }

    @Test
    fun gameEndsWhenDeckIsEmptyAndNoValidSetsRemain() {
        val allCards = SetDeck.fullDeck()
        val noSetCards = mutableListOf<Card>()
        for (card in allCards) {
            if (noSetCards.size == 6) break
            if (!SetDeck.hasValidSet(noSetCards + card)) {
                noSetCards.add(card)
            }
        }
        assertFalse(SetDeck.hasValidSet(noSetCards))

        val engine = SetGameEngine()
        val state = engine.startWithDeck(
            config = GameConfig(playerCount = 2),
            orderedDeck = noSetCards,
            nowMs = 1_000L,
        )

        assertEquals(GamePhase.FINISHED, state.phase)
        assertEquals(0, state.deckRemaining)
    }

    @Test
    fun overallGameTimerRunsContinuouslyThroughSelectionsAndFreezesOnFinish() {
        val a = Card(0, CardShape.OVAL, CardColor.RED, CardShading.SOLID, CardCount.ONE)
        val b = Card(1, CardShape.OVAL, CardColor.GREEN, CardShading.STRIPED, CardCount.TWO)
        val c = Card(2, CardShape.OVAL, CardColor.PURPLE, CardShading.OPEN, CardCount.THREE)

        val engine = SetGameEngine()
        engine.startWithDeck(
            config = GameConfig(playerCount = 1),
            orderedDeck = listOf(a, b, c),
            nowMs = 10_000L,
        )

        engine.dispatch(GameCommand.ToggleCardSelection(a.id), nowMs = 14_000L)
        assertEquals(4_000L, engine.state.elapsedMs())

        engine.dispatch(GameCommand.ToggleCardSelection(b.id), nowMs = 15_000L)
        assertEquals(5_000L, engine.state.elapsedMs())

        // Selecting the 3rd card finishes the deck at +7.5s
        val finished = engine.dispatch(GameCommand.ToggleCardSelection(c.id), nowMs = 17_500L)
        assertEquals(GamePhase.FINISHED, finished.phase)
        assertEquals(7_500L, finished.elapsedMs())

        // Subsequent ticks do not advance the finished elapsed time
        val later = engine.dispatch(GameCommand.Tick(30_000L), nowMs = 30_000L)
        assertEquals(7_500L, later.elapsedMs())
    }

    @Test
    fun modeLeaderboardTracksFastestTenTimesAndFormatsInitials() {
        assertEquals("Solo", ModeLeaderboard.modeTitle(1))
        assertEquals("Duo", ModeLeaderboard.modeTitle(2))
        assertEquals("Trio", ModeLeaderboard.modeTitle(3))
        assertEquals("Quad", ModeLeaderboard.modeTitle(4))

        assertEquals("P1", ModeLeaderboard.initialsFor("Player 1"))
        assertEquals("P2", ModeLeaderboard.initialsFor("Player 2"))
        assertEquals("J", ModeLeaderboard.initialsFor("Jonathan"))
        assertEquals("E", ModeLeaderboard.initialsFor("Emily"))
        assertEquals("MJ", ModeLeaderboard.initialsFor("Mary Jane"))

        var entries = emptyList<LeaderboardEntry>()
        for (i in 1..12) {
            val (updated, _) = ModeLeaderboard.record(
                existing = entries,
                entry = LeaderboardEntry(
                    id = i.toLong(),
                    playerNames = listOf("Runner $i", "Partner $i"),
                    elapsedMs = (100 - i * 3) * 1_000L,
                    recordedAtMs = i.toLong(),
                ),
            )
            entries = updated
        }

        assertEquals(10, entries.size)
        assertEquals(64_000L, entries.first().elapsedMs)
        assertEquals(91_000L, entries.last().elapsedMs)

        // Slower than #10 does not enter leaderboard
        val (unchanged, slowRank) = ModeLeaderboard.record(
            existing = entries,
            entry = LeaderboardEntry(
                id = 99L,
                playerNames = listOf("Slow"),
                elapsedMs = 200_000L,
                recordedAtMs = 99L,
            ),
        )
        assertNull(slowRank)
        assertEquals(entries, unchanged)

        // New fastest time ranks #1
        val (withBest, bestRank) = ModeLeaderboard.record(
            existing = entries,
            entry = LeaderboardEntry(
                id = 100L,
                playerNames = listOf("Ace", "Pro"),
                elapsedMs = 45_200L,
                recordedAtMs = 100L,
            ),
        )
        assertEquals(1, bestRank)
        assertEquals(listOf("Ace", "Pro"), withBest.first().playerNames)
        assertEquals(10, withBest.size)
    }

    @Test
    fun pauseFreezesGameClockAndClaimTimerAndBlocksInputsUntilResume() {
        val engine = SetGameEngine(
            initialConfig = GameConfig(playerCount = 2, claimDurationSeconds = 5),
            initialNowMs = 1_000L,
            seed = 123L,
        )

        // Play for 4s, then Player 0 buzzes in and uses 2s of their 5s claim (3s remaining)
        engine.dispatch(GameCommand.PressPlayerButton(0), nowMs = 5_000L)
        engine.dispatch(GameCommand.Tick(7_000L), nowMs = 7_000L)
        assertEquals(6_000L, engine.state.elapsedMs())
        assertEquals(3_000L, engine.state.activeClaim?.remainingMs(7_000L))

        // Pause for 60 seconds (e.g., app backgrounded)
        val paused = engine.dispatch(GameCommand.PauseGame(), nowMs = 7_000L)
        assertTrue(paused.isPaused)
        assertEquals(6_000L, paused.elapsedMs())

        // Ticks and card taps during pause are ignored and do not advance elapsed time
        engine.dispatch(GameCommand.Tick(67_000L), nowMs = 67_000L)
        val firstCardId = engine.state.cardsOnBoard.first().id
        engine.dispatch(GameCommand.ToggleCardSelection(firstCardId), nowMs = 67_000L)
        assertEquals(6_000L, engine.state.elapsedMs())
        assertTrue(engine.state.selectedCardIds.isEmpty())

        // Resume at 67_000ms: elapsed is still 6s and Player 0 still has 3s left on claim
        val resumed = engine.dispatch(GameCommand.ResumeGame, nowMs = 67_000L)
        assertFalse(resumed.isPaused)
        assertEquals(6_000L, resumed.elapsedMs())
        assertEquals(3_000L, resumed.activeClaim?.remainingMs(67_000L))

        // 2s later (69_000ms): elapsed is 8s, claim has 1s left
        val later = engine.dispatch(GameCommand.Tick(69_000L), nowMs = 69_000L)
        assertEquals(8_000L, later.elapsedMs())
        assertEquals(1_000L, later.activeClaim?.remainingMs(69_000L))

        // 1s later (70_000ms): claim expires right on time
        val expired = engine.dispatch(GameCommand.Tick(70_000L), nowMs = 70_000L)
        assertNull(expired.activeClaim)
        assertEquals(9_000L, expired.elapsedMs())
    }

    @Test
    fun timeFormatterFormatsClockAndPreciseStrings() {
        assertEquals("00:00", TimeFormatter.formatClock(0L))
        assertEquals("02:05", TimeFormatter.formatClock(125_400L))
        assertEquals("02:05.4", TimeFormatter.formatPrecise(125_400L))
        assertEquals("1:01:09.8", TimeFormatter.formatPrecise(3_669_850L))
    }
}
