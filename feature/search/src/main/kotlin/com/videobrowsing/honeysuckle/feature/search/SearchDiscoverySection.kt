package com.videobrowsing.honeysuckle.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.theme.Hsy
import com.videobrowsing.honeysuckle.core.designsystem.ui.CircularProgressIndicator
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text
import com.videobrowsing.honeysuckle.core.designsystem.ui.TextButton
import com.videobrowsing.honeysuckle.core.model.SearchDiscoveryItem

/**
 * 搜索发现(搜索推荐词)区块:摆在"最近搜索"下方。
 *
 * 与历史词同一种落点 —— 点一条就提交一次搜索;推荐词来自远端,失败只在区块内给一行原因与"重试",
 * 不挡输入框,也不把上面的历史词一起换掉。
 */
@Composable
internal fun SearchDiscoverySection(state: SearchUiState, onAction: (SearchAction) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        Text(
            text = "搜索发现",
            style = Hsy.typography.titleSmall,
            color = Hsy.colors.onSurface,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        when {
            state.discoveriesLoading && state.discoveries.isEmpty() -> DiscoveryLoading()

            state.discoveryError != null && state.discoveries.isEmpty() -> DiscoveryError(
                message = state.discoveryError,
                onRetry = { onAction(SearchAction.RetryDiscoveries) },
            )

            state.discoveries.isNotEmpty() -> state.discoveries.forEach { item ->
                DiscoveryRow(
                    item = item,
                    onClick = { onAction(SearchAction.Submit(item.keyword)) },
                )
            }

            !state.discoveriesLoading -> Text(
                text = "暂无搜索发现",
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun DiscoveryLoading() {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp))
        Text(
            text = "加载中…",
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun DiscoveryError(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "搜索发现加载失败:$message",
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.error,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text("重试") }
    }
}

@Composable
private fun DiscoveryRow(item: SearchDiscoveryItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = HsyIcons.search,
            contentDescription = null,
            tint = Hsy.colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = item.displayText,
            style = Hsy.typography.bodyLarge,
            color = Hsy.colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
