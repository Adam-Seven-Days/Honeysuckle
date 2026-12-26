package com.videobrowsing.honeysuckle.core.data.di

import com.videobrowsing.honeysuckle.core.data.playback.DefaultPlaybackDiagnosticsRepository
import com.videobrowsing.honeysuckle.core.data.playback.PlaybackDiagnosticsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 播放诊断取流口的绑定。
 *
 * 从 [DataBindingsModule] 单独拆出:那一块已在 `TooManyFunctions` 的线上,诊断仓库只在
 * 播放诊断页消费,沿数据层"连消费者一起切"的口径独立成模块。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackDiagnosticsBindingsModule {

    @Binds
    @Singleton
    abstract fun bindPlaybackDiagnosticsRepository(
        impl: DefaultPlaybackDiagnosticsRepository,
    ): PlaybackDiagnosticsRepository
}
