package com.hawwwran.photosonthisday.api

import android.util.Log
import com.hawwwran.photosonthisday.log.LogFile

/**
 * The only place the network layer writes to the log, so that what it may say is decided
 * once: the call's name and a code. No parameter, no URL, no body, ever. `LoggingRuleTest`
 * checks that no other file logs and that no logger here takes free text.
 *
 * Every line also goes to [LogFile], which Settings can share, so the rule is what keeps a
 * shared log free of anything private.
 */
internal object ApiLog {
    private const val TAG = "PhotosApi"

    fun ok(call: ApiCall) {
        val line = "${call.name}: ok"
        Log.d(TAG, line)
        LogFile.write(TAG, line)
    }

    /** [ApiFailure] builds its message from the call name and a code or a fixed detail (`HardeningTest`). */
    fun failure(failure: ApiFailure) {
        val line = failure.message ?: failure.javaClass.simpleName
        Log.w(TAG, line)
        LogFile.write(TAG, line)
    }
}
