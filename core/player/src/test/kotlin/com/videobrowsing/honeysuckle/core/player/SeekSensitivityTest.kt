package com.videobrowsing.honeysuckle.core.player

import kotlin.test.Test
import kotlin.test.assertEquals

class SeekSensitivityTest {
    @Test
    fun unknownStorageIdFallsBackToStandard() {
        assertEquals(SeekSensitivity.STANDARD, SeekSensitivity.fromStorageId(""))
        assertEquals(SeekSensitivity.STANDARD, SeekSensitivity.fromStorageId("unknown"))
    }

    @Test
    fun longVideoIsCappedBySensitivitySpan() {
        val hour = 60L * 60_000L
        assertEquals(30_000L, SeekSensitivity.FINE.spanMs(hour))
        assertEquals(60_000L, SeekSensitivity.STANDARD.spanMs(hour))
        assertEquals(180_000L, SeekSensitivity.FAST.spanMs(hour))
    }

    @Test
    fun shortVideoUsesItsFullDurationAsSpan() {
        val tenSeconds = 10_000L
        assertEquals(tenSeconds, SeekSensitivity.STANDARD.spanMs(tenSeconds))
        assertEquals(0L, SeekSensitivity.STANDARD.spanMs(-1L))
    }
}
