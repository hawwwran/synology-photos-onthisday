package com.hawwwran.photosonthisday.update

import android.util.Log
import com.hawwwran.photosonthisday.log.LogFile

/**
 * The update flow's log lines: a reason class and, at most, an exception's class name. Never a
 * message, a URL or a file path, so the same rule as `ApiLog` holds here (`LoggingRuleTest`).
 */
internal object UpdateLog {
    private const val TAG = "OtdUpdate"

    fun downloadFailed(reason: UpdateFailure, cause: Exception? = null) {
        val line = "download failed: $reason ${cause?.javaClass?.simpleName.orEmpty()}"
        Log.i(TAG, line)
        LogFile.write(TAG, line)
    }

    fun installFailed(cause: Exception) {
        val line = "install error: ${cause.javaClass.simpleName}"
        Log.i(TAG, line)
        LogFile.write(TAG, line)
    }

    fun settingsRedirectFailed(cause: Exception) {
        val line = "settings redirect failed: ${cause.javaClass.simpleName}"
        Log.i(TAG, line)
        LogFile.write(TAG, line)
    }
}
