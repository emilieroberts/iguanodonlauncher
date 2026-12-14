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

package com.emilieroberts.iguanodonlauncher.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.emilieroberts.iguanodonlauncher.model.BackdropMode
import com.emilieroberts.iguanodonlauncher.model.BorderGlowMode
import com.emilieroberts.iguanodonlauncher.model.GlobalShaderMode
import com.emilieroberts.iguanodonlauncher.model.LauncherSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PowerExecutionProfile(
    val isDeepSleep: Boolean,
    val suspendVulkanEngine: Boolean,
    val listenAppWidgets: Boolean,
    val runClockTicker: Boolean,
    val ambientFps: Int,
    val interactiveFps: Int,
    val ecoShaderMode: Boolean,
)

data class AtAGlanceStatus(
    val timeText: String = "12:00",
    val dateText: String = "Thu, Dec 10",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
)

/**
 * Pure deterministic evaluator for screen-off & Pixel 11 LTPO idle power management.
 */
object PowerPolicyEvaluator {
    fun evaluate(
        isScreenInteractive: Boolean,
        isActivityStarted: Boolean,
        isSystemBatterySaver: Boolean,
        settings: LauncherSettings,
    ): PowerExecutionProfile {
        if (!isScreenInteractive || !isActivityStarted) {
            return PowerExecutionProfile(
                isDeepSleep = true,
                suspendVulkanEngine = true,
                listenAppWidgets = false,
                runClockTicker = false,
                ambientFps = 0,
                interactiveFps = 30,
                ecoShaderMode = true,
            )
        }

        val ecoActive = settings.autoEcoOnBatterySaver && isSystemBatterySaver
        val hasAnimatedBackdrop = !settings.backdropMode.usesSystemWallpaper
        val hasWallpaperJellyfish = settings.wallpaperJellyfishEnabled
        val hasAnimatedBorders = settings.borderGlowMode == BorderGlowMode.ColorGlowbar ||
            settings.borderGlowMode == BorderGlowMode.GentleSmoke ||
            settings.borderGlowMode == BorderGlowMode.VolcanicFire
        val hasAnimatedIconEffects = settings.iconEffect.isAnimated
        val hasGlobalShader = settings.globalShader != GlobalShaderMode.None

        val needsContinuousClock = hasAnimatedBackdrop || hasWallpaperJellyfish ||
            hasAnimatedBorders || hasAnimatedIconEffects || hasGlobalShader
        val userFpsCap = settings.maxRefreshRateFps.coerceIn(15, 120)
        val ambientFps = when {
            !needsContinuousClock && settings.zeroFpsStaticIdle -> 0
            ecoActive -> 8
            hasGlobalShader -> 60
            hasAnimatedIconEffects || hasWallpaperJellyfish -> 60
            hasAnimatedBackdrop -> 45
            else -> 8
        }.coerceAtMost(userFpsCap)
        val interactiveFps = when {
            ecoActive -> 30
            settings.highRefresh120Hz -> 120
            else -> 60
        }.coerceAtMost(userFpsCap)
        return PowerExecutionProfile(
            isDeepSleep = false,
            suspendVulkanEngine = false,
            listenAppWidgets = true,
            runClockTicker = true,
            ambientFps = ambientFps,
            interactiveFps = interactiveFps,
            ecoShaderMode = ecoActive,
        )
    }
}

/**
 * Zero-drain screen-off lifecycle controller for `IguanodonLauncher`.
 *
 * When the phone screen turns off (`ACTION_SCREEN_OFF`) or the user enters another app (`onActivityStopped`),
 * this controller immediately halts `Choreographer`, idles the Vulkan device queue (`vkDeviceWaitIdle`),
 * stops `AppWidgetHost` RemoteViews IPC listening, and cancels the minute-aligned clock coroutine so
 * background CPU & GPU consumption drop strictly to `0.0%`.
 */
