@file:Suppress("TooManyFunctions")

package com.videobrowsing.honeysuckle.feature.videodetail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat as AndroidDateFormat
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.core.content.ContextCompat
import androidx.media3.ui.PlayerView
import com.videobrowsing.honeysuckle.core.common.formatClock
import com.videobrowsing.honeysuckle.core.danmaku.host.DanmakuHost
import com.videobrowsing.honeysuckle.core.danmaku.host.DanmakuHostState
import com.videobrowsing.honeysuckle.core.danmaku.host.DanmakuPresentation
import com.videobrowsing.honeysuckle.core.danmaku.host.rememberDanmakuHostState
import com.videobrowsing.honeysuckle.core.danmaku.model.DanmakuEntry
import com.videobrowsing.honeysuckle.core.danmaku.model.DanmakuMode
import com.videobrowsing.honeysuckle.core.datastore.danmaku.DanmakuPreferences
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.theme.Hsy
import com.videobrowsing.honeysuckle.core.designsystem.ui.CircularProgressIndicator
import com.videobrowsing.honeysuckle.core.designsystem.ui.DropdownMenu
import com.videobrowsing.honeysuckle.core.designsystem.ui.DropdownMenuItem
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.Slider
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text
import com.videobrowsing.honeysuckle.core.designsystem.ui.TextButton
import com.videobrowsing.honeysuckle.core.designsystem.ui.minimumInteractiveComponentSize
import com.videobrowsing.honeysuckle.core.player.HsyPlayerHost
import com.videobrowsing.honeysuckle.core.player.PlaybackExtras
import com.videobrowsing.honeysuckle.core.player.danmaku.DanmakuDensity
import com.videobrowsing.honeysuckle.core.player.danmaku.DanmakuFramePace
import com.videobrowsing.honeysuckle.core.player.danmaku.DanmakuScreener
import com.videobrowsing.honeysuckle.core.player.danmaku.DanmakuSpeed
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 播放器的读数都收在这里:它们每 200ms 变一次,进 ViewModel 的状态会让整页跟着重组。
 *
 * 字段都是 Compose 的 [mutableStateOf]:实例本身在页面生命周期内不变,读值处自动订阅。
 */
@Stable
internal class PlayerUi(
    /**
     * 进页那一刻画面是否已经在动(从别的页面/小窗回到同一支视频)。
     *
     * 它只决定封面要不要先盖住画面:已经在动的视频不该被自己的封面闪一下,
     * 而停在第一帧的视频要等真正开播之后才让位(见 `PlayerPoster`)。
     */
    startedByUser: Boolean = false,
) {
    var playing by mutableStateOf(false)
    var ended by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var controlsVisible by mutableStateOf(true)
    var dragging by mutableStateOf(false)
    var dragPositionMs by mutableStateOf(0L)
    var error by mutableStateOf<String?>(null)

    /**
     * 这一屏里画面真的自己动过一次(用户按的、通知栏按的、小窗按的都算)。
     *
     * 它是"自动播放"那一档的第二半个判据:设置说"不自动播",说的是**第一次进这一段**别自己动;
     * 用户已经按过播放、接着换清晰度或换分 P 时被拦在第二帧不动,那不是他要的效果。
     * 读数挂在 [PlayerUi] 而不是 ViewModel:它跟着这一处渲染面的生命周期走,退页就作废。
     *
     * 它同时管封面:进页时播放器解出的第一帧是"上次看到哪儿"的定格,不是这支视频的样子;
     * 画面真的动起来之前屏上盖详情封面,动过之后封面不再回来(中途暂停看到的是暂停的那一帧)。
     */
    var startedByUser by mutableStateOf(startedByUser)

    /** 竖向手势的屏上读数(亮度 / 音量);null = 没有正在说的事 */
    var gestureLabel by mutableStateOf<String?>(null)

    /**
     * 长按加速正在借出去的那一档;null = 没在按。
     *
     * 它是**这一次按住**的读数,不是用户选的倍速:倍速仍归 [VideoDetailUiState.speed],
     * 画面该按哪一档播由 [speedNow] 一句话定 —— 这样长按期间别的写倍速的路径不会跟它抢方向盘。
     */
    var boostSpeed by mutableStateOf<Float?>(null)

    /** 此刻画面该用哪一档:按住时是加速档,平时是菜单/盘上选中的那一档 */
    fun speedNow(baseSpeed: Float): Float = boostSpeed ?: baseSpeed
}

/** 弹幕那一层要从偏好档算一次;三块策略(密度/屏蔽/限帧)与调试页共用同一套实现 */
@Stable
internal class DanmakuScreen(
    val timeline: List<DanmakuEntry>,
    val presentation: DanmakuPresentation,
    val hostState: DanmakuHostState,
)

/**
 * [inPip] 折进两件事:小窗里限到不快过省电档(口径见 [DanmakuFramePace.effectiveIntervalMs]),
 * 以及小窗弹幕开关关掉时交一张空表(设置 → 播放 → 画中画)。密度与屏蔽是内容口径,窗口变小不改放行什么。
 *
 * 设置 → 弹幕 → 类型那三格也在这一层收口:被关掉的那一类**不进宿主**,而不是进了再按帧跳过 ——
 * 与"小窗关弹幕交空表"同一条做法,少一类条目就少一次测量、少一批轨道位,顶上那格关掉时
 * 滚动能用的行位也随之全交给滚动(内核按 [Lane] 各自分轨,不占别人额度)。
 */
@Composable
internal fun danmakuScreen(state: VideoDetailUiState, inPip: Boolean = false): DanmakuScreen {
    val prefs = state.danmakuPreferences
    val density = remember(prefs.densityId) { DanmakuDensity.fromStorageId(prefs.densityId) }
    val framePace = remember(prefs.framePaceId) { DanmakuFramePace.fromStorageId(prefs.framePaceId) }
    val speed = remember(prefs.speedId) { DanmakuSpeed.fromStorageId(prefs.speedId) }
    val screener = remember(prefs.blockedWords) { DanmakuScreener(prefs.blockedWords) }
    // 屏蔽词与密度过滤是 O(全量弹幕) 的 CPU 活:放到默认调度器上算,
    // 组合期只做一次状态读写。旧实现把它放在 remember 里,换轴/改密度时会卡住主线程。
    // 重启期间保留上一版结果(produceState 的值跨 key 变化保留),不会先闪一屏空弹幕。
    val timeline by produceState(
        initialValue = emptyList<DanmakuEntry>(),
        state.timeline,
        density,
        screener,
        inPip,
        state.pipDanmakuVisible,
        prefs,
    ) {
        value = if (inPip && !state.pipDanmakuVisible) {
            // 小窗里关掉弹幕就交空表:宿主层不必再按帧判断"这一条要不要画"
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                screener.screen(state.timeline, density).passed.filterVisibleModes(prefs)
            }
        }
    }
    val presentation = remember(prefs, framePace, speed, inPip) {
        DanmakuPresentation(
            opacity = prefs.effectiveOpacity,
            fontSize = prefs.fontSize,
            scrollAreaFraction = prefs.scrollAreaFraction,
            speedDpPerSec = speed.dpPerSec,
            minFrameIntervalMs = framePace.effectiveIntervalMs(compactStage = inPip),
        )
    }
    val hostState = rememberDanmakuHostState()
    // 输入没变就复用同一实例:它会被当成 PlayerStageInputs 的一部分,
    // 每帧新建会让播放舞台误以为弹幕层换了。
    return remember(timeline, presentation, hostState) {
        DanmakuScreen(timeline = timeline, presentation = presentation, hostState = hostState)
    }
}

/**
 * 只留设置里还开着的那几类。
 *
 * [DanmakuMode.FREE_LOCATE] 不在这三格里:它是 mode7 关键帧弹幕,是内容而不是排版方式,
 * 设置页没有那一格,这里也就不替用户做第四个决定。
 */
private fun List<DanmakuEntry>.filterVisibleModes(prefs: DanmakuPreferences): List<DanmakuEntry> = filter { entry ->
    when (entry.mode) {
        DanmakuMode.SCROLL -> prefs.scrollVisible
        DanmakuMode.TOP -> prefs.topVisible
        DanmakuMode.BOTTOM -> prefs.bottomVisible
        DanmakuMode.FREE_LOCATE -> true
    }
}

