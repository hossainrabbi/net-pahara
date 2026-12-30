package com.shieldnet.firewall.data.model

import com.shieldnet.firewall.data.local.entity.ScheduleWithApps

data class EffectiveFirewallSnapshot(
    val isMasterEnabled: Boolean,
    val fixedBlockedPackages: Set<String>,
    val activeSchedules: List<ScheduleWithApps>,
    val activeScheduledPackages: Set<String>,
    /**
     * Union of fixedBlockedPackages and activeScheduledPackages (intersected with installed apps
     * and guaranteed never to contain our own firewall app package). When master protection is
     * disabled, this set is empty.
     */
    val effectiveBlockedPackages: Set<String>
)
