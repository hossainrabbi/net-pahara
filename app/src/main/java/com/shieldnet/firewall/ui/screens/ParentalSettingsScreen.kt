package com.shieldnet.firewall.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.BuildConfig
import com.shieldnet.firewall.R
import com.shieldnet.firewall.ui.components.MaxContentWidth
import com.shieldnet.firewall.ui.components.PermissionAction
import com.shieldnet.firewall.ui.components.SettingRow
import com.shieldnet.firewall.ui.viewmodel.ChangePinResult
import com.shieldnet.firewall.util.AppLanguage
import com.shieldnet.firewall.util.SystemPermissionsStatus
import com.shieldnet.firewall.util.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun ParentalSettingsScreen(
    currentLanguage: String,
    onSelectLanguage: (String) -> Unit,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    isAutoBlockNewApps: Boolean,
    onToggleAutoBlockNewApps: (Boolean) -> Unit,
    permissionsStatus: SystemPermissionsStatus,
    currentPinLength: Int,
    isBiometricEnabled: Boolean,
    onToggleBiometric: (Boolean) -> Unit,
    onVerifyPin: (String) -> Boolean,
    pinLockoutRemainingMillis: () -> Long,
    onChangePin: (currentPin: String, newPin: String) -> ChangePinResult,
    onLockAppNow: () -> Unit,
    onActivateDeviceAdmin: () -> Unit,
    onRequestDeactivateDeviceAdmin: () -> Unit,
    onOpenAlwaysOnVpnSettings: () -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestBatteryOptimizationExemption: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showChangePinDialog by remember { mutableStateOf(false) }
    val pinUpdatedMessage = stringResource(R.string.pin_updated)

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp)
            ) {
                ScreenHeader(title = stringResource(R.string.set_title))

                SettingsSection(stringResource(R.string.set_sec_general)) {
                    SettingRow(Icons.Outlined.Language, stringResource(R.string.set_language), null)
                    ChoiceRow(
                        options = listOf(
                            AppLanguage.BANGLA to stringResource(R.string.lang_bangla),
                            AppLanguage.ENGLISH to stringResource(R.string.lang_english)
                        ),
                        selected = currentLanguage,
                        onSelect = onSelectLanguage
                    )
                    SettingRow(Icons.Outlined.DarkMode, stringResource(R.string.set_theme), null)
                    ChoiceRow(
                        options = listOf(
                            ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                            ThemeMode.LIGHT to stringResource(R.string.theme_light),
                            ThemeMode.DARK to stringResource(R.string.theme_dark)
                        ),
                        selected = themeMode,
                        onSelect = onSelectTheme
                    )
                    Spacer(Modifier.height(8.dp))
                }

                SettingsSection(stringResource(R.string.set_sec_blocking)) {
                    SwitchSettingRow(
                        icon = Icons.Outlined.InstallMobile,
                        title = stringResource(R.string.set_auto_block),
                        subtitle = stringResource(R.string.set_auto_block_desc),
                        isChecked = isAutoBlockNewApps,
                        onCheckedChange = onToggleAutoBlockNewApps
                    )
                }

                SettingsSection(stringResource(R.string.set_sec_pin)) {
                    SettingRow(
                        icon = Icons.Outlined.LockReset,
                        title = stringResource(R.string.set_change_pin),
                        subtitle = stringResource(R.string.set_change_pin_desc, currentPinLength)
                    ) {
                        FilledTonalButton(onClick = { showChangePinDialog = true }) {
                            Text(stringResource(R.string.btn_change))
                        }
                    }
                    SwitchSettingRow(
                        icon = Icons.Outlined.Fingerprint,
                        title = stringResource(R.string.set_bio),
                        subtitle = stringResource(
                            if (permissionsStatus.isBiometricHardwareReady) R.string.set_bio_ok else R.string.set_bio_no
                        ),
                        isChecked = isBiometricEnabled && permissionsStatus.isBiometricHardwareReady,
                        isEnabled = permissionsStatus.isBiometricHardwareReady,
                        onCheckedChange = onToggleBiometric
                    )
                    SettingRow(
                        icon = Icons.Outlined.Lock,
                        title = stringResource(R.string.set_lock),
                        subtitle = stringResource(R.string.set_lock_desc)
                    ) {
                        FilledTonalButton(onClick = onLockAppNow) {
                            Text(stringResource(R.string.btn_lock))
                        }
                    }
                }

                SettingsSection(stringResource(R.string.set_sec_safety)) {
                    SwitchSettingRow(
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = stringResource(R.string.set_admin_title),
                        subtitle = stringResource(
                            if (permissionsStatus.isDeviceAdminActive) R.string.set_admin_on else R.string.set_admin_off
                        ),
                        isChecked = permissionsStatus.isDeviceAdminActive,
                        onCheckedChange = { enable ->
                            if (enable) onActivateDeviceAdmin() else onRequestDeactivateDeviceAdmin()
                        }
                    )
                    SettingRow(
                        icon = Icons.Outlined.VpnKey,
                        title = stringResource(R.string.set_vpn_title),
                        subtitle = stringResource(R.string.set_vpn_steps)
                    )
                    FilledTonalButton(
                        onClick = onOpenAlwaysOnVpnSettings,
                        modifier = Modifier.padding(start = 58.dp, bottom = 10.dp)
                    ) {
                        Text(stringResource(R.string.btn_open_vpn))
                    }
                }

                SettingsSection(stringResource(R.string.set_sec_bg)) {
                    PermissionRow(
                        Icons.Outlined.VpnLock, R.string.setup_vpn_title, R.string.setup_vpn_desc,
                        permissionsStatus.isVpnGranted, onRequestVpnPermission
                    )
                    PermissionRow(
                        Icons.Outlined.NotificationsActive, R.string.setup_notif_title, R.string.setup_notif_desc,
                        permissionsStatus.isNotificationsGranted, onOpenNotificationSettings
                    )
                    PermissionRow(
                        Icons.Outlined.AlarmOn, R.string.setup_alarm_title, R.string.setup_alarm_desc,
                        permissionsStatus.isExactAlarmGranted, onOpenExactAlarmSettings
                    )
                    PermissionRow(
                        Icons.Outlined.BatteryChargingFull, R.string.setup_battery_title, R.string.setup_battery_desc,
                        permissionsStatus.isBatteryUnrestricted, onRequestBatteryOptimizationExemption
                    )
                }

                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = stringResource(R.string.set_privacy),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.set_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            currentPinLength = currentPinLength,
            onVerifyCurrentPin = onVerifyPin,
            onChangePin = onChangePin,
            lockoutRemainingMillis = pinLockoutRemainingMillis,
            onDismiss = { showChangePinDialog = false },
            onPinChangedSuccess = {
                showChangePinDialog = false
                coroutineScope.launch { snackbarHostState.showSnackbar(pinUpdatedMessage) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { if (value != selected) onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp), content = content)
        }
    }
}

@Composable
private fun SwitchSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isEnabled: Boolean = true
) {
    SettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        modifier = Modifier.toggleable(
            value = isChecked,
            enabled = isEnabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        )
    ) {
        Switch(checked = isChecked, enabled = isEnabled, onCheckedChange = null)
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    titleRes: Int,
    descriptionRes: Int,
    isGranted: Boolean,
    onRequest: () -> Unit
) {
    SettingRow(icon, stringResource(titleRes), stringResource(descriptionRes)) {
        PermissionAction(isGranted, onRequest)
    }
}
