package com.shieldnet.firewall.receiver

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.shieldnet.firewall.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FirewallDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        _isDeviceAdminEnabled.value = true
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return context.getString(R.string.device_admin_disable_warning)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        _isDeviceAdminEnabled.value = false
    }

    companion object {
        private val _isDeviceAdminEnabled = MutableStateFlow(false)
        val isDeviceAdminEnabled: StateFlow<Boolean> = _isDeviceAdminEnabled.asStateFlow()

        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, FirewallDeviceAdminReceiver::class.java)
        }

        fun refreshAdminStatus(context: Context): Boolean {
            val dpm = context.applicationContext.getSystemService(DevicePolicyManager::class.java)
            val active = dpm?.isAdminActive(getComponentName(context)) == true
            _isDeviceAdminEnabled.value = active
            return active
        }

        fun removeActiveAdmin(context: Context) {
            val dpm = context.applicationContext.getSystemService(DevicePolicyManager::class.java)
            runCatching {
                dpm?.removeActiveAdmin(getComponentName(context))
            }
            refreshAdminStatus(context)
        }
    }
}
