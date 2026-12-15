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

package dev.hadrosaur.iguanodonlauncher.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Categorization tabs for the App Drawer.
 */
@Serializable
enum class AppCategory(val displayName: String) {
    All("All Apps"),
    Social("Social"),
    Productivity("Work"),
    Media("Media"),
    Games("Games"),
    Utilities("Tools"),
    Hidden("Hidden"),
}

/**
 * Installed launchable application entry discovered via Android `LauncherApps`.
 */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val userSerial: Long = 0L,
    val label: String,
    val category: AppCategory = AppCategory.Utilities,
    val isSystemApp: Boolean = false,
    val installTimeMs: Long = 0L,
    /** `true` when this launchable activity belongs to a Work (managed) profile rather than the personal user. */
    val isWorkProfile: Boolean = false,
) {
    val componentKey: String get() = "$packageName/$activityName"
}

/**
 * Personal / Work profile tab shown at the top of the App Drawer when a Work profile exists.
 */
enum class DrawerProfileTab(val displayName: String) {
    Personal("Personal"),
    Work("Work"),
}

/**
 * Dynamic or manifest Android App Shortcut (shown on long-press of an app icon).
 */
data class AppShortcutEntry(
    val id: String,
    val packageName: String,
    val label: String,
    val userSerial: Long = 0L,
)

/**
 * Installed third-party compatible Icon Pack metadata.
 */
data class InstalledIconPack(
    val packageName: String,
    val label: String,
)

/**
 * Pre-rasterized straight-alpha RGBA8888 bitmap ready for Iguanodon's Vulkan `DynamicImageAtlas`.
 */
class RgbaIconBitmap(
    val key: String,
    val width: Int,
    val height: Int,
    val rgbaBytes: ByteArray,
    val isPlaceholder: Boolean = false,
)

@Serializable
data class FolderMember(
    val packageName: String,
    val activityName: String,
    val customLabel: String? = null,
    /** Profile serial this member belongs to (-1 = unknown / legacy). */
    val userSerial: Long = -1L,
) {
    val componentKey: String get() = "$packageName/$activityName"
}

@Serializable
enum class FolderCoverStyle(val displayName: String) {
    Grid2x2("2x2 Glass Grid"),
    DiagonalStack("Cascading Stack"),
    LuminosityRing("Luminosity Halo"),
}

/**
 * Polymorphic items placed on the Multi-Page Home Desktop (supporting both grid-snapped `(row, col)`
 * and freeform floating normalized coordinates `(freeX, freeY)` in `0.0f..1.0f`).
 */
@Serializable
sealed class HomeItem {
    abstract val id: String
    abstract val page: Int
    abstract val row: Int
    abstract val col: Int
    open val spanX: Int get() = 1
    open val spanY: Int get() = 1
    open val freeX: Float? get() = null
    open val freeY: Float? get() = null

    fun withPlacement(
        page: Int = this.page,
        row: Int = this.row,
        col: Int = this.col,
        freeX: Float? = this.freeX,
        freeY: Float? = this.freeY,
        clearFreeSize: Boolean = false,
    ): HomeItem = when (this) {
        is AppShortcutItem -> copy(page = page, row = row, col = col, freeX = freeX, freeY = freeY)
        is FolderItem -> copy(page = page, row = row, col = col, freeX = freeX, freeY = freeY)
        is WidgetItem -> copy(
            page = page,
            row = row,
            col = col,
            freeX = freeX,
            freeY = freeY,
            freeW = if (clearFreeSize) null else this.freeW,
            freeH = if (clearFreeSize) null else this.freeH,
        )
    }

    @Serializable
    @SerialName("app")
    data class AppShortcutItem(
        override val id: String,
        override val page: Int,
        override val row: Int,
        override val col: Int,
        val packageName: String,
        val activityName: String,
        val customLabel: String? = null,
        override val freeX: Float? = null,
        override val freeY: Float? = null,
        /** Profile serial of the app (-1 = unknown / legacy). */
        val userSerial: Long = -1L,
    ) : HomeItem() {
        val componentKey: String get() = "$packageName/$activityName"
    }

    @Serializable
    @SerialName("folder")
    data class FolderItem(
        override val id: String,
        override val page: Int,
        override val row: Int,
        override val col: Int,
        val title: String,
        val accentArgb: Int = 0xFF3CEAD8.toInt(),
        val coverStyle: FolderCoverStyle = FolderCoverStyle.Grid2x2,
        val swipeUpOpensFirstApp: Boolean = true,
        val members: List<FolderMember> = emptyList(),
        override val freeX: Float? = null,
        override val freeY: Float? = null,
    ) : HomeItem()

    @Serializable
    @SerialName("widget")
    data class WidgetItem(
        override val id: String,
        override val page: Int,
        override val row: Int,
        override val col: Int,
        override val spanX: Int = 4,
        override val spanY: Int = 2,
        val appWidgetId: Int,
        val providerPackage: String,
        val providerClass: String,
        val label: String,
        override val freeX: Float? = null,
        override val freeY: Float? = null,
        val freeW: Float? = null,
        val freeH: Float? = null,
    ) : HomeItem()
}

enum class WidgetResizeCorner {
    TopLeft,
    TopRight,
    BottomLeft,
    BottomRight,
}

data class HomeItemBounds(
    val xDp: Float,
    val yDp: Float,
    val widthDp: Float,
    val heightDp: Float,
)

/**
 * Computes new freeform local bounds `(xDp, yDp, widthDp, heightDp)` inside `(gridWidthDp x gridHeightDp)`
 * when dragging [corner] by `(deltaXDp, deltaYDp)` while keeping the opposite corner anchored.
 */
