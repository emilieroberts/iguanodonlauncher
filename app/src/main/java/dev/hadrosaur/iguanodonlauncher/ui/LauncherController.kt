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

package dev.hadrosaur.iguanodonlauncher.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hadrosaur.iguanodonlauncher.badges.LauncherBadgeStore
import dev.hadrosaur.iguanodonlauncher.data.AppRepository
import dev.hadrosaur.iguanodonlauncher.data.IconWarmTarget
import dev.hadrosaur.iguanodonlauncher.data.LauncherJsonCodec
import dev.hadrosaur.iguanodonlauncher.data.LauncherStorage
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.AppEntry
import dev.hadrosaur.iguanodonlauncher.model.AppShortcutEntry
import dev.hadrosaur.iguanodonlauncher.model.BackdropMode
import dev.hadrosaur.iguanodonlauncher.model.DockItem
import dev.hadrosaur.iguanodonlauncher.model.DrawerProfileTab
import dev.hadrosaur.iguanodonlauncher.model.FolderMember
import dev.hadrosaur.iguanodonlauncher.model.GestureAction
import dev.hadrosaur.iguanodonlauncher.model.GestureType
import dev.hadrosaur.iguanodonlauncher.model.GlobalShaderMode
import dev.hadrosaur.iguanodonlauncher.model.GridPlacementSolver
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.HomeItemBounds
import dev.hadrosaur.iguanodonlauncher.model.IconEffectPreset
import dev.hadrosaur.iguanodonlauncher.model.InstalledIconPack
import dev.hadrosaur.iguanodonlauncher.model.LauncherBackupPayload
import dev.hadrosaur.iguanodonlauncher.model.LauncherSettings
import dev.hadrosaur.iguanodonlauncher.model.RgbaIconBitmap
import dev.hadrosaur.iguanodonlauncher.model.WidgetResizeCorner
import dev.hadrosaur.iguanodonlauncher.model.computeFreeformCornerResizedBounds
import dev.hadrosaur.iguanodonlauncher.model.resolveHomeItemLocalBounds
import dev.hadrosaur.iguanodonlauncher.power.AtAGlanceStatus
import dev.hadrosaur.iguanodonlauncher.widgets.WidgetProviderCatalogItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

sealed class OverlayState {
    data object None : OverlayState()
    data object AppDrawer : OverlayState()
    data object UniversalSearch : OverlayState()
    data object HomeOptionsMenu : OverlayState()
    data object WidgetPicker : OverlayState()
    data class WidgetResizer(val widgetItemId: String) : OverlayState()
    data class OpenFolder(val folderId: String, val isDockFolder: Boolean = false) : OverlayState()
    data class AppContextPopup(
        val app: AppEntry,
        val shortcuts: List<AppShortcutEntry>,
        val sourceHomeItemId: String? = null,
        val sourceDockItemId: String? = null,
    ) : OverlayState()
    data class FolderPickerForApp(
        val app: AppEntry,
        val sourceHomeItemId: String? = null,
    ) : OverlayState()
    data class RenameAppDialog(val app: AppEntry, val currentLabel: String) : OverlayState()
    data class SettingsStudio(val tabIndex: Int = 0) : OverlayState()
}

enum class SettingsTab(val title: String) {
    Visuals("Visuals & Glass"),
    HomeAndDock("Home & Transitions"),
    DrawerAndFolders("Drawer & Folders"),
    GesturesAndBadges("Gestures & Badges"),
    PowerAndBackup("Power & Backup"),
}

sealed class DragPayload {
    abstract val sourceId: String
    data class HomeItemPayload(val item: HomeItem) : DragPayload() {
        override val sourceId: String get() = item.id
    }
    data class DockAppPayload(val item: DockItem.DockAppItem) : DragPayload() {
        override val sourceId: String get() = item.id
    }
}

data class ActiveDragSession(
    val payload: DragPayload,
    val startLogicalX: Float,
    val startLogicalY: Float,
    val currentLogicalX: Float,
    val currentLogicalY: Float,
    val grabOffsetXDp: Float,
    val grabOffsetYDp: Float,
    val itemWidthDp: Float,
    val itemHeightDp: Float,
    val hasMovedPastSlop: Boolean = false,
)

/**
 * Live 120Hz freeform corner-drag resize of a placed Android AppWidget (opposite corner stays anchored).
 */
data class WidgetCornerResizeSession(
    val widgetItemId: String,
    val corner: WidgetResizeCorner,
    val originalItem: HomeItem.WidgetItem,
    val startBounds: HomeItemBounds,
    val startLogicalX: Float,
    val startLogicalY: Float,
    val currentBounds: HomeItemBounds,
)

/**
 * Central state, persistence, gesture & 120Hz page-transition controller for `IguanodonLauncher`.
 */
