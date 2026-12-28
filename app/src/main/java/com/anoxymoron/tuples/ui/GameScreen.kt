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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anoxymoron.tuples.core.ActiveClaim
import com.anoxymoron.tuples.core.Card
import com.anoxymoron.tuples.core.FeedbackKind
import com.anoxymoron.tuples.core.FeedbackMessage
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.GamePhase
import com.anoxymoron.tuples.core.GameState
import com.anoxymoron.tuples.core.LeaderboardEntry
import com.anoxymoron.tuples.core.ModeLeaderboard
import com.anoxymoron.tuples.core.PlayerState
import com.anoxymoron.tuples.core.SetDeck
import com.anoxymoron.tuples.core.TimeFormatter
import com.anoxymoron.tuples.ui.components.EmptyCardSlot
import com.anoxymoron.tuples.ui.components.GameOverDialog
import com.anoxymoron.tuples.ui.components.LeaderboardDialog
import com.anoxymoron.tuples.ui.components.PlayerBuzzerButton
import com.anoxymoron.tuples.ui.components.SetCardView
import com.anoxymoron.tuples.ui.components.SettingsDialog
import com.anoxymoron.tuples.ui.components.TrophyIconVector
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme
import kotlinx.coroutines.delay

internal val PauseIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "Pause",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            // Left bar (rounded)
            moveTo(7f, 5f)
            horizontalLineTo(9.5f)
            curveTo(10.05f, 5f, 10.5f, 5.45f, 10.5f, 6f)
            verticalLineTo(18f)
            curveTo(10.5f, 18.55f, 10.05f, 19f, 9.5f, 19f)
            horizontalLineTo(7f)
            curveTo(6.45f, 19f, 6f, 18.55f, 6f, 18f)
            verticalLineTo(6f)
            curveTo(6f, 5.45f, 6.45f, 5f, 7f, 5f)
            close()

            // Right bar (rounded)
            moveTo(14.5f, 5f)
            horizontalLineTo(17f)
            curveTo(17.55f, 5f, 18f, 5.45f, 18f, 6f)
            verticalLineTo(18f)
            curveTo(18f, 18.55f, 17.55f, 19f, 17f, 19f)
            horizontalLineTo(14.5f)
            curveTo(13.95f, 19f, 13.5f, 18.55f, 13.5f, 18f)
            verticalLineTo(6f)
            curveTo(13.5f, 5.45f, 13.95f, 5f, 14.5f, 5f)
            close()
        }
    }.build()
}

private val MultiDeviceIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "MultiDevice",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            // Left phone silhouette
            moveTo(5f, 4f)
            horizontalLineTo(12f)
            curveTo(13.1f, 4f, 14f, 4.9f, 14f, 6f)
            verticalLineTo(18f)
            curveTo(14f, 19.1f, 13.1f, 20f, 12f, 20f)
            horizontalLineTo(5f)
            curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
            verticalLineTo(6f)
            curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f)
            close()
            moveTo(5f, 6.5f)
            verticalLineTo(16.5f)
            horizontalLineTo(12f)
            verticalLineTo(6.5f)
            horizontalLineTo(5f)
            close()

            // Right linked phone peeking from behind
            moveTo(16f, 6f)
            horizontalLineTo(19f)
            curveTo(20.1f, 6f, 21f, 6.9f, 21f, 8f)
            verticalLineTo(18f)
            curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
            horizontalLineTo(16f)
            verticalLineTo(18f)
            horizontalLineTo(19f)
            verticalLineTo(8f)
            horizontalLineTo(16f)
            verticalLineTo(6f)
            close()
        }
    }.build()
}

