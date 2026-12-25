package com.music.bitchord.crash

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReporterTest {
    @Test
    fun traceKeepsCausesAndLocationsWithoutExceptionText() {
        val cause = IllegalArgumentException("private argument")
        val failure = IllegalStateException("private request", cause)
        failure.addSuppressed(Exception("private note"))
        val trace = CrashReporter.diagnosticTrace(failure)

        assertTrue(trace.contains("java.lang.IllegalStateException"))
        assertTrue(trace.contains("Caused by: java.lang.IllegalArgumentException"))
        assertTrue(trace.contains("CrashReporterTest.kt:"))
        assertFalse(trace.contains("private"))
    }

    @Test
    fun traceStopsAtACycle() {
        val first = IllegalArgumentException()
        val second = IllegalStateException(first)
        first.initCause(second)
        val trace = CrashReporter.diagnosticTrace(first)
        assertTrue(trace.lineSequence().count { it.startsWith("Caused by: ") } == 1)
    }
}