/** 播放器一屏要读的读数:宿主机、播放器读数、页面状态、弹幕层与是否全屏 */
@Stable
internal class PlayerStageInputs(
    val host: HsyPlayerHost,
    val ui: PlayerUi,
    val state: VideoDetailUiState,
    val danmaku: DanmakuScreen,
    val fullscreen: Boolean,
    val extras: PlaybackExtras = PlaybackExtras(),
    /** 竖屏详情页把弹幕开关挪到「简介 / 评论」那一行,控制条上就不再并排摆第二只 */
    val danmakuToggleInStage: Boolean = true,
    /** 设置里关掉亮度/音量或横滑后,画面只剩下对应的那几条手势 */
    val gestureOptions: GestureOptions = GestureOptions(),
)

/** 播放器一屏能发的动作:与屏上控制条一一对应;窗口形态的进退归 [window] */
@Stable
@Suppress("LongParameterList") // 与 DetailIntents 同一条口径:它是一束回调,拆开只是把同一串中转复制到每个子组件
internal class PlayerIntents(
    val onRetry: () -> Unit,
    val onOpenLogin: () -> Unit,
    val onSelectQuality: (Int) -> Unit,
    val onSelectSpeed: (Float) -> Unit,
    val onToggleDanmaku: () -> Unit,
    val onCycleAb: () -> Unit,
    val onSetSleep: (Int?) -> Unit,
    /** 画面上竖向拖完亮度之后那一个数(0..1);落不落盘由设置里"记住播放亮度"说了算 */
    val onBrightness: (Float) -> Unit,
    val window: WindowIntents,
)

/** 全屏与画中画的进退:动的是窗口形态,不是播放本身,与播放控制分开成组 */
@Stable
internal class WindowIntents(
    val onToggleFullscreen: () -> Unit,
    val onExitFullscreen: () -> Unit,
    /** null = 画中画已关,控制条不摆这一枚按钮 */
    val onEnterPip: (() -> Unit)?,
)

@OptIn(UnstableApi::class)
@Composable
internal fun PlayerStage(inputs: PlayerStageInputs, intents: PlayerIntents, modifier: Modifier = Modifier) {
    // 离线播放时 [VideoDetailUiState.playback] 为空(两条本地轨代替了在线取流),
    // 但画面与手势照常要挂 —— 判"有没有东西可播"用这两项一起看。
    val hasVideo = inputs.state.playback != null || inputs.state.offlineSource != null
    Box(
        modifier = modifier
            .background(Color.Black)
            // 常亮挂在"这一屏真的有画面要放"的那一刻:设置里那一格关着、或这一 P 还没取到流,
            // 都不该替用户按住屏幕 —— 交回系统自己的息屏时间
            .then(
                if (inputs.state.keepScreenOnEnabled && hasVideo) Modifier.keepScreenOn() else Modifier,
            ),
    ) {
        if (hasVideo) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    LayoutInflater.from(context).inflate(R.layout.hsy_player_surface, null) as PlayerView
                },
                update = { view -> view.player = inputs.host.player },
                onRelease = { view -> view.player = null },
            )
            DanmakuHost(
                clock = inputs.host,
                timeline = inputs.danmaku.timeline,
                modifier = Modifier.fillMaxSize(),
                presentation = inputs.danmaku.presentation,
                state = inputs.danmaku.hostState,
            )
        }

        // 第一帧在封面之下:进页时播放器会先解出起点那一帧,那是"上次看到哪儿"的定格,
        // 不是这支视频的样子。盖上详情封面,等画面真的动起来再让位。
        PlayerPoster(inputs.state, inputs.ui)

        GestureLayer(inputs.host, inputs.ui, hasVideo, inputs.gestureOptions, intents.onBrightness)

        GestureHud(inputs.ui.gestureLabel)

        PlayerPlaceholders(inputs.state, intents)

        val previewEnded = inputs.state.playback?.isPreview == true && inputs.ui.ended
        if (hasVideo && inputs.ui.controlsVisible && !previewEnded) PlayerControls(inputs, intents)

        PlayerPreviewNotice(inputs.state, inputs.ui, intents)
        if (hasVideo) {
            if (inputs.gestureOptions.seekPreviewEnabled) {
                PlayerSeekPreview(inputs.host, inputs.ui)
            } else {
                SeekTimeHud(inputs.ui)
            }
        }
    }
}

