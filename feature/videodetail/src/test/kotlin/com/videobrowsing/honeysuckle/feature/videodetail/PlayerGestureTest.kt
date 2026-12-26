package com.videobrowsing.honeysuckle.feature.videodetail

import com.videobrowsing.honeysuckle.core.player.SeekSensitivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayerGestureTest {
    @Test
    fun longVideoDragUsesSensitivitySpanInsteadOfFullDuration() {
        val hour = 60L * 60_000L
        val width = 400
        // 滑 10% 屏宽:旧实现按整段时长会跳 6 分钟;标准档只走 6 秒
        val target = PlayerGesture.seekPosition(
            startMs = 600_000L,
            dragDx = 40f,
            widthPx = width,
            durationMs = hour,
            sensitivity = SeekSensitivity.STANDARD,
        )
        assertEquals(606_000L, target)
    }

    @Test
    fun sensitivityTiersScaleSeekDistance() {
        val hour = 60L * 60_000L
        val fine = PlayerGesture.seekPosition(0L, 100f, 400, hour, SeekSensitivity.FINE)
        val standard = PlayerGesture.seekPosition(0L, 100f, 400, hour, SeekSensitivity.STANDARD)
        val fast = PlayerGesture.seekPosition(0L, 100f, 400, hour, SeekSensitivity.FAST)
        assertEquals(7_500L, fine)
        assertEquals(15_000L, standard)
        assertEquals(45_000L, fast)
        assertTrue(fine < standard && standard < fast)
    }

    @Test
    fun shortVideoUsesFullDurationAndClampsToBounds() {
        val twentySeconds = 20_000L
        // 短于档位跨度:滑满一屏就是整段
        assertEquals(20_000L, PlayerGesture.seekPosition(10_000L, 400f, 400, twentySeconds))
        assertEquals(0L, PlayerGesture.seekPosition(1_000L, -10_000f, 400, twentySeconds))
        assertEquals(20_000L, PlayerGesture.seekPosition(19_000L, 10_000f, 400, twentySeconds))
    }

    @Test
    fun invalidInputsStaySafe() {
        assertEquals(0L, PlayerGesture.seekPosition(5_000L, 100f, 400, 0L))
        assertEquals(5_000L, PlayerGesture.seekPosition(5_000L, 100f, 0, 10_000L))
        assertEquals(10_000L, PlayerGesture.seekPosition(20_000L, 0f, 400, 10_000L))
    }
}
