package com.anoxymoron.tuples.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anoxymoron.tuples.core.ModeLeaderboard
import com.anoxymoron.tuples.core.PlayerState
import com.anoxymoron.tuples.core.TimeFormatter
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme

@Composable
fun GameOverDialog(
    players: List<PlayerState>,
    setsFoundCount: Int,
    elapsedMs: Long,
    completionRank: Int?,
    onPlayAgain: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    primaryActionLabel: String = "Play Again",
    showLeaderboardButton: Boolean = true,
    secondaryActionLabel: String? = null,
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GameOverCardContent(
            players = players,
            setsFoundCount = setsFoundCount,
            elapsedMs = elapsedMs,
            completionRank = completionRank,
            onPlayAgain = onPlayAgain,
            onOpenLeaderboard = onOpenLeaderboard,
            primaryActionLabel = primaryActionLabel,
            showLeaderboardButton = showLeaderboardButton,
            secondaryActionLabel = secondaryActionLabel,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
        )
    }
}

@Composable
private fun GameOverCardContent(
    players: List<PlayerState>,
    setsFoundCount: Int,
    elapsedMs: Long,
    completionRank: Int?,
    onPlayAgain: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    primaryActionLabel: String = "Play Again",
    showLeaderboardButton: Boolean = true,
    secondaryActionLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val ranked = players.sortedByDescending { it.score }
    val topScore = ranked.firstOrNull()?.score ?: 0
    val winners = ranked.filter { it.score == topScore }
    val modeTitle = ModeLeaderboard.modeTitle(players.size)

    val headline = when {
        players.size == 1 -> "Game Complete!"
        winners.size == 1 -> "${winners.first().name} Wins!"
        else -> "It's a Tie!"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = TuplesColors.TableSurface,
        tonalElevation = 8.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Time: ${TimeFormatter.formatPrecise(elapsedMs)} • $setsFoundCount Sets",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (completionRank != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33F6C453))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = TrophyIconVector,
                        contentDescription = null,
                        tint = Color(0xFFF6C453),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (completionRank == 1) {
                            "New Best $modeTitle Time! (#1)"
                        } else {
                            "Top 10 $modeTitle Time! (#$completionRank)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF6C453),
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ranked.forEach { player ->
                    val accent = TuplesColors.accentForPlayer(player.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(TuplesColors.TableSurfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${player.score} pts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (secondaryActionLabel != null) {
                Text(
                    text = secondaryActionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showLeaderboardButton) {
                    OutlinedButton(
                        onClick = onOpenLeaderboard,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1.15f),
                    ) {
                        Text(
                            text = "Leaderboard",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(
                    onClick = onPlayAgain,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = primaryActionLabel,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Preview(name = "Game Over - Duo", widthDp = 360)
@Composable
fun GameOverDuoPreview() {
    TuplesTheme {
        GameOverCardContent(
            players = listOf(
                PlayerState(id = 0, name = "Jonathan", score = 14),
                PlayerState(id = 1, name = "Emily", score = 11),
            ),
            setsFoundCount = 25,
            elapsedMs = 152_400L,
            completionRank = 1,
            onPlayAgain = {},
            onOpenLeaderboard = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
    }
}
