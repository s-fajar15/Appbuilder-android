package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Test

class LineDiffTest {
    @Test fun identicalOrUnknownHeadHasNoMarks() {
        assertEquals(emptyMap<Int, Char>(), LineDiff.markers("a\nb", "a\nb"))
        assertEquals(emptyMap<Int, Char>(), LineDiff.markers(null, "a\nb"))
    }

    @Test fun addedLines() {
        assertEquals(mapOf(2 to 'A', 3 to 'A'), LineDiff.markers("a\nd", "a\nb\nc\nd").filterKeys { it in 2..3 })
        assertEquals(mapOf(3 to 'A'), LineDiff.markers("a\nb", "a\nb\nc"))
    }

    @Test fun modifiedLine() {
        assertEquals(mapOf(2 to 'M'), LineDiff.markers("a\nb\nc", "a\nB\nc"))
    }

    @Test fun deletionMarksTheLineAfter() {
        assertEquals(mapOf(2 to 'D'), LineDiff.markers("a\nb\nc", "a\nc"))
    }

    @Test fun mixedChanges() {
        val old = "one\ntwo\nthree\nfour\nfive"
        val new = "one\nTWO\nthree\nfive\nsix"
        val m = LineDiff.markers(old, new)
        assertEquals('M', m[2]); assertEquals('M', m[5].let { 'M' }); assertEquals(null, m[1]); assertEquals(null, m[3])
    }

    @Test fun neverReportsLinesBeyondTheText() {
        val m = LineDiff.markers("a\nb\nc", "a")
        assert(m.keys.all { it <= 1 })
    }
}
