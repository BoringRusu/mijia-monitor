package com.mijia.acmonitor.ui.login

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mijia.acmonitor.data.crypto.SecureSessionStore
import com.mijia.acmonitor.data.media.QrCodeExporter
import com.mijia.acmonitor.data.mijia.MijiaAuthRepository
import com.mijia.acmonitor.data.mijia.MijiaSession
import com.mijia.acmonitor.data.mijia.QrLoginChallenge
import com.mijia.acmonitor.data.mijia.QrLoginPollResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class QrLoginStage {
    LOADING_QR,
    WAITING_SCAN,
    EXPIRED,
    ERROR,
}

data class LoginUiState(
    val stage: QrLoginStage = QrLoginStage.LOADING_QR,
    val qrBitmap: Bitmap? = null,
    val statusText: String = "正在向小米账号申请登录二维码...",
    val saveNotice: String? = null,
    val isSavingQr: Boolean = false,
)

class LoginViewModel(
    private val authRepository: MijiaAuthRepository,
    private val sessionStore: SecureSessionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var currentChallenge: QrLoginChallenge? = null

    fun ensureQrStarted() {
        if (currentChallenge == null && pollJob == null) {
            refreshQr()
        }
    }

    fun refreshQr() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    stage = QrLoginStage.LOADING_QR,
                    qrBitmap = null,
                    statusText = "正在向小米账号申请登录二维码...",
                    saveNotice = null,
                )
            }
            val challenge = runCatching { authRepository.createQrLoginChallenge() }
                .getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            stage = QrLoginStage.ERROR,
                            statusText = err.message ?: "获取二维码失败，请检查网络连接",
                        )
                    }
                    return@launch
                }

            currentChallenge = challenge
            val bitmap = QrCodeExporter.generateQrBitmap(challenge.loginUrl)
            _uiState.update {
                it.copy(
                    stage = QrLoginStage.WAITING_SCAN,
                    qrBitmap = bitmap,
                    statusText = "等待米家 App 扫码确认（有效期约 ${challenge.timeoutSec / 60} 分钟）",
                )
            }

            when (val result = authRepository.awaitQrLogin(challenge)) {
                is QrLoginPollResult.Success -> {
                    sessionStore.saveSession(result.session)
                    onLoginSuccessCallback?.invoke(result.session)
                }
                QrLoginPollResult.Expired -> {
                    _uiState.update {
                        it.copy(
                            stage = QrLoginStage.EXPIRED,
                            statusText = "二维码已过期，请点击下方「刷新二维码」重新生成",
                        )
                    }
                }
                is QrLoginPollResult.Error -> {
                    _uiState.update {
                        it.copy(
                            stage = QrLoginStage.ERROR,
                            statusText = result.message,
                        )
                    }
                }
            }
        }
    }

    fun saveQrToGallery(context: Context) {
        val bitmap = _uiState.value.qrBitmap ?: return
        if (_uiState.value.isSavingQr) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingQr = true, saveNotice = null) }
            val result = QrCodeExporter.saveQrToGallery(context, bitmap)
            _uiState.update {
                it.copy(
                    isSavingQr = false,
                    saveNotice = result.fold(
                        onSuccess = { path -> "已保存到相册 ($path)，现在可以切到米家 App → 扫一扫 → 从相册选取" },
                        onFailure = { e -> "保存失败：${e.message ?: "未知错误"}" },
                    ),
                )
            }
        }
    }

    var onLoginSuccessCallback: ((MijiaSession) -> Unit)? = null

    fun cancelPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    override fun onCleared() {
        super.onCleared()
        cancelPolling()
    }

    class Factory(
        private val authRepository: MijiaAuthRepository,
        private val sessionStore: SecureSessionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LoginViewModel(authRepository, sessionStore) as T
        }
    }
}
