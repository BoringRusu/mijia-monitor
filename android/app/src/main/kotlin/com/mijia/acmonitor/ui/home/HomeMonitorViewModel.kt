package com.mijia.acmonitor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mijia.acmonitor.data.crypto.SecureSessionStore
import com.mijia.acmonitor.data.mijia.BatteryDeviceItem
import com.mijia.acmonitor.data.mijia.DryerCardData
import com.mijia.acmonitor.data.mijia.EnvironmentDeviceCardData
import com.mijia.acmonitor.data.mijia.HomeMonitorCategory
import com.mijia.acmonitor.data.mijia.MijiaAuthExpiredException
import com.mijia.acmonitor.data.mijia.MijiaDevice
import com.mijia.acmonitor.data.mijia.MijiaDeviceRepository
import com.mijia.acmonitor.data.mijia.MijiaHome
import com.mijia.acmonitor.data.mijia.MijiaSession
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import com.mijia.acmonitor.data.mijia.PowerPlugCardData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeMonitorUiState(
    val selectedCategory: HomeMonitorCategory = HomeMonitorCategory.ENVIRONMENT,
    val envCards: List<EnvironmentDeviceCardData> = emptyList(),
    val plugCards: List<PowerPlugCardData> = emptyList(),
    val dryerCards: List<DryerCardData> = emptyList(),
    val batteryItems: List<BatteryDeviceItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val authExpired: Boolean = false,
    val lastUpdatedMs: Long? = null,
)

class HomeMonitorViewModel(
    private val deviceRepository: MijiaDeviceRepository,
    private val mockRepository: MockMijiaRepository,
    private val sessionStore: SecureSessionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeMonitorUiState())
    val uiState: StateFlow<HomeMonitorUiState> = _uiState.asStateFlow()

    private val loadedKeys = mutableSetOf<String>()
    private var lastContextSignature: String = ""

    fun syncContext(
        session: MijiaSession?,
        mockMode: Boolean,
        homes: List<MijiaHome>,
        allDevices: List<MijiaDevice>,
        selectedHomeId: String,
    ) {
        val signature = "${session?.serviceToken}|$mockMode|$selectedHomeId|${allDevices.size}"
        if (signature != lastContextSignature) {
            lastContextSignature = signature
            loadedKeys.clear()
        }
        val key = "$selectedHomeId|${_uiState.value.selectedCategory.name}"
        if (!loadedKeys.contains(key) && (mockMode || (session != null && allDevices.isNotEmpty()))) {
            refreshCurrentCategory(session, mockMode, allDevices, selectedHomeId)
        }
    }

    fun selectCategory(
        category: HomeMonitorCategory,
        session: MijiaSession?,
        mockMode: Boolean,
        allDevices: List<MijiaDevice>,
        selectedHomeId: String,
    ) {
        _uiState.update { it.copy(selectedCategory = category, errorMessage = null) }
        val key = "$selectedHomeId|${category.name}"
        if (!loadedKeys.contains(key)) {
            refreshCurrentCategory(session, mockMode, allDevices, selectedHomeId)
        }
    }

    fun refreshCurrentCategory(
        session: MijiaSession?,
        mockMode: Boolean,
        allDevices: List<MijiaDevice>,
        selectedHomeId: String,
    ) {
        val category = _uiState.value.selectedCategory
        val scopedDevices = if (selectedHomeId.isBlank()) {
            allDevices
        } else {
            allDevices.filter { it.homeId == selectedHomeId }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            if (mockMode) {
                when (category) {
                    HomeMonitorCategory.ENVIRONMENT -> _uiState.update {
                        it.copy(envCards = mockRepository.loadEnvironmentCards(selectedHomeId))
                    }
                    HomeMonitorCategory.POWER -> _uiState.update {
                        it.copy(plugCards = mockRepository.loadPowerPlugCards(selectedHomeId))
                    }
                    HomeMonitorCategory.DRYER -> _uiState.update {
                        it.copy(dryerCards = mockRepository.loadDryerCards(selectedHomeId))
                    }
                    HomeMonitorCategory.BATTERY -> _uiState.update {
                        it.copy(batteryItems = mockRepository.loadBatteryItems(selectedHomeId))
                    }
                }
                loadedKeys.add("$selectedHomeId|${category.name}")
                _uiState.update { it.copy(isLoading = false, lastUpdatedMs = System.currentTimeMillis()) }
                return@launch
            }

            if (session == null) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }

            try {
                when (category) {
                    HomeMonitorCategory.ENVIRONMENT -> {
                        val cards = deviceRepository.fetchEnvironmentCards(session, scopedDevices)
                        _uiState.update { it.copy(envCards = cards) }
                    }
                    HomeMonitorCategory.POWER -> {
                        val cards = deviceRepository.fetchPowerPlugCards(session, scopedDevices)
                        _uiState.update { it.copy(plugCards = cards) }
                    }
                    HomeMonitorCategory.DRYER -> {
                        val cards = deviceRepository.fetchDryerCards(session, scopedDevices)
                        _uiState.update { it.copy(dryerCards = cards) }
                    }
                    HomeMonitorCategory.BATTERY -> {
                        val items = deviceRepository.fetchBatteryItems(session, scopedDevices)
                        _uiState.update { it.copy(batteryItems = items) }
                    }
                }
                loadedKeys.add("$selectedHomeId|${category.name}")
                _uiState.update { it.copy(isLoading = false, lastUpdatedMs = System.currentTimeMillis()) }
            } catch (e: MijiaAuthExpiredException) {
                sessionStore.clearSession()
                _uiState.update {
                    it.copy(isLoading = false, authExpired = true, errorMessage = e.message)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "读取全屋设备失败")
                }
            }
        }
    }

    fun reset() {
        loadedKeys.clear()
        lastContextSignature = ""
        _uiState.value = HomeMonitorUiState()
    }

    class Factory(
        private val deviceRepository: MijiaDeviceRepository,
        private val mockRepository: MockMijiaRepository,
        private val sessionStore: SecureSessionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeMonitorViewModel(deviceRepository, mockRepository, sessionStore) as T
        }
    }
}
