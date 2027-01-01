package com.whytshadow.rootine.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewer("v1.10.0", "1.9.3"))
        assertTrue(isNewer("1.2.1", "1.2"))
        assertFalse(isNewer("v1.2.0", "1.2.0"))
        assertFalse(isNewer("1.1.9", "1.2.0"))
    }

    @Test
    fun notesBecomePlainBulletsWithoutChangelogLink() {
        val md = "## What's new\n- Fix **stale** tasks\n* Swipe views\n\n**Full changelog**: https://example.com/compare"
        assertEquals("What's new\n• Fix stale tasks\n• Swipe views", plainNotes(md))
    }
}