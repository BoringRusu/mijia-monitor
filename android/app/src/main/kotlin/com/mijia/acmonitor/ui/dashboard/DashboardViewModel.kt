package com.mijia.acmonitor.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mijia.acmonitor.data.crypto.AppPreferences
import com.mijia.acmonitor.data.crypto.SecureSessionStore
import com.mijia.acmonitor.data.crypto.ThemeMode
import com.mijia.acmonitor.data.mijia.AcHistoryBundle
import com.mijia.acmonitor.data.mijia.AirConditionerMapper
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HistoryTimeRange
import com.mijia.acmonitor.data.mijia.MijiaAuthExpiredException
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaDeviceRepository
import com.mijia.acmonitor.data.mijia.MijiaHome
import com.mijia.acmonitor.data.mijia.MijiaSession
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import com.mijia.acmonitor.data.mijia.PropHistoryMetric
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardUiState(
    val homes: List<MijiaHome> = emptyList(),
    val allDevices: List<MijiaDevice> = emptyList(),
    val visibleDevices: List<MijiaDevice> = emptyList(),
    val selectedHomeId: String = "",
    val selectedDeviceDid: String? = null,
    val snapshot: AirConditionerSnapshot? = null,
    val isLoadingDevices: Boolean = false,
    val isRefreshingSnapshot: Boolean = false,
    val errorMessage: String? = null,
    val authExpired: Boolean = false,
    val historyRange: HistoryTimeRange = HistoryTimeRange.LAST_7D,
    val selectedHistoryMetric: PropHistoryMetric = PropHistoryMetric.COMPRESSOR_FREQ,
    val historyBundle: AcHistoryBundle? = null,
    val isLoadingHistory: Boolean = false,
    val historyError: String? = null,
)

