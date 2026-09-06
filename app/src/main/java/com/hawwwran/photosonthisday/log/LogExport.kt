package com.hawwwran.photosonthisday.log

import android.content.Context
import android.os.Build
import com.hawwwran.photosonthisday.data.SHARE_CACHE_DIR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

/**
 * Writes the rolling log to the cache directory the FileProvider exposes, so Settings can hand it
 * to the share sheet as a `content://` URI. The header names the build and the phone, which is
 * what a log is useless without and what no logger is allowed to say.
 *
 * Returns null when the file cannot be written; the caller says so and nothing else happens.
 */
suspend fun exportLog(context: Context): File? = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, SHARE_CACHE_DIR)
    val target = File(dir, "OnThisDay-log-${LocalDate.now()}.txt")
    val lines = LogFile.snapshot()
    try {
        dir.mkdirs()
        target.bufferedWriter().use { out ->
            out.append(header(context, lines.size))
            lines.forEach { out.append(it).append('\n') }
        }
    } catch (e: IOException) {
        return@withContext null
    }
    target
}

private fun header(context: Context, lineCount: Int): String {
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"
    return buildString {
        append("On This Day v").append(version).append('\n')
        append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append(", Android ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        append("exported ").append(LocalDate.now()).append(", ")
            .append(lineCount).append(" of at most ").append(LogFile.MAX_LINES).append(" lines\n\n")
    }
}
