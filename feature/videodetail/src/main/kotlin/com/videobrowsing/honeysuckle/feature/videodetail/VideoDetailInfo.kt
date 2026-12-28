package com.videobrowsing.honeysuckle.feature.videodetail

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.videobrowsing.honeysuckle.core.common.HsyClock
import com.videobrowsing.honeysuckle.core.common.formatClock
import com.videobrowsing.honeysuckle.core.common.formatCount
import com.videobrowsing.honeysuckle.core.common.formatRelativeTime
import com.videobrowsing.honeysuckle.core.designsystem.component.HsySectionCard
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.theme.Hsy
import com.videobrowsing.honeysuckle.core.designsystem.ui.DropdownMenu
import com.videobrowsing.honeysuckle.core.designsystem.ui.DropdownMenuItem
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text
import com.videobrowsing.honeysuckle.core.designsystem.ui.TextButton
import com.videobrowsing.honeysuckle.core.designsystem.ui.minimumInteractiveComponentSize
import com.videobrowsing.honeysuckle.core.model.VideoDetail

/**
 * 标题上面那行续播注记。
 *
 * 弹幕本机取到多少条、覆盖几片不再往屏上说 —— 那是取数侧的事,观众要的是画面上的字在不在。
 * "从头开始"也不算新闻:只有真的从历史点接着放、或者从后台沿过来,才值得提一句。
 * 没话说时整块不占高度,免得留一条空槽。
 *
 * **取流失败不写在这一块**:同一句在播放器画面上已经带"重试"出现过一次(见 `VideoPlayerStage`
 * 的 `PlayerPlaceholders`),简介流再抄一遍等于让一条坏消息占两个位置,还把标题往下推。
 * 这一格只报进度;真要重试,重试按钮在画面上。
 */