fun computeFreeformCornerResizedBounds(
    startBounds: HomeItemBounds,
    corner: WidgetResizeCorner,
    deltaXDp: Float,
    deltaYDp: Float,
    gridWidthDp: Float,
    gridHeightDp: Float,
    minWidthDp: Float = 64f,
    minHeightDp: Float = 60f,
): HomeItemBounds {
    val gw = gridWidthDp.coerceAtLeast(1f)
    val gh = gridHeightDp.coerceAtLeast(1f)
    val minW = minWidthDp.coerceIn(32f, gw)
    val minH = minHeightDp.coerceIn(32f, gh)

    val sLeft = startBounds.xDp.coerceIn(0f, (gw - minW).coerceAtLeast(0f))
    val sTop = startBounds.yDp.coerceIn(0f, (gh - minH).coerceAtLeast(0f))
    val sRight = (startBounds.xDp + startBounds.widthDp).coerceIn((sLeft + minW).coerceAtMost(gw), gw)
    val sBottom = (startBounds.yDp + startBounds.heightDp).coerceIn((sTop + minH).coerceAtMost(gh), gh)

    val (left, top, right, bottom) = when (corner) {
        WidgetResizeCorner.TopLeft -> {
            val l = (sLeft + deltaXDp).coerceIn(0f, (sRight - minW).coerceAtLeast(0f))
            val t = (sTop + deltaYDp).coerceIn(0f, (sBottom - minH).coerceAtLeast(0f))
            floatArrayOf(l, t, sRight, sBottom)
        }
        WidgetResizeCorner.TopRight -> {
            val r = (sRight + deltaXDp).coerceIn((sLeft + minW).coerceAtMost(gw), gw)
            val t = (sTop + deltaYDp).coerceIn(0f, (sBottom - minH).coerceAtLeast(0f))
            floatArrayOf(sLeft, t, r, sBottom)
        }
        WidgetResizeCorner.BottomLeft -> {
            val l = (sLeft + deltaXDp).coerceIn(0f, (sRight - minW).coerceAtLeast(0f))
            val b = (sBottom + deltaYDp).coerceIn((sTop + minH).coerceAtMost(gh), gh)
            floatArrayOf(l, sTop, sRight, b)
        }
        WidgetResizeCorner.BottomRight -> {
            val r = (sRight + deltaXDp).coerceIn((sLeft + minW).coerceAtMost(gw), gw)
            val b = (sBottom + deltaYDp).coerceIn((sTop + minH).coerceAtMost(gh), gh)
            floatArrayOf(sLeft, sTop, r, b)
        }
    }
    return HomeItemBounds(
        xDp = left,
        yDp = top,
        widthDp = (right - left).coerceAtLeast(minW),
        heightDp = (bottom - top).coerceAtLeast(minH),
    )
}

/**
 * Resolves the exact local logical bounding box `(xDp, yDp, widthDp, heightDp)` inside the desktop
 * canvas `(gridWidthDp x gridHeightDp)` for any [HomeItem], honoring freeform coordinates and
 * freeform corner-resized widget dimensions (`freeW`, `freeH`), falling back cleanly to `(row, col)`
 * grid slots otherwise.
 */
fun resolveHomeItemLocalBounds(
    item: HomeItem,
    gridWidthDp: Float,
    gridHeightDp: Float,
    rows: Int,
    cols: Int,
    freeformEnabled: Boolean,
): HomeItemBounds {
    val safeRows = rows.coerceAtLeast(1)
    val safeCols = cols.coerceAtLeast(1)
    val gw = gridWidthDp.coerceAtLeast(1f)
    val gh = gridHeightDp.coerceAtLeast(1f)
    val cellW = gw / safeCols.toFloat()
    val cellH = gh / safeRows.toFloat()
    val hasCustomWidgetSize = item is HomeItem.WidgetItem && (item.freeW != null || item.freeH != null)
    val minW = 64f.coerceAtMost(gw)
    val minH = 60f.coerceAtMost(gh)
    val spanW = if (item is HomeItem.WidgetItem && item.freeW != null && (freeformEnabled || hasCustomWidgetSize)) {
        (item.freeW * gw).coerceIn(minW, gw)
    } else {
        item.spanX.coerceIn(1, safeCols) * cellW
    }
    val spanH = if (item is HomeItem.WidgetItem && item.freeH != null && (freeformEnabled || hasCustomWidgetSize)) {
        (item.freeH * gh).coerceIn(minH, gh)
    } else {
        item.spanY.coerceIn(1, safeRows) * cellH
    }
    val maxX = (gw - spanW).coerceAtLeast(0f)
    val maxY = (gh - spanH).coerceAtLeast(0f)

    val fx = item.freeX
    val fy = item.freeY
    return if ((freeformEnabled || hasCustomWidgetSize) && fx != null && fy != null) {
        HomeItemBounds(
            xDp = (fx * gw).coerceIn(0f, maxX),
            yDp = (fy * gh).coerceIn(0f, maxY),
            widthDp = spanW,
            heightDp = spanH,
        )
    } else {
        val clampedCol = item.col.coerceIn(0, (safeCols - item.spanX.coerceIn(1, safeCols)).coerceAtLeast(0))
        val clampedRow = item.row.coerceIn(0, (safeRows - item.spanY.coerceIn(1, safeRows)).coerceAtLeast(0))
        HomeItemBounds(
            xDp = (clampedCol * cellW).coerceIn(0f, maxX),
            yDp = (clampedRow * cellH).coerceIn(0f, maxY),
            widthDp = spanW,
            heightDp = spanH,
        )
    }
}

/**
 * Items placed in the Paged Refractive Glass Dock.
 */
@Serializable
sealed class DockItem {
    abstract val id: String
    abstract val dockPage: Int
    abstract val slot: Int

    @Serializable
    @SerialName("dock_app")
    data class DockAppItem(
        override val id: String,
        override val dockPage: Int,
        override val slot: Int,
        val packageName: String,
        val activityName: String,
        val customLabel: String? = null,
        /** Profile serial of the app (-1 = unknown / legacy). */
        val userSerial: Long = -1L,
    ) : DockItem() {
        val componentKey: String get() = "$packageName/$activityName"
    }

    @Serializable
    @SerialName("dock_folder")
    data class DockFolderItem(
        override val id: String,
        override val dockPage: Int,
        override val slot: Int,
        val title: String,
        val members: List<FolderMember>,
    ) : DockItem()
}

/**
 * 8 Hardware-Accelerated 120Hz Screen-Changing Animations (evaluated identically for Vulkan home
 * pages and overlaid Android `AppWidgetHostView`s, always settling to a clean single screen).
 */
@Serializable
enum class ScreenTransitionEffect(val displayName: String, val subtitle: String) {
    Cube3D("3D Prism Cube", "3D perspective cube rotating the whole desktop screen"),
    Wheel("Wheel", "Rotates around the middle-bottom center axis as the next screen wheels in"),
    GlassSlide("Glass Slide", "Crisp edge-to-edge 120Hz glide with clean single-screen settle"),
    CardStack("Card Stack", "Incoming screen glides cleanly in as outgoing screen clears away"),
    CarouselTilt("Carousel Showcase", "3D tilted panoramic glide clearing completely to a single screen"),
    ZoomLuminosity("Zoom & Luminosity", "Clean sequential focal dissolve with zero screen overlap"),
    AccordionFold("Accordion Fold", "3D inward-hinged fold that clears cleanly to a single screen"),
    ParallaxWave("Parallax Drift", "Separated diagonal wave glide with clean single-screen settle"),
}

data class PageVisualTransform(
    val offsetXDp: Float,
    val offsetYDp: Float,
    val scaleX: Float,
    val scaleY: Float,
    val alpha: Float,
    val rotationYRad: Float = 0f,
    val rotationZRad: Float = 0f,
    val isVisible: Boolean = alpha > 0.01f && scaleX > 0.01f && scaleY > 0.01f,
)