@Stable
class LauncherController(
    private val scope: CoroutineScope,
    val repository: AppRepository,
    private val storage: LauncherStorage,
    private val onSettingsApplied: (LauncherSettings) -> Unit,
    private val onBoostRenderBurst: (durationMs: Long) -> Unit,
    private val onRequestSystemAction: (SystemActionRequest) -> Unit,
    private val onWorkspaceViewportChanged: () -> Unit = {},
) {
    sealed class SystemActionRequest {
        data class ExpandShade(val quickSettings: Boolean) : SystemActionRequest()
        data object RequestDefaultHomeRole : SystemActionRequest()
        data object ExportBackupJson : SystemActionRequest()
        data object ImportBackupJson : SystemActionRequest()
        data class PickOrBindWidget(val catalogItem: WidgetProviderCatalogItem) : SystemActionRequest()
        data class RemoveBoundWidget(val appWidgetId: Int) : SystemActionRequest()
        data class HapticTick(val heavy: Boolean = false) : SystemActionRequest()
    }

    var settings by mutableStateOf(LauncherSettings())
        private set
    var homeItems by mutableStateOf<List<HomeItem>>(emptyList())
        private set
    var dockItems by mutableStateOf<List<DockItem>>(emptyList())
        private set

    var allApps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var iconGeneration by mutableIntStateOf(0)
        private set
    var installedIconPacks by mutableStateOf<List<InstalledIconPack>>(emptyList())
        private set
    var widgetCatalog by mutableStateOf<List<WidgetProviderCatalogItem>>(emptyList())
    var badgeCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var notificationAccessGranted by mutableStateOf(false)
    var isDefaultHome by mutableStateOf(false)
    var glanceStatus by mutableStateOf(AtAGlanceStatus())
        private set

    // Multi-page Home, Dock & Paged Drawer navigation state
    var activeHomePage by mutableIntStateOf(settings.defaultHomePage.coerceIn(0, (settings.pageCount - 1).coerceAtLeast(0)))
        private set
    private var _continuousHomePage by mutableFloatStateOf(activeHomePage.toFloat())
    var continuousHomePage: Float
        get() = _continuousHomePage
        private set(value) {
            _continuousHomePage = value
            onWorkspaceViewportChanged()
        }
    var activeDockPage by mutableIntStateOf(0)
        private set
    var activeDrawerPage by mutableIntStateOf(0)

    // App Drawer & Universal Search filters
    private var _overlayState by mutableStateOf<OverlayState>(OverlayState.None)
    var overlayState: OverlayState
        get() = _overlayState
        private set(value) {
            _overlayState = value
            onWorkspaceViewportChanged()
        }
    var drawerCategory by mutableStateOf(AppCategory.All)
    var drawerProfileTab by mutableStateOf(DrawerProfileTab.Personal)
    var drawerSearchQuery by mutableStateOf("")
    var universalSearchQuery by mutableStateOf("")
    var drawerLetterFilter by mutableStateOf<Char?>(null)
    var statusBannerMessage by mutableStateOf<String?>(null)
        private set

    // Screen geometry cached from Vulkan logical viewport for AppWidget overlay & freeform drag sync
    var gridBoundsLogical by mutableStateOf(FloatArray(4) { 0f }) // [left, top, width, height]
    var dockBoundsLogical by mutableStateOf(FloatArray(4) { 0f }) // [left, top, width, height]
    var viewportSizeLogical by mutableStateOf(FloatArray(2) { 0f }) // [vw, vh]

    // Live 120Hz Freeform & Grid Drag-and-Drop state
    var activeDrag by mutableStateOf<ActiveDragSession?>(null)
        private set
    // Live 120Hz freeform widget corner-drag resize state
    var activeWidgetResize by mutableStateOf<WidgetCornerResizeSession?>(null)
        private set
    private var dragEdgeFlipJob: Job? = null
    private var dragEdgeFlipDir: Int = 0

    private var saveDebounceJob: Job? = null
    private var pageAnimJob: Job? = null
    private var bannerClearJob: Job? = null
    private var workspaceInitialized = false

    init {
        val saved = storage.loadWorkspaceOrNull()
        if (saved != null) {
            var migratedSettings = saved.settings
            if (saved.schemaVersion < 2) {
                migratedSettings = migratedSettings.copy(
                    screenTransition = dev.hadrosaur.iguanodonlauncher.model.ScreenTransitionEffect.Cube3D,
                )
            }
            if (saved.schemaVersion < 3) {
                migratedSettings = migratedSettings.copy(glowIntensity = 0.45f)
            }
            if (saved.schemaVersion < 4) {
                // Border glow & icon shader intensities were a single shared slider before v4:
                // keep the user's current icon look by seeding the new icon slider from it.
                migratedSettings = migratedSettings.copy(iconEffectIntensity = migratedSettings.glowIntensity)
            }
            if (saved.schemaVersion < 5) {
                // Prior to v5, HomeButtonOnHome defaulted to UniversalSearch ("Search apps, tools, or web...").
                // Default to off (None) unless explicitly re-enabled by the user.
                val updatedBindings = if (migratedSettings.gestureBindings[GestureType.HomeButtonOnHome] == GestureAction.UniversalSearch) {
                    migratedSettings.gestureBindings + (GestureType.HomeButtonOnHome to GestureAction.None)
                } else {
                    migratedSettings.gestureBindings
                }
                migratedSettings = migratedSettings.copy(
                    showSearchOnHomeButton = false,
                    gestureBindings = updatedBindings,
                )
            }
            if (saved.schemaVersion < 6) {
                migratedSettings = migratedSettings.seedPerModeShaderConfigs()
            }
            if (saved.schemaVersion < 7) {
                migratedSettings = migratedSettings.migratePreV7FrostRange()
            }
            settings = migratedSettings
            repository.activeIconPackPackage = migratedSettings.selectedIconPackPackage
            homeItems = saved.homeItems
            dockItems = saved.dockItems
            activeHomePage = migratedSettings.defaultHomePage.coerceIn(0, (migratedSettings.pageCount - 1).coerceAtLeast(0))
            _continuousHomePage = activeHomePage.toFloat()
            workspaceInitialized = true
            prewarmCurrentWorkspaceIcons()
            if (saved.schemaVersion < 7) {
                persistWorkspaceDebounced()
            }
        }

        scope.launch {
            repository.apps.collect { loadedApps ->
                allApps = loadedApps
                if (!workspaceInitialized && loadedApps.isNotEmpty()) {
                    workspaceInitialized = true
                    val seeded = storage.buildInitialPixel11Workspace(loadedApps, settings)
                    val initialHomePage = settings.defaultHomePage.coerceIn(0, (settings.pageCount - 1).coerceAtLeast(0))
                    val (targets, _) = collectWorkspaceIconTargets(
                        home = seeded.homeItems,
                        dock = seeded.dockItems,
                        targetHomePage = initialHomePage,
                        targetDockPage = activeDockPage,
                        appsSnapshot = loadedApps,
                    )
                    // Pre-rasterize initial workspace icons off the main thread before mounting homeItems/dockItems
                    // so first launch renders real app icons immediately on its very first frame.
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        repository.prewarmIconTargetsBlocking(targets, settings.selectedIconPackPackage)
                    }
                    homeItems = seeded.homeItems
                    dockItems = seeded.dockItems
                    onBoostRenderBurst(240L)
                    persistWorkspaceDebounced()
                }
            }
        }
        scope.launch {
            repository.iconGeneration.collect { gen ->
                if (iconGeneration != gen) {
                    iconGeneration = gen
                    onBoostRenderBurst(180L)
                }
            }
        }
        scope.launch {
            LauncherBadgeStore.countsByPackage.collect { map ->
                badgeCounts = map
            }
        }
        scope.launch(Dispatchers.IO) {
            val packs = repository.iconEngine.discoverInstalledIconPacks()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                installedIconPacks = packs
            }
        }
    }

    fun updateGlanceStatus(status: AtAGlanceStatus) {
        glanceStatus = status
    }

    fun showToastBanner(msg: String) {
        statusBannerMessage = msg
        bannerClearJob?.cancel()
        bannerClearJob = scope.launch {
            delay(2_600L)
            if (statusBannerMessage == msg) {
                statusBannerMessage = null
            }
        }
    }

    fun resolveApp(packageName: String, activityName: String, userSerial: Long = -1L): AppEntry? {
        if (userSerial >= 0L) {
            allApps.firstOrNull {
                it.userSerial == userSerial && it.packageName == packageName &&
                    (activityName.isBlank() || it.activityName == activityName)
            }?.let { return it }
            allApps.firstOrNull { it.userSerial == userSerial && it.packageName == packageName }?.let { return it }
        }
        return allApps.firstOrNull {
            it.packageName == packageName && (activityName.isBlank() || it.activityName == activityName)
        } ?: allApps.firstOrNull { it.packageName == packageName }
    }

    fun displayLabelFor(packageName: String, activityName: String, fallback: String): String {
        val compKey = "$packageName/$activityName"
        return settings.customAppLabels[compKey]
            ?: settings.customAppLabels[packageName]
            ?: fallback
    }

    private fun collectWorkspaceIconTargets(
        home: List<HomeItem> = homeItems,
        dock: List<DockItem> = dockItems,
        targetHomePage: Int = activeHomePage,
        targetDockPage: Int = activeDockPage,
        appsSnapshot: List<AppEntry> = allApps,
    ): Pair<List<IconWarmTarget>, Int> {
        val seen = HashSet<String>()
        val ordered = ArrayList<IconWarmTarget>(64)

        fun resolveFallbackLabel(pkg: String, act: String, custom: String?): String {
            if (!custom.isNullOrBlank()) return custom
            val match = appsSnapshot.firstOrNull {
                it.packageName == pkg && (act.isBlank() || it.activityName == act)
            } ?: appsSnapshot.firstOrNull { it.packageName == pkg }
            return displayLabelFor(pkg, act, match?.label ?: pkg.substringAfterLast('.').ifBlank { "A" })
        }

        fun addTarget(pkg: String, act: String, customLabel: String? = null) {
            if (pkg.isBlank()) return
            if (seen.add("$pkg/$act")) {
                ordered.add(IconWarmTarget(pkg, act, resolveFallbackLabel(pkg, act, customLabel)))
            }
        }

        fun addDockItem(di: DockItem) {
            when (di) {
                is DockItem.DockAppItem -> addTarget(di.packageName, di.activityName, di.customLabel)
                is DockItem.DockFolderItem -> di.members.forEach { m -> addTarget(m.packageName, m.activityName, m.customLabel) }
            }
        }

        fun addHomeItem(hi: HomeItem) {
            when (hi) {
                is HomeItem.AppShortcutItem -> addTarget(hi.packageName, hi.activityName, hi.customLabel)
                is HomeItem.FolderItem -> hi.members.forEach { m -> addTarget(m.packageName, m.activityName, m.customLabel) }
                is HomeItem.WidgetItem -> {}
            }
        }

        // 1. Visible dock page + visible home page first
        dock.filter { it.dockPage == targetDockPage }.forEach(::addDockItem)
        home.filter { it.page == targetHomePage }.forEach(::addHomeItem)
        val priorityCount = ordered.size

        // 2. Remaining dock & home pages (nearest pages first)
        dock.filter { it.dockPage != targetDockPage }.forEach(::addDockItem)
        home.filter { it.page != targetHomePage }
            .sortedBy { abs(it.page - targetHomePage) }
            .forEach(::addHomeItem)

        return ordered to priorityCount
    }

    private fun prewarmCurrentWorkspaceIcons() {
        val (targets, priorityCount) = collectWorkspaceIconTargets()
        repository.prewarmIconTargetsAsync(
            targets = targets,
            priorityCount = priorityCount,
            iconPackPackage = settings.selectedIconPackPackage,
        )
    }

    fun getIconBitmap(packageName: String, activityName: String, label: String): RgbaIconBitmap {
        // Touching iconGeneration ensures Compose recomposes once background RGBA icon pre-warming completes
        @Suppress("UNUSED_VARIABLE")
        val gen = iconGeneration
        val bmp = repository.iconEngine.getCachedIconOrPlaceholder(
            packageName = packageName,
            activityName = activityName,
            label = label,
            iconPackPackage = settings.selectedIconPackPackage,
        )
        if (bmp.isPlaceholder && packageName.isNotBlank()) {
            repository.requestIconLoadAsync(
                packageName = packageName,
                activityName = activityName,
                label = label,
                iconPackPackage = settings.selectedIconPackPackage,
            )
        }
        return bmp
    }

    fun badgeCountFor(packageName: String): Int {
        if (!settings.badgesEnabled) return 0
        return badgeCounts[packageName] ?: 0
    }

    // ========================================================================
    // 120Hz Continuous Page Drag & Animated Screen Transitions
    // ========================================================================

    fun onHorizontalPageDrag(deltaPages: Float) {
        pageAnimJob?.cancel()
        val maxPage = (settings.pageCount - 1).coerceAtLeast(0).toFloat()
        // Rubber-band overscroll resistance at page 0 and maxPage
        val raw = continuousHomePage + deltaPages
        continuousHomePage = when {
            raw < 0f -> (raw * 0.28f).coerceAtLeast(-0.32f)
            raw > maxPage -> (maxPage + (raw - maxPage) * 0.28f).coerceAtMost(maxPage + 0.32f)
            else -> raw
        }
    }

    fun onHorizontalPageDragSettled(velocityPagesPerSec: Float) {
        val maxIdx = (settings.pageCount - 1).coerceAtLeast(0)
        val projected = continuousHomePage + (velocityPagesPerSec * 0.18f).coerceIn(-0.85f, 0.85f)
        val target = projected.roundToInt().coerceIn(0, maxIdx)
        animateToHomePage(target)
    }

    fun animateToHomePage(targetPage: Int) {
        val clamped = targetPage.coerceIn(0, (settings.pageCount - 1).coerceAtLeast(0))
        if (clamped != activeHomePage) {
            onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
        }
        activeHomePage = clamped
        val start = continuousHomePage
        val dist = abs(clamped.toFloat() - start)
        if (dist < 0.005f) {
            continuousHomePage = clamped.toFloat()
            return
        }
        val speed = settings.animationSpeedMultiplier.coerceIn(0.35f, 2.5f)
        val durationMs = ((260f + 90f * dist) / speed).toLong().coerceIn(110L, 650L)
        onBoostRenderBurst(durationMs + 80L)

        pageAnimJob?.cancel()
        pageAnimJob = scope.launch {
            val t0 = System.nanoTime()
            val durNanos = durationMs * 1_000_000L
            while (true) {
                val elapsed = System.nanoTime() - t0
                if (elapsed >= durNanos) break
                val u = (elapsed.toFloat() / durNanos.toFloat()).coerceIn(0f, 1f)
                // Quintic ease-out for silky 120Hz deceleration
                val inv = 1f - u
                val eased = 1f - (inv * inv * inv * inv)
                continuousHomePage = start + (clamped.toFloat() - start) * eased
                delay(8L)
            }
            continuousHomePage = clamped.toFloat()
        }
    }

    /**
     * Triggers a live visual preview sweep of the selected [LauncherSettings.screenTransition]
     * right after closing or previewing from Settings!
     */
    fun previewScreenTransitionNow() {
        overlayState = OverlayState.None
        if (settings.pageCount < 2) {
            updateSettings { it.copy(pageCount = 2) }
        }
        val next = if (activeHomePage + 1 < settings.pageCount) activeHomePage + 1 else (activeHomePage - 1).coerceAtLeast(0)
        continuousHomePage = activeHomePage.toFloat()
        animateToHomePage(next)
    }

    fun cycleDockPage() {
        val pages = settings.dockPages.coerceAtLeast(1)
        activeDockPage = (activeDockPage + 1) % pages
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
        onBoostRenderBurst(240L)
    }

    fun stepDrawerPage(delta: Int, totalPages: Int) {
        if (totalPages <= 0) return
        activeDrawerPage = (activeDrawerPage + delta).coerceIn(0, totalPages - 1)
        onBoostRenderBurst(240L)
    }

    // ========================================================================
    // Gestures, Back Navigation & App / Folder Launching
    // ========================================================================

    fun handleHomeGesture(
        gesture: GestureType,
        startLogicalX: Float = 0f,
        startLogicalY: Float = 0f,
    ) {
        // Swipe-Up directly over a Folder with `swipeUpOpensFirstApp` launches its 1st app!
        if (gesture == GestureType.SwipeUp) {
            val hitFolder = findFolderAtLogicalPoint(startLogicalX, startLogicalY)
            if (hitFolder != null && hitFolder.swipeUpOpensFirstApp && hitFolder.members.isNotEmpty()) {
                val first = hitFolder.members.first()
                onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
                repository.launchApp(first.packageName, first.activityName)
                return
            }
        }

        val action = settings.gestureBindings[gesture] ?: GestureAction.None
        executeGestureAction(action)
    }

    private fun findFolderAtLogicalPoint(lx: Float, ly: Float): HomeItem.FolderItem? {
        val gLeft = gridBoundsLogical[0]
        val gTop = gridBoundsLogical[1]
        val gW = gridBoundsLogical[2]
        val gH = gridBoundsLogical[3]
        if (gW <= 10f || gH <= 10f) return null
        if (lx !in gLeft..(gLeft + gW) || ly !in gTop..(gTop + gH)) return null
        val localX = lx - gLeft
        val localY = ly - gTop
        return homeItems.filterIsInstance<HomeItem.FolderItem>()
            .asReversed()
            .firstOrNull { folder ->
                if (folder.page != activeHomePage) return@firstOrNull false
                val b = resolveHomeItemLocalBounds(
                    item = folder,
                    gridWidthDp = gW,
                    gridHeightDp = gH,
                    rows = settings.homeRows,
                    cols = settings.homeCols,
                    freeformEnabled = settings.freeformPlacement,
                )
                localX in b.xDp..(b.xDp + b.widthDp) && localY in b.yDp..(b.yDp + b.heightDp)
            }
    }

    /**
     * Returns `true` only when `(lx, ly)` falls inside unoccupied space of the active Home Canvas
     * (excluding the Top Search Bar, Page Indicator Dots, Dock, App Icons, Folders, and Widgets).
     */
    fun isEmptyHomeGridPoint(lx: Float, ly: Float): Boolean {
        val gLeft = gridBoundsLogical[0]
        val gTop = gridBoundsLogical[1]
        val gW = gridBoundsLogical[2]
        val gH = gridBoundsLogical[3]
        if (gW <= 10f || gH <= 10f) return false
        if (lx !in gLeft..(gLeft + gW) || ly !in gTop..(gTop + gH)) return false
        val localX = lx - gLeft
        val localY = ly - gTop
        return homeItems.none { item ->
            if (item.page != activeHomePage) return@none false
            val b = resolveHomeItemLocalBounds(
                item = item,
                gridWidthDp = gW,
                gridHeightDp = gH,
                rows = settings.homeRows,
                cols = settings.homeCols,
                freeformEnabled = settings.freeformPlacement,
            )
            localX in b.xDp..(b.xDp + b.widthDp) && localY in b.yDp..(b.yDp + b.heightDp)
        }
    }

    // ========================================================================
    // 120Hz Freeform & Grid Touch Drag-and-Drop (Icons, Folders, Dock & Widgets)
    // ========================================================================

    private data class ResolvedGrabCandidate(
        val payload: DragPayload,
        val worldLeftDp: Float,
        val worldTopDp: Float,
        val widthDp: Float,
        val heightDp: Float,
    )

    /** Topmost home item id (by z-order) on the active page at a logical point, or null. */
    fun topHomeItemIdAt(lx: Float, ly: Float): String? {
        val gW = gridBoundsLogical[2]
        val gH = gridBoundsLogical[3]
        if (gW <= 10f || gH <= 10f) return null
        val localX = lx - gridBoundsLogical[0]
        val localY = ly - gridBoundsLogical[1]
        return homeItems.filter { it.page == activeHomePage }.asReversed().firstOrNull { item ->
            val b = resolveHomeItemLocalBounds(
                item = item, gridWidthDp = gW, gridHeightDp = gH,
                rows = settings.homeRows, cols = settings.homeCols,
                freeformEnabled = settings.freeformPlacement,
            )
            localX in b.xDp..(b.xDp + b.widthDp) && localY in b.yDp..(b.yDp + b.heightDp)
        }?.id
    }

    private fun findDraggableCandidateAt(lx: Float, ly: Float): ResolvedGrabCandidate? {
        if (overlayState != OverlayState.None && overlayState !is OverlayState.WidgetResizer) return null
        if (abs(continuousHomePage - activeHomePage.toFloat()) > 0.35f) return null

        val gLeft = gridBoundsLogical[0]
        val gTop = gridBoundsLogical[1]
        val gW = gridBoundsLogical[2]
        val gH = gridBoundsLogical[3]
        if (gW > 10f && gH > 10f && lx in gLeft..(gLeft + gW) && ly in gTop..(gTop + gH)) {
            val localX = lx - gLeft
            val localY = ly - gTop
            val hitHome = homeItems
                .filter { it.page == activeHomePage }
                .asReversed()
                .firstOrNull { item ->
                    val b = resolveHomeItemLocalBounds(
                        item = item,
                        gridWidthDp = gW,
                        gridHeightDp = gH,
                        rows = settings.homeRows,
                        cols = settings.homeCols,
                        freeformEnabled = settings.freeformPlacement,
                    )
                    localX in b.xDp..(b.xDp + b.widthDp) && localY in b.yDp..(b.yDp + b.heightDp)
                }
            if (hitHome != null) {
                val b = resolveHomeItemLocalBounds(
                    item = hitHome,
                    gridWidthDp = gW,
                    gridHeightDp = gH,
                    rows = settings.homeRows,
                    cols = settings.homeCols,
                    freeformEnabled = settings.freeformPlacement,
                )
                return ResolvedGrabCandidate(
                    payload = DragPayload.HomeItemPayload(hitHome),
                    worldLeftDp = gLeft + b.xDp,
                    worldTopDp = gTop + b.yDp,
                    widthDp = b.widthDp,
                    heightDp = b.heightDp,
                )
            }
        }

        if (settings.dockEnabled) {
            val dLeft = dockBoundsLogical[0]
            val dTop = dockBoundsLogical[1]
            val dW = dockBoundsLogical[2]
            val dH = dockBoundsLogical[3]
            if (dW > 20f && dH > 20f && lx in dLeft..(dLeft + dW) && ly in dTop..(dTop + dH)) {
                val slots = settings.dockSlots.coerceIn(3, 7)
                val extraControls = if (settings.dockPages > 1) 1 else 0
                val totalCols = slots + extraControls
                val hPad = if (settings.dockShowBorder) 8f else 0f
                val vPad = if (settings.dockShowBorder) 4f else 1f
                val slotW = ((dW - hPad * 2f) / totalCols.toFloat()).coerceAtLeast(44f)
                val slotIdx = (((lx - dLeft - hPad) / slotW).toInt())
                if (slotIdx in 0 until slots) {
                    val dockApp = dockItems
                        .filterIsInstance<DockItem.DockAppItem>()
                        .firstOrNull { it.dockPage == activeDockPage && it.slot == slotIdx }
                    if (dockApp != null) {
                        return ResolvedGrabCandidate(
                            payload = DragPayload.DockAppPayload(dockApp),
                            worldLeftDp = dLeft + hPad + slotIdx * slotW,
                            worldTopDp = dTop + vPad,
                            widthDp = slotW,
                            heightDp = (dH - vPad * 2f).coerceAtLeast(44f),
                        )
                    }
                }
            }
        }
        return null
    }

    fun canGrabItemAtLogicalPoint(lx: Float, ly: Float): Boolean =
        findDraggableCandidateAt(lx, ly) != null

    fun beginItemGrabAtLogicalPoint(lx: Float, ly: Float): Boolean {
        val candidate = findDraggableCandidateAt(lx, ly) ?: return false
        activeDrag = ActiveDragSession(
            payload = candidate.payload,
            startLogicalX = lx,
            startLogicalY = ly,
            currentLogicalX = lx,
            currentLogicalY = ly,
            grabOffsetXDp = (lx - candidate.worldLeftDp).coerceIn(0f, candidate.widthDp),
            grabOffsetYDp = (ly - candidate.worldTopDp).coerceIn(0f, candidate.heightDp),
            itemWidthDp = candidate.widthDp,
            itemHeightDp = candidate.heightDp,
            hasMovedPastSlop = false,
        )
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        onBoostRenderBurst(450L)
        onWorkspaceViewportChanged()
        return true
    }

    fun beginWidgetGrab(widgetItemId: String, lx: Float, ly: Float): Boolean {
        val wItem = homeItems.filterIsInstance<HomeItem.WidgetItem>()
            .firstOrNull { it.id == widgetItemId } ?: return false
        val gLeft = gridBoundsLogical[0]
        val gTop = gridBoundsLogical[1]
        val gW = gridBoundsLogical[2].coerceAtLeast(240f)
        val gH = gridBoundsLogical[3].coerceAtLeast(220f)
        val b = resolveHomeItemLocalBounds(
            item = wItem,
            gridWidthDp = gW,
            gridHeightDp = gH,
            rows = settings.homeRows,
            cols = settings.homeCols,
            freeformEnabled = settings.freeformPlacement,
        )
        activeDrag = ActiveDragSession(
            payload = DragPayload.HomeItemPayload(wItem),
            startLogicalX = lx,
            startLogicalY = ly,
            currentLogicalX = lx,
            currentLogicalY = ly,
            grabOffsetXDp = (lx - (gLeft + b.xDp)).coerceIn(8f, (b.widthDp - 8f).coerceAtLeast(8f)),
            grabOffsetYDp = (ly - (gTop + b.yDp)).coerceIn(8f, (b.heightDp - 8f).coerceAtLeast(8f)),
            itemWidthDp = b.widthDp,
            itemHeightDp = b.heightDp,
            hasMovedPastSlop = false,
        )
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        onBoostRenderBurst(450L)
        onWorkspaceViewportChanged()
        return true
    }

    fun updateItemDrag(lx: Float, ly: Float) {
        val current = activeDrag ?: return
        val dist = hypot((lx - current.startLogicalX).toDouble(), (ly - current.startLogicalY).toDouble()).toFloat()
        val movedPastSlop = current.hasMovedPastSlop || dist >= 9f
        if (movedPastSlop && !current.hasMovedPastSlop && overlayState is OverlayState.WidgetResizer) {
            overlayState = OverlayState.None
        }
        activeDrag = current.copy(
            currentLogicalX = lx,
            currentLogicalY = ly,
            hasMovedPastSlop = movedPastSlop,
        )
        onBoostRenderBurst(220L)
        onWorkspaceViewportChanged()

        // Cross-page edge auto-flip when dragging near left/right viewport edge
        val vw = viewportSizeLogical[0].takeIf { it > 100f } ?: (gridBoundsLogical[2] + 20f)
        val desiredEdgeDir = when {
            movedPastSlop && lx < 30f && activeHomePage > 0 -> -1
            movedPastSlop && lx > (vw - 30f) && activeHomePage < settings.pageCount - 1 -> +1
            else -> 0
        }
        if (desiredEdgeDir == 0) {
            dragEdgeFlipJob?.cancel()
            dragEdgeFlipJob = null
            dragEdgeFlipDir = 0
        } else if (desiredEdgeDir != dragEdgeFlipDir) {
            dragEdgeFlipDir = desiredEdgeDir
            dragEdgeFlipJob?.cancel()
            dragEdgeFlipJob = scope.launch {
                while (true) {
                    delay(460L)
                    val stillDragging = activeDrag ?: break
                    val curVw = viewportSizeLogical[0].takeIf { it > 100f } ?: (gridBoundsLogical[2] + 20f)
                    val stillAtEdge = (desiredEdgeDir < 0 && stillDragging.currentLogicalX < 34f && activeHomePage > 0) ||
                        (desiredEdgeDir > 0 && stillDragging.currentLogicalX > (curVw - 34f) && activeHomePage < settings.pageCount - 1)
                    if (!stillAtEdge) break
                    animateToHomePage((activeHomePage + desiredEdgeDir).coerceIn(0, settings.pageCount - 1))
                    delay(420L)
                }
                dragEdgeFlipDir = 0
            }
        }
    }

    fun finishItemGrab(lx: Float, ly: Float, cancelled: Boolean = false) {
        dragEdgeFlipJob?.cancel()
        dragEdgeFlipJob = null
        dragEdgeFlipDir = 0
        val drag = activeDrag ?: return
        activeDrag = null

        if (cancelled) {
            onWorkspaceViewportChanged()
            return
        }

        val finalDist = hypot((lx - drag.startLogicalX).toDouble(), (ly - drag.startLogicalY).toDouble()).toFloat()
        val didDrag = drag.hasMovedPastSlop || finalDist >= 9f

        // Hold & release in place (< 9dp movement) -> open rich context popup / folder / widget resizer
        if (!didDrag) {
            when (val p = drag.payload) {
                is DragPayload.HomeItemPayload -> when (val item = p.item) {
                    is HomeItem.AppShortcutItem -> {
                        val app = resolveApp(item.packageName, item.activityName, item.userSerial)
                        val fallback = item.customLabel ?: app?.label ?: item.packageName.substringAfterLast('.')
                        openAppLongPressMenu(
                            app = app ?: AppEntry(item.packageName, item.activityName, label = fallback),
                            sourceHomeItemId = item.id,
                        )
                    }
                    is HomeItem.FolderItem -> openFolder(item.id)
                    is HomeItem.WidgetItem -> openWidgetResizer(item.id)
                }
                is DragPayload.DockAppPayload -> {
                    val dItem = p.item
                    val app = resolveApp(dItem.packageName, dItem.activityName, dItem.userSerial)
                    val fallback = dItem.customLabel ?: app?.label ?: dItem.packageName.substringAfterLast('.')
                    openAppLongPressMenu(
                        app = app ?: AppEntry(dItem.packageName, dItem.activityName, label = fallback),
                        sourceDockItemId = dItem.id,
                    )
                }
            }
            onWorkspaceViewportChanged()
            return
        }

        val gLeft = gridBoundsLogical[0]
        val gTop = gridBoundsLogical[1]
        val gW = gridBoundsLogical[2].coerceAtLeast(200f)
        val gH = gridBoundsLogical[3].coerceAtLeast(200f)
        val dLeft = dockBoundsLogical[0]
        val dTop = dockBoundsLogical[1]
        val dW = dockBoundsLogical[2]
        val dH = dockBoundsLogical[3]

        // 1. Check if dropped into the Paged Dock (for 1x1 App Shortcuts & Dock Apps)
        val isAppDrag = (drag.payload is DragPayload.DockAppPayload) ||
            ((drag.payload as? DragPayload.HomeItemPayload)?.item is HomeItem.AppShortcutItem)
        val inDockBand = settings.dockEnabled && dW > 20f && dH > 20f &&
            ly >= (dTop - 10f) && ly <= (dTop + dH + 18f) && lx in (dLeft - 12f)..(dLeft + dW + 12f)

        if (isAppDrag && inDockBand) {
            val slots = settings.dockSlots.coerceIn(3, 7)
            val extraControls = if (settings.dockPages > 1) 1 else 0
            val hPad = if (settings.dockShowBorder) 8f else 0f
            val slotW = ((dW - hPad * 2f) / (slots + extraControls).toFloat()).coerceAtLeast(44f)
            val targetSlot = (((lx - dLeft - hPad) / slotW).toInt()).coerceIn(0, slots - 1)
            val existingAtSlot = dockItems.firstOrNull { it.dockPage == activeDockPage && it.slot == targetSlot }

            when (val p = drag.payload) {
                is DragPayload.DockAppPayload -> {
                    val src = p.item
                    dockItems = dockItems.map { di ->
                        when {
                            di.id == src.id && di is DockItem.DockAppItem -> di.copy(dockPage = activeDockPage, slot = targetSlot)
                            existingAtSlot != null && di.id == existingAtSlot.id && di is DockItem.DockAppItem ->
                                di.copy(dockPage = src.dockPage, slot = src.slot)
                            else -> di
                        }
                    }
                }
                is DragPayload.HomeItemPayload -> {
                    val homeApp = p.item as HomeItem.AppShortcutItem
                    val remainingHome = homeItems.filterNot { it.id == homeApp.id }
                    val newDockEntry = DockItem.DockAppItem(
                        id = "dock_${UUID.randomUUID()}",
                        dockPage = activeDockPage,
                        slot = targetSlot,
                        packageName = homeApp.packageName,
                        activityName = homeApp.activityName,
                        customLabel = homeApp.customLabel,
                        userSerial = homeApp.userSerial,
                    )
                    if (existingAtSlot is DockItem.DockAppItem) {
                        // Swap displaced Dock app cleanly onto the Home item's previous position
                        val swappedHome = HomeItem.AppShortcutItem(
                            id = "app_${UUID.randomUUID()}",
                            page = homeApp.page,
                            row = homeApp.row,
                            col = homeApp.col,
                            packageName = existingAtSlot.packageName,
                            activityName = existingAtSlot.activityName,
                            customLabel = existingAtSlot.customLabel,
                            userSerial = existingAtSlot.userSerial,
                            freeX = homeApp.freeX,
                            freeY = homeApp.freeY,
                        )
                        homeItems = remainingHome + swappedHome
                        dockItems = dockItems.filterNot { it.id == existingAtSlot.id } + newDockEntry
                    } else {
                        homeItems = remainingHome
                        dockItems = dockItems.filterNot { it.dockPage == activeDockPage && it.slot == targetSlot } + newDockEntry
                    }
                }
            }
            onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
            onBoostRenderBurst(240L)
            onWorkspaceViewportChanged()
            persistWorkspaceDebounced()
            return
        }

        // 2. Dropped onto the Home Desktop Canvas (`activeHomePage`)
        val rows = settings.homeRows.coerceAtLeast(1)
        val cols = settings.homeCols.coerceAtLeast(1)
        val cellW = gW / cols.toFloat()
        val cellH = gH / rows.toFloat()

        val spanX = when (val p = drag.payload) {
            is DragPayload.HomeItemPayload -> p.item.spanX.coerceIn(1, cols)
            is DragPayload.DockAppPayload -> 1
        }
        val spanY = when (val p = drag.payload) {
            is DragPayload.HomeItemPayload -> p.item.spanY.coerceIn(1, rows)
            is DragPayload.DockAppPayload -> 1
        }
        val boxW = if (drag.payload is DragPayload.HomeItemPayload) drag.itemWidthDp.coerceIn(cellW * 0.5f, gW) else spanX * cellW
        val boxH = if (drag.payload is DragPayload.HomeItemPayload) drag.itemHeightDp.coerceIn(cellH * 0.5f, gH) else spanY * cellH
        val maxLocalX = (gW - boxW).coerceAtLeast(0f)
        val maxLocalY = (gH - boxH).coerceAtLeast(0f)
        val targetLocalX = ((lx - drag.grabOffsetXDp) - gLeft).coerceIn(0f, maxLocalX)
        val targetLocalY = ((ly - drag.grabOffsetYDp) - gTop).coerceIn(0f, maxLocalY)
        val nearCol = (targetLocalX / cellW).roundToInt().coerceIn(0, (cols - spanX).coerceAtLeast(0))
        val nearRow = (targetLocalY / cellH).roundToInt().coerceIn(0, (rows - spanY).coerceAtLeast(0))

        val freeXVal = if (settings.freeformPlacement) (targetLocalX / gW).coerceIn(0f, 1f) else null
        val freeYVal = if (settings.freeformPlacement) (targetLocalY / gH).coerceIn(0f, 1f) else null

        when (val p = drag.payload) {
            is DragPayload.HomeItemPayload -> {
                val moving = p.item
                val others = homeItems.filterNot { it.id == moving.id }
                if (settings.freeformPlacement) {
                    val placed = moving.withPlacement(
                        page = activeHomePage,
                        row = nearRow,
                        col = nearCol,
                        freeX = freeXVal,
                        freeY = freeYVal,
                    )
                    // Append at end so the most recently moved freeform item layers cleanly on top
                    homeItems = others + placed
                } else {
                    // Snap-to-Grid mode: fit directly, swap with 1x1 occupant, or pick closest free slot
                    if (GridPlacementSolver.canFitSpan(others, activeHomePage, nearRow, nearCol, spanX, spanY, rows, cols)) {
                        homeItems = others + moving.withPlacement(activeHomePage, nearRow, nearCol, null, null, clearFreeSize = true)
                    } else if (spanX == 1 && spanY == 1) {
                        val occupant = others.firstOrNull {
                            it.page == activeHomePage && it.row == nearRow && it.col == nearCol && it.spanX == 1 && it.spanY == 1
                        }
                        if (occupant != null) {
                            homeItems = others.map {
                                if (it.id == occupant.id) occupant.withPlacement(moving.page, moving.row, moving.col, null, null, clearFreeSize = true) else it
                            } + moving.withPlacement(activeHomePage, nearRow, nearCol, null, null, clearFreeSize = true)
                        } else {
                            val fallback = GridPlacementSolver.findFirstFreeSlot(others, settings.pageCount, rows, cols, 1, 1, activeHomePage)
                            if (fallback != null) {
                                homeItems = others + moving.withPlacement(fallback.first, fallback.second, fallback.third, null, null, clearFreeSize = true)
                            }
                        }
                    } else {
                        val fallback = GridPlacementSolver.findFirstFreeSlot(others, settings.pageCount, rows, cols, spanX, spanY, activeHomePage)
                        if (fallback != null) {
                            homeItems = others + moving.withPlacement(fallback.first, fallback.second, fallback.third, null, null, clearFreeSize = true)
                        } else {
                            showToastBanner("No free ${spanX}x${spanY} grid space - enable Freeform Placement to place anywhere")
                        }
                    }
                }
            }

            is DragPayload.DockAppPayload -> {
                val dApp = p.item
                val resolvedRowCol = if (!settings.freeformPlacement &&
                    !GridPlacementSolver.canFitSpan(homeItems, activeHomePage, nearRow, nearCol, 1, 1, rows, cols)
                ) {
                    GridPlacementSolver.findFirstFreeSlot(homeItems, settings.pageCount, rows, cols, 1, 1, activeHomePage)
                        ?: Triple(activeHomePage, nearRow, nearCol)
                } else {
                    Triple(activeHomePage, nearRow, nearCol)
                }
                dockItems = dockItems.filterNot { it.id == dApp.id }
                homeItems = homeItems + HomeItem.AppShortcutItem(
                    id = "app_${UUID.randomUUID()}",
                    page = resolvedRowCol.first,
                    row = resolvedRowCol.second,
                    col = resolvedRowCol.third,
                    packageName = dApp.packageName,
                    activityName = dApp.activityName,
                    customLabel = dApp.customLabel,
                    userSerial = dApp.userSerial,
                    freeX = if (settings.freeformPlacement) freeXVal else null,
                    freeY = if (settings.freeformPlacement) freeYVal else null,
                )
            }
        }

        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
        onBoostRenderBurst(260L)
        onWorkspaceViewportChanged()
        persistWorkspaceDebounced()
    }

    /**
     * Tidies all items on the active page (or all pages) back onto crisp integer grid slots.
     */
    fun snapAllHomeItemsToGrid() {
        val rows = settings.homeRows.coerceAtLeast(1)
        val cols = settings.homeCols.coerceAtLeast(1)
        val rebuilt = ArrayList<HomeItem>(homeItems.size)
        for (item in homeItems) {
            val sx = item.spanX.coerceIn(1, cols)
            val sy = item.spanY.coerceIn(1, rows)
            val preferredR = item.row.coerceIn(0, (rows - sy).coerceAtLeast(0))
            val preferredC = item.col.coerceIn(0, (cols - sx).coerceAtLeast(0))
            if (GridPlacementSolver.canFitSpan(rebuilt, item.page, preferredR, preferredC, sx, sy, rows, cols)) {
                rebuilt.add(item.withPlacement(item.page, preferredR, preferredC, freeX = null, freeY = null, clearFreeSize = true))
            } else {
                val free = GridPlacementSolver.findFirstFreeSlot(
                    items = rebuilt,
                    pageCount = settings.pageCount.coerceAtLeast(item.page + 1),
                    rows = rows,
                    cols = cols,
                    spanX = sx,
                    spanY = sy,
                    preferredPage = item.page,
                )
                if (free != null) {
                    rebuilt.add(item.withPlacement(free.first, free.second, free.third, freeX = null, freeY = null, clearFreeSize = true))
                } else {
                    rebuilt.add(item.withPlacement(item.page, preferredR, preferredC, freeX = null, freeY = null, clearFreeSize = true))
                }
            }
        }
        homeItems = rebuilt
        onWorkspaceViewportChanged()
        persistWorkspaceDebounced()
        showToastBanner("Aligned all items to ${cols}x${rows} Grid")
    }

    fun executeGestureAction(action: GestureAction) {
        when (action) {
            GestureAction.OpenAppDrawer -> openAppDrawer()
            GestureAction.ExpandNotifications ->
                onRequestSystemAction(SystemActionRequest.ExpandShade(quickSettings = false))
            GestureAction.ExpandQuickSettings ->
                onRequestSystemAction(SystemActionRequest.ExpandShade(quickSettings = true))
            GestureAction.UniversalSearch -> openUniversalSearch()
            GestureAction.OpenLauncherSettings -> openSettings(0)
            GestureAction.CycleBackdropShader -> {
                val modes = BackdropMode.entries
                val next = modes[(modes.indexOf(settings.backdropMode) + 1) % modes.size]
                updateSettings { it.copy(backdropMode = next) }
                showToastBanner("Backdrop: ${next.displayName}")
            }
            GestureAction.CycleGlobalShader -> {
                val shaders = GlobalShaderMode.entries
                val next = shaders[(shaders.indexOf(settings.globalShader) + 1) % shaders.size]
                updateSettings { it.withGlobalShaderMode(next) }
                showToastBanner("Global Shader: ${next.displayName}")
            }
            GestureAction.CycleIconEffect -> {
                val effects = IconEffectPreset.entries
                val next = effects[(effects.indexOf(settings.iconEffect) + 1) % effects.size]
                updateSettings { it.withIconEffect(next) }
                showToastBanner("Icon Effect: ${next.displayName}")
            }
            GestureAction.PageOverview -> animateToHomePage(settings.defaultHomePage)
            GestureAction.OpenSystemWallpaper -> repository.openWallpaperPicker()
            GestureAction.None -> {}
        }
    }

    /**
     * Handles Android System Back (including SDK 37 Predictive Back) & Home button press.
     *
     * When [wasAlreadyOnHome] is `false` (the user clicked the Home button while in another app),
     * the launcher simply closes any open modal/drawer and appears cleanly without firing
     * [GestureType.HomeButtonOnHome], unless [LauncherSettings.showSearchOnHomeButton] is enabled.
     *
     * Returns `true` if consumed by closing/opening an overlay or returning to `defaultHomePage`.
     */
    fun onBackOrHomePressed(
        isHomeIntent: Boolean,
        wasAlreadyOnHome: Boolean = true,
    ): Boolean {
        if (isHomeIntent && settings.showSearchOnHomeButton) {
            if (!wasAlreadyOnHome) {
                drawerSearchQuery = ""
                drawerLetterFilter = null
                openUniversalSearch()
                return true
            }
            if (overlayState != OverlayState.None) {
                overlayState = OverlayState.None
                drawerSearchQuery = ""
                universalSearchQuery = ""
                drawerLetterFilter = null
                onBoostRenderBurst(280L)
                return true
            }
            openUniversalSearch()
            return true
        }

        if (overlayState != OverlayState.None) {
            overlayState = OverlayState.None
            drawerSearchQuery = ""
            universalSearchQuery = ""
            drawerLetterFilter = null
            onBoostRenderBurst(280L)
            return true
        }
        if (isHomeIntent && !wasAlreadyOnHome) {
            return false
        }
        val defPage = settings.defaultHomePage.coerceIn(0, (settings.pageCount - 1).coerceAtLeast(0))
        if (activeHomePage != defPage) {
            animateToHomePage(defPage)
            return true
        }
        if (isHomeIntent) {
            handleHomeGesture(GestureType.HomeButtonOnHome)
            return true
        }
        return false
    }

    fun openAppDrawer() {
        drawerSearchQuery = ""
        drawerLetterFilter = null
        activeDrawerPage = 0
        overlayState = OverlayState.AppDrawer
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
        onBoostRenderBurst(300L)
    }

    fun openUniversalSearch() {
        universalSearchQuery = ""
        overlayState = OverlayState.UniversalSearch
        onBoostRenderBurst(280L)
    }

    fun openSettings(tabIndex: Int = 0) {
        overlayState = OverlayState.SettingsStudio(tabIndex)
        onBoostRenderBurst(280L)
    }

    fun openHomeOptionsMenu() {
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        overlayState = OverlayState.HomeOptionsMenu
        onBoostRenderBurst(250L)
    }

    fun openWidgetPicker() {
        overlayState = OverlayState.WidgetPicker
        onBoostRenderBurst(250L)
    }

    fun openWidgetResizer(widgetItemId: String) {
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        overlayState = OverlayState.WidgetResizer(widgetItemId)
        onBoostRenderBurst(250L)
    }

    fun closeOverlay() {
        overlayState = OverlayState.None
        onBoostRenderBurst(250L)
    }

    fun launchAppEntry(app: AppEntry) {
        overlayState = OverlayState.None
        repository.launchApp(app.packageName, app.activityName, app.userSerial)
    }

    fun openAppLongPressMenu(
        app: AppEntry,
        sourceHomeItemId: String? = null,
        sourceDockItemId: String? = null,
    ) {
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        val shortcuts = repository.queryAppShortcuts(app.packageName, app.userSerial)
        overlayState = OverlayState.AppContextPopup(
            app = app,
            shortcuts = shortcuts,
            sourceHomeItemId = sourceHomeItemId,
            sourceDockItemId = sourceDockItemId,
        )
        onBoostRenderBurst(280L)
    }

    fun openFolder(folderId: String, isDockFolder: Boolean = false) {
        overlayState = OverlayState.OpenFolder(folderId = folderId, isDockFolder = isDockFolder)
        onBoostRenderBurst(280L)
    }

    // ========================================================================
    // Workspace & Settings Mutations (Grid, Dock, Folders, Widgets, Backup)
    // ========================================================================

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val prev = settings
        val next = transform(prev)
        settings = next
        if (activeHomePage >= next.pageCount) {
            activeHomePage = (next.pageCount - 1).coerceAtLeast(0)
            continuousHomePage = activeHomePage.toFloat()
        }
        if (activeDockPage >= next.dockPages) {
            activeDockPage = (next.dockPages - 1).coerceAtLeast(0)
        }
        if (prev.selectedIconPackPackage != next.selectedIconPackPackage) {
            val (targets, _) = collectWorkspaceIconTargets()
            repository.refreshIconsForPack(next.selectedIconPackPackage, priorityTargets = targets)
        }
        onSettingsApplied(next)
        onBoostRenderBurst(280L)
        persistWorkspaceDebounced()
    }

    fun addAppToHomeGrid(app: AppEntry) {
        var slot = GridPlacementSolver.findFirstFreeSlot(
            items = homeItems,
            pageCount = settings.pageCount,
            rows = settings.homeRows,
            cols = settings.homeCols,
            preferredPage = activeHomePage,
        )
        if (slot == null) {
            val newPageIdx = settings.pageCount
            updateSettings { it.copy(pageCount = (it.pageCount + 1).coerceAtMost(9)) }
            slot = Triple(newPageIdx, 0, 0)
        }
        val (page, row, col) = slot
        homeItems = homeItems + HomeItem.AppShortcutItem(
            id = "app_${UUID.randomUUID()}",
            page = page,
            row = row,
            col = col,
            packageName = app.packageName,
            activityName = app.activityName,
            userSerial = app.userSerial,
        )
        overlayState = OverlayState.None
        animateToHomePage(page)
        showToastBanner("Added ${app.label} to Page ${page + 1}")
        persistWorkspaceDebounced()
    }

    fun addAppToDock(app: AppEntry) {
        val occupiedSlots = dockItems.filter { it.dockPage == activeDockPage }.map { it.slot }.toHashSet()
        val freeSlot = (0 until settings.dockSlots).firstOrNull { !occupiedSlots.contains(it) }
        if (freeSlot == null) {
            showToastBanner("Dock Page ${activeDockPage + 1} is full")
            return
        }
        dockItems = dockItems + DockItem.DockAppItem(
            id = "dock_${UUID.randomUUID()}",
            dockPage = activeDockPage,
            slot = freeSlot,
            packageName = app.packageName,
            activityName = app.activityName,
            userSerial = app.userSerial,
        )
        overlayState = OverlayState.None
        showToastBanner("Pinned ${app.label} to Dock")
        persistWorkspaceDebounced()
    }

    fun removeHomeItem(itemId: String) {
        val removed = homeItems.firstOrNull { it.id == itemId }
        if (removed is HomeItem.WidgetItem) {
            onRequestSystemAction(SystemActionRequest.RemoveBoundWidget(removed.appWidgetId))
        }
        homeItems = homeItems.filterNot { it.id == itemId }
        overlayState = OverlayState.None
        persistWorkspaceDebounced()
    }

    /** Moves an item up (+1, drawn later = on top) or down (-1) in z-order among items on its page. */
    fun moveHomeItemZ(itemId: String, delta: Int) {
        val list = homeItems.toMutableList()
        val idx = list.indexOfFirst { it.id == itemId }
        if (idx < 0) return
        val page = list[idx].page
        val step = if (delta > 0) 1 else -1
        var j = idx + step
        while (j in list.indices && list[j].page != page) j += step
        if (j !in list.indices) {
            showToastBanner(if (step > 0) "Already on top" else "Already at the bottom")
            return
        }
        val tmp = list[idx]; list[idx] = list[j]; list[j] = tmp
        homeItems = list
        persistWorkspaceDebounced()
    }

    fun removeDockItem(itemId: String) {
        dockItems = dockItems.filterNot { it.id == itemId }
        overlayState = OverlayState.None
        persistWorkspaceDebounced()
    }

    fun moveHomeItemToNextSlotOrPage(itemId: String, pageDelta: Int) {
        val item = homeItems.firstOrNull { it.id == itemId } ?: return
        val destPage = (item.page + pageDelta).coerceIn(0, (settings.pageCount - 1).coerceAtLeast(0))
        val otherItems = homeItems.filterNot { it.id == itemId }
        val slot = GridPlacementSolver.findFirstFreeSlot(
            items = otherItems,
            pageCount = settings.pageCount,
            rows = settings.homeRows,
            cols = settings.homeCols,
            spanX = item.spanX,
            spanY = item.spanY,
            preferredPage = destPage,
        ) ?: return
        val updated = when (item) {
            is HomeItem.AppShortcutItem -> item.copy(page = slot.first, row = slot.second, col = slot.third)
            is HomeItem.FolderItem -> item.copy(page = slot.first, row = slot.second, col = slot.third)
            is HomeItem.WidgetItem -> item.copy(page = slot.first, row = slot.second, col = slot.third)
        }
        homeItems = otherItems + updated
        overlayState = OverlayState.None
        animateToHomePage(slot.first)
        persistWorkspaceDebounced()
    }

    fun promptAddAppToFolder(app: AppEntry, sourceHomeItemId: String?) {
        overlayState = OverlayState.FolderPickerForApp(app = app, sourceHomeItemId = sourceHomeItemId)
    }

    fun createNewFolderWithApp(title: String, app: AppEntry, sourceHomeItemId: String?) {
        val baseItems = if (sourceHomeItemId != null) {
            homeItems.filterNot { it.id == sourceHomeItemId }
        } else {
            homeItems
        }
        val slot = GridPlacementSolver.findFirstFreeSlot(
            items = baseItems,
            pageCount = settings.pageCount,
            rows = settings.homeRows,
            cols = settings.homeCols,
            preferredPage = activeHomePage,
        ) ?: Triple(activeHomePage, 0, 0)

        val folder = HomeItem.FolderItem(
            id = "folder_${UUID.randomUUID()}",
            page = slot.first,
            row = slot.second,
            col = slot.third,
            title = title.ifBlank { "Folder" },
            coverStyle = settings.folderCoverStyle,
            members = listOf(FolderMember(app.packageName, app.activityName, userSerial = app.userSerial)),
        )
        homeItems = baseItems + folder
        overlayState = OverlayState.OpenFolder(folder.id)
        persistWorkspaceDebounced()
    }

    fun addAppToExistingFolder(folderId: String, app: AppEntry, sourceHomeItemId: String?) {
        val cleaned = if (sourceHomeItemId != null) {
            homeItems.filterNot { it.id == sourceHomeItemId }
        } else {
            homeItems
        }
        homeItems = cleaned.map { item ->
            if (item is HomeItem.FolderItem && item.id == folderId) {
                val exists = item.members.any { it.packageName == app.packageName && it.activityName == app.activityName && (it.userSerial < 0L || it.userSerial == app.userSerial) }
                if (exists) item else item.copy(members = item.members + FolderMember(app.packageName, app.activityName, userSerial = app.userSerial))
            } else {
                item
            }
        }
        overlayState = OverlayState.OpenFolder(folderId)
        persistWorkspaceDebounced()
    }

    fun updateFolder(folderId: String, updater: (HomeItem.FolderItem) -> HomeItem.FolderItem?) {
        homeItems = homeItems.mapNotNull { item ->
            if (item is HomeItem.FolderItem && item.id == folderId) updater(item) else item
        }
        persistWorkspaceDebounced()
    }

    fun promptRenameApp(app: AppEntry) {
        val cur = displayLabelFor(app.packageName, app.activityName, app.label)
        overlayState = OverlayState.RenameAppDialog(app = app, currentLabel = cur)
    }

    fun saveCustomAppLabel(app: AppEntry, newLabel: String) {
        val trimmed = newLabel.trim()
        updateSettings { st ->
            val nextMap = HashMap(st.customAppLabels)
            if (trimmed.isEmpty() || trimmed == app.label) {
                nextMap.remove(app.componentKey)
                nextMap.remove(app.packageName)
            } else {
                nextMap[app.componentKey] = trimmed
            }
            st.copy(customAppLabels = nextMap)
        }
        overlayState = OverlayState.None
    }

    fun toggleHideApp(packageName: String) {
        val currentlyHidden = settings.hiddenPackages.contains(packageName)
        updateSettings { st ->
            val nextSet = if (currentlyHidden) st.hiddenPackages - packageName else st.hiddenPackages + packageName
            st.copy(hiddenPackages = nextSet)
        }
        showToastBanner(if (currentlyHidden) "Unhid app in Drawer" else "Hid app from Drawer")
        overlayState = OverlayState.None
    }

    // ========================================================================
    // Android AppWidget Placement & Live Resizing
    // ========================================================================

    fun requestPlaceWidget(catalogItem: WidgetProviderCatalogItem) {
        onRequestSystemAction(SystemActionRequest.PickOrBindWidget(catalogItem))
    }

    fun onWidgetBoundReady(appWidgetId: Int, catalogItem: WidgetProviderCatalogItem) {
        val sx = catalogItem.targetSpanX.coerceIn(1, settings.homeCols)
        val sy = catalogItem.targetSpanY.coerceIn(1, settings.homeRows)
        var slot = GridPlacementSolver.findFirstFreeSlot(
            items = homeItems,
            pageCount = settings.pageCount,
            rows = settings.homeRows,
            cols = settings.homeCols,
            spanX = sx,
            spanY = sy,
            preferredPage = activeHomePage,
        )
        if (slot == null) {
            val nextPage = settings.pageCount
            updateSettings { it.copy(pageCount = (it.pageCount + 1).coerceAtMost(9)) }
            slot = Triple(nextPage, 0, 0)
        }
        val widget = HomeItem.WidgetItem(
            id = "widget_${UUID.randomUUID()}",
            page = slot.first,
            row = slot.second,
            col = slot.third,
            spanX = sx,
            spanY = sy,
            appWidgetId = appWidgetId,
            providerPackage = catalogItem.providerPackage,
            providerClass = catalogItem.providerClass,
            label = catalogItem.label,
        )
        homeItems = homeItems + widget
        overlayState = OverlayState.WidgetResizer(widget.id)
        animateToHomePage(slot.first)
        persistWorkspaceDebounced()
    }

    fun resizeWidget(widgetItemId: String, deltaSpanX: Int, deltaSpanY: Int) {
        val w = homeItems.filterIsInstance<HomeItem.WidgetItem>().firstOrNull { it.id == widgetItemId } ?: return
        val nextSpanX = (w.spanX + deltaSpanX).coerceIn(1, settings.homeCols - w.col)
        val nextSpanY = (w.spanY + deltaSpanY).coerceIn(1, settings.homeRows - w.row)
        if (GridPlacementSolver.canFitSpan(
                items = homeItems,
                page = w.page,
                row = w.row,
                col = w.col,
                spanX = nextSpanX,
                spanY = nextSpanY,
                rows = settings.homeRows,
                cols = settings.homeCols,
                ignoreItemId = w.id,
            )
        ) {
            homeItems = homeItems.map {
                if (it.id == widgetItemId && it is HomeItem.WidgetItem) {
                    it.copy(spanX = nextSpanX, spanY = nextSpanY, freeW = null, freeH = null)
                } else {
                    it
                }
            }
            onWorkspaceViewportChanged()
            persistWorkspaceDebounced()
        } else {
            showToastBanner("Adjacent cells occupied - clear space to expand widget")
        }
    }

    // ========================================================================
    // Live 120Hz Freeform Widget Corner-Drag Resizing
    // ========================================================================

    private fun currentGridSizeLogical(): Pair<Float, Float> =
        gridBoundsLogical[2].coerceAtLeast(200f) to gridBoundsLogical[3].coerceAtLeast(200f)

    /**
     * Starts a freeform corner-drag resize on [widgetItemId] when the user grabs one of the
     * 4 corner handles shown while the Widget Resizer is open.
     */
    fun beginWidgetCornerResize(
        widgetItemId: String,
        corner: WidgetResizeCorner,
        lx: Float,
        ly: Float,
    ): Boolean {
        val wItem = homeItems.filterIsInstance<HomeItem.WidgetItem>().firstOrNull { it.id == widgetItemId } ?: return false
        val (gW, gH) = currentGridSizeLogical()
        val start = resolveHomeItemLocalBounds(
            item = wItem,
            gridWidthDp = gW,
            gridHeightDp = gH,
            rows = settings.homeRows,
            cols = settings.homeCols,
            freeformEnabled = settings.freeformPlacement,
        )
        activeWidgetResize = WidgetCornerResizeSession(
            widgetItemId = widgetItemId,
            corner = corner,
            originalItem = wItem,
            startBounds = start,
            startLogicalX = lx,
            startLogicalY = ly,
            currentBounds = start,
        )
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = true))
        onBoostRenderBurst(450L)
        onWorkspaceViewportChanged()
        return true
    }

    private fun applyFreeformWidgetBounds(item: HomeItem.WidgetItem, b: HomeItemBounds): HomeItem.WidgetItem {
        val (gW, gH) = currentGridSizeLogical()
        val cols = settings.homeCols.coerceAtLeast(1)
        val rows = settings.homeRows.coerceAtLeast(1)
        val cellW = gW / cols
        val cellH = gH / rows
        val sx = (b.widthDp / cellW).roundToInt().coerceIn(1, cols)
        val sy = (b.heightDp / cellH).roundToInt().coerceIn(1, rows)
        return item.copy(
            col = (b.xDp / cellW).roundToInt().coerceIn(0, (cols - sx).coerceAtLeast(0)),
            row = (b.yDp / cellH).roundToInt().coerceIn(0, (rows - sy).coerceAtLeast(0)),
            spanX = sx,
            spanY = sy,
            freeX = (b.xDp / gW).coerceIn(0f, 1f),
            freeY = (b.yDp / gH).coerceIn(0f, 1f),
            freeW = (b.widthDp / gW).coerceIn(0.05f, 1f),
            freeH = (b.heightDp / gH).coerceIn(0.05f, 1f),
        )
    }

    fun updateWidgetCornerResize(lx: Float, ly: Float) {
        val session = activeWidgetResize ?: return
        val (gW, gH) = currentGridSizeLogical()
        val next = computeFreeformCornerResizedBounds(
            startBounds = session.startBounds,
            corner = session.corner,
            deltaXDp = lx - session.startLogicalX,
            deltaYDp = ly - session.startLogicalY,
            gridWidthDp = gW,
            gridHeightDp = gH,
        )
        activeWidgetResize = session.copy(currentBounds = next)
        homeItems = homeItems.map {
            if (it.id == session.widgetItemId && it is HomeItem.WidgetItem) applyFreeformWidgetBounds(it, next) else it
        }
        onBoostRenderBurst(220L)
        onWorkspaceViewportChanged()
    }

    fun finishWidgetCornerResize(lx: Float, ly: Float, cancelled: Boolean = false) {
        val session = activeWidgetResize ?: return
        if (cancelled) {
            homeItems = homeItems.map { if (it.id == session.widgetItemId) session.originalItem else it }
            activeWidgetResize = null
            onWorkspaceViewportChanged()
            return
        }
        updateWidgetCornerResize(lx, ly)
        val resized = homeItems.filterIsInstance<HomeItem.WidgetItem>().firstOrNull { it.id == session.widgetItemId }
        if (resized != null && !settings.freeformPlacement) {
            // Grid Snap mode: snap the dragged size & position to whole cells (reverting if cells are occupied)
            val snapped = resized.copy(freeX = null, freeY = null, freeW = null, freeH = null)
            val fits = GridPlacementSolver.canFitSpan(
                items = homeItems,
                page = snapped.page,
                row = snapped.row,
                col = snapped.col,
                spanX = snapped.spanX,
                spanY = snapped.spanY,
                rows = settings.homeRows,
                cols = settings.homeCols,
                ignoreItemId = snapped.id,
            )
            homeItems = homeItems.map {
                if (it.id == session.widgetItemId) (if (fits) snapped else session.originalItem) else it
            }
            if (!fits) showToastBanner("Adjacent cells occupied - enable Freeform Placement to resize freely")
        }
        activeWidgetResize = null
        onRequestSystemAction(SystemActionRequest.HapticTick(heavy = false))
        onBoostRenderBurst(260L)
        onWorkspaceViewportChanged()
        persistWorkspaceDebounced()
    }

    // ========================================================================
    // JSON Backup & Restore + Reset
    // ========================================================================

    fun buildBackupJsonString(): String {
        val payload = LauncherBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            settings = settings,
            homeItems = homeItems,
            dockItems = dockItems,
        )
        return LauncherJsonCodec.encodeBackup(payload)
    }

    fun restoreFromBackupJsonString(rawJson: String): Boolean {
        val parsed = runCatching { LauncherJsonCodec.decodeBackup(rawJson) }.getOrNull() ?: return false
        val restoredSettings = parsed.settings.seedPerModeShaderConfigs()
        settings = restoredSettings
        homeItems = parsed.homeItems
        dockItems = parsed.dockItems
        activeHomePage = restoredSettings.defaultHomePage.coerceIn(0, (restoredSettings.pageCount - 1).coerceAtLeast(0))
        continuousHomePage = activeHomePage.toFloat()
        activeDockPage = 0
        onSettingsApplied(restoredSettings)
        val (targets, _) = collectWorkspaceIconTargets()
        repository.refreshIconsForPack(restoredSettings.selectedIconPackPackage, priorityTargets = targets)
        persistWorkspaceImmediate()
        overlayState = OverlayState.None
        showToastBanner("Restored Iguanodon Launcher Backup!")
        return true
    }

    fun resetToDefaultPixel11Workspace() {
        val prevPack = settings.selectedIconPackPackage
        val fresh = storage.buildInitialPixel11Workspace(allApps, LauncherSettings())
        settings = fresh.settings
        homeItems = fresh.homeItems
        dockItems = fresh.dockItems
        activeHomePage = fresh.settings.defaultHomePage.coerceIn(0, (fresh.settings.pageCount - 1).coerceAtLeast(0))
        continuousHomePage = activeHomePage.toFloat()
        activeDockPage = 0
        onSettingsApplied(fresh.settings)
        if (prevPack != fresh.settings.selectedIconPackPackage) {
            val (targets, _) = collectWorkspaceIconTargets()
            repository.refreshIconsForPack(fresh.settings.selectedIconPackPackage, priorityTargets = targets)
        } else {
            repository.activeIconPackPackage = fresh.settings.selectedIconPackPackage
            prewarmCurrentWorkspaceIcons()
        }
        persistWorkspaceImmediate()
        overlayState = OverlayState.None
        showToastBanner("Reset to Pixel 11 Default Workspace")
    }

    fun requestDefaultHomePrompt() = onRequestSystemAction(SystemActionRequest.RequestDefaultHomeRole)
    fun requestExportBackup() = onRequestSystemAction(SystemActionRequest.ExportBackupJson)
    fun requestImportBackup() = onRequestSystemAction(SystemActionRequest.ImportBackupJson)

    private fun persistWorkspaceDebounced() {
        saveDebounceJob?.cancel()
        saveDebounceJob = scope.launch(Dispatchers.IO) {
            delay(300L)
            persistWorkspaceImmediate()
        }
    }

    fun persistWorkspaceImmediate() {
        storage.saveWorkspace(
            LauncherBackupPayload(
                settings = settings,
                homeItems = homeItems,
                dockItems = dockItems,
            ),
        )
    }
}
