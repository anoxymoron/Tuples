package com.anoxymoron.tuples.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anoxymoron.tuples.core.LeaderboardEntry
import com.anoxymoron.tuples.core.ModeLeaderboard
import com.anoxymoron.tuples.core.TimeFormatter
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme

val TrophyIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "Trophy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Classic Material-style trophy cup with handles, stem, and pedestal
            moveTo(19f, 5f)
            horizontalLineTo(17f)
            verticalLineTo(3f)
            horizontalLineTo(7f)
            verticalLineTo(5f)
            horizontalLineTo(5f)
            curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
            verticalLineTo(8f)
            curveTo(3f, 10.55f, 4.92f, 12.63f, 7.39f, 12.94f)
            curveTo(8.02f, 14.44f, 9.37f, 15.57f, 11f, 15.9f)
            verticalLineTo(19f)
            horizontalLineTo(7f)
            verticalLineTo(21f)
            horizontalLineTo(17f)
            verticalLineTo(19f)
            horizontalLineTo(13f)
            verticalLineTo(15.9f)
            curveTo(14.63f, 15.57f, 15.98f, 14.44f, 16.61f, 12.94f)
            curveTo(19.08f, 12.63f, 21f, 10.55f, 21f, 8f)
            verticalLineTo(7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
            close()

            // Left handle cutout
            moveTo(5f, 8f)
            verticalLineTo(7f)
            horizontalLineTo(7f)
            verticalLineTo(10.82f)
            curveTo(5.84f, 10.4f, 5f, 9.3f, 5f, 8f)
            close()

            // Right handle cutout
            moveTo(19f, 8f)
            curveTo(19f, 9.3f, 18.16f, 10.4f, 17f, 10.82f)
            verticalLineTo(7f)
            horizontalLineTo(19f)
            verticalLineTo(8f)
            close()
        }
    }.build()
}

@Composable
fun LeaderboardDialog(
    playerCount: Int,
    entries: List<LeaderboardEntry>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val modeTitle = ModeLeaderboard.modeTitle(playerCount)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LeaderboardCardContent(
            playerCount = playerCount,
            entries = entries,
            onDismiss = onDismiss,
            onRequestClear = { showClearConfirm = true },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear $modeTitle Leaderboard?") },
            text = { Text("All saved $modeTitle fastest times will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClear()
                    },
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun LeaderboardCardContent(
    playerCount: Int,
    entries: List<LeaderboardEntry>,
    onDismiss: () -> Unit,
    onRequestClear: () -> Unit,
    modifier: Modifier = Modifier,
    initialExpandedByRow: Map<Long, Set<Int>> = emptyMap(),
) {
    val modeTitle = ModeLeaderboard.modeTitle(playerCount)
    val isMultiplayer = playerCount > 1

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = TuplesColors.TableSurface,
        tonalElevation = 8.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = TrophyIconVector,
                    contentDescription = null,
                    tint = Color(0xFFF6C453),
                    modifier = Modifier.size(26.dp),
                )
                Column {
                    Text(
                        text = "$modeTitle Leaderboard",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isMultiplayer && entries.isNotEmpty()) {
                            "Fastest 10 $modeTitle times • Tap initials to expand"
                        } else {
                            "Fastest 10 $modeTitle times"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TuplesColors.TableSurfaceElevated)
                        .padding(horizontal = 18.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No $modeTitle completions yet.\nFinish a $playerCount-player game to record your fastest time!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    entries.forEachIndexed { index, entry ->
                        LeaderboardRow(
                            rank = index + 1,
                            entry = entry,
                            isMultiplayer = isMultiplayer,
                            initialExpandedIndices = initialExpandedByRow[entry.id].orEmpty(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (entries.isNotEmpty()) {
                    Arrangement.SpaceBetween
                } else {
                    Arrangement.End
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entries.isNotEmpty()) {
                    TextButton(onClick = onRequestClear) {
                        Text(
                            text = "Clear",
                            color = Color(0xFFFFB4AB),
                        )
                    }
                }
                Button(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaderboardRow(
    rank: Int,
    entry: LeaderboardEntry,
    isMultiplayer: Boolean,
    initialExpandedIndices: Set<Int> = emptySet(),
) {
    var expandedIndices by remember(entry.id) { mutableStateOf(initialExpandedIndices) }

    val badgeColor = when (rank) {
        1 -> Color(0xFFF6C453) // Gold
        2 -> Color(0xFFC9D4DC) // Silver
        3 -> Color(0xFFD98A54) // Bronze
        else -> Color(0xFF4B5563) // Dark grey for 4th-10th place
    }
    val badgeTextColor = if (rank <= 3) Color(0xFF141E1A) else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TuplesColors.TableSurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = badgeTextColor,
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        if (!isMultiplayer || entry.playerNames.size <= 1) {
            Text(
                text = entry.primaryPlayerName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                entry.playerNames.forEachIndexed { playerIndex, fullName ->
                    val isExpanded = playerIndex in expandedIndices
                    val displayLabel = if (isExpanded) {
                        fullName
                    } else {
                        ModeLeaderboard.initialsFor(fullName)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isExpanded) {
                                        TuplesColors.accentForPlayer(playerIndex).copy(alpha = 0.22f)
                                    } else {
                                        Color.White.copy(alpha = 0.06f)
                                    }
                                )
                                .clickable {
                                    expandedIndices = if (isExpanded) {
                                        expandedIndices - playerIndex
                                    } else {
                                        expandedIndices + playerIndex
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = displayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isExpanded) {
                                    TuplesColors.accentForPlayer(playerIndex)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (playerIndex < entry.playerNames.lastIndex) {
                            Text(
                                text = "|",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = TimeFormatter.formatPrecise(entry.elapsedMs),
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = if (rank == 1) Color(0xFFF6C453) else MaterialTheme.colorScheme.primary,
        )
    }
}

@Preview(name = "Solo Leaderboard", widthDp = 360)
@Composable
fun LeaderboardSoloPreview() {
    TuplesTheme {
        LeaderboardCardContent(
            playerCount = 1,
            entries = listOf(
                LeaderboardEntry(1L, listOf("Jonathan"), 142_300L, 1L),
                LeaderboardEntry(2L, listOf("Emily"), 158_700L, 2L),
                LeaderboardEntry(3L, listOf("Player 1"), 191_000L, 3L),
            ),
            onDismiss = {},
            onRequestClear = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
    }
}

@Preview(name = "Trio Leaderboard (Expanded Initials)", widthDp = 360)
@Composable
fun LeaderboardTrioPreview() {
    TuplesTheme {
        LeaderboardCardContent(
            playerCount = 3,
            entries = listOf(
                LeaderboardEntry(1L, listOf("Jonathan", "Emily", "Alex"), 118_400L, 1L),
                LeaderboardEntry(2L, listOf("Player 1", "Player 2", "Player 3"), 134_900L, 2L),
                LeaderboardEntry(3L, listOf("Jonathan", "Emily", "Sam"), 151_200L, 3L),
            ),
            onDismiss = {},
            onRequestClear = {},
            initialExpandedByRow = mapOf(
                1L to setOf(0),
                2L to setOf(0),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
    }
}
