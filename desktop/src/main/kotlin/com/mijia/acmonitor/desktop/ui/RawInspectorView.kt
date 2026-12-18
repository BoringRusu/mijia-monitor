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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.MappedPropertyItem
import com.mijia.acmonitor.desktop.DesktopUiState
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentDevicePillBar
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSearchBar

@Composable
fun RawInspectorView(
    state: DesktopUiState,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    var searchQuery by remember { mutableStateOf("") }
    var onlySupported by remember { mutableStateOf(false) }

    val allItems = state.snapshot?.allReadableProperties.orEmpty()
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
            .background(colors.canvasBackground)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Raw MIoT 属性透视（中英对照）", style = Fluent2Theme.typography.titleLarge, color = colors.textPrimary)
                val deviceLabel = state.snapshot?.device?.let { "${it.name} · ${it.model}" } ?: "未选中设备"
                Text(deviceLabel, style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            }
            FluentPrimaryButton(
                text = if (state.isRefreshingSnapshot) "刷新中..." else "刷新全部属性",
                onClick = onRefresh,
                enabled = !state.isRefreshingSnapshot,
            )
        }

        if (state.visibleDevices.isNotEmpty()) {
            FluentDevicePillBar(
                devices = state.visibleDevices,
                selectedDid = state.selectedDeviceDid,
                onSelectDevice = onSelectDevice,
                deviceStatuses = state.pillStatuses,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FluentSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "搜索英文/中文属性名、siid.piid（如 12.15）或数值",
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(Fluent2Theme.shapes.control)
                    .background(if (onlySupported) colors.brandTint else colors.cardSurface)
                    .border(1.dp, if (onlySupported) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.control)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onlySupported = !onlySupported }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = if (onlySupported) "仅有效项 ✓ (${filteredItems.size}/${allItems.size})" else "全部 (${filteredItems.size}/${allItems.size})",
                    style = Fluent2Theme.typography.caption,
                    color = if (onlySupported) colors.brandPrimary else colors.textSecondary,
                )
            }
        }

        if (filteredItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (allItems.isEmpty()) "暂无可读属性数据" else "未找到匹配“$searchQuery”的属性",
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 360.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(filteredItems, key = { "${it.siid}.${it.piid}" }) { item ->
                    DesktopRawPropertyCard(item)
                }
            }
        }
    }
}

@Composable
private fun DesktopRawPropertyCard(item: MappedPropertyItem) {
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
                    Text(item.idLabel, style = Fluent2Theme.typography.monoBadge, color = colors.brandPrimary)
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
                .padding(horizontal = 10.dp, vertical = 7.dp),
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
