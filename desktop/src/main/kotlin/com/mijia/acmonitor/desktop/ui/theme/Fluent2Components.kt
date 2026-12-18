package com.mijia.acmonitor.desktop.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.DevicePillStatus
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaHome
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class BadgeTone {
    BRAND,
    SUCCESS,
    WARNING,
    DANGER,
    NEUTRAL,
}

@Composable
fun FluentCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = Fluent2Theme.colors.cardSurface,
    borderColor: Color = Fluent2Theme.colors.strokeDefault,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Fluent2Theme.colors
    Surface(
        modifier = modifier,
        shape = Fluent2Theme.shapes.card,
        color = backgroundColor,
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun FluentBadge(
    text: String,
    tone: BadgeTone = BadgeTone.NEUTRAL,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
) {
    val colors = Fluent2Theme.colors
    val (bg, fg) = when (tone) {
        BadgeTone.BRAND -> colors.brandTint to colors.brandPrimary
        BadgeTone.SUCCESS -> colors.successBackground to colors.successText
        BadgeTone.WARNING -> colors.warningBackground to colors.warningText
        BadgeTone.DANGER -> colors.dangerBackground to colors.dangerText
        BadgeTone.NEUTRAL -> colors.neutralBadgeBackground to colors.neutralBadgeText
    }
    Row(
        modifier = modifier
            .clip(Fluent2Theme.shapes.pill)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = text,
            style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FluentPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = Fluent2Theme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(38.dp)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = Fluent2Theme.shapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.brandPrimary,
            contentColor = colors.onBrand,
            disabledContainerColor = colors.strokeDefault,
            disabledContentColor = colors.textTertiary,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        Text(text = text, style = Fluent2Theme.typography.bodyStrong)
    }
}

@Composable
fun FluentSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = Fluent2Theme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(38.dp)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = Fluent2Theme.shapes.control,
        border = BorderStroke(1.dp, colors.strokeDefault),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.cardSurface,
            contentColor = colors.textPrimary,
            disabledContentColor = colors.textTertiary,
        ),
    ) {
        Text(text = text, style = Fluent2Theme.typography.bodyStrong)
    }
}

@Composable
fun FluentHomeDropdown(
    homes: List<MijiaHome>,
    selectedHomeId: String,
    totalDeviceCount: Int,
    onSelectHome: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = Fluent2Theme.colors
    val currentLabel = if (selectedHomeId.isBlank()) {
        "全部家庭 ($totalDeviceCount)"
    } else {
        homes.firstOrNull { it.id == selectedHomeId }?.name ?: "全部家庭"
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Fluent2Theme.shapes.control)
                .background(colors.cardSurface)
                .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = currentLabel,
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "▾",
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textSecondary,
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.elevatedSurface,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = "全部家庭 ($totalDeviceCount)",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = if (selectedHomeId.isBlank()) colors.brandPrimary else colors.textPrimary,
                    )
                },
                onClick = {
                    expanded = false
                    onSelectHome("")
                },
            )
            homes.forEach { home ->
                val isSelected = home.id == selectedHomeId
                DropdownMenuItem(
                    text = {
                        Text(
                            text = home.name,
                            style = Fluent2Theme.typography.bodyStrong,
                            color = if (isSelected) colors.brandPrimary else colors.textPrimary,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectHome(home.id)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun FluentDevicePillBar(
    devices: List<MijiaDevice>,
    selectedDid: String?,
    onSelectDevice: (String) -> Unit,
    modifier: Modifier = Modifier,
    deviceStatuses: Map<String, DevicePillStatus> = emptyMap(),
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }

    val isOverflowing by remember { derivedStateOf { scrollState.maxValue > 0 } }
    val canScrollLeft by remember { derivedStateOf { scrollState.value > 0 } }
    val canScrollRight by remember { derivedStateOf { scrollState.value < scrollState.maxValue } }

    if (expanded) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                devices.forEach { device ->
                    DevicePillItem(
                        device = device,
                        status = deviceStatuses[device.did],
                        selected = device.did == selectedDid,
                        onClick = { onSelectDevice(device.did) },
                    )
                }
            }
            FluentCompactActionButton(
                text = "▴ 收起",
                emphasized = true,
                onClick = { expanded = false },
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isOverflowing) {
                FluentCompactActionButton(
                    text = "‹",
                    enabled = canScrollLeft,
                    modifier = Modifier.width(30.dp),
                    onClick = {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value - 280).coerceAtLeast(0))
                        }
                    },
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState)
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        if (scrollState.maxValue > 0) {
                            val scrollDelta = event.changes.firstOrNull()?.scrollDelta
                            if (scrollDelta != null) {
                                val delta = if (abs(scrollDelta.x) > abs(scrollDelta.y)) {
                                    scrollDelta.x
                                } else {
                                    scrollDelta.y
                                }
                                if (delta != 0f) {
                                    scope.launch {
                                        scrollState.scrollBy(delta * 56f)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                devices.forEach { device ->
                    DevicePillItem(
                        device = device,
                        status = deviceStatuses[device.did],
                        selected = device.did == selectedDid,
                        onClick = { onSelectDevice(device.did) },
                    )
                }
            }

            if (isOverflowing) {
                FluentCompactActionButton(
                    text = "›",
                    enabled = canScrollRight,
                    modifier = Modifier.width(30.dp),
                    onClick = {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value + 280).coerceAtMost(scrollState.maxValue))
                        }
                    },
                )
                FluentCompactActionButton(
                    text = "▾ 展开(${devices.size})",
                    onClick = { expanded = true },
                )
            }
        }
    }
}

