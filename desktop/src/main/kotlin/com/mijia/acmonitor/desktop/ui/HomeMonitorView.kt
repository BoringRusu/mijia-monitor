package com.mijia.acmonitor.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.BatteryDeviceItem
import com.mijia.acmonitor.data.mijia.DryerCardData
import com.mijia.acmonitor.data.mijia.EnvironmentDeviceCardData
import com.mijia.acmonitor.data.mijia.HomeMonitorCategory
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.PowerPlugCardData
import com.mijia.acmonitor.desktop.DesktopUiState
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentInfoTile
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import java.util.Locale

@Composable
fun HomeMonitorView(
    state: DesktopUiState,
    onSelectCategory: (HomeMonitorCategory) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = Fluent2Theme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("全屋设备监测", style = Fluent2Theme.typography.titleLarge, color = colors.textPrimary)
                Text("按分类按需拉取，与左侧家庭选择器联动", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            }
            FluentPrimaryButton(
                text = if (state.isLoadingHomeMonitor) "加载中..." else "刷新分类",
                onClick = onRefresh,
                enabled = !state.isLoadingHomeMonitor,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeMonitorCategory.entries.forEach { cat ->
                val selected = cat == state.homeCategory
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(if (selected) colors.brandTint else colors.cardSurface)
                        .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.pill)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onSelectCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = cat.label,
                        style = Fluent2Theme.typography.bodyStrong,
                        color = if (selected) colors.brandPrimary else colors.textPrimary,
                    )
                }
            }
        }

        if (!state.homeMonitorError.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.dangerBackground)
                    .padding(12.dp),
            ) {
                Text(state.homeMonitorError, style = Fluent2Theme.typography.caption, color = colors.dangerText)
            }
        }

        if (state.isLoadingHomeMonitor && isCategoryEmpty(state)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = colors.brandPrimary)
                    Text("正在拉取${state.homeCategory.label}数据...", style = Fluent2Theme.typography.body, color = colors.textSecondary)
                }
            }
            return
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 360.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            when (state.homeCategory) {
                HomeMonitorCategory.ENVIRONMENT -> {
                    if (state.envCards.isEmpty()) {
                        item { EmptyBox("当前家庭下未找到温湿度计、净化器或除湿机") }
                    } else {
                        items(state.envCards, key = { it.device.did }) { DesktopEnvCard(it) }
                    }
                }
                HomeMonitorCategory.POWER -> {
                    if (state.plugCards.isEmpty()) {
                        item { EmptyBox("当前家庭下未找到智能插座或空调伴侣") }
                    } else {
                        items(state.plugCards, key = { it.device.did }) { DesktopPowerCard(it) }
                    }
                }
                HomeMonitorCategory.DRYER -> {
                    if (state.dryerCards.isEmpty()) {
                        item { EmptyBox("当前家庭下未找到热泵干衣机") }
                    } else {
                        items(state.dryerCards, key = { it.device.did }) { DesktopDryerCard(it) }
                    }
                }
                HomeMonitorCategory.BATTERY -> {
                    if (state.batteryItems.isEmpty()) {
                        item { EmptyBox("当前家庭下未找到电池供电设备") }
                    } else {
                        items(state.batteryItems, key = { it.device.did }) { DesktopBatteryCard(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyBox(message: String) {
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Text(message, style = Fluent2Theme.typography.body, color = Fluent2Theme.colors.textSecondary)
    }
}

@Composable
private fun DeviceHeader(device: MijiaDevice, badgeText: String, badgeTone: BadgeTone) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(device.name, style = Fluent2Theme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val loc = listOf(device.homeName, device.roomName, device.model).filter { it.isNotBlank() }.joinToString(" · ")
            Text(loc, style = Fluent2Theme.typography.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FluentBadge(text = badgeText, tone = badgeTone)
    }
}

@Composable
private fun DesktopEnvCard(card: EnvironmentDeviceCardData) {
    val tone = if (!card.device.isOnline) BadgeTone.WARNING else BadgeTone.BRAND
    val badge = if (!card.device.isOnline) "离线" else card.categoryLabel
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeader(card.device, badge, tone)
        Spacer(Modifier.height(10.dp))
        val tiles = buildList {
            card.temperature?.let { add("环境温度" to "${String.format(Locale.US, "%.1f", it)} °C") }
            card.humidity?.let { add("相对湿度" to "${it.toInt()} %") }
            card.pm25?.let { add("PM2.5" to "$it μg/m³") }
            card.fanSpeedRpm?.let { add("风机转速" to "$it RPM") }
            card.filterLifePercent?.let { add("滤芯寿命" to "$it %") }
            card.waterTankFull?.let { add("水箱状态" to if (it) "水满" else "正常") }
            card.batteryPercent?.let { add("设备电量" to "$it %") }
            card.isOn?.let { add("电源开关" to if (it) "开启" else "关闭") }
        }
        if (tiles.isEmpty()) {
            Text(
                text = if (card.device.isOnline) "蓝牙/低功耗设备暂无活跃上报值" else "设备当前离线",
                style = Fluent2Theme.typography.caption,
                color = Fluent2Theme.colors.textTertiary,
            )
        } else {
            TileGrid2Col(tiles)
        }
    }
}

@Composable
private fun DesktopPowerCard(card: PowerPlugCardData) {
    val tone = when {
        !card.device.isOnline -> BadgeTone.WARNING
        card.isOn == true -> BadgeTone.SUCCESS
        else -> BadgeTone.NEUTRAL
    }
    val badge = when {
        !card.device.isOnline -> "离线"
        card.isOn == true -> "通电中"
        card.isOn == false -> "已断电"
        else -> "在线"
    }
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeader(card.device, badge, tone)
        Spacer(Modifier.height(10.dp))
        TileGrid2Col(
            listOf(
                "实时功率" to (card.powerWatts?.let { "${String.format(Locale.US, "%.1f", it)} W" } ?: "该机型不支持"),
                "内部温度" to (card.internalTemp?.let { "${String.format(Locale.US, "%.1f", it)} °C" } ?: "该机型不支持"),
                "今日用电" to (card.todayKwh?.let { "${String.format(Locale.US, "%.2f", it)} kWh" } ?: "无云端统计"),
                "近7天合计" to (card.sevenDayTotalKwh?.let { "${String.format(Locale.US, "%.2f", it)} kWh" } ?: "无云端统计"),
            )
        )
    }
}

@Composable
private fun DesktopDryerCard(card: DryerCardData) {
    val tone = when {
        !card.device.isOnline -> BadgeTone.WARNING
        card.faultCode != null && card.faultCode != 0 -> BadgeTone.DANGER
        card.isOn == true -> BadgeTone.SUCCESS
        else -> BadgeTone.NEUTRAL
    }
    val badge = card.statusText ?: if (card.isOn == true) "运行中" else "待机/关机"
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeader(card.device, badge, tone)
        Spacer(Modifier.height(10.dp))
        val tiles = (buildList {
            card.modeText?.let { add("当前模式" to it) }
            card.leftMinutes?.let { add("剩余时间" to "$it min") }
            card.dryingLevelText?.let { add("烘干程度" to it) }
            card.temperature?.let { add("筒内温度" to "${String.format(Locale.US, "%.1f", it)} °C") }
            card.faultCode?.let { add("故障码" to "$it") }
        } + card.extraItems).distinctBy { it.first }.take(8)
        if (tiles.isEmpty()) {
            Text(
                text = if (card.device.isOnline) "暂无可展示状态" else "设备当前离线",
                style = Fluent2Theme.typography.caption,
                color = Fluent2Theme.colors.textTertiary,
            )
        } else {
            TileGrid2Col(tiles)
        }
    }
}

@Composable
private fun DesktopBatteryCard(item: BatteryDeviceItem) {
    val colors = Fluent2Theme.colors
    val pct = item.batteryPercent
    val (tone, barColor, badgeText) = when {
        pct == null -> Triple(BadgeTone.NEUTRAL, colors.textTertiary, item.statusNote ?: "未上报")
        pct < 20 -> Triple(BadgeTone.DANGER, colors.dangerText, "$pct% · 低电量")
        pct < 50 -> Triple(BadgeTone.WARNING, colors.warningText, "$pct%")
        else -> Triple(BadgeTone.SUCCESS, colors.successText, "$pct%")
    }
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeader(item.device, badgeText, tone)
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(item.categoryLabel, style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            if (!item.statusNote.isNullOrBlank() && pct != null) {
                Text(item.statusNote, style = Fluent2Theme.typography.caption, color = colors.dangerText)
            }
        }
        if (pct != null) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(Fluent2Theme.shapes.pill)
                    .background(colors.subtleSurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((pct / 100f).coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(Fluent2Theme.shapes.pill)
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun TileGrid2Col(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FluentInfoTile(label = pair[0].first, value = pair[0].second, modifier = Modifier.weight(1f))
                if (pair.size > 1) {
                    FluentInfoTile(label = pair[1].first, value = pair[1].second, modifier = Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun isCategoryEmpty(state: DesktopUiState): Boolean = when (state.homeCategory) {
    HomeMonitorCategory.ENVIRONMENT -> state.envCards.isEmpty()
    HomeMonitorCategory.POWER -> state.plugCards.isEmpty()
    HomeMonitorCategory.DRYER -> state.dryerCards.isEmpty()
    HomeMonitorCategory.BATTERY -> state.batteryItems.isEmpty()
}
