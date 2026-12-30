package com.shieldnet.firewall.data.model

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    /**
     * True for core/non-launchable system packages hidden unless "Show System Apps" is enabled.
     */
    val isSystemApp: Boolean,
    /**
     * True whenever ApplicationInfo.FLAG_SYSTEM is set (including preinstalled launchable apps).
     */
    val isPreinstalledRomApp: Boolean
)
