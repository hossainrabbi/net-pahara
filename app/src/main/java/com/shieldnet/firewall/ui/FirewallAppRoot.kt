package com.shieldnet.firewall.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shieldnet.firewall.R
import com.shieldnet.firewall.di.AppContainer
import com.shieldnet.firewall.receiver.FirewallDeviceAdminReceiver
import com.shieldnet.firewall.ui.screens.DashboardScreen
import com.shieldnet.firewall.ui.screens.ParentalSettingsScreen
import com.shieldnet.firewall.ui.screens.PinLockScreen
import com.shieldnet.firewall.ui.screens.PinVerificationDialog
import com.shieldnet.firewall.ui.screens.ScheduleEditorScreen
import com.shieldnet.firewall.ui.screens.SchedulesScreen
import com.shieldnet.firewall.ui.viewmodel.AppViewModelFactory
import com.shieldnet.firewall.ui.viewmodel.AuthViewModel
import com.shieldnet.firewall.ui.viewmodel.DashboardViewModel
import com.shieldnet.firewall.ui.viewmodel.SchedulesViewModel
import com.shieldnet.firewall.util.AppLanguage
import com.shieldnet.firewall.util.AppThemeMode
import com.shieldnet.firewall.util.BiometricAuthHelper
import com.shieldnet.firewall.util.SystemPermissionHelper

