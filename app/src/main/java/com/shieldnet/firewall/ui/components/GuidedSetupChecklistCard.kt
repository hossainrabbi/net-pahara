package com.shieldnet.firewall.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.R
import com.shieldnet.firewall.util.SystemPermissionsStatus

/** Collapsible list of the permissions still missing. Callers hide it once all are granted. */
@Composable
fun GuidedSetupChecklistCard(
    status: SystemPermissionsStatus,
    onRequestVpnPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.setup_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(
                                R.string.setup_progress,
                                status.completedStepsCount,
                                status.totalStepsCount
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { status.completedStepsCount / status.totalStepsCount.toFloat() },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(14.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    SetupRow(
                        Icons.Outlined.VpnLock, R.string.setup_vpn_title, R.string.setup_vpn_desc,
                        status.isVpnGranted, onRequestVpnPermission
                    )
                    SetupRow(
                        Icons.Outlined.NotificationsActive, R.string.setup_notif_title, R.string.setup_notif_desc,
                        status.isNotificationsGranted, onRequestNotificationPermission
                    )
                    SetupRow(
                        Icons.Outlined.AlarmOn, R.string.setup_alarm_title, R.string.setup_alarm_desc,
                        status.isExactAlarmGranted, onRequestExactAlarmPermission
                    )
                    SetupRow(
                        Icons.Outlined.BatteryChargingFull, R.string.setup_battery_title, R.string.setup_battery_desc,
                        status.isBatteryUnrestricted, onRequestBatteryExemption
                    )
                    SetupRow(
                        Icons.Outlined.AdminPanelSettings, R.string.setup_admin_title, R.string.setup_admin_desc,
                        status.isDeviceAdminActive, onRequestDeviceAdmin
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupRow(
    icon: ImageVector,
    titleRes: Int,
    descriptionRes: Int,
    isGranted: Boolean,
    onFixClick: () -> Unit
) {
    SettingRow(
        icon = icon,
        title = stringResource(titleRes),
        subtitle = stringResource(descriptionRes),
        trailing = { PermissionAction(isGranted, onFixClick) }
    )
}

/** A check mark once granted, otherwise the button that opens the permission. */
@Composable
fun PermissionAction(isGranted: Boolean, onRequest: () -> Unit) {
    if (isGranted) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = stringResource(R.string.badge_done),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    } else {
        FilledTonalButton(onClick = onRequest) { Text(stringResource(R.string.btn_allow)) }
    }
}

@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
