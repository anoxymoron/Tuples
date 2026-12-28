package com.anoxymoron.tuples.core

data class LeaderboardEntry(
    val id: Long,
    val playerNames: List<String>,
    val elapsedMs: Long,
    val recordedAtMs: Long,
) {
    val primaryPlayerName: String
        get() = playerNames.firstOrNull().orEmpty()
}

object ModeLeaderboard {
    const val MAX_ENTRIES = 10

    fun modeTitle(playerCount: Int): String = when (playerCount) {
        1 -> "Solo"
        2 -> "Duo"
        3 -> "Trio"
        4 -> "Quad"
        else -> "$playerCount-Player"
    }

    /**
     * Converts a player name into compact initials for multiplayer leaderboards:
     * - "Player 1" -> "P1"
     * - "Jonathan" -> "J"
     * - "Mary Jane" -> "MJ"
     */
    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return "?"
        if (parts.size == 1) {
            return parts[0].first().uppercaseChar().toString()
        }
        val firstInitial = parts[0].first().uppercaseChar()
        val second = parts[1]
        return if (second.all { it.isDigit() }) {
            "$firstInitial$second"
        } else {
            "$firstInitial${second.first().uppercaseChar()}"
        }
    }

    /**
     * Inserts [entry], keeps the fastest [MAX_ENTRIES] times (tie-broken by earliest record),
     * and returns the updated list alongside the 1-based rank of [entry] (or null if it did not
     * place in the top [MAX_ENTRIES]).
     */
    fun record(
        existing: List<LeaderboardEntry>,
        entry: LeaderboardEntry,
    ): Pair<List<LeaderboardEntry>, Int?> {
        val sorted = (existing + entry)
            .sortedWith(compareBy<LeaderboardEntry> { it.elapsedMs }.thenBy { it.recordedAtMs })
            .take(MAX_ENTRIES)
        val index = sorted.indexOfFirst { it.id == entry.id }
        val rank = if (index >= 0) index + 1 else null
        return sorted to rank
    }
}

object TimeFormatter {
    fun formatClock(elapsedMs: Long): String {
        val totalSeconds = (elapsedMs.coerceAtLeast(0L)) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        } else {
            "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        }
    }

    fun formatPrecise(elapsedMs: Long): String {
        val safeMs = elapsedMs.coerceAtLeast(0L)
        val tenths = (safeMs % 1_000L) / 100L
        return "${formatClock(safeMs)}.$tenths"
    }
}
