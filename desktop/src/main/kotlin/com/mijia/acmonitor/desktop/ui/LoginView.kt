package com.mijia.acmonitor.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.desktop.DesktopUiState
import com.mijia.acmonitor.desktop.QrLoginStage
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSecondaryButton

@Composable
fun LoginView(
    state: DesktopUiState,
    onRefreshQr: () -> Unit,
    onSaveQrToDesktop: () -> Unit,
    onEnableMockMode: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        FluentCard(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
            contentPadding = PaddingValues(28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: QR Box + Status
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val (badgeText, tone) = when (state.qrStage) {
                        QrLoginStage.LOADING_QR -> "准备二维码" to BadgeTone.NEUTRAL
                        QrLoginStage.WAITING_SCAN -> "等待手机扫码确认" to BadgeTone.BRAND
                        QrLoginStage.EXPIRED -> "二维码已过期" to BadgeTone.WARNING
                        QrLoginStage.ERROR -> "请求异常" to BadgeTone.DANGER
                    }
                    FluentBadge(text = badgeText, tone = tone)

                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(Fluent2Theme.shapes.card)
                            .background(Color.White)
                            .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.card),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = state.qrImageBitmap
                        when {
                            bmp != null -> Image(
                                bitmap = bmp,
                                contentDescription = "米家登录二维码",
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                            )
                            state.qrStage == QrLoginStage.LOADING_QR -> {
                                CircularProgressIndicator(color = colors.brandPrimary, strokeWidth = 3.dp)
                            }
                            else -> {
                                Text(
                                    text = "请点击右侧「刷新二维码」",
                                    style = Fluent2Theme.typography.caption,
                                    color = Color(0xFF616161),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    Text(
                        text = state.qrStatusText,
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                // Right: Instructions & Actions
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FluentBadge(text = "Windows 桌面版 · 零后台驻留", tone = BadgeTone.BRAND)
                    Text(
                        text = "米家空调底层状态监测",
                        style = Fluent2Theme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "直连中国大陆米家云端（api.io.mi.com），打开才拉取数据，关闭窗口即彻底退出。登录凭证使用 Windows DPAPI 绑定当前用户加密保存在本机。",
                        style = Fluent2Theme.typography.body,
                        color = colors.textSecondary,
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Fluent2Theme.shapes.control)
                            .background(colors.subtleSurface)
                            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "扫码步骤",
                            style = Fluent2Theme.typography.bodyStrong,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "1. 打开手机「米家」App → 右上角「+」→「扫一扫」\n" +
                                "2. 直接对准左侧电脑屏幕上的二维码扫码\n" +
                                "3. 手机点击确认登录后，桌面端即刻载入全部家庭空调与底层参数。",
                            style = Fluent2Theme.typography.caption,
                            color = colors.textSecondary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FluentPrimaryButton(
                            text = "刷新二维码",
                            onClick = onRefreshQr,
                            modifier = Modifier.weight(1f),
                        )
                        FluentSecondaryButton(
                            text = "Mock 预览模式",
                            onClick = onEnableMockMode,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    FluentSecondaryButton(
                        text = "保存二维码 PNG 到桌面",
                        onClick = onSaveQrToDesktop,
                        enabled = state.qrBufferedImage != null,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!state.qrSaveNotice.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.qrSaveNotice,
                            style = Fluent2Theme.typography.caption,
                            color = colors.successText,
                        )
                    }
                }
            }
        }
    }
}
