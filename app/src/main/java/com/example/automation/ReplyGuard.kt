package com.example.automation

import android.content.Context

/** Explicit per-rule allowlist; wildcard rules never send messages. */
object ReplyGuard {
    fun isAllowed(target: String, actual: String): Boolean =
        target.trim().isNotEmpty() && target.trim() != "*" && target.trim() == actual

    @Synchronized
    fun tryAcquire(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences("auto_reply_rate", Context.MODE_PRIVATE)
        val attempts = prefs.getString("attempts", "").orEmpty().split(',')
            .mapNotNull { it.toLongOrNull() }
            .filter { now - it < 3_600_000L }
        if (attempts.size >= 5) return false
        return prefs.edit().putString("attempts", (attempts + now).joinToString(",")).commit()
    }
}
