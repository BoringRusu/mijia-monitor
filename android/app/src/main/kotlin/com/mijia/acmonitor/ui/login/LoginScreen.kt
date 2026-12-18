package com.mijia.acmonitor.ui.login

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.crypto.ThemeMode
import com.mijia.acmonitor.ui.theme.BadgeTone
import com.mijia.acmonitor.ui.theme.Fluent2Theme
import com.mijia.acmonitor.ui.theme.FluentBadge
import com.mijia.acmonitor.ui.theme.FluentCard
import com.mijia.acmonitor.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.ui.theme.FluentSecondaryButton

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    onEnsureStarted: () -> Unit,
    onRefreshQr: () -> Unit,
    onSaveQrToGallery: () -> Unit,
    onEnableMockMode: () -> Unit,
) {
    LaunchedEffect(Unit) {
        onEnsureStarted()
    }

    LoginScreenContent(
        uiState = uiState,
        onRefreshQr = onRefreshQr,
        onSaveQrToGallery = onSaveQrToGallery,
        onEnableMockMode = onEnableMockMode,
    )
}

@Composable
fun LoginScreenContent(
    uiState: LoginUiState,
    onRefreshQr: () -> Unit,
    onSaveQrToGallery: () -> Unit,
    onEnableMockMode: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FluentBadge(
                text = "按需直连 · 零后台驻留",
                tone = BadgeTone.BRAND,
            )
            Text(
                text = "米家空调底层状态监测",
                style = Fluent2Theme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "使用小米账号扫码授权（cn 区域），凭证通过 Android Keystore AES-256-GCM 硬件加密保存于本地。",
                style = Fluent2Theme.typography.body,
                color = colors.textSecondary,
            )
        }

        FluentCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val tone = when (uiState.stage) {
                    QrLoginStage.LOADING_QR -> BadgeTone.NEUTRAL
                    QrLoginStage.WAITING_SCAN -> BadgeTone.BRAND
                    QrLoginStage.EXPIRED -> BadgeTone.WARNING
                    QrLoginStage.ERROR -> BadgeTone.DANGER
                }
                val badgeText = when (uiState.stage) {
                    QrLoginStage.LOADING_QR -> "准备二维码"
                    QrLoginStage.WAITING_SCAN -> "等待扫码确认"
                    QrLoginStage.EXPIRED -> "二维码已过期"
                    QrLoginStage.ERROR -> "请求异常"
                }
                FluentBadge(text = badgeText, tone = tone)

                Box(
                    modifier = Modifier
                        .size(228.dp)
                        .clip(Fluent2Theme.shapes.card)
                        .background(Color.White)
                        .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.card),
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = uiState.qrBitmap
                    when {
                        bitmap != null -> {
                            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = "米家登录二维码",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                            )
                        }
                        uiState.stage == QrLoginStage.LOADING_QR -> {
                            CircularProgressIndicator(
                                color = colors.brandPrimary,
                                strokeWidth = 3.dp,
                            )
                        }
                        else -> {
                            Text(
                                text = "请点击下方按钮重新生成二维码",
                                style = Fluent2Theme.typography.caption,
                                color = Color(0xFF616161),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                Text(
                    text = uiState.statusText,
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                FluentPrimaryButton(
                    text = if (uiState.isSavingQr) "正在保存..." else "保存二维码到相册",
                    onClick = onSaveQrToGallery,
                    enabled = uiState.qrBitmap != null && !uiState.isSavingQr,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FluentSecondaryButton(
                        text = "刷新二维码",
                        onClick = onRefreshQr,
                        modifier = Modifier.weight(1f),
                    )
                    FluentSecondaryButton(
                        text = "Mock 预览",
                        onClick = onEnableMockMode,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!uiState.saveNotice.isNullOrBlank()) {
                    val isOk = uiState.saveNotice.startsWith("已保存")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Fluent2Theme.shapes.control)
                            .background(if (isOk) colors.successBackground else colors.dangerBackground)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = uiState.saveNotice,
                            style = Fluent2Theme.typography.caption,
                            color = if (isOk) colors.successText else colors.dangerText,
                        )
                    }
                }
            }
        }

        FluentCard(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = colors.subtleSurface,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = "单机操作指引",
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "1. 点击「保存二维码到相册」（无需存储权限）\n" +
                    "2. 打开手机上的「米家」App → 右上角「+」→「扫一扫」→ 右下角「相册」选择刚保存的二维码\n" +
                    "3. 点击确认登录后，返回本应用即可自动进入空调数据看板。",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginScreenPreviewLight() {
    Fluent2Theme(themeMode = ThemeMode.LIGHT) {
        val dummyBitmap = remember { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888) }
        LoginScreenContent(
            uiState = LoginUiState(
                stage = QrLoginStage.WAITING_SCAN,
                qrBitmap = dummyBitmap,
                statusText = "等待米家 App 扫码确认（有效期约 5 分钟）",
            ),
            onRefreshQr = {},
            onSaveQrToGallery = {},
            onEnableMockMode = {},
        )
    }
}
