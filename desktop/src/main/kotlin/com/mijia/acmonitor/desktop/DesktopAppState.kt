package com.mijia.acmonitor.desktop

import androidx.compose.ui.graphics.ImageBitmap
import com.mijia.acmonitor.data.mijia.AcHistoryBundle
import com.mijia.acmonitor.data.mijia.AirConditionerMapper
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.BatteryDeviceItem
import com.mijia.acmonitor.data.mijia.DevicePillStatus
import com.mijia.acmonitor.data.mijia.DryerCardData
import com.mijia.acmonitor.data.mijia.EnvironmentDeviceCardData
import com.mijia.acmonitor.data.mijia.HistoryTimeRange
import com.mijia.acmonitor.data.mijia.HomeMonitorCategory
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsCalculator
import com.mijia.acmonitor.data.mijia.MijiaAuthExpiredException
import com.mijia.acmonitor.data.mijia.MijiaAuthRepository
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaDeviceRepository
import com.mijia.acmonitor.data.mijia.MijiaHome
import com.mijia.acmonitor.data.mijia.MijiaSession
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import com.mijia.acmonitor.data.mijia.PowerPlugCardData
import com.mijia.acmonitor.data.mijia.PropHistoryMetric
import com.mijia.acmonitor.data.mijia.QrLoginChallenge
import com.mijia.acmonitor.data.mijia.QrLoginPollResult
import com.mijia.acmonitor.desktop.platform.CsvLoadedDataset
import com.mijia.acmonitor.desktop.platform.DesktopPreferences
import com.mijia.acmonitor.desktop.platform.DesktopQrGenerator
import com.mijia.acmonitor.desktop.platform.EfficiencyModePolicy
import com.mijia.acmonitor.desktop.platform.LocalHistoryRange
import com.mijia.acmonitor.desktop.platform.LocalHistorySample
import com.mijia.acmonitor.desktop.platform.LocalMetricKey
import com.mijia.acmonitor.desktop.platform.LocalTelemetryHistoryStore
import com.mijia.acmonitor.desktop.platform.TelemetryCsvRecorder
import com.mijia.acmonitor.desktop.platform.ThemeMode
import com.mijia.acmonitor.desktop.platform.WindowsProcessOptimizer
import com.mijia.acmonitor.desktop.platform.WindowsSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.awt.image.BufferedImage
import java.io.File

enum class DesktopTab(val label: String, val badgeIcon: String) {
    DASHBOARD("空调看板", "❄"),
    COMPARE("数据对比", "⇄"),
    INSPECTOR("属性透视", "☰"),
    HOME_MONITOR("全屋监测", "⌂"),
}

enum class CompareDataSource(val label: String) {
    LOCAL_HISTORY("当前设备本地趋势"),
    CSV_LOG("已录制 CSV 日志"),
}

enum class CompareChartMode(val label: String) {
    OVERLAY("同图叠加"),
    STACKED_SYNC("分轨同步"),
}

enum class QrLoginStage {
    LOADING_QR,
    WAITING_SCAN,
    EXPIRED,
    ERROR,
}

data class TelemetryRecordingState(
    val isRecording: Boolean = false,
    val targetDid: String? = null,
    val targetDeviceName: String = "",
    val intervalSec: Int = 20,
    val stageTag: String = "普通模式",
    val sampleCount: Int = 0,
    val startedAtMs: Long? = null,
    val lastSampleAtMs: Long? = null,
    val currentFilePath: String? = null,
    val lastSavedFilePath: String? = null,
    val statusNotice: String? = null,
)

data class DesktopUiState(
    val initialized: Boolean = false,
    val session: MijiaSession? = null,
    val prefs: DesktopPreferences = DesktopPreferences(),
    val activeTab: DesktopTab = DesktopTab.DASHBOARD,

    // Login
    val qrStage: QrLoginStage = QrLoginStage.LOADING_QR,
    val qrImageBitmap: ImageBitmap? = null,
    val qrBufferedImage: BufferedImage? = null,
    val qrStatusText: String = "正在向小米账号申请登录二维码...",
    val qrSaveNotice: String? = null,

    // Devices & Dashboard
    val homes: List<MijiaHome> = emptyList(),
    val allDevices: List<MijiaDevice> = emptyList(),
    val visibleDevices: List<MijiaDevice> = emptyList(),
    val selectedDeviceDid: String? = null,
    val snapshot: AirConditionerSnapshot? = null,
    val isLoadingDevices: Boolean = false,
    val isRefreshingSnapshot: Boolean = false,
    val errorMessage: String? = null,

    // History
    val historyRange: HistoryTimeRange = HistoryTimeRange.LAST_7D,
    val selectedHistoryMetric: PropHistoryMetric = PropHistoryMetric.COMPRESSOR_FREQ,
    val historyBundle: AcHistoryBundle? = null,
    val isLoadingHistory: Boolean = false,
    val historyError: String? = null,

    // Whole-Home Monitor
    val homeCategory: HomeMonitorCategory = HomeMonitorCategory.ENVIRONMENT,
    val envCards: List<EnvironmentDeviceCardData> = emptyList(),
    val plugCards: List<PowerPlugCardData> = emptyList(),
    val dryerCards: List<DryerCardData> = emptyList(),
    val batteryItems: List<BatteryDeviceItem> = emptyList(),
    val isLoadingHomeMonitor: Boolean = false,
    val homeMonitorError: String? = null,

    // CSV Telemetry Recorder
    val recording: TelemetryRecordingState = TelemetryRecordingState(),

    // Device Pill Statuses & Local 7-Day Trend Store
    val pillStatuses: Map<String, DevicePillStatus> = emptyMap(),
    val localHistorySamples: List<LocalHistorySample> = emptyList(),
    val inspectedMetric: LocalMetricKey? = null,
    val inspectedRange: LocalHistoryRange = LocalHistoryRange.LAST_2H,

    // Multi-Metric Data Comparison
    val compareSource: CompareDataSource = CompareDataSource.LOCAL_HISTORY,
    val compareChartMode: CompareChartMode = CompareChartMode.OVERLAY,
    val compareRange: LocalHistoryRange = LocalHistoryRange.LAST_2H,
    val compareSelectedMetrics: List<LocalMetricKey> = listOf(
        LocalMetricKey.INDOOR_TEMP,
        LocalMetricKey.INDOOR_PIPE_TEMP,
        LocalMetricKey.OUTDOOR_EXHAUST_TEMP,
        LocalMetricKey.COMPRESSOR_FREQ,
    ),
    val availableCsvFiles: List<File> = emptyList(),
    val selectedCsvPath: String? = null,
    val csvCompareDataset: CsvLoadedDataset? = null,
    val csvCompareError: String? = null,

    // Windows Efficiency Mode (EcoQoS)
    val isEfficiencyModeActive: Boolean = false,
)

