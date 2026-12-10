package com.example.automation

/**
 * One-time codes must not be written to places that outlive the moment they are useful: the
 * execution log is stored on disk and shown in the app, and toasts can be read over a shoulder
 * or captured in screen recordings. Anything that is logged or shown uses this description.
 */
object OtpPrivacy {
    /** For example "6-digit code". Never contains any digit of the real code. */
    fun describe(code: String): String = "${code.count { it.isLetterOrDigit() }}-digit code"
}