@Composable
private fun BoxScope.PlayerPlaceholders(state: VideoDetailUiState, intents: PlayerIntents) {
    when {
        state.playbackError != null && state.playback == null -> Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = state.playbackError.orEmpty(),
                    style = Hsy.typography.bodySmall,
                    color = Color.White,
                )
                Row {
                    if (state.restrictedVideo && !state.loggedIn) {
                        TextButton(onClick = intents.onOpenLogin) { Text("登录", color = Color.White) }
                    }
                    TextButton(onClick = intents.onRetry) {
                        Text(if (state.restrictedVideo) "刷新观看权限" else "重试", color = Color.White)
                    }
                }
            }
        }

        state.playbackLoading && state.playback == null -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Text(
                    text = "加载中…",
                    style = Hsy.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayerControls(inputs: PlayerStageInputs, intents: PlayerIntents) {
    val needsRetry = inputs.ui.error != null || inputs.host.player.playerError != null
    val scrimAlpha = if (needsRetry) ERROR_SCRIM_ALPHA else CONTROL_SCRIM_ALPHA
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha))) {
        if (!needsRetry) PlayerTopRow(inputs, intents)
        PlayerCenterControl(inputs.host, inputs.ui, inputs.ui.error, needsRetry, intents.onRetry)
        if (!needsRetry) PlayerBottomControls(inputs, intents)
    }
}

