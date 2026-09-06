package com.hawwwran.photosonthisday.data

import android.util.Log
import com.hawwwran.photosonthisday.api.Space
import com.hawwwran.photosonthisday.log.LogFile

/**
 * The index's log lines: counts and a namespace name, never a day, a photo, or anything from a
 * response. The same rule as `ApiLog` (call name and code, nothing else), checked by
 * `LoggingRuleTest`.
 */
internal object IndexLog {
    private const val TAG = "PhotosIndex"

    fun countMismatch(space: Space, flattened: Int, reported: Int) {
        val line = "${space.name}: histogram sums to $flattened, count says $reported; index refreshed anyway"
        Log.w(TAG, line)
        LogFile.write(TAG, line)
    }

    /** A day fetch disagreed with the histogram. [fetched] counts what the server sent, [dropped] of those had no thumbnail. */
    fun dayCountMismatch(fetched: Int, dropped: Int, expected: Int) {
        val line = "day fetch: $fetched items ($dropped without thumbnail), histogram says $expected; refresh scheduled"
        Log.w(TAG, line)
        LogFile.write(TAG, line)
    }
}