/**
 * Projects a 2D logical desktop point `(px, py)` through the exact same 2D Wheel Z-rotation
 * around the middle-bottom center axis `(0.5 * vp_w, 1.06 * vp_h)` evaluated in `sdf_uber.vert`.
 */
fun projectWheel2dPoint(
    px: Float,
    py: Float,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    thetaRad: Float,
): Pair<Float, Float> {
    val xc = viewportWidthDp.coerceAtLeast(1f) * 0.5f
    val yp = viewportHeightDp.coerceAtLeast(1f) * 1.06f
    val ct = cos(thetaRad)
    val st = sin(thetaRad)
    val dx = px - xc
    val dy = py - yp
    return (xc + dx * ct - dy * st) to (yp + dx * st + dy * ct)
}

/**
 * Projects a 2D logical desktop point `(px, py)` through the exact same 3D perspective cube
 * homography evaluated in `sdf_uber.vert`, returning `Triple(screenX, screenY, wClip)`.
 */
fun projectCube3dPoint(
    px: Float,
    py: Float,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    betaRad: Float,
): Triple<Float, Float, Float> {
    val w = viewportWidthDp.coerceAtLeast(1f)
    val h = viewportHeightDp.coerceAtLeast(1f)
    val xc = w * 0.5f
    val yc = h * 0.46f
    val rCube = xc
    val dCam = 2.65f * rCube
    val cb = cos(betaRad)
    val sb = sin(betaRad)
    val z0 = rCube * (1f - cb) + 0.22f * rCube * sin(2f * abs(betaRad))
    val u = px - xc
    val v = py - yc
    val xCam = u * cb + rCube * sb
    val wClip = (1f + (z0 + u * sb) / dCam).coerceAtLeast(0.15f)
    return Triple(xc + xCam / wClip, yc + v / wClip, wClip)
}

/**
 * Pure mathematical evaluator for all 8 [ScreenTransitionEffect] animations.
 *
 * Guarantees a 100% clean single-screen end state (`abs(pageDelta) >= 0.995f -> isVisible = false`)
 * and non-overlapping page trajectories so underlying screens never show through.
 */
fun computePageTransform(
    effect: ScreenTransitionEffect,
    pageDelta: Float,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
): PageVisualTransform {
    val absD = abs(pageDelta)
    if (absD >= 0.995f) {
        return PageVisualTransform(
            offsetXDp = pageDelta * viewportWidthDp,
            offsetYDp = 0f,
            scaleX = 0f,
            scaleY = 0f,
            alpha = 0f,
            rotationYRad = 0f,
            rotationZRad = 0f,
            isVisible = false,
        )
    }
    val clamped = pageDelta.coerceIn(-1f, 1f)
    val t = absD.coerceIn(0f, 1f)
    val w = viewportWidthDp.coerceAtLeast(1f)
    val h = viewportHeightDp.coerceAtLeast(1f)
    val settleFade = ((1f - t) / 0.08f).coerceIn(0f, 1f)

    return when (effect) {
        ScreenTransitionEffect.Cube3D -> {
            // True 90-degree outer 3D perspective cube rotation evaluated in Vulkan vertex hardware (`sdf_uber.vert`)
            val beta = clamped * (PI.toFloat() * 0.5f)
            val zPushNorm = 0.22f * sin(2f * abs(beta))
            val frontFacing = ((2.65f + 1.0f + zPushNorm) * cos(beta) > 1.005f)
            PageVisualTransform(
                offsetXDp = 0f,
                offsetYDp = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alpha = if (frontFacing) (1f - 0.08f * t).coerceIn(0f, 1f) else 0f,
                rotationYRad = if (frontFacing) beta else 0f,
                isVisible = frontFacing,
            )
        }

        ScreenTransitionEffect.Wheel -> {
            // Rigid 2D rotation around middle-bottom-center axis `(0.5 * vp_w, 1.06 * vp_h)` in `sdf_uber.vert`
            val theta = clamped * 1.15f
            val wheelFade = ((1f - t) / 0.16f).coerceIn(0f, 1f)
            val alpha = ((1f - 0.12f * t) * wheelFade).coerceIn(0f, 1f)
            PageVisualTransform(
                offsetXDp = 0f,
                offsetYDp = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alpha = alpha,
                rotationZRad = theta,
                isVisible = alpha > 0.01f,
            )
        }

        ScreenTransitionEffect.GlassSlide -> {
            val alpha = ((1f - 0.16f * t) * settleFade).coerceIn(0f, 1f)
            PageVisualTransform(
                offsetXDp = clamped * w * 1.05f,
                offsetYDp = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alpha = alpha,
                isVisible = alpha > 0.01f,
            )
        }

        ScreenTransitionEffect.CardStack -> {
            if (clamped <= 0f) {
                // Outgoing screen clears away completely before incoming screen overlaps its icons
                val outAlpha = (1f - t / 0.48f).coerceIn(0f, 1f)
                PageVisualTransform(
                    offsetXDp = clamped * w * 0.55f,
                    offsetYDp = -h * 0.02f * t,
                    scaleX = 1f,
                    scaleY = 1f,
                    alpha = outAlpha,
                    isVisible = outAlpha > 0.01f,
                )
            } else {
                val inAlpha = ((1f - 0.08f * t) * settleFade).coerceIn(0f, 1f)
                PageVisualTransform(
                    offsetXDp = clamped * w * 1.04f,
                    offsetYDp = 0f,
                    scaleX = 1f,
                    scaleY = 1f,
                    alpha = inAlpha,
                    isVisible = inAlpha > 0.01f,
                )
            }
        }

        ScreenTransitionEffect.CarouselTilt -> {
            val arcDrop = sin(t * (PI.toFloat() * 0.5f)) * (h * 0.032f)
            val alpha = ((1f - 0.18f * t) * settleFade).coerceIn(0f, 1f)
            PageVisualTransform(
                offsetXDp = clamped * w * 1.06f,
                offsetYDp = arcDrop,
                scaleX = 1f,
                scaleY = 1f,
                alpha = alpha,
                rotationYRad = clamped * 0.46f,
                isVisible = alpha > 0.01f,
            )
        }

        ScreenTransitionEffect.ZoomLuminosity -> {
            // Sequential single-page handoff at t = 0.50f so two screens never overlap on top of each other
            if (t >= 0.50f) {
                PageVisualTransform(
                    offsetXDp = clamped * w * 0.40f,
                    offsetYDp = 0f,
                    scaleX = 1f,
                    scaleY = 1f,
                    alpha = 0f,
                    isVisible = false,
                )
            } else {
                val u = (t / 0.50f).coerceIn(0f, 1f)
                val alpha = (1f - u).coerceIn(0f, 1f)
                PageVisualTransform(
                    offsetXDp = clamped * w * 0.36f,
                    offsetYDp = -h * 0.018f * u,
                    scaleX = 1f,
                    scaleY = 1f,
                    alpha = alpha,
                    isVisible = alpha > 0.01f,
                )
            }
        }

        ScreenTransitionEffect.AccordionFold -> {
            // Real 3D inward perspective fold on GPU without unscaled child overflow
            val alpha = ((1f - 0.18f * t) * settleFade).coerceIn(0f, 1f)
            PageVisualTransform(
                offsetXDp = clamped * w * 1.02f,
                offsetYDp = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alpha = alpha,
                rotationYRad = -clamped * 1.18f,
                isVisible = alpha > 0.01f,
            )
        }

        ScreenTransitionEffect.ParallaxWave -> {
            val waveY = sin(clamped * PI.toFloat()) * (h * 0.06f)
            val alpha = ((1f - 0.20f * t) * settleFade).coerceIn(0f, 1f)
            PageVisualTransform(
                offsetXDp = clamped * w * 1.08f,
                offsetYDp = waveY,
                scaleX = 1f,
                scaleY = 1f,
                alpha = alpha,
                isVisible = alpha > 0.01f,
            )
        }
    }
}

