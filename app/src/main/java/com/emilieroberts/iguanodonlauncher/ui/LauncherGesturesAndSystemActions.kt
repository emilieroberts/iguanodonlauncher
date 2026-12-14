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

package com.emilieroberts.iguanodonlauncher.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.VelocityTracker
import com.emilieroberts.iguanodonlauncher.model.GestureType
import com.emilieroberts.iguanodonlauncher.model.WallpaperScrollMode
import com.emilieroberts.iguanodonlauncher.model.computeWallpaperScrollOffset
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Synchronizes 120Hz continuous Home Screen page offsets directly with Android's
 * `WallpaperManager` (`ImageWallpaper` & third-party `WallpaperService` engines),
 * providing panoramic wallpaper scrolling behavior with zero idle Binder IPC.
 */
class WallpaperScrollSynchronizer(context: Context) {
    private val wallpaperManager: WallpaperManager =
        WallpaperManager.getInstance(context.applicationContext)

    private var lastToken: IBinder? = null
    private var lastStepX: Float = -1f
    private var lastOffsetX: Float = -1f

    /**
     * Ensures `WallpaperManager` advertises a wide panoramic virtual canvas whenever a previous
     * stock launcher restricted `desiredMinimumWidth` to 1:1 portrait width, or when the user
     * explicitly selects [WallpaperScrollMode.ForceWide], without altering existing wide crops.
     */
    fun ensureWideWallpaperDimensions(activity: Activity, mode: WallpaperScrollMode) {
        if (mode == WallpaperScrollMode.Off) return
        runCatching {
            val (screenW, screenH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = activity.windowManager.maximumWindowMetrics.bounds
                b.width() to b.height()
            } else {
                val dm = activity.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
            if (screenW <= 0 || screenH <= 0) return
            val curW = wallpaperManager.desiredMinimumWidth
            val curH = wallpaperManager.desiredMinimumHeight
            if (mode == WallpaperScrollMode.ForceWide) {
                val targetW = maxOf(curW, (screenW * 2.15f).toInt())
                val targetH = maxOf(curH, screenH)
                if (curW < (screenW * 2.10f).toInt() || curH < screenH) {
                    wallpaperManager.suggestDesiredDimensions(targetW, targetH)
                }
            } else if (curW in 1 until (screenW * 1.40f).toInt()) {
                val targetW = (screenW * 1.85f).toInt()
                val targetH = maxOf(curH, screenH)
                wallpaperManager.suggestDesiredDimensions(targetW, targetH)
            }
        }
    }

    /**
     * Streams normalized `0.0f..1.0f` horizontal wallpaper offsets to SurfaceFlinger /
     * `WallpaperService`, deduplicating identical frames for zero idle overhead.
     */
    fun syncWallpaperOffset(
        windowToken: IBinder?,
        continuousPage: Float,
        pageCount: Int,
        mode: WallpaperScrollMode,
        force: Boolean = false,
    ) {
        val token = windowToken ?: return
        val tokenChanged = token !== lastToken
        val stepX = if (pageCount > 1 && mode != WallpaperScrollMode.Off) {
            (1.0f / (pageCount - 1).toFloat()).coerceIn(0.05f, 1.0f)
        } else {
            1.0f
        }
        val targetX = computeWallpaperScrollOffset(
            continuousPage = continuousPage,
            pageCount = pageCount,
            mode = mode,
        ).coerceIn(0.0f, 1.0f)

        runCatching {
            if (force || tokenChanged || abs(stepX - lastStepX) > 0.001f) {
                wallpaperManager.setWallpaperOffsetSteps(stepX, 1.0f)
                lastStepX = stepX
            }
            if (force || tokenChanged || abs(targetX - lastOffsetX) > 0.0004f) {
                wallpaperManager.setWallpaperOffsets(token, targetX, 0.5f)
                lastOffsetX = targetX
            }
            lastToken = token
        }
    }
}

/**
 * Expands Android's system Notification Shade or Quick Settings panel on Swipe-Down
 * (using `android.permission.EXPAND_STATUS_BAR`) and triggers crisp Pixel 11 haptics.
 */
object SystemLauncherBridge {
    @SuppressLint("WrongConstant")
    fun expandNotificationShade(context: Context, quickSettings: Boolean = false) {
        runCatching {
            val sbm = context.getSystemService("statusbar") ?: return
            val methodName = if (quickSettings) "expandSettingsPanel" else "expandNotificationsPanel"
            val method = sbm.javaClass.getMethod(methodName)
            method.invoke(sbm)
        }
    }

