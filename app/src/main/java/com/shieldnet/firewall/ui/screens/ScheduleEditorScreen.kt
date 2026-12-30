package com.shieldnet.firewall.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.R
import com.shieldnet.firewall.data.model.InstalledAppInfo
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import com.shieldnet.firewall.ui.components.AppIconImage
import com.shieldnet.firewall.ui.components.AppSearchField
import com.shieldnet.firewall.ui.components.EmptyState
import com.shieldnet.firewall.ui.components.MaxContentWidth
import com.shieldnet.firewall.ui.components.SkeletonRow
import com.shieldnet.firewall.ui.components.rememberHideKeyboardOnDrag
import com.shieldnet.firewall.ui.viewmodel.ScheduleEditorState
import com.shieldnet.firewall.ui.viewmodel.SchedulePreset
import com.shieldnet.firewall.ui.viewmodel.searchRank
import java.time.DayOfWeek

/**
 * Full-screen editor for one time rule. It is drawn in the activity window rather than in a
 * Dialog, because a dialog window does not report the keyboard height reliably.
 */
@Composable
fun ScheduleEditorScreen(
    state: ScheduleEditorState,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    onDismiss: () -> Unit,
    onApplyPreset: (preset: SchedulePreset, localizedName: String) -> Unit,
    onNameChange: (String) -> Unit,
    onStartTimeChange: (hour: Int, minute: Int) -> Unit,
    onEndTimeChange: (hour: Int, minute: Int) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onSetDaysMask: (Int) -> Unit,
    onSetAppPickerOpen: (Boolean) -> Unit,
    onTogglePackage: (String) -> Unit,
    onSelectVisiblePackages: (Collection<String>) -> Unit,
    onClearSelectedPackages: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit,
    onSave: () -> Unit,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?
) {
    if (!state.isVisible) return

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        if (state.isAppPickerOpen) {
            AppPicker(
                state = state,
                installedApps = installedApps,
                isLoadingApps = isLoadingApps,
                onClose = { onSetAppPickerOpen(false) },
                onTogglePackage = onTogglePackage,
                onSelectVisiblePackages = onSelectVisiblePackages,
                onClearSelectedPackages = onClearSelectedPackages,
                onSearchQueryChange = onSearchQueryChange,
                onToggleShowSystemApps = onToggleShowSystemApps,
                cachedAppIcon = cachedAppIcon,
                loadAppIcon = loadAppIcon
            )
        } else {
            RuleForm(
                state = state,
                onDismiss = onDismiss,
                onApplyPreset = onApplyPreset,
                onNameChange = onNameChange,
                onStartTimeChange = onStartTimeChange,
                onEndTimeChange = onEndTimeChange,
                onToggleDay = onToggleDay,
                onSetDaysMask = onSetDaysMask,
                onOpenAppPicker = { onSetAppPickerOpen(true) },
                onSave = onSave,
                cachedAppIcon = cachedAppIcon,
                loadAppIcon = loadAppIcon
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleForm(
    state: ScheduleEditorState,
    onDismiss: () -> Unit,
    onApplyPreset: (preset: SchedulePreset, localizedName: String) -> Unit,
    onNameChange: (String) -> Unit,
    onStartTimeChange: (hour: Int, minute: Int) -> Unit,
    onEndTimeChange: (hour: Int, minute: Int) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onSetDaysMask: (Int) -> Unit,
    onOpenAppPicker: () -> Unit,
    onSave: () -> Unit,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showEndPicker by rememberSaveable { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
            .imePadding()
    ) {
        EditorTopBar(
            title = stringResource(
                if (state.editingScheduleId == 0L) R.string.edit_new else R.string.edit_edit
            ),
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.cd_close))
                }
            },
            action = { Button(onClick = onSave) { Text(stringResource(R.string.btn_save)) } }
        )

        // Pinned above the form, so it is seen no matter how far the form is scrolled.
        if (state.validationErrorRes != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(state.validationErrorRes),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .widthIn(max = MaxContentWidth)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.edit_name_label)) },
                placeholder = { Text(stringResource(R.string.edit_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
            if (state.editingScheduleId == 0L) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (preset in SchedulePreset.entries) {
                        val label = stringResource(preset.titleResId)
                        AssistChip(
                            onClick = { onApplyPreset(preset, label) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            FormSection(title = stringResource(R.string.edit_time_title)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeButton(
                        label = stringResource(R.string.edit_starts),
                        time = ScheduleTimeEvaluator.formatTime(state.startHour, state.startMinute),
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    TimeButton(
                        label = stringResource(R.string.edit_ends),
                        time = ScheduleTimeEvaluator.formatTime(state.endHour, state.endMinute),
                        onClick = { showEndPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }
                val note = when {
                    state.isAllDay -> stringResource(R.string.edit_all_day_note)
                    state.isOvernight -> stringResource(
                        R.string.edit_overnight_note,
                        ScheduleTimeEvaluator.formatTime(state.endHour, state.endMinute)
                    )
                    else -> null
                }
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FormSection(
                title = stringResource(R.string.edit_days_title),
                trailing = {
                    Text(
                        text = ScheduleTimeEvaluator.formatDaysSummaryLocalized(context, state.daysOfWeekMask),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (day in ScheduleTimeEvaluator.ORDERED_DAYS) {
                        DayToggle(
                            letter = stringResource(day.letterResId),
                            fullName = stringResource(day.shortNameResId),
                            isSelected = (state.daysOfWeekMask and day.bitMask) != 0,
                            onToggle = { onToggleDay(day.dayOfWeek) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    val shortcuts = listOf(
                        ScheduleTimeEvaluator.MASK_EVERYDAY to R.string.days_everyday,
                        ScheduleTimeEvaluator.MASK_SUN_TO_THU to R.string.days_sun_thu,
                        ScheduleTimeEvaluator.MASK_WEEKDAYS to R.string.days_weekdays,
                        ScheduleTimeEvaluator.MASK_WEEKENDS to R.string.days_weekends
                    )
                    for ((mask, labelRes) in shortcuts) {
                        FilterChip(
                            selected = state.daysOfWeekMask == mask,
                            onClick = { onSetDaysMask(mask) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }

            FormSection(title = stringResource(R.string.edit_apps_title)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.selectedPackages.isEmpty()) {
                        Text(
                            text = stringResource(R.string.edit_apps_none),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        AppIconStack(
                            packages = state.selectedPackages.sorted(),
                            cachedAppIcon = cachedAppIcon,
                            loadAppIcon = loadAppIcon,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    FilledTonalButton(onClick = onOpenAppPicker) {
                        Text(stringResource(R.string.edit_choose_apps))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showStartPicker) {
        TimePickerDialog(
            title = stringResource(R.string.picker_start),
            initialHour = state.startHour,
            initialMinute = state.startMinute,
            onDismiss = { showStartPicker = false },
            onConfirm = { hour, minute ->
                onStartTimeChange(hour, minute)
                showStartPicker = false
            }
        )
    }
    if (showEndPicker) {
        TimePickerDialog(
            title = stringResource(R.string.picker_end),
            initialHour = state.endHour,
            initialMinute = state.endMinute,
            onDismiss = { showEndPicker = false },
            onConfirm = { hour, minute ->
                onEndTimeChange(hour, minute)
                showEndPicker = false
            }
        )
    }
}

@Composable
private fun AppPicker(
    state: ScheduleEditorState,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    onClose: () -> Unit,
    onTogglePackage: (String) -> Unit,
    onSelectVisiblePackages: (Collection<String>) -> Unit,
    onClearSelectedPackages: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?
) {
    BackHandler(onBack = onClose)
    val query = state.appSearchQuery.trim()
    // Chosen apps come first, but only as of opening: rows must not jump while being ticked.
    val chosenOnOpen = remember { state.selectedPackages }
    val visibleApps = remember(installedApps, query, state.showSystemApps) {
        installedApps
            .filter { app ->
                if (query.isEmpty()) {
                    state.showSystemApps || !app.isSystemApp || app.packageName in chosenOnOpen
                } else {
                    app.appName.contains(query, ignoreCase = true) ||
                        app.packageName.contains(query, ignoreCase = true)
                }
            }
            .sortedWith(
                compareBy<InstalledAppInfo> { searchRank(it.appName, query) }
                    .thenByDescending { it.packageName in chosenOnOpen }
            )
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(query) { gridState.scrollToItem(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
            .imePadding()
    ) {
        EditorTopBar(
            title = stringResource(R.string.picker_apps_title),
            subtitle = stringResource(R.string.picker_apps_count, state.selectedPackages.size),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back))
                }
            },
            action = { Button(onClick = onClose) { Text(stringResource(R.string.btn_done)) } }
        )
        AppSearchField(
            query = state.appSearchQuery,
            onQueryChange = onSearchQueryChange,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (query.isEmpty()) {
                FilterChip(
                    selected = state.showSystemApps,
                    onClick = { onToggleShowSystemApps(!state.showSystemApps) },
                    label = { Text(stringResource(R.string.show_system_apps)) }
                )
            }
            TextButton(
                enabled = visibleApps.isNotEmpty(),
                onClick = { onSelectVisiblePackages(visibleApps.map { it.packageName }) }
            ) { Text(stringResource(R.string.edit_select_visible)) }
            TextButton(
                enabled = state.selectedPackages.isNotEmpty(),
                onClick = onClearSelectedPackages
            ) { Text(stringResource(R.string.edit_clear_all)) }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 330.dp),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .nestedScroll(rememberHideKeyboardOnDrag())
        ) {
            if (isLoadingApps && installedApps.isEmpty()) {
                items(count = 8, key = { "skeleton_$it" }) { SkeletonRow() }
            } else if (visibleApps.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.no_apps),
                        message = stringResource(R.string.no_apps_hint)
                    )
                }
            }
            items(items = visibleApps, key = { it.packageName }) { app ->
                val isChecked = app.packageName in state.selectedPackages
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isChecked) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                        .toggleable(
                            value = isChecked,
                            role = Role.Checkbox,
                            onValueChange = { onTogglePackage(app.packageName) }
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    AppIconImage(
                        packageName = app.packageName,
                        contentDescription = null,
                        loadIcon = loadAppIcon,
                        cachedIcon = cachedAppIcon,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Checkbox(checked = isChecked, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun EditorTopBar(
    title: String,
    navigationIcon: @Composable () -> Unit,
    action: @Composable () -> Unit,
    subtitle: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        navigationIcon()
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        action()
    }
}

@Composable
private fun FormSection(
    title: String,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                trailing()
            }
            content()
        }
    }
}

@Composable
private fun TimeButton(
    label: String,
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = time, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun DayToggle(
    letter: String,
    fullName: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) colors.primary else colors.surfaceVariant)
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = fullName }
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant
        )
    }
}

/** Up to four app icons followed by the total count. */
@Composable
fun AppIconStack(
    packages: List<String>,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        for (pkg in packages.take(4)) {
            AppIconImage(
                packageName = pkg,
                contentDescription = null,
                loadIcon = loadAppIcon,
                cachedIcon = cachedAppIcon,
                size = 28.dp
            )
        }
        Text(
            text = pluralStringResource(R.plurals.sched_apps_count, packages.size, packages.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    // The clock dial needs about 500 dp of height; type the time on shorter screens.
    val hasRoomForDial = LocalConfiguration.current.screenHeightDp >= 600

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (hasRoomForDial) TimePicker(state = pickerState) else TimeInput(state = pickerState)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text(stringResource(R.string.btn_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}
