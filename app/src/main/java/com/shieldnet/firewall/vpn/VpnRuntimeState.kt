package com.shieldnet.firewall.vpn

data class VpnRuntimeState(
    val isTunnelActive: Boolean = false,
    val blockedAppCount: Int = 0,
    val activeScheduleNames: List<String> = emptyList()
)
