package com.shieldnet.firewall.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.R
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import com.shieldnet.firewall.ui.components.EmptyState
import com.shieldnet.firewall.ui.components.SkeletonRow
import com.shieldnet.firewall.ui.components.formatMoment
import com.shieldnet.firewall.ui.viewmodel.ScheduleUiItem
import com.shieldnet.firewall.ui.viewmodel.SchedulesScreenUiState

@Composable
fun SchedulesScreen(
    uiState: SchedulesScreenUiState,
    onCreateScheduleClick: () -> Unit,
    onEditScheduleClick: (ScheduleUiItem) -> Unit,
    onDeleteScheduleConfirm: (Long) -> Unit,
    onToggleScheduleEnabled: (scheduleId: Long, enabled: Boolean) -> Unit,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?
) {
    var schedulePendingDelete by remember { mutableStateOf<ScheduleUiItem?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        floatingActionButton = {
            if (uiState.schedules.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onCreateScheduleClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.sched_add)) }
                )
            }
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 330.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                ScreenHeader(
                    title = stringResource(R.string.sched_title),
                    subtitle = when {
                        !uiState.isMasterFirewallEnabled -> stringResource(R.string.sched_paused_note)
                        uiState.nextTransitionEpochMillis != null -> stringResource(
                            R.string.sched_next,
                            formatMoment(uiState.nextTransitionEpochMillis, "EEE h:mm a")
                        )
                        else -> stringResource(R.string.sched_subtitle)
                    }
                )
            }
            if (uiState.isLoading) {
                items(count = 3, key = { "skeleton_$it" }) { SkeletonRow() }
            } else if (uiState.schedules.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = Icons.Outlined.Schedule,
                        title = stringResource(R.string.sched_empty_title),
                        message = stringResource(R.string.sched_empty_desc)
                    ) {
                        Button(onClick = onCreateScheduleClick) {
                            Text(stringResource(R.string.sched_create_first))
                        }
                    }
                }
            }
            items(items = uiState.schedules, key = { it.id }) { schedule ->
                ScheduleRuleCard(
                    item = schedule,
                    cachedAppIcon = cachedAppIcon,
                    loadAppIcon = loadAppIcon,
                    onToggleEnabled = { onToggleScheduleEnabled(schedule.id, it) },
                    onEditClick = { onEditScheduleClick(schedule) },
                    onDeleteClick = { schedulePendingDelete = schedule }
                )
            }
        }
    }

    schedulePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { schedulePendingDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.sched_delete_title, target.name),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = { Text(stringResource(R.string.sched_delete_msg, target.formattedTimeRange)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteScheduleConfirm(target.id)
                        schedulePendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { schedulePendingDelete = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ScheduleRuleCard(
    item: ScheduleUiItem,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onToggleEnabled: (Boolean) -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClickLabel = stringResource(R.string.edit_edit), onClick = onEditClick)
    ) {
        Column(modifier = Modifier.padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.isActiveNow) {
                            Surface(shape = CircleShape, color = colors.errorContainer) {
                                Text(
                                    text = stringResource(R.string.sched_active_now),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onErrorContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (item.isAllDay) {
                            stringResource(R.string.sched_all_day)
                        } else {
                            item.formattedTimeRange
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = if (item.isEnabled) colors.onSurface else colors.onSurfaceVariant
                    )
                    val days = ScheduleTimeEvaluator.formatDaysSummaryLocalized(context, item.daysOfWeekMask)
                    Text(
                        text = if (item.isOvernight) {
                            "$days, ${stringResource(R.string.sched_overnight)}"
                        } else {
                            days
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = item.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .semantics { contentDescription = item.name }
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconStack(
                    packages = item.selectedPackages,
                    cachedAppIcon = cachedAppIcon,
                    loadAppIcon = loadAppIcon,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.sched_delete),
                        tint = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}
