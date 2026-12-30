package com.shieldnet.firewall.ui.viewmodel

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shieldnet.firewall.R
import com.shieldnet.firewall.data.local.entity.ScheduleEntity
import com.shieldnet.firewall.data.local.entity.ScheduleWithApps
import com.shieldnet.firewall.data.model.InstalledAppInfo
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.data.repository.FirewallRepository
import com.shieldnet.firewall.data.repository.InstalledAppsRepository
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import com.shieldnet.firewall.scheduler.ScheduleAlarmScheduler
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime

data class ScheduleUiItem(
    val id: Long,
    val name: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val formattedTimeRange: String,
    val daysOfWeekMask: Int,
    val isOvernight: Boolean,
    val isAllDay: Boolean,
    val isEnabled: Boolean,
    val isActiveNow: Boolean,
    val selectedPackages: List<String>
)

data class SchedulesScreenUiState(
    val isLoading: Boolean = true,
    val schedules: List<ScheduleUiItem> = emptyList(),
    val isMasterFirewallEnabled: Boolean = true,
    val nextTransitionEpochMillis: Long? = null
)

enum class SchedulePreset(
    @param:StringRes val titleResId: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysMask: Int
) {
    STUDY_HOURS(
        titleResId = R.string.preset_study,
        startHour = 18,
        startMinute = 0,
        endHour = 21,
        endMinute = 0,
        daysMask = ScheduleTimeEvaluator.MASK_SUN_TO_THU
    ),
    BEDTIME(
        titleResId = R.string.preset_bed,
        startHour = 22,
        startMinute = 30,
        endHour = 6,
        endMinute = 30,
        daysMask = ScheduleTimeEvaluator.MASK_EVERYDAY
    ),
    SCHOOL_TIME(
        titleResId = R.string.preset_school,
        startHour = 8,
        startMinute = 0,
        endHour = 15,
        endMinute = 0,
        daysMask = ScheduleTimeEvaluator.MASK_WEEKDAYS
    )
}

data class ScheduleEditorState(
    val isVisible: Boolean = false,
    val isAppPickerOpen: Boolean = false,
    val editingScheduleId: Long = 0L,
    val name: String = "",
    val startHour: Int = 18,
    val startMinute: Int = 0,
    val endHour: Int = 21,
    val endMinute: Int = 0,
    val daysOfWeekMask: Int = ScheduleTimeEvaluator.MASK_EVERYDAY,
    val isEnabled: Boolean = true,
    val selectedPackages: Set<String> = emptySet(),
    val appSearchQuery: String = "",
    val showSystemApps: Boolean = false,
    @param:StringRes val validationErrorRes: Int? = null
) {
    /** Equal start and end times mean the rule covers the whole day. */
    val isAllDay: Boolean
        get() = startHour == endHour && startMinute == endMinute

    val isOvernight: Boolean
        get() = ScheduleTimeEvaluator.isOvernight(startHour, startMinute, endHour, endMinute)
}

