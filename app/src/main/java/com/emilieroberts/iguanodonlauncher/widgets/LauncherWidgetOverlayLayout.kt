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

package com.emilieroberts.iguanodonlauncher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.os.UserManager
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.emilieroberts.iguanodonlauncher.model.HomeItem
import com.emilieroberts.iguanodonlauncher.model.ScreenTransitionEffect
import com.emilieroberts.iguanodonlauncher.model.WidgetResizeCorner
import com.emilieroberts.iguanodonlauncher.model.computePageTransform
import com.emilieroberts.iguanodonlauncher.model.projectCube3dPoint
import com.emilieroberts.iguanodonlauncher.model.projectWheel2dPoint
import com.emilieroberts.iguanodonlauncher.model.resolveHomeItemLocalBounds
import com.emilieroberts.iguanodonlauncher.ui.ActiveDragSession
import com.emilieroberts.iguanodonlauncher.ui.DragPayload
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class WidgetProviderCatalogItem(
    val providerPackage: String,
    val providerClass: String,
    val label: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val targetSpanX: Int,
    val targetSpanY: Int,
    val appName: String = "",
    val description: String = "",
    val provider: ComponentName? = null,
)

data class WidgetAppGroup(
    val packageName: String,
    val appName: String,
    val widgets: List<WidgetProviderCatalogItem>,
)

/**
 * Normalizes widget/app labels to clean printable ASCII (`32..126`) so every glyph renders sharply
 * in Iguanodon's hardware Vulkan text atlas without placeholder boxes.
 */
fun sanitizeWidgetLabelAscii(raw: String): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        when {
            ch.code in 32..126 -> sb.append(ch)
            ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
            ch == '\u201C' || ch == '\u201D' -> sb.append('"')
            ch == '\u2013' || ch == '\u2014' || ch == '\u00B7' || ch == '\u2022' -> sb.append('-')
            ch.isWhitespace() -> sb.append(' ')
        }
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}

/**
 * Home launcher widget visibility predicate that filters out internal hidden system
 * widget providers (`WIDGET_FEATURE_HIDE_FROM_PICKER`), lockscreen/searchbox-only widgets,
 * disabled/unexported stub receivers, zero-dimension stubs, and widgets with disabled required
 * configuration Activities.
 */
fun isVisibleHomeWidgetProvider(
    packageName: String,
    selfPackageName: String,
    widgetCategory: Int,
    widgetFeatures: Int,
    minWidthPx: Int,
    minHeightPx: Int,
    targetCellWidth: Int = 0,
    targetCellHeight: Int = 0,
    providerExported: Boolean = true,
    providerEnabled: Boolean = true,
    appEnabled: Boolean = true,
    hasConfigureActivity: Boolean = false,
    configureActivityValid: Boolean = true,
): Boolean {
    if (packageName.isBlank() || packageName == selfPackageName) return false
    // NOTE: `providerExported` is intentionally ignored. AppWidget provider receivers are routinely
    // declared `android:exported="false"` (e.g. Google Clock / "Orologio" Analog, Digital, Cities)
    // because only the system AppWidgetService broadcasts to them; standard launchers list them.
    if (!providerEnabled || !appEnabled) return false
    // AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0x2 (API 28+)
    if ((widgetFeatures and 0x2) != 0) return false
    // AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0x1
    // Exclude keyguard-only (0x2) and searchbox-only (0x4) providers
    if (widgetCategory != 0 && (widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) == 0) {
        return false
    }
    if (minWidthPx <= 0 && minHeightPx <= 0 && targetCellWidth <= 0 && targetCellHeight <= 0) {
        return false
    }
    // AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0x4
    val configOptional = (widgetFeatures and 0x4) != 0
    if (hasConfigureActivity && !configOptional && !configureActivityValid) {
        return false
    }
    return true
}

/**
 * Semantic search tag expansion so searching `"clock"` or `"date"` immediately finds Clock,
 * At-a-Glance, Calendar (`Month`, `Schedule`), and Weather Time/Date widgets even when the
 * provider's short label is `"Analog"`, `"Digital"`, `"Month"`, or `"At a Glance"`.
 */