class DashboardViewModel(
    private val deviceRepository: MijiaDeviceRepository,
    private val mockRepository: MockMijiaRepository,
    private val sessionStore: SecureSessionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var activeSession: MijiaSession? = null
    private var currentPrefs: AppPreferences = AppPreferences()
    private var loadedForKey: String? = null

    fun syncContext(session: MijiaSession?, prefs: AppPreferences) {
        val sessionChanged = activeSession?.serviceToken != session?.serviceToken ||
            activeSession?.userId != session?.userId
        val mockChanged = currentPrefs.mockMode != prefs.mockMode
        val showAllChanged = currentPrefs.showAllDevices != prefs.showAllDevices
        val homeChanged = currentPrefs.selectedHomeId != prefs.selectedHomeId

        activeSession = session
        currentPrefs = prefs

        if (homeChanged || showAllChanged) {
            recomputeVisibleDevices(prefs.selectedHomeId, prefs.showAllDevices)
        }

        val targetKey = if (prefs.mockMode) "MOCK" else session?.serviceToken
        if (targetKey != null && (sessionChanged || mockChanged || loadedForKey != targetKey)) {
            loadedForKey = targetKey
            loadDevicesAndRefresh()
        } else if (homeChanged || showAllChanged) {
            val currentSelected = _uiState.value.selectedDeviceDid
            val visible = _uiState.value.visibleDevices
            if (visible.isNotEmpty() && visible.none { it.did == currentSelected }) {
                selectDevice(visible.first().did)
            }
        }
    }

    fun loadDevicesAndRefresh() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoadingDevices = true, errorMessage = null, authExpired = false)
            }
            if (currentPrefs.mockMode) {
                val (homes, devices) = mockRepository.loadHomesAndDevices()
                applyLoadedDevices(homes, devices)
                return@launch
            }

            val session = activeSession ?: run {
                _uiState.update { it.copy(isLoadingDevices = false) }
                return@launch
            }

            try {
                val (homes, devices) = deviceRepository.fetchDevicesWithHomes(session)
                applyLoadedDevices(homes, devices)
            } catch (e: MijiaAuthExpiredException) {
                sessionStore.clearSession()
                _uiState.update {
                    it.copy(
                        isLoadingDevices = false,
                        authExpired = true,
                        errorMessage = e.message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingDevices = false,
                        errorMessage = e.message ?: "拉取设备列表失败",
                    )
                }
            }
        }
    }

    private fun applyLoadedDevices(homes: List<MijiaHome>, devices: List<MijiaDevice>) {
        val selectedHomeId = if (
            currentPrefs.selectedHomeId.isNotBlank() &&
            homes.any { it.id == currentPrefs.selectedHomeId }
        ) {
            currentPrefs.selectedHomeId
        } else {
            ""
        }
        val visible = filterDevices(devices, selectedHomeId, currentPrefs.showAllDevices)
        val nextDid = _uiState.value.selectedDeviceDid?.takeIf { did -> visible.any { it.did == did } }
            ?: visible.firstOrNull()?.did

        _uiState.update {
            it.copy(
                homes = homes,
                allDevices = devices,
                visibleDevices = visible,
                selectedHomeId = selectedHomeId,
                selectedDeviceDid = nextDid,
                isLoadingDevices = false,
            )
        }
        if (nextDid != null) {
            refreshSelectedSnapshot()
        } else {
            _uiState.update { it.copy(snapshot = null) }
        }
    }

    fun selectHome(homeId: String) {
        viewModelScope.launch {
            sessionStore.setSelectedHomeId(homeId)
        }
        recomputeVisibleDevices(homeId, currentPrefs.showAllDevices)
        val visible = _uiState.value.visibleDevices
        val currentDid = _uiState.value.selectedDeviceDid
        if (visible.isEmpty()) {
            _uiState.update { it.copy(selectedDeviceDid = null, snapshot = null) }
        } else if (visible.none { it.did == currentDid }) {
            selectDevice(visible.first().did)
        }
    }

    fun selectDevice(did: String) {
        _uiState.update {
            it.copy(
                selectedDeviceDid = did,
                errorMessage = null,
                historyBundle = null,
                historyError = null,
            )
        }
        refreshSelectedSnapshot()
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
        val targetDid = _uiState.value.selectedDeviceDid ?: return
        val range = _uiState.value.historyRange
        val metric = _uiState.value.selectedHistoryMetric

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
            if (currentPrefs.mockMode) {
                val bundle = mockRepository.loadAcHistory(targetDid, range, metric)
                _uiState.update { it.copy(historyBundle = bundle, isLoadingHistory = false) }
                return@launch
            }

            val session = activeSession ?: run {
                _uiState.update { it.copy(isLoadingHistory = false) }
                return@launch
            }

            try {
                val bundle = deviceRepository.fetchAcHistory(session, targetDid, range, metric)
                _uiState.update { it.copy(historyBundle = bundle, isLoadingHistory = false) }
            } catch (e: MijiaAuthExpiredException) {
                sessionStore.clearSession()
                _uiState.update {
                    it.copy(
                        isLoadingHistory = false,
                        authExpired = true,
                        historyError = e.message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingHistory = false,
                        historyError = e.message ?: "加载云端历史失败",
                    )
                }
            }
        }
    }

    fun refreshSelectedSnapshot() {
        val targetDid = _uiState.value.selectedDeviceDid ?: return
        val device = _uiState.value.visibleDevices.firstOrNull { it.did == targetDid }
            ?: _uiState.value.allDevices.firstOrNull { it.did == targetDid }
            ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingSnapshot = true, errorMessage = null) }
            if (currentPrefs.mockMode) {
                val mockSnap = mockRepository.loadSnapshot(device)
                _uiState.update {
                    it.copy(
                        snapshot = mockSnap,
                        isRefreshingSnapshot = false,
                    )
                }
                return@launch
            }

            val session = activeSession ?: run {
                _uiState.update { it.copy(isRefreshingSnapshot = false) }
                return@launch
            }

            try {
                val spec = deviceRepository.fetchMiotSpec(device.model, device.specType)
                val targets = spec.services.flatMap { service ->
                    service.properties.filter { it.isReadable }.map { prop -> service.iid to prop.iid }
                }
                val values = deviceRepository.readPropertiesBatched(session, device.did, targets)
                val mapped = AirConditionerMapper.mapSnapshot(device, spec, values)
                _uiState.update {
                    it.copy(
                        snapshot = mapped,
                        isRefreshingSnapshot = false,
                    )
                }
            } catch (e: MijiaAuthExpiredException) {
                sessionStore.clearSession()
                _uiState.update {
                    it.copy(
                        isRefreshingSnapshot = false,
                        authExpired = true,
                        errorMessage = e.message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshingSnapshot = false,
                        errorMessage = e.message ?: "刷新设备状态失败",
                    )
                }
            }
        }
    }

    private fun recomputeVisibleDevices(homeId: String, showAllDevices: Boolean) {
        val visible = filterDevices(_uiState.value.allDevices, homeId, showAllDevices)
        _uiState.update {
            it.copy(
                selectedHomeId = homeId,
                visibleDevices = visible,
            )
        }
    }

    private fun filterDevices(
        devices: List<MijiaDevice>,
        homeId: String,
        showAllDevices: Boolean,
    ): List<MijiaDevice> {
        val base = if (showAllDevices) devices else deviceRepository.filterAirConditioners(devices)
        return if (homeId.isBlank()) base else base.filter { it.homeId == homeId }
    }

    fun setAutoRefresh(enabled: Boolean, intervalSec: Int) {
        viewModelScope.launch {
            sessionStore.setAutoRefresh(enabled, intervalSec)
        }
    }

    fun setShowAllDevices(showAll: Boolean) {
        viewModelScope.launch {
            sessionStore.setShowAllDevices(showAll)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            sessionStore.setThemeMode(mode)
        }
    }

    fun setMockMode(enabled: Boolean) {
        viewModelScope.launch {
            sessionStore.setMockMode(enabled)
        }
    }

    fun resetStateOnLogout() {
        loadedForKey = null
        activeSession = null
        _uiState.value = DashboardUiState()
    }

    class Factory(
        private val deviceRepository: MijiaDeviceRepository,
        private val mockRepository: MockMijiaRepository,
        private val sessionStore: SecureSessionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(deviceRepository, mockRepository, sessionStore) as T
        }
    }
}
