package com.sevtinge.hypercraft.libhook.rules.systemui.statusbar.clock

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockFormatTest {

    @Test
    fun addsMarkerToTwentyFourHourFormat() {
        assertEquals("hh:mm a", ClockFormat.withAmPm("HH:mm", true))
    }

    @Test
    fun addsMarkerToSingleHourToken() {
        assertEquals("h:mm a", ClockFormat.withAmPm("H:mm", true))
    }

    @Test
    fun keepsExistingMarker() {
        assertEquals("hh:mm a", ClockFormat.withAmPm("hh:mm a", true))
    }

    @Test
    fun leavesDateOnlyLineUntouched() {
        assertEquals("M/d E", ClockFormat.withAmPm("M/d E", true))
    }

    @Test
    fun convertsEveryTimeLineInTwoLinePattern() {
        assertEquals(
            "hh:mm a\nM/d E",
            ClockFormat.withAmPm("HH:mm\nM/d E", true),
        )
    }

    @Test
    fun removesMarkerAndRestoresTwentyFourHourFormat() {
        assertEquals("HH:mm", ClockFormat.withAmPm("hh:mm a", false))
    }

    @Test
    fun removingMarkerLeavesOnlyTimeLineChanged() {
        assertEquals(
            "HH:mm\nM/d E",
            ClockFormat.withAmPm("hh:mm a\nM/d E", false),
        )
    }

    @Test
    fun missingMarkerIsLeftAloneWhenDisabling() {
        assertEquals("hh:mm", ClockFormat.withAmPm("hh:mm", false))
    }

    @Test
    fun emptyPatternStaysEmpty() {
        assertEquals("", ClockFormat.withAmPm("", true))
    }

    @Test
    fun convertsHoursWhenTheMarkerAlreadyExists() {
        assertEquals("hh:mm a", ClockFormat.withAmPm("HH:mm a", true))
        assertEquals("h:mm a", ClockFormat.withAmPm("H:mm a", true))
    }

    @Test
    fun doesNotAppendASecondMarker() {
        assertEquals("a hh:mm", ClockFormat.withAmPm("a hh:mm", true))
        assertEquals("hh:mm a", ClockFormat.withAmPm("hh:mm a", true))
    }

    @Test
    fun removesALeadingMarker() {
        assertEquals("HH:mm", ClockFormat.withAmPm("a hh:mm", false))
    }

    @Test
    fun leavesQuotedHourLettersAlone() {
        assertEquals("hh:mm 'H' a", ClockFormat.withAmPm("hh:mm 'H'", true))
        assertEquals("HH:mm 'H'", ClockFormat.withAmPm("hh:mm 'H' a", false))
    }

    @Test
    fun leavesQuotedTextContainingATimeLetterUntouched() {
        assertEquals("M/d 'Hours'", ClockFormat.withAmPm("M/d 'Hours'", true))
        assertEquals("M/d 'h'", ClockFormat.withAmPm("M/d 'h'", false))
    }

    @Test
    fun convertingTwentyFourHourKToken() {
        assertEquals("h:mm a", ClockFormat.withAmPm("k:mm", true))
    }

    @Test
    fun treatsDoubledQuotesAsLiteralApostrophes() {
        assertEquals("''hh:mm a", ClockFormat.withAmPm("''HH:mm", true))
        assertEquals("''HH:mm", ClockFormat.withAmPm("''hh:mm a", false))
    }

    @Test
    fun isIdempotent() {
        val once = ClockFormat.withAmPm("HH:mm a", true)
        assertEquals(once, ClockFormat.withAmPm(once, true))
        val removed = ClockFormat.withAmPm("hh:mm a", false)
        assertEquals(removed, ClockFormat.withAmPm(removed, false))
    }
}