/**
 * Wallpaper Show-Through vs Built-in Fullscreen Iguanodon Vulkan Shader Backdrops.
 */
@Serializable
enum class BackdropMode(val displayName: String, val usesSystemWallpaper: Boolean) {
    SystemWallpaperGlass("System / Live Wallpaper (Translucent Glass)", true),
    ElectricJellyfish("Electric Jellyfish (Bioluminescent Vulkan)", false),
    AuroraLuminosity("Aurora Luminosity (Prismatic Northern Lights)", false),
    WaterRipple("Water Ripple Caustics (Interactive Ripples)", false),
    ObsidianNeon("Obsidian Ember Glow (Volumetric Neon)", false),
}

/**
 * Bioluminescent Colour Palette presets for both the Translucent Wallpaper Jellyfish layer
 * ("Underneath" icons on existing wallpaper) and the Electric Jellyfish Vulkan backdrop.
 */
@Serializable
enum class JellyfishColorPreset(
    val displayName: String,
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val rainbowCycle: Boolean = false,
) {
    CyanBiolume("Biolume Cyan", 0xFF26F7FD.toInt(), 0xFF2E6BFF.toInt()),
    IguanodonRed("Iguanodon Red", 0xFFFF3B4E.toInt(), 0xFFFF7A2F.toInt()),
    CrimsonCoral("Crimson Coral", 0xFFFF385C.toInt(), 0xFFC8143A.toInt()),
    ElectricMagenta("Electric Magenta", 0xFFFF2ED1.toInt(), 0xFF8A2BE2.toInt()),
    AbyssalViolet("Abyssal Violet", 0xFFA855F7.toInt(), 0xFF4F46E5.toInt()),
    EmeraldPlankton("Emerald Plankton", 0xFF18F29C.toInt(), 0xFF0EA5E9.toInt()),
    GoldenAurelia("Golden Aurelia", 0xFFFFB830.toInt(), 0xFFFF5722.toInt()),
    ArcticCrystal("Arctic White", 0xFFE2F7FF.toInt(), 0xFF7DD3FC.toInt()),
    PrismaticCycle("Prismatic Cycle", 0xFF38F9D7.toInt(), 0xFFFF4ECD.toInt(), rainbowCycle = true),
    /** User-picked colour from [LauncherSettings.jellyfishCustomArgb] (opens the colour picker). */
    Custom("Custom", 0xFF8B5CF6.toInt(), 0xFF4C1D95.toInt()),
}