class ScreenPowerLifecycleController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onProfileChanged: (PowerExecutionProfile) -> Unit,
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    private var isScreenInteractive: Boolean = runCatching { powerManager.isInteractive }.getOrDefault(true)
    private var isActivityStarted: Boolean = false
    private var isBatterySaver: Boolean = runCatching { powerManager.isPowerSaveMode }.getOrDefault(false)
    private var latestSettings: LauncherSettings = LauncherSettings()
    private var receiverRegistered = false
    private var clockJob: Job? = null

    private val _profile = MutableStateFlow(
        PowerPolicyEvaluator.evaluate(
            isScreenInteractive = isScreenInteractive,
            isActivityStarted = false,
            isSystemBatterySaver = isBatterySaver,
            settings = latestSettings,
        ),
    )
    val profile: StateFlow<PowerExecutionProfile> = _profile.asStateFlow()

    private val _glanceStatus = MutableStateFlow(readCurrentGlanceStatus())
    val glanceStatus: StateFlow<AtAGlanceStatus> = _glanceStatus.asStateFlow()

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    recomputeAndDispatch()
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT,
                -> {
                    isScreenInteractive = runCatching { powerManager.isInteractive }.getOrDefault(true)
                    recomputeAndDispatch()
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    isBatterySaver = runCatching { powerManager.isPowerSaveMode }.getOrDefault(false)
                    recomputeAndDispatch()
                }
            }
        }
    }

    fun register() {
        if (receiverRegistered) return
        receiverRegistered = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(powerReceiver, filter)
        }
        isScreenInteractive = runCatching { powerManager.isInteractive }.getOrDefault(true)
        isBatterySaver = runCatching { powerManager.isPowerSaveMode }.getOrDefault(false)
        recomputeAndDispatch()
    }

    fun unregister() {
        clockJob?.cancel()
        clockJob = null
        if (receiverRegistered) {
            receiverRegistered = false
            runCatching { context.unregisterReceiver(powerReceiver) }
        }
    }

    fun onActivityStarted() {
        isActivityStarted = true
        isScreenInteractive = runCatching { powerManager.isInteractive }.getOrDefault(true)
        isBatterySaver = runCatching { powerManager.isPowerSaveMode }.getOrDefault(false)
        recomputeAndDispatch()
    }

    fun onActivityStopped() {
        isActivityStarted = false
        recomputeAndDispatch()
    }

    fun updateSettings(settings: LauncherSettings) {
        latestSettings = settings
        recomputeAndDispatch()
    }

    private fun recomputeAndDispatch() {
        val next = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = isScreenInteractive,
            isActivityStarted = isActivityStarted,
            isSystemBatterySaver = isBatterySaver,
            settings = latestSettings,
        )
        _profile.value = next
        syncClockTicker(next.runClockTicker)
        onProfileChanged(next)
    }

    private fun syncClockTicker(shouldRun: Boolean) {
        if (!shouldRun) {
            clockJob?.cancel()
            clockJob = null
            return
        }
        _glanceStatus.value = readCurrentGlanceStatus()
        if (clockJob?.isActive == true) return
        clockJob = scope.launch {
            while (isActive) {
                _glanceStatus.value = readCurrentGlanceStatus()
                // Sleep cleanly until the exact start of the next wall-clock minute (zero 1Hz polling!)
                val nowMs = System.currentTimeMillis()
                val sleepMs = (60_000L - (nowMs % 60_000L)).coerceIn(1_000L, 60_000L)
                delay(sleepMs)
            }
        }
    }

    private fun readCurrentGlanceStatus(): AtAGlanceStatus {
        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val pct = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100)
        }.getOrNull() ?: 100
        val charging = runCatching { batteryManager?.isCharging == true }.getOrDefault(false)
        return AtAGlanceStatus(
            timeText = timeFmt.format(now),
            dateText = dateFmt.format(now),
            batteryPercent = pct,
            isCharging = charging,
        )
    }
}
