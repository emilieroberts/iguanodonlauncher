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

package com.emilieroberts.iguanodonlauncher

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.emilieroberts.iguanodonlauncher.badges.LauncherBadgeStore
import com.emilieroberts.iguanodonlauncher.data.AppRepository
import com.emilieroberts.iguanodonlauncher.data.IconPackAndRasterEngine
import com.emilieroberts.iguanodonlauncher.data.LauncherStorage
import com.emilieroberts.iguanodonlauncher.model.HomeItem
import com.emilieroberts.iguanodonlauncher.model.LauncherSettings
import com.emilieroberts.iguanodonlauncher.power.PowerExecutionProfile
import com.emilieroberts.iguanodonlauncher.power.ScreenPowerLifecycleController
import com.emilieroberts.iguanodonlauncher.ui.HomeSurfaceGestureRecognizer
import com.emilieroberts.iguanodonlauncher.ui.IguanodonLauncherRoot
import com.emilieroberts.iguanodonlauncher.ui.LauncherController
import com.emilieroberts.iguanodonlauncher.ui.OverlayState
import com.emilieroberts.iguanodonlauncher.ui.SystemLauncherBridge
import com.emilieroberts.iguanodonlauncher.ui.WallpaperScrollSynchronizer
import com.emilieroberts.iguanodonlauncher.widgets.LauncherWidgetOverlayLayout
import com.emilieroberts.iguanodonlauncher.widgets.WidgetProviderCatalogItem
import iguanodon.compose.IguanodonFrameRateLimit
import iguanodon.compose.IguanodonPowerMode
import iguanodon.compose.android.IguanodonVulkanSurfaceView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main Edge-to-Edge Vulkan 1.3 Home Launcher Activity for `com.emilieroberts.iguanodonlauncher`
 * (Version 1, targeting Android SDK 37+ / Pixel 11 LTPO 120Hz & universal Android 8.0+ compatibility).
 */
class IguanodonLauncherActivity : ComponentActivity() {

    companion object {
        private const val REQUEST_CODE_CONFIGURE_WIDGET = 4917
    }

    private lateinit var iconEngine: IconPackAndRasterEngine
    private lateinit var appRepository: AppRepository
    private lateinit var storage: LauncherStorage
    private lateinit var controller: LauncherController
    private lateinit var powerController: ScreenPowerLifecycleController
    private lateinit var wallpaperSynchronizer: WallpaperScrollSynchronizer

