package com.videobrowsing.honeysuckle.core.data.playback

import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.data.di.IoDispatcher
import com.videobrowsing.honeysuckle.core.data.remote.PlayUrlApi
import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.network.client.HsyHttpClients
import com.videobrowsing.honeysuckle.core.network.headers.HsyChannel
import com.videobrowsing.honeysuckle.core.network.headers.HsyHeaderFactory
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * [PlaybackDiagnosticsRepository] 的实现。
 *
 * CDN 探测只发 `Range: bytes=0-1023`,与下载器的请求头口径一致(CDN 不在主通道拦截器域名表里,
 * 缺 Referer/UA 时部分节点会回 403);探测失败只回报,不抛异常。
 */
@Singleton
class DefaultPlaybackDiagnosticsRepository @Inject constructor(
    private val playUrlApi: PlayUrlApi,
    private val clients: HsyHttpClients,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PlaybackDiagnosticsRepository {

    override suspend fun inspect(bvid: String, cid: Long): HsyResult<PlayUrlInspection> =
        withContext(ioDispatcher) { playUrlApi.inspect(bvid, cid) }

    override suspend fun probeCdn(url: String, bvid: String): CdnProbeResult = withContext(ioDispatcher) {
        val started = System.nanoTime()
        val request = try {
            Request.Builder()
                .url(url)
                .get()
                .header("Range", PROBE_RANGE)
                .apply {
                    HsyHeaderFactory.webHeaders(HsyChannel.WEB, referer = "https://www.bilibili.com/video/$bvid")
                        .forEach { (name, value) -> header(name, value) }
                }
                .build()
        } catch (e: IllegalArgumentException) {
            return@withContext CdnProbeResult(false, error = e.message ?: "地址格式非法")
        }

        try {
            clients.web.current().newCall(request).execute().use { response ->
                val elapsed = (System.nanoTime() - started) / NANOS_PER_MILLI
                if (response.isSuccessful) {
                    CdnProbeResult(reachable = true, httpStatus = response.code, elapsedMs = elapsed)
                } else {
                    CdnProbeResult(
                        reachable = false,
                        httpStatus = response.code,
                        elapsedMs = elapsed,
                        error = "HTTP ${response.code} ${response.message}".trim(),
                    )
                }
            }
        } catch (e: IOException) {
            val elapsed = (System.nanoTime() - started) / NANOS_PER_MILLI
            CdnProbeResult(reachable = false, elapsedMs = elapsed, error = e.message ?: e.javaClass.simpleName)
        }
    }

    private companion object {
        const val PROBE_RANGE = "bytes=0-1023"
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
