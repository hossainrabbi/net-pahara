package com.shieldnet.firewall.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.shieldnet.firewall.data.model.InstalledAppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class InstalledAppsRepository(
    context: Context,
    private val onPackagesChanged: (suspend () -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val iconCache = object : LruCache<String, ImageBitmap>(180) {}

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // An update sends REMOVED, ADDED and REPLACED; the last one is enough.
            if (intent?.action != Intent.ACTION_PACKAGE_REPLACED &&
                intent?.getBooleanExtra(Intent.EXTRA_REPLACING, false) == true
            ) {
                return
            }
            val changedPkg = intent?.data?.schemeSpecificPart
            if (!changedPkg.isNullOrBlank()) {
                synchronized(iconCache) {
                    iconCache.remove(changedPkg)
                }
            }
            repoScope.launch {
                refreshInstalledApps()
                onPackagesChanged?.invoke()
            }
        }
    }

    init {
        registerPackageObserver()
        repoScope.launch {
            refreshInstalledApps()
        }
    }

    private fun registerPackageObserver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            appContext,
            packageChangeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    suspend fun refreshInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            if (_installedApps.value.isEmpty()) {
                _isLoading.value = true
            }
            _isRefreshing.value = true
            val selfPackage = appContext.packageName
            val rawApplications = queryAllApplicationInfos()
            val launchablePackages = queryLaunchablePackages()

            val mapped = rawApplications
                .asSequence()
                .filter { it.packageName != selfPackage }
                .map { appInfo ->
                    val pkg = appInfo.packageName
                    val label = runCatching {
                        packageManager.getApplicationLabel(appInfo).toString().trim()
                    }.getOrDefault(pkg).ifBlank { pkg }

                    val hasSystemFlag = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val hasLauncherActivity = pkg in launchablePackages

                    val isCoreSystemOnly = hasSystemFlag && (
                        !hasLauncherActivity ||
                            pkg == "com.android.settings" ||
                            pkg == "com.android.systemui"
                        )

                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        isSystemApp = isCoreSystemOnly,
                        isPreinstalledRomApp = hasSystemFlag
                    )
                }
                .sortedWith(
                    compareBy<InstalledAppInfo> { it.appName.lowercase() }
                        .thenBy { it.packageName }
                )
                .toList()

            _installedApps.value = mapped
            _isLoading.value = false
            _isRefreshing.value = false
            mapped
        }
    }

    fun queryInstalledPackageNamesSnapshot(): Set<String> {
        return queryAllApplicationInfos()
            .asSequence()
            .map { it.packageName }
            .toSet()
    }

    /** Apps the user installed at or after [sinceEpochMillis]; updates do not count. */
    fun queryUserAppsInstalledSince(sinceEpochMillis: Long): List<String> = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getInstalledPackages(0)
            .filter { info ->
                val flags = info.applicationInfo?.flags ?: ApplicationInfo.FLAG_SYSTEM
                flags and ApplicationInfo.FLAG_SYSTEM == 0 && info.firstInstallTime >= sinceEpochMillis
            }
            .map { it.packageName }
    }.getOrDefault(emptyList())

    /** One query for all launcher apps instead of one system call per installed package. */
    private fun queryLaunchablePackages(): Set<String> = runCatching {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(launcherIntent, 0)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }
    }.getOrDefault(emptySet())

    private fun queryAllApplicationInfos(): List<ApplicationInfo> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledApplications(
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledApplications(0)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun cachedAppIcon(packageName: String): ImageBitmap? =
        synchronized(iconCache) { iconCache.get(packageName) }

    suspend fun loadAppIcon(packageName: String, sizePx: Int = 112): ImageBitmap? {
        synchronized(iconCache) {
            iconCache.get(packageName)?.let { return it }
        }
        return withContext(Dispatchers.Default) {
            runCatching {
                val drawable = packageManager.getApplicationIcon(packageName)
                val bitmap = drawable.toBitmap(
                    width = sizePx.coerceAtLeast(48),
                    height = sizePx.coerceAtLeast(48)
                )
                val imageBitmap = bitmap.asImageBitmap()
                synchronized(iconCache) {
                    iconCache.put(packageName, imageBitmap)
                }
                imageBitmap
            }.getOrNull()
        }
    }
}