@Composable
fun GameScreen(
    state: GameState,
    leaderboard: List<LeaderboardEntry>,
    lastCompletionRank: Int?,
    onPlayerButtonPressed: (Int) -> Unit,
    onCardClicked: (Int) -> Unit,
    onPauseGame: () -> Unit,
    onResumeGame: () -> Unit,
    onStartNewGame: () -> Unit,
    onApplySettings: (GameConfig) -> Unit,
    onClearLeaderboard: () -> Unit,
    onOpenMultiplayer: () -> Unit,
) {
    var showSettings by remember { mutableStateOf(false) }
    var showLeaderboard by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var localHint by remember { mutableStateOf<FeedbackMessage?>(null) }
    var localHintCounter by remember { mutableLongStateOf(0L) }

    // Ephemeral banner display: prefers engine feedback, falls back to local tap hint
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

    val (topPlayers, bottomPlayers) = remember(state.players) {
        seatPlayersForTabletop(state.players)
    }

    val activeClaim = state.activeClaim
    val activeAccent = activeClaim?.let { TuplesColors.accentForPlayer(it.playerId) }
        ?: TuplesColors.PlayerAccents.first()
    val canInteractWithGame = state.phase == GamePhase.PLAYING && !state.isPaused

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TuplesColors.TableBackground)
            .safeDrawingPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Top player buzzer row (rotated 180° for players sitting across the phone)
        if (topPlayers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topPlayers.forEach { player ->
                    PlayerBuzzerButton(
                        player = player,
                        activeClaim = activeClaim,
                        nowMs = state.nowMs,
                        rotatedUpsideDown = true,
                        isGamePlaying = canInteractWithGame,
                        onClick = { onPlayerButtonPressed(player.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Compact table status & controls bar
        TableStatusBar(
            playerCount = state.config.playerCount,
            deckRemaining = state.deckRemaining,
            elapsedMs = state.elapsedMs(),
            isPaused = state.isPaused,
            canPauseOrResume = state.phase == GamePhase.PLAYING,
            onTogglePause = {
                if (state.isPaused) onResumeGame() else onPauseGame()
            },
            onMultiplayerClick = onOpenMultiplayer,
            onLeaderboardClick = { showLeaderboard = true },
            onRestartClick = {
                if (state.setsFoundCount > 0 && state.phase == GamePhase.PLAYING) {
                    showRestartConfirm = true
                } else {
                    onStartNewGame()
                }
            },
            onSettingsClick = { showSettings = true },
        )

        // Center card table + floating ephemeral feedback / pause resume button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            CardBoardGrid(
                boardSlots = state.boardSlots,
                selectedCardIds = state.selectedCardIds.toSet(),
                selectionAccentColor = activeAccent,
                isFaceDown = state.isPaused,
                onCardClicked = { cardId ->
                    if (!canInteractWithGame) return@CardBoardGrid
                    if (state.isSoloMode || activeClaim != null) {
                        onCardClicked(cardId)
                    } else {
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

            // Ephemeral message overlay (hidden while paused so Resume prompt stays clean)
            FeedbackOverlay(
                visibleBanner = if (state.isPaused) null else visibleBanner,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            )

            // Paused resume button floating cleanly over the face-down cards
            PausedOverlay(
                visible = state.isPaused && state.phase == GamePhase.PLAYING,
                onResume = onResumeGame,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom player buzzer row (right-side up)
        if (bottomPlayers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bottomPlayers.forEach { player ->
                    PlayerBuzzerButton(
                        player = player,
                        activeClaim = activeClaim,
                        nowMs = state.nowMs,
                        rotatedUpsideDown = false,
                        isGamePlaying = canInteractWithGame,
                        onClick = { onPlayerButtonPressed(player.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            currentConfig = state.config,
            onDismiss = { showSettings = false },
            onApply = { updatedConfig ->
                showSettings = false
                onApplySettings(updatedConfig)
            },
        )
    }

    if (showLeaderboard) {
        LeaderboardDialog(
            playerCount = state.config.playerCount,
            entries = leaderboard,
            onDismiss = { showLeaderboard = false },
            onClear = onClearLeaderboard,
        )
    }

    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            title = { Text("Start a new game?") },
            text = { Text("Current scores and board progress will be reset.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestartConfirm = false
                        onStartNewGame()
                    },
                ) {
                    Text("New Game")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (state.phase == GamePhase.FINISHED && !showSettings && !showLeaderboard) {
        GameOverDialog(
            players = state.players,
            setsFoundCount = state.setsFoundCount,
            elapsedMs = state.elapsedMs(),
            completionRank = lastCompletionRank,
            onPlayAgain = onStartNewGame,
            onOpenLeaderboard = { showLeaderboard = true },
        )
    }
}

/**
 * Pure UI seat mapping so player identity remains independent of device layout.
 * - 1 player: no buzzer buttons (direct card selection)
 * - 2 players: top (P2), bottom (P1)
 * - 3 players: top (P2), bottom (P1, P3)
 * - 4 players: top (P2, P4), bottom (P1, P3)
 */
private fun seatPlayersForTabletop(
    players: List<PlayerState>,
): Pair<List<PlayerState>, List<PlayerState>> {
    return when (players.size) {
        1 -> emptyList<PlayerState>() to emptyList()
        2 -> listOf(players[1]) to listOf(players[0])
        3 -> listOf(players[1]) to listOf(players[0], players[2])
        else -> listOf(players[1], players[3]) to listOf(players[0], players[2])
    }
}

@Composable
private fun TableStatusBar(
    playerCount: Int,
    deckRemaining: Int,
    elapsedMs: Long,
    isPaused: Boolean,
    canPauseOrResume: Boolean,
    onTogglePause: () -> Unit,
    onMultiplayerClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onRestartClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val cardWord = if (deckRemaining == 1) "card" else "cards"
    val modeTitle = ModeLeaderboard.modeTitle(playerCount)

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
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else PauseIconVector,
                        contentDescription = if (isPaused) "Resume Game" else "Pause Game",
                        tint = if (isPaused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            IconButton(
                onClick = onMultiplayerClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = MultiDeviceIconVector,
                    contentDescription = "Multi-Device Play",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(
                onClick = onLeaderboardClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = TrophyIconVector,
                    contentDescription = "$modeTitle Leaderboard",
                    tint = Color(0xFFF6C453),
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(
                onClick = onRestartClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "New Game",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun CardBoardGrid(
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

@Composable
private fun PausedOverlay(
    visible: Boolean,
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Game Paused",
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
                        Text(
                            text = "Resume",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackOverlay(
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
                FeedbackBanner(message = banner)
            }
        }
    }
}

@Composable
private fun FeedbackBanner(
    message: FeedbackMessage,
) {
    val bgColor = when (message.kind) {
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
            text = message.text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

@Preview(name = "1 Player - Solo", device = Devices.PHONE, showSystemUi = true)
@Composable
fun GameScreenSoloPreview() {
    val cards = SetDeck.fullDeck().take(12)
    TuplesTheme {
        GameScreen(
            state = GameState(
                config = GameConfig(playerCount = 1),
                phase = GamePhase.PLAYING,
                boardSlots = cards,
                deckRemaining = 69,
                players = listOf(PlayerState(id = 0, name = "Player 1", score = 4)),
                soloSelectedCardIds = listOf(cards[1].id, cards[4].id),
                setsFoundCount = 4,
                gameStartedAtMs = 0L,
                activeSegmentStartedAtMs = 0L,
                nowMs = 83_000L,
            ),
            leaderboard = emptyList(),
            lastCompletionRank = null,
            onPlayerButtonPressed = {},
            onCardClicked = {},
            onPauseGame = {},
            onResumeGame = {},
            onStartNewGame = {},
            onApplySettings = {},
            onClearLeaderboard = {},
            onOpenMultiplayer = {},
        )
    }
}

@Preview(name = "2 Players - Paused (Face-Down)", device = Devices.PHONE, showSystemUi = true)
@Composable
fun GameScreenPausedPreview() {
    val cards = SetDeck.fullDeck().take(12)
    TuplesTheme {
        GameScreen(
            state = GameState(
                config = GameConfig(playerCount = 2),
                phase = GamePhase.PLAYING,
                isPaused = true,
                boardSlots = cards,
                deckRemaining = 69,
                players = listOf(
                    PlayerState(id = 0, name = "Player 1", score = 3),
                    PlayerState(id = 1, name = "Player 2", score = 4),
                ),
                setsFoundCount = 7,
                accumulatedElapsedMs = 154_000L,
                activeSegmentStartedAtMs = null,
                pausedAtMs = 154_000L,
                nowMs = 154_000L,
            ),
            leaderboard = emptyList(),
            lastCompletionRank = null,
            onPlayerButtonPressed = {},
            onCardClicked = {},
            onPauseGame = {},
            onResumeGame = {},
            onStartNewGame = {},
            onApplySettings = {},
            onClearLeaderboard = {},
            onOpenMultiplayer = {},
        )
    }
}

@Preview(name = "4 Players - Active Claim & +1 Card", device = Devices.PHONE, showSystemUi = true)
@Composable
fun GameScreenFourPlayersClaimPreview() {
    val cards = SetDeck.fullDeck().filterIndexed { index, _ -> index % 6 == 0 }.take(13)
    TuplesTheme {
        GameScreen(
            state = GameState(
                config = GameConfig(playerCount = 4),
                phase = GamePhase.PLAYING,
                boardSlots = cards,
                deckRemaining = 56,
                players = listOf(
                    PlayerState(id = 0, name = "Player 1", score = 2),
                    PlayerState(id = 1, name = "Player 2", score = 5),
                    PlayerState(id = 2, name = "Player 3", score = 1),
                    PlayerState(id = 3, name = "Player 4", score = 3),
                ),
                activeClaim = ActiveClaim(
                    playerId = 0,
                    selectedCardIds = listOf(cards[1].id, cards[5].id),
                    startedAtMs = 200_000L,
                    expiresAtMs = 205_000L,
                ),
                feedback = FeedbackMessage(
                    id = 1L,
                    text = "No existing Set — dealt 1 extra card",
                    kind = FeedbackKind.NO_SET_DEALT,
                    createdAtMs = 201_500L,
                ),
                setsFoundCount = 11,
                gameStartedAtMs = 0L,
                activeSegmentStartedAtMs = 0L,
                nowMs = 201_800L,
            ),
            leaderboard = emptyList(),
            lastCompletionRank = null,
            onPlayerButtonPressed = {},
            onCardClicked = {},
            onPauseGame = {},
            onResumeGame = {},
            onStartNewGame = {},
            onApplySettings = {},
            onClearLeaderboard = {},
            onOpenMultiplayer = {},
        )
    }
}
