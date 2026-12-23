package com.localblock.app

import android.content.Context
import android.content.SharedPreferences

/**
 * Local-only session store backed by [SharedPreferences].
 * Tracks blocked app packages, normal blocking sessions, and optional Strict Mode sessions.
 */
class BlockSessionStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val blockedPackages: Set<String>
        get() = prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    val blockEndEpochMs: Long
        get() = prefs.getLong(KEY_BLOCK_END_EPOCH_MS, 0L)

    val strictModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_STRICT_MODE_ENABLED, false)

    val strictEndEpochMs: Long
        get() = prefs.getLong(KEY_STRICT_END_EPOCH_MS, 0L)

    fun startSession(packages: Set<String>, durationMinutes: Long) {
        if (isStrictModeActive()) return
        val safeDurationMs = durationMinutes.coerceAtLeast(1L) * 60_000L
        val endEpochMs = System.currentTimeMillis() + safeDurationMs
        prefs.edit()
            .putStringSet(KEY_BLOCKED_PACKAGES, packages.toSet())
            .putLong(KEY_BLOCK_END_EPOCH_MS, endEpochMs)
            .putBoolean(KEY_STRICT_MODE_ENABLED, false)
            .putLong(KEY_STRICT_END_EPOCH_MS, 0L)
            .apply()
    }

    fun startStrictSession(packages: Set<String>, durationMinutes: Long) {
        val safeDurationMs = durationMinutes.coerceAtLeast(1L) * 60_000L
        val endEpochMs = System.currentTimeMillis() + safeDurationMs
        prefs.edit()
            .putStringSet(KEY_BLOCKED_PACKAGES, packages.toSet())
            .putLong(KEY_BLOCK_END_EPOCH_MS, endEpochMs)
            .putBoolean(KEY_STRICT_MODE_ENABLED, true)
            .putLong(KEY_STRICT_END_EPOCH_MS, endEpochMs)
            .apply()
    }

    /**
     * Clears the active session only if Strict Mode is not currently active.
     * Returns true if the session was cleared, false if blocked by Strict Mode.
     */
    fun clearSession(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (isStrictModeActive(nowEpochMs)) return false
        prefs.edit()
            .putLong(KEY_BLOCK_END_EPOCH_MS, 0L)
            .putBoolean(KEY_STRICT_MODE_ENABLED, false)
            .putLong(KEY_STRICT_END_EPOCH_MS, 0L)
            .apply()
        return true
    }

    fun saveSelectedPackages(packages: Set<String>): Boolean {
        if (isStrictModeActive()) return false
        prefs.edit()
            .putStringSet(KEY_BLOCKED_PACKAGES, packages.toSet())
            .apply()
        return true
    }

    fun isStrictModeActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!strictModeEnabled) return false
        val end = strictEndEpochMs
        return end > 0L && nowEpochMs < end
    }

    fun isBlockingActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (isStrictModeActive(nowEpochMs)) return true
        val end = blockEndEpochMs
        if (end <= 0L) return false
        return nowEpochMs < end && blockedPackages.isNotEmpty()
    }

    fun remainingMillis(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (isStrictModeActive(nowEpochMs)) {
            return (strictEndEpochMs - nowEpochMs).coerceAtLeast(0L)
        }
        if (!isBlockingActive(nowEpochMs)) return 0L
        return (blockEndEpochMs - nowEpochMs).coerceAtLeast(0L)
    }

    companion object {
        private const val PREFS_NAME = "local_block_prefs"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
        private const val KEY_BLOCK_END_EPOCH_MS = "block_end_epoch_ms"
        private const val KEY_STRICT_MODE_ENABLED = "strict_mode_enabled"
        private const val KEY_STRICT_END_EPOCH_MS = "strict_end_epoch_ms"
    }
}