class SchedulesViewModel(
    private val firewallRepository: FirewallRepository,
    private val installedAppsRepository: InstalledAppsRepository,
    preferencesRepository: ParentalPreferencesRepository,
    scheduleAlarmScheduler: ScheduleAlarmScheduler
) : ViewModel() {

    val installedApps: StateFlow<List<InstalledAppInfo>> = installedAppsRepository.installedApps

    val isLoadingApps: StateFlow<Boolean> = installedAppsRepository.isLoading

    /** Compose state, so the editor's text fields see each keystroke at once. */
    var editorState by mutableStateOf(ScheduleEditorState())
        private set

    private inline fun updateEditor(change: (ScheduleEditorState) -> ScheduleEditorState) {
        editorState = change(editorState)
    }

    private val clockTickFlow: Flow<Long> = flow {
        while (currentCoroutineContext().isActive) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

    val uiState: StateFlow<SchedulesScreenUiState> = combine(
        firewallRepository.schedulesWithAppsFlow,
        preferencesRepository.isMasterFirewallEnabled,
        scheduleAlarmScheduler.nextTransitionEpochMillis,
        clockTickFlow
    ) { schedulesWithApps, masterEnabled, nextTransitionMillis, _ ->
        buildSchedulesState(schedulesWithApps, masterEnabled, nextTransitionMillis)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SchedulesScreenUiState()
    )

    private fun buildSchedulesState(
        schedulesWithApps: List<ScheduleWithApps>,
        isMasterEnabled: Boolean,
        nextTransitionMillis: Long?
    ): SchedulesScreenUiState {
        val now = LocalDateTime.now()
        val mapped = schedulesWithApps.map { item ->
            val entity = item.schedule
            val activeRightNow = isMasterEnabled &&
                ScheduleTimeEvaluator.isScheduleActiveAt(entity, now)
            ScheduleUiItem(
                id = entity.id,
                name = entity.name,
                startHour = entity.startHour,
                startMinute = entity.startMinute,
                endHour = entity.endHour,
                endMinute = entity.endMinute,
                formattedTimeRange = ScheduleTimeEvaluator.formatTimeRange(entity),
                daysOfWeekMask = entity.daysOfWeek,
                isOvernight = ScheduleTimeEvaluator.isOvernight(
                    entity.startHour,
                    entity.startMinute,
                    entity.endHour,
                    entity.endMinute
                ),
                isAllDay = entity.startHour == entity.endHour &&
                    entity.startMinute == entity.endMinute,
                isEnabled = entity.isEnabled,
                isActiveNow = activeRightNow,
                selectedPackages = item.packageNames.sorted()
            )
        }

        return SchedulesScreenUiState(
            isLoading = false,
            schedules = mapped,
            isMasterFirewallEnabled = isMasterEnabled,
            nextTransitionEpochMillis = nextTransitionMillis
        )
    }

    fun openCreateSchedule() {
        editorState = ScheduleEditorState(
            isVisible = true,
            editingScheduleId = 0L,
            name = "",
            startHour = 18,
            startMinute = 0,
            endHour = 21,
            endMinute = 0,
            daysOfWeekMask = ScheduleTimeEvaluator.MASK_EVERYDAY,
            isEnabled = true,
            selectedPackages = emptySet()
        )
    }

    fun openEditSchedule(item: ScheduleUiItem) {
        editorState = ScheduleEditorState(
            isVisible = true,
            editingScheduleId = item.id,
            name = item.name,
            startHour = item.startHour,
            startMinute = item.startMinute,
            endHour = item.endHour,
            endMinute = item.endMinute,
            daysOfWeekMask = item.daysOfWeekMask,
            isEnabled = item.isEnabled,
            selectedPackages = item.selectedPackages.toSet()
        )
    }

    fun setAppPickerOpen(isOpen: Boolean) {
        updateEditor { it.copy(isAppPickerOpen = isOpen, appSearchQuery = "") }
    }

    fun dismissEditor() {
        updateEditor { it.copy(isVisible = false, isAppPickerOpen = false, validationErrorRes = null) }
    }

    fun applyPreset(preset: SchedulePreset, localizedDefaultName: String) {
        updateEditor { current ->
            current.copy(
                name = localizedDefaultName,
                startHour = preset.startHour,
                startMinute = preset.startMinute,
                endHour = preset.endHour,
                endMinute = preset.endMinute,
                daysOfWeekMask = preset.daysMask,
                validationErrorRes = null
            )
        }
    }

    fun updateEditorName(name: String) {
        updateEditor { it.copy(name = name, validationErrorRes = null) }
    }

    fun updateStartTime(hour: Int, minute: Int) {
        updateEditor {
            it.copy(
                startHour = hour.coerceIn(0, 23),
                startMinute = minute.coerceIn(0, 59),
                validationErrorRes = null
            )
        }
    }

    fun updateEndTime(hour: Int, minute: Int) {
        updateEditor {
            it.copy(
                endHour = hour.coerceIn(0, 23),
                endMinute = minute.coerceIn(0, 59),
                validationErrorRes = null
            )
        }
    }

    fun toggleEditorDay(dayOfWeek: DayOfWeek) {
        updateEditor { current ->
            current.copy(
                daysOfWeekMask = ScheduleTimeEvaluator.toggleDay(current.daysOfWeekMask, dayOfWeek),
                validationErrorRes = null
            )
        }
    }

    fun setEditorDaysMask(mask: Int) {
        updateEditor {
            it.copy(
                daysOfWeekMask = mask and ScheduleTimeEvaluator.MASK_EVERYDAY,
                validationErrorRes = null
            )
        }
    }

    fun toggleEditorPackage(packageName: String) {
        updateEditor { current ->
            val updated = if (packageName in current.selectedPackages) {
                current.selectedPackages - packageName
            } else {
                current.selectedPackages + packageName
            }
            current.copy(selectedPackages = updated, validationErrorRes = null)
        }
    }

    fun selectPackages(packagesToAdd: Collection<String>) {
        updateEditor { current ->
            current.copy(
                selectedPackages = current.selectedPackages + packagesToAdd,
                validationErrorRes = null
            )
        }
    }

    fun clearSelectedPackages() {
        updateEditor { current ->
            current.copy(selectedPackages = emptySet(), validationErrorRes = null)
        }
    }

    fun updateEditorSearchQuery(query: String) {
        updateEditor { it.copy(appSearchQuery = query) }
    }

    fun toggleEditorShowSystemApps(show: Boolean) {
        updateEditor { it.copy(showSystemApps = show) }
    }

    fun saveEditorSchedule(): Boolean {
        val state = editorState
        val trimmedName = state.name.trim()

        if (trimmedName.isEmpty()) {
            updateEditor { it.copy(validationErrorRes = R.string.err_name) }
            return false
        }
        if ((state.daysOfWeekMask and ScheduleTimeEvaluator.MASK_EVERYDAY) == 0) {
            updateEditor { it.copy(validationErrorRes = R.string.err_days) }
            return false
        }
        if (state.selectedPackages.isEmpty()) {
            updateEditor { it.copy(validationErrorRes = R.string.err_apps) }
            return false
        }

        val entity = ScheduleEntity(
            id = state.editingScheduleId,
            name = trimmedName,
            startHour = state.startHour,
            startMinute = state.startMinute,
            endHour = state.endHour,
            endMinute = state.endMinute,
            daysOfWeek = state.daysOfWeekMask and ScheduleTimeEvaluator.MASK_EVERYDAY,
            isEnabled = state.isEnabled
        )
        val packagesToSave = state.selectedPackages

        viewModelScope.launch {
            firewallRepository.saveSchedule(entity, packagesToSave)
            editorState = ScheduleEditorState(isVisible = false)
        }
        return true
    }

    fun toggleScheduleEnabled(scheduleId: Long, isEnabled: Boolean) {
        viewModelScope.launch {
            firewallRepository.setScheduleEnabled(scheduleId, isEnabled)
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            firewallRepository.deleteSchedule(scheduleId)
        }
    }

    fun cachedAppIcon(packageName: String): ImageBitmap? =
        installedAppsRepository.cachedAppIcon(packageName)

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        return installedAppsRepository.loadAppIcon(packageName)
    }
}
