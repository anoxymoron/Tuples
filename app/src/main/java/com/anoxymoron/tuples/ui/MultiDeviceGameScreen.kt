package com.anoxymoron.tuples.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anoxymoron.tuples.core.Card
import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.FeedbackKind
import com.anoxymoron.tuples.core.FeedbackMessage
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.LeaderboardEntry
import com.anoxymoron.tuples.core.PlayerState
import com.anoxymoron.tuples.core.SetDeck
import com.anoxymoron.tuples.core.TimeFormatter
import com.anoxymoron.tuples.core.multiplayer.MultiDeviceRules
import com.anoxymoron.tuples.core.multiplayer.RoomParticipant
import com.anoxymoron.tuples.core.multiplayer.RoomSnapshot
import com.anoxymoron.tuples.core.multiplayer.RoomStage
import com.anoxymoron.tuples.network.ClientConnectionStatus
import com.anoxymoron.tuples.ui.components.EmptyCardSlot
import com.anoxymoron.tuples.ui.components.GameOverDialog
import com.anoxymoron.tuples.ui.components.LeaderboardDialog
import com.anoxymoron.tuples.ui.components.PlayerBuzzerButton
import com.anoxymoron.tuples.ui.components.SetCardView
import com.anoxymoron.tuples.ui.components.TrophyIconVector
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun MultiDeviceGameScreen(
    isHost: Boolean,
    myPlayerId: Int,
    snapshot: RoomSnapshot,
    state: GameState,
    localSelectedCardIds: List<Int>,
    connectionStatus: ClientConnectionStatus,
    errorMessage: String?,
    leaderboard: List<LeaderboardEntry>,
    lastCompletionRank: Int?,
    onPressBuzzer: () -> Unit,
    onCardClicked: (Int) -> Unit,
    onPauseGame: () -> Unit,
    onResumeGame: () -> Unit,
    onHostRestartGame: () -> Unit,
    onHostReturnToLobby: () -> Unit,
    onLeaveRoom: () -> Unit,
    onClearLeaderboard: () -> Unit,
) {
    var showLeaderboard by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var localHint by remember { mutableStateOf<FeedbackMessage?>(null) }
    var localHintCounter by remember { mutableLongStateOf(0L) }
    var visibleBanner by remember { mutableStateOf(state.feedback) }

    LaunchedEffect(state.feedback?.id) {
        val msg = state.feedback ?: return@LaunchedEffect
        visibleBanner = msg
        delay(2_400L)
        if (visibleBanner?.id == msg.id) {
            visibleBanner = null
        }
    }

    LaunchedEffect(localHint?.id) {
        val hint = localHint ?: return@LaunchedEffect
        visibleBanner = hint
        delay(1_600L)
        if (visibleBanner?.id == hint.id) {
            visibleBanner = null
        }
    }

    val isDirectRace = snapshot.rules.claimMode == ClaimMode.DIRECT_RACE
    val activeClaim = state.activeClaim
    val canInteract = state.phase == GamePhase.PLAYING &&
        !state.isPaused &&
        connectionStatus == ClientConnectionStatus.CONNECTED

    val selectedIds = if (isDirectRace) {
        localSelectedCardIds.toSet()
    } else {
        activeClaim?.selectedCardIds.orEmpty().toSet()
    }

    val selectionAccent = if (isDirectRace) {
        TuplesColors.accentForPlayer(myPlayerId)
    } else {
        activeClaim?.let { TuplesColors.accentForPlayer(it.playerId) }
            ?: TuplesColors.accentForPlayer(myPlayerId)
    }

    val myPlayer = state.players.firstOrNull { it.id == myPlayerId }
    val connectedById = snapshot.participants.associate { it.playerId to it.isConnected }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TuplesColors.TableBackground)
            .safeDrawingPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Connection / reconnecting notice
        if (connectionStatus != ClientConnectionStatus.CONNECTED || errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (connectionStatus == ClientConnectionStatus.RECONNECTING) {
                    Color(0x44F6C453)
                } else {
                    TuplesColors.FeedbackError.copy(alpha = 0.35f)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage ?: when (connectionStatus) {
                        ClientConnectionStatus.RECONNECTING -> "Reconnecting to host…"
                        ClientConnectionStatus.CONNECTING -> "Connecting to host…"
                        ClientConnectionStatus.DISCONNECTED -> "Disconnected from host"
                        ClientConnectionStatus.CONNECTED -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // Compact Live Scoreboard Strip (all players right-side up!)
        MultiDeviceScoreboardRow(
            players = state.players,
            myPlayerId = myPlayerId,
            activeClaimPlayerId = activeClaim?.playerId,
            connectedById = connectedById,
            nowMs = state.nowMs,
        )

        // Status bar: Deck counter, elapsed timer, Pause, Trophy (host), Restart (host), Leave
        MultiDeviceStatusBar(
            isHost = isHost,
            deckRemaining = state.deckRemaining,
            elapsedMs = state.elapsedMs(),
            isPaused = state.isPaused,
            canPauseOrResume = state.phase == GamePhase.PLAYING &&
                connectionStatus == ClientConnectionStatus.CONNECTED,
            onTogglePause = {
                if (state.isPaused) onResumeGame() else onPauseGame()
            },
            onLeaderboardClick = { showLeaderboard = true },
            onRestartClick = {
                if (state.setsFoundCount > 0 && state.phase == GamePhase.PLAYING) {
                    showRestartConfirm = true
                } else {
                    onHostRestartGame()
                }
            },
            onLeaveClick = { showLeaveConfirm = true },
        )

        // Card Table + Ephemeral feedback + Pause overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            MultiDeviceCardGrid(
                boardSlots = state.boardSlots,
                selectedCardIds = selectedIds,
                selectionAccentColor = selectionAccent,
                isFaceDown = state.isPaused,
                onCardClicked = { cardId ->
                    if (!canInteract) return@MultiDeviceCardGrid
                    if (isDirectRace) {
                        if (myPlayer?.isOnCooldown(state.nowMs) == true) {
                            val secs = String.format(
                                Locale.US,
                                "%.1fs",
                                myPlayer.cooldownRemainingMs(state.nowMs) / 1000f,
                            )
                            localHintCounter--
                            localHint = FeedbackMessage(
                                id = localHintCounter,
                                text = "Cooldown: wait $secs",
                                kind = FeedbackKind.ERROR,
                                createdAtMs = state.nowMs,
                            )
                        } else {
                            onCardClicked(cardId)
                        }
                    } else if (activeClaim?.playerId == myPlayerId) {
                        onCardClicked(cardId)
                    } else if (activeClaim == null) {
                        localHintCounter--
                        localHint = FeedbackMessage(
                            id = localHintCounter,
                            text = "Tap your SET! button first",
                            kind = FeedbackKind.INFO,
                            createdAtMs = state.nowMs,
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            MultiDeviceFeedbackOverlay(
                visibleBanner = if (state.isPaused) null else visibleBanner,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            )

            MultiDevicePausedOverlay(
                visible = state.isPaused && state.phase == GamePhase.PLAYING,
                pausedByName = state.pausedByName,
                onResume = onResumeGame,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom Buzz-In button ONLY in Buzz-In Lock mode (Direct Race gives cards full height!)
        if (!isDirectRace && myPlayer != null) {
            PlayerBuzzerButton(
                player = myPlayer,
                activeClaim = activeClaim,
                nowMs = state.nowMs,
                rotatedUpsideDown = false,
                isGamePlaying = canInteract,
                onClick = onPressBuzzer,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showLeaderboard && isHost) {
        LeaderboardDialog(
            playerCount = state.players.size,
            entries = leaderboard,
            onDismiss = { showLeaderboard = false },
            onClear = onClearLeaderboard,
        )
    }

    if (showRestartConfirm && isHost) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            title = { Text("Start a new match?") },
            text = { Text("A fresh deck will be dealt for everyone in the room.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestartConfirm = false
                        onHostRestartGame()
                    },
                ) {
                    Text("New Match")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text(if (isHost) "Leave hosted room?" else "Leave room?") },
            text = {
                Text(
                    if (isHost) {
                        "Return everyone to the lobby or close the Wi-Fi room."
                    } else {
                        "You can rejoin this match if you reconnect while it's still active."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveRoom()
                    },
                ) {
                    Text(if (isHost) "Close Room" else "Leave")
                }
            },
            dismissButton = {
                Row {
                    if (isHost) {
                        TextButton(
                            onClick = {
                                showLeaveConfirm = false
                                onHostReturnToLobby()
                            },
                        ) {
                            Text("Back to Lobby")
                        }
                    }
                    TextButton(onClick = { showLeaveConfirm = false }) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    if (state.phase == GamePhase.FINISHED && !showLeaderboard) {
        GameOverDialog(
            players = state.players,
            setsFoundCount = state.setsFoundCount,
            elapsedMs = state.elapsedMs(),
            completionRank = if (isHost) lastCompletionRank else null,
            onPlayAgain = if (isHost) onHostRestartGame else onLeaveRoom,
            onOpenLeaderboard = { showLeaderboard = true },
            primaryActionLabel = if (isHost) "Play Again" else "Leave Room",
            showLeaderboardButton = isHost,
            secondaryActionLabel = if (!isHost) "Waiting for host…" else null,
        )
    }
}

@Composable
private fun MultiDeviceFeedbackOverlay(
    visibleBanner: FeedbackMessage?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visibleBanner != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
        ) {
            visibleBanner?.let { banner ->
                val bgColor = when (banner.kind) {
                    FeedbackKind.SUCCESS -> TuplesColors.FeedbackSuccess
                    FeedbackKind.ERROR -> TuplesColors.FeedbackError
                    FeedbackKind.NO_SET_DEALT -> TuplesColors.FeedbackNoSet
                    FeedbackKind.INFO -> TuplesColors.FeedbackInfo
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor.copy(alpha = 0.95f),
                    shadowElevation = 10.dp,
                ) {
                    Text(
                        text = banner.text,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiDevicePausedOverlay(
    visible: Boolean,
    pausedByName: String?,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = TuplesColors.TableSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.5.dp, TuplesColors.TableBorder),
                shadowElevation = 14.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = pausedByName?.let { "Paused by $it" } ?: "Game Paused",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Button(onClick = onResume) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiDeviceScoreboardRow(
    players: List<PlayerState>,
    myPlayerId: Int,
    activeClaimPlayerId: Int?,
    connectedById: Map<Int, Boolean>,
    nowMs: Long,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        players.forEach { player ->
            val accent = TuplesColors.accentForPlayer(player.id)
            val isMe = player.id == myPlayerId
            val isClaiming = player.id == activeClaimPlayerId
            val isConnected = connectedById[player.id] ?: true
            val onCooldown = player.isOnCooldown(nowMs)

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = when {
                    isClaiming -> accent.copy(alpha = 0.25f)
                    onCooldown -> Color(0xFF3E2225)
                    else -> TuplesColors.TableSurface
                },
                border = BorderStroke(
                    width = if (isMe || isClaiming) 1.5.dp else 1.dp,
                    color = when {
                        isClaiming -> accent
                        isMe -> accent.copy(alpha = 0.75f)
                        else -> TuplesColors.TableBorder
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) accent else Color.Gray),
                        )
                        Text(
                            text = if (isMe) "${player.name} (You)" else player.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                            color = if (isConnected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = player.score.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiDeviceStatusBar(
    isHost: Boolean,
    deckRemaining: Int,
    elapsedMs: Long,
    isPaused: Boolean,
    canPauseOrResume: Boolean,
    onTogglePause: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onRestartClick: () -> Unit,
    onLeaveClick: () -> Unit,
) {
    val cardWord = if (deckRemaining == 1) "card" else "cards"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TuplesColors.TableSurface)
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Deck: $deckRemaining $cardWord",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isPaused) Color(0x33F6C453) else TuplesColors.TableSurfaceElevated
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = TimeFormatter.formatClock(elapsedMs),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isPaused) Color(0xFFF6C453) else MaterialTheme.colorScheme.primary,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canPauseOrResume) {
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else PauseIconVector,
                        contentDescription = if (isPaused) "Resume Game" else "Pause Game",
                        tint = if (isPaused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            if (isHost) {
                IconButton(
                    onClick = onLeaderboardClick,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = TrophyIconVector,
                        contentDescription = "Leaderboard",
                        tint = Color(0xFFF6C453),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onRestartClick,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Restart Match",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            IconButton(
                onClick = onLeaveClick,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = "Leave Room",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MultiDeviceCardGrid(
    boardSlots: List<Card?>,
    selectedCardIds: Set<Int>,
    selectionAccentColor: Color,
    isFaceDown: Boolean,
    onCardClicked: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = if (boardSlots.size > 18) 4 else 3
    val rowCount = ((boardSlots.size + columns - 1) / columns).coerceAtLeast(1)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (rowIndex in 0 until rowCount) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (colIndex in 0 until columns) {
                    val slotIndex = rowIndex * columns + colIndex
                    val card = boardSlots.getOrNull(slotIndex)
                    if (card != null) {
                        SetCardView(
                            card = card,
                            isSelected = card.id in selectedCardIds,
                            selectionAccentColor = selectionAccentColor,
                            isInteractive = !isFaceDown,
                            isFaceDown = isFaceDown,
                            onClick = { onCardClicked(card.id) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    } else if (slotIndex < boardSlots.size) {
                        EmptyCardSlot(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    } else {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Multi-Device Direct Race (Duo)", device = Devices.PHONE, showSystemUi = true)
@Composable
fun MultiDeviceDirectRacePreview() {
    val cards = SetDeck.fullDeck().take(12)
    val snapshot = RoomSnapshot(
        roomName = "Jonathan's Room",
        stage = RoomStage.IN_GAME,
        rules = MultiDeviceRules(claimMode = ClaimMode.DIRECT_RACE),
        participants = listOf(
            RoomParticipant(0, "c0", "Jonathan", isHost = true, isConnected = true),
            RoomParticipant(1, "c1", "Emily", isHost = false, isConnected = true),
        ),
    )
    TuplesTheme {
        MultiDeviceGameScreen(
            isHost = true,
            myPlayerId = 0,
            snapshot = snapshot,
            state = GameState(
                config = GameConfig(playerCount = 2, claimMode = ClaimMode.DIRECT_RACE),
                phase = GamePhase.PLAYING,
                boardSlots = cards,
                deckRemaining = 63,
                players = listOf(
                    PlayerState(0, "Jonathan", score = 5),
                    PlayerState(1, "Emily", score = 4),
                ),
                setsFoundCount = 9,
                activeSegmentStartedAtMs = 0L,
                nowMs = 95_000L,
            ),
            localSelectedCardIds = listOf(cards[1].id, cards[5].id),
            connectionStatus = ClientConnectionStatus.CONNECTED,
            errorMessage = null,
            leaderboard = emptyList(),
            lastCompletionRank = null,
            onPressBuzzer = {},
            onCardClicked = {},
            onPauseGame = {},
            onResumeGame = {},
            onHostRestartGame = {},
            onHostReturnToLobby = {},
            onLeaveRoom = {},
            onClearLeaderboard = {},
        )
    }
}