@Composable
private fun DevicePillItem(
    device: MijiaDevice,
    status: DevicePillStatus?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val effectiveStatus = status ?: if (device.isOnline) DevicePillStatus.UNKNOWN else DevicePillStatus.OFFLINE
    val bg = when {
        selected -> colors.brandTint
        effectiveStatus == DevicePillStatus.FAULT -> colors.dangerBackground
        else -> colors.cardSurface
    }
    val border = when {
        selected -> colors.brandPrimary
        effectiveStatus == DevicePillStatus.FAULT -> colors.dangerText
        else -> colors.strokeDefault
    }
    val textColor = when {
        selected -> colors.brandPrimary
        effectiveStatus == DevicePillStatus.FAULT -> colors.dangerText
        effectiveStatus == DevicePillStatus.OFF || effectiveStatus == DevicePillStatus.OFFLINE -> colors.textSecondary
        else -> colors.textPrimary
    }
    val dotColor = when (effectiveStatus) {
        DevicePillStatus.RUNNING -> colors.successText
        DevicePillStatus.OFF -> colors.textTertiary
        DevicePillStatus.FAULT -> colors.dangerText
        DevicePillStatus.OFFLINE -> colors.warningText
        DevicePillStatus.UNKNOWN -> if (device.isOnline) colors.textSecondary else colors.warningText
    }
    val label = if (device.roomName.isNotBlank()) {
        "${device.name} · ${device.roomName}"
    } else {
        device.name
    }

    Row(
        modifier = Modifier
            .clip(Fluent2Theme.shapes.pill)
            .background(bg)
            .border(1.dp, border, Fluent2Theme.shapes.pill)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            style = Fluent2Theme.typography.bodyStrong,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun FluentCompactActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
) {
    val colors = Fluent2Theme.colors
    val bg = if (emphasized) colors.brandTint else colors.cardSurface
    val border = when {
        !enabled -> colors.strokeSubtle
        emphasized -> colors.brandPrimary
        else -> colors.strokeDefault
    }
    val textColor = when {
        !enabled -> colors.textTertiary
        emphasized -> colors.brandPrimary
        else -> colors.textPrimary
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(bg)
            .border(1.dp, border, Fluent2Theme.shapes.control)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (text.length <= 1) 4.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
fun FluentSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(colors.cardSurface)
            .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "🔍",
            style = Fluent2Theme.typography.caption,
            color = colors.textTertiary,
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = Fluent2Theme.typography.body,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = Fluent2Theme.typography.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.brandPrimary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Text(
                text = "清除",
                style = Fluent2Theme.typography.caption,
                color = colors.brandPrimary,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onQueryChange("") }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun FluentSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = Fluent2Theme.typography.sectionHeader,
            color = colors.textSecondary,
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
fun FluentInfoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Fluent2Theme.colors.textPrimary,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = modifier
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = Fluent2Theme.typography.caption,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = Fluent2Theme.typography.metricMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FluentSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Fluent2Theme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onBrand,
            checkedTrackColor = colors.brandPrimary,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.subtleSurface,
            uncheckedBorderColor = colors.strokeDefault,
        ),
    )
}