/** Converts HSV (`hue` 0..360, `saturation` 0..1, `value` 0..1) to an opaque ARGB colour int. */
fun hsvToArgb(hue: Float, saturation: Float, value: Float): Int {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(f: Float): Int = ((f + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
}

/** Converts an ARGB colour int to HSV `floatArrayOf(hue 0..360, saturation 0..1, value 0..1)`. */
fun argbToHsv(argb: Int): FloatArray {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val h = when {
        d < 1e-6f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    return floatArrayOf((h + 360f) % 360f, if (max <= 0f) 0f else d / max, max)
}

/** Formats an ARGB colour as printable-ASCII `#RRGGBB`. */
fun formatArgbHex(argb: Int): String {
    val hex = "0123456789ABCDEF"
    val sb = StringBuilder("#")
    for (shift in intArrayOf(20, 16, 12, 8, 4, 0)) sb.append(hex[(argb shr shift) and 0xF])
    return sb.toString()
}

/** Resolved Jellyfish colours `(primaryArgb, secondaryArgb, rainbowCycle)` honoring the Custom colour. */
data class ResolvedJellyfishColors(val primaryArgb: Int, val secondaryArgb: Int, val rainbowCycle: Boolean)

fun LauncherSettings.resolveJellyfishColors(): ResolvedJellyfishColors {
    val preset = jellyfishColorPreset
    if (preset != JellyfishColorPreset.Custom) {
        return ResolvedJellyfishColors(preset.primaryArgb, preset.secondaryArgb, preset.rainbowCycle)
    }
    val hsv = argbToHsv(jellyfishCustomArgb)
    // Secondary bloom: neighbouring hue, slightly deeper, so custom blooms keep the 2-tone depth of the presets
    val secondary = hsvToArgb(hsv[0] + 28f, (hsv[1] * 1.05f).coerceIn(0f, 1f), (hsv[2] * 0.72f).coerceIn(0f, 1f))
    return ResolvedJellyfishColors(jellyfishCustomArgb or (0xFF shl 24), secondary, false)
}

/**
 * Panoramic Wallpaper Scrolling Modes across Home Desktop Screens.
 */
@Serializable
enum class WallpaperScrollMode(val displayName: String) {
    Standard("On (Standard)"),
    Reverse("Reverse"),
    ForceWide("Force Panoramic"),
    Off("Off (Centered)"),
}

/**
 * Maps continuous Home Screen page position (`continuousPage`, including negative/positive
 * rubber-band overscroll) onto a normalized `0.0f..1.0f` horizontal wallpaper offset safe for
 * Android's `WallpaperManager.setWallpaperOffsets` and panoramic Vulkan shader backdrops.
 */
fun computeWallpaperScrollOffset(
    continuousPage: Float,
    pageCount: Int,
    mode: WallpaperScrollMode,
): Float {
    if (mode == WallpaperScrollMode.Off) return 0.5f
    if (pageCount <= 1) {
        val singleDelta = continuousPage * 0.14f
        val raw = if (mode == WallpaperScrollMode.Reverse) 0.5f - singleDelta else 0.5f + singleDelta
        return raw.coerceIn(0.0f, 1.0f)
    }
    val span = (pageCount - 1).toFloat()
    val fraction = continuousPage / span
    // Reserve 3% edge cushion at 0.03..0.97 so rubber-band overscroll on Page 1 and Page N also moves the wallpaper
    val forward = (0.03f + fraction * 0.94f).coerceIn(0.0f, 1.0f)
    return if (mode == WallpaperScrollMode.Reverse) {
        (1.0f - forward).coerceIn(0.0f, 1.0f)
    } else {
        forward
    }
}

/**
 * GPU SDF Superellipse & Regular Polygon Adaptive Icon Shapes (evaluated in real time in `sdf_uber.frag`).
 * Regular `N`-gons (`exponentP >= 5.5`) evaluate exact analytical Minkowski-rounded polygons (`6` = Hexagon,
 * `8` = Octagon, `12` = Dodecagon).
 */
@Serializable
enum class IconShapePreset(
    val displayName: String,
    val radiusRatio: Float,
    val exponentP: Float,
) {
    PixelSquircle("Pixel 11 Squircle", 0.28f, 3.8f),
    Circle("Pure Circle", 0.50f, 2.0f),
    Hexagon("Hexagon", 0.055f, 6.0f),
    Octagon("Octagon", 0.048f, 8.0f),
    Dodecagon("Dodecagon", 0.040f, 12.0f),
    LiquidSquircle("Liquid Superellipse", 0.24f, 4.35f),
    RoundedSquare("Rounded Square", 0.18f, 2.2f),
    PrismChamfer("Prism Chamfer", 0.24f, 1.25f),
}

/**
 * Per-icon & per-folder GPU SDF exterior corona and rim shader effects (rising smoke plumes,
 * volcanic embers, warm candlelight glow, prismatic neon aura, and frost shimmer).
 */
@Serializable
enum class IconEffectPreset(
    val displayName: String,
    val borderEffectCode: Int,
    val isAnimated: Boolean,
) {
    None("None (Clean Glass)", 0, false),
    RisingSmoke("Rising Smoke", 2, true),
    VolcanicFire("Ember Fire", 1, true),
    CandlelightHalo("Candlelight Halo", 5, true),
    PrismaticAura("Prismatic Aura", 4, true),
    FrostCrystal("Frost Shimmer", 6, true),
}

/**
 * Full-screen non-blocking Global Atmospheric Screen Shaders rendered at 120Hz on Vulkan over
 * the launcher desktop while passing 100% of touches cleanly through (`event_mask == 0`).
 */
@Serializable
enum class GlobalShaderMode(
    val displayName: String,
    val subtitle: String,
    val scaleLabel: String,
    val densityLabel: String,
    val irregularityLabel: String,
) {
    None(
        "Off (Clear Screen)",
        "No global atmospheric overlay on the screen",
        "Raindrop / Effect Size",
        "Atmospheric Density",
        "Shape Irregularity & Turbulence",
    ),
    Raindrops(
        "Rain Drops",
        "3D refractive sticky drops that drip off the bottom, with occasional screen hits & size slider",
        "Raindrop Size",
        "Raindrop Density",
        "Drop Irregularity",
    ),
    Fog(
        "Atmospheric Fog",
        "Layered drifting mist banks that gently part under your finger",
        "Fog Cloud Scale",
        "Fog Bank Density",
        "Fog Turbulence & Wisps",
    ),
    RisingSmoke(
        "Smoke Rising",
        "Volumetric smoke plumes billowing upward from the bottom edge",
        "Smoke Plume Scale",
        "Smoke Plume Density",
        "Smoke Curl & Irregularity",
    ),
    Candlelight(
        "Candlelight Reflection",
        "Warm flickering candle flames and double-pane glass reflection",
        "Candle Flame Size",
        "Candle & Halo Density",
        "Flame Flicker & Draft",
    ),
    Monarchs(
        "Monarch Butterflies",
        "Monarchs flutter across the screen, bask on icons and hang beneath them",
        "Butterfly Size",
        "Butterfly Density",
        "Wing, Body & Spot Variation",
    );

    fun formatScaleValue(percent: Int): String = when {
        percent <= 50 -> "50% (Small)"
        percent >= 170 -> "170% (Giant)"
        else -> "$percent%"
    }

    fun formatDensityValue(percent: Int): String = when {
        percent <= 10 -> "10% (Sparse)"
        percent >= 100 -> "100% (Max Dense)"
        else -> "$percent%"
    }

    fun formatIrregularityValue(percent: Int): String = when (this) {
        Raindrops -> when {
            percent <= 0 -> "0% (Perfectly Round)"
            percent >= 100 -> "100% (Max Irregular)"
            else -> "$percent%"
        }
        Fog -> when {
            percent <= 0 -> "0% (Smooth Mist)"
            percent >= 100 -> "100% (Swirling Wisps)"
            else -> "$percent%"
        }
        RisingSmoke -> when {
            percent <= 0 -> "0% (Laminar)"
            percent >= 100 -> "100% (Max Turbulent)"
            else -> "$percent%"
        }
        Candlelight -> when {
            percent <= 0 -> "0% (Steady Flame)"
            percent >= 100 -> "100% (Windy Draft)"
            else -> "$percent%"
        }
        Monarchs -> when {
            percent <= 0 -> "0% (Identical)"
            percent >= 100 -> "100% (Max Variety)"
            else -> "$percent%"
        }
        None -> when {
            percent <= 0 -> "0% (Min)"
            percent >= 100 -> "100% (Max)"
            else -> "$percent%"
        }
    }
}

/**
 * Per-surface Vulkan Luminosity & Volumetric Border Effects.
 */
@Serializable
enum class BorderGlowMode(val displayName: String) {
    None("Clean Minimal Rim"),
    SubtleGlass("Refractive Specular Rim"),
    ColorGlowbar("Prismatic Spectrum Glow"),
    GentleSmoke("Luminous Vapor Plume"),
    VolcanicFire("Volcanic Corona"),
}

@Serializable
enum class DrawerStyle(val displayName: String) {
    VerticalScroll("Vertical Continuous Glass"),
    PagedHorizontal("Paged Horizontal Cards"),
}

@Serializable
enum class GestureType(val displayName: String) {
    SwipeUp("Swipe Up on Home"),
    SwipeDown("Swipe Down on Home"),
    DoubleTap("Double-Tap Empty Space"),
    PinchIn("Two-Finger Pinch In"),
    PinchOut("Two-Finger Spread Out"),
    HomeButtonOnHome("Home Gesture on Default Page"),
}

@Serializable
enum class GestureAction(val displayName: String) {
    OpenAppDrawer("Open App Drawer"),
    ExpandNotifications("Expand Notification Shade"),
    ExpandQuickSettings("Expand Quick Settings"),
    UniversalSearch("Open Universal Search"),
    OpenLauncherSettings("Open Launcher Settings"),
    CycleBackdropShader("Cycle Luminosity Backdrop"),
    CycleGlobalShader("Cycle Global Screen Shader"),
    CycleIconEffect("Cycle Icon Effect"),
    PageOverview("Jump to Default Home Page"),
    OpenSystemWallpaper("Open System Wallpaper Picker"),
    None("Do Nothing"),
}

/**
 * Saved slider values (`intensity`, `scale`, `density`, `irregularity`) for a specific [GlobalShaderMode].
 */
@Serializable
data class GlobalShaderConfig(
    val intensity: Float = 0.68f,
    val scale: Float = 1.00f,
    val density: Float = 0.50f,
    val irregularity: Float = 0.50f,
)

/**
 * Complete Launcher configuration persisted in JSON and exportable via Backup & Restore.
 */
@Serializable
data class LauncherSettings(
    // Home Grid & Freeform Desktop Placement
    val homeRows: Int = 5,
    val homeCols: Int = 5,
    val pageCount: Int = 3,
    val defaultHomePage: Int = 1,
    val freeformPlacement: Boolean = true,
    val showAtAGlanceClock: Boolean = true,

    // Paged Dock
    val dockEnabled: Boolean = true,
    val dockShowBorder: Boolean = true,
    val dockSlots: Int = 5,
    val dockPages: Int = 1,
    val dockGlassAlpha: Float = 0.36f,

    // Icons, Shapes, Effects, Packs & Typography
    val iconSizeDp: Float = 54f,
    val showHomeLabels: Boolean = true,
    val showDrawerLabels: Boolean = true,
    val showDockLabels: Boolean = false,
    val labelFontSizeSp: Float = 12f,
    val fontScale: Float = 1.0f,
    val iconShape: IconShapePreset = IconShapePreset.PixelSquircle,
    val iconEffect: IconEffectPreset = IconEffectPreset.None,
    val iconSpecularSheen: Float = 0.18f,
    val selectedIconPackPackage: String? = null,
    val customAppLabels: Map<String, String> = emptyMap(),

    // Transparency, Luminosity, Global Shaders & Iguanodon Themes
    val themeIdName: String = "IosLiquidGlass",
    val darkMode: Boolean = true,
    val backdropMode: BackdropMode = BackdropMode.SystemWallpaperGlass,
    val wallpaperJellyfishEnabled: Boolean = false,
    val wallpaperJellyfishIntensity: Float = 0.74f,
    val jellyfishColorPreset: JellyfishColorPreset = JellyfishColorPreset.CyanBiolume,
    /** Opaque ARGB colour used when [jellyfishColorPreset] == [JellyfishColorPreset.Custom]. */
    val jellyfishCustomArgb: Int = 0xFF8B5CF6.toInt(),
    val globalShader: GlobalShaderMode = GlobalShaderMode.None,
    val globalShaderIntensity: Float = 0.68f,
    val globalShaderScale: Float = 1.00f,
    val globalShaderDensity: Float = 0.50f,
    val globalShaderIrregularity: Float = 0.50f,
    val globalShaderConfigs: Map<GlobalShaderMode, GlobalShaderConfig> = emptyMap(),
    val surfaceGlassAlpha: Float = 0.34f,
    val drawerScrimAlpha: Float = 0.76f,
    val luminosityIntensity: Float = 0.72f,
    /** Intensity (primarily opacity/transparency) of glass surface border glow shaders. */
    val glowIntensity: Float = 0.45f,
    val borderGlowIntensities: Map<BorderGlowMode, Float> = emptyMap(),
    /** Exterior & interior reach/distance of glass surface border glow shaders and Iguanodon theme control flames (`0.50f` = standard reach). */
    val borderGlowDistance: Float = 0.50f,
    val borderGlowDistances: Map<BorderGlowMode, Float> = emptyMap(),
    /** Thermal & highlight brightness of glass surface border glow shaders and Iguanodon theme control flames (`0.10f` = embers, `0.50f` = flame tongue, `1.0f` = bonfire). */
    val borderGlowBrightness: Float = 0.50f,
    val borderGlowBrightnesses: Map<BorderGlowMode, Float> = emptyMap(),
    /** Intensity (primarily opacity/transparency) of per-icon & per-folder shader effects. */
    val iconEffectIntensity: Float = 0.45f,
    val iconEffectIntensities: Map<IconEffectPreset, Float> = emptyMap(),
    /** Exterior & interior reach/distance of per-icon & per-folder shader effects (`0.50f` = middle / standard reach). */
    val iconEffectDistance: Float = 0.50f,
    val iconEffectDistances: Map<IconEffectPreset, Float> = emptyMap(),
    /** Thermal & highlight brightness of per-icon & per-folder shader effects (`0.10f` = embers, `0.50f` = flame tongue, `1.0f` = bonfire). */
    val iconEffectBrightness: Float = 0.50f,
    val iconEffectBrightnesses: Map<IconEffectPreset, Float> = emptyMap(),
    val borderGlowMode: BorderGlowMode = BorderGlowMode.SubtleGlass,

    // Screen Transitions & Physics
    val screenTransition: ScreenTransitionEffect = ScreenTransitionEffect.Cube3D,
    val wallpaperScrollMode: WallpaperScrollMode = WallpaperScrollMode.Standard,
    val animationSpeedMultiplier: Float = 1.0f,

    // App Drawer & Folders
    val drawerStyle: DrawerStyle = DrawerStyle.VerticalScroll,
    val drawerCols: Int = 5,
    val showDrawerCategories: Boolean = true,
    val showAzFastScroll: Boolean = true,
    val folderCoverStyle: FolderCoverStyle = FolderCoverStyle.Grid2x2,
    val hiddenPackages: Set<String> = emptySet(),

    // Badges & Gestures
    val badgesEnabled: Boolean = true,
    val numericBadges: Boolean = true,
    /** When `true`, pressing the Home button opens the "Search apps, tools, or web..." Universal Search dialog. Default `false`. */
    val showSearchOnHomeButton: Boolean = false,
    val gestureBindings: Map<GestureType, GestureAction> = defaultGestureBindings(),

    // Pixel 11 LTPO & Zero-Power Idle
    val highRefresh120Hz: Boolean = true,
    /** Global frame-rate cap (15-120) applied to interactive and ambient shader/animation rendering. */
    val maxRefreshRateFps: Int = 120,
    val zeroFpsStaticIdle: Boolean = true,
    val autoEcoOnBatterySaver: Boolean = true,
    val showPerfTelemetryHud: Boolean = false,
) {
    /** Switches [globalShader] to [next], preserving the current mode's slider settings and restoring [next]'s saved values. */
    fun withGlobalShaderMode(next: GlobalShaderMode): LauncherSettings {
        if (next == globalShader) return this
        val currentConfig = GlobalShaderConfig(
            intensity = globalShaderIntensity,
            scale = globalShaderScale,
            density = globalShaderDensity,
            irregularity = globalShaderIrregularity,
        )
        val savedMap = globalShaderConfigs + (globalShader to currentConfig)
        val restored = savedMap[next] ?: GlobalShaderConfig()
        return copy(
            globalShader = next,
            globalShaderIntensity = restored.intensity,
            globalShaderScale = restored.scale,
            globalShaderDensity = restored.density,
            globalShaderIrregularity = restored.irregularity,
            globalShaderConfigs = savedMap + (next to restored),
        )
    }

    /** Updates slider parameters for the active [globalShader] and persists them in [globalShaderConfigs]. */
    fun withGlobalShaderParams(
        intensity: Float = globalShaderIntensity,
        scale: Float = globalShaderScale,
        density: Float = globalShaderDensity,
        irregularity: Float = globalShaderIrregularity,
    ): LauncherSettings {
        val clamped = GlobalShaderConfig(
            intensity = intensity.coerceIn(0.15f, 1.0f),
            scale = scale.coerceIn(0.50f, 1.70f),
            density = density.coerceIn(0.10f, 1.0f),
            irregularity = irregularity.coerceIn(0.0f, 1.0f),
        )
        return copy(
            globalShaderIntensity = clamped.intensity,
            globalShaderScale = clamped.scale,
            globalShaderDensity = clamped.density,
            globalShaderIrregularity = clamped.irregularity,
            globalShaderConfigs = globalShaderConfigs + (globalShader to clamped),
        )
    }

    /** Switches [iconEffect] to [next], saving the previous preset's intensity, distance & brightness and restoring [next]'s saved values. */
    fun withIconEffect(next: IconEffectPreset): LauncherSettings {
        if (next == iconEffect) return this
        val (restoredInt, updatedIntMap) = switchPresetScalar(
            currentKey = iconEffect,
            nextKey = next,
            currentVal = iconEffectIntensity,
            savedMap = iconEffectIntensities,
            defaultVal = DEFAULT_EFFECT_INTENSITY,
        )
        val (restoredDist, updatedDistMap) = switchPresetScalar(
            currentKey = iconEffect,
            nextKey = next,
            currentVal = iconEffectDistance,
            savedMap = iconEffectDistances,
            defaultVal = DEFAULT_EFFECT_DISTANCE,
        )
        val (restoredBright, updatedBrightMap) = switchPresetScalar(
            currentKey = iconEffect,
            nextKey = next,
            currentVal = iconEffectBrightness,
            savedMap = iconEffectBrightnesses,
            defaultVal = DEFAULT_EFFECT_DISTANCE,
        )
        return copy(
            iconEffect = next,
            iconEffectIntensity = restoredInt,
            iconEffectIntensities = updatedIntMap,
            iconEffectDistance = restoredDist,
            iconEffectDistances = updatedDistMap,
            iconEffectBrightness = restoredBright,
            iconEffectBrightnesses = updatedBrightMap,
        )
    }

    /** Updates [iconEffectIntensity] for the active [iconEffect] and stores it in [iconEffectIntensities]. */
    fun withIconEffectIntensity(intensity: Float): LauncherSettings {
        val clamped = intensity.coerceIn(0.10f, 1.0f)
        return copy(
            iconEffectIntensity = clamped,
            iconEffectIntensities = iconEffectIntensities + (iconEffect to clamped),
        )
    }

    /** Updates [iconEffectDistance] for the active [iconEffect] and stores it in [iconEffectDistances]. */
    fun withIconEffectDistance(distance: Float): LauncherSettings {
        val clamped = distance.coerceIn(0.10f, 1.0f)
        return copy(
            iconEffectDistance = clamped,
            iconEffectDistances = iconEffectDistances + (iconEffect to clamped),
        )
    }

    /** Updates [iconEffectBrightness] for the active [iconEffect] and stores it in [iconEffectBrightnesses]. */
    fun withIconEffectBrightness(brightness: Float): LauncherSettings {
        val clamped = brightness.coerceIn(0.10f, 1.0f)
        return copy(
            iconEffectBrightness = clamped,
            iconEffectBrightnesses = iconEffectBrightnesses + (iconEffect to clamped),
        )
    }

    /** Switches [borderGlowMode] to [next], saving the previous mode's intensity, distance & brightness and restoring [next]'s saved values. */
    fun withBorderGlowMode(next: BorderGlowMode): LauncherSettings {
        if (next == borderGlowMode) return this
        val (restoredInt, updatedIntMap) = switchPresetScalar(
            currentKey = borderGlowMode,
            nextKey = next,
            currentVal = glowIntensity,
            savedMap = borderGlowIntensities,
            defaultVal = DEFAULT_EFFECT_INTENSITY,
        )
        val (restoredDist, updatedDistMap) = switchPresetScalar(
            currentKey = borderGlowMode,
            nextKey = next,
            currentVal = borderGlowDistance,
            savedMap = borderGlowDistances,
            defaultVal = DEFAULT_EFFECT_DISTANCE,
        )
        val (restoredBright, updatedBrightMap) = switchPresetScalar(
            currentKey = borderGlowMode,
            nextKey = next,
            currentVal = borderGlowBrightness,
            savedMap = borderGlowBrightnesses,
            defaultVal = DEFAULT_EFFECT_DISTANCE,
        )
        return copy(
            borderGlowMode = next,
            glowIntensity = restoredInt,
            borderGlowIntensities = updatedIntMap,
            borderGlowDistance = restoredDist,
            borderGlowDistances = updatedDistMap,
            borderGlowBrightness = restoredBright,
            borderGlowBrightnesses = updatedBrightMap,
        )
    }

    /** Updates [glowIntensity] for the active [borderGlowMode] and stores it in [borderGlowIntensities]. */
    fun withGlowIntensity(intensity: Float): LauncherSettings {
        val clamped = intensity.coerceIn(0.10f, 1.0f)
        return copy(
            glowIntensity = clamped,
            borderGlowIntensities = borderGlowIntensities + (borderGlowMode to clamped),
        )
    }

    /** Updates [borderGlowDistance] for the active [borderGlowMode] and stores it in [borderGlowDistances]. */
    fun withBorderGlowDistance(distance: Float): LauncherSettings {
        val clamped = distance.coerceIn(0.10f, 1.0f)
        return copy(
            borderGlowDistance = clamped,
            borderGlowDistances = borderGlowDistances + (borderGlowMode to clamped),
        )
    }

    /** Updates [borderGlowBrightness] for the active [borderGlowMode] and stores it in [borderGlowBrightnesses]. */
    fun withBorderGlowBrightness(brightness: Float): LauncherSettings {
        val clamped = brightness.coerceIn(0.10f, 1.0f)
        return copy(
            borderGlowBrightness = clamped,
            borderGlowBrightnesses = borderGlowBrightnesses + (borderGlowMode to clamped),
        )
    }

    /** Ensures the active modes' scalar settings are recorded in their respective per-mode maps (used for pre-v7 migrations). */
    fun seedPerModeShaderConfigs(): LauncherSettings {
        val nextGlobal = if (globalShader in globalShaderConfigs) {
            globalShaderConfigs
        } else {
            globalShaderConfigs + (
                globalShader to GlobalShaderConfig(
                    intensity = globalShaderIntensity,
                    scale = globalShaderScale,
                    density = globalShaderDensity,
                    irregularity = globalShaderIrregularity,
                )
            )
        }
        val nextIcon = if (iconEffect in iconEffectIntensities) {
            iconEffectIntensities
        } else {
            iconEffectIntensities + (iconEffect to iconEffectIntensity)
        }
        val nextIconDist = if (iconEffect in iconEffectDistances) {
            iconEffectDistances
        } else {
            iconEffectDistances + (iconEffect to iconEffectDistance)
        }
        val nextIconBright = if (iconEffect in iconEffectBrightnesses) {
            iconEffectBrightnesses
        } else {
            iconEffectBrightnesses + (iconEffect to iconEffectBrightness)
        }
        val nextBorder = if (borderGlowMode in borderGlowIntensities) {
            borderGlowIntensities
        } else {
            borderGlowIntensities + (borderGlowMode to glowIntensity)
        }
        val nextBorderDist = if (borderGlowMode in borderGlowDistances) {
            borderGlowDistances
        } else {
            borderGlowDistances + (borderGlowMode to borderGlowDistance)
        }
        val nextBorderBright = if (borderGlowMode in borderGlowBrightnesses) {
            borderGlowBrightnesses
        } else {
            borderGlowBrightnesses + (borderGlowMode to borderGlowBrightness)
        }
        return copy(
            globalShaderConfigs = nextGlobal,
            iconEffectIntensities = nextIcon,
            iconEffectDistances = nextIconDist,
            iconEffectBrightnesses = nextIconBright,
            borderGlowIntensities = nextBorder,
            borderGlowDistances = nextBorderDist,
            borderGlowBrightnesses = nextBorderBright,
        )
    }

    /** Migrates pre-v7 Frost intensity so the previous 100% max sits right at the 50% midpoint of the expanded range. */
    fun migratePreV7FrostRange(): LauncherSettings {
        val migratedMap = if (IconEffectPreset.FrostCrystal in iconEffectIntensities) {
            val prev = iconEffectIntensities.getValue(IconEffectPreset.FrostCrystal)
            iconEffectIntensities + (IconEffectPreset.FrostCrystal to (prev * 0.50f).coerceIn(0.10f, 1.0f))
        } else {
            iconEffectIntensities
        }
        val migratedActiveInt = if (iconEffect == IconEffectPreset.FrostCrystal) {
            (iconEffectIntensity * 0.50f).coerceIn(0.10f, 1.0f)
        } else {
            iconEffectIntensity
        }
        return copy(
            iconEffectIntensity = migratedActiveInt,
            iconEffectIntensities = migratedMap,
        ).seedPerModeShaderConfigs()
    }

    companion object {
        private const val DEFAULT_EFFECT_INTENSITY = 0.45f
        private const val DEFAULT_EFFECT_DISTANCE = 0.50f

        private fun <K> switchPresetScalar(
            currentKey: K,
            nextKey: K,
            currentVal: Float,
            savedMap: Map<K, Float>,
            defaultVal: Float,
        ): Pair<Float, Map<K, Float>> {
            val savedCurrent = savedMap + (currentKey to currentVal)
            val restored = savedCurrent[nextKey] ?: defaultVal
            return restored to (savedCurrent + (nextKey to restored))
        }

        fun defaultGestureBindings(): Map<GestureType, GestureAction> = mapOf(
            GestureType.SwipeUp to GestureAction.OpenAppDrawer,
            GestureType.SwipeDown to GestureAction.ExpandNotifications,
            GestureType.DoubleTap to GestureAction.UniversalSearch,
            GestureType.PinchIn to GestureAction.OpenLauncherSettings,
            GestureType.PinchOut to GestureAction.CycleBackdropShader,
            GestureType.HomeButtonOnHome to GestureAction.None,
        )
    }
}

/**
 * Full portable Backup & Restore archive for `dev.hadrosaur.iguanodonlauncher`.
 */
@Serializable
data class LauncherBackupPayload(
    val schemaVersion: Int = 7,
    val appId: String = "dev.hadrosaur.iguanodonlauncher",
    val launcherVersionCode: Int = 1,
    val exportedAtEpochMs: Long = 0L,
    val settings: LauncherSettings = LauncherSettings(),
    val homeItems: List<HomeItem> = emptyList(),
    val dockItems: List<DockItem> = emptyList(),
)

/**
 * Pure grid collision & auto-placement solver for Home Screen cells and multi-cell AppWidgets.
 */
object GridPlacementSolver {
    fun buildOccupancyMatrix(
        items: List<HomeItem>,
        page: Int,
        rows: Int,
        cols: Int,
        ignoreItemId: String? = null,
    ): Array<BooleanArray> {
        val occupied = Array(rows.coerceAtLeast(1)) { BooleanArray(cols.coerceAtLeast(1)) }
        for (item in items) {
            if (item.page != page || item.id == ignoreItemId) continue
            for (r in item.row until (item.row + item.spanY)) {
                for (c in item.col until (item.col + item.spanX)) {
                    if (r in occupied.indices && c in occupied[0].indices) {
                        occupied[r][c] = true
                    }
                }
            }
        }
        return occupied
    }

    fun canFitSpan(
        items: List<HomeItem>,
        page: Int,
        row: Int,
        col: Int,
        spanX: Int,
        spanY: Int,
        rows: Int,
        cols: Int,
        ignoreItemId: String? = null,
    ): Boolean {
        if (row < 0 || col < 0 || spanX <= 0 || spanY <= 0) return false
        if (row + spanY > rows || col + spanX > cols) return false
        val matrix = buildOccupancyMatrix(items, page, rows, cols, ignoreItemId)
        for (r in row until (row + spanY)) {
            for (c in col until (col + spanX)) {
                if (matrix[r][c]) return false
            }
        }
        return true
    }

    fun findFirstFreeSlot(
        items: List<HomeItem>,
        pageCount: Int,
        rows: Int,
        cols: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        preferredPage: Int = 0,
    ): Triple<Int, Int, Int>? {
        val pagesOrder = buildList {
            if (preferredPage in 0 until pageCount) add(preferredPage)
            for (p in 0 until pageCount) if (p != preferredPage) add(p)
        }
        for (p in pagesOrder) {
            for (r in 0..(rows - spanY)) {
                for (c in 0..(cols - spanX)) {
                    if (canFitSpan(items, p, r, c, spanX, spanY, rows, cols)) {
                        return Triple(p, r, c)
                    }
                }
            }
        }
        return null
    }
}
