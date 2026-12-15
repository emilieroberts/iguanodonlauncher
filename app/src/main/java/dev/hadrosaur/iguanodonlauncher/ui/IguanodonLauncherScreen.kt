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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import dev.hadrosaur.iguanodonlauncher.model.BackdropMode
import dev.hadrosaur.iguanodonlauncher.model.DockItem
import dev.hadrosaur.iguanodonlauncher.model.GlobalShaderMode
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.computePageTransform
import dev.hadrosaur.iguanodonlauncher.model.computeWallpaperScrollOffset
import dev.hadrosaur.iguanodonlauncher.model.resolveHomeItemLocalBounds
import dev.hadrosaur.iguanodonlauncher.model.resolveJellyfishColors
import iguanodon.compose.Alignment
import iguanodon.compose.Arrangement
import iguanodon.compose.Box
import iguanodon.compose.Color
import iguanodon.compose.Column
import iguanodon.compose.Dp
import iguanodon.compose.FontWeight
import iguanodon.compose.LocalIguanodonSession
import iguanodon.compose.MaterialExpressiveTheme
import iguanodon.compose.MaterialTheme
import iguanodon.compose.Modifier
import iguanodon.compose.RoundedCornerShape
import iguanodon.compose.Row
import iguanodon.compose.Spacer
import iguanodon.compose.Text
import iguanodon.compose.auroraLuminosity
import iguanodon.compose.background
import iguanodon.compose.border
import iguanodon.compose.bridge.IguanodonNativeBridge
import iguanodon.compose.clickable
import iguanodon.compose.clip
import iguanodon.compose.colorCyclingGlowbar
import iguanodon.compose.combinedClickable
import iguanodon.compose.dp
import iguanodon.compose.electricJellyfishBackdrop
import iguanodon.compose.fillMaxSize
import iguanodon.compose.fillMaxWidth
import iguanodon.compose.fireEmitter
import iguanodon.compose.globalCandlelightShader
import iguanodon.compose.globalFogShader
import iguanodon.compose.globalMonarchButterfliesShader
import iguanodon.compose.globalRaindropsShader
import iguanodon.compose.globalRisingSmokeShader
import iguanodon.compose.graphicsTransform
import iguanodon.compose.height
import iguanodon.compose.padding
import iguanodon.compose.size
import iguanodon.compose.sp
import iguanodon.compose.translucentJellyfishOverlay
import iguanodon.compose.waterRipple
import iguanodon.compose.weight
import iguanodon.compose.width
import kotlin.math.roundToInt

/**
 * Root 100% Hardware-Vulkan `@Composable` scene for `dev.hadrosaur.iguanodonlauncher`.
 */
