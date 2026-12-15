// Copyright (C) 2026 Emilie Roberts
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.hadrosaur.iguanodonlauncher.data

import android.app.Activity
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.AppEntry
import dev.hadrosaur.iguanodonlauncher.model.AppShortcutEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class IconWarmTarget(
    val packageName: String,
    val activityName: String,
    val label: String,
)

/**
 * Discovers all launchable Android apps across personal & work profiles via [LauncherApps],
 * listens to package install/uninstall/update callbacks with zero background polling,
 * queries dynamic/manifest App Shortcuts, and executes system launcher intents.
 */
class AppRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    val iconEngine: IconPackAndRasterEngine,
) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val pm: PackageManager = context.packageManager

    @Volatile
    var activeIconPackPackage: String? = null

    private val inFlightIconKeys = ConcurrentHashMap.newKeySet<String>()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _iconGeneration = MutableStateFlow(0)
    val iconGeneration: StateFlow<Int> = _iconGeneration.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
            if (!packageName.isNullOrBlank()) iconEngine.evictPackage(packageName)
            reloadAppsAsync()
        }

        override fun onPackageAdded(packageName: String?, user: UserHandle?) = reloadAppsAsync()

        override fun onPackageChanged(packageName: String?, user: UserHandle?) {
            if (!packageName.isNullOrBlank()) iconEngine.evictPackage(packageName)
            reloadAppsAsync()
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean,
        ) = reloadAppsAsync()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean,
        ) = reloadAppsAsync()
    }

    private var callbackRegistered = false

    fun startListening() {
        if (!callbackRegistered) {
            callbackRegistered = true
            runCatching { launcherApps.registerCallback(callback) }
        }
        reloadAppsAsync()
    }

    fun stopListening() {
        if (callbackRegistered) {
            callbackRegistered = false
            runCatching { launcherApps.unregisterCallback(callback) }
        }
    }

    private suspend fun bumpIconGenerationOnMain() {
        kotlinx.coroutines.withContext(Dispatchers.Main) {
            _iconGeneration.value = _iconGeneration.value + 1
        }
    }

    /**
     * Synchronously rasterizes [targets] into `memoryCache` + `diskCacheDir` (intended to be called on `Dispatchers.IO`).
     * Returns the count of targets that were newly loaded into `memoryCache`.
     */
    fun prewarmIconTargetsBlocking(
        targets: List<IconWarmTarget>,
        iconPackPackage: String? = activeIconPackPackage,
    ): Int {
        if (targets.isEmpty()) return 0
        iconEngine.setActiveIconPack(iconPackPackage)
        var newlyLoaded = 0
        for (t in targets) {
            if (t.packageName.isBlank()) continue
            val alreadyCached = iconEngine.hasMemoryCachedIcon(t.packageName, t.activityName, iconPackPackage)
            iconEngine.loadOrRasterizeIcon(
                packageName = t.packageName,
                activityName = t.activityName,
                label = t.label,
                iconPackPackage = iconPackPackage,
            )
            if (!alreadyCached) newlyLoaded++
        }
        return newlyLoaded
    }

    /**
     * Pre-warms workspace icons (Home Screen, Dock, and Folder previews) ahead of the full alphabetical
     * App Drawer scan, bumping [iconGeneration] as soon as the visible [priorityCount] slice finishes.
     */
    fun prewarmIconTargetsAsync(
        targets: List<IconWarmTarget>,
        priorityCount: Int = targets.size,
        iconPackPackage: String? = activeIconPackPackage,
    ) {
        if (targets.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val split = priorityCount.coerceIn(0, targets.size)
            val prioritySlice = targets.subList(0, split)
            val restSlice = targets.subList(split, targets.size)
            if (prewarmIconTargetsBlocking(prioritySlice, iconPackPackage) > 0) {
                bumpIconGenerationOnMain()
            }
            if (prewarmIconTargetsBlocking(restSlice, iconPackPackage) > 0) {
                bumpIconGenerationOnMain()
            }
        }
    }

    /**
     * Enqueues a deduplicated background rasterization for a single cache-missed icon (such as a restored
     * shortcut with a legacy activity name or a widget-only package) and bumps [iconGeneration] when ready.
     */
    fun requestIconLoadAsync(
        packageName: String,
        activityName: String,
        label: String,
        iconPackPackage: String? = activeIconPackPackage,
    ) {
        if (packageName.isBlank()) return
        if (iconEngine.hasMemoryCachedIcon(packageName, activityName, iconPackPackage)) return
        val cacheKey = IconPackAndRasterEngine.buildCacheKey(packageName, activityName, iconPackPackage)
        if (!inFlightIconKeys.add(cacheKey)) return
        scope.launch(Dispatchers.IO) {
            try {
                iconEngine.loadOrRasterizeIcon(
                    packageName = packageName,
                    activityName = activityName,
                    label = label,
                    iconPackPackage = iconPackPackage,
                )
                bumpIconGenerationOnMain()
            } finally {
                inFlightIconKeys.remove(cacheKey)
            }
        }
    }

    fun reloadAppsAsync(iconPackPackage: String? = activeIconPackPackage) {
        scope.launch(Dispatchers.IO) {
            val loaded = queryAllLaunchableApps()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _apps.value = loaded
            }
            // Pre-warm RGBA8888 icon cache in the background so Vulkan atlas frames never stall,
            // publishing progressive generation bumps so icons appear immediately on large libraries.
            var newlyLoadedSinceBump = 0
            for (app in loaded) {
                val alreadyCached = iconEngine.hasMemoryCachedIcon(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    iconPackPackage = iconPackPackage,
                )
                iconEngine.loadOrRasterizeIcon(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    iconPackPackage = iconPackPackage,
                )
                if (!alreadyCached) {
                    newlyLoadedSinceBump++
                    if (newlyLoadedSinceBump >= 24) {
                        newlyLoadedSinceBump = 0
                        bumpIconGenerationOnMain()
                    }
                }
            }
            bumpIconGenerationOnMain()
        }
    }

    fun refreshIconsForPack(
        iconPackPackage: String?,
        priorityTargets: List<IconWarmTarget> = emptyList(),
    ) {
        activeIconPackPackage = iconPackPackage
        scope.launch(Dispatchers.IO) {
            iconEngine.setActiveIconPack(iconPackPackage)
            if (prewarmIconTargetsBlocking(priorityTargets, iconPackPackage) > 0) {
                bumpIconGenerationOnMain()
            }
            var newlyLoadedSinceBump = 0
            for (app in _apps.value) {
                val alreadyCached = iconEngine.hasMemoryCachedIcon(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    iconPackPackage = iconPackPackage,
                )
                iconEngine.loadOrRasterizeIcon(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    iconPackPackage = iconPackPackage,
                )
                if (!alreadyCached) {
                    newlyLoadedSinceBump++
                    if (newlyLoadedSinceBump >= 24) {
                        newlyLoadedSinceBump = 0
                        bumpIconGenerationOnMain()
                    }
                }
            }
            bumpIconGenerationOnMain()
        }
    }

    private fun queryAllLaunchableApps(): List<AppEntry> {
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(Process.myUserHandle()))
        val entries = ArrayList<AppEntry>(128)
        val seenKeys = HashSet<String>()
        val myUser = Process.myUserHandle()

        for (profile in profiles) {
            val serial = runCatching { userManager.getSerialNumberForUser(profile) }.getOrDefault(0L)
            // Any profile other than the launcher's own user is a Work (managed) profile on standard
            // Android; Android 15+ Private Space is reported separately and excluded from "Work".
            val isWork = profile != myUser && !isPrivateSpaceProfile(profile)
            val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
            for (info in activities) {
                val pkg = info.applicationInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                val cls = info.componentName?.className ?: ""
                val key = "$pkg/$cls:$serial"
                if (!seenKeys.add(key)) continue
                val appInfo = info.applicationInfo
                val label = runCatching { info.label?.toString()?.trim() }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?: pkg.substringAfterLast('.')
                val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val category = classifyAppCategory(pkg, label, appInfo)
                entries.add(
                    AppEntry(
                        packageName = pkg,
                        activityName = cls,
                        userSerial = serial,
                        label = label,
                        category = category,
                        isSystemApp = isSys,
                        installTimeMs = info.firstInstallTime,
                        isWorkProfile = isWork,
                    ),
                )
            }
        }
        return entries.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    private fun isPrivateSpaceProfile(profile: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < 35) return false
        return runCatching {
            launcherApps.getLauncherUserInfo(profile)?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE
        }.getOrDefault(false)
    }

    private fun classifyAppCategory(
        packageName: String,
        label: String,
        appInfo: ApplicationInfo,
    ): AppCategory {
        when (appInfo.category) {
            ApplicationInfo.CATEGORY_GAME -> return AppCategory.Games
            ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.Social
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE,
            -> return AppCategory.Media
            ApplicationInfo.CATEGORY_PRODUCTIVITY,
            ApplicationInfo.CATEGORY_NEWS,
            -> return AppCategory.Productivity
        }
        val lower = "${packageName.lowercase()} ${label.lowercase()}"
        return when {
            lower.contains("message") || lower.contains("chat") || lower.contains("dialer") ||
                lower.contains("phone") || lower.contains("mail") || lower.contains("social") ||
                lower.contains("whatsapp") || lower.contains("telegram") || lower.contains("signal") ||
                lower.contains("contact") -> AppCategory.Social
            lower.contains("music") || lower.contains("photo") || lower.contains("camera") ||
                lower.contains("youtube") || lower.contains("video") || lower.contains("gallery") ||
                lower.contains("spotify") || lower.contains("podcast") -> AppCategory.Media
            lower.contains("calendar") || lower.contains("docs") || lower.contains("drive") ||
                lower.contains("notes") || lower.contains("keep") || lower.contains("files") ||
                lower.contains("chrome") || lower.contains("browser") -> AppCategory.Productivity
            lower.contains("game") -> AppCategory.Games
            else -> AppCategory.Utilities
        }
    }

    fun queryAppShortcuts(packageName: String, userSerial: Long = 0L): List<AppShortcutEntry> {
        return runCatching {
            val user = userManager.getUserForSerialNumber(userSerial) ?: Process.myUserHandle()
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
                )
            }
            launcherApps.getShortcuts(query, user)
                ?.filter { it.isEnabled }
                ?.sortedBy { it.rank }
                ?.take(5)
                ?.map { sc ->
                    AppShortcutEntry(
                        id = sc.id,
                        packageName = sc.`package`,
                        label = (sc.shortLabel ?: sc.longLabel ?: sc.id).toString(),
                        userSerial = userSerial,
                    )
                }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(shortcut: AppShortcutEntry) {
        runCatching {
            val user = userManager.getUserForSerialNumber(shortcut.userSerial) ?: Process.myUserHandle()
            launcherApps.startShortcut(shortcut.packageName, shortcut.id, null, null, user)
        }
    }

    fun launchApp(packageName: String, activityName: String, userSerial: Long = 0L): Boolean {
        val user = runCatching { userManager.getUserForSerialNumber(userSerial) }.getOrNull()
            ?: Process.myUserHandle()
        val opts = runCatching {
            ActivityOptions.makeBasic().toBundle()
        }.getOrNull()

        if (activityName.isNotBlank()) {
            val cn = ComponentName(packageName, activityName)
            val started = runCatching {
                launcherApps.startMainActivity(cn, user, null, opts)
                true
            }.getOrDefault(false)
            if (started) return true
        }

        val fallback = pm.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        } ?: return false
        return runCatching {
            context.startActivity(fallback, opts)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openWallpaperPicker() {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Choose Wallpaper").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openWebSearch(query: String) {
        val trimmed = query.trim()
        val intent = if (trimmed.isEmpty()) {
            Intent(Intent.ACTION_WEB_SEARCH).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        } else {
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(trimmed)}"),
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        runCatching { context.startActivity(intent) }
    }

    fun isDefaultHomeLauncher(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return rm.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun createDefaultHomeRoleIntent(activity: Activity): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = activity.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                return rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }
}
