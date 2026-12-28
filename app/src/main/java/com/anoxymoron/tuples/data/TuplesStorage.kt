package com.anoxymoron.tuples.data

import android.content.Context
import androidx.core.content.edit
import com.anoxymoron.tuples.core.GameConfig
import com.anoxymoron.tuples.core.InvalidClaimPenalty
import com.anoxymoron.tuples.core.LeaderboardEntry
import com.anoxymoron.tuples.core.ModeLeaderboard
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class TuplesStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateClientId(): String {
        val existing = prefs.getString(KEY_CLIENT_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit { putString(KEY_CLIENT_ID, generated) }
        return generated
    }

    fun loadConfig(): GameConfig {
        val playerCount = prefs.getInt(KEY_PLAYER_COUNT, 2)
            .coerceIn(GameConfig.MIN_PLAYERS, GameConfig.MAX_PLAYERS)
        val claimDurationSeconds = prefs.getInt(KEY_CLAIM_DURATION_SECONDS, 5)
            .coerceIn(GameConfig.MIN_CLAIM_SECONDS, GameConfig.MAX_CLAIM_SECONDS)
        val penaltyName = prefs.getString(KEY_INVALID_PENALTY, InvalidClaimPenalty.NONE.name)
        val penalty = InvalidClaimPenalty.entries.firstOrNull { it.name == penaltyName }
            ?: InvalidClaimPenalty.NONE
        val cooldownSeconds = prefs.getInt(KEY_COOLDOWN_SECONDS, 0).coerceAtLeast(0)
        val playerNames = List(GameConfig.MAX_PLAYERS) { idx ->
            prefs.getString("$KEY_PLAYER_NAME_PREFIX$idx", null)
                ?.takeIf { it.isNotBlank() }
                ?: GameConfig.DEFAULT_PLAYER_NAMES[idx]
        }

        return GameConfig(
            playerCount = playerCount,
            claimDurationSeconds = claimDurationSeconds,
            invalidClaimPenalty = penalty,
            cooldownSeconds = cooldownSeconds,
            playerNames = playerNames,
        )
    }

    fun saveConfig(config: GameConfig) {
        prefs.edit {
            putInt(KEY_PLAYER_COUNT, config.playerCount)
            putInt(KEY_CLAIM_DURATION_SECONDS, config.claimDurationSeconds)
            putString(KEY_INVALID_PENALTY, config.invalidClaimPenalty.name)
            putInt(KEY_COOLDOWN_SECONDS, config.cooldownSeconds)
            for (idx in 0 until GameConfig.MAX_PLAYERS) {
                putString("$KEY_PLAYER_NAME_PREFIX$idx", config.nameForPlayer(idx))
            }
        }
    }

    fun loadLeaderboard(playerCount: Int): List<LeaderboardEntry> {
        val key = leaderboardKeyFor(playerCount)
        val raw = prefs.getString(key, null)
            ?: (if (playerCount == 1) prefs.getString(KEY_LEGACY_SOLO_LEADERBOARD, null) else null)
            ?: return emptyList()

        return runCatching {
            val array = JSONArray(raw)
            val entries = ArrayList<LeaderboardEntry>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val names = parsePlayerNames(obj)
                entries.add(
                    LeaderboardEntry(
                        id = obj.getLong("id"),
                        playerNames = names,
                        elapsedMs = obj.getLong("elapsedMs"),
                        recordedAtMs = obj.getLong("recordedAtMs"),
                    )
                )
            }
            entries
                .sortedWith(compareBy<LeaderboardEntry> { it.elapsedMs }.thenBy { it.recordedAtMs })
                .take(ModeLeaderboard.MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun saveLeaderboard(playerCount: Int, entries: List<LeaderboardEntry>) {
        val array = JSONArray()
        entries.take(ModeLeaderboard.MAX_ENTRIES).forEach { entry ->
            val namesArray = JSONArray()
            entry.playerNames.forEach { namesArray.put(it) }
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("playerNames", namesArray)
                    put("elapsedMs", entry.elapsedMs)
                    put("recordedAtMs", entry.recordedAtMs)
                }
            )
        }
        prefs.edit {
            putString(leaderboardKeyFor(playerCount), array.toString())
        }
    }

    fun clearLeaderboard(playerCount: Int) {
        prefs.edit {
            remove(leaderboardKeyFor(playerCount))
            if (playerCount == 1) {
                remove(KEY_LEGACY_SOLO_LEADERBOARD)
            }
        }
    }

    private fun parsePlayerNames(obj: JSONObject): List<String> {
        val namesArray = obj.optJSONArray("playerNames")
        if (namesArray != null) {
            return List(namesArray.length()) { idx -> namesArray.getString(idx) }
        }
        // Backward compatibility with earlier single-player schema
        val legacyName = obj.optString("playerName", "")
        return if (legacyName.isNotEmpty()) listOf(legacyName) else emptyList()
    }

    private fun leaderboardKeyFor(playerCount: Int): String =
        "$KEY_LEADERBOARD_PREFIX${playerCount}_json"

    private companion object {
        const val PREFS_NAME = "tuples_prefs"
        const val KEY_PLAYER_COUNT = "player_count"
        const val KEY_CLAIM_DURATION_SECONDS = "claim_duration_seconds"
        const val KEY_INVALID_PENALTY = "invalid_claim_penalty"
        const val KEY_COOLDOWN_SECONDS = "cooldown_seconds"
        const val KEY_PLAYER_NAME_PREFIX = "player_name_"
        const val KEY_LEGACY_SOLO_LEADERBOARD = "solo_leaderboard_json"
        const val KEY_LEADERBOARD_PREFIX = "leaderboard_mode_"
        const val KEY_CLIENT_ID = "device_client_id"
    }
}
