package com.shieldnet.firewall

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shieldnet.firewall.ui.FirewallAppRoot
import com.shieldnet.firewall.ui.theme.ShieldNetTheme
import com.shieldnet.firewall.util.AppLanguage
import com.shieldnet.firewall.util.AppThemeMode
import com.shieldnet.firewall.util.ThemeMode

class MainActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as FirewallApplication).container

        setContent {
            val themeMode by AppThemeMode.modeFlow.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                val barStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            ShieldNetTheme(darkTheme = isDark) {
                FirewallAppRoot(
                    activity = this,
                    appContainer = appContainer
                )
            }
        }
    }
}
