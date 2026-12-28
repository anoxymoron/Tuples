package com.anoxymoron.tuples.core.multiplayer

import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.InvalidClaimPenalty
import com.anoxymoron.tuples.core.SetDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostRoomControllerTest {

    @Test
    fun wireMessagesRoundTripThroughJson() {
        val clientMsg: ClientMessage = ClientMessage.SubmitDirectSet(
            clientId = "client-abc",
            cardIds = listOf(1, 12, 44),
        )
        val encodedClient = MultiplayerJson.encodeClient(clientMsg)
        assertEquals(clientMsg, MultiplayerJson.decodeClient(encodedClient))

        val controller = HostRoomController(
            hostClientId = "host-1",
            hostPlayerName = "Jonathan",
        )
        controller.onClientJoin("guest-1", "Emily", nowMs = 1_000L)
        val started = controller.startGame(nowMs = 2_000L, seed = 99L)!!

        val serverMsg: ServerMessage = ServerMessage.Welcome(
            assignedPlayerId = 1,
            snapshot = started,
        )
        val encodedServer = MultiplayerJson.encodeServer(serverMsg)
        val decodedServer = MultiplayerJson.decodeServer(encodedServer) as ServerMessage.Welcome
        assertEquals(1, decodedServer.assignedPlayerId)
        assertEquals(started, decodedServer.snapshot)
    }

    @Test
    fun directRaceAwardsValidSetAndIgnoresStaleCardsWithoutPenalty() {
        val controller = HostRoomController(
            hostClientId = "host",
            hostPlayerName = "Jonathan",
            initialRules = MultiDeviceRules(
                claimMode = ClaimMode.DIRECT_RACE,
                invalidClaimPenalty = InvalidClaimPenalty.MINUS_ONE_POINT,
            ),
        )
        controller.onClientJoin("guest", "Emily", nowMs = 1_000L)
        val started = controller.startGame(nowMs = 2_000L, seed = 42L)!!
        val boardCards = started.game!!.boardSlots.mapNotNull { it?.toCard() }
        val validSet = SetDeck.findFirstSet(boardCards)!!

        // Emily submits the valid Set first
        val afterEmily = controller.onClientMessage(
            ClientMessage.SubmitDirectSet("guest", validSet),
            nowMs = 4_000L,
        )!!
        assertEquals(1, afterEmily.game!!.players[1].score)
        assertEquals(0, afterEmily.game.players[0].score)

        // Jonathan submits the same Set 50ms later -> cards are gone, NO penalty applied
        controller.onClientMessage(
            ClientMessage.SubmitDirectSet("host", validSet),
            nowMs = 4_050L,
        )
        val latest = controller.snapshot(nowMs = 4_050L)
        assertEquals(0, latest.game!!.players[0].score)
    }

    @Test
    fun buzzInModeEnforcesOwnerAndReleasesClaimOnDisconnect() {
        val controller = HostRoomController(
            hostClientId = "host",
            hostPlayerName = "Jonathan",
            initialRules = MultiDeviceRules(
                claimMode = ClaimMode.BUZZ_IN_LOCK,
                claimDurationSeconds = 5,
            ),
        )
        controller.onClientJoin("guest", "Emily", nowMs = 1_000L)
        val started = controller.startGame(nowMs = 2_000L, seed = 7L)!!
        val firstCardId = started.game!!.boardSlots.first()!!.id

        // Emily buzzes in
        val buzzed = controller.onClientMessage(ClientMessage.PressBuzzer("guest"), nowMs = 3_000L)!!
        assertEquals(1, buzzed.game!!.activeClaim?.playerId)

        // Host tries to toggle a card while Emily owns the lock -> ignored
        val ignored = controller.onClientMessage(
            ClientMessage.ToggleClaimCard("host", firstCardId),
            nowMs = 3_200L,
        )
        assertNull(ignored)

        // Emily disconnects mid-claim -> lock is cleanly released, seat stays for reconnect
        val afterDisconnect = controller.onClientDisconnected("guest", nowMs = 3_500L)!!
        assertNull(afterDisconnect.game!!.activeClaim)
        assertFalse(afterDisconnect.participants.first { it.clientId == "guest" }.isConnected)

        // Emily reconnects with same clientId -> restored to playerId 1
        val rejoin = controller.onClientJoin("guest", "Emily", nowMs = 5_000L)
        assertTrue(rejoin is JoinResult.Accepted)
        val accepted = rejoin as JoinResult.Accepted
        assertEquals(1, accepted.assignedPlayerId)
        assertTrue(accepted.snapshot.participants.first { it.clientId == "guest" }.isConnected)

        // Unknown player trying to join mid-game is rejected
        val stranger = controller.onClientJoin("stranger", "Bob", nowMs = 5_100L)
        assertTrue(stranger is JoinResult.Rejected)
    }

    @Test
    fun anyPlayerCanPauseAndResumeAndSnapshotIsImmuneToClockSkew() {
        val controller = HostRoomController(
            hostClientId = "host",
            hostPlayerName = "Jonathan",
        )
        controller.onClientJoin("guest", "Emily", nowMs = 1_000L)
        controller.startGame(nowMs = 10_000L, seed = 11L)

        // Guest pauses at host time 18_500ms (8.5s elapsed)
        val paused = controller.onClientMessage(ClientMessage.RequestPause("guest"), nowMs = 18_500L)!!
        assertTrue(paused.game!!.isPaused)
        assertEquals("Emily", paused.game.pausedByName)
        assertEquals(8_500L, paused.game.elapsedMs)

        // Convert snapshot on a client whose local clock is 3 hours ahead
        val clientClock = 10_800_000L
        val clientState = paused.game.toLocalGameState(paused.rules, localNowMs = clientClock)
        assertTrue(clientState.isPaused)
        assertEquals("Emily", clientState.pausedByName)
        assertEquals(8_500L, clientState.elapsedMs(clientClock + 5_000L))

        // Host resumes
        val resumed = controller.onClientMessage(ClientMessage.RequestResume("host"), nowMs = 30_000L)!!
        assertFalse(resumed.game!!.isPaused)
        assertNull(resumed.game.pausedByName)
        assertNotNull(resumed.game)
    }
}
