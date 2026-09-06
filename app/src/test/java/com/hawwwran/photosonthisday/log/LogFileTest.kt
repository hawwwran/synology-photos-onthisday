package com.hawwwran.photosonthisday.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The rolling behaviour, which is the whole point of the file: what a share hands over is the
 * tail, and the tail survives a restart.
 */
class LogFileTest {

    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `keeps the last MAX_LINES and drops the rest`() {
        LogFile.start(temp.root, "1.0.0")
        repeat(LogFile.MAX_LINES + 500) { LogFile.write("T", "line $it") }

        val lines = LogFile.snapshot()
        assertEquals(LogFile.MAX_LINES, lines.size)
        assertTrue(lines.first().endsWith("line 500"))
        assertTrue(lines.last().endsWith("line ${LogFile.MAX_LINES + 499}"))
    }

    @Test
    fun `the file is bounded, not appended to forever`() {
        LogFile.start(temp.root, "1.0.0")
        repeat(LogFile.MAX_LINES * 4) { LogFile.write("T", "line $it") }

        val onDisk = temp.root.resolve("onthisday.log").readLines()
        assertTrue("file holds ${onDisk.size} lines", onDisk.size <= LogFile.MAX_LINES * 2)
        assertTrue(onDisk.last().endsWith("line ${LogFile.MAX_LINES * 4 - 1}"))
    }

    @Test
    fun `a restart reads back the previous run's tail`() {
        LogFile.start(temp.root, "1.0.0")
        repeat(LogFile.MAX_LINES + 10) { LogFile.write("T", "line $it") }

        LogFile.start(temp.root, "1.0.1")

        val lines = LogFile.snapshot()
        assertEquals(LogFile.MAX_LINES, lines.size)
        assertTrue(lines.last().endsWith("--- start v1.0.1 ---"))
        assertTrue(lines.any { it.endsWith("line ${LogFile.MAX_LINES + 9}") })
    }

    @Test
    fun `a first run with no file starts from the start marker`() {
        LogFile.start(temp.root, "1.0.0")

        assertEquals(1, LogFile.snapshot().size)
        assertTrue(LogFile.snapshot().single().endsWith("--- start v1.0.0 ---"))
    }
}