@Composable
private fun BoxScope.PlayerCenterControl(
    host: HsyPlayerHost,
    ui: PlayerUi,
    error: String?,
    needsRetry: Boolean,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error != null) {
            Text(
                text = error,
                style = Hsy.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = CONTROL_SCRIM_ALPHA))
                    .padding(16.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        val buttonShape = if (needsRetry) RoundedCornerShape(32.dp) else CircleShape
        val buttonSize = if (needsRetry) Modifier.width(96.dp).height(64.dp) else Modifier.size(64.dp)
        Box(
            modifier = buttonSize
                .clip(buttonShape)
                .background(Color.Black.copy(alpha = CONTROL_SCRIM_ALPHA))
                .clickable(role = Role.Button) {
                    when {
                        needsRetry -> onRetry()
                        host.isPlaying -> host.pause()
                        else -> host.resume()
                    }
                    ui.controlsVisible = true
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    needsRetry -> "重试播放"
                    ui.playing -> "暂停"
                    else -> "播放"
                },
                style = Hsy.typography.titleMedium,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun BoxScope.PlayerBottomControls(inputs: PlayerStageInputs, intents: PlayerIntents) {
    Column(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        SeekRow(inputs.host, inputs.ui)
        Row(verticalAlignment = Alignment.CenterVertically) {
            QualityMenu(inputs.state, intents.onSelectQuality)
            SpeedMenu(inputs.state.speed, intents.onSelectSpeed)
            Spacer(modifier = Modifier.weight(1f))
            if (inputs.extras.abLoopEnabled) {
                StageTap(inputs.extras.abLabel, intents.onCycleAb)
            }
            SleepMenu(inputs.extras.sleepRemainingMs, intents.onSetSleep)
            intents.window.onEnterPip?.let { StageTap("画中画", it) }
            // 全屏时左上角已有返回箭头,右下角不再并排摆第二个"退出全屏";画中画里同样不摆
            if (!inputs.fullscreen) {
                StageTap("全屏", intents.window.onToggleFullscreen)
            }
        }
    }
}

/** 控制条顶行:全屏摆返回箭头、片名与弹幕开关;竖屏页内不摆片名,只让弹幕开关贴右 */
@Composable
private fun BoxScope.PlayerTopRow(inputs: PlayerStageInputs, intents: PlayerIntents) {
    Row(
        modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (inputs.fullscreen) {
            // 左上角只摆返回箭头;文案交给读屏,和竖屏详情页的返回键同一形状
            Icon(
                imageVector = HsyIcons.back,
                contentDescription = "退出全屏",
                tint = Color.White,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = intents.window.onExitFullscreen)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .size(22.dp),
            )
            Text(
                text = inputs.state.detail?.brief?.title.orEmpty(),
                style = Hsy.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
        } else {
            // 竖屏播放器顶部不再摆片名:标题与元信息在简介区里,这里留空把弹幕开关推到右边
            Spacer(modifier = Modifier.weight(1f))
        }
        if (inputs.fullscreen) {
            // 全屏(横屏)时系统状态栏被藏掉:时间与电量补在弹幕开关左边,竖屏页内不摆
            PlayerStatusRow()
        }
        if (inputs.danmakuToggleInStage) {
            DanmakuToggle(
                enabled = inputs.state.danmakuPreferences.enabled,
                onToggle = intents.onToggleDanmaku,
            )
        }
    }
}

/**
 * 全屏控制条顶行的状态读数:当前时间与电量(图标在左、百分比在右)。
 *
 * 时间跟系统 12/24 小时制与地区格式走,对齐到下一分钟整点刷新;
 * 电量订阅系统粘性广播 ACTION_BATTERY_CHANGED(注册即回当前值,不必轮询),拿不到时整组隐藏。
 */
@Composable
private fun PlayerStatusRow() {
    val context = LocalContext.current
    val time = rememberClockText(context)
    val batteryPercent = rememberBatteryPercent(context)
    Row(
        modifier = Modifier.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = time,
            style = Hsy.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
        if (batteryPercent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BatteryIndicator(
                    percent = batteryPercent,
                    modifier = Modifier.size(width = 18.dp, height = 12.dp),
                )
                Text(
                    text = "$batteryPercent%",
                    style = Hsy.typography.labelMedium,
                    color = batteryLevelColor(batteryPercent),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 系统状态栏那种电池图标:白色外框 + 右侧正极帽,内部按电量百分比从左往右填充。
 * 外框保持白色(深色画面上始终看得清),填充色与旁边的百分比文字按电量档位一起变化。
 */
@Composable
private fun BatteryIndicator(percent: Int, modifier: Modifier = Modifier) {
    val fillColor = batteryLevelColor(percent)
    Canvas(modifier = modifier) {
        val safePercent = percent.coerceIn(0, 100)
        val strokeWidth = 1.3.dp.toPx()
        val capWidth = 1.8.dp.toPx()
        val capHeight = 4.5.dp.toPx()
        val capGap = 0.6.dp.toPx()
        val bodyLeft = strokeWidth / 2f
        val bodyTop = strokeWidth / 2f
        val bodyWidth = size.width - capWidth - capGap - strokeWidth
        val bodyHeight = size.height - strokeWidth
        val corner = 2.dp.toPx()
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeWidth),
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(bodyLeft + bodyWidth + capGap, size.height / 2f - capHeight / 2f),
            size = Size(capWidth, capHeight),
            cornerRadius = CornerRadius(0.8.dp.toPx(), 0.8.dp.toPx()),
        )
        val inset = strokeWidth + 1.1.dp.toPx()
        val innerLeft = bodyLeft + inset
        val innerTop = bodyTop + inset
        val innerHeight = bodyHeight - inset * 2f
        val innerWidthMax = bodyWidth - inset * 2f
        val fillWidth = innerWidthMax * safePercent / 100f
        if (fillWidth > 0f) {
            val fillRadius = minOf(1.dp.toPx(), fillWidth / 2f, innerHeight / 2f)
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(innerLeft, innerTop),
                size = Size(fillWidth, innerHeight),
                cornerRadius = CornerRadius(fillRadius, fillRadius),
            )
        }
    }
}

private fun batteryLevelColor(percent: Int): Color = when {
    percent <= BATTERY_LOW_PERCENT -> BATTERY_RED
    percent <= BATTERY_MEDIUM_PERCENT -> BATTERY_YELLOW
    else -> BATTERY_GREEN
}

@Composable
private fun rememberClockText(context: Context): String {
    var text by remember(context) { mutableStateOf(formatTime(context)) }
    LaunchedEffect(context) {
        while (true) {
            val now = System.currentTimeMillis()
            text = formatTime(context)
            // 对齐到下一分钟整点,避免每次重启都从"偏移了几秒"继续累加
            delay(CLOCK_TICK_MS - now % CLOCK_TICK_MS)
        }
    }
    return text
}

private fun formatTime(context: Context): String = AndroidDateFormat.getTimeFormat(context).format(Date())

@Composable
private fun rememberBatteryPercent(context: Context): Int? {
    var percent by remember(context) { mutableStateOf<Int?>(null) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                percent = batteryPercentOf(intent)
            }
        }
        // 系统粘性广播:registerReceiver 的返回值就是当前电量,不用等下一次变化
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (sticky != null) percent = batteryPercentOf(sticky)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return percent
}

private fun batteryPercentOf(intent: Intent?): Int? {
    if (intent == null) return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    return (level * 100 / scale).coerceIn(0, 100)
}

private const val CLOCK_TICK_MS = 60_000L

/** 电量档位:20% 及以下红、21%~50% 黄、其余绿 */
private const val BATTERY_LOW_PERCENT = 20
private const val BATTERY_MEDIUM_PERCENT = 50
private val BATTERY_RED = Color(0xFFFF4D4F)
private val BATTERY_YELLOW = Color(0xFFFFC53D)
private val BATTERY_GREEN = Color(0xFF52C41A)

/** 控制条上的小按钮:按文字宽度排,不用 TextButton 那圈最少 64dp 的内边距(六枚一起放不下) */
@Composable
internal fun StageTap(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Text(
        text = label,
        style = Hsy.typography.labelMedium,
        color = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    )
}

/**
 * 弹幕开关:图标本身就是状态(开 = 气泡,关 = 气泡压斜杠),文案交给读屏。
 *
 * 它写的是设置页同一份弹幕偏好 —— 在播放器里关掉,设置页的开关也会跟着关;
 * 反过来也一样。这件事没有"只对这一次生效"的第三态。
 */
@Composable
private fun DanmakuToggle(enabled: Boolean, onToggle: () -> Unit) {
    Icon(
        imageVector = if (enabled) HsyIcons.danmakuOn else HsyIcons.danmakuOff,
        contentDescription = if (enabled) "关闭弹幕" else "开启弹幕",
        tint = Color.White,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .size(22.dp),
    )
}

@Composable
private fun SleepMenu(remainingMs: Long?, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = remainingMs?.let { "定时 ${formatClock(it / MS_PER_SECOND)}" } ?: "定时"
    Box {
        StageTap(label, onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("关闭定时") },
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            SLEEP_OPTIONS_MINUTES.forEach { minutes ->
                DropdownMenuItem(
                    text = { Text("$minutes 分钟") },
                    onClick = {
                        expanded = false
                        onSelect(minutes)
                    },
                )
            }
        }
    }
}

/** 定时关闭的档位(分钟):数字本身就是用户语言("15 分钟"),再给每个值起名只是绕路 */
@Suppress("MagicNumber")
private val SLEEP_OPTIONS_MINUTES = listOf(15, 30, 60, 90)

@Composable
private fun SeekRow(host: HsyPlayerHost, ui: PlayerUi) {
    val totalMs = ui.durationMs.coerceAtLeast(MIN_SEEKABLE_MS)
    val shownMs = if (ui.dragging) ui.dragPositionMs else ui.positionMs
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = formatClock(shownMs / MS_PER_SECOND),
            style = Hsy.typography.labelSmall,
            color = Color.White,
        )
        Slider(
            value = shownMs.toFloat().coerceIn(0f, totalMs.toFloat()),
            onValueChange = {
                ui.dragging = true
                ui.dragPositionMs = it.toLong()
            },
            onValueChangeFinished = { commitSeek(host, ui) },
            valueRange = 0f..totalMs.toFloat(),
            enabled = ui.durationMs > 0L,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
        )
        Text(
            text = formatClock(ui.durationMs / MS_PER_SECOND),
            style = Hsy.typography.labelSmall,
            color = Color.White,
        )
    }
}