    private var vulkanSurfaceView: IguanodonVulkanSurfaceView? = null
    private var widgetOverlay: LauncherWidgetOverlayLayout? = null
    private var pendingWidgetBind: Pair<Int, WidgetProviderCatalogItem>? = null
    private var pendingWidgetConfigure: Pair<Int, WidgetProviderCatalogItem>? = null
    private var isInForeground: Boolean = false

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        refreshSystemStatusFlags()
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val jsonBytes = controller.buildBackupJsonString().encodeToByteArray()
                val ok = runCatching {
                    contentResolver.openOutputStream(uri)?.use { it.write(jsonBytes) }
                    true
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    controller.showToastBanner(if (ok) "Exported Backup JSON" else "Failed to export backup")
                }
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (raw == null || !controller.restoreFromBackupJsonString(raw)) {
                        controller.showToastBanner("Invalid backup JSON file")
                    }
                }
            }
        }
    }

    private val widgetBindPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val pending = pendingWidgetBind
        pendingWidgetBind = null
        if (pending != null) {
            val (appWidgetId, catalogItem) = pending
            if (result.resultCode == Activity.RESULT_OK) {
                completeWidgetConfigurationOrPlace(appWidgetId, catalogItem)
            } else {
                widgetOverlay?.releaseWidgetId(appWidgetId)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureEdgeToEdgeWindow()

        iconEngine = IconPackAndRasterEngine(applicationContext)
        appRepository = AppRepository(applicationContext, lifecycleScope, iconEngine)
        storage = LauncherStorage(applicationContext)
        wallpaperSynchronizer = WallpaperScrollSynchronizer(applicationContext)

        controller = LauncherController(
            scope = lifecycleScope,
            repository = appRepository,
            storage = storage,
            onSettingsApplied = { newSettings -> applySettingsToEngineAndPower(newSettings) },
            onBoostRenderBurst = { durMs -> vulkanSurfaceView?.boostInteractive(durMs) },
            onRequestSystemAction = { req -> handleSystemActionRequest(req) },
            onWorkspaceViewportChanged = { syncWallpaperAndWidgets() },
        )

        powerController = ScreenPowerLifecycleController(
            context = applicationContext,
            scope = lifecycleScope,
            onProfileChanged = { profile -> applyPowerExecutionProfile(profile) },
        )

        lifecycleScope.launch {
            powerController.glanceStatus.collect { status ->
                controller.updateGlanceStatus(status)
            }
        }

        val initialTranslucent = controller.settings.backdropMode.usesSystemWallpaper
        val surface = IguanodonVulkanSurfaceView(
            context = this,
            ambientFps = 0,
            interactiveFps = (if (controller.settings.highRefresh120Hz) 120 else 60)
                .coerceAtMost(controller.settings.maxRefreshRateFps.coerceIn(15, 120)),
            translucentSurface = initialTranslucent,
        ) {
            IguanodonLauncherRoot(
                controller = controller,
                onHomeGridGeometryUpdated = { gl, gt, gw, gh ->
                    syncAppWidgetsOverlay(gl, gt, gw, gh)
                },
            )
        }
        vulkanSurfaceView = surface

        val gestureRecognizer = HomeSurfaceGestureRecognizer(
            getViewportWidthLogical = { surface.session.viewportWidth.toFloat() },
            getViewportHeightLogical = { surface.session.viewportHeight.toFloat() },
            isHomeInteractiveMode = {
                controller.overlayState == OverlayState.None ||
                    controller.overlayState is OverlayState.WidgetResizer
            },
            isEmptyHomeSpaceAt = { lx, ly ->
                controller.isEmptyHomeGridPoint(lx, ly)
            },
            canGrabItemAt = { lx, ly ->
                controller.canGrabItemAtLogicalPoint(lx, ly)
            },
            onGrabHoldActivated = { lx, ly ->
                controller.beginItemGrabAtLogicalPoint(lx, ly)
            },
            onItemDragMoved = { lx, ly ->
                controller.updateItemDrag(lx, ly)
            },
            onItemDragFinished = { lx, ly, cancelled ->
                controller.finishItemGrab(lx, ly, cancelled = cancelled)
            },
            onCancelSurfaceClickAndLongPress = {
                surface.cancelPendingClickAndLongPress()
            },
            scheduleDelayed = { delayMs, r ->
                surface.postDelayed(r, delayMs)
            },
            cancelDelayed = { r ->
                surface.removeCallbacks(r)
            },
            onHorizontalDragFraction = { delta ->
                controller.onHorizontalPageDrag(delta)
            },
            onHorizontalDragSettled = onHorizontalPageSettledAdapter(),
            onGestureTriggered = { gType, lx, ly ->
                controller.handleHomeGesture(gType, lx, ly)
            },
        )
        surface.onRawTouchListener = { ev, lx, ly ->
            gestureRecognizer.onTouch(ev, lx, ly)
        }

        val widgetsLayer = LauncherWidgetOverlayLayout(this).apply {
            topHomeItemIdAt = { lx, ly -> controller.topHomeItemIdAt(lx, ly) }
            isWidgetResizingActive = { wid ->
                (controller.overlayState as? OverlayState.WidgetResizer)?.widgetItemId == wid
            }
            onWidgetGrabActivated = { wid, lx, ly ->
                controller.beginWidgetGrab(wid, lx, ly)
            }
            onWidgetDragMoved = { lx, ly ->
                controller.updateItemDrag(lx, ly)
            }
            onWidgetDragFinished = { lx, ly, cancelled ->
                controller.finishItemGrab(lx, ly, cancelled = cancelled)
            }
            onWidgetCornerResizeStarted = { wid, corner, lx, ly ->
                controller.beginWidgetCornerResize(wid, corner, lx, ly)
            }
            onWidgetCornerResizeMoved = { lx, ly ->
                controller.updateWidgetCornerResize(lx, ly)
            }
            onWidgetCornerResizeFinished = { lx, ly, cancelled ->
                controller.finishWidgetCornerResize(lx, ly, cancelled = cancelled)
            }
        }
        widgetOverlay = widgetsLayer

        val rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            addView(
                surface,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            addView(
                widgetsLayer,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        setContentView(rootContainer)

        window.decorView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    wallpaperSynchronizer.ensureWideWallpaperDimensions(
                        this@IguanodonLauncherActivity,
                        controller.settings.wallpaperScrollMode,
                    )
                    syncWallpaperAndWidgets(forceWallpaper = true)
                }

                override fun onViewDetachedFromWindow(v: View) {}
            },
        )

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // On a Home Launcher, pressing Back closes active overlays or returns smoothly
                    // to the Default Home Page without destroying the Home Activity.
                    controller.onBackOrHomePressed(isHomeIntent = false)
                    syncWallpaperAndWidgets()
                }
            },
        )

        appRepository.startListening()
        powerController.register()
        applySettingsToEngineAndPower(controller.settings)
        refreshWidgetCatalog()
        refreshSystemStatusFlags()
    }

    private fun onHorizontalPageSettledAdapter(): (Float) -> Unit = { velocity ->
        controller.onHorizontalPageDragSettled(velocity)
    }

    override fun onStart() {
        super.onStart()
        powerController.onActivityStarted()
        refreshSystemStatusFlags()
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        refreshSystemStatusFlags()
        wallpaperSynchronizer.ensureWideWallpaperDimensions(this, controller.settings.wallpaperScrollMode)
        syncWallpaperAndWidgets(forceWallpaper = true)
        window?.decorView?.post {
            syncWallpaperAndWidgets(forceWallpaper = true)
        }
    }

    override fun onStop() {
        // Immediately suspend Vulkan Choreographer, idle GPU queue, and stop AppWidgetHost IPC
        // when screen turns off or another app is opened!
        isInForeground = false
        powerController.onActivityStopped()
        controller.persistWorkspaceImmediate()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            controller.onBackOrHomePressed(
                isHomeIntent = true,
                wasAlreadyOnHome = isInForeground,
            )
            syncWallpaperAndWidgets()
        }
    }

    override fun onDestroy() {
        powerController.unregister()
        appRepository.stopListening()
        widgetOverlay?.setHostListening(false)
        vulkanSurfaceView?.releaseEngine()
        vulkanSurfaceView = null
        widgetOverlay = null
        super.onDestroy()
    }

    private fun configureEdgeToEdgeWindow() {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.setDecorFitsSystemWindows(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.attributes = lp
        }
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
    }

    private fun applySettingsToEngineAndPower(settings: LauncherSettings) {
        vulkanSurfaceView?.setTranslucentBackdrop(settings.backdropMode.usesSystemWallpaper)
        powerController.updateSettings(settings)
        wallpaperSynchronizer.ensureWideWallpaperDimensions(this, settings.wallpaperScrollMode)
        refreshWidgetCatalog()
        syncWallpaperAndWidgets(forceWallpaper = true)
    }

    private fun applyPowerExecutionProfile(profile: PowerExecutionProfile) {
        val surface = vulkanSurfaceView
        if (surface != null) {
            surface.setAmbientFps(profile.ambientFps)
            surface.setInteractiveFps(profile.interactiveFps)
            if (profile.ecoShaderMode) {
                surface.session.setPowerMode(IguanodonPowerMode.PowerSaving)
                surface.session.setFrameRateLimit(IguanodonFrameRateLimit.Fps30)
            } else {
                surface.session.setPowerMode(IguanodonPowerMode.Performance)
                surface.session.setFrameRateLimit(
                    IguanodonFrameRateLimit.entries
                        .filter { it.targetFps in 1..profile.interactiveFps }
                        .maxByOrNull { it.targetFps } ?: IguanodonFrameRateLimit.Fps15,
                )
            }
            surface.setPowerSuspended(profile.suspendVulkanEngine)
        }
        widgetOverlay?.setHostListening(profile.listenAppWidgets)
    }

    private fun syncWallpaperAndWidgets(forceWallpaper: Boolean = false) {
        if (!::controller.isInitialized || !::wallpaperSynchronizer.isInitialized) return
        val st = controller.settings
        if (st.backdropMode.usesSystemWallpaper) {
            wallpaperSynchronizer.syncWallpaperOffset(
                windowToken = window?.decorView?.windowToken,
                continuousPage = controller.continuousHomePage,
                pageCount = st.pageCount,
                mode = st.wallpaperScrollMode,
                force = forceWallpaper,
            )
        }
        syncAppWidgetsOverlay()
    }

    private fun syncAppWidgetsOverlay(
        gl: Float = controller.gridBoundsLogical[0],
        gt: Float = controller.gridBoundsLogical[1],
        gw: Float = controller.gridBoundsLogical[2],
        gh: Float = controller.gridBoundsLogical[3],
    ) {
        val overlay = widgetOverlay ?: return
        val surface = vulkanSurfaceView ?: return
        val widgets = controller.homeItems.filterIsInstance<HomeItem.WidgetItem>()
        val homeVisible = controller.overlayState == OverlayState.None ||
            controller.overlayState is OverlayState.WidgetResizer
        overlay.post {
            overlay.syncWidgetsLayout(
                widgets = widgets,
                homeOverlayVisible = homeVisible,
                continuousPage = controller.continuousHomePage,
                transitionEffect = controller.settings.screenTransition,
                logicalViewportW = surface.session.viewportWidth.toFloat(),
                logicalViewportH = surface.session.viewportHeight.toFloat(),
                gridLeftLogical = gl,
                gridTopLogical = gt,
                gridWidthLogical = gw,
                gridHeightLogical = gh,
                gridRows = controller.settings.homeRows,
                gridCols = controller.settings.homeCols,
                freeformPlacement = controller.settings.freeformPlacement,
                activeDrag = controller.activeDrag,
                resizingWidgetItemId = controller.activeWidgetResize?.widgetItemId,
            )
        }
    }

    private fun handleSystemActionRequest(req: LauncherController.SystemActionRequest) {
        when (req) {
            is LauncherController.SystemActionRequest.ExpandShade ->
                SystemLauncherBridge.expandNotificationShade(this, quickSettings = req.quickSettings)

            LauncherController.SystemActionRequest.RequestDefaultHomeRole -> {
                val roleIntent = appRepository.createDefaultHomeRoleIntent(this)
                if (roleIntent != null) {
                    runCatching { defaultHomeRoleLauncher.launch(roleIntent) }
                }
            }

            LauncherController.SystemActionRequest.ExportBackupJson -> {
                runCatching {
                    exportBackupLauncher.launch("iguanodon-launcher-backup-v1.json")
                }
            }

            LauncherController.SystemActionRequest.ImportBackupJson -> {
                runCatching {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            }

            is LauncherController.SystemActionRequest.PickOrBindWidget -> {
                val overlay = widgetOverlay ?: return
                val cn = req.catalogItem.provider
                    ?: android.content.ComponentName(req.catalogItem.providerPackage, req.catalogItem.providerClass)
                val (appWidgetId, bindIntent) = overlay.allocateAndTryBind(cn)
                if (bindIntent == null) {
                    completeWidgetConfigurationOrPlace(appWidgetId, req.catalogItem)
                } else {
                    pendingWidgetBind = appWidgetId to req.catalogItem
                    runCatching { widgetBindPermissionLauncher.launch(bindIntent) }
                        .onFailure {
                            pendingWidgetBind = null
                            overlay.releaseWidgetId(appWidgetId)
                        }
                }
            }

            is LauncherController.SystemActionRequest.RemoveBoundWidget -> {
                widgetOverlay?.releaseWidgetId(req.appWidgetId)
                syncAppWidgetsOverlay()
            }

            is LauncherController.SystemActionRequest.HapticTick -> {
                SystemLauncherBridge.performCrispTick(this, heavy = req.heavy)
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_CONFIGURE_WIDGET) {
            val pending = pendingWidgetConfigure
            pendingWidgetConfigure = null
            if (pending != null) {
                val (appWidgetId, catalogItem) = pending
                if (resultCode == Activity.RESULT_OK) {
                    controller.onWidgetBoundReady(appWidgetId, catalogItem)
                    syncAppWidgetsOverlay()
                } else {
                    widgetOverlay?.releaseWidgetId(appWidgetId)
                }
            }
        }
    }

    private fun completeWidgetConfigurationOrPlace(
        appWidgetId: Int,
        catalogItem: WidgetProviderCatalogItem,
    ) {
        val overlay = widgetOverlay
        val info = overlay?.getProviderInfo(appWidgetId)
        val features = if (info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.widgetFeatures else 0
        // AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0x4
        val configOptional = (features and 0x4) != 0
        if (overlay != null && info?.configure != null && !configOptional) {
            pendingWidgetConfigure = appWidgetId to catalogItem
            val launched = runCatching {
                overlay.appWidgetHost.startAppWidgetConfigureActivityForResult(
                    this,
                    appWidgetId,
                    0,
                    REQUEST_CODE_CONFIGURE_WIDGET,
                    null,
                )
                true
            }.getOrDefault(false)
            if (launched) {
                return
            }
            pendingWidgetConfigure = null
        }
        controller.onWidgetBoundReady(appWidgetId, catalogItem)
        syncAppWidgetsOverlay()
    }

    private fun refreshWidgetCatalog() {
        val overlay = widgetOverlay ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val providers = overlay.queryInstalledWidgetProviders(
                gridCols = controller.settings.homeCols,
                gridRows = controller.settings.homeRows,
            )
            withContext(Dispatchers.Main) {
                controller.widgetCatalog = providers
            }
        }
    }

    private fun refreshSystemStatusFlags() {
        controller.isDefaultHome = appRepository.isDefaultHomeLauncher()
        controller.notificationAccessGranted = LauncherBadgeStore.isNotificationAccessGranted(this)
    }
}