fun buildWidgetSearchHaystack(item: WidgetProviderCatalogItem): String {
    val base = "${item.appName} ${item.label} ${item.description} ${item.providerPackage} ${item.providerClass}".lowercase()
    val extra = StringBuilder()
    if (base.contains("calendar") ||
        base.contains("month") ||
        base.contains("schedule") ||
        base.contains("agenda") ||
        base.contains("glance") ||
        base.contains("smartspace") ||
        base.contains("deskclock") ||
        base.contains("clock")
    ) {
        extra.append(" date today day calendar data oggi giorno calendario")
    }
    if (base.contains("deskclock") ||
        base.contains("clock") ||
        base.contains("alarm") ||
        base.contains("analog") ||
        base.contains("digital") ||
        base.contains("stopwatch") ||
        base.contains("timer") ||
        base.contains("glance") ||
        base.contains("smartspace")
    ) {
        extra.append(" clock time watch orologio ora sveglia")
    }
    return if (extra.isEmpty()) base else base + extra.toString()
}

/**
 * Filters [catalog] by [query] (matching App Name, Widget Label, Description, Package Name, and
 * semantic Clock/Date tags) and groups widgets per parent App sorted alphabetically.
 */
fun filterAndGroupWidgetCatalog(
    catalog: List<WidgetProviderCatalogItem>,
    query: String,
): List<WidgetAppGroup> {
    val q = query.trim()
    val matching = if (q.isEmpty()) {
        catalog
    } else {
        val tokens = q.lowercase().split(' ').filter { it.isNotEmpty() }
        catalog.filter { item ->
            val haystack = buildWidgetSearchHaystack(item)
            tokens.all { tok -> haystack.contains(tok) }
        }
    }
    return matching
        .groupBy { it.providerPackage }
        .map { (pkg, items) ->
            val resolvedAppName = items.firstNotNullOfOrNull { it.appName.takeIf { n -> n.isNotBlank() } }
                ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercaseChar() }
            WidgetAppGroup(
                packageName = pkg,
                appName = resolvedAppName,
                widgets = items.sortedWith(
                    compareBy<WidgetProviderCatalogItem>({ it.label.lowercase() }, { it.targetSpanX * it.targetSpanY }),
                ),
            )
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.appName })
}

/**
 *Transparent overlay container that mounts real live Android [AppWidgetHostView]s above
 * `IguanodonVulkanSurfaceView`, passes all empty-area touches straight down to the Vulkan surface,
 * transforms widgets at 120Hz during screen-changing animations, and halts `AppWidgetHost`
 * listening completely whenever the screen turns off.
 */
