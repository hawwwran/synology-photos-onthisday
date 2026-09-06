package com.hawwwran.photosonthisday.log

import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The rolling on-device log: the last [MAX_LINES] lines the loggers wrote, held in memory and
 * mirrored to a file so they survive a restart and can be shared from Settings.
 *
 * What may reach it is the rule that already governs logcat, and it matters more here because a
 * shared log leaves the phone: only the loggers `LoggingRuleTest` names call [write], and none of
 * their functions takes free text, so no response body, session id, share passphrase or URL can
 * land in a file the owner then sends on.
 *
 * Every line is written straight through rather than buffered, because the log exists to explain
 * a crash or a hang and a buffer is what such an exit throws away. The file is appended to and
 * rewritten from the in-memory tail only once it has run [SLACK_LINES] past the cap, so the
 * rewrite costs nothing per line.
 */
object LogFile {

    const val MAX_LINES = 1000

    /** How far the file may run past [MAX_LINES] before it is rewritten. */
    private const val SLACK_LINES = 200
    private const val NAME = "onthisday.log"

    private val lock = Any()
    private val lines = ArrayDeque<String>()
    private var file: File? = null

    /** Lines in the file, which runs ahead of [lines] between rewrites. */
    private var onDisk = 0

    private val stamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    /**
     * Opens `<dir>/onthisday.log`, reads back what the previous run left there and marks the
     * start. [version] is the app's own version name, the one thing a log needs that no logger
     * can say; nothing else free-form is written here.
     */
    fun start(dir: File, version: String) {
        synchronized(lock) {
            val target = File(dir, NAME)
            val previous = try {
                dir.mkdirs()
                if (target.isFile) target.readLines() else emptyList()
            } catch (e: IOException) {
                emptyList()
            }
            lines.clear()
            previous.takeLast(MAX_LINES).forEach(lines::addLast)
            file = target
            append("--- start v$version ---")
            rewrite()
        }
    }

    /** One log line. Only the loggers on `LoggingRuleTest`'s allowlist may call this. */
    fun write(tag: String, message: String) {
        synchronized(lock) {
            append("$tag: $message")
            val target = file ?: return
            try {
                target.appendText(lines.last() + "\n")
                onDisk++
            } catch (e: IOException) {
                return // A logger cannot log its own failure; the in-memory tail still shares.
            }
            if (onDisk > MAX_LINES + SLACK_LINES) rewrite()
        }
    }

    /** The lines a share hands over, oldest first. */
    fun snapshot(): List<String> = synchronized(lock) { lines.toList() }

    private fun append(text: String) {
        lines.addLast("${stamp.format(Instant.now())} $text")
        while (lines.size > MAX_LINES) lines.removeFirst()
    }

    /** Replace the file with the in-memory tail. Called under [lock]. */
    private fun rewrite() {
        val target = file ?: return
        try {
            target.writeText(lines.joinToString(separator = "\n", postfix = if (lines.isEmpty()) "" else "\n"))
        } catch (e: IOException) {
            // Leave the file as it is; the next write appends to whatever survived.
        }
        // Counted as done either way, so a failing disk does not trigger a rewrite per line.
        onDisk = lines.size
    }
}