private enum class BottomNavDestination(
    val route: String,
    @param:StringRes val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        route = "dashboard",
        labelResId = R.string.nav_apps,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield
    ),
    SCHEDULES(
        route = "schedules",
        labelResId = R.string.nav_schedules,
        selectedIcon = Icons.Filled.Schedule,
        unselectedIcon = Icons.Outlined.Schedule
    ),
    SETTINGS(
        route = "parental_settings",
        labelResId = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

private enum class ProtectedActionRequest(
    @param:StringRes val titleResId: Int,
    @param:StringRes val descriptionResId: Int
) {
    PAUSE_MASTER_FIREWALL(
        titleResId = R.string.pa_pause_title,
        descriptionResId = R.string.pa_pause_desc
    ),
    DISABLE_DEVICE_ADMIN(
        titleResId = R.string.pa_admin_title,
        descriptionResId = R.string.pa_admin_desc
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirewallAppRoot(
    activity: FragmentActivity,
    appContainer: AppContainer
) {
    val factory = remember(appContainer) { AppViewModelFactory(appContainer) }
    val authViewModel: AuthViewModel = viewModel(factory = factory)
    val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
    val schedulesViewModel: SchedulesViewModel = viewModel(factory = factory)

    val currentLanguage by AppLanguage.languageFlow.collectAsStateWithLifecycle()
    val themeMode by AppThemeMode.modeFlow.collectAsStateWithLifecycle()

    val isPinConfigured by authViewModel.isPinConfigured.collectAsStateWithLifecycle()
    val pinLength by authViewModel.pinLength.collectAsStateWithLifecycle()
    val isBiometricEnabled by authViewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val isUnlocked by authViewModel.isUnlocked.collectAsStateWithLifecycle()

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val schedulesState by schedulesViewModel.uiState.collectAsStateWithLifecycle()
    val scheduleEditorState = schedulesViewModel.editorState
    val isLoadingApps by schedulesViewModel.isLoadingApps.collectAsStateWithLifecycle()
    val isRefreshing by dashboardViewModel.isRefreshing.collectAsStateWithLifecycle()
    val autoBlockSince by dashboardViewModel.autoBlockNewAppsSince.collectAsStateWithLifecycle()
    val installedApps by schedulesViewModel.installedApps.collectAsStateWithLifecycle()
    val isDeviceAdminLive by FirewallDeviceAdminReceiver.isDeviceAdminEnabled.collectAsStateWithLifecycle()

    var permissionsStatus by remember {
        mutableStateOf(SystemPermissionHelper.queryPermissionsStatus(activity))
    }
    var biometricError by remember { mutableStateOf<String?>(null) }
    var showPauseOptions by remember { mutableStateOf(false) }
    var pauseDurationMillis by remember { mutableStateOf<Long?>(null) }
    var pendingProtectedAction by remember { mutableStateOf<ProtectedActionRequest?>(null) }

    fun refreshSystemPermissions() {
        val latest = SystemPermissionHelper.queryPermissionsStatus(activity)
        permissionsStatus = latest
        dashboardViewModel.updateVpnPermissionStatus(latest.isVpnGranted)
    }

    // Recreating the activity is what makes every window, dialogs included, use the new language.
    fun setAppLanguage(language: String) {
        AppLanguage.set(activity, language)
        dashboardViewModel.refreshFirewallAndApps()
        activity.recreate()
    }

    fun toggleAppLanguage() {
        setAppLanguage(
            if (currentLanguage == AppLanguage.BANGLA) AppLanguage.ENGLISH else AppLanguage.BANGLA
        )
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshSystemPermissions()
        dashboardViewModel.refreshFirewallAndApps()
    }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        FirewallDeviceAdminReceiver.refreshAdminStatus(activity)
        refreshSystemPermissions()
    }

    val systemSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshSystemPermissions()
        dashboardViewModel.refreshFirewallAndApps()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        refreshSystemPermissions()
        if (!isGranted) {
            authViewModel.onOpeningSystemScreen()
            SystemPermissionHelper.launchIntentSafely(
                activity,
                SystemPermissionHelper.buildAppNotificationSettingsIntent(activity)
            )
        }
    }

    fun requestVpnAuthorization() {
        val prepareIntent = SystemPermissionHelper.prepareVpnPermissionIntent(activity)
        if (prepareIntent != null) {
            authViewModel.onOpeningSystemScreen()
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            refreshSystemPermissions()
            dashboardViewModel.refreshFirewallAndApps()
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !SystemPermissionHelper.isNotificationPermissionGranted(activity)
        ) {
            authViewModel.onOpeningSystemScreen()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            authViewModel.onOpeningSystemScreen()
            SystemPermissionHelper.launchIntentSafely(
                activity,
                SystemPermissionHelper.buildAppNotificationSettingsIntent(activity)
            )
        }
    }

    fun requestExactAlarmPermission() {
        val intent = SystemPermissionHelper.buildExactAlarmSettingsIntent(activity)
        authViewModel.onOpeningSystemScreen()
        runCatching { systemSettingsLauncher.launch(intent) }
            .onFailure { SystemPermissionHelper.launchIntentSafely(activity, intent) }
    }

    fun requestBatteryExemption() {
        val primary = SystemPermissionHelper.buildRequestIgnoreBatteryOptimizationsIntent(activity)
        val fallback = SystemPermissionHelper.buildIgnoreBatteryOptimizationSettingsIntent()
        authViewModel.onOpeningSystemScreen()
        runCatching { systemSettingsLauncher.launch(primary) }
            .onFailure { SystemPermissionHelper.launchIntentSafely(activity, primary, fallback) }
    }

    fun requestDeviceAdminActivation() {
        val adminIntent = SystemPermissionHelper.buildAddDeviceAdminIntent(activity)
        authViewModel.onOpeningSystemScreen()
        runCatching { deviceAdminLauncher.launch(adminIntent) }
            .onFailure { SystemPermissionHelper.launchIntentSafely(activity, adminIntent) }
    }

    fun executeProtectedAction(action: ProtectedActionRequest) {
        when (action) {
            ProtectedActionRequest.PAUSE_MASTER_FIREWALL -> {
                dashboardViewModel.pauseProtection(pauseDurationMillis)
            }
            ProtectedActionRequest.DISABLE_DEVICE_ADMIN -> {
                FirewallDeviceAdminReceiver.removeActiveAdmin(activity)
                refreshSystemPermissions()
            }
        }
        pendingProtectedAction = null
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> authViewModel.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> {
                    authViewModel.onAppResumed()
                    refreshSystemPermissions()
                }
                Lifecycle.Event.ON_STOP -> {
                    if (!activity.isChangingConfigurations) {
                        pendingProtectedAction = null
                        showPauseOptions = false
                        authViewModel.onAppBackgrounded()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val effectivePermissions = permissionsStatus.copy(isDeviceAdminActive = isDeviceAdminLive)
    val canUseBiometric = isBiometricEnabled && effectivePermissions.isBiometricHardwareReady

    if (!isPinConfigured || !isUnlocked) {
        PinLockScreen(
            isPinConfigured = isPinConfigured,
            configuredPinLength = pinLength,
            canUseBiometric = canUseBiometric,
            onToggleLanguage = ::toggleAppLanguage,
            onCreateInitialPin = { newPin ->
                biometricError = null
                authViewModel.createInitialPin(newPin)
            },
            onVerifyPin = { candidate ->
                biometricError = null
                authViewModel.verifyAndUnlock(candidate)
            },
            onRequestBiometric = {
                BiometricAuthHelper.promptBiometric(
                    activity = activity,
                    onAuthenticated = {
                        biometricError = null
                        authViewModel.onBiometricAuthenticated()
                    },
                    onErrorMessage = { biometricError = it }
                )
            },
            lockoutRemainingMillis = authViewModel::pinLockoutRemainingMillis,
            externalErrorMessage = biometricError
        )
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    fun navigateTo(destination: BottomNavDestination) {
        if (currentRoute == destination.route) return
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useSideRail = maxWidth >= 600.dp
        Row(
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            )
        ) {
            if (useSideRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.weight(1f))
                    for (destination in BottomNavDestination.entries) {
                        val selected = currentRoute == destination.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(destination) },
                            icon = { DestinationIcon(destination, selected) },
                            label = { Text(stringResource(destination.labelResId)) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            Scaffold(
                contentWindowInsets = WindowInsets.navigationBars,
                bottomBar = {
                    // Out of the way while typing, so the list gets that height.
                    if (!useSideRail && !WindowInsets.isImeVisible) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            for (destination in BottomNavDestination.entries) {
                                val selected = currentRoute == destination.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(destination) },
                                    icon = { DestinationIcon(destination, selected) },
                                    label = { Text(stringResource(destination.labelResId)) }
                                )
                            }
                        }
                    }
                }
            ) { rootPadding ->
                NavHost(
                    navController = navController,
                    startDestination = BottomNavDestination.DASHBOARD.route,
                    modifier = Modifier
                        .padding(rootPadding)
                        .consumeWindowInsets(rootPadding)
                ) {
                    composable(BottomNavDestination.DASHBOARD.route) {
                        DashboardScreen(
                            uiState = dashboardState,
                            searchQuery = dashboardViewModel.searchQuery,
                            isRefreshing = isRefreshing,
                            permissionsStatus = effectivePermissions,
                            onToggleLanguage = ::toggleAppLanguage,
                            onToggleMasterProtection = { enable ->
                                if (enable) {
                                    dashboardViewModel.resumeProtection()
                                    if (!effectivePermissions.isVpnGranted) requestVpnAuthorization()
                                } else {
                                    showPauseOptions = true
                                }
                            },
                            onSearchQueryChange = dashboardViewModel::onSearchQueryChange,
                            onFilterModeChange = dashboardViewModel::onFilterModeChange,
                            onToggleShowSystemApps = dashboardViewModel::onToggleShowSystemApps,
                            onToggleFixedBlock = { pkg, blocked ->
                                dashboardViewModel.onToggleFixedBlock(pkg, blocked)
                                if (blocked && !effectivePermissions.isVpnGranted) {
                                    requestVpnAuthorization()
                                }
                            },
                            onRefreshApps = dashboardViewModel::refreshFirewallAndApps,
                            onRequestVpnPermission = ::requestVpnAuthorization,
                            onRequestNotificationPermission = ::requestNotificationPermission,
                            onRequestExactAlarmPermission = ::requestExactAlarmPermission,
                            onRequestBatteryExemption = ::requestBatteryExemption,
                            onRequestDeviceAdmin = ::requestDeviceAdminActivation,
                            cachedAppIcon = dashboardViewModel::cachedAppIcon,
                            loadAppIcon = dashboardViewModel::loadAppIcon
                        )
                    }

                    composable(BottomNavDestination.SCHEDULES.route) {
                        SchedulesScreen(
                            uiState = schedulesState,
                            onCreateScheduleClick = schedulesViewModel::openCreateSchedule,
                            onEditScheduleClick = schedulesViewModel::openEditSchedule,
                            onDeleteScheduleConfirm = schedulesViewModel::deleteSchedule,
                            onToggleScheduleEnabled = { id, enabled ->
                                schedulesViewModel.toggleScheduleEnabled(id, enabled)
                                if (enabled && !effectivePermissions.isVpnGranted) {
                                    requestVpnAuthorization()
                                }
                            },
                            cachedAppIcon = schedulesViewModel::cachedAppIcon,
                            loadAppIcon = schedulesViewModel::loadAppIcon
                        )
                    }

                    composable(BottomNavDestination.SETTINGS.route) {
                        ParentalSettingsScreen(
                            currentLanguage = currentLanguage,
                            onSelectLanguage = ::setAppLanguage,
                            themeMode = themeMode,
                            onSelectTheme = { AppThemeMode.set(activity, it) },
                            isAutoBlockNewApps = autoBlockSince != null,
                            onToggleAutoBlockNewApps = dashboardViewModel::setAutoBlockNewApps,
                            permissionsStatus = effectivePermissions,
                            currentPinLength = pinLength,
                            isBiometricEnabled = isBiometricEnabled,
                            onToggleBiometric = authViewModel::setBiometricEnabled,
                            onVerifyPin = authViewModel::verifyPinOnly,
                            pinLockoutRemainingMillis = authViewModel::pinLockoutRemainingMillis,
                            onChangePin = authViewModel::changePin,
                            onLockAppNow = authViewModel::lockSession,
                            onActivateDeviceAdmin = ::requestDeviceAdminActivation,
                            onRequestDeactivateDeviceAdmin = {
                                pendingProtectedAction = ProtectedActionRequest.DISABLE_DEVICE_ADMIN
                            },
                            onOpenAlwaysOnVpnSettings = {
                                authViewModel.onOpeningSystemScreen()
                                SystemPermissionHelper.launchIntentSafely(
                                    activity,
                                    SystemPermissionHelper.buildAlwaysOnVpnSettingsIntent()
                                )
                            },
                            onRequestVpnPermission = ::requestVpnAuthorization,
                            onRequestBatteryOptimizationExemption = ::requestBatteryExemption,
                            onOpenExactAlarmSettings = ::requestExactAlarmPermission,
                            onOpenNotificationSettings = ::requestNotificationPermission
                        )
                    }
                }
            }
        }

        ScheduleEditorScreen(
            state = scheduleEditorState,
            installedApps = installedApps,
            isLoadingApps = isLoadingApps,
            onDismiss = schedulesViewModel::dismissEditor,
            onApplyPreset = schedulesViewModel::applyPreset,
            onNameChange = schedulesViewModel::updateEditorName,
            onStartTimeChange = schedulesViewModel::updateStartTime,
            onEndTimeChange = schedulesViewModel::updateEndTime,
            onToggleDay = schedulesViewModel::toggleEditorDay,
            onSetDaysMask = schedulesViewModel::setEditorDaysMask,
            onSetAppPickerOpen = schedulesViewModel::setAppPickerOpen,
            onTogglePackage = schedulesViewModel::toggleEditorPackage,
            onSelectVisiblePackages = schedulesViewModel::selectPackages,
            onClearSelectedPackages = schedulesViewModel::clearSelectedPackages,
            onSearchQueryChange = schedulesViewModel::updateEditorSearchQuery,
            onToggleShowSystemApps = schedulesViewModel::toggleEditorShowSystemApps,
            onSave = {
                val saved = schedulesViewModel.saveEditorSchedule()
                if (saved && !effectivePermissions.isVpnGranted) requestVpnAuthorization()
            },
            cachedAppIcon = schedulesViewModel::cachedAppIcon,
            loadAppIcon = schedulesViewModel::loadAppIcon
        )
    }

    if (showPauseOptions) {
        PauseOptionsDialog(
            onSelect = { duration ->
                pauseDurationMillis = duration
                showPauseOptions = false
                pendingProtectedAction = ProtectedActionRequest.PAUSE_MASTER_FIREWALL
            },
            onDismiss = { showPauseOptions = false }
        )
    }

    pendingProtectedAction?.let { action ->
        val actionTitle = stringResource(action.titleResId)
        val actionDescription = stringResource(action.descriptionResId)
        PinVerificationDialog(
            title = actionTitle,
            message = actionDescription,
            expectedPinLength = pinLength,
            canUseBiometric = canUseBiometric,
            onVerifyPin = authViewModel::verifyPinOnly,
            onRequestBiometric = if (canUseBiometric) {
                {
                    BiometricAuthHelper.promptBiometric(
                        activity = activity,
                        title = actionTitle,
                        subtitle = actionDescription,
                        onAuthenticated = { executeProtectedAction(action) }
                    )
                }
            } else {
                null
            },
            lockoutRemainingMillis = authViewModel::pinLockoutRemainingMillis,
            onConfirmed = { executeProtectedAction(action) },
            onDismiss = { pendingProtectedAction = null }
        )
    }
}

@Composable
private fun DestinationIcon(destination: BottomNavDestination, selected: Boolean) {
    // The visible label already names the destination.
    Icon(
        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
        contentDescription = null
    )
}

@Composable
private fun PauseOptionsDialog(onSelect: (durationMillis: Long?) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        R.string.pause_15 to 15 * 60_000L,
        R.string.pause_30 to 30 * 60_000L,
        R.string.pause_60 to 60 * 60_000L,
        R.string.pause_manual to null
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pause_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(stringResource(R.string.pause_desc))
                for ((labelRes, duration) in options) {
                    FilledTonalButton(
                        onClick = { onSelect(duration) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(labelRes))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}
