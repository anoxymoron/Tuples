package com.anoxymoron.tuples.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object TuplesColors {
    // Tabletop felt surface palette
    val TableBackground = Color(0xFF13241E)
    val TableSurface = Color(0xFF1B332A)
    val TableSurfaceElevated = Color(0xFF244337)
    val TableBorder = Color(0xFF315A4A)

    // Physical card colors
    val CardBackground = Color(0xFFFCFBF6)
    val CardBorder = Color(0xFFE0DACB)
    val EmptySlotBorder = Color(0x33FFFFFF)

    // Classic high-contrast Set card ink colors
    val SetRed = Color(0xFFD92B3A)
    val SetGreen = Color(0xFF178A4C)
    val SetPurple = Color(0xFF6B2CA0)

    // Distinct accent colors for up to 4 players
    val PlayerAccents = listOf(
        Color(0xFFF4A259), // Player 1: Warm Gold
        Color(0xFF38BDF8), // Player 2: Sky Blue
        Color(0xFFFB7185), // Player 3: Coral Rose
        Color(0xFF4ADE80), // Player 4: Mint Green
    )

    val FeedbackSuccess = Color(0xFF1B7A4A)
    val FeedbackError = Color(0xFFB8323A)
    val FeedbackNoSet = Color(0xFFC47D18)
    val FeedbackInfo = Color(0xFF2D5970)

    fun accentForPlayer(playerId: Int): Color =
        PlayerAccents[playerId.mod(PlayerAccents.size)]
}

private val TuplesColorScheme = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF0A2416),
    primaryContainer = Color(0xFF1F4D37),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF08202E),
    background = TuplesColors.TableBackground,
    onBackground = Color(0xFFF2F5F3),
    surface = TuplesColors.TableSurface,
    onSurface = Color(0xFFF2F5F3),
    surfaceVariant = TuplesColors.TableSurfaceElevated,
    onSurfaceVariant = Color(0xFFC2D4CC),
    outline = TuplesColors.TableBorder,
)

@Composable
fun TuplesTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TuplesColorScheme,
        content = content,
    )
}
