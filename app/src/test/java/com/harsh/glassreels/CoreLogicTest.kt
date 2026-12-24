package com.harsh.glassreels

import com.harsh.glassreels.data.formatDuration
import com.harsh.glassreels.data.formatSize
import com.harsh.glassreels.ui.neighbourIds
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure-JVM tests of the logic that does not need a device. */
class CoreLogicTest {
    @Test fun durationUnderAnHour() = assertEquals("0:57", formatDuration(57_000))
    @Test fun durationOverAnHour() = assertEquals("1:02:03", formatDuration(3_723_000))
    @Test fun sizeInKilobytes() = assertEquals("512 KB", formatSize(512L * 1024))

    @Test fun windowInTheMiddle() = assertEquals(listOf(2L, 3L, 4L), neighbourIds(listOf(1L, 2L, 3L, 4L, 5L), 3L))
    @Test fun windowAtTheStart() = assertEquals(listOf(1L, 2L), neighbourIds(listOf(1L, 2L, 3L), 1L))
    @Test fun windowAtTheEnd() = assertEquals(listOf(2L, 3L), neighbourIds(listOf(1L, 2L, 3L), 3L))
    @Test fun windowOfOne() = assertEquals(listOf(7L), neighbourIds(listOf(7L), 7L))
    @Test fun windowOfUnknownIdIsEmpty() = assertEquals(emptyList<Long>(), neighbourIds(listOf(1L, 2L), 9L))
}
