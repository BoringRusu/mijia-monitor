package com.mijia.acmonitor.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaHome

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
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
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
            style = Fluent2Theme.typography.caption.copy(
                fontFeatureSettings = "tnum",
            ),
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
        modifier = modifier.height(44.dp),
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
        modifier = modifier.height(44.dp),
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
                .clip(Fluent2Theme.shapes.control)
                .background(colors.cardSurface)
                .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = currentLabel,
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "切换家庭",
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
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

@Composable
fun FluentDevicePillBar(
    devices: List<MijiaDevice>,
    selectedDid: String?,
    onSelectDevice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Fluent2Theme.colors
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        devices.forEach { device ->
            val selected = device.did == selectedDid
            val bg = if (selected) colors.brandTint else colors.cardSurface
            val border = if (selected) colors.brandPrimary else colors.strokeDefault
            val textColor = if (selected) colors.brandPrimary else colors.textPrimary
            val dotColor = if (device.isOnline) colors.successText else colors.textTertiary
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
                    .clickable { onSelectDevice(device.did) }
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
            .height(44.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(colors.cardSurface)
            .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp),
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
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "清除搜索",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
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
    minHeight: Dp = 64.dp,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = modifier
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onBrand,
            checkedTrackColor = colors.brandPrimary,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.subtleSurface,
            uncheckedBorderColor = colors.strokeDefault,
        ),
    )
}
