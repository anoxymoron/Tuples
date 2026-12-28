package com.anoxymoron.tuples.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anoxymoron.tuples.core.ActiveClaim
import com.anoxymoron.tuples.core.PlayerState
import com.anoxymoron.tuples.ui.theme.TuplesColors
import java.util.Locale

@Composable
fun PlayerBuzzerButton(
    player: PlayerState,
    activeClaim: ActiveClaim?,
    nowMs: Long,
    rotatedUpsideDown: Boolean,
    isGamePlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val accent = TuplesColors.accentForPlayer(player.id)

    val isClaiming = activeClaim?.playerId == player.id
    val isLockedByOther = activeClaim != null && !isClaiming
    val isOnCooldown = !isClaiming && player.isOnCooldown(nowMs)
    val isEnabled = isGamePlaying && !isClaiming && !isLockedByOther && !isOnCooldown

    val containerColor by animateColorAsState(
        targetValue = when {
            isClaiming -> accent
            isOnCooldown -> Color(0xFF422326)
            isLockedByOther -> TuplesColors.TableSurface.copy(alpha = 0.6f)
            else -> TuplesColors.TableSurfaceElevated
        },
        label = "buzzerBg",
    )

    val contentColor = when {
        isClaiming -> Color(0xFF0E1A15)
        isOnCooldown -> Color(0xFFFFB4AB)
        isLockedByOther -> Color(0x88FFFFFF)
        else -> Color(0xFFF6F9F7)
    }

    val borderColor = when {
        isClaiming -> Color.White.copy(alpha = 0.85f)
        isOnCooldown -> Color(0xFFE05A5A)
        isLockedByOther -> TuplesColors.TableBorder.copy(alpha = 0.4f)
        else -> accent
    }

    val selectedCount = if (isClaiming) activeClaim.selectedCardIds.size else 0
    val remainingFraction = if (isClaiming) activeClaim.remainingFraction(nowMs) else 0f
    val remainingSecondsText = if (isClaiming) {
        String.format(Locale.US, "%.1fs", activeClaim.remainingMs(nowMs) / 1000f)
    } else if (isOnCooldown) {
        String.format(Locale.US, "%.1fs", player.cooldownRemainingMs(nowMs) / 1000f)
    } else {
        ""
    }

    val actionLabel = when {
        isClaiming -> "$selectedCount/3 • $remainingSecondsText"
        isOnCooldown -> "WAIT $remainingSecondsText"
        isLockedByOther -> "LOCKED"
        else -> "SET!"
    }

    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .rotate(if (rotatedUpsideDown) 180f else 0f)
            .alpha(if (isLockedByOther) 0.48f else 1f)
            .clip(shape)
            .clickable(enabled = isEnabled) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        shape = shape,
        color = containerColor,
        border = BorderStroke(if (isClaiming) 2.5.dp else 1.5.dp, borderColor),
        shadowElevation = if (isClaiming) 8.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = player.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Score badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isClaiming) {
                                Color.Black.copy(alpha = 0.16f)
                            } else {
                                accent.copy(alpha = 0.22f)
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = player.score.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (isClaiming) contentColor else accent,
                    )
                }
            }

            // Countdown bar along the bottom edge when actively claiming
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Color.Black.copy(alpha = if (isClaiming) 0.22f else 0.08f)),
            ) {
                if (isClaiming) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(remainingFraction)
                            .background(Color.White.copy(alpha = 0.9f)),
                    )
                }
            }
        }
    }
}