@Composable
fun IguanodonLauncherRoot(
    controller: LauncherController,
    onHomeGridGeometryUpdated: (leftLogical: Float, topLogical: Float, widthLogical: Float, heightLogical: Float) -> Unit = { _, _, _, _ -> },
) {
    val settings = controller.settings
    val themeId = resolveIguanodonThemeId(settings.themeIdName)

    MaterialExpressiveTheme(
        themeId = themeId,
        darkTheme = settings.darkMode,
        fontScale = settings.fontScale,
    ) {
        CompositionLocalProvider(
            LocalLauncherBorderGlowDistance provides settings.borderGlowDistance,
            LocalLauncherBorderGlowIntensity provides settings.glowIntensity,
            LocalLauncherBorderGlowBrightness provides settings.borderGlowBrightness,
        ) {
        val session = LocalIguanodonSession.current
        val vw = (session?.viewportWidth ?: 540).toFloat()
        val vh = (session?.viewportHeight ?: 1160).toFloat()
        val topSafe = (session?.safeInsetTopDp ?: 28f).coerceAtLeast(16f)
        val bottomSafe = (session?.safeInsetBottomDp ?: 18f).coerceAtLeast(10f)

        val viewportW = vw.dp
        val viewportH = vh.dp

        // The top Clock/Search/Settings bar was removed from the Home page; keep a small breathing gap
        // under the status bar. Settings stay reachable via long-press on empty space or Pinch In.
        val topBarSlotH = 10f
        val pageDotsH = 24f
        val dockLeft = if (settings.dockShowBorder) 10f else 0f
        val dockActualW = if (settings.dockShowBorder) (vw - 20f).coerceAtLeast(240f) else vw.coerceAtLeast(240f)
        val dockColsTotal = settings.dockSlots.coerceIn(3, 7) + (if (settings.dockPages > 1) 1 else 0)
        val maxDockIconH = ((dockActualW - (if (settings.dockShowBorder) 16f else 0f)) / dockColsTotal.toFloat()).coerceAtLeast(44f)
        val effDockIconH = settings.iconSizeDp.coerceIn(40f, maxDockIconH)
        val dockH = if (!settings.dockEnabled) {
            0f
        } else if (settings.dockShowBorder) {
            effDockIconH + (if (settings.showDockLabels) 30f else 22f)
        } else {
            effDockIconH + (if (settings.showDockLabels) 20f else 6f)
        }
        val bottomChromeH = pageDotsH + (if (settings.dockEnabled) (dockH + 6f) else 0f) + 6f
        val desktopPageH = (vh - topSafe - bottomSafe - bottomChromeH).coerceAtLeast(280f)
        val gridLeft = when {
            !settings.dockShowBorder -> 2f
            settings.iconSizeDp >= 72f -> 4f
            else -> 10f
        }
        val gridTop = topSafe + topBarSlotH
        val gridW = (vw - gridLeft * 2f).coerceAtLeast(240f)
        val gridH = (desktopPageH - topBarSlotH).coerceAtLeast(220f)
        val dockTop = vh - bottomSafe - dockH

        SideEffect {
            controller.viewportSizeLogical[0] = vw
            controller.viewportSizeLogical[1] = vh
            controller.gridBoundsLogical[0] = gridLeft
            controller.gridBoundsLogical[1] = gridTop
            controller.gridBoundsLogical[2] = gridW
            controller.gridBoundsLogical[3] = gridH
            controller.dockBoundsLogical[0] = dockLeft
            controller.dockBoundsLogical[1] = dockTop
            controller.dockBoundsLogical[2] = dockActualW
            controller.dockBoundsLogical[3] = dockH
            onHomeGridGeometryUpdated(gridLeft, gridTop, gridW, gridH)
        }

        val activeOverlay = controller.overlayState
        val isFullScreenOverlay = activeOverlay is OverlayState.AppDrawer ||
            activeOverlay is OverlayState.SettingsStudio ||
            activeOverlay is OverlayState.WidgetPicker
        val homeInteractive = activeOverlay == OverlayState.None ||
            activeOverlay is OverlayState.WidgetResizer

        val wpOffset = computeWallpaperScrollOffset(
            continuousPage = controller.continuousHomePage,
            pageCount = settings.pageCount,
            mode = settings.wallpaperScrollMode,
        )
        val panoWidthDp = (vw * 2.20f).dp
        val panoShiftXDp = -wpOffset * (vw * 1.20f)

        Box(modifier = Modifier.size(viewportW, viewportH)) {
            // 1. Optional Panoramic Built-In Iguanodon Vulkan Shader Backdrop
            // (Omitted completely when BackdropMode.SystemWallpaperGlass is active so alpha == 0.0
            // lets Android's live/static wallpaper scroll natively via WallpaperManager!)
            when (settings.backdropMode) {
                BackdropMode.SystemWallpaperGlass -> {}
                BackdropMode.ElectricJellyfish -> {
                    val jelly = settings.resolveJellyfishColors()
                    Box(
                        modifier = Modifier
                            .size(panoWidthDp, viewportH)
                            .graphicsTransform(offsetXDp = panoShiftXDp)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .electricJellyfishBackdrop(
                                darkTheme = settings.darkMode,
                                tintColor = Color(jelly.primaryArgb),
                                rainbowCycle = jelly.rainbowCycle,
                            ),
                    )
                }
                BackdropMode.AuroraLuminosity -> {
                    Box(
                        modifier = Modifier
                            .size(panoWidthDp, viewportH)
                            .graphicsTransform(offsetXDp = panoShiftXDp)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .auroraLuminosity(intensity = settings.luminosityIntensity),
                    )
                }
                BackdropMode.WaterRipple -> {
                    Box(
                        modifier = Modifier
                            .size(panoWidthDp, viewportH)
                            .graphicsTransform(offsetXDp = panoShiftXDp)
                            .background(
                                if (settings.darkMode) Color(0xFF0A1626) else Color(0xFFDCEEFF),
                            )
                            .waterRipple(damping = 0.95f, frequency = 11f),
                    )
                }
                BackdropMode.ObsidianNeon -> {
                    Box(
                        modifier = Modifier
                            .size(panoWidthDp, viewportH)
                            .graphicsTransform(offsetXDp = panoShiftXDp)
                            .background(Color(0xFF0C0508))
                            .fireEmitter(intensity = 0.65f, turbulence = 0.75f),
                    )
                }
            }

            // 1B. Optional Translucent Bioluminescent Jellyfish on Existing Wallpaper ("Underneath" all
            // Home icons, folders, At-a-Glance clock, search bar, widgets, and dock, keeping alpha == 0.0
            // in empty space so Android's system/live wallpaper shines cleanly through!)
            if (settings.wallpaperJellyfishEnabled) {
                val jelly = settings.resolveJellyfishColors()
                Box(
                    modifier = Modifier
                        .size(panoWidthDp, viewportH)
                        .graphicsTransform(offsetXDp = panoShiftXDp)
                        .translucentJellyfishOverlay(
                            primaryColor = Color(jelly.primaryArgb),
                            secondaryColor = Color(jelly.secondaryArgb),
                            intensity = settings.wallpaperJellyfishIntensity,
                            rainbowCycle = jelly.rainbowCycle,
                        ),
                )
            }

            // 2. Main Home Screen Column (unmounted when a full-screen overlay like AppDrawer, SettingsStudio,
            // or WidgetPicker is active so translucent glass stays crystal-clear and touches can never leak!)
            if (!isFullScreenOverlay) {
                Column(
                    modifier = Modifier
                        .size(viewportW, viewportH)
                        .padding(
                            top = topSafe.dp,
                            bottom = bottomSafe.dp,
                        ),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 2A. Whole-Desktop Multi-Page Viewport (Clock/Search Header + App/Folder/Widget Grid
                    // mounted together on each unclipped 120Hz 3D Cube / Wheel / Transition page face!)
                    MultiPageAnimatedHomeGrid(
                        controller = controller,
                        pageW = viewportW,
                        pageH = desktopPageH.dp,
                        gridLeftDp = gridLeft,
                        gridW = gridW.dp,
                        gridH = gridH.dp,
                        interactive = homeInteractive,
                    )

                    // 2B. Stationary Foreground Bottom Chrome (Page Indicator Dots + Framed or Frameless Full-Width Dock)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HomePageIndicatorBar(
                            controller = controller,
                            interactive = homeInteractive,
                        )
                        if (settings.dockEnabled) {
                            PagedLuminousDock(
                                controller = controller,
                                dockWidth = dockActualW.dp,
                                dockHeight = dockH.dp,
                                interactive = homeInteractive,
                            )
                        }
                    }
                }

                // 2C. Floating Lifted 120Hz Drag-and-Drop Layer (Icons, Folders & Widget Halo)
                val activeDrag = controller.activeDrag
                if (activeDrag != null) {
                    FloatingItemDragOverlay(
                        controller = controller,
                        drag = activeDrag,
                        viewportW = viewportW,
                        viewportH = viewportH,
                        topSafe = topSafe.dp,
                    )
                }
            }

            // 2D. Global Non-Blocking Atmospheric Screen Shader (Raindrops, Fog, Rising Smoke, Candlelight).
            // Note: `GlobalShaderMode.Monarchs` renders a dedicated per-page flock inside
            // `MultiPageAnimatedHomeGrid` so each Home Screen keeps its own butterflies (paused
            // off-screen and lazy-loaded < 2 screens away).
            // Rendered with `event_mask == 0` so 100% of taps, swipes, and drags pass straight through!
            if (!isFullScreenOverlay &&
                settings.globalShader != GlobalShaderMode.None &&
                settings.globalShader != GlobalShaderMode.Monarchs
            ) {
                GlobalAtmosphericShaderLayer(
                    mode = settings.globalShader,
                    intensity = settings.globalShaderIntensity,
                    scale = settings.globalShaderScale,
                    density = settings.globalShaderDensity,
                    irregularity = settings.globalShaderIrregularity,
                    viewportW = viewportW,
                    viewportH = viewportH,
                )
            }

            // 3. Optional Live Vulkan Telemetry HUD (compact top-right pill below the status bar)
            if (!isFullScreenOverlay && settings.showPerfTelemetryHud) {
                VulkanTelemetryHudPill(
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe,
                    fallbackTargetFps = settings.maxRefreshRateFps,
                )
            }

            // 4. Active Modal / Sheet Overlays
            when (val ov = activeOverlay) {
                OverlayState.None -> {}
                OverlayState.AppDrawer -> AppDrawerOverlay(
                    controller = controller,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                OverlayState.UniversalSearch -> UniversalSearchOverlay(
                    controller = controller,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                OverlayState.HomeOptionsMenu -> HomeOptionsOverlay(
                    controller = controller,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                OverlayState.WidgetPicker -> WidgetPickerOverlay(
                    controller = controller,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                is OverlayState.WidgetResizer -> {
                    Box(
                        modifier = Modifier
                            .size(viewportW, viewportH)
                            .padding(bottom = (bottomSafe + dockH + 24f).dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        WidgetResizerFloatingBar(controller = controller, widgetItemId = ov.widgetItemId)
                    }
                }
                is OverlayState.OpenFolder -> OpenFolderOverlay(
                    controller = controller,
                    folderId = ov.folderId,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                is OverlayState.AppContextPopup -> AppContextPopupOverlay(
                    controller = controller,
                    popup = ov,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                is OverlayState.FolderPickerForApp -> FolderPickerOverlay(
                    controller = controller,
                    picker = ov,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                is OverlayState.RenameAppDialog -> RenameAppOverlay(
                    controller = controller,
                    dialog = ov,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
                is OverlayState.SettingsStudio -> LauncherSettingsStudioOverlay(
                    controller = controller,
                    activeTabIdx = ov.tabIndex,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    topSafe = topSafe.dp,
                    bottomSafe = bottomSafe.dp,
                )
            }

            // 5. Toast Status Pill (always rendered on top of any active screen/overlay)
            val toastMsg = controller.statusBannerMessage
            if (!toastMsg.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(viewportW, viewportH)
                        .padding(start = 24.dp, end = 24.dp, bottom = (bottomSafe + 24f).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Row(
                        modifier = Modifier
                            .height(42.dp)
                            .luminousGlassSurface(
                                settings = settings,
                                alphaOverride = 0.90f,
                                cornerRadius = 20.dp,
                                highlightAccent = true,
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = toastMsg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * Renders the Whole-Desktop Multi-Page Viewport (Home Grid),
 * evaluating [computePageTransform] (including hardware 3D perspective `rotationYRad` for
 * [dev.hadrosaur.iguanodonlauncher.model.ScreenTransitionEffect.Cube3D] and `CarouselTilt`)
 * simultaneously across active & neighboring pages at 120 FPS on Vulkan.
 */
@Composable
private fun MultiPageAnimatedHomeGrid(
    controller: LauncherController,
    pageW: Dp,
    pageH: Dp,
    gridLeftDp: Float,
    gridW: Dp,
    gridH: Dp,
    interactive: Boolean,
) {
    val settings = controller.settings
    val rows = settings.homeRows.coerceIn(4, 8)
    val cols = settings.homeCols.coerceIn(3, 7)
    val cellW = (gridW.value / cols.toFloat()).dp
    val cellH = (gridH.value / rows.toFloat()).dp
    val contPage = controller.continuousHomePage
    val orderedPages = (0 until settings.pageCount.coerceAtLeast(1))
        .sortedByDescending { kotlin.math.abs(it.toFloat() - contPage) }
    val monarchsEnabled = settings.globalShader == GlobalShaderMode.Monarchs
    val monIntensity = settings.globalShaderIntensity.coerceIn(0.12f, 1.0f)
    val monScale = settings.globalShaderScale.coerceIn(0.50f, 1.70f)
    val monDensity = settings.globalShaderDensity.coerceIn(0.10f, 1.0f)
    val monIrreg = settings.globalShaderIrregularity.coerceIn(0.0f, 1.0f)

    // Unclipped full-width Box so 3D perspective cube & 2D Wheel pages rotate cleanly edge-to-edge
    Box(
        modifier = Modifier.size(pageW, pageH),
    ) {
        for (pageIdx in orderedPages) {
            val delta = pageIdx.toFloat() - contPage
            val absDelta = kotlin.math.abs(delta)
            val tx = computePageTransform(
                effect = settings.screenTransition,
                pageDelta = delta,
                viewportWidthDp = pageW.value,
                viewportHeightDp = pageH.value,
            )
            // Pages < 2 screens away keep a zero-cost paused monarch clock resident while off-screen;
            // pages >= 2 screens away are completely lazy-unmounted and evicted!
            val keepPausedMonarchResident = monarchsEnabled && absDelta < 1.95f
            if (!tx.isVisible && !keepPausedMonarchResident) continue

            key(pageIdx) {
                val pageFlockSeed = pageIdx + 1
                if (!tx.isVisible) {
                    // Off-screen neighbor (< 2 screens away): zero-alpha paused keeper node
                    // (0 icons mounted, 0 CPU pose simulation, 0 GPU instances, clock frozen in place!)
                    Box(
                        modifier = Modifier
                            .size(pageW, pageH)
                            .graphicsTransform(alpha = 0f)
                            .globalMonarchButterfliesShader(
                                intensity = monIntensity,
                                density = monDensity,
                                variation = monIrreg,
                                sizeScale = monScale,
                                flockSeed = pageFlockSeed,
                                paused = true,
                            ),
                    )
                } else {
                    val pageItems = controller.homeItems.filter { it.page == pageIdx }
                    val activeDrag = controller.activeDrag
                    val draggedSourceId = activeDrag?.payload?.sourceId
                    val pageIsCurrent = interactive && absDelta < 0.35f && activeDrag == null

                    Box(
                        modifier = Modifier
                            .size(pageW, pageH)
                            .graphicsTransform(
                                offsetXDp = tx.offsetXDp,
                                offsetYDp = tx.offsetYDp,
                                scaleX = tx.scaleX,
                                scaleY = tx.scaleY,
                                alpha = tx.alpha,
                                rotationYRad = tx.rotationYRad,
                                rotationZRad = tx.rotationZRad,
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .size(pageW, pageH)
                                .padding(horizontal = gridLeftDp.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                    Spacer(modifier = Modifier.height(6.dp))

                    // Freeform & Grid-Capable Desktop Canvas Box
                    Box(
                        modifier = Modifier.size(gridW, gridH),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        // Empty-space wallpaper touch receiver (hold 460ms on empty space opens Home Options)
                        Box(
                            modifier = Modifier
                                .size(gridW, gridH)
                                .longPressOnly(enabled = pageIsCurrent) {
                                    controller.openHomeOptionsMenu()
                                },
                        )

                        // Drop target landing indicator on the active page while dragging
                        if (activeDrag != null && activeDrag.hasMovedPastSlop && pageIdx == controller.activeHomePage) {
                            val gLeft = controller.gridBoundsLogical[0]
                            val gTop = controller.gridBoundsLogical[1]
                            val dTop = controller.dockBoundsLogical[1]
                            val inDockBand = settings.dockEnabled && dTop > 20f && activeDrag.currentLogicalY >= (dTop - 10f)
                            if (!inDockBand) {
                                val spanX = when (val p = activeDrag.payload) {
                                    is DragPayload.HomeItemPayload -> p.item.spanX.coerceIn(1, cols)
                                    is DragPayload.DockAppPayload -> 1
                                }
                                val spanY = when (val p = activeDrag.payload) {
                                    is DragPayload.HomeItemPayload -> p.item.spanY.coerceIn(1, rows)
                                    is DragPayload.DockAppPayload -> 1
                                }
                                val isHomePayload = activeDrag.payload is DragPayload.HomeItemPayload
                                val boxW = if (isHomePayload) activeDrag.itemWidthDp.coerceIn(cellW.value * 0.5f, gridW.value) else spanX * cellW.value
                                val boxH = if (isHomePayload) activeDrag.itemHeightDp.coerceIn(cellH.value * 0.5f, gridH.value) else spanY * cellH.value
                                val rawLx = ((activeDrag.currentLogicalX - activeDrag.grabOffsetXDp) - gLeft)
                                    .coerceIn(0f, (gridW.value - boxW).coerceAtLeast(0f))
                                val rawLy = ((activeDrag.currentLogicalY - activeDrag.grabOffsetYDp) - gTop)
                                    .coerceIn(0f, (gridH.value - boxH).coerceAtLeast(0f))
                                val previewX = if (settings.freeformPlacement) {
                                    rawLx
                                } else {
                                    (rawLx / cellW.value).roundToInt().coerceIn(0, (cols - spanX).coerceAtLeast(0)) * cellW.value
                                }
                                val previewY = if (settings.freeformPlacement) {
                                    rawLy
                                } else {
                                    (rawLy / cellH.value).roundToInt().coerceIn(0, (rows - spanY).coerceAtLeast(0)) * cellH.value
                                }
                                Box(
                                    modifier = Modifier
                                        .size(boxW.dp, boxH.dp)
                                        .graphicsTransform(offsetXDp = previewX, offsetYDp = previewY)
                                        .padding(3.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            RoundedCornerShape(20.dp),
                                        )
                                        .border(
                                            1.6.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                            RoundedCornerShape(20.dp),
                                        ),
                                )
                            }
                        }

                        for (item in pageItems) {
                            key(item.id) {
                                val bounds = resolveHomeItemLocalBounds(
                                    item = item,
                                    gridWidthDp = gridW.value,
                                    gridHeightDp = gridH.value,
                                    rows = rows,
                                    cols = cols,
                                    freeformEnabled = settings.freeformPlacement,
                                )
                                val isBeingDragged = (draggedSourceId == item.id)
                                val itemAlpha = if (isBeingDragged) 0.22f else 1f
                                val posModifier = Modifier.graphicsTransform(
                                    offsetXDp = bounds.xDp,
                                    offsetYDp = bounds.yDp,
                                    alpha = itemAlpha,
                                )

                                when (item) {
                                    is HomeItem.AppShortcutItem -> {
                                        val app = controller.resolveApp(item.packageName, item.activityName, item.userSerial)
                                        val fallback = item.customLabel
                                            ?: app?.label
                                            ?: item.packageName.substringAfterLast('.')
                                        VulkanAppIconCell(
                                            controller = controller,
                                            packageName = item.packageName,
                                            activityName = item.activityName,
                                            userSerial = item.userSerial,
                                            fallbackLabel = fallback,
                                            showLabel = settings.showHomeLabels,
                                            cellWidth = bounds.widthDp.dp,
                                            cellHeight = bounds.heightDp.dp,
                                            enabled = pageIsCurrent,
                                            modifier = posModifier,
                                            onClick = {
                                                controller.repository.launchApp(
                                                    item.packageName,
                                                    item.activityName,
                                                    app?.userSerial ?: 0L,
                                                )
                                            },
                                            onLongClick = {
                                                val resolved = app ?: dev.hadrosaur.iguanodonlauncher.model.AppEntry(
                                                    packageName = item.packageName,
                                                    activityName = item.activityName,
                                                    label = fallback,
                                                )
                                                controller.openAppLongPressMenu(
                                                    app = resolved,
                                                    sourceHomeItemId = item.id,
                                                )
                                            },
                                        )
                                    }

                                    is HomeItem.FolderItem -> {
                                        VulkanFolderCell(
                                            controller = controller,
                                            folder = item,
                                            cellWidth = bounds.widthDp.dp,
                                            cellHeight = bounds.heightDp.dp,
                                            enabled = pageIsCurrent,
                                            modifier = posModifier,
                                            onClick = { controller.openFolder(item.id) },
                                            onLongClick = { controller.openFolder(item.id) },
                                        )
                                    }

                                    is HomeItem.WidgetItem -> {
                                        val isResizing = (controller.overlayState as? OverlayState.WidgetResizer)?.widgetItemId == item.id
                                        Box(
                                            modifier = posModifier
                                                .size(bounds.widthDp.dp, bounds.heightDp.dp)
                                                .padding(3.dp)
                                                .let { mod ->
                                                    if (isResizing) {
                                                        mod.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                                                            .colorCyclingGlowbar()
                                                    } else {
                                                        mod
                                                    }
                                                }
                                                .longPressOnly(enabled = pageIsCurrent) {
                                                    controller.openWidgetResizer(item.id)
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                        }

                        if (monarchsEnabled) {
                            // Dedicated per-page Monarch Butterfly flock (non-interactive `event_mask == 0`):
                            // moves, slides, and 3D-rotates with this Home Screen and perches only on this screen's icons!
                            Box(
                                modifier = Modifier
                                    .size(pageW, pageH)
                                    .globalMonarchButterfliesShader(
                                        intensity = monIntensity,
                                        density = monDensity,
                                        variation = monIrreg,
                                        sizeScale = monScale,
                                        flockSeed = pageFlockSeed,
                                        paused = false,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePageIndicatorBar(
    controller: LauncherController,
    interactive: Boolean,
) {
    val count = controller.settings.pageCount.coerceAtLeast(1)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (p in 0 until count) {
            val isSelected = p == controller.activeHomePage
            val isDefault = p == controller.settings.defaultHomePage
            val pillW = if (isSelected) 30.dp else 14.dp
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(pillW, 20.dp)
                    .clickable(enabled = interactive) { controller.animateToHomePage(p) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(pillW, 7.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            if (isSelected) scheme.primary else Color.White.copy(alpha = if (isDefault) 0.58f else 0.32f),
                            RoundedCornerShape(99.dp),
                        )
                        .let { if (isSelected) it.colorCyclingGlowbar(cycleSpeedHz = 0.08f, bloomRadiusPx = 6f) else it },
                )
            }
        }
    }
}

@Composable
private fun PagedLuminousDock(
    controller: LauncherController,
    dockWidth: Dp,
    dockHeight: Dp,
    interactive: Boolean,
) {
    val settings = controller.settings
    val slots = settings.dockSlots.coerceIn(3, 7)
    val hasMultiDockPages = settings.dockPages > 1
    val extraControlsCount = if (hasMultiDockPages) 1 else 0
    val totalCols = slots + extraControlsCount
    val hPad = if (settings.dockShowBorder) 8f else 0f
    val vPad = if (settings.dockShowBorder) 4f else 1f
    val slotW = ((dockWidth.value - hPad * 2f) / totalCols.toFloat()).coerceAtLeast(44f).dp
    val slotH = (dockHeight.value - vPad * 2f).coerceAtLeast(44f).dp
    val maxSlotIcon = minOf(
        slotW.value - 2f,
        slotH.value - (if (settings.showDockLabels) (settings.labelFontSizeSp + 5f) else 2f),
    ).coerceAtLeast(38f)
    val rawDockIcon = if (settings.dockShowBorder) settings.iconSizeDp * 0.95f else settings.iconSizeDp
    val iconSz = rawDockIcon.coerceIn(38f, maxSlotIcon).dp

    val pageDockItems = controller.dockItems
        .filter { it.dockPage == controller.activeDockPage }
        .associateBy { it.slot }

    val dockModifier = Modifier
        .size(dockWidth, dockHeight)
        .let { base ->
            if (settings.dockShowBorder) {
                base.luminousGlassSurface(
                    settings = settings,
                    alphaOverride = settings.dockGlassAlpha,
                    cornerRadius = 28.dp,
                )
            } else {
                base
            }
        }
        .padding(horizontal = hPad.dp, vertical = vPad.dp)

    Row(
        modifier = dockModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (slotIdx in 0 until slots) {
            when (val dItem = pageDockItems[slotIdx]) {
                is DockItem.DockAppItem -> {
                    val app = controller.resolveApp(dItem.packageName, dItem.activityName, dItem.userSerial)
                    val fallback = dItem.customLabel ?: app?.label ?: dItem.packageName.substringAfterLast('.')
                    val isBeingDragged = controller.activeDrag?.payload?.sourceId == dItem.id
                    VulkanAppIconCell(
                        controller = controller,
                        packageName = dItem.packageName,
                        activityName = dItem.activityName,
                        userSerial = dItem.userSerial,
                        fallbackLabel = fallback,
                        showLabel = settings.showDockLabels,
                        cellWidth = slotW,
                        cellHeight = slotH,
                        iconSize = iconSz,
                        enabled = interactive && controller.activeDrag == null,
                        modifier = if (isBeingDragged) Modifier.graphicsTransform(alpha = 0.22f) else Modifier,
                        onClick = {
                            controller.repository.launchApp(
                                dItem.packageName,
                                dItem.activityName,
                                app?.userSerial ?: 0L,
                            )
                        },
                        onLongClick = {
                            val resolved = app ?: dev.hadrosaur.iguanodonlauncher.model.AppEntry(
                                packageName = dItem.packageName,
                                activityName = dItem.activityName,
                                label = fallback,
                            )
                            controller.openAppLongPressMenu(
                                app = resolved,
                                sourceDockItemId = dItem.id,
                            )
                        },
                    )
                }
                is DockItem.DockFolderItem -> {
                    Box(
                        modifier = Modifier
                            .size(slotW, slotH)
                            .clickable(enabled = interactive) { controller.openAppDrawer() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "Dir", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                null -> {
                    Box(
                        modifier = Modifier
                            .size(slotW, slotH)
                            .longPressOnly(enabled = interactive) {
                                controller.openHomeOptionsMenu()
                            },
                    )
                }
            }
        }

        if (hasMultiDockPages) {
            Box(
                modifier = Modifier
                    .size(slotW, slotH)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f), RoundedCornerShape(18.dp))
                    .clickable(enabled = interactive) { controller.cycleDockPage() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${controller.activeDockPage + 1}/${settings.dockPages}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Renders the 120Hz lifted floating preview of an App Icon, Folder, or Widget Halo directly
 * beneath the user's finger while dragging freely across the Home Screen and pages.
 */
@Composable
private fun FloatingItemDragOverlay(
    controller: LauncherController,
    drag: ActiveDragSession,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp,
) {
    val settings = controller.settings
    val floatX = (drag.currentLogicalX - drag.grabOffsetXDp)
        .coerceIn(-drag.itemWidthDp * 0.25f, viewportW.value - drag.itemWidthDp * 0.75f)
    val floatY = (drag.currentLogicalY - drag.grabOffsetYDp)
        .coerceIn(0f, (viewportH.value - drag.itemHeightDp * 0.5f).coerceAtLeast(0f))

    Box(
        modifier = Modifier.size(viewportW, viewportH),
        contentAlignment = Alignment.TopStart,
    ) {
        // Top guidance pill (non-interactive so it never steals touch stream)
        val bannerText = if (!drag.hasMovedPastSlop) {
            "Move finger to place freely | Lift for Options"
        } else if (settings.freeformPlacement) {
            "Freeform Move (Page ${controller.activeHomePage + 1}/${settings.pageCount}) | Screen Edge = Flip Page"
        } else {
            "Grid Snap Move (Page ${controller.activeHomePage + 1}/${settings.pageCount}) | Screen Edge = Flip Page"
        }
        Box(
            modifier = Modifier
                .size(viewportW, (topSafe.value + 52f).dp)
                .padding(start = 14.dp, top = topSafe + 6.dp, end = 14.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .luminousGlassSurface(
                        settings = settings,
                        alphaOverride = 0.90f,
                        cornerRadius = 18.dp,
                        highlightAccent = true,
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = bannerText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }

        // Lifted floating item preview tracking finger 1:1
        val liftMod = Modifier.graphicsTransform(
            offsetXDp = floatX,
            offsetYDp = floatY,
            scaleX = 1.12f,
            scaleY = 1.12f,
            alpha = 0.96f,
        )
        when (val payload = drag.payload) {
            is DragPayload.HomeItemPayload -> when (val item = payload.item) {
                is HomeItem.AppShortcutItem -> {
                    val app = controller.resolveApp(item.packageName, item.activityName, item.userSerial)
                    val fallback = item.customLabel ?: app?.label ?: item.packageName.substringAfterLast('.')
                    VulkanAppIconCell(
                        controller = controller,
                        packageName = item.packageName,
                        activityName = item.activityName,
                        userSerial = item.userSerial,
                        fallbackLabel = fallback,
                        showLabel = settings.showHomeLabels,
                        cellWidth = drag.itemWidthDp.dp,
                        cellHeight = drag.itemHeightDp.dp,
                        enabled = false,
                        modifier = liftMod,
                        onClick = {},
                        onLongClick = {},
                    )
                }
                is HomeItem.FolderItem -> {
                    VulkanFolderCell(
                        controller = controller,
                        folder = item,
                        cellWidth = drag.itemWidthDp.dp,
                        cellHeight = drag.itemHeightDp.dp,
                        enabled = false,
                        modifier = liftMod,
                        onClick = {},
                        onLongClick = {},
                    )
                }
                is HomeItem.WidgetItem -> {
                    // Luminous glass halo frame floating right beneath the moving live AppWidgetHostView
                    Box(
                        modifier = Modifier
                            .size(drag.itemWidthDp.dp, drag.itemHeightDp.dp)
                            .graphicsTransform(
                                offsetXDp = floatX,
                                offsetYDp = floatY,
                                scaleX = 1.04f,
                                scaleY = 1.04f,
                            )
                            .padding(2.dp)
                            .border(2.2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                            .colorCyclingGlowbar(cycleSpeedHz = 0.12f, bloomRadiusPx = 10f),
                    )
                }
            }
            is DragPayload.DockAppPayload -> {
                val dApp = payload.item
                val app = controller.resolveApp(dApp.packageName, dApp.activityName, dApp.userSerial)
                val fallback = dApp.customLabel ?: app?.label ?: dApp.packageName.substringAfterLast('.')
                VulkanAppIconCell(
                    controller = controller,
                    packageName = dApp.packageName,
                    activityName = dApp.activityName,
                    userSerial = dApp.userSerial,
                    fallbackLabel = fallback,
                    showLabel = true,
                    cellWidth = drag.itemWidthDp.dp,
                    cellHeight = drag.itemHeightDp.dp,
                    enabled = false,
                    modifier = liftMod,
                    onClick = {},
                    onLongClick = {},
                )
            }
        }
    }
}

/**
 * Full-screen non-interactive (`event_mask == 0`) Global Atmospheric Screen Shader overlay.
 */
@Composable
private fun GlobalAtmosphericShaderLayer(
    mode: GlobalShaderMode,
    intensity: Float,
    scale: Float,
    density: Float,
    irregularity: Float,
    viewportW: Dp,
    viewportH: Dp,
) {
    val effIntensity = intensity.coerceIn(0.12f, 1.0f)
    val effScale = scale.coerceIn(0.50f, 1.70f)
    val effDensity = density.coerceIn(0.10f, 1.0f)
    val effIrreg = irregularity.coerceIn(0.0f, 1.0f)
    val shaderMod = when (mode) {
        GlobalShaderMode.None -> return
        GlobalShaderMode.Raindrops -> Modifier.globalRaindropsShader(effIntensity, effDensity, effIrreg, effScale)
        GlobalShaderMode.Fog -> Modifier.globalFogShader(effIntensity, effDensity, effIrreg, effScale)
        GlobalShaderMode.RisingSmoke -> Modifier.globalRisingSmokeShader(effIntensity, effDensity, effIrreg, effScale)
        GlobalShaderMode.Candlelight -> Modifier.globalCandlelightShader(effIntensity, effDensity, effIrreg, effScale)
        GlobalShaderMode.Monarchs -> Modifier.globalMonarchButterfliesShader(effIntensity, effDensity, effIrreg, effScale)
    }
    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .then(shaderMod),
    )
}

private fun formatTelemetryHudText(frameMs: Float, targetFps: Int): String {
    val roundedTenths = (frameMs.coerceAtLeast(0f) * 10f).roundToInt()
    val whole = roundedTenths / 10
    val frac = roundedTenths % 10
    val backendTag = if (IguanodonNativeBridge.isNativeLoaded) "Vulkan" else "Compose"
    return "$backendTag $whole.${frac}ms | ${targetFps}Hz"
}

/**
 * Compact, non-blocking (`event_mask == 0`) live frame telemetry pill anchored in the top-right
 * corner directly below the status bar. Uses a fixed-height [Row] rather than `PerfOverlay`'s
 * unmeasured `Surface` so `Box` wraps the pill tightly to its text instead of stretching full-screen.
 */
@Composable
fun VulkanTelemetryHudPill(
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Float,
    fallbackTargetFps: Int = 120,
) {
    val session = LocalIguanodonSession.current
    var sampledFrameMs by remember { mutableFloatStateOf(session?.latestFrameMs ?: 0f) }
    var sampledTargetFps by remember { mutableIntStateOf(session?.targetFps ?: fallbackTargetFps) }

    LaunchedEffect(session) {
        if (session == null) return@LaunchedEffect
        var lastSampleNanos = 0L
        var seenFirstFrame = false
        while (true) {
            val frameNanos = withFrameNanos { it }
            if (!seenFirstFrame) {
                seenFirstFrame = true
                if (session.latestFrameMs > 0f) {
                    val nextMs = session.latestFrameMs
                    val nextFps = session.targetFps
                    if (formatTelemetryHudText(nextMs, nextFps) != formatTelemetryHudText(sampledFrameMs, sampledTargetFps)) {
                        sampledFrameMs = nextMs
                        sampledTargetFps = nextFps
                    }
                    lastSampleNanos = frameNanos
                }
                continue
            }
            if (lastSampleNanos == 0L || (frameNanos - lastSampleNanos) >= 250_000_000L) {
                val nextMs = session.latestFrameMs
                val nextFps = session.targetFps
                if (formatTelemetryHudText(nextMs, nextFps) != formatTelemetryHudText(sampledFrameMs, sampledTargetFps)) {
                    sampledFrameMs = nextMs
                    sampledTargetFps = nextFps
                }
                lastSampleNanos = frameNanos
            }
        }
    }

    val displayFps = if (session != null) sampledTargetFps else fallbackTargetFps
    val hudText = formatTelemetryHudText(sampledFrameMs, displayFps)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .padding(top = (topSafe + 4f).dp, end = 12.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        Row(
            modifier = Modifier
                .height(28.dp)
                .background(scheme.surface.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
                .border(1.dp, scheme.outline.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = hudText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
