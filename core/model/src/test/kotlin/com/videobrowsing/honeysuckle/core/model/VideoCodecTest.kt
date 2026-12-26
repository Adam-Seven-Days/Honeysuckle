package com.videobrowsing.honeysuckle.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class VideoCodecTest {
    @Test
    fun emptySelectionDefaultsToAllCodecs() {
        assertEquals(setOf(VideoCodec.AVC, VideoCodec.HEVC, VideoCodec.AV1), VideoCodec.selectionOf(emptySet()))
        assertEquals(
            listOf(VideoCodec.AV1, VideoCodec.HEVC, VideoCodec.AVC),
            VideoCodec.orderedSelection(emptySet()),
        )
    }

    @Test
    fun unknownIdsDefaultToAllCodecs() {
        assertEquals(
            setOf(VideoCodec.AVC, VideoCodec.HEVC, VideoCodec.AV1),
            VideoCodec.selectionOf(setOf("unknown")),
        )
    }

    @Test
    fun avcAndHevcPreferHevc() {
        assertEquals(
            listOf(VideoCodec.HEVC, VideoCodec.AVC),
            VideoCodec.orderedSelection(setOf("avc", "hevc")),
        )
    }

    @Test
    fun allCodecsAreOrderedFromMostToLeastEfficient() {
        assertEquals(
            listOf(VideoCodec.AV1, VideoCodec.HEVC, VideoCodec.AVC),
            VideoCodec.orderedSelection(setOf("avc", "hevc", "av1")),
        )
    }
}