@Composable
internal fun PlaybackNotes(state: VideoDetailUiState, continuing: Boolean) {
    val resume = state.resumePositionSec
    // 引擎里坐着的就是这一条流时,画面/声音从后台沿过来,没有"从历史点重开"这回事
    val resumeNote = when {
        continuing -> "已继续后台播放"
        resume > 0 -> "上次看到 ${formatClock(resume.toLong())},已自动续播"
        else -> null
    }
    if (resumeNote == null) return
    Text(
        text = resumeNote,
        style = Hsy.typography.bodySmall,
        color = Hsy.colors.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/**
 * 标题、统计/发布时间、简介这三段信息。
 *
 * 标题不截断:一支稿的名字是观众决定点不点进来的第一份信息,这里不抢着替它省行。
 * 统计与发布时间原来拆成两行同样灰度的字,层级扁平又散;现在各配一枚小图标收进一行,
 * 空间不够 [FlowRow] 自动换行,不硬挤也不越出宽屏左栏。分区名不再展示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoMeta(state: VideoDetailUiState, detail: VideoDetail, intents: DetailIntents) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = detail.brief.title,
            style = Hsy.typography.titleLarge,
            color = Hsy.colors.onSurface,
        )
        MetaInfoFlow(detail)
        VideoAccessNotice(state, intents)
        // 简介紧跟在发布日期后面:它是这条稿自己的话,与标题同属一段,不该到页面末尾才出现
        Description(detail.description, Modifier.padding(top = 4.dp))
        // 标签没有简介重要,排在简介容器下方;处于加载中或取不到时整块不占高度
        if (state.tags.isNotEmpty()) VideoTags(state.tags)
        MetaActionRow(state, detail, intents)
        OfflineBar(state, intents)
        state.interactionMessage?.let { message ->
            Text(
                text = message,
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.accent,
                modifier = Modifier.clickable { intents.onAction(VideoDetailAction.DismissMessage) },
            )
        }
        if (state.coinDialogVisible) CoinDialog(state = state, intents = intents)
        if (state.favoritePickerVisible) FavoriteFolderDialog(state = state, intents = intents)
    }
}

/**
 * 统计、发布时间与分区的一行信息。
 *
 * 每项都是"小图标 + 一句话",同一档辅助色:读数之间用间距分隔而不是圆点串成一句长文,
 * 窄屏或大字号下 [FlowRow] 自己折行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaInfoFlow(detail: VideoDetail) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MetaStatItem(icon = HsyIcons.play, label = "${formatCount(detail.stat.view)} 播放")
        MetaStatItem(icon = HsyIcons.danmakuOn, label = "${formatCount(detail.stat.danmaku)} 弹幕")
        detail.publishEpochSec.takeIf { it > 0 }?.let { epoch ->
            MetaStatItem(
                icon = HsyIcons.clock,
                label = "${formatRelativeTime(epoch, HsyClock.nowEpochSec())}发布",
            )
        }
    }
}

/** 信息行里的一项:14dp 小图标与辅助色文字垂直居中,不单独断行 */
@Composable
private fun MetaStatItem(icon: ImageVector, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Hsy.colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 视频标签:浅底色圆角小胶囊,跟在简介下方。
 *
 * 用 [FlowRow] 自动折行,标签多也不撑破宽屏左栏;只是展示,不做点击搜索入口。
 * 标签文字一律完整显示:不限制单个标签宽度、不省略;整块在标签超过 [TAG_COLLAPSED_COUNT] 个时
 * 默认收起只摆前几个,点"展开"看全部,点"收起"收回,避免标签多时把下面的互动区推太远。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoTags(tags: List<String>) {
    var expanded by remember(tags) { mutableStateOf(false) }
    val collapsible = tags.size > TAG_COLLAPSED_COUNT
    val shown = if (expanded || !collapsible) tags else tags.take(TAG_COLLAPSED_COUNT)
    Column {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shown.forEach { tag ->
                Text(
                    text = tag,
                    style = Hsy.typography.bodySmall,
                    color = Hsy.colors.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Hsy.colors.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        if (collapsible) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(if (expanded) "收起" else "展开")
            }
        }
    }
}

/** 互动区那一排:点赞 / 投币 / 收藏 / 稍后再看 / 分享;游客点需要账号的那几枚时直接去登录 */
@Composable
private fun MetaActionRow(state: VideoDetailUiState, detail: VideoDetail, intents: DetailIntents) {
    val context = LocalContext.current
    val idle = !state.interactionBusy
    val favorited = state.interaction.favorited == true
    // 点赞、投币、收藏与稍后再看都读账号:游客那一路直接送进扫码页,而不是先弹一句"未登录"
    val loggedInFirst: (() -> Unit) -> () -> Unit = { action ->
        { if (state.loggedIn) action() else intents.onOpenLogin() }
    }
    val toggleLike = loggedInFirst { intents.onAction(VideoDetailAction.ToggleLike) }
    val openCoin = loggedInFirst { intents.onAction(VideoDetailAction.OpenCoinDialog) }
    val openFavorite = loggedInFirst { intents.onAction(VideoDetailAction.OpenFavoritePicker) }
    val openWatchLater = loggedInFirst { intents.onAction(VideoDetailAction.ToggleWatchLater) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 每枚占等宽一格:让内容自己定宽会在窄屏上把最右边挤出屏幕 —— 等分之后窄屏只是字变紧,不再丢动作
        MetaAction(
            modifier = Modifier.weight(1f),
            icon = HsyIcons.thumbUp,
            label = if (state.interaction.liked) "已点赞" else "点赞",
            count = formatCount(detail.stat.like),
            active = state.interaction.liked,
            enabled = idle,
            onClick = toggleLike,
        )
        MetaAction(
            modifier = Modifier.weight(1f),
            icon = HsyIcons.coin,
            label = "投币",
            count = formatCount(detail.stat.coin),
            enabled = idle,
            onClick = openCoin,
        )
        MetaAction(
            modifier = Modifier.weight(1f),
            icon = HsyIcons.star,
            label = favoriteLabel(state),
            count = formatCount(detail.stat.favorite),
            active = favorited,
            enabled = idle,
            onClick = openFavorite,
        )
        MetaAction(
            modifier = Modifier.weight(1f),
            icon = HsyIcons.clock,
            label = "稍后再看",
            count = watchLaterLabel(state.watchLater),
            active = state.watchLater == true,
            enabled = idle,
            onClick = openWatchLater,
        )
        ShareAction(modifier = Modifier.weight(1f), context = context, detail = detail, enabled = idle)
    }
}

/** 稍后再看下面那行读数:这一枚没有平台计数,报的是"在不在账号的清单里";还没读回来就留空,不猜 */
private fun watchLaterLabel(added: Boolean?): String = when (added) {
    true -> "已加入"
    false -> "未加入"
    null -> ""
}

/**
 * 互动区的一枚动作:图标压两行小字,第一行是动作名,第二行是这一格的读数。
 *
 * 图标本身不带语义,读屏念的是下面那两行文字 —— 同一件事不重复念两遍。
 */
@Composable
private fun MetaAction(
    icon: ImageVector,
    label: String,
    count: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val color = when {
        active -> Hsy.colors.accent
        !enabled -> Hsy.colors.onSurfaceVariant.copy(alpha = DISABLED_ACTION_ALPHA)
        else -> Hsy.colors.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(Hsy.shapes.medium))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(22.dp),
        )
        Text(text = label, style = Hsy.typography.labelSmall, color = color)
        Text(text = count, style = Hsy.typography.labelSmall, color = color)
    }
}

/** 分享:下面那行是平台的分享计数;菜单里两条路 —— 复制链接(离线可用)与系统分享面板 */
@Composable
private fun ShareAction(context: Context, detail: VideoDetail, enabled: Boolean, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        MetaAction(
            icon = HsyIcons.share,
            label = "分享",
            count = formatCount(detail.stat.share),
            enabled = enabled,
            onClick = { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("复制链接") },
                onClick = {
                    expanded = false
                    copyVideoLink(context, detail.brief.bvid)
                },
            )
            DropdownMenuItem(
                text = { Text("系统分享") },
                onClick = {
                    expanded = false
                    shareVideo(context, detail)
                },
            )
        }
    }
}

