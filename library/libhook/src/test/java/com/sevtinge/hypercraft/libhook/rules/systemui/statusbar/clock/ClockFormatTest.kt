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
}
