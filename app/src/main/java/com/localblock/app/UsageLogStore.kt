package com.localblock.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

@Immutable
data class UsageSession(
    val packageName: String,
    val startEpochMs: Long,
    val durationMs: Long
)

@Immutable
data class AppUsageTotal(
    val packageName: String,
    val totalDurationMs: Long
)

@Immutable
data class UsageSnapshot(
    val todayTotals: List<AppUsageTotal>,
    val recentSessions: List<UsageSession>
)

/**
 * Local-only foreground app usage log backed by [SharedPreferences] and JSON.
 */
class UsageLogStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun recordSession(packageName: String, startEpochMs: Long, durationMs: Long) {
        if (packageName.isBlank() || durationMs < MIN_DURATION_MS) return

        val existing = readSessions()
        val updated = ArrayList<UsageSession>(minOf(existing.size + 1, MAX_SESSIONS))
        updated.add(UsageSession(packageName, startEpochMs, durationMs))
        val copyLimit = minOf(existing.size, MAX_SESSIONS - 1)
        for (i in 0 until copyLimit) {
            updated.add(existing[i])
        }
        writeSessions(updated)
    }

    /**
     * Reads and parses the usage log once to produce both today's totals and recent sessions.
     * Call off the main thread for best responsiveness.
     */
    @Synchronized
    fun getSnapshot(
        recentLimit: Int = 30,
        nowEpochMs: Long = System.currentTimeMillis()
    ): UsageSnapshot {
        val sessions = readSessions()
        val startOfDay = startOfDayEpochMs(nowEpochMs)
        val totalsByPkg = HashMap<String, Long>()
        for (session in sessions) {
            if (session.startEpochMs >= startOfDay) {
                totalsByPkg[session.packageName] =
                    (totalsByPkg[session.packageName] ?: 0L) + session.durationMs
            }
        }
        val todayTotals = totalsByPkg
            .map { (pkg, total) -> AppUsageTotal(pkg, total) }
            .sortedByDescending { it.totalDurationMs }

        return UsageSnapshot(
            todayTotals = todayTotals,
            recentSessions = sessions.take(recentLimit)
        )
    }

    @Synchronized
    fun clearAll() {
        prefs.edit().remove(KEY_SESSIONS).apply()
    }

    private fun readSessions(): List<UsageSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val pkg = obj.optString("pkg")
                    val start = obj.optLong("start")
                    val dur = obj.optLong("dur")
                    if (pkg.isNotBlank() && dur > 0L) {
                        add(UsageSession(pkg, start, dur))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeSessions(sessions: List<UsageSession>) {
        val array = JSONArray()
        for (session in sessions) {
            val obj = JSONObject()
                .put("pkg", session.packageName)
                .put("start", session.startEpochMs)
                .put("dur", session.durationMs)
            array.put(obj)
        }
        prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
    }

    private fun startOfDayEpochMs(nowEpochMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowEpochMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    companion object {
        private const val PREFS_NAME = "local_block_usage_prefs"
        private const val KEY_SESSIONS = "usage_sessions"
        private const val MAX_SESSIONS = 300
        private const val MIN_DURATION_MS = 2_000L
    }
}
