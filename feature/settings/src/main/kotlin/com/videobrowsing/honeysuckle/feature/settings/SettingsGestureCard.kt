package com.videobrowsing.honeysuckle.feature.settings

import androidx.compose.runtime.Composable
import com.videobrowsing.honeysuckle.core.datastore.general.AppPreferences
import com.videobrowsing.honeysuckle.core.designsystem.component.HsySectionCard
import com.videobrowsing.honeysuckle.core.designsystem.component.HsySettingRow
import com.videobrowsing.honeysuckle.core.designsystem.ui.Switch
import com.videobrowsing.honeysuckle.core.player.SeekSensitivity

/** 手势几档:亮度音量、左右对调、横向拖动进度(灵敏度与预览)、长按加速(加它的那一档倍速) */
@Composable
internal fun GestureOptionsCard(app: AppPreferences, onAction: (SettingsAction) -> Unit) {
    HsySectionCard(title = "手势") {
        VerticalGestureRows(app, onAction)
        SeekGestureRows(app, onAction)
        BoostGestureRows(app, onAction)
    }
}

/** 竖向手势:亮度音量总开关与左右对调 */
@Composable
private fun VerticalGestureRows(app: AppPreferences, onAction: (SettingsAction) -> Unit) {
    HsySettingRow(
        title = "亮度与音量手势",
        supporting = "左半屏滑动调亮度,右半屏调音量",
        trailing = {
            Switch(
                checked = app.playerGesturesEnabled,
                onCheckedChange = { onAction(SettingsAction.PlayerGesturesEnabled(it)) },
            )
        },
    )
    // 对调只管左右两侧的竖向手势;总开关关掉时这一条没有作用,就不摆
    if (app.playerGesturesEnabled) {
        HsySettingRow(
            title = "左右对调",
            supporting = "交换亮度与音量的滑动区域",
            trailing = {
                Switch(
                    checked = app.gestureSideSwapped,
                    onCheckedChange = { onAction(SettingsAction.GestureSideSwapped(it)) },
                )
            },
        )
    }
}

/** 横向拖动进度:开关、灵敏度与拖动预览 */
@Composable
private fun SeekGestureRows(app: AppPreferences, onAction: (SettingsAction) -> Unit) {
    HsySettingRow(
        title = "横向拖动调节进度",
        supporting = "在画面上左右拖动调整进度,松手后跳转",
        trailing = {
            Switch(
                checked = app.seekGestureEnabled,
                onCheckedChange = { onAction(SettingsAction.SeekGestureEnabled(it)) },
            )
        },
    )
    // 灵敏度只对画面上横滑生效;关掉横滑后这一档没人读,就不摆出来
    if (app.seekGestureEnabled) {
        TierRow(
            label = "横滑进度灵敏度",
            options = SeekSensitivity.entries.toList(),
            selected = SeekSensitivity.fromStorageId(app.seekSensitivityId),
            name = { it.displayName },
            supporting = "滑满一屏的进度跨度:精细 30 秒 / 标准 1 分钟 / 快速 3 分钟,短视频按总时长",
            onSelect = { onAction(SettingsAction.SeekSensitivity(it.storageId)) },
        )
    }
    HsySettingRow(
        title = "拖动时显示预览",
        supporting = if (app.seekPreviewEnabled) {
            "拖动画面上横滑或进度条时显示时间与预览画面"
        } else {
            "拖动时只显示时间与进度,不加载预览画面"
        },
        trailing = {
            Switch(
                checked = app.seekPreviewEnabled,
                onCheckedChange = { onAction(SettingsAction.SeekPreviewEnabled(it)) },
            )
        },
    )
}

/** 长按加速:开不开 + 开到哪档;关掉开关后那一档没人读,就不摆出来 */
@Composable
private fun BoostGestureRows(app: AppPreferences, onAction: (SettingsAction) -> Unit) {
    HsySettingRow(
        title = "长按画面加速",
        supporting = if (app.longPressBoostEnabled) "按住画面时临时加速,松手恢复" else "按住画面不加速",
        trailing = {
            Switch(
                checked = app.longPressBoostEnabled,
                onCheckedChange = { onAction(SettingsAction.LongPressBoostEnabled(it)) },
            )
        },
    )
    if (app.longPressBoostEnabled) {
        TierRow(
            label = "长按时的倍速",
            options = AppPreferences.LONG_PRESS_BOOST_SPEED_OPTIONS,
            selected = app.longPressBoostSpeed,
            name = { speedLabel(it) },
            supporting = "当前倍速不低于该值时,长按不再加速",
            onSelect = { onAction(SettingsAction.LongPressBoostSpeed(it)) },
        )
    }
}
