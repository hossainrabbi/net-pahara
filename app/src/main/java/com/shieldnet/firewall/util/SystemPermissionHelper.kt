package com.shieldnet.firewall.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.shieldnet.firewall.R
import com.shieldnet.firewall.receiver.FirewallDeviceAdminReceiver

data class SystemPermissionsStatus(
    val isVpnGranted: Boolean = false,
    val isNotificationsGranted: Boolean = true,
    val isExactAlarmGranted: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val isBiometricHardwareReady: Boolean = false
) {
    val completedStepsCount: Int
        get() = listOf(
            isVpnGranted,
            isNotificationsGranted,
            isExactAlarmGranted,
            isBatteryUnrestricted,
            isDeviceAdminActive
        ).count { it }

    val totalStepsCount: Int = 5

    val isAllRecommendedComplete: Boolean
        get() = completedStepsCount == totalStepsCount
}

object SystemPermissionHelper {

    fun queryPermissionsStatus(context: Context): SystemPermissionsStatus {
        val appContext = context.applicationContext
        return SystemPermissionsStatus(
            isVpnGranted = isVpnPermissionGranted(appContext),
            isNotificationsGranted = isNotificationPermissionGranted(appContext),
            isExactAlarmGranted = isExactAlarmPermissionGranted(appContext),
            isBatteryUnrestricted = isIgnoringBatteryOptimizations(appContext),
            isDeviceAdminActive = FirewallDeviceAdminReceiver.refreshAdminStatus(appContext),
            isBiometricHardwareReady = isBiometricReady(appContext)
        )
    }

    fun isVpnPermissionGranted(context: Context): Boolean {
        return runCatching { VpnService.prepare(context.applicationContext) == null }
            .getOrDefault(false)
    }

    fun prepareVpnPermissionIntent(context: Context): Intent? {
        return runCatching { VpnService.prepare(context.applicationContext) }
            .getOrNull()
    }

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isExactAlarmPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        return pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    fun isBiometricReady(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun buildAddDeviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                FirewallDeviceAdminReceiver.getComponentName(context)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_description)
            )
        }
    }

    @SuppressLint("BatteryLife")
    fun buildRequestIgnoreBatteryOptimizationsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            "package:${context.packageName}".toUri()
        )
    }

    fun buildIgnoreBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                "package:${context.packageName}".toUri()
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
        }
    }

    fun buildAlwaysOnVpnSettingsIntent(): Intent {
        return Intent(Settings.ACTION_VPN_SETTINGS)
    }

    fun buildAppNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }

    fun launchIntentSafely(context: Context, primary: Intent, fallback: Intent? = null) {
        val launched = runCatching {
            context.startActivity(primary)
            true
        }.getOrDefault(false)

        if (!launched && fallback != null) {
            runCatching { context.startActivity(fallback) }
        }
    }
}