class DesktopAppState(
    private val scope: CoroutineScope,
) {
    private val okHttp = OkHttpClient()
    private val sessionStore = WindowsSessionStore()
    private val localHistoryStore = LocalTelemetryHistoryStore(File(sessionStore.dataDir, "history"))
    private val authRepo = MijiaAuthRepository(baseClient = okHttp)
    private val deviceRepo = MijiaDeviceRepository(
        specCacheDir = sessionStore.specCacheDir,
        baseClient = okHttp,
    )
    private val mockRepo = MockMijiaRepository()

    private val _uiState = MutableStateFlow(DesktopUiState())
    val uiState: StateFlow<DesktopUiState> = _uiState.asStateFlow()

    private var qrPollJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var recordingJob: Job? = null
    private var localHistoryJob: Job? = null
    private var backgroundTrimJob: Job? = null
    private var currentChallenge: QrLoginChallenge? = null
    private val loadedHomeCategoryKeys = mutableSetOf<String>()
    private val lastLocalAppendByDid = mutableMapOf<String, Long>()
    @Volatile
    private var isWindowVisible: Boolean = true

    fun start() {
        scope.launch {
            val loadedSession = sessionStore.loadSession()
            val loadedPrefs = sessionStore.loadPreferences()
            _uiState.update {
                it.copy(
                    initialized = true,
                    session = loadedSession,
                    prefs = loadedPrefs,
                )
            }
            applyEfficiencyModeForCurrentState()
            if (loadedPrefs.mockMode || loadedSession != null) {
                loadDevicesAndRefresh()
                restartAutoRefreshLoop()
                restartLocalHistoryLoop()
            } else {
                refreshQr()
            }
        }
    }

    fun refreshQr() {
        qrPollJob?.cancel()
        qrPollJob = scope.launch {
            _uiState.update {
                it.copy(
                    qrStage = QrLoginStage.LOADING_QR,
                    qrImageBitmap = null,
                    qrBufferedImage = null,
                    qrStatusText = "正在向小米账号申请登录二维码...",
                    qrSaveNotice = null,
                )
            }
            val challenge = runCatching { authRepo.createQrLoginChallenge() }
                .getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            qrStage = QrLoginStage.ERROR,
                            qrStatusText = err.message ?: "获取二维码失败，请检查网络连接",
                        )
                    }
                    return@launch
                }
            currentChallenge = challenge
            val buffered = DesktopQrGenerator.generateQrBufferedImage(challenge.loginUrl)
            val composeBmp = DesktopQrGenerator.toImageBitmap(buffered)
            _uiState.update {
                it.copy(
                    qrStage = QrLoginStage.WAITING_SCAN,
                    qrImageBitmap = composeBmp,
                    qrBufferedImage = buffered,
                    qrStatusText = "请用手机米家 App 直接扫描屏幕二维码（有效期约 ${challenge.timeoutSec / 60} 分钟）",
                )
            }

            when (val res = authRepo.awaitQrLogin(challenge)) {
                is QrLoginPollResult.Success -> {
                    sessionStore.saveSession(res.session)
                    _uiState.update {
                        it.copy(
                            session = res.session,
                            qrImageBitmap = null,
                            qrBufferedImage = null,
                            errorMessage = null,
                        )
                    }
                    loadDevicesAndRefresh()
                    restartAutoRefreshLoop()
                    restartLocalHistoryLoop()
                }
                QrLoginPollResult.Expired -> {
                    _uiState.update {
                        it.copy(
                            qrStage = QrLoginStage.EXPIRED,
                            qrStatusText = "二维码已过期，请点击「刷新二维码」重新生成",
                        )
                    }
                }
                is QrLoginPollResult.Error -> {
                    _uiState.update {
                        it.copy(
                            qrStage = QrLoginStage.ERROR,
                            qrStatusText = res.message,
                        )
                    }
                }
            }
        }
    }

    fun saveQrToDesktop() {
        val img = _uiState.value.qrBufferedImage ?: return
        scope.launch {
            val res = DesktopQrGenerator.saveQrToDesktop(img)
            _uiState.update {
                it.copy(
                    qrSaveNotice = res.fold(
                        onSuccess = { f -> "已保存到 ${f.absolutePath}" },
                        onFailure = { e -> "保存失败: ${e.message}" },
                    )
                )
            }
        }
    }

    fun selectTab(tab: DesktopTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == DesktopTab.HOME_MONITOR) {
            ensureHomeCategoryLoaded()
        } else if (tab == DesktopTab.COMPARE) {
            _uiState.value.selectedDeviceDid?.let { loadLocalHistoryForDevice(it) }
            refreshAvailableCsvFiles(autoLoadFirst = _uiState.value.compareSource == CompareDataSource.CSV_LOG && _uiState.value.csvCompareDataset == null)
        }
    }

    fun selectHome(homeId: String) {
        val newPrefs = _uiState.value.prefs.copy(selectedHomeId = homeId)
        _uiState.update { it.copy(prefs = newPrefs) }
        scope.launch { sessionStore.savePreferences(newPrefs) }

        val visible = filterDevices(_uiState.value.allDevices, homeId, newPrefs.showAllDevices)
        val currentDid = _uiState.value.selectedDeviceDid
        val nextDid = currentDid?.takeIf { did -> visible.any { it.did == did } } ?: visible.firstOrNull()?.did
        _uiState.update {
            it.copy(
                visibleDevices = visible,
                selectedDeviceDid = nextDid,
                snapshot = if (nextDid == currentDid) it.snapshot else null,
                historyBundle = if (nextDid == currentDid) it.historyBundle else null,
            )
        }
        if (nextDid != null && nextDid != currentDid) {
            loadLocalHistoryForDevice(nextDid)
            refreshSelectedSnapshot()
        }
        if (_uiState.value.activeTab == DesktopTab.HOME_MONITOR) {
            ensureHomeCategoryLoaded()
        }
    }

    fun selectDevice(did: String) {
        _uiState.update {
            it.copy(
                selectedDeviceDid = did,
                errorMessage = null,
                historyBundle = null,
                historyError = null,
                localHistorySamples = emptyList(),
            )
        }
        loadLocalHistoryForDevice(did)
        refreshSelectedSnapshot()
    }

    fun loadDevicesAndRefresh() {
        val state = _uiState.value
        scope.launch {
            _uiState.update { it.copy(isLoadingDevices = true, errorMessage = null) }
            loadedHomeCategoryKeys.clear()

            if (state.prefs.mockMode) {
                val (homes, devices) = mockRepo.loadHomesAndDevices()
                applyLoadedDevices(homes, devices)
                return@launch
            }

            val session = state.session ?: run {
                _uiState.update { it.copy(isLoadingDevices = false) }
                return@launch
            }

            try {
                val (homes, devices) = deviceRepo.fetchDevicesWithHomes(session)
                applyLoadedDevices(homes, devices)
            } catch (e: MijiaAuthExpiredException) {
                handleAuthExpired(e.message)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingDevices = false, errorMessage = e.message ?: "拉取设备列表失败")
                }
            }
        }
    }

    private fun applyLoadedDevices(homes: List<MijiaHome>, devices: List<MijiaDevice>) {
        val prefs = _uiState.value.prefs
        val validHomeId = prefs.selectedHomeId.takeIf { id -> id.isNotBlank() && homes.any { it.id == id } }.orEmpty()
        val updatedPrefs = if (validHomeId != prefs.selectedHomeId) prefs.copy(selectedHomeId = validHomeId) else prefs
        val visible = filterDevices(devices, validHomeId, updatedPrefs.showAllDevices)
        val nextDid = _uiState.value.selectedDeviceDid?.takeIf { did -> visible.any { it.did == did } }
            ?: visible.firstOrNull()?.did

        _uiState.update {
            it.copy(
                prefs = updatedPrefs,
                homes = homes,
                allDevices = devices,
                visibleDevices = visible,
                selectedDeviceDid = nextDid,
                isLoadingDevices = false,
            )
        }
        if (nextDid != null) {
            loadLocalHistoryForDevice(nextDid)
            refreshSelectedSnapshot()
        } else {
            _uiState.update { it.copy(snapshot = null, localHistorySamples = emptyList()) }
        }
        refreshPillStatuses(visible)
        if (_uiState.value.activeTab == DesktopTab.HOME_MONITOR) {
            ensureHomeCategoryLoaded()
        }
    }

    private fun loadLocalHistoryForDevice(did: String) {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                localHistoryStore.loadSamples(did)
            }
            _uiState.update { current ->
                if (current.selectedDeviceDid == did) {
                    current.copy(localHistorySamples = loaded)
                } else {
                    current
                }
            }
        }
    }

    private fun refreshPillStatuses(devices: List<MijiaDevice>) {
        if (devices.isEmpty()) return
        val state = _uiState.value
        scope.launch {
            val statusMap: Map<String, DevicePillStatus> = if (state.prefs.mockMode) {
                devices.associate { d ->
                    val status = if (!d.isOnline) {
                        DevicePillStatus.OFFLINE
                    } else {
                        val snap = mockRepo.loadSnapshot(d)
                        deviceRepo.derivePillStatus(snap)
                    }
                    d.did to status
                }
            } else {
                val session = state.session ?: return@launch
                runCatching { deviceRepo.fetchDevicePillStatuses(session, devices) }
                    .getOrDefault(emptyMap())
            }
            if (statusMap.isNotEmpty()) {
                _uiState.update { current ->
                    current.copy(pillStatuses = current.pillStatuses + statusMap)
                }
            }
        }
    }

    private suspend fun maybeRecordLocalHistory(
        deviceDid: String,
        snapshot: AirConditionerSnapshot,
        sampleMs: Long = System.currentTimeMillis(),
    ) {
        if (!_uiState.value.prefs.localHistoryEnabled) return
        val lastMs = lastLocalAppendByDid[deviceDid] ?: 0L
        if (sampleMs - lastMs < 5_000L) return
        lastLocalAppendByDid[deviceDid] = sampleMs
        val diag = HvacDiagnosticsCalculator.analyze(snapshot)
        val newSample = withContext(Dispatchers.IO) {
            localHistoryStore.appendSampleOnly(deviceDid, snapshot, diag, sampleMs)
        }
        if (isWindowVisible) {
            val cutoff = sampleMs - LocalTelemetryHistoryStore.DEFAULT_RETENTION_MS
            _uiState.update { current ->
                if (current.selectedDeviceDid == deviceDid) {
                    val trimmed = current.localHistorySamples.dropWhile { it.tsMs < cutoff }
                    current.copy(localHistorySamples = trimmed + newSample)
                } else {
                    current
                }
            }
        }
    }

    fun refreshSelectedSnapshot() {
        val state = _uiState.value
        val did = state.selectedDeviceDid ?: return
        val device = state.visibleDevices.firstOrNull { it.did == did }
            ?: state.allDevices.firstOrNull { it.did == did }
            ?: return

        scope.launch {
            _uiState.update { it.copy(isRefreshingSnapshot = true, errorMessage = null) }
            try {
                val mapped = fetchSnapshotForDevice(device)
                if (mapped != null) {
                    val pillStatus = deviceRepo.derivePillStatus(mapped)
                    _uiState.update { current ->
                        current.copy(
                            snapshot = mapped,
                            isRefreshingSnapshot = false,
                            pillStatuses = current.pillStatuses + (device.did to pillStatus),
                        )
                    }
                    maybeRecordLocalHistory(device.did, mapped, mapped.updatedAtMs)
                } else {
                    _uiState.update { it.copy(isRefreshingSnapshot = false) }
                }
            } catch (e: MijiaAuthExpiredException) {
                handleAuthExpired(e.message)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRefreshingSnapshot = false, errorMessage = e.message ?: "刷新设备状态失败")
                }
            }
        }
    }

    private suspend fun fetchSnapshotForDevice(
        device: MijiaDevice,
        coreTelemetryOnly: Boolean = false,
    ): AirConditionerSnapshot? {
        val state = _uiState.value
        if (state.prefs.mockMode) {
            return mockRepo.loadSnapshot(device)
        }
        val session = state.session ?: return null
        val spec = deviceRepo.fetchMiotSpec(device.model, device.specType)
        val targets = if (coreTelemetryOnly) {
            deviceRepo.selectCoreAcTelemetryTargets(spec)
        } else {
            spec.services.flatMap { s ->
                s.properties.filter { it.isReadable }.map { s.iid to it.iid }
            }
        }
        val values = deviceRepo.readPropertiesBatched(session, device.did, targets, datasource = 2)
        return AirConditionerMapper.mapSnapshot(device, spec, values)
    }

    private fun mergeCoreSnapshotIntoExisting(
        existing: AirConditionerSnapshot?,
        freshCore: AirConditionerSnapshot,
    ): AirConditionerSnapshot {
        if (existing == null || existing.device.did != freshCore.device.did) return freshCore
        val oldMap = existing.allReadableProperties.associateBy { it.siid to it.piid }
        val mergedProps = freshCore.allReadableProperties.map { newItem ->
            val oldItem = oldMap[newItem.siid to newItem.piid]
            if (newItem.code == -1 && oldItem != null && oldItem.code == 0) {
                oldItem
            } else {
                newItem
            }
        }
        return freshCore.copy(allReadableProperties = mergedProps)
    }

    fun setRecordingInterval(intervalSec: Int) {
        val safeSec = intervalSec.coerceAtLeast(15)
        _uiState.update {
            it.copy(recording = it.recording.copy(intervalSec = safeSec))
        }
    }

    fun setRecordingStageTag(tag: String) {
        _uiState.update {
            it.copy(recording = it.recording.copy(stageTag = tag))
        }
    }

    fun startRecording() {
        val state = _uiState.value
        if (state.recording.isRecording) return
        val did = state.selectedDeviceDid
        val device = did?.let { id ->
            state.visibleDevices.firstOrNull { it.did == id }
                ?: state.allDevices.firstOrNull { it.did == id }
        }
        if (device == null) {
            _uiState.update {
                it.copy(recording = it.recording.copy(statusNotice = "请先选择一台空调设备"))
            }
            return
        }
        if (!state.prefs.mockMode && state.session == null) {
            _uiState.update {
                it.copy(recording = it.recording.copy(statusNotice = "请先登录米家账号后再开始录制"))
            }
            return
        }

        recordingJob?.cancel()
        recordingJob = scope.launch {
            val startMs = System.currentTimeMillis()
            val file: File = try {
                withContext(Dispatchers.IO) {
                    TelemetryCsvRecorder.createSessionFile(device = device, nowMs = startMs)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(recording = it.recording.copy(statusNotice = "创建 CSV 文件失败: ${e.message}"))
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    recording = it.recording.copy(
                        isRecording = true,
                        targetDid = device.did,
                        targetDeviceName = device.name,
                        sampleCount = 0,
                        startedAtMs = startMs,
                        lastSampleAtMs = null,
                        currentFilePath = file.absolutePath,
                        lastSavedFilePath = file.absolutePath,
                        statusNotice = null,
                    ),
                )
            }

            while (isActive) {
                try {
                    val snap = fetchSnapshotForDevice(device, coreTelemetryOnly = true)
                    if (snap != null) {
                        val diagnostics = HvacDiagnosticsCalculator.analyze(snap)
                        val sampleMs = System.currentTimeMillis()
                        val tag = _uiState.value.recording.stageTag.ifBlank { "未标注" }
                        withContext(Dispatchers.IO) {
                            TelemetryCsvRecorder.appendSample(
                                file = file,
                                snapshot = snap,
                                diagnostics = diagnostics,
                                stageTag = tag,
                                sampleAtMs = sampleMs,
                            )
                        }
                        val pillStatus = deviceRepo.derivePillStatus(snap)
                        _uiState.update { current ->
                            current.copy(
                                snapshot = if (current.selectedDeviceDid == device.did) {
                                    mergeCoreSnapshotIntoExisting(current.snapshot, snap)
                                } else {
                                    current.snapshot
                                },
                                pillStatuses = current.pillStatuses + (device.did to pillStatus),
                                recording = current.recording.copy(
                                    sampleCount = current.recording.sampleCount + 1,
                                    lastSampleAtMs = sampleMs,
                                    statusNotice = null,
                                ),
                            )
                        }
                        maybeRecordLocalHistory(device.did, snap, sampleMs)
                    }
                } catch (e: MijiaAuthExpiredException) {
                    stopRecording("登录凭证已过期，已保存已录数据")
                    handleAuthExpired(e.message)
                    return@launch
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            recording = it.recording.copy(
                                statusNotice = "采样遇到网络波动，将在下个周期重试: ${e.message ?: "请求失败"}",
                            ),
                        )
                    }
                }

                val waitMs = _uiState.value.recording.intervalSec.coerceAtLeast(15) * 1000L
                delay(waitMs)
            }
        }
    }

    fun stopRecording(notice: String? = null) {
        recordingJob?.cancel()
        recordingJob = null
        _uiState.update { current ->
            val rec = current.recording
            val finalNotice = notice ?: rec.lastSavedFilePath?.let { "已停止并保存 ${rec.sampleCount} 条数据" }
            current.copy(
                recording = rec.copy(
                    isRecording = false,
                    currentFilePath = null,
                    statusNotice = finalNotice,
                ),
            )
        }
    }

    fun openRecordingFolder() {
        val rec = _uiState.value.recording
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                TelemetryCsvRecorder.openInExplorer(rec.currentFilePath ?: rec.lastSavedFilePath)
            }
            res.onFailure { e ->
                _uiState.update {
                    it.copy(recording = it.recording.copy(statusNotice = "打开目录失败: ${e.message}"))
                }
            }
        }
    }

    fun selectHistoryRange(range: HistoryTimeRange) {
        _uiState.update { it.copy(historyRange = range) }
        loadHistory()
    }

    fun selectHistoryMetric(metric: PropHistoryMetric) {
        _uiState.update { it.copy(selectedHistoryMetric = metric) }
        loadHistory()
    }

    fun loadHistory() {
        val state = _uiState.value
        val did = state.selectedDeviceDid ?: return
        scope.launch {
            _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
            if (state.prefs.mockMode) {
                val bundle = mockRepo.loadAcHistory(did, state.historyRange, state.selectedHistoryMetric)
                _uiState.update { it.copy(historyBundle = bundle, isLoadingHistory = false) }
                return@launch
            }
            val session = state.session ?: run {
                _uiState.update { it.copy(isLoadingHistory = false) }
                return@launch
            }
            try {
                val bundle = deviceRepo.fetchAcHistory(session, did, state.historyRange, state.selectedHistoryMetric)
                _uiState.update { it.copy(historyBundle = bundle, isLoadingHistory = false) }
            } catch (e: MijiaAuthExpiredException) {
                handleAuthExpired(e.message)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingHistory = false, historyError = e.message ?: "加载云端历史失败")
                }
            }
        }
    }

    fun selectHomeCategory(category: HomeMonitorCategory) {
        _uiState.update { it.copy(homeCategory = category, homeMonitorError = null) }
        ensureHomeCategoryLoaded()
    }

    private fun ensureHomeCategoryLoaded() {
        val state = _uiState.value
        val key = "${state.prefs.selectedHomeId}|${state.homeCategory.name}"
        if (!loadedHomeCategoryKeys.contains(key)) {
            refreshHomeMonitorCategory()
        }
    }

    fun refreshHomeMonitorCategory() {
        val state = _uiState.value
        val homeId = state.prefs.selectedHomeId
        val category = state.homeCategory
        val scoped = if (homeId.isBlank()) state.allDevices else state.allDevices.filter { it.homeId == homeId }

        scope.launch {
            _uiState.update { it.copy(isLoadingHomeMonitor = true, homeMonitorError = null) }
            if (state.prefs.mockMode) {
                when (category) {
                    HomeMonitorCategory.ENVIRONMENT -> _uiState.update { it.copy(envCards = mockRepo.loadEnvironmentCards(homeId)) }
                    HomeMonitorCategory.POWER -> _uiState.update { it.copy(plugCards = mockRepo.loadPowerPlugCards(homeId)) }
                    HomeMonitorCategory.DRYER -> _uiState.update { it.copy(dryerCards = mockRepo.loadDryerCards(homeId)) }
                    HomeMonitorCategory.BATTERY -> _uiState.update { it.copy(batteryItems = mockRepo.loadBatteryItems(homeId)) }
                }
                loadedHomeCategoryKeys.add("$homeId|${category.name}")
                _uiState.update { it.copy(isLoadingHomeMonitor = false) }
                return@launch
            }

            val session = state.session ?: run {
                _uiState.update { it.copy(isLoadingHomeMonitor = false) }
                return@launch
            }

            try {
                when (category) {
                    HomeMonitorCategory.ENVIRONMENT -> {
                        val cards = deviceRepo.fetchEnvironmentCards(session, scoped)
                        _uiState.update { it.copy(envCards = cards) }
                    }
                    HomeMonitorCategory.POWER -> {
                        val cards = deviceRepo.fetchPowerPlugCards(session, scoped)
                        _uiState.update { it.copy(plugCards = cards) }
                    }
                    HomeMonitorCategory.DRYER -> {
                        val cards = deviceRepo.fetchDryerCards(session, scoped)
                        _uiState.update { it.copy(dryerCards = cards) }
                    }
                    HomeMonitorCategory.BATTERY -> {
                        val items = deviceRepo.fetchBatteryItems(session, scoped)
                        _uiState.update { it.copy(batteryItems = items) }
                    }
                }
                loadedHomeCategoryKeys.add("$homeId|${category.name}")
                _uiState.update { it.copy(isLoadingHomeMonitor = false) }
            } catch (e: MijiaAuthExpiredException) {
                handleAuthExpired(e.message)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingHomeMonitor = false, homeMonitorError = e.message ?: "读取全屋设备失败")
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        updatePrefs(_uiState.value.prefs.copy(themeMode = mode))
    }

    fun setMinimizeToTrayOnClose(enabled: Boolean) {
        updatePrefs(_uiState.value.prefs.copy(minimizeToTrayOnClose = enabled))
    }

    fun setEfficiencyModePolicy(policy: EfficiencyModePolicy) {
        updatePrefs(_uiState.value.prefs.copy(efficiencyModePolicy = policy))
        applyEfficiencyModeForCurrentState()
    }

    private fun applyEfficiencyModeForCurrentState(sync: Boolean = false) {
        val shouldEnable = when (_uiState.value.prefs.efficiencyModePolicy) {
            EfficiencyModePolicy.OFF -> false
            EfficiencyModePolicy.BACKGROUND_ONLY -> !isWindowVisible
            EfficiencyModePolicy.ALWAYS -> true
        }
        if (sync) {
            val result = WindowsProcessOptimizer.setEfficiencyMode(shouldEnable)
            _uiState.update { it.copy(isEfficiencyModeActive = result.active) }
        } else {
            scope.launch(Dispatchers.IO) {
                val result = WindowsProcessOptimizer.setEfficiencyMode(shouldEnable)
                _uiState.update { it.copy(isEfficiencyModeActive = result.active) }
            }
        }
    }

    fun setWindowVisible(visible: Boolean) {
        backgroundTrimJob?.cancel()
        backgroundTrimJob = null
        val wasHidden = !isWindowVisible
        isWindowVisible = visible

        if (visible) {
            // Bump priority back immediately before rebuilding UI
            applyEfficiencyModeForCurrentState(sync = true)
            if (wasHidden) {
                val state = _uiState.value
                state.selectedDeviceDid?.let { loadLocalHistoryForDevice(it) }
                if (state.activeTab == DesktopTab.COMPARE &&
                    state.compareSource == CompareDataSource.CSV_LOG &&
                    state.selectedCsvPath != null &&
                    state.csvCompareDataset == null
                ) {
                    selectCompareCsv(state.selectedCsvPath)
                }
                if (state.prefs.autoRefreshEnabled && (state.prefs.mockMode || state.session != null) && !state.isRefreshingSnapshot) {
                    refreshSelectedSnapshot()
                }
            }
        } else {
            applyEfficiencyModeForCurrentState(sync = false)
            _uiState.update { current ->
                val clearQr = current.prefs.mockMode || current.session != null
                current.copy(
                    localHistorySamples = emptyList(),
                    csvCompareDataset = null,
                    qrImageBitmap = if (clearQr) null else current.qrImageBitmap,
                    qrBufferedImage = if (clearQr) null else current.qrBufferedImage,
                )
            }
            backgroundTrimJob = scope.launch(Dispatchers.IO) {
                delay(700L)
                if (!isWindowVisible) {
                    WindowsProcessOptimizer.trimWorkingSet(triggerGc = true)
                }
            }
        }
    }

    fun setAutoRefresh(enabled: Boolean, intervalSec: Int) {
        updatePrefs(
            _uiState.value.prefs.copy(
                autoRefreshEnabled = enabled,
                autoRefreshIntervalSec = intervalSec.coerceAtLeast(15),
            )
        )
        restartAutoRefreshLoop()
    }

    fun setShowAllDevices(showAll: Boolean) {
        val newPrefs = _uiState.value.prefs.copy(showAllDevices = showAll)
        updatePrefs(newPrefs)
        val visible = filterDevices(_uiState.value.allDevices, newPrefs.selectedHomeId, showAll)
        val currentDid = _uiState.value.selectedDeviceDid
        val nextDid = currentDid?.takeIf { did -> visible.any { it.did == did } } ?: visible.firstOrNull()?.did
        _uiState.update { it.copy(visibleDevices = visible, selectedDeviceDid = nextDid) }
        refreshPillStatuses(visible)
        if (nextDid != null && nextDid != currentDid) {
            loadLocalHistoryForDevice(nextDid)
            refreshSelectedSnapshot()
        }
    }

    fun setLocalHistoryEnabled(enabled: Boolean, intervalSec: Int = _uiState.value.prefs.localHistoryIntervalSec) {
        updatePrefs(
            _uiState.value.prefs.copy(
                localHistoryEnabled = enabled,
                localHistoryIntervalSec = intervalSec.coerceAtLeast(15),
            )
        )
        restartLocalHistoryLoop()
    }

    fun openMetricHistory(metric: LocalMetricKey) {
        _uiState.update { it.copy(inspectedMetric = metric) }
        _uiState.value.selectedDeviceDid?.let { loadLocalHistoryForDevice(it) }
    }

    fun closeMetricHistory() {
        _uiState.update { it.copy(inspectedMetric = null) }
    }

    fun selectInspectedRange(range: LocalHistoryRange) {
        _uiState.update { it.copy(inspectedRange = range) }
    }

    fun clearSelectedLocalHistory() {
        val did = _uiState.value.selectedDeviceDid ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                localHistoryStore.clearDeviceHistory(did)
            }
            lastLocalAppendByDid.remove(did)
            _uiState.update { current ->
                if (current.selectedDeviceDid == did) {
                    current.copy(localHistorySamples = emptyList())
                } else {
                    current
                }
            }
        }
    }

    fun setCompareSource(source: CompareDataSource) {
        _uiState.update { it.copy(compareSource = source) }
        if (source == CompareDataSource.CSV_LOG) {
            refreshAvailableCsvFiles(autoLoadFirst = _uiState.value.csvCompareDataset == null)
        } else {
            _uiState.value.selectedDeviceDid?.let { loadLocalHistoryForDevice(it) }
        }
    }

    fun setCompareChartMode(mode: CompareChartMode) {
        _uiState.update { it.copy(compareChartMode = mode) }
    }

    fun setCompareRange(range: LocalHistoryRange) {
        _uiState.update { it.copy(compareRange = range) }
    }

    fun toggleCompareMetric(metric: LocalMetricKey) {
        _uiState.update { current ->
            val list = current.compareSelectedMetrics.toMutableList()
            if (list.contains(metric)) {
                list.remove(metric)
            } else if (list.size < 8) {
                list.add(metric)
            }
            current.copy(compareSelectedMetrics = list)
        }
    }

    fun setCompareMetricsPreset(metrics: List<LocalMetricKey>) {
        _uiState.update { it.copy(compareSelectedMetrics = metrics.distinct().take(8)) }
    }

    fun refreshAvailableCsvFiles(autoLoadFirst: Boolean = false) {
        scope.launch {
            val files = withContext(Dispatchers.IO) {
                TelemetryCsvRecorder.listRecentCsvFiles()
            }
            _uiState.update { it.copy(availableCsvFiles = files) }
            val currentPath = _uiState.value.selectedCsvPath
            val targetPath = currentPath?.takeIf { p -> files.any { it.absolutePath == p } }
                ?: if (autoLoadFirst) files.firstOrNull()?.absolutePath else null
            if (targetPath != null && (targetPath != _uiState.value.csvCompareDataset?.file?.absolutePath || autoLoadFirst)) {
                selectCompareCsv(targetPath)
            }
        }
    }

    fun selectCompareCsv(path: String) {
        scope.launch {
            _uiState.update { it.copy(selectedCsvPath = path, csvCompareError = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching { TelemetryCsvRecorder.loadSamplesFromCsv(File(path)) }
            }
            res.fold(
                onSuccess = { dataset ->
                    _uiState.update { it.copy(csvCompareDataset = dataset, csvCompareError = null) }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(csvCompareDataset = null, csvCompareError = e.message ?: "读取 CSV 失败") }
                },
            )
        }
    }

    private fun restartLocalHistoryLoop() {
        localHistoryJob?.cancel()
        val prefs = _uiState.value.prefs
        if (!prefs.localHistoryEnabled || (!prefs.mockMode && _uiState.value.session == null)) return
        val intervalMs = prefs.localHistoryIntervalSec.coerceAtLeast(15) * 1000L
        localHistoryJob = scope.launch {
            while (isActive) {
                val state = _uiState.value
                val did = state.selectedDeviceDid
                val recordingSameDevice = state.recording.isRecording && state.recording.targetDid == did
                if (did != null && !recordingSameDevice) {
                    val device = state.visibleDevices.firstOrNull { it.did == did }
                        ?: state.allDevices.firstOrNull { it.did == did }
                    if (device != null) {
                        try {
                            val snap = fetchSnapshotForDevice(device, coreTelemetryOnly = true)
                            if (snap != null) {
                                val sampleMs = System.currentTimeMillis()
                                val pillStatus = deviceRepo.derivePillStatus(snap)
                                _uiState.update { current ->
                                    current.copy(
                                        snapshot = if (current.selectedDeviceDid == device.did) {
                                            mergeCoreSnapshotIntoExisting(current.snapshot, snap)
                                        } else {
                                            current.snapshot
                                        },
                                        pillStatuses = current.pillStatuses + (device.did to pillStatus),
                                    )
                                }
                                maybeRecordLocalHistory(device.did, snap, sampleMs)
                            }
                        } catch (e: MijiaAuthExpiredException) {
                            handleAuthExpired(e.message)
                            return@launch
                        } catch (_: Exception) {
                            // Transient network error: skip this tick and retry next interval
                        }
                    }
                }
                delay(intervalMs)
            }
        }
    }

    fun setMockMode(enabled: Boolean) {
        qrPollJob?.cancel()
        updatePrefs(_uiState.value.prefs.copy(mockMode = enabled))
        if (enabled || _uiState.value.session != null) {
            loadDevicesAndRefresh()
            restartAutoRefreshLoop()
            restartLocalHistoryLoop()
        } else {
            localHistoryJob?.cancel()
            _uiState.update {
                it.copy(
                    homes = emptyList(),
                    allDevices = emptyList(),
                    visibleDevices = emptyList(),
                    selectedDeviceDid = null,
                    snapshot = null,
                    historyBundle = null,
                    pillStatuses = emptyMap(),
                    localHistorySamples = emptyList(),
                    inspectedMetric = null,
                )
            }
            refreshQr()
        }
    }

    fun logout() {
        autoRefreshJob?.cancel()
        qrPollJob?.cancel()
        recordingJob?.cancel()
        recordingJob = null
        localHistoryJob?.cancel()
        localHistoryJob = null
        loadedHomeCategoryKeys.clear()
        scope.launch {
            sessionStore.clearSession()
            val nextPrefs = _uiState.value.prefs.copy(mockMode = false)
            sessionStore.savePreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    session = null,
                    prefs = nextPrefs,
                    homes = emptyList(),
                    allDevices = emptyList(),
                    visibleDevices = emptyList(),
                    selectedDeviceDid = null,
                    snapshot = null,
                    historyBundle = null,
                    errorMessage = null,
                    recording = it.recording.copy(isRecording = false, currentFilePath = null),
                    pillStatuses = emptyMap(),
                    localHistorySamples = emptyList(),
                    inspectedMetric = null,
                )
            }
            refreshQr()
        }
    }

    private fun updatePrefs(newPrefs: DesktopPreferences) {
        _uiState.update { it.copy(prefs = newPrefs) }
        scope.launch { sessionStore.savePreferences(newPrefs) }
    }

    private fun restartAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        val prefs = _uiState.value.prefs
        if (!prefs.autoRefreshEnabled || (!prefs.mockMode && _uiState.value.session == null)) return
        val intervalMs = prefs.autoRefreshIntervalSec.coerceAtLeast(15) * 1000L
        autoRefreshJob = scope.launch {
            while (isActive) {
                delay(intervalMs)
                val state = _uiState.value
                val recordingSameDevice = state.recording.isRecording && state.recording.targetDid == state.selectedDeviceDid
                if (isWindowVisible && !recordingSameDevice && (state.activeTab == DesktopTab.DASHBOARD || state.activeTab == DesktopTab.INSPECTOR)) {
                    refreshSelectedSnapshot()
                }
            }
        }
    }

    private suspend fun handleAuthExpired(msg: String?) {
        autoRefreshJob?.cancel()
        recordingJob?.cancel()
        recordingJob = null
        localHistoryJob?.cancel()
        localHistoryJob = null
        sessionStore.clearSession()
        _uiState.update {
            it.copy(
                session = null,
                isLoadingDevices = false,
                isRefreshingSnapshot = false,
                isLoadingHistory = false,
                isLoadingHomeMonitor = false,
                errorMessage = msg,
                recording = it.recording.copy(isRecording = false, currentFilePath = null),
                inspectedMetric = null,
            )
        }
        refreshQr()
    }

    private fun filterDevices(
        devices: List<MijiaDevice>,
        homeId: String,
        showAll: Boolean,
    ): List<MijiaDevice> {
        val base = if (showAll) devices else deviceRepo.filterAirConditioners(devices)
        return if (homeId.isBlank()) base else base.filter { it.homeId == homeId }
    }

    fun dispose() {
        qrPollJob?.cancel()
        autoRefreshJob?.cancel()
        recordingJob?.cancel()
        localHistoryJob?.cancel()
        backgroundTrimJob?.cancel()
        runCatching { WindowsProcessOptimizer.setEfficiencyMode(false) }
    }
}
