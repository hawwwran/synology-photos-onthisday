package com.hawwwran.photosonthisday.session

import android.util.Log
import com.hawwwran.photosonthisday.log.LogFile

/**
 * The shape of a session's life, which the api log alone does not show: a login that DSM accepted
 * looks the same as any other ok, and a wipe makes no call at all. Never the account name, the NAS
 * address or the session id, so `LoggingRuleTest`'s rule holds: [record] takes an event, not text.
 */
internal enum class SessionEvent(val text: String) {
    SIGNED_IN("signed in"),
    SIGNED_OUT("signed out"),
    EXPIRY_REPORTED("expiry reported by a call"),
    ACCOUNT_CHANGED("account changed; wiping the previous account's data"),
}

internal object SessionLog {
    private const val TAG = "OtdSession"

    fun record(event: SessionEvent) {
        Log.i(TAG, event.text)
        LogFile.write(TAG, event.text)
    }
}
