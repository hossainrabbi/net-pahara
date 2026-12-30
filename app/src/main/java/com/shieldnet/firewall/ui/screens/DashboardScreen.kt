package com.shieldnet.firewall.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.R
import com.shieldnet.firewall.ui.components.AppIconImage
import com.shieldnet.firewall.ui.components.AppSearchField
import com.shieldnet.firewall.ui.components.EmptyState
import com.shieldnet.firewall.ui.components.GuidedSetupChecklistCard
import com.shieldnet.firewall.ui.components.LanguageToggleButton
import com.shieldnet.firewall.ui.components.SkeletonRow
import com.shieldnet.firewall.ui.components.formatMoment
import com.shieldnet.firewall.ui.components.rememberHideKeyboardOnDrag
import com.shieldnet.firewall.ui.viewmodel.AppFilterMode
import com.shieldnet.firewall.ui.viewmodel.DashboardAppItem
import com.shieldnet.firewall.ui.viewmodel.DashboardUiState
import com.shieldnet.firewall.ui.viewmodel.ProtectionBannerStatus
import com.shieldnet.firewall.util.SystemPermissionsStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    searchQuery: String,
    isRefreshing: Boolean,
    permissionsStatus: SystemPermissionsStatus,
    onToggleLanguage: () -> Unit,
    onToggleMasterProtection: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterModeChange: (AppFilterMode) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit,
    onToggleFixedBlock: (packageName: String, isBlocked: Boolean) -> Unit,
    onRefreshApps: () -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?
) {
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()
    var isSearchFocused by remember { mutableStateOf(false) }
    // While searching, everything but the results is hidden so they sit right under the box.
    val isSearching = isSearchFocused || searchQuery.isNotEmpty()
    val isFirstLoad = uiState.isLoadingApps && uiState.apps.isEmpty()

    fun closeSearch() {
        onSearchQueryChange("")
        focusManager.clearFocus()
    }
    BackHandler(enabled = isSearching, onBack = ::closeSearch)

    // The grid follows its first visible row when the list changes, so go back to the top once
    // new results are in. The remembered key keeps the position when returning to this tab.
    val resultsKey = "${uiState.appliedQuery}|${uiState.filterMode}|$isSearching"
    var shownResultsKey by rememberSaveable { mutableStateOf(resultsKey) }
    LaunchedEffect(resultsKey) {
        if (shownResultsKey != resultsKey) {
            shownResultsKey = resultsKey
            gridState.scrollToItem(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding()
    ) {
        if (!isSearching) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                LanguageToggleButton(onToggleLanguage)
            }
        }

        AppSearchField(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            onBack = if (isSearching) ::closeSearch else null,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .onFocusChanged { isSearchFocused = it.hasFocus }
        )

        FilterChips(uiState, isSearching, onFilterModeChange, onToggleShowSystemApps)

        PullToRefreshBox(
            isRefreshing = isRefreshing && !isFirstLoad,
            onRefresh = onRefreshApps,
            modifier = Modifier.weight(1f)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 330.dp),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(rememberHideKeyboardOnDrag())
            ) {
                if (!isSearching && !isFirstLoad) {
                    item(key = "status", span = { GridItemSpan(maxLineSpan) }) {
                        ProtectionStatusCard(uiState, onToggleMasterProtection, onRequestVpnPermission)
                    }
                    if (!permissionsStatus.isAllRecommendedComplete) {
                        item(key = "setup", span = { GridItemSpan(maxLineSpan) }) {
                            GuidedSetupChecklistCard(
                                status = permissionsStatus,
                                onRequestVpnPermission = onRequestVpnPermission,
                                onRequestNotificationPermission = onRequestNotificationPermission,
                                onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                                onRequestBatteryExemption = onRequestBatteryExemption,
                                onRequestDeviceAdmin = onRequestDeviceAdmin
                            )
                        }
                    }
                }

                if (isFirstLoad) {
                    items(count = 8, key = { "skeleton_$it" }) { SkeletonRow() }
                } else if (uiState.apps.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        if (uiState.filterMode == AppFilterMode.BLOCKED_ONLY && !isSearching) {
                            EmptyState(
                                icon = Icons.Outlined.WifiOff,
                                title = stringResource(R.string.no_blocked_title),
                                message = stringResource(R.string.no_blocked_hint)
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Outlined.SearchOff,
                                title = stringResource(R.string.no_apps),
                                message = stringResource(R.string.no_apps_hint)
                            )
                        }
                    }
                } else {
                    items(items = uiState.apps, key = { it.packageName }) { app ->
                        AppRow(
                            item = app,
                            isMasterEnabled = uiState.isMasterEnabled,
                            cachedAppIcon = cachedAppIcon,
                            loadAppIcon = loadAppIcon,
                            onToggleFixedBlock = { onToggleFixedBlock(app.packageName, it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChips(
    uiState: DashboardUiState,
    isSearching: Boolean,
    onFilterModeChange: (AppFilterMode) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        val filters = listOf(
            AppFilterMode.ALL to
                stringResource(R.string.filter_all, uiState.totalMatchingSystemFilterCount),
            AppFilterMode.BLOCKED_ONLY to
                stringResource(R.string.filter_blocked, uiState.blockedMatchingCount),
            AppFilterMode.ALLOWED_ONLY to
                stringResource(R.string.filter_allowed, uiState.allowedMatchingCount)
        )
        for ((mode, label) in filters) {
            FilterChip(
                selected = uiState.filterMode == mode,
                onClick = { onFilterModeChange(mode) },
                label = { Text(label) }
            )
        }
        // A search already covers system apps.
        if (!isSearching) {
            FilterChip(
                selected = uiState.showSystemApps,
                onClick = { onToggleShowSystemApps(!uiState.showSystemApps) },
                label = { Text(stringResource(R.string.show_system_apps)) }
            )
        }
    }
}

@Composable
private fun ProtectionStatusCard(
    uiState: DashboardUiState,
    onToggleMasterProtection: (Boolean) -> Unit,
    onRequestVpnPermission: () -> Unit
) {
    val status = uiState.protectionStatus
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        ProtectionBannerStatus.ACTIVE_BLOCKING -> colors.primaryContainer to colors.onPrimaryContainer
        ProtectionBannerStatus.STARTING,
        ProtectionBannerStatus.ARMED_IDLE -> colors.surface to colors.onSurface
        ProtectionBannerStatus.PAUSED,
        ProtectionBannerStatus.VPN_PERMISSION_REQUIRED ->
            colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val title = stringResource(
        when (status) {
            ProtectionBannerStatus.ACTIVE_BLOCKING -> R.string.status_on_title
            ProtectionBannerStatus.STARTING -> R.string.status_starting_title
            ProtectionBannerStatus.ARMED_IDLE -> R.string.status_idle_title
            ProtectionBannerStatus.PAUSED -> R.string.status_paused_title
            ProtectionBannerStatus.VPN_PERMISSION_REQUIRED -> R.string.status_vpn_title
        }
    )
    val message = when (status) {
        ProtectionBannerStatus.ACTIVE_BLOCKING ->
            pluralStringResource(
                R.plurals.status_on_desc,
                uiState.effectiveBlockedCount,
                uiState.effectiveBlockedCount
            )
        ProtectionBannerStatus.STARTING -> stringResource(R.string.status_starting_desc)
        ProtectionBannerStatus.ARMED_IDLE -> stringResource(R.string.status_idle_desc)
        ProtectionBannerStatus.PAUSED -> uiState.pausedUntilEpochMillis
            ?.let { stringResource(R.string.status_paused_until, formatMoment(it, "h:mm a")) }
            ?: stringResource(R.string.status_paused_desc)
        ProtectionBannerStatus.VPN_PERMISSION_REQUIRED -> stringResource(R.string.status_vpn_desc)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status == ProtectionBannerStatus.STARTING) {
                    CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                } else {
                    Icon(
                        imageVector = when (status) {
                            ProtectionBannerStatus.PAUSED -> Icons.Outlined.PauseCircle
                            ProtectionBannerStatus.VPN_PERMISSION_REQUIRED -> Icons.Outlined.VpnLock
                            else -> Icons.Outlined.Shield
                        },
                        contentDescription = null,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.width(12.dp))
                val switchLabel = stringResource(R.string.cd_master_switch)
                Switch(
                    checked = uiState.isMasterEnabled,
                    onCheckedChange = onToggleMasterProtection,
                    modifier = Modifier.semantics { contentDescription = switchLabel }
                )
            }

            when (status) {
                ProtectionBannerStatus.VPN_PERMISSION_REQUIRED -> {
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onRequestVpnPermission, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_allow_vpn))
                    }
                }
                ProtectionBannerStatus.PAUSED -> {
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onToggleMasterProtection(true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.btn_resume))
                    }
                }
                ProtectionBannerStatus.ACTIVE_BLOCKING -> {
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Metric(R.string.stat_blocked_now, uiState.effectiveBlockedCount, Modifier.weight(1f))
                        Metric(R.string.stat_always_blocked, uiState.fixedBlockedCount, Modifier.weight(1f))
                        Metric(R.string.stat_time_blocked, uiState.scheduledActiveAppCount, Modifier.weight(1f))
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun Metric(labelRes: Int, value: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AppRow(
    item: DashboardAppItem,
    isMasterEnabled: Boolean,
    cachedAppIcon: (String) -> ImageBitmap?,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onToggleFixedBlock: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val (statusText, statusColor) = when {
        item.isFixedBlocked && isMasterEnabled ->
            stringResource(R.string.app_net_blocked_247) to colors.error
        item.isFixedBlocked ->
            stringResource(R.string.app_net_blocked_paused) to colors.tertiary
        item.isEffectivelyBlockedNow -> stringResource(
            R.string.app_net_blocked_schedule,
            item.activeScheduleNames.joinToString(", ")
        ) to colors.error
        item.assignedScheduleNames.isNotEmpty() -> stringResource(
            R.string.app_net_scheduled_later,
            item.assignedScheduleNames.joinToString(", ")
        ) to colors.onSurfaceVariant
        else -> stringResource(R.string.app_net_allowed) to colors.primary
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .toggleable(
                value = item.isFixedBlocked,
                role = Role.Switch,
                onValueChange = onToggleFixedBlock
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        AppIconImage(
            packageName = item.packageName,
            contentDescription = null,
            loadIcon = loadAppIcon,
            cachedIcon = cachedAppIcon,
            size = 44.dp
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.appName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isSystemApp) {
                    Text(
                        text = stringResource(R.string.app_tag_system),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = item.isFixedBlocked,
            onCheckedChange = null, // The whole row is the switch.
            thumbContent = if (item.isFixedBlocked) {
                {
                    Icon(
                        imageVector = Icons.Outlined.WifiOff,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                }
            } else {
                null
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onError,
                checkedTrackColor = colors.error,
                checkedIconColor = colors.error
            )
        )
    }
}