    fun performCrispTick(context: Context, heavy: Boolean = false) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(
                        VibrationEffect.createPredefined(
                            if (heavy) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK,
                        ),
                    )
                } else {
                    vibrator.vibrate(VibrationEffect.createOneShot(if (heavy) 18L else 8L, 120))
                }
            }
        }
    }
}

/**
 * Multi-touch & velocity gesture recognizer driving 120Hz continuous horizontal page dragging,
 * hold-to-grab freeform & grid item dragging (Icons, Folders, Dock Apps & Widgets),
 * vertical swipe-up (App Drawer / Folder primary action), vertical swipe-down (Notification Shade),
 * double-tap on empty Home space, and two-finger pinch-in / spread-out gestures.
 */
class HomeSurfaceGestureRecognizer(
    private val getViewportWidthLogical: () -> Float,
    private val getViewportHeightLogical: () -> Float,
    private val isHomeInteractiveMode: () -> Boolean,
    private val isEmptyHomeSpaceAt: (Float, Float) -> Boolean = { _, _ -> true },
    private val canGrabItemAt: (Float, Float) -> Boolean = { _, _ -> false },
    private val onGrabHoldActivated: (Float, Float) -> Boolean = { _, _ -> false },
    private val onItemDragMoved: (Float, Float) -> Unit = { _, _ -> },
    private val onItemDragFinished: (Float, Float, Boolean) -> Unit = { _, _, _ -> },
    private val onCancelSurfaceClickAndLongPress: () -> Unit = {},
    private val scheduleDelayed: (Long, Runnable) -> Unit = { _, _ -> },
    private val cancelDelayed: (Runnable) -> Unit = {},
    private val onHorizontalDragFraction: (deltaPages: Float) -> Unit,
    private val onHorizontalDragSettled: (velocityPagesPerSec: Float) -> Unit,
    private val onGestureTriggered: (GestureType, startLogicalX: Float, startLogicalY: Float) -> Unit,
) {
    private enum class AxisLock { Undecided, HorizontalPage, VerticalSwipe, Pinch, DraggingItem }

    private var axisLock = AxisLock.Undecided
    private var pointerDownActive = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var initialPinchSpan = 0f
    private var pinchFired = false
    private var verticalFired = false
    private var lastTapUpTimeMs = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var velocityTracker: VelocityTracker? = null

    private val dragSlopLogical = 14f
    private val verticalTriggerLogical = 56f
    private val grabHoldTimeoutMs = 350L

    private val grabHoldRunnable = Runnable {
        if (pointerDownActive && axisLock == AxisLock.Undecided && isHomeInteractiveMode()) {
            if (onGrabHoldActivated(downX, downY)) {
                axisLock = AxisLock.DraggingItem
                onCancelSurfaceClickAndLongPress()
            }
        }
    }

    fun onTouch(event: MotionEvent, logicalX: Float, logicalY: Float): Boolean {
        if (!isHomeInteractiveMode()) {
            if (axisLock == AxisLock.DraggingItem) {
                onItemDragFinished(logicalX, logicalY, true)
            }
            resetTracking()
            return false
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelDelayed(grabHoldRunnable)
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                axisLock = AxisLock.Undecided
                pointerDownActive = true
                downX = logicalX
                downY = logicalY
                lastX = logicalX
                lastY = logicalY
                prevStepX = logicalX
                pinchFired = false
                verticalFired = false
                if (canGrabItemAt(logicalX, logicalY)) {
                    scheduleDelayed(grabHoldTimeoutMs, grabHoldRunnable)
                }
                return false // Let underlying Vulkan node also see ACTION_DOWN until drag slop or 350ms grab activates
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    cancelDelayed(grabHoldRunnable)
                    if (axisLock == AxisLock.DraggingItem) {
                        onItemDragFinished(lastX, lastY, true)
                    }
                    axisLock = AxisLock.Pinch
                    initialPinchSpan = pointerSpanPx(event)
                    pinchFired = false
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                lastX = logicalX
                lastY = logicalY

                if (axisLock == AxisLock.DraggingItem) {
                    onItemDragMoved(logicalX, logicalY)
                    return true
                }

                if (axisLock == AxisLock.Pinch && event.pointerCount >= 2) {
                    val span = pointerSpanPx(event)
                    if (!pinchFired && initialPinchSpan > 30f) {
                        val ratio = span / initialPinchSpan
                        if (ratio < 0.72f) {
                            pinchFired = true
                            onGestureTriggered(GestureType.PinchIn, downX, downY)
                        } else if (ratio > 1.34f) {
                            pinchFired = true
                            onGestureTriggered(GestureType.PinchOut, downX, downY)
                        }
                    }
                    return true
                }

                val dxTotal = logicalX - downX
                val dyTotal = logicalY - downY
                if (axisLock == AxisLock.Undecided) {
                    if (hypot(dxTotal.toDouble(), dyTotal.toDouble()) > dragSlopLogical) {
                        cancelDelayed(grabHoldRunnable)
                    }
                    if (abs(dxTotal) > dragSlopLogical && abs(dxTotal) > abs(dyTotal) * 1.15f) {
                        axisLock = AxisLock.HorizontalPage
                        prevStepX = logicalX
                        return true
                    } else if (abs(dyTotal) > dragSlopLogical && abs(dyTotal) > abs(dxTotal) * 1.15f) {
                        axisLock = AxisLock.VerticalSwipe
                        return true
                    }
                    return false
                }

                if (axisLock == AxisLock.HorizontalPage) {
                    val vw = getViewportWidthLogical().coerceAtLeast(200f)
                    val stepDx = (logicalX - prevStepX).coerceIn(-vw * 0.4f, vw * 0.4f)
                    prevStepX = logicalX
                    onHorizontalDragFraction(-stepDx / vw)
                    return true
                }

                if (axisLock == AxisLock.VerticalSwipe) {
                    if (!verticalFired && abs(dyTotal) >= verticalTriggerLogical) {
                        verticalFired = true
                        if (dyTotal < 0f) {
                            onGestureTriggered(GestureType.SwipeUp, downX, downY)
                        } else {
                            onGestureTriggered(GestureType.SwipeDown, downX, downY)
                        }
                    }
                    return true
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                cancelDelayed(grabHoldRunnable)
                pointerDownActive = false
                velocityTracker?.addMovement(event)
                val finishedAxis = axisLock
                if (finishedAxis == AxisLock.DraggingItem) {
                    val cancelled = (event.actionMasked == MotionEvent.ACTION_CANCEL)
                    resetTracking()
                    onItemDragFinished(logicalX, logicalY, cancelled)
                    return true
                }
                if (finishedAxis == AxisLock.HorizontalPage) {
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vxPx = velocityTracker?.xVelocity ?: 0f
                    val vwPxApprox = getViewportWidthLogical().coerceAtLeast(240f) * 2.5f
                    val vPagesPerSec = -(vxPx / vwPxApprox)
                    resetTracking()
                    onHorizontalDragSettled(vPagesPerSec)
                    return true
                }
                if (finishedAxis == AxisLock.VerticalSwipe || finishedAxis == AxisLock.Pinch) {
                    resetTracking()
                    return true
                }

                // Check double-tap ONLY on genuinely empty Home canvas space
                val moved = hypot((logicalX - downX).toDouble(), (logicalY - downY).toDouble()).toFloat()
                if (event.actionMasked == MotionEvent.ACTION_UP && moved < dragSlopLogical) {
                    if (isEmptyHomeSpaceAt(logicalX, logicalY)) {
                        val now = event.eventTime
                        val dt = now - lastTapUpTimeMs
                        val nearPrev = hypot((logicalX - lastTapX).toDouble(), (logicalY - lastTapY).toDouble()) < 42.0
                        if (dt in 55L..320L && nearPrev) {
                            lastTapUpTimeMs = 0L
                            resetTracking()
                            onGestureTriggered(GestureType.DoubleTap, logicalX, logicalY)
                            return true
                        }
                        lastTapUpTimeMs = now
                        lastTapX = logicalX
                        lastTapY = logicalY
                    } else {
                        lastTapUpTimeMs = 0L
                    }
                }
                resetTracking()
                return false
            }
        }
        return false
    }

    private var prevStepX = 0f

    private fun pointerSpanPx(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    private fun resetTracking() {
        cancelDelayed(grabHoldRunnable)
        pointerDownActive = false
        axisLock = AxisLock.Undecided
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
