package com.anoxymoron.tuples.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.InvalidClaimPenalty
import com.anoxymoron.tuples.ui.theme.TuplesColors
import kotlin.math.roundToInt

@Composable
fun SettingsDialog(
    currentConfig: GameConfig,
    onDismiss: () -> Unit,
    onApply: (GameConfig) -> Unit,
) {
    var playerCount by remember(currentConfig) { mutableIntStateOf(currentConfig.playerCount) }
    var claimSeconds by remember(currentConfig) { mutableIntStateOf(currentConfig.claimDurationSeconds) }
    var penalty by remember(currentConfig) { mutableStateOf(currentConfig.invalidClaimPenalty) }
    var cooldownSeconds by remember(currentConfig) { mutableIntStateOf(currentConfig.cooldownSeconds) }
    val playerNames = remember(currentConfig) {
        mutableStateListOf<String>().apply {
            repeat(GameConfig.MAX_PLAYERS) { idx ->
                add(currentConfig.nameForPlayer(idx))
            }
        }
    }

    val cooldownOptions = listOf(0, 3, 5, 10)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = TuplesColors.TableSurface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Game Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )

                // Player count
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Players",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (count in GameConfig.MIN_PLAYERS..GameConfig.MAX_PLAYERS) {
                            FilterChip(
                                selected = playerCount == count,
                                onClick = { playerCount = count },
                                label = { Text("$count") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (playerCount != currentConfig.playerCount) {
                        Text(
                            text = "Changing player count will start a new game.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }

                // Claim duration
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Claim Time Limit",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${claimSeconds}s",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Slider(
                        value = claimSeconds.toFloat(),
                        onValueChange = { claimSeconds = it.roundToInt() },
                        valueRange = 3f..15f,
                        steps = 11,
                    )
                    if (playerCount == 1) {
                        Text(
                            text = "Applies to 2–4 player games.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = TuplesColors.TableBorder)

                // Invalid claim / timeout point penalty
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Invalid Set / Timeout Penalty",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = penalty == InvalidClaimPenalty.NONE,
                            onClick = { penalty = InvalidClaimPenalty.NONE },
                            label = { Text("No Penalty") },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = penalty == InvalidClaimPenalty.MINUS_ONE_POINT,
                            onClick = { penalty = InvalidClaimPenalty.MINUS_ONE_POINT },
                            label = { Text("-1 Point") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Cooldown lockout
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Invalid Set / Timeout Cooldown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        cooldownOptions.forEach { seconds ->
                            FilterChip(
                                selected = cooldownSeconds == seconds,
                                onClick = { cooldownSeconds = seconds },
                                label = { Text(if (seconds == 0) "Off" else "${seconds}s") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = TuplesColors.TableBorder)

                // Player names
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Player Names",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    for (idx in 0 until playerCount) {
                        OutlinedTextField(
                            value = playerNames[idx],
                            onValueChange = { playerNames[idx] = it.take(18) },
                            label = { Text("Player ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onApply(
                                GameConfig(
                                    playerCount = playerCount,
                                    claimDurationSeconds = claimSeconds,
                                    invalidClaimPenalty = penalty,
                                    cooldownSeconds = cooldownSeconds,
                                    playerNames = playerNames.toList(),
                                )
                            )
                        },
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