class LauncherWidgetOverlayLayout(
    context: Context,
) : FrameLayout(context) {

    companion object {
        const val HOST_ID: Int = 0x49475541 // "IGUA"
    }

    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context.applicationContext, HOST_ID)

    private val mountedViews = HashMap<Int, AppWidgetHostView>()
    private val itemIdByView = HashMap<View, String>()
    private var isListening = false
    private var lastLogicalViewportW = 540f
    private var lastLogicalViewportH = 1160f

    // Live 120Hz Widget Hold-to-Drag hooks
    var isWidgetResizingActive: (widgetItemId: String) -> Boolean = { false }
    var onWidgetGrabActivated: (widgetItemId: String, logicalX: Float, logicalY: Float) -> Boolean = { _, _, _ -> false }
    var onWidgetDragMoved: (logicalX: Float, logicalY: Float) -> Unit = { _, _ -> }
    var onWidgetDragFinished: (logicalX: Float, logicalY: Float, cancelled: Boolean) -> Unit = { _, _, _ -> }

    // Live 120Hz Freeform Corner-Drag Resize hooks (active while the Widget Resizer is open)
    var onWidgetCornerResizeStarted: (widgetItemId: String, corner: WidgetResizeCorner, logicalX: Float, logicalY: Float) -> Boolean =
        { _, _, _, _ -> false }
    var onWidgetCornerResizeMoved: (logicalX: Float, logicalY: Float) -> Unit = { _, _ -> }
    var onWidgetCornerResizeFinished: (logicalX: Float, logicalY: Float, cancelled: Boolean) -> Unit = { _, _, _ -> }

    /** Returns the id of the topmost (highest z-order) home item at the logical point, or null. */
    var topHomeItemIdAt: (logicalX: Float, logicalY: Float) -> String? = { _, _ -> null }

    private var candidateWidgetId: String? = null
    private var widgetTouchDownActive = false
    private var interceptingWidgetDrag = false
    private var interceptingCornerResize = false
    private var activeResizeWidgetItemId: String? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private val widgetGrabHoldTimeoutMs = 360L

    // Last `updateAppWidgetSize` dimensions reported per appWidgetId (deferred while corner-dragging)
    private val reportedWidgetSizesDp = HashMap<Int, Long>()

    private val density: Float get() = resources.displayMetrics.density.coerceAtLeast(1f)
    private val frameStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF7FE7FF.toInt()
    }
    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    private val handleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF19A8E8.toInt()
    }
    private val handleShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x66000000
    }

    private val widgetGrabHoldRunnable = Runnable {
        val wid = candidateWidgetId
        if (widgetTouchDownActive && !interceptingWidgetDrag && !interceptingCornerResize && wid != null) {
            val lx = rawToLogicalX(downRawX)
            val ly = rawToLogicalY(downRawY)
            if (onWidgetGrabActivated(wid, lx, ly)) {
                interceptingWidgetDrag = true
                sendCancelToChildren()
            }
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
    }

    fun setHostListening(shouldListen: Boolean) {
        if (isListening == shouldListen) return
        isListening = shouldListen
        runCatching {
            if (shouldListen) {
                appWidgetHost.startListening()
            } else {
                appWidgetHost.stopListening()
            }
        }
    }

    fun queryInstalledWidgetProviders(gridCols: Int, gridRows: Int): List<WidgetProviderCatalogItem> {
        val pm = context.packageManager
        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        val profiles = runCatching { userManager?.userProfiles }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(Process.myUserHandle())
        val rawProviders = ArrayList<AppWidgetProviderInfo>()
        val seenComponents = HashSet<ComponentName>()
        for (profile in profiles) {
            val list = runCatching {
                appWidgetManager.getInstalledProvidersForProfile(profile)
            }.getOrElse {
                if (profile == Process.myUserHandle()) {
                    runCatching { appWidgetManager.installedProviders }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            for (info in list) {
                val cn = info.provider ?: continue
                if (seenComponents.add(cn)) {
                    rawProviders.add(info)
                }
            }
        }

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val appLabelCache = HashMap<String, String>()
        val seenVisualAliases = HashSet<String>()

        return rawProviders.mapNotNull { info ->
            val cn = info.provider ?: return@mapNotNull null
            val pkg = cn.packageName
            // Use ActivityInfo already populated by system AppWidgetService (API 31+) with safe
            // PackageManager fallback; NEVER call cross-UID getApplicationEnabledSetting /
            // getComponentEnabledSetting (which throw SecurityException on Android 14-17 and drop
            // Google Clock, Calendar, and At-a-Glance Date widgets) and NEVER reject unexported
            // configure Activities (which are launched via AppWidgetHost.startAppWidgetConfigureActivityForResult).
            val receiverInfo = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.activityInfo else null)
                ?: runCatching { pm.getReceiverInfo(cn, 0) }.getOrNull()
            val appInfo = receiverInfo?.applicationInfo
                ?: runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            val appEnabled = appInfo?.enabled ?: true
            val providerEnabled = receiverInfo?.enabled ?: true
            val providerExported = receiverInfo?.exported ?: true

            val features = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.widgetFeatures else 0
            val targetCellsX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellWidth else 0
            val targetCellsY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellHeight else 0

            val cfg = info.configure
            val cfgValid = if (cfg == null) {
                true
            } else {
                runCatching { pm.getActivityInfo(cfg, 0).enabled }.getOrDefault(true)
            }

            if (!isVisibleHomeWidgetProvider(
                    packageName = pkg,
                    selfPackageName = context.packageName,
                    widgetCategory = info.widgetCategory,
                    widgetFeatures = features,
                    minWidthPx = info.minWidth,
                    minHeightPx = info.minHeight,
                    targetCellWidth = targetCellsX,
                    targetCellHeight = targetCellsY,
                    providerExported = providerExported,
                    providerEnabled = providerEnabled,
                    appEnabled = appEnabled,
                    hasConfigureActivity = (cfg != null),
                    configureActivityValid = cfgValid,
                )
            ) {
                return@mapNotNull null
            }

            val appName = appLabelCache.getOrPut(pkg) {
                val rawAppLabel = runCatching {
                    val resolvedAppInfo = appInfo ?: pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(resolvedAppInfo)?.toString()
                }.getOrNull()
                sanitizeWidgetLabelAscii(rawAppLabel.orEmpty())
                    .ifBlank { pkg.substringAfterLast('.').replaceFirstChar { it.uppercaseChar() } }
            }

            val rawLabel = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty()
            val cleanLabel = sanitizeWidgetLabelAscii(rawLabel)
                .ifBlank { sanitizeWidgetLabelAscii(cn.shortClassName.substringAfterLast('.')) }
                .ifBlank { appName }

            val rawDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { info.loadDescription(context)?.toString() }.getOrNull().orEmpty()
            } else {
                ""
            }
            val cleanDesc = sanitizeWidgetLabelAscii(rawDesc)

            val minWdp = (info.minWidth / density).roundToInt().coerceAtLeast(60)
            val minHdp = (info.minHeight / density).roundToInt().coerceAtLeast(60)
            val maxCols = gridCols.coerceAtLeast(2)
            val maxRows = (gridRows - 1).coerceAtLeast(2)
            val spanX = if (targetCellsX > 0) {
                targetCellsX.coerceIn(1, maxCols)
            } else {
                ((minWdp + 68) / 74).coerceIn(1, maxCols)
            }
            val spanY = if (targetCellsY > 0) {
                targetCellsY.coerceIn(1, maxRows)
            } else {
                ((minHdp + 68) / 82).coerceIn(1, maxRows)
            }

            // Deduplicate legacy receiver aliases within the same package sharing identical label & span
            val aliasKey = "$pkg|${cleanLabel.lowercase()}|${spanX}x$spanY"
            if (!seenVisualAliases.add(aliasKey)) {
                return@mapNotNull null
            }

            WidgetProviderCatalogItem(
                providerPackage = pkg,
                providerClass = cn.className,
                label = cleanLabel,
                minWidthDp = minWdp,
                minHeightDp = minHdp,
                targetSpanX = spanX,
                targetSpanY = spanY,
                appName = appName,
                description = cleanDesc,
                provider = cn,
            )
        }.sortedWith(
            compareBy<WidgetProviderCatalogItem>({ it.appName.lowercase() }, { it.label.lowercase() }),
        )
    }

    fun allocateAndTryBind(provider: ComponentName): Pair<Int, Intent?> {
        val appWidgetId = appWidgetHost.allocateAppWidgetId()
        val bound = runCatching {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        }.getOrDefault(false)
        if (bound) {
            return appWidgetId to null
        }
        val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        }
        return appWidgetId to bindIntent
    }

    fun getProviderInfo(appWidgetId: Int): AppWidgetProviderInfo? =
        runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()

    fun releaseWidgetId(appWidgetId: Int) {
        mountedViews.remove(appWidgetId)?.let { v ->
            itemIdByView.remove(v)
            removeView(v)
        }
        runCatching { appWidgetHost.deleteAppWidgetId(appWidgetId) }
    }

    private fun rawToLogicalX(rawX: Float): Float =
        rawX * lastLogicalViewportW.coerceAtLeast(1f) / width.coerceAtLeast(1).toFloat()

    private fun rawToLogicalY(rawY: Float): Float =
        rawY * lastLogicalViewportH.coerceAtLeast(1f) / height.coerceAtLeast(1).toFloat()

    private fun sendCancelToChildren() {
        val now = SystemClock.uptimeMillis()
        val cancelEv = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downRawX, downRawY, 0)
        try {
            super.dispatchTouchEvent(cancelEv)
        } finally {
            cancelEv.recycle()
        }
    }

    /**
     * Synchronizes mounted [AppWidgetHostView]s (honoring both grid slots and freeform coordinates,
     * plus live 120Hz floating widget drag state) and applies exact [ScreenTransitionEffect]
     * page transforms in lockstep with the Vulkan home screen desktop.
     */
    fun syncWidgetsLayout(
        widgets: List<HomeItem.WidgetItem>,
        homeOverlayVisible: Boolean,
        continuousPage: Float,
        transitionEffect: ScreenTransitionEffect,
        logicalViewportW: Float,
        logicalViewportH: Float,
        gridLeftLogical: Float,
        gridTopLogical: Float,
        gridWidthLogical: Float,
        gridHeightLogical: Float,
        gridRows: Int,
        gridCols: Int,
        freeformPlacement: Boolean = true,
        activeDrag: ActiveDragSession? = null,
        resizingWidgetItemId: String? = null,
    ) {
        lastLogicalViewportW = logicalViewportW.coerceAtLeast(1f)
        lastLogicalViewportH = logicalViewportH.coerceAtLeast(1f)
        activeResizeWidgetItemId = resizingWidgetItemId

        if (!homeOverlayVisible || width <= 0 || height <= 0 || widgets.isEmpty()) {
            visibility = View.GONE
            return
        }
        visibility = View.VISIBLE

        val activeIds = widgets.map { it.appWidgetId }.toHashSet()
        val stale = mountedViews.keys.filterNot { activeIds.contains(it) }
        for (id in stale) {
            reportedWidgetSizesDp.remove(id)
            mountedViews.remove(id)?.let { v ->
                itemIdByView.remove(v)
                removeView(v)
            }
        }

        val scalePxPerLogicalX = width.toFloat() / logicalViewportW.coerceAtLeast(1f)
        val scalePxPerLogicalY = height.toFloat() / logicalViewportH.coerceAtLeast(1f)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val draggedWidgetId = ((activeDrag?.payload as? DragPayload.HomeItemPayload)?.item as? HomeItem.WidgetItem)?.id

        for (wItem in widgets) {
            val info = getProviderInfo(wItem.appWidgetId) ?: continue
            val hostView = mountedViews.getOrPut(wItem.appWidgetId) {
                appWidgetHost.createView(context.applicationContext, wItem.appWidgetId, info).also { v ->
                    addView(v)
                }
            }
            itemIdByView[hostView] = wItem.id

            val localBounds = resolveHomeItemLocalBounds(
                item = wItem,
                gridWidthDp = gridWidthLogical,
                gridHeightDp = gridHeightLogical,
                rows = gridRows,
                cols = gridCols,
                freeformEnabled = freeformPlacement,
            )
            val isBeingDragged = (draggedWidgetId == wItem.id && activeDrag != null)
            val boxXLogical = if (isBeingDragged) {
                (activeDrag!!.currentLogicalX - activeDrag.grabOffsetXDp) + 4f
            } else {
                gridLeftLogical + localBounds.xDp + 4f
            }
            val boxYLogical = if (isBeingDragged) {
                (activeDrag!!.currentLogicalY - activeDrag.grabOffsetYDp) + 4f
            } else {
                gridTopLogical + localBounds.yDp + 4f
            }
            val boxWLogical = (localBounds.widthDp - 8f).coerceAtLeast(48f)
            val boxHLogical = (localBounds.heightDp - 8f).coerceAtLeast(48f)

            val pxLeft = (boxXLogical * scalePxPerLogicalX).roundToInt()
            val pxTop = (boxYLogical * scalePxPerLogicalY).roundToInt()
            val pxW = (boxWLogical * scalePxPerLogicalX).roundToInt().coerceAtLeast(64)
            val pxH = (boxHLogical * scalePxPerLogicalY).roundToInt().coerceAtLeast(64)

            val lp = (hostView.layoutParams as? LayoutParams) ?: LayoutParams(pxW, pxH)
            if (lp.width != pxW || lp.height != pxH || lp.leftMargin != pxLeft || lp.topMargin != pxTop) {
                lp.width = pxW
                lp.height = pxH
                lp.leftMargin = pxLeft
                lp.topMargin = pxTop
                hostView.layoutParams = lp
            }
            // Report the new size to the widget provider (RemoteViews re-layout IPC) only once the
            // user releases a corner-drag resize, so live 120Hz corner dragging stays perfectly smooth.
            if (wItem.id != resizingWidgetItemId) {
                val wDp = (pxW / density).roundToInt().coerceAtLeast(48)
                val hDp = (pxH / density).roundToInt().coerceAtLeast(48)
                val packed = (wDp.toLong() shl 32) or (hDp.toLong() and 0xFFFFFFFFL)
                if (reportedWidgetSizesDp[wItem.appWidgetId] != packed) {
                    reportedWidgetSizesDp[wItem.appWidgetId] = packed
                    runCatching {
                        @Suppress("DEPRECATION")
                        hostView.updateAppWidgetSize(Bundle(), wDp, hDp, wDp, hDp)
                    }
                }
            }

            if (isBeingDragged) {
                hostView.visibility = View.VISIBLE
                hostView.bringToFront()
                hostView.rotation = 0f
                hostView.rotationY = 0f
                hostView.translationX = 0f
                hostView.translationY = 0f
                hostView.scaleX = 1.03f
                hostView.scaleY = 1.03f
                hostView.alpha = 0.94f
                continue
            }

            val pageDelta = wItem.page.toFloat() - continuousPage
            val tx = computePageTransform(
                effect = transitionEffect,
                pageDelta = pageDelta,
                viewportWidthDp = logicalViewportW,
                viewportHeightDp = logicalViewportH,
            )
            if (!tx.isVisible) {
                hostView.visibility = View.GONE
                hostView.rotation = 0f
                hostView.rotationY = 0f
            } else {
                hostView.visibility = View.VISIBLE
                if (abs(tx.rotationZRad) >= 0.001f) {
                    val cxLogical = boxXLogical + boxWLogical * 0.5f + tx.offsetXDp
                    val cyLogical = boxYLogical + boxHLogical * 0.5f + tx.offsetYDp
                    val (rotCxLogical, rotCyLogical) = projectWheel2dPoint(
                        px = cxLogical,
                        py = cyLogical,
                        viewportWidthDp = logicalViewportW,
                        viewportHeightDp = logicalViewportH,
                        thetaRad = tx.rotationZRad,
                    )
                    hostView.pivotX = pxW * 0.5f
                    hostView.pivotY = pxH * 0.5f
                    hostView.rotationY = 0f
                    hostView.rotation = Math.toDegrees(tx.rotationZRad.toDouble()).toFloat()
                    hostView.scaleX = tx.scaleX
                    hostView.scaleY = tx.scaleY
                    hostView.translationX = rotCxLogical * scalePxPerLogicalX - (pxLeft + pxW * 0.5f)
                    hostView.translationY = rotCyLogical * scalePxPerLogicalY - (pxTop + pxH * 0.5f)
                    hostView.alpha = tx.alpha
                } else if (abs(tx.rotationYRad) >= 0.001f) {
                    val midY = boxYLogical + boxHLogical * 0.5f
                    val (sxL, syL, wL) = projectCube3dPoint(
                        px = boxXLogical + tx.offsetXDp,
                        py = midY + tx.offsetYDp,
                        viewportWidthDp = logicalViewportW,
                        viewportHeightDp = logicalViewportH,
                        betaRad = tx.rotationYRad,
                    )
                    val (sxR, syR, wR) = projectCube3dPoint(
                        px = boxXLogical + boxWLogical + tx.offsetXDp,
                        py = midY + tx.offsetYDp,
                        viewportWidthDp = logicalViewportW,
                        viewportHeightDp = logicalViewportH,
                        betaRad = tx.rotationYRad,
                    )
                    val projCenterPxX = (sxL + sxR) * 0.5f * scalePxPerLogicalX
                    val projCenterPxY = (syL + syR) * 0.5f * scalePxPerLogicalY
                    val perspScale = (0.5f * (1f / wL + 1f / wR)).coerceIn(0.35f, 1.35f)
                    hostView.cameraDistance = width.toFloat().coerceAtLeast(360f) * 2.65f * density
                    hostView.pivotX = pxW * 0.5f
                    hostView.pivotY = pxH * 0.5f
                    hostView.rotation = 0f
                    hostView.rotationY = Math.toDegrees(tx.rotationYRad.toDouble()).toFloat()
                    hostView.scaleX = tx.scaleX * perspScale
                    hostView.scaleY = tx.scaleY * perspScale
                    hostView.translationX = projCenterPxX - (pxLeft + pxW * 0.5f)
                    hostView.translationY = projCenterPxY - (pxTop + pxH * 0.5f)
                    hostView.alpha = tx.alpha
                } else {
                    hostView.rotation = 0f
                    hostView.rotationY = 0f
                    hostView.translationX = tx.offsetXDp * scalePxPerLogicalX
                    hostView.translationY = tx.offsetYDp * scalePxPerLogicalY
                    hostView.scaleX = tx.scaleX
                    hostView.scaleY = tx.scaleY
                    hostView.alpha = tx.alpha
                }
            }
        }
        // Redraw freeform corner resize handles on top of the live widget views
        invalidate()
    }

    /** Screen-space rect of a mounted widget view (including live page-transition translation/scale). */
    private fun childVisualRect(child: View, out: RectF): RectF {
        val sw = child.width * child.scaleX
        val sh = child.height * child.scaleY
        val cx = child.left + child.pivotX + child.translationX
        val cy = child.top + child.pivotY + child.translationY
        val left = cx - child.pivotX * child.scaleX
        val top = cy - child.pivotY * child.scaleY
        out.set(left, top, left + sw, top + sh)
        return out
    }

    private fun findResizingChild(): View? {
        val targetId = activeResizeWidgetItemId
        for (i in childCount - 1 downTo 0) {
            val child = getChildAt(i)
            if (child.visibility != View.VISIBLE || child.alpha < 0.5f) continue
            if (abs(child.rotation) > 0.5f || abs(child.rotationY) > 0.5f) continue
            val itemId = itemIdByView[child] ?: continue
            if (itemId == targetId || isWidgetResizingActive(itemId)) return child
        }
        return null
    }

    /**
     * Returns the [WidgetResizeCorner] under `(rawX, rawY)` for the widget whose Resizer is open,
     * using generous `30dp` touch targets centred on each of the 4 corner handles.
     */
    private fun hitTestResizeCorner(rawX: Float, rawY: Float): Pair<String, WidgetResizeCorner>? {
        val child = findResizingChild() ?: return null
        val itemId = itemIdByView[child] ?: return null
        val r = childVisualRect(child, RectF())
        val touchR = 30f * density
        val corners = listOf(
            WidgetResizeCorner.TopLeft to (r.left to r.top),
            WidgetResizeCorner.TopRight to (r.right to r.top),
            WidgetResizeCorner.BottomLeft to (r.left to r.bottom),
            WidgetResizeCorner.BottomRight to (r.right to r.bottom),
        )
        var best: WidgetResizeCorner? = null
        var bestDist = Float.MAX_VALUE
        for ((corner, pt) in corners) {
            val d = hypot((rawX - pt.first).toDouble(), (rawY - pt.second).toDouble()).toFloat()
            if (d <= touchR && d < bestDist) {
                bestDist = d
                best = corner
            }
        }
        return best?.let { itemId to it }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val child = findResizingChild() ?: return
        val r = childVisualRect(child, RectF())
        val d = density
        // Luminous resize frame
        frameStrokePaint.strokeWidth = 2.2f * d
        canvas.drawRoundRect(r, 14f * d, 14f * d, frameStrokePaint)
        // 4 draggable corner handles
        val radius = 10f * d
        handleRingPaint.strokeWidth = 3f * d
        for ((hx, hy) in listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom)) {
            canvas.drawCircle(hx, hy + 1.5f * d, radius + 1.5f * d, handleShadowPaint)
            canvas.drawCircle(hx, hy, radius, handleFillPaint)
            canvas.drawCircle(hx, hy, radius, handleRingPaint)
        }
    }

    private fun hitTestVisibleWidgetId(rawX: Float, rawY: Float): String? {
        // A non-widget item stacked above the widget at this point wins; let the touch fall through.
        val topId = topHomeItemIdAt(rawToLogicalX(rawX), rawToLogicalY(rawY))
        for (i in childCount - 1 downTo 0) {
            val child = getChildAt(i)
            if (child.visibility != View.VISIBLE || child.alpha < 0.1f) continue
            val left = child.left + child.translationX
            val top = child.top + child.translationY
            val right = left + child.width * child.scaleX
            val bottom = top + child.height * child.scaleY
            if (rawX in left..right && rawY in top..bottom) {
                val id = itemIdByView[child]
                if (topId != null && id != topId) continue
                return id
            }
        }
        return null
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (visibility != View.VISIBLE || childCount == 0) return false

        val action = ev.actionMasked
        if (interceptingCornerResize) {
            val lx = rawToLogicalX(ev.x)
            val ly = rawToLogicalY(ev.y)
            when (action) {
                MotionEvent.ACTION_MOVE -> {
                    onWidgetCornerResizeMoved(lx, ly)
                    invalidate()
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL,
                -> {
                    interceptingCornerResize = false
                    widgetTouchDownActive = false
                    candidateWidgetId = null
                    onWidgetCornerResizeFinished(lx, ly, action == MotionEvent.ACTION_CANCEL)
                    invalidate()
                }
            }
            return true
        }
        if (interceptingWidgetDrag) {
            val lx = rawToLogicalX(ev.x)
            val ly = rawToLogicalY(ev.y)
            when (action) {
                MotionEvent.ACTION_MOVE -> onWidgetDragMoved(lx, ly)
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL,
                -> {
                    removeCallbacks(widgetGrabHoldRunnable)
                    widgetTouchDownActive = false
                    interceptingWidgetDrag = false
                    candidateWidgetId = null
                    onWidgetDragFinished(lx, ly, action == MotionEvent.ACTION_CANCEL)
                }
            }
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(widgetGrabHoldRunnable)
                // Corner handles of the widget whose Resizer is open take priority (they extend
                // slightly outside the widget so the user can grab them comfortably).
                val cornerHit = hitTestResizeCorner(ev.x, ev.y)
                if (cornerHit != null) {
                    val (itemId, corner) = cornerHit
                    if (onWidgetCornerResizeStarted(itemId, corner, rawToLogicalX(ev.x), rawToLogicalY(ev.y))) {
                        interceptingCornerResize = true
                        widgetTouchDownActive = false
                        candidateWidgetId = null
                        downRawX = ev.x
                        downRawY = ev.y
                        invalidate()
                        return true
                    }
                }
                val hitId = hitTestVisibleWidgetId(ev.x, ev.y) ?: return false
                candidateWidgetId = hitId
                widgetTouchDownActive = true
                interceptingWidgetDrag = false
                downRawX = ev.x
                downRawY = ev.y
                postDelayed(widgetGrabHoldRunnable, widgetGrabHoldTimeoutMs)
                super.dispatchTouchEvent(ev)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val cid = candidateWidgetId ?: return false
                val distPx = hypot((ev.x - downRawX).toDouble(), (ev.y - downRawY).toDouble()).toFloat()
                val slopPx = 12f * resources.displayMetrics.density.coerceAtLeast(1f)
                if (distPx > slopPx) {
                    removeCallbacks(widgetGrabHoldRunnable)
                    // If the widget's Resizer bar is already open, dragging moves the widget immediately!
                    if (isWidgetResizingActive(cid)) {
                        val lx = rawToLogicalX(downRawX)
                        val ly = rawToLogicalY(downRawY)
                        if (onWidgetGrabActivated(cid, lx, ly)) {
                            interceptingWidgetDrag = true
                            sendCancelToChildren()
                            onWidgetDragMoved(rawToLogicalX(ev.x), rawToLogicalY(ev.y))
                            return true
                        }
                    }
                    candidateWidgetId = null
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                removeCallbacks(widgetGrabHoldRunnable)
                widgetTouchDownActive = false
                val hadHit = candidateWidgetId != null || hitTestVisibleWidgetId(ev.x, ev.y) != null
                candidateWidgetId = null
                return if (hadHit) super.dispatchTouchEvent(ev) else false
            }
        }

        return if (hitTestVisibleWidgetId(ev.x, ev.y) != null) super.dispatchTouchEvent(ev) else false
    }
}