/** 不可点的动作压到这一档:还读得出是什么,但不会以为是可点的 */
private const val DISABLED_ACTION_ALPHA = 0.45f

@Composable
internal fun UpCard(
    detail: VideoDetail,
    state: VideoDetailUiState,
    onToggleFollow: () -> Unit,
    onOpenSpace: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val loggedIn = state.loggedIn
    val busy = state.followBusy
    val following = state.following
    val canOpenSpace = detail.ownerMid > 0L
    HsySectionCard(title = "UP 主") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = canOpenSpace, onClickLabel = "打开 UP 主空间") { onOpenSpace() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpAvatar(detail)
            Column(
                modifier = Modifier.padding(start = 12.dp).weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = detail.brief.upName.ifBlank { "未知 UP 主" },
                    style = Hsy.typography.bodyLarge,
                    color = Hsy.colors.onSurface,
                )
                if (detail.ownerSign.isNotBlank()) {
                    Text(
                        text = detail.ownerSign,
                        style = Hsy.typography.bodySmall,
                        color = Hsy.colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(
                onClick = if (loggedIn) onToggleFollow else onOpenLogin,
                enabled = !busy,
            ) {
                Text(text = if (following == true) "已关注" else "关注")
            }
        }
    }
}

/** UP 头像:有图才画,没图留一块底色,不让行高随加载状态跳 */
@Composable
private fun UpAvatar(detail: VideoDetail) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Hsy.colors.surfaceVariant),
    ) {
        if (detail.ownerAvatarUrl.isNotBlank()) {
            AsyncImage(
                model = detail.ownerAvatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 简介那一块,摆在 [VideoMeta] 里。
 *
 * 不再单独写"视频简介"小标题 —— 上面页签已经写着"简介",这里再写一遍只是多占一行。
 * 改为浅底圆角容器,和上方标题/统计拉开层次;默认收起三行,正文为空时整块不占高度。
 *
 * 是否露出"展开"由真实排版溢出决定,不再按字符数猜:短简介即使超过旧阈值,没被截断就不出现按钮;
 * 长简介哪怕字少但字号放大后超出三行,也能展开看全。收起态每次排版都重新量,展开后不再量,
 * 免得展开态本身没有溢出又把按钮收回去。
 */
@Composable
private fun Description(description: String, modifier: Modifier = Modifier) {
    if (description.isBlank()) return
    var expanded by remember(description) { mutableStateOf(false) }
    var hasOverflow by remember(description) { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Hsy.colors.surfaceVariant)
            .padding(12.dp),
    ) {
        // 简介允许自由选中复制:Compose 的文字默认不可选,必须套一层 SelectionContainer;
        // 只包正文,不把下面的"展开/收起"按钮卷进选择区
        SelectionContainer {
            Text(
                text = description,
                style = Hsy.typography.bodyMedium,
                color = Hsy.colors.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (!expanded) hasOverflow = result.hasVisualOverflow
                },
            )
        }
        if (hasOverflow || expanded) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(if (expanded) "收起" else "展开")
            }
        }
    }
}
