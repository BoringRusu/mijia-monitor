package com.mijia.acmonitor.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.crypto.ThemeMode
import com.mijia.acmonitor.data.mijia.MappedPropertyItem
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import com.mijia.acmonitor.ui.dashboard.DashboardUiState
import com.mijia.acmonitor.ui.theme.BadgeTone
import com.mijia.acmonitor.ui.theme.Fluent2Theme
import com.mijia.acmonitor.ui.theme.FluentBadge
import com.mijia.acmonitor.ui.theme.FluentCard
import com.mijia.acmonitor.ui.theme.FluentDevicePillBar
import com.mijia.acmonitor.ui.theme.FluentSearchBar

@Composable
fun RawInspectorScreen(
    uiState: DashboardUiState,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var onlySupported by rememberSaveable { mutableStateOf(false) }

    val allItems = uiState.snapshot?.allReadableProperties.orEmpty()
    val filteredItems = remember(allItems, searchQuery, onlySupported) {
        val q = searchQuery.trim().lowercase()
        allItems.filter { item ->
            val passSupport = !onlySupported || item.isSupported
            val passQuery = q.isEmpty() ||
                item.idLabel.contains(q) ||
                item.propertyName.lowercase().contains(q) ||
                item.serviceName.lowercase().contains(q) ||
                item.displayValue.lowercase().contains(q) ||
                item.rawValue.lowercase().contains(q) ||
                (item.propertyZh?.lowercase()?.contains(q) == true) ||
                (item.serviceZh?.lowercase()?.contains(q) == true) ||
                (item.valueZh?.lowercase()?.contains(q) == true)
            passSupport && passQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Raw MIoT 属性透视",
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                val deviceLabel = uiState.snapshot?.device?.let { "${it.name} · ${it.model}" }
                    ?: "未选中设备"
                Text(
                    text = deviceLabel,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !uiState.isRefreshingSnapshot,
            ) {
                if (uiState.isRefreshingSnapshot) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.brandPrimary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新全部属性",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        if (uiState.visibleDevices.isNotEmpty()) {
            FluentDevicePillBar(
                devices = uiState.visibleDevices,
                selectedDid = uiState.selectedDeviceDid,
                onSelectDevice = onSelectDevice,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(10.dp))
        }

        // Search + filter bar
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FluentSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "搜索英文/中文属性名、siid.piid（如 12.7）或数值",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "显示 ${filteredItems.size} / ${allItems.size} 项可读属性",
                    style = Fluent2Theme.typography.timestamp,
                    color = colors.textSecondary,
                )

                val filterBg = if (onlySupported) colors.brandTint else colors.cardSurface
                val filterBorder = if (onlySupported) colors.brandPrimary else colors.strokeDefault
                val filterFg = if (onlySupported) colors.brandPrimary else colors.textSecondary
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(filterBg)
                        .border(1.dp, filterBorder, Fluent2Theme.shapes.pill)
                        .clickable { onlySupported = !onlySupported }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (onlySupported) "仅显示有效项 ✓" else "包含异常项",
                        style = Fluent2Theme.typography.caption,
                        color = filterFg,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (allItems.isEmpty()) "暂无可读属性数据" else "未找到匹配“$searchQuery”的属性",
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = filteredItems,
                    key = { "${it.siid}.${it.piid}" },
                ) { item ->
                    RawPropertyRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun RawPropertyRow(item: MappedPropertyItem) {
    val colors = Fluent2Theme.colors
    FluentCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.control)
                        .background(colors.brandTint)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = item.idLabel,
                        style = Fluent2Theme.typography.monoBadge,
                        color = colors.brandPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    val propLine = if (!item.propertyZh.isNullOrBlank()) {
                        "${item.propertyName}  ·  ${item.propertyZh}"
                    } else {
                        item.propertyName
                    }
                    Text(
                        text = propLine,
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val serviceLine = if (!item.serviceZh.isNullOrBlank()) {
                        "${item.serviceName}  ·  ${item.serviceZh}"
                    } else {
                        item.serviceName
                    }
                    Text(
                        text = serviceLine,
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FluentBadge(
                text = if (item.isSupported) "OK" else "code=${item.code}",
                tone = if (item.isSupported) BadgeTone.SUCCESS else BadgeTone.WARNING,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Fluent2Theme.shapes.control)
                .background(colors.subtleSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val valueLine = if (!item.valueZh.isNullOrBlank()) {
                "${item.displayValue}  ·  ${item.valueZh}"
            } else {
                item.displayValue
            }
            Text(
                text = valueLine,
                style = Fluent2Theme.typography.metricMedium,
                color = if (item.isSupported) colors.textPrimary else colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
            if (item.rawValue != item.displayValue && item.rawValue.length <= 24) {
                Text(
                    text = "raw: ${item.rawValue}",
                    style = Fluent2Theme.typography.monoBadge,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RawInspectorPreview() {
    val mock = remember { MockMijiaRepository() }
    val (homes, devices) = remember { mock.loadHomesAndDevices() }
    val snap = remember { mock.loadSnapshot(devices.first()) }
    Fluent2Theme(themeMode = ThemeMode.LIGHT) {
        RawInspectorScreen(
            uiState = DashboardUiState(
                homes = homes,
                allDevices = devices,
                visibleDevices = devices,
                selectedDeviceDid = devices.first().did,
                snapshot = snap,
            ),
            onSelectDevice = {},
            onRefresh = {},
        )
    }
}
