package com.mijia.acmonitor.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.BatteryDeviceItem
import com.mijia.acmonitor.data.mijia.DryerCardData
import com.mijia.acmonitor.data.mijia.EnvironmentDeviceCardData
import com.mijia.acmonitor.data.mijia.HomeMonitorCategory
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaHome
import com.mijia.acmonitor.data.mijia.PowerPlugCardData
import com.mijia.acmonitor.ui.theme.BadgeTone
import com.mijia.acmonitor.ui.theme.Fluent2Theme
import com.mijia.acmonitor.ui.theme.FluentBadge
import com.mijia.acmonitor.ui.theme.FluentCard
import com.mijia.acmonitor.ui.theme.FluentHomeDropdown
import com.mijia.acmonitor.ui.theme.FluentInfoTile
import java.util.Locale

@Composable
fun HomeMonitorScreen(
    uiState: HomeMonitorUiState,
    homes: List<MijiaHome>,
    allDevices: List<MijiaDevice>,
    selectedHomeId: String,
    mockMode: Boolean,
    onSelectHome: (String) -> Unit,
    onSelectCategory: (HomeMonitorCategory) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = Fluent2Theme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground),
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                FluentHomeDropdown(
                    homes = homes,
                    selectedHomeId = selectedHomeId,
                    totalDeviceCount = allDevices.size,
                    onSelectHome = onSelectHome,
                )
                if (mockMode) {
                    FluentBadge(text = "Mock", tone = BadgeTone.WARNING)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRefresh, enabled = !uiState.isLoading) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.brandPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "刷新全屋监测",
                            tint = colors.textPrimary,
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "设置与账号",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        // Category Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HomeMonitorCategory.entries.forEach { category ->
                val selected = category == uiState.selectedCategory
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(if (selected) colors.brandTint else colors.cardSurface)
                        .border(
                            1.dp,
                            if (selected) colors.brandPrimary else colors.strokeDefault,
                            Fluent2Theme.shapes.pill,
                        )
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = category.label,
                        style = Fluent2Theme.typography.bodyStrong,
                        color = if (selected) colors.brandPrimary else colors.textPrimary,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!uiState.errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.dangerBackground)
                    .padding(12.dp),
            ) {
                Text(
                    text = uiState.errorMessage,
                    style = Fluent2Theme.typography.caption,
                    color = colors.dangerText,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (uiState.isLoading && isCategoryEmpty(uiState)) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = colors.brandPrimary)
                    Text(
                        text = "正在按需拉取${uiState.selectedCategory.label}数据...",
                        style = Fluent2Theme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (uiState.selectedCategory) {
                HomeMonitorCategory.ENVIRONMENT -> {
                    if (uiState.envCards.isEmpty()) {
                        item { EmptyCategoryCard("当前家庭下未找到温湿度计、净化器或除湿机") }
                    } else {
                        items(uiState.envCards, key = { it.device.did }) { card ->
                            EnvironmentCard(card)
                        }
                    }
                }
                HomeMonitorCategory.POWER -> {
                    if (uiState.plugCards.isEmpty()) {
                        item { EmptyCategoryCard("当前家庭下未找到智能插座或空调伴侣") }
                    } else {
                        items(uiState.plugCards, key = { it.device.did }) { card ->
                            PowerPlugCard(card)
                        }
                    }
                }
                HomeMonitorCategory.DRYER -> {
                    if (uiState.dryerCards.isEmpty()) {
                        item { EmptyCategoryCard("当前家庭下未找到热泵干衣机") }
                    } else {
                        items(uiState.dryerCards, key = { it.device.did }) { card ->
                            DryerCard(card)
                        }
                    }
                }
                HomeMonitorCategory.BATTERY -> {
                    if (uiState.batteryItems.isEmpty()) {
                        item { EmptyCategoryCard("当前家庭下未找到电池供电设备") }
                    } else {
                        items(uiState.batteryItems, key = { it.device.did }) { item ->
                            BatteryRowCard(item)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCategoryCard(message: String) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            style = Fluent2Theme.typography.body,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun DeviceHeaderRow(
    device: MijiaDevice,
    badgeText: String,
    badgeTone: BadgeTone,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                style = Fluent2Theme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val loc = listOf(device.homeName, device.roomName, device.model)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            Text(
                text = loc,
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FluentBadge(text = badgeText, tone = badgeTone)
    }
}

@Composable
private fun EnvironmentCard(card: EnvironmentDeviceCardData) {
    val tone = if (!card.device.isOnline) BadgeTone.WARNING else BadgeTone.BRAND
    val badge = if (!card.device.isOnline) "离线" else card.categoryLabel

    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeaderRow(card.device, badge, tone)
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
                text = if (card.device.isOnline) "该蓝牙/低功耗设备暂无活跃上报值" else "设备当前离线",
                style = Fluent2Theme.typography.caption,
                color = Fluent2Theme.colors.textTertiary,
            )
        } else {
            TwoColTileGrid(tiles)
        }
    }
}

@Composable
private fun PowerPlugCard(card: PowerPlugCardData) {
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
        DeviceHeaderRow(card.device, badge, tone)
        Spacer(Modifier.height(10.dp))

        val tiles = buildList {
            add("实时功率" to (card.powerWatts?.let { "${String.format(Locale.US, "%.1f", it)} W" } ?: "该机型不支持"))
            add("内部温度" to (card.internalTemp?.let { "${String.format(Locale.US, "%.1f", it)} °C" } ?: "该机型不支持"))
            add("今日用电" to (card.todayKwh?.let { "${String.format(Locale.US, "%.2f", it)} kWh" } ?: "无云端统计"))
            add("近7天合计" to (card.sevenDayTotalKwh?.let { "${String.format(Locale.US, "%.2f", it)} kWh" } ?: "无云端统计"))
        }
        TwoColTileGrid(tiles)
    }
}

@Composable
private fun DryerCard(card: DryerCardData) {
    val tone = when {
        !card.device.isOnline -> BadgeTone.WARNING
        card.faultCode != null && card.faultCode != 0 -> BadgeTone.DANGER
        card.isOn == true -> BadgeTone.SUCCESS
        else -> BadgeTone.NEUTRAL
    }
    val badge = card.statusText ?: if (card.isOn == true) "运行中" else "待机/关机"

    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeaderRow(card.device, badge, tone)
        Spacer(Modifier.height(10.dp))

        val tiles = buildList {
            card.modeText?.let { add("当前模式" to it) }
            card.leftMinutes?.let { add("剩余时间" to "$it min") }
            card.dryingLevelText?.let { add("烘干程度" to it) }
            card.temperature?.let { add("筒内温度" to "${String.format(Locale.US, "%.1f", it)} °C") }
            card.faultCode?.let { add("故障码" to "$it") }
        } + card.extraItems

        if (tiles.isEmpty()) {
            Text(
                text = if (card.device.isOnline) "暂无可展示状态" else "设备当前离线",
                style = Fluent2Theme.typography.caption,
                color = Fluent2Theme.colors.textTertiary,
            )
        } else {
            TwoColTileGrid(tiles.distinctBy { it.first }.take(8))
        }
    }
}

@Composable
private fun BatteryRowCard(item: BatteryDeviceItem) {
    val colors = Fluent2Theme.colors
    val pct = item.batteryPercent
    val (tone, barColor, badgeText) = when {
        pct == null -> Triple(BadgeTone.NEUTRAL, colors.textTertiary, item.statusNote ?: "未上报")
        pct < 20 -> Triple(BadgeTone.DANGER, colors.dangerText, "$pct% · 低电量")
        pct < 50 -> Triple(BadgeTone.WARNING, colors.warningText, "$pct%")
        else -> Triple(BadgeTone.SUCCESS, colors.successText, "$pct%")
    }

    FluentCard(modifier = Modifier.fillMaxWidth()) {
        DeviceHeaderRow(item.device, badgeText, tone)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.categoryLabel,
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            if (!item.statusNote.isNullOrBlank() && pct != null) {
                Text(
                    text = item.statusNote,
                    style = Fluent2Theme.typography.caption,
                    color = colors.dangerText,
                )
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
                val fraction = (pct / 100f).coerceIn(0.03f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(Fluent2Theme.shapes.pill)
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun TwoColTileGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FluentInfoTile(
                    label = pair[0].first,
                    value = pair[0].second,
                    modifier = Modifier.weight(1f),
                )
                if (pair.size > 1) {
                    FluentInfoTile(
                        label = pair[1].first,
                        value = pair[1].second,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun isCategoryEmpty(state: HomeMonitorUiState): Boolean = when (state.selectedCategory) {
    HomeMonitorCategory.ENVIRONMENT -> state.envCards.isEmpty()
    HomeMonitorCategory.POWER -> state.plugCards.isEmpty()
    HomeMonitorCategory.DRYER -> state.dryerCards.isEmpty()
    HomeMonitorCategory.BATTERY -> state.batteryItems.isEmpty()
}
