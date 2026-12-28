package com.videobrowsing.honeysuckle.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.theme.Hsy
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text

private val TileShape = RoundedCornerShape(16.dp)
private val BadgeShape = RoundedCornerShape(5.dp)
private val SkeletonCorner = RoundedCornerShape(4.dp)
private const val HERO_ASPECT = 16f / 9f
private const val TILE_ASPECT = 4f / 3f
private const val SKELETON_TITLE_FRACTION = 0.94f
private const val SKELETON_META_FRACTION = 0.6f
private const val SKELETON_UP_FRACTION = 0.45f

/**
 * Bento 磁贴:封面在上、两行标题、UP 主名与一行带图标的读数在下。
 *
 * 与横向的 [HsyVideoCard] 是两种用途:横向卡适合"列表里快速扫过",
 * 磁贴把封面放大到接近方形的比例,首页因此读起来像一版拼贴,而不是一条长列表。
 * 封面的圆角只包住封面本身 —— 文字落在纸面上,不跟着图一起压暗。
 *
 * 底部原先是一行"UP 名 · 播放 · 弹幕 · 时间"拼起来的长句,双列格子窄,
 * UP 名稍长就把读数挤到省略号里,主次也分不清。现在 UP 名单独一行(单行省略),
 * 读数各配一枚小图标另起一行,放不下时由 [FlowRow] 自行折行,不拿省略号吞掉播放量。
 */
@Composable
fun HsyVideoTile(
    title: String,
    coverUrl: String,
    durationLabel: String,
    upLine: String,
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    badgeLabel: String = "",
    viewLabel: String = "",
    danmakuLabel: String = "",
    timeLabel: String = "",
    reasonLabel: String = "",
    onClick: (() -> Unit)? = null,
) {
    val clickable = if (onClick == null) {
        modifier
    } else {
        modifier.clickable(onClickLabel = "打开视频", role = Role.Button, onClick = onClick)
    }
    Column(modifier = clickable.fillMaxWidth()) {
        TileCover(
            coverUrl = coverUrl,
            durationLabel = durationLabel,
            badgeLabel = badgeLabel,
            featured = featured,
        )
        Column(
            modifier = Modifier.padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = if (featured) Hsy.typography.titleMedium else Hsy.typography.bodyLarge,
                color = Hsy.colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (upLine.isNotBlank()) {
                // 名字前挂一枚"UP"小标,和上面的标题分开;名字本身仍单行省略
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "UP",
                        style = Hsy.typography.labelSmall,
                        color = Hsy.colors.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(BadgeShape)
                            .background(Hsy.colors.surfaceVariant)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Text(
                        text = upLine,
                        style = Hsy.typography.bodySmall,
                        color = Hsy.colors.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            if (viewLabel.isNotBlank() || danmakuLabel.isNotBlank() || timeLabel.isNotBlank() || reasonLabel.isNotBlank()) {
                TileStats(
                    viewLabel = viewLabel,
                    danmakuLabel = danmakuLabel,
                    timeLabel = timeLabel,
                    reasonLabel = reasonLabel,
                )
            }
        }
    }
}

/** 读数一行:小图标 + 辅助灰字,空间不足时自动折行;推荐语用强调色,不混进读数串里 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileStats(viewLabel: String, danmakuLabel: String, timeLabel: String, reasonLabel: String) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (viewLabel.isNotBlank()) TileStat(HsyIcons.play, viewLabel, "播放量")
        if (danmakuLabel.isNotBlank()) TileStat(HsyIcons.danmakuOn, danmakuLabel, "弹幕量")
        if (timeLabel.isNotBlank()) TileStat(HsyIcons.clock, timeLabel, "发布时间")
        if (reasonLabel.isNotBlank()) {
            Text(
                text = reasonLabel,
                style = Hsy.typography.labelSmall,
                color = Hsy.colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TileStat(icon: ImageVector, label: String, description: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Hsy.colors.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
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

/** 封面这一层:图、左上角权限标识、右下角时长;三者叠在同一块圆角里,文字不跟着图一起压暗 */
@Composable
private fun TileCover(coverUrl: String, durationLabel: String, badgeLabel: String, featured: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (featured) HERO_ASPECT else TILE_ASPECT)
            .clip(TileShape)
            .background(Hsy.colors.surfaceVariant),
    ) {
        if (coverUrl.isNotBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (badgeLabel.isNotBlank()) {
            Text(
                text = badgeLabel,
                style = Hsy.typography.labelSmall,
                color = Hsy.colors.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Hsy.colors.primary, BadgeShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (durationLabel.isNotBlank()) {
            Text(
                text = durationLabel,
                style = Hsy.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.62f), BadgeShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

/** 磁贴骨架:与真磁贴同高,数据到达时网格不跳。 */
@Composable
fun HsyVideoTileSkeleton(modifier: Modifier = Modifier, featured: Boolean = false) {
    val placeholder = Hsy.colors.surfaceVariant
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (featured) HERO_ASPECT else TILE_ASPECT)
                .clip(TileShape)
                .background(placeholder),
        )
        Box(
            modifier = Modifier
                .padding(top = 10.dp)
                .fillMaxWidth(SKELETON_TITLE_FRACTION)
                .height(14.dp)
                .clip(SkeletonCorner)
                .background(placeholder),
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth(SKELETON_UP_FRACTION)
                .height(10.dp)
                .clip(SkeletonCorner)
                .background(placeholder),
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth(SKELETON_META_FRACTION)
                .height(10.dp)
                .clip(SkeletonCorner)
                .background(placeholder),
        )
    }
}
