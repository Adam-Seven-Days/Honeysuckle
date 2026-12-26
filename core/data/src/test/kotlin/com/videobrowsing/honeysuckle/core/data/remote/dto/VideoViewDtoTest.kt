package com.videobrowsing.honeysuckle.core.data.remote.dto

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class VideoViewDtoTest {
    @Test
    fun ugcSeasonMapsEpisodesAndMetadata() {
        val dto = VideoViewDto.from(
            Json.parseToJsonElement(
                """
                {
                  "bvid": "BV1xx411c7mD",
                  "ugc_season": {
                    "id": 123,
                    "title": "测试合集",
                    "cover": "http://example.com/season.jpg",
                    "intro": "合集简介",
                    "ep_count": 2,
                    "episodes": [
                      {
                        "bvid": "BV1xx411c7mD",
                        "cid": 1001,
                        "aid": 2001,
                        "title": "第一集",
                        "cover": "http://example.com/ep1.jpg",
                        "duration": 90
                      },
                      {
                        "bvid": "BV1xx411c7mE",
                        "cid": 1002,
                        "aid": 2002,
                        "title": "第二集",
                        "cover": "http://example.com/ep2.jpg",
                        "duration": 120
                      }
                    ]
                  }
                }
                """.trimIndent(),
            ).jsonObject,
        )

        val season = assertNotNull(dto?.toDomain()?.season)
        assertEquals(123L, season.id)
        assertEquals("测试合集", season.title)
        assertEquals("https://example.com/season.jpg", season.coverUrl)
        assertEquals("合集简介", season.description)
        assertEquals(2, season.totalCount)
        assertEquals(2, season.episodes.size)
        assertEquals("BV1xx411c7mE", season.episodes[1].bvid)
        assertEquals(1002L, season.episodes[1].cid)
        assertEquals(120, season.episodes[1].durationSec)
    }

    @Test
    fun missingOrEmptySeasonStaysNull() {
        val missing = VideoViewDto.from(
            Json.parseToJsonElement("""{"bvid":"BV1xx411c7mD"}""").jsonObject,
        )
        val empty = VideoViewDto.from(
            Json.parseToJsonElement(
                """{"bvid":"BV1xx411c7mD","ugc_season":{"id":1,"episodes":[]}}""",
            ).jsonObject,
        )

        assertNull(missing?.toDomain()?.season)
        assertNull(empty?.toDomain()?.season)
    }

    @Test
    fun ugcSeasonReadsSectionsEpisodesWithArcAndPageFallbacks() {
        val dto = VideoViewDto.from(Json.parseToJsonElement(SECTIONED_SEASON_JSON).jsonObject)

        val season = assertNotNull(dto?.toDomain()?.season)
        assertEquals(456L, season.id)
        assertEquals("分节合集", season.title)
        assertEquals("https://example.com/arc1.jpg", season.coverUrl)
        assertEquals(3, season.totalCount)
        assertEquals(listOf("BV1xx411c7mD", "BV1xx411c7mE", "BV1xx411c7mF"), season.episodes.map { it.bvid })
        val first = season.episodes[0]
        assertEquals(1001L, first.cid)
        assertEquals(2001L, first.aid)
        assertEquals("第一集", first.title)
        assertEquals("https://example.com/arc1.jpg", first.coverUrl)
        assertEquals(90, first.durationSec)
        val third = season.episodes[2]
        assertEquals(1003L, third.cid)
        assertEquals(2003L, third.aid)
        assertEquals("花絮一", third.title)
        assertEquals(30, third.durationSec)
    }

    @Test
    fun episodeWithoutBvidIsSkipped() {
        val dto = VideoViewDto.from(
            Json.parseToJsonElement(
                """
                {
                  "bvid": "BV1xx411c7mD",
                  "ugc_season": {
                    "id": 1,
                    "episodes": [
                      {"cid": 1001, "title": "坏选集"},
                      {"bvid": "BV1xx411c7mE", "cid": 1002, "title": "有效选集"}
                    ]
                  }
                }
                """.trimIndent(),
            ).jsonObject,
        )

        val season = assertNotNull(dto?.toDomain()?.season)
        assertEquals(1, season.episodes.size)
        assertEquals("BV1xx411c7mE", season.episodes.single().bvid)
        assertEquals(1, season.totalCount)
    }
}

private val SECTIONED_SEASON_JSON = """
    {
      "bvid": "BV1xx411c7mD",
      "ugc_season": {
        "id": 456,
        "title": "分节合集",
        "cover": "",
        "intro": "合集简介",
        "ep_count": 3,
        "episodes": [
          {"bvid": "BV1xx411c7mD", "cid": 1001, "title": "顶层重复项"}
        ],
        "sections": [
          {
            "title": "正片",
            "episodes": [
              {
                "bvid": "BV1xx411c7mD",
                "arc": {
                  "aid": 2001,
                  "cid": 1001,
                  "bvid": "BV1xx411c7mD",
                  "title": "第一集",
                  "pic": "http://example.com/arc1.jpg",
                  "duration": 90
                },
                "page": {"cid": 1001, "part": "第一集"}
              },
              {
                "aid": 2002,
                "bvid": "BV1xx411c7mE",
                "title": "第二集",
                "cover": "http://example.com/ep2.jpg",
                "duration": 120
              }
            ]
          },
          {
            "title": "花絮",
            "episodes": [
              {
                "arc": {
                  "aid": 2003,
                  "bvid": "BV1xx411c7mF",
                  "title": "花絮一",
                  "pic": "http://example.com/arc3.jpg",
                  "duration": 30
                },
                "page": {"cid": 1003}
              }
            ]
          }
        ]
      }
    }
""".trimIndent()
