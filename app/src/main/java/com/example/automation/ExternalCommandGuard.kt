package com.example.automation

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Protects the `vpnflow://rule` deep link and the explicit-intent entry point of
 * [CommandReceiverActivity].
 *
 * Before this guard existed, any web page, QR code or installed app could disable all automation
 * rules, toggle the flashlight or trigger a VPN rule just by opening a link. Now a command runs
 * silently only when it carries the per-install secret token. Everything else needs the user to
 * confirm in a dialog that names who asked.
 */
object ExternalCommandGuard {
    private const val PREFS = "vpnflow_external_commands"
    private const val KEY_TOKEN = "token"
    private const val TOKEN_BYTES = 24

    /** Returns the secret, creating it on first use. Show it only inside the app. */
    @Synchronized
    fun getOrCreateToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TOKEN, null)
        if (existing != null && existing.length >= TOKEN_BYTES * 2) return existing
        val fresh = newToken()
        prefs.edit().putString(KEY_TOKEN, fresh).commit()
        return fresh
    }

    /** Invalidates every link or shortcut that used the old token. */
    @Synchronized
    fun rotateToken(context: Context): String {
        val fresh = newToken()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, fresh).commit()
        return fresh
    }

    fun isTokenValid(context: Context, provided: String?): Boolean {
        if (provided.isNullOrEmpty()) return false
        return constantTimeEquals(getOrCreateToken(context), provided)
    }

    fun newToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Compares without leaking, through timing, how many leading characters matched. */
    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    /** Actions that change several rules at once or run something on the device. */
    fun isHighImpact(ruleName: String, action: String): Boolean {
        val all = ruleName.isBlank() || ruleName.equals("all", ignoreCase = true)
        return all || action == "connect" || action == "run" || action == "disconnect"
    }

    /** Builds a link another app can use, for example `vpnflow://rule?rule_name=Work&action=connect&token=...`. */
    fun buildTrustedLink(context: Context, ruleName: String, action: String): String {
        val encodedName = java.net.URLEncoder.encode(ruleName, "UTF-8")
        return "vpnflow://rule?rule_name=$encodedName&action=$action&token=${getOrCreateToken(context)}"
    }
}
