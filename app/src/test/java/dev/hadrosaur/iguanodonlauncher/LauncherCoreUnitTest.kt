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

package dev.hadrosaur.iguanodonlauncher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hadrosaur.iguanodonlauncher.data.AppFilterXmlParser
import dev.hadrosaur.iguanodonlauncher.data.IconPackAndRasterEngine
import dev.hadrosaur.iguanodonlauncher.data.LauncherJsonCodec
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.AppEntry
import dev.hadrosaur.iguanodonlauncher.model.BackdropMode
import dev.hadrosaur.iguanodonlauncher.model.BorderGlowMode
import dev.hadrosaur.iguanodonlauncher.model.DockItem
import dev.hadrosaur.iguanodonlauncher.model.FolderCoverStyle
import dev.hadrosaur.iguanodonlauncher.model.FolderMember
import dev.hadrosaur.iguanodonlauncher.model.GlobalShaderMode
import dev.hadrosaur.iguanodonlauncher.model.GridPlacementSolver
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.IconEffectPreset
import dev.hadrosaur.iguanodonlauncher.model.IconShapePreset
import dev.hadrosaur.iguanodonlauncher.model.JellyfishColorPreset
import dev.hadrosaur.iguanodonlauncher.model.LauncherBackupPayload
import dev.hadrosaur.iguanodonlauncher.model.LauncherSettings
import dev.hadrosaur.iguanodonlauncher.model.RgbaIconBitmap
import dev.hadrosaur.iguanodonlauncher.model.ScreenTransitionEffect
import dev.hadrosaur.iguanodonlauncher.model.WallpaperScrollMode
import dev.hadrosaur.iguanodonlauncher.model.computePageTransform
import dev.hadrosaur.iguanodonlauncher.model.computeWallpaperScrollOffset
import dev.hadrosaur.iguanodonlauncher.model.projectCube3dPoint
import dev.hadrosaur.iguanodonlauncher.model.projectWheel2dPoint
import dev.hadrosaur.iguanodonlauncher.model.resolveHomeItemLocalBounds
import dev.hadrosaur.iguanodonlauncher.model.resolveJellyfishColors
import dev.hadrosaur.iguanodonlauncher.power.PowerPolicyEvaluator
import dev.hadrosaur.iguanodonlauncher.ui.GlassActionPill
import dev.hadrosaur.iguanodonlauncher.ui.HorizontalOptionPills
import dev.hadrosaur.iguanodonlauncher.ui.SettingStepperRow
import dev.hadrosaur.iguanodonlauncher.ui.SettingToggleRow
import dev.hadrosaur.iguanodonlauncher.ui.SettingsTab
import dev.hadrosaur.iguanodonlauncher.ui.absorbOverlayTouches
import dev.hadrosaur.iguanodonlauncher.ui.filterDrawerApps
import dev.hadrosaur.iguanodonlauncher.ui.longPressOnly
import dev.hadrosaur.iguanodonlauncher.ui.luminousGlassSurface
import dev.hadrosaur.iguanodonlauncher.ui.resolveIguanodonThemeId
import dev.hadrosaur.iguanodonlauncher.widgets.WidgetProviderCatalogItem
import dev.hadrosaur.iguanodonlauncher.widgets.filterAndGroupWidgetCatalog
import dev.hadrosaur.iguanodonlauncher.widgets.isVisibleHomeWidgetProvider
import dev.hadrosaur.iguanodonlauncher.widgets.sanitizeWidgetLabelAscii
import iguanodon.compose.Alignment
import iguanodon.compose.Arrangement
import iguanodon.compose.Box
import iguanodon.compose.Color
import iguanodon.compose.Column
import iguanodon.compose.FontWeight
import iguanodon.compose.IguanodonCompositionHost
import iguanodon.compose.MaterialExpressiveTheme
import iguanodon.compose.Modifier
import iguanodon.compose.RgbaImage
import iguanodon.compose.RoundedCornerShape
import iguanodon.compose.Row
import iguanodon.compose.Text
import iguanodon.compose.auroraLuminosity
import iguanodon.compose.background
import iguanodon.compose.bridge.IguanodonNativeBridge
import iguanodon.compose.bridge.IguanodonSession
import iguanodon.compose.dp
import iguanodon.compose.fillMaxSize
import iguanodon.compose.fillMaxWidth
import iguanodon.compose.globalCandlelightShader
import iguanodon.compose.globalMonarchButterfliesShader
import iguanodon.compose.globalFogShader
import iguanodon.compose.globalRaindropsShader
import iguanodon.compose.globalRisingSmokeShader
import iguanodon.compose.graphicsTransform
import iguanodon.compose.height
import iguanodon.compose.padding
import iguanodon.compose.size
import iguanodon.compose.sp
import iguanodon.compose.translucentJellyfishOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherCoreUnitTest {

    private fun optionalTestArtifactDir(): java.io.File? =
        System.getenv("IGUANODON_TEST_ARTIFACT_DIR")
            ?.takeIf { it.isNotBlank() }
            ?.let { java.io.File(it) }
            ?.takeIf { it.isDirectory }

    @Test
    fun allEightScreenTransitionEffectsSettleToCleanSingleScreenAndIncludeWheel() {
        val w = 540f
        val h = 960f
        assertEquals(8, ScreenTransitionEffect.entries.size)
        for (effect in ScreenTransitionEffect.entries) {
            val center = computePageTransform(effect, pageDelta = 0f, viewportWidthDp = w, viewportHeightDp = h)
            assertTrue("Center page must be visible for $effect", center.isVisible)
            assertEquals(0f, center.offsetXDp, 0.01f)
            assertEquals(0f, center.offsetYDp, 0.01f)
            assertEquals(1f, center.scaleX, 0.01f)
            assertEquals(1f, center.scaleY, 0.01f)
            assertEquals(1f, center.alpha, 0.01f)
            assertEquals(0f, center.rotationYRad, 0.001f)
            assertEquals(0f, center.rotationZRad, 0.001f)

            // CRITICAL: At rest (`pageDelta = +/-1.0f`), EVERY transition must hide neighboring screens completely!
            for (neighborDelta in listOf(-1.0f, 1.0f, -2.0f, 1.5f)) {
                val neighbor = computePageTransform(effect, pageDelta = neighborDelta, viewportWidthDp = w, viewportHeightDp = h)
                assertFalse(
                    "Settled neighboring page (delta=$neighborDelta) MUST NOT remain visible underneath for $effect",
                    neighbor.isVisible,
                )
                assertEquals(0f, neighbor.alpha, 0.001f)
            }

            val midLeft = computePageTransform(effect, pageDelta = -0.45f, viewportWidthDp = w, viewportHeightDp = h)
            val midRight = computePageTransform(effect, pageDelta = 0.45f, viewportWidthDp = w, viewportHeightDp = h)
            assertTrue("Mid-swipe pages must be visible for $effect", midLeft.isVisible && midRight.isVisible)
            assertTrue(
                "Left/right pages should separate horizontally, by 3D Y-rotation, or by 2D Wheel Z-rotation for $effect",
                midLeft.offsetXDp < midRight.offsetXDp ||
                    midLeft.rotationYRad != midRight.rotationYRad ||
                    midLeft.rotationZRad < midRight.rotationZRad,
            )
        }

        // Verify ZoomLuminosity never renders two overlapping screens simultaneously at contPage = 0.30 or 0.70
        for (contPage in listOf(0.30f, 0.70f)) {
            val p0 = computePageTransform(ScreenTransitionEffect.ZoomLuminosity, 0f - contPage, w, h)
            val p1 = computePageTransform(ScreenTransitionEffect.ZoomLuminosity, 1f - contPage, w, h)
            assertTrue(
                "ZoomLuminosity must show strictly ONE page at a time at contPage=$contPage",
                p0.isVisible xor p1.isVisible,
            )
        }

        // Verify Wheel rotates outgoing screen left and incoming screen right around middle-bottom-center axis
        val wheelOut = computePageTransform(ScreenTransitionEffect.Wheel, pageDelta = -0.50f, viewportWidthDp = w, viewportHeightDp = h)
        val wheelIn = computePageTransform(ScreenTransitionEffect.Wheel, pageDelta = 0.50f, viewportWidthDp = w, viewportHeightDp = h)
        assertTrue(wheelOut.isVisible && wheelIn.isVisible)
        val (outRightX, _) = projectWheel2dPoint(w - 30f, h * 0.52f, w, h, wheelOut.rotationZRad)
        val (inLeftX, _) = projectWheel2dPoint(30f, h * 0.52f, w, h, wheelIn.rotationZRad)
        assertTrue(
            "Outgoing Wheel screen right edge ($outRightX) must stay clear of incoming Wheel left edge ($inLeftX)",
            outRightX < inLeftX,
        )

        // Verify Cube3D welds adjacent pages along the exact same 3D vertical ridge at contPage = 0.35
        val leftFace = computePageTransform(ScreenTransitionEffect.Cube3D, pageDelta = -0.35f, viewportWidthDp = w, viewportHeightDp = h)
        val rightFace = computePageTransform(ScreenTransitionEffect.Cube3D, pageDelta = 0.65f, viewportWidthDp = w, viewportHeightDp = h)
        assertTrue(leftFace.isVisible && rightFace.isVisible)
        val (sxL, syL, _) = projectCube3dPoint(w, 220f, w, h, leftFace.rotationYRad)
        val (sxR, syR, _) = projectCube3dPoint(0f, 220f, w, h, rightFace.rotationYRad)
        assertEquals("Adjacent Cube3D faces must meet seamlessly in X", sxL, sxR, 0.05f)
        assertEquals("Adjacent Cube3D faces must meet seamlessly in Y", syL, syR, 0.05f)

        // Verify back-facing Cube3D facet beyond perspective horizon (> ~74 deg) is culled cleanly
        val backFace = computePageTransform(ScreenTransitionEffect.Cube3D, pageDelta = 0.92f, viewportWidthDp = w, viewportHeightDp = h)
        assertFalse("Back-facing Cube3D facet beyond perspective horizon must cull", backFace.isVisible)
    }

    @Test
    fun screenOffAndBatterySaverEnforceZeroDrainPowerProfile() {
        val baseSettings = LauncherSettings(
            backdropMode = BackdropMode.SystemWallpaperGlass,
            borderGlowMode = BorderGlowMode.SubtleGlass,
            highRefresh120Hz = true,
            zeroFpsStaticIdle = true,
        )

        // 1. Screen OFF -> strict zero-power deep sleep
        val screenOff = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = false,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = baseSettings,
        )
        assertTrue(screenOff.isDeepSleep)
        assertTrue(screenOff.suspendVulkanEngine)
        assertFalse(screenOff.listenAppWidgets)
        assertFalse(screenOff.runClockTicker)
        assertEquals(0, screenOff.ambientFps)

        // 2. Another app opened (Activity stopped while screen ON) -> strict zero-power deep sleep
        val backgrounded = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = false,
            isSystemBatterySaver = false,
            settings = baseSettings,
        )
        assertTrue(backgrounded.suspendVulkanEngine)
        assertFalse(backgrounded.listenAppWidgets)

        // 3. Screen ON over translucent system wallpaper -> 120Hz interactive + 0 FPS static idle!
        val pixel11Active = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = baseSettings,
        )
        assertFalse(pixel11Active.suspendVulkanEngine)
        assertTrue(pixel11Active.listenAppWidgets)
        assertEquals(0, pixel11Active.ambientFps)
        assertEquals(120, pixel11Active.interactiveFps)

        // 4. Screen ON with animated Aurora Luminosity Vulkan backdrop -> 14 FPS ambient + 120Hz touch
        val auroraProfile = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = baseSettings.copy(backdropMode = BackdropMode.AuroraLuminosity),
        )
        assertEquals(45, auroraProfile.ambientFps)
        assertEquals(120, auroraProfile.interactiveFps)

        // 5. Android System Battery Saver -> automatic 30Hz Eco cap
        val ecoProfile = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = true,
            settings = baseSettings,
        )
        assertTrue(ecoProfile.ecoShaderMode)
        assertEquals(30, ecoProfile.interactiveFps)
    }

    @Test
    fun gridPlacementSolverRespectsMultiCellWidgetSpans() {
        val items = listOf<HomeItem>(
            HomeItem.WidgetItem(
                id = "w1",
                page = 0,
                row = 0,
                col = 0,
                spanX = 4,
                spanY = 2,
                appWidgetId = 101,
                providerPackage = "com.google.android.deskclock",
                providerClass = "com.android.alarmclock.DigitalAppWidgetProvider",
                label = "Clock",
            ),
        )
        // Cell (1, 2) is covered by the 4x2 widget -> cannot place 1x1 app there
        assertFalse(GridPlacementSolver.canFitSpan(items, page = 0, row = 1, col = 2, spanX = 1, spanY = 1, rows = 5, cols = 5))
        // Cell (0, 4) is free!
        val free = GridPlacementSolver.findFirstFreeSlot(items, pageCount = 2, rows = 5, cols = 5, spanX = 1, spanY = 1, preferredPage = 0)
        assertEquals(Triple(0, 0, 4), free)
        // A 5x4 widget cannot fit on page 0, so it overflows cleanly onto page 1 at (0, 0)
        val page1Slot = GridPlacementSolver.findFirstFreeSlot(items, pageCount = 2, rows = 5, cols = 5, spanX = 5, spanY = 4, preferredPage = 0)
        assertEquals(Triple(1, 0, 0), page1Slot)
        // A 6x6 widget cannot fit on a 5x5 grid anywhere
        assertNull(GridPlacementSolver.findFirstFreeSlot(items, pageCount = 2, rows = 5, cols = 5, spanX = 6, spanY = 6))
    }

    @Test
    fun appFilterXmlParserExtractsComponentAndPackageFallbacks() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <resources>
                <item component="ComponentInfo{com.google.android.dialer/com.google.android.dialer.extensions.GoogleDialtactsActivity}" drawable="google_phone_alt" />
                <item component="ComponentInfo{org.mozilla.firefox/org.mozilla.firefox.App}" drawable="firefox_nightly" />
            </resources>
        """.trimIndent()
        val parsed = AppFilterXmlParser.parseRawXml(sampleXml)
        assertEquals(
            "google_phone_alt",
            parsed["com.google.android.dialer/com.google.android.dialer.extensions.GoogleDialtactsActivity"],
        )
        assertEquals("google_phone_alt", parsed["com.google.android.dialer/*"])
        assertEquals("firefox_nightly", parsed["org.mozilla.firefox/org.mozilla.firefox.App"])
    }

    @Test
    fun jsonBackupAndRestoreRoundtripsPolymorphicWorkspace() {
        val original = LauncherBackupPayload(
            exportedAtEpochMs = 1796900000000L,
            settings = LauncherSettings(
                homeRows = 6,
                homeCols = 5,
                surfaceGlassAlpha = 0.28f,
                luminosityIntensity = 0.85f,
                screenTransition = ScreenTransitionEffect.Cube3D,
                iconShape = IconShapePreset.LiquidSquircle,
                backdropMode = BackdropMode.AuroraLuminosity,
                hiddenPackages = setOf("com.example.bloat"),
            ),
            homeItems = listOf(
                HomeItem.AppShortcutItem(
                    id = "a1",
                    page = 0,
                    row = 4,
                    col = 1,
                    packageName = "com.android.chrome",
                    activityName = "com.google.android.apps.chrome.Main",
                    customLabel = "Web",
                ),
                HomeItem.FolderItem(
                    id = "f1",
                    page = 0,
                    row = 4,
                    col = 0,
                    title = "Social",
                    coverStyle = FolderCoverStyle.LuminosityRing,
                    members = listOf(FolderMember("org.thoughtcrime.securesms", "org.thoughtcrime.securesms.RoutingActivity")),
                ),
                HomeItem.WidgetItem(
                    id = "w1",
                    page = 1,
                    row = 0,
                    col = 0,
                    spanX = 4,
                    spanY = 2,
                    appWidgetId = 42,
                    providerPackage = "com.google.android.googlequicksearchbox",
                    providerClass = "SearchWidgetProvider",
                    label = "At a Glance",
                ),
            ),
            dockItems = listOf(
                DockItem.DockAppItem(
                    id = "d1",
                    dockPage = 0,
                    slot = 0,
                    packageName = "com.google.android.dialer",
                    activityName = "DialtactsActivity",
                ),
            ),
        )

        val encoded = LauncherJsonCodec.encodeBackup(original)
        val restored = LauncherJsonCodec.decodeBackup(encoded)
        assertNotNull(restored)
        assertEquals(ScreenTransitionEffect.Cube3D, restored.settings.screenTransition)
        assertEquals(IconShapePreset.LiquidSquircle, restored.settings.iconShape)
        assertEquals(3, restored.homeItems.size)
        assertEquals(1, restored.dockItems.size)
        assertTrue(restored.settings.hiddenPackages.contains("com.example.bloat"))
    }

    @Test
    fun drawerFilterHonorsCategoriesHiddenAppsLettersAndCustomLabels() {
        val sampleApps = listOf(
            AppEntry("com.google.android.apps.messaging", "Main", 0L, "Messages", AppCategory.Social),
            AppEntry("com.spotify.music", "Main", 0L, "Spotify", AppCategory.Media),
            AppEntry("com.example.secret", "Main", 0L, "Vault", AppCategory.Utilities),
        )
        val hidden = setOf("com.example.secret")
        val customLabels = mapOf("com.spotify.music/Main" to "AudioBox")

        val visibleAll = filterDrawerApps(sampleApps, AppCategory.All, "", null, hidden, customLabels)
        assertEquals(2, visibleAll.size)

        val hiddenTab = filterDrawerApps(sampleApps, AppCategory.Hidden, "", null, hidden, customLabels)
        assertEquals(1, hiddenTab.size)
        assertEquals("com.example.secret", hiddenTab.first().packageName)

        val byCustomNameAndLetter = filterDrawerApps(sampleApps, AppCategory.All, "audiobox", 'A', hidden, customLabels)
        assertEquals(1, byCustomNameAndLetter.size)
        assertEquals("com.spotify.music", byCustomNameAndLetter.first().packageName)

        // Personal / Work profile separation (same package may exist in both profiles)
        val profileApps = sampleApps + listOf(
            AppEntry("com.google.android.gm", "Main", 10L, "Gmail", AppCategory.Social, isWorkProfile = true),
            AppEntry("com.google.android.apps.messaging", "Main", 10L, "Messages", AppCategory.Social, isWorkProfile = true),
        )
        val personal = filterDrawerApps(profileApps, AppCategory.All, "", null, hidden, customLabels, dev.hadrosaur.iguanodonlauncher.model.DrawerProfileTab.Personal)
        val work = filterDrawerApps(profileApps, AppCategory.All, "", null, hidden, customLabels, dev.hadrosaur.iguanodonlauncher.model.DrawerProfileTab.Work)
        assertEquals(2, personal.size)
        assertTrue(personal.none { it.isWorkProfile })
        assertEquals(listOf("Gmail", "Messages"), work.map { it.label })
        assertTrue(work.all { it.userSerial == 10L })
        assertEquals("No profile tab = both profiles", 4, filterDrawerApps(profileApps, AppCategory.All, "", null, hidden, customLabels).size)
    }

    @Test
    fun customJellyfishColourHsvAndSeparateIconShaderIntensity() {
        // HSV <-> ARGB roundtrip
        for (argb in listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF2E6BFF.toInt(), 0xFF8B5CF6.toInt(), 0xFFFFB830.toInt())) {
            val hsv = dev.hadrosaur.iguanodonlauncher.model.argbToHsv(argb)
            val back = dev.hadrosaur.iguanodonlauncher.model.hsvToArgb(hsv[0], hsv[1], hsv[2])
            for (shift in intArrayOf(16, 8, 0)) {
                val a = (argb shr shift) and 0xFF
                val b = (back shr shift) and 0xFF
                assertTrue("HSV roundtrip channel drift for ${Integer.toHexString(argb)}", kotlin.math.abs(a - b) <= 1)
            }
        }
        assertEquals("#2E6BFF", dev.hadrosaur.iguanodonlauncher.model.formatArgbHex(0xFF2E6BFF.toInt()))

        // Custom preset resolves to the user's colour (and a derived secondary), presets stay untouched
        val custom = LauncherSettings(jellyfishColorPreset = JellyfishColorPreset.Custom, jellyfishCustomArgb = 0xFF18F29C.toInt())
        val resolved = custom.resolveJellyfishColors()
        assertEquals(0xFF18F29C.toInt(), resolved.primaryArgb)
        assertTrue(resolved.secondaryArgb != resolved.primaryArgb)
        assertFalse(resolved.rainbowCycle)
        val preset = LauncherSettings(jellyfishColorPreset = JellyfishColorPreset.IguanodonRed).resolveJellyfishColors()
        assertEquals(JellyfishColorPreset.IguanodonRed.primaryArgb, preset.primaryArgb)

        // Border glow & icon shader intensities are independent and survive backup/restore
        val st = LauncherSettings(glowIntensity = 0.20f, iconEffectIntensity = 0.90f, jellyfishColorPreset = JellyfishColorPreset.Custom, jellyfishCustomArgb = 0xFF123456.toInt())
        val decoded = LauncherJsonCodec.decodeBackup(LauncherJsonCodec.encodeBackup(LauncherBackupPayload(settings = st)))!!.settings
        assertEquals(0.20f, decoded.glowIntensity, 0.0001f)
        assertEquals(0.90f, decoded.iconEffectIntensity, 0.0001f)
        assertEquals(JellyfishColorPreset.Custom, decoded.jellyfishColorPreset)
        assertEquals(0xFF123456.toInt(), decoded.jellyfishCustomArgb)

        // Old backups still containing the removed `showSearchBarOnHome` key decode cleanly
        val legacy = LauncherJsonCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings()))
            .replace("\"homeRows\"", "\"showSearchBarOnHome\":true,\"homeRows\"")
        assertNotNull(LauncherJsonCodec.decodeBackup(legacy))
    }

    @Test
    fun allDisplayStringsAndTruncatedLabelsAreStrictlyPrintableAsciiForGlyphAtlas() {
        val allStrings = buildList {
            add(dev.hadrosaur.iguanodonlauncher.ui.truncateLabel("Google Play Services Extended", 12))
            BackdropMode.entries.forEach { add(it.displayName) }
            JellyfishColorPreset.entries.forEach { add(it.displayName) }
            WallpaperScrollMode.entries.forEach { add(it.displayName) }
            BorderGlowMode.entries.forEach { add(it.displayName) }
            IconShapePreset.entries.forEach { add(it.displayName) }
            IconEffectPreset.entries.forEach { add(it.displayName) }
            GlobalShaderMode.entries.forEach { add(it.displayName); add(it.subtitle) }
            ScreenTransitionEffect.entries.forEach { add(it.displayName); add(it.subtitle) }
            FolderCoverStyle.entries.forEach { add(it.displayName) }
            AppCategory.entries.forEach { add(it.displayName) }
            dev.hadrosaur.iguanodonlauncher.model.DrawerStyle.entries.forEach { add(it.displayName) }
            dev.hadrosaur.iguanodonlauncher.model.GestureType.entries.forEach { add(it.displayName) }
            dev.hadrosaur.iguanodonlauncher.model.GestureAction.entries.forEach { add(it.displayName) }
            dev.hadrosaur.iguanodonlauncher.ui.SettingsTab.entries.forEach { add(it.title) }
        }
        for (str in allStrings) {
            assertTrue(
                "String '$str' contains non-ASCII glyph unsupported by 128-entry Vulkan glyph atlas",
                str.all { it.code in 32..126 },
            )
        }
    }

    @Test
    fun wallpaperScrollOffsetMapsPagesRubberBandAndModes() {
        // 1. Standard & ForceWide sweep across 3 pages: 0.03 -> 0.50 -> 0.97
        for (mode in listOf(WallpaperScrollMode.Standard, WallpaperScrollMode.ForceWide)) {
            val p0 = computeWallpaperScrollOffset(0f, pageCount = 3, mode = mode)
            val p1 = computeWallpaperScrollOffset(1f, pageCount = 3, mode = mode)
            val p2 = computeWallpaperScrollOffset(2f, pageCount = 3, mode = mode)
            assertEquals(0.03f, p0, 0.002f)
            assertEquals(0.50f, p1, 0.002f)
            assertEquals(0.97f, p2, 0.002f)

            // Rubber-band overscroll shifts further into edge cushion while strictly staying in 0..1
            val leftOver = computeWallpaperScrollOffset(-0.32f, pageCount = 3, mode = mode)
            val rightOver = computeWallpaperScrollOffset(2.32f, pageCount = 3, mode = mode)
            assertTrue("Left overscroll should move < p0 while staying >= 0", leftOver in 0.0f..p0 && leftOver < p0)
            assertTrue("Right overscroll should move > p2 while staying <= 1", rightOver in p2..1.0f && rightOver > p2)
        }

        // 2. Reverse sweeps inversely: 0.97 -> 0.50 -> 0.03
        assertEquals(0.97f, computeWallpaperScrollOffset(0f, pageCount = 3, mode = WallpaperScrollMode.Reverse), 0.002f)
        assertEquals(0.50f, computeWallpaperScrollOffset(1f, pageCount = 3, mode = WallpaperScrollMode.Reverse), 0.002f)
        assertEquals(0.03f, computeWallpaperScrollOffset(2f, pageCount = 3, mode = WallpaperScrollMode.Reverse), 0.002f)

        // 3. Off stays locked at 0.50 across all pages & overscroll
        assertEquals(0.50f, computeWallpaperScrollOffset(0f, pageCount = 5, mode = WallpaperScrollMode.Off), 0.0001f)
        assertEquals(0.50f, computeWallpaperScrollOffset(4f, pageCount = 5, mode = WallpaperScrollMode.Off), 0.0001f)
        assertEquals(0.50f, computeWallpaperScrollOffset(-0.3f, pageCount = 5, mode = WallpaperScrollMode.Off), 0.0001f)

        // 4. Single-page workspace centers at 0.50 and gently shifts on rubber-band drag
        assertEquals(0.50f, computeWallpaperScrollOffset(0f, pageCount = 1, mode = WallpaperScrollMode.Standard), 0.0001f)
        assertTrue(computeWallpaperScrollOffset(0.25f, pageCount = 1, mode = WallpaperScrollMode.Standard) > 0.50f)
    }

    @Test
    fun panoramicVulkanShaderWallpaperPansAcrossDesktopPages() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 240
        val vh = 320
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var contPage by mutableStateOf(0f)
            host.setContent {
                val wpOffset = computeWallpaperScrollOffset(contPage, pageCount = 3, mode = WallpaperScrollMode.Standard)
                val panoW = (vw * 2.20f).dp
                val shiftX = -wpOffset * (vw * 1.20f)
                Box(modifier = Modifier.size(vw.dp, vh.dp)) {
                    Box(
                        modifier = Modifier
                            .size(panoW, vh.dp)
                            .graphicsTransform(offsetXDp = shiftX)
                            .background(Color(0xFF0E1624))
                            .auroraLuminosity(0.85f),
                    )
                }
            }

            host.doFrame(16_000_000L)
            val page0Rgba = ByteArray(vw * vh * 4)
            session.renderFrame(0f, page0Rgba)

            contPage = 2f
            host.doFrame(32_000_000L)
            val page2Rgba = ByteArray(vw * vh * 4)
            // Pass dt=0f so time_sec stays identical; any pixel difference is purely from horizontal wallpaper panning!
            session.renderFrame(0f, page2Rgba)

            var changedChannels = 0
            for (i in page0Rgba.indices step 4) {
                if (page0Rgba[i] != page2Rgba[i] ||
                    page0Rgba[i + 1] != page2Rgba[i + 1] ||
                    page0Rgba[i + 2] != page2Rgba[i + 2]
                ) {
                    changedChannels++
                }
            }
            assertTrue(
                "Panoramic AuroraLuminosity Vulkan backdrop must visibly pan across desktop pages (changed pixels=$changedChannels)",
                changedChannels > (vw * vh) / 4,
            )
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanRendersTrue3DCubeRotatingWholeDesktopScreen() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            val settings = LauncherSettings(screenTransition = ScreenTransitionEffect.Cube3D)
            val contPage = 0.35f // Mid-rotation between Page 0 (-31.5 deg) and Page 1 (+58.5 deg)

            fun buildIcon(rBase: Int, gBase: Int, bBase: Int): ByteArray {
                val out = ByteArray(48 * 48 * 4)
                for (y in 0 until 48) {
                    for (x in 0 until 48) {
                        val i = (y * 48 + x) * 4
                        out[i] = (rBase + x * 2).coerceIn(0, 255).toByte()
                        out[i + 1] = (gBase + y * 2).coerceIn(0, 255).toByte()
                        out[i + 2] = bBase.coerceIn(0, 255).toByte()
                        out[i + 3] = 255.toByte()
                    }
                }
                return out
            }
            val iconTeal = buildIcon(24, 150, 245)
            val iconCoral = buildIcon(235, 68, 90)
            val iconGold = buildIcon(240, 175, 42)
            val iconEmerald = buildIcon(36, 185, 130)

            val leftTx = computePageTransform(ScreenTransitionEffect.Cube3D, -contPage, vw.toFloat(), 880f)
            val rightTx = computePageTransform(ScreenTransitionEffect.Cube3D, 1f - contPage, vw.toFloat(), 880f)

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(settings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF14355C))
                            .auroraLuminosity(0.78f),
                    ) {
                        Column(
                            modifier = Modifier
                                .size(vw.dp, vh.dp)
                                .padding(top = 36.dp, bottom = 22.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Unclipped Whole-Desktop 3D Cube Container (Page 1 drawn first, Page 0 drawn second)
                            Box(modifier = Modifier.size(vw.dp, 862.dp)) {
                                // Right incoming cube face (+58.5 deg)
                                Column(
                                    modifier = Modifier
                                        .size(vw.dp, 862.dp)
                                        .padding(horizontal = 10.dp)
                                        .graphicsTransform(
                                            alpha = rightTx.alpha,
                                            rotationYRad = rightTx.rotationYRad,
                                        ),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(58.dp)
                                            .luminousGlassSurface(settings)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("00:14  Fri, Dec 11", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    Column(modifier = Modifier.size(448.dp, 780.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                                        for (rowIdx in 0 until 5) {
                                            Row(modifier = Modifier.size(448.dp, 110.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                for ((ci, lbl) in listOf("Docs", "Drive", "Maps", "Files", "Voice").withIndex()) {
                                                    Column(
                                                        modifier = Modifier.size(86.dp, 100.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center,
                                                    ) {
                                                        RgbaImage(
                                                            48,
                                                            48,
                                                            if ((rowIdx + ci) % 2 == 0) iconCoral else iconEmerald,
                                                            "r_${rowIdx}_$ci",
                                                            modifier = Modifier.size(56.dp),
                                                        )
                                                        Text(lbl, fontSize = 12.sp, color = Color.White)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Left outgoing cube face (-31.5 deg)
                                Column(
                                    modifier = Modifier
                                        .size(vw.dp, 862.dp)
                                        .padding(horizontal = 10.dp)
                                        .graphicsTransform(
                                            alpha = leftTx.alpha,
                                            rotationYRad = leftTx.rotationYRad,
                                        ),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(58.dp)
                                            .luminousGlassSurface(settings)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("00:14  Fri, Dec 11", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            Text("56% | Search", fontSize = 11.sp, color = Color(0xFFD0E4FF))
                                        }
                                        GlassActionPill(label = "Settings", onClick = {})
                                    }
                                    Column(modifier = Modifier.size(448.dp, 780.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                                        for (rowIdx in 0 until 5) {
                                            Row(modifier = Modifier.size(448.dp, 110.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                for ((ci, lbl) in listOf("Books", "Photos", "Calc", "Notes", "Music").withIndex()) {
                                                    Column(
                                                        modifier = Modifier.size(86.dp, 100.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center,
                                                    ) {
                                                        RgbaImage(
                                                            48,
                                                            48,
                                                            if ((rowIdx + ci) % 2 == 0) iconTeal else iconGold,
                                                            "l_${rowIdx}_$ci",
                                                            modifier = Modifier.size(56.dp),
                                                        )
                                                        Text(lbl, fontSize = 12.sp, color = Color.White)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Stationary Bottom Chrome (Page Dots + Glass Dock)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.size(30.dp, 7.dp).background(Color(0xFF3CEAD8), RoundedCornerShape(99.dp)))
                                }
                                Row(
                                    modifier = Modifier
                                        .size(448.dp, 84.dp)
                                        .luminousGlassSurface(settings, cornerRadius = 28.dp)
                                        .padding(horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for ((di, icon) in listOf(iconEmerald, iconTeal, iconCoral, iconGold).withIndex()) {
                                        RgbaImage(48, 48, icon, "dock3d_$di", modifier = Modifier.size(50.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            host.doFrame(16_000_000L)
            val rgba = ByteArray(vw * vh * 4)
            session.renderFrame(1f / 120f, rgba)

            val artifactDir = optionalTestArtifactDir()
            if (artifactDir != null) {
                val img = java.awt.image.BufferedImage(vw, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                for (py in 0 until vh) {
                    for (px in 0 until vw) {
                        val i = (py * vw + px) * 4
                        val r = rgba[i].toInt() and 0xFF
                        val g = rgba[i + 1].toInt() and 0xFF
                        val b = rgba[i + 2].toInt() and 0xFF
                        val a = rgba[i + 3].toInt() and 0xFF
                        img.setRGB(px, py, (a shl 24) or (r shl 16) or (g shl 8) or b)
                    }
                }
                javax.imageio.ImageIO.write(img, "png", java.io.File(artifactDir, "verified_pixel11_cube3d_rotation.png"))
            }
            assertTrue(rgba.any { it.toInt() != 0 })
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanApplierRendersPixel11ScreensWithIsolatedOverlaysAndInBoundsControls() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            val settings = LauncherSettings()
            var homeLongPressCount = 0
            var modalDismissCount = 0
            var closeClickedCount = 0
            var settingsClickedCount = 0
            var showModal by mutableStateOf(false)
            var showSettings by mutableStateOf(false)

            // Synthetic 48x48 luminous teal/purple icon bitmap for visual inspection
            val sampleIcon = ByteArray(48 * 48 * 4)
            for (y in 0 until 48) {
                for (x in 0 until 48) {
                    val idx = (y * 48 + x) * 4
                    sampleIcon[idx] = (40 + x * 4).coerceAtMost(255).toByte()
                    sampleIcon[idx + 1] = (140 + y * 2).coerceAtMost(255).toByte()
                    sampleIcon[idx + 2] = 245.toByte()
                    sampleIcon[idx + 3] = 255.toByte()
                }
            }

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(settings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF0E1624))
                            .auroraLuminosity(0.75f),
                    ) {
                        if (!showSettings) {
                            Column(
                                modifier = Modifier
                                    .size(vw.dp, vh.dp)
                                    .padding(start = 10.dp, top = 36.dp, end = 10.dp, bottom = 22.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                // Top Search & Glance Pill with visible Settings button on right
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(58.dp)
                                        .luminousGlassSurface(settings)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("23:05  Thu, Dec 10", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text("92% | Tap to Search", fontSize = 11.sp, color = Color(0xFFB8C7DC))
                                    }
                                    GlassActionPill(label = "Set Home", selected = true, onClick = {})
                                    GlassActionPill(label = "Settings", onClick = { settingsClickedCount++ })
                                }

                                // Home Grid area with sample apps & empty long-press cell
                                Column(
                                    modifier = Modifier
                                        .size(448.dp, 760.dp)
                                        .longPressOnly(enabled = !showModal) { homeLongPressCount++ },
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    Row(
                                        modifier = Modifier.size(448.dp, 96.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        for (lbl in listOf("Phone", "Messages", "Camera", "Chrome", "Play")) {
                                            Column(
                                                modifier = Modifier.size(86.dp, 92.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                RgbaImage(48, 48, sampleIcon, lbl, modifier = Modifier.size(54.dp))
                                                Text(lbl, fontSize = 12.sp, color = Color.White)
                                            }
                                        }
                                    }
                                }

                                // Centered Page Dots
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.size(30.dp, 7.dp).background(Color(0xFF0A84FF), RoundedCornerShape(99.dp)))
                                }

                                // Paged Luminous Dock
                                Row(
                                    modifier = Modifier
                                        .size(448.dp, 84.dp)
                                        .luminousGlassSurface(settings, cornerRadius = 28.dp)
                                        .padding(horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (lbl in listOf("Dialer", "Chat", "Photos", "Music")) {
                                        RgbaImage(48, 48, sampleIcon, "dock_$lbl", modifier = Modifier.size(50.dp))
                                    }
                                }
                            }
                        }

                        if (showModal) {
                            Box(
                                modifier = Modifier
                                    .size(vw.dp, vh.dp)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .absorbOverlayTouches(onDismiss = { modalDismissCount++ })
                                    .padding(20.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .luminousGlassSurface(settings, alphaOverride = 0.92f)
                                        .absorbOverlayTouches()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(46.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("Home Options | Page 1 of 3", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                                        GlassActionPill(label = "Close", selected = true, onClick = { closeClickedCount++ })
                                    }
                                    Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassActionPill(label = "Widgets", modifier = Modifier.weight(1f), onClick = {})
                                        GlassActionPill(label = "Wallpaper", modifier = Modifier.weight(1f), onClick = {})
                                    }
                                    Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassActionPill(label = "Shaders & Glass", modifier = Modifier.weight(1f), onClick = {})
                                        GlassActionPill(label = "Transitions", modifier = Modifier.weight(1f), onClick = {})
                                    }
                                    GlassActionPill(label = "Iguanodon Launcher Settings", selected = true, modifier = Modifier.fillMaxWidth(), onClick = {})
                                }
                            }
                        }

                        if (showSettings) {
                            Box(
                                modifier = Modifier
                                    .size(vw.dp, vh.dp)
                                    .background(Color(0xFF0E131A).copy(alpha = 0.94f))
                                    .absorbOverlayTouches()
                                    .padding(start = 14.dp, top = 40.dp, end = 14.dp, bottom = 20.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .luminousGlassSurface(settings, alphaOverride = 0.80f, highlightAccent = true)
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("Iguanodon Launcher v1", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                                        GlassActionPill(label = "Close", selected = true, onClick = { closeClickedCount++ })
                                    }
                                    HorizontalOptionPills(
                                        items = SettingsTab.entries,
                                        selectedItem = SettingsTab.Visuals,
                                        labelOf = { it.title },
                                        onSelect = {},
                                    )
                                    SettingStepperRow(
                                        title = "Glass Surface Transparency",
                                        valueText = "34% Opacity (66% Translucent)",
                                        onDecrement = {},
                                        onIncrement = {},
                                    )
                                    SettingToggleRow(
                                        title = "120Hz High-Refresh LTPO Rendering",
                                        subtitle = "Zero-FPS static idle when untouched",
                                        checked = true,
                                        onToggle = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }

            fun savePng(name: String): ByteArray {
                host.doFrame(16_000_000L)
                val rgba = ByteArray(vw * vh * 4)
                session.renderFrame(1f / 120f, rgba)
                val outDir = optionalTestArtifactDir()
                if (outDir != null) {
                    val img = java.awt.image.BufferedImage(vw, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                    for (py in 0 until vh) {
                        for (px in 0 until vw) {
                            val i = (py * vw + px) * 4
                            val r = rgba[i].toInt() and 0xFF
                            val g = rgba[i + 1].toInt() and 0xFF
                            val b = rgba[i + 2].toInt() and 0xFF
                            val a = rgba[i + 3].toInt() and 0xFF
                            img.setRGB(px, py, (a shl 24) or (r shl 16) or (g shl 8) or b)
                        }
                    }
                    javax.imageio.ImageIO.write(img, "png", java.io.File(outDir, name))
                }
                return rgba
            }

            // 1. Render Home Screen and verify Settings button on right side of top bar is clickable!
            savePng("verified_pixel11_home.png")
            // Tap Settings button near top-right (x=412, y=65)
            session.onPointerDown(412f, 65f, false)
            assertEquals("Tap must NOT fire on ACTION_DOWN", 0, settingsClickedCount)
            session.onPointerUp(412f, 65f)
            assertEquals("Tap on visible Settings pill must fire on ACTION_UP", 1, settingsClickedCount)

            // 2. Open HomeOptions modal and verify scrim blocks background long-press & dismisses on tap!
            showModal = true
            savePng("verified_pixel11_home_modal.png")
            session.onPointerDown(200f, 300f, true) // Long-press on dark scrim over Home grid
            assertEquals("Overlay scrim MUST block long-press from leaking to Home grid", 0, homeLongPressCount)
            assertEquals("Long-press on scrim dismisses modal cleanly", 1, modalDismissCount)

            // 3. Open Full-Screen Settings Studio and render PNG
            showModal = false
            showSettings = true
            savePng("verified_pixel11_settings_studio.png")
            // Tap Close button at top-right of Settings Studio header (x=415, y=67)
            val prevClose = closeClickedCount
            session.onPointerDown(415f, 67f, false)
            session.onPointerUp(415f, 67f)
            assertEquals("Settings Studio Close button must be in-bounds and clickable", prevClose + 1, closeClickedCount)
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun freeformPlacementAndJsonBackupRoundtripsPolygonIconsEffectsAndGlobalShaders() {
        // 1. Verify Hexagon, Octagon, and Dodecagon are registered with exact regular polygon exponents
        assertEquals(6.0f, IconShapePreset.Hexagon.exponentP, 0.001f)
        assertEquals(8.0f, IconShapePreset.Octagon.exponentP, 0.001f)
        assertEquals(12.0f, IconShapePreset.Dodecagon.exponentP, 0.001f)

        // 2. Verify freeform vs grid-snapped bounds resolution for both 1x1 Icons and 3x2 Widgets
        val freeIcon = HomeItem.AppShortcutItem(
            id = "free_app",
            page = 0,
            row = 2,
            col = 1,
            packageName = "com.android.camera2",
            activityName = "CameraActivity",
            freeX = 0.37f,
            freeY = 0.61f,
        )
        val freeWidget = HomeItem.WidgetItem(
            id = "free_widget",
            page = 0,
            row = 0,
            col = 0,
            spanX = 3,
            spanY = 2,
            appWidgetId = 909,
            providerPackage = "com.google.android.deskclock",
            providerClass = "DigitalAppWidgetProvider",
            label = "Clock",
            freeX = 0.95f, // Near right edge -> must clamp inside (gridW - widgetW)
            freeY = 0.12f,
        )
        val bFreeIcon = resolveHomeItemLocalBounds(freeIcon, 450f, 750f, rows = 5, cols = 5, freeformEnabled = true)
        assertEquals(0.37f * 450f, bFreeIcon.xDp, 0.05f)
        assertEquals(0.61f * 750f, bFreeIcon.yDp, 0.05f)

        val bGridIcon = resolveHomeItemLocalBounds(freeIcon, 450f, 750f, rows = 5, cols = 5, freeformEnabled = false)
        assertEquals(1 * 90f, bGridIcon.xDp, 0.05f)
        assertEquals(2 * 150f, bGridIcon.yDp, 0.05f)

        val bFreeWidget = resolveHomeItemLocalBounds(freeWidget, 450f, 750f, rows = 5, cols = 5, freeformEnabled = true)
        assertEquals(270f, bFreeWidget.widthDp, 0.05f)
        assertEquals(300f, bFreeWidget.heightDp, 0.05f)
        assertEquals("Widget freeX must clamp cleanly so right edge never overflows desktop", 180f, bFreeWidget.xDp, 0.05f)
        assertEquals(0.12f * 750f, bFreeWidget.yDp, 0.05f)

        // 2B. Verify freeform corner-drag widget resizing keeps the opposite corner anchored & clamps to the desktop
        val startB = dev.hadrosaur.iguanodonlauncher.model.HomeItemBounds(90f, 150f, 180f, 150f)
        val br = dev.hadrosaur.iguanodonlauncher.model.computeFreeformCornerResizedBounds(
            startB, dev.hadrosaur.iguanodonlauncher.model.WidgetResizeCorner.BottomRight, 57f, 33f, 450f, 750f,
        )
        assertEquals(90f, br.xDp, 0.01f)
        assertEquals(150f, br.yDp, 0.01f)
        assertEquals(237f, br.widthDp, 0.01f)
        assertEquals(183f, br.heightDp, 0.01f)
        val tl = dev.hadrosaur.iguanodonlauncher.model.computeFreeformCornerResizedBounds(
            startB, dev.hadrosaur.iguanodonlauncher.model.WidgetResizeCorner.TopLeft, -500f, 40f, 450f, 750f,
        )
        assertEquals("TopLeft drag must clamp at desktop left edge", 0f, tl.xDp, 0.01f)
        assertEquals("Right edge must stay anchored", 270f, tl.xDp + tl.widthDp, 0.01f)
        assertEquals(190f, tl.yDp, 0.01f)
        assertEquals("Bottom edge must stay anchored", 300f, tl.yDp + tl.heightDp, 0.01f)
        val tiny = dev.hadrosaur.iguanodonlauncher.model.computeFreeformCornerResizedBounds(
            startB, dev.hadrosaur.iguanodonlauncher.model.WidgetResizeCorner.TopRight, -400f, 400f, 450f, 750f,
        )
        assertTrue("Corner resize must respect minimum widget size", tiny.widthDp >= 64f && tiny.heightDp >= 60f)

        // Custom freeform size (freeW/freeH) is honored even when Grid Snap placement is active
        val customSized = freeWidget.copy(freeX = 0.1f, freeY = 0.2f, freeW = 0.5f, freeH = 0.3f)
        val bCustom = resolveHomeItemLocalBounds(customSized, 450f, 750f, rows = 5, cols = 5, freeformEnabled = false)
        assertEquals(225f, bCustom.widthDp, 0.05f)
        assertEquals(225f, bCustom.heightDp, 0.05f)
        assertEquals(45f, bCustom.xDp, 0.05f)
        assertEquals(150f, bCustom.yDp, 0.05f)
        val restoredCustom = LauncherJsonCodec.decodeBackup(
            LauncherJsonCodec.encodeBackup(LauncherBackupPayload(homeItems = listOf(customSized))),
        )!!.homeItems.single() as HomeItem.WidgetItem
        assertEquals(0.5f, restoredCustom.freeW!!, 0.0001f)
        assertEquals(0.3f, restoredCustom.freeH!!, 0.0001f)

        // 3. Verify PowerPolicyEvaluator ambient pacing for Global Shaders & Icon Smoke + strict 0 FPS screen-off
        val rainSettings = LauncherSettings(
            backdropMode = BackdropMode.SystemWallpaperGlass,
            globalShader = GlobalShaderMode.Raindrops,
            iconShape = IconShapePreset.Dodecagon,
            iconEffect = IconEffectPreset.RisingSmoke,
            freeformPlacement = true,
        )
        val activeRainPower = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = rainSettings,
        )
        assertEquals(60, activeRainPower.ambientFps)
        assertEquals(120, activeRainPower.interactiveFps)

        val smokeOnlyPower = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = rainSettings.copy(globalShader = GlobalShaderMode.None),
        )
        assertEquals(60, smokeOnlyPower.ambientFps)

        val screenOffRainPower = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = false,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = rainSettings,
        )
        assertTrue(screenOffRainPower.suspendVulkanEngine)
        assertEquals(0, screenOffRainPower.ambientFps)

        // 4. Verify JSON Backup & Restore roundtrip preserves freeform coordinates, polygon shape, icon effect & global shader
        val payload = LauncherBackupPayload(
            settings = rainSettings.copy(globalShaderIntensity = 0.82f),
            homeItems = listOf(freeIcon, freeWidget),
        )
        val restored = LauncherJsonCodec.decodeBackup(LauncherJsonCodec.encodeBackup(payload))
        assertNotNull(restored)
        assertEquals(IconShapePreset.Dodecagon, restored.settings.iconShape)
        assertEquals(IconEffectPreset.RisingSmoke, restored.settings.iconEffect)
        assertEquals(GlobalShaderMode.Raindrops, restored.settings.globalShader)
        assertEquals(0.82f, restored.settings.globalShaderIntensity, 0.001f)
        assertTrue(restored.settings.freeformPlacement)
        assertEquals(0.37f, restored.homeItems[0].freeX ?: -1f, 0.001f)
        assertEquals(0.61f, restored.homeItems[0].freeY ?: -1f, 0.001f)
    }

    @Test
    fun vulkanRendersPolygonIconShapesSmokeIconEffectsFreeformItemsAndGlobalShaders() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            fun buildIcon(rBase: Int, gBase: Int, bBase: Int): ByteArray {
                val out = ByteArray(64 * 64 * 4)
                for (y in 0 until 64) {
                    for (x in 0 until 64) {
                        val i = (y * 64 + x) * 4
                        out[i] = (rBase + x * 2).coerceIn(0, 255).toByte()
                        out[i + 1] = (gBase + y * 2).coerceIn(0, 255).toByte()
                        out[i + 2] = (bBase + (63 - x)).coerceIn(0, 255).toByte()
                        out[i + 3] = 255.toByte()
                    }
                }
                return out
            }
            val iconCyan = buildIcon(22, 148, 240)
            val iconAmber = buildIcon(235, 130, 32)
            val iconCrimson = buildIcon(225, 48, 92)
            val iconEmerald = buildIcon(28, 185, 128)
            val iconViolet = buildIcon(132, 72, 242)

            var activeGlobalMode by mutableStateOf(GlobalShaderMode.Raindrops)
            var activeSmokeCode by mutableStateOf(0)
            var activeDensity by mutableStateOf(0.50f)
            var activeIrreg by mutableStateOf(0.60f)
            var activeScale by mutableStateOf(1.00f)
            var iconTapCount = 0

            val settings = LauncherSettings(
                iconShape = IconShapePreset.Hexagon,
                iconEffect = IconEffectPreset.RisingSmoke,
                globalShader = GlobalShaderMode.Raindrops,
                freeformPlacement = true,
            )

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(settings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF0B1322)),
                    ) {
                        // Top Glass Header
                        Box(
                            modifier = Modifier
                                .size(448.dp, 58.dp)
                                .graphicsTransform(offsetXDp = 10f, offsetYDp = 38f)
                                .luminousGlassSurface(settings)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text("03:05  Freeform + Polygons + Shaders", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        // Freeform Floating Widget Card
                        Column(
                            modifier = Modifier
                                .size(256.dp, 132.dp)
                                .graphicsTransform(offsetXDp = 26f, offsetYDp = 128f)
                                .luminousGlassSurface(settings, alphaOverride = 0.44f, cornerRadius = 24.dp, highlightAccent = true)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Milan Weather Widget", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64D2FF))
                            Text("9 C | Mist & Evening Rain", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Freely placed at (26dp, 128dp)", fontSize = 11.sp, color = Color(0xFFC7D2E2))
                        }

                        // Row showcasing Hexagon (6), Octagon (8), and Dodecagon (12) side-by-side at freeform offsets!
                        val polySpecs = listOf(
                            Triple("Hexagon", IconShapePreset.Hexagon, iconCyan) to (34f to 330f),
                            Triple("Octagon", IconShapePreset.Octagon, iconAmber) to (186f to 302f),
                            Triple("Dodecagon", IconShapePreset.Dodecagon, iconCrimson) to (332f to 344f),
                            Triple("Camera", IconShapePreset.Hexagon, iconEmerald) to (88f to 510f),
                            Triple("Music", IconShapePreset.Octagon, iconViolet) to (268f to 488f),
                        )
                        for ((spec, pos) in polySpecs) {
                            val (lbl, shapePreset, bytes) = spec
                            val (fx, fy) = pos
                            Column(
                                modifier = Modifier
                                    .size(96.dp, 108.dp)
                                    .graphicsTransform(offsetXDp = fx, offsetYDp = fy)
                                    .let { m ->
                                        if (lbl == "Hexagon") m.copyWith(onClick = { iconTapCount++ }) else m
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                RgbaImage(
                                    width = 64,
                                    height = 64,
                                    rgbaBytes = bytes,
                                    contentKey = "poly_$lbl",
                                    cornerRadius = (68f * shapePreset.radiusRatio).dp,
                                    shapeExponentP = shapePreset.exponentP,
                                    sheenIntensity = 0.24f,
                                    borderEffectCode = activeSmokeCode,
                                    modifier = Modifier.size(68.dp),
                                )
                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }

                        // Stationary Luminous Glass Dock
                        Row(
                            modifier = Modifier
                                .size(448.dp, 84.dp)
                                .graphicsTransform(offsetXDp = 10f, offsetYDp = 930f)
                                .luminousGlassSurface(settings, cornerRadius = 28.dp)
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RgbaImage(64, 64, iconCyan, "d_hex", (52f * 0.055f).dp, 6.0f, 0.2f, activeSmokeCode, Modifier.size(52.dp))
                            RgbaImage(64, 64, iconAmber, "d_oct", (52f * 0.048f).dp, 8.0f, 0.2f, activeSmokeCode, Modifier.size(52.dp))
                            RgbaImage(64, 64, iconCrimson, "d_dod", (52f * 0.040f).dp, 12.0f, 0.2f, activeSmokeCode, Modifier.size(52.dp))
                            RgbaImage(64, 64, iconEmerald, "d_em", (52f * 0.048f).dp, 8.0f, 0.2f, activeSmokeCode, Modifier.size(52.dp))
                        }

                        // Full-Screen Global Atmospheric Shader Overlay (event_mask == 0 -> non-blocking!)
                        when (activeGlobalMode) {
                            GlobalShaderMode.None -> {}
                            GlobalShaderMode.Raindrops -> Box(Modifier.size(vw.dp, vh.dp).globalRaindropsShader(0.82f, activeDensity, activeIrreg, activeScale))
                            GlobalShaderMode.Fog -> Box(Modifier.size(vw.dp, vh.dp).globalFogShader(0.75f, activeDensity, activeIrreg, activeScale))
                            GlobalShaderMode.RisingSmoke -> Box(Modifier.size(vw.dp, vh.dp).globalRisingSmokeShader(0.78f, activeDensity, activeIrreg, activeScale))
                            GlobalShaderMode.Candlelight -> Box(Modifier.size(vw.dp, vh.dp).globalCandlelightShader(0.84f, activeDensity, activeIrreg, activeScale))
                            GlobalShaderMode.Monarchs -> Box(Modifier.size(vw.dp, vh.dp).globalMonarchButterfliesShader(0.90f, activeDensity, activeIrreg, activeScale))
                        }
                    }
                }
            }

            fun renderToRgba(dtSec: Float, saveArtifactName: String? = null): ByteArray {
                host.doFrame(16_000_000L)
                val rgba = ByteArray(vw * vh * 4)
                session.renderFrame(dtSec, rgba)
                val outDir = if (saveArtifactName != null) optionalTestArtifactDir() else null
                if (saveArtifactName != null && outDir != null) {
                    val img = java.awt.image.BufferedImage(vw, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                    for (py in 0 until vh) {
                        for (px in 0 until vw) {
                            val i = (py * vw + px) * 4
                            val r = rgba[i].toInt() and 0xFF
                            val g = rgba[i + 1].toInt() and 0xFF
                            val b = rgba[i + 2].toInt() and 0xFF
                            val a = rgba[i + 3].toInt() and 0xFF
                            img.setRGB(px, py, (a shl 24) or (r shl 16) or (g shl 8) or b)
                        }
                    }
                    javax.imageio.ImageIO.write(img, "png", java.io.File(outDir, saveArtifactName))
                }
                return rgba
            }

            // 1. Verify Icon Rising Smoke Plume emits exterior pixels above the icons (global shader off)
            activeGlobalMode = GlobalShaderMode.None
            activeSmokeCode = 0
            val cleanIconsRgba = renderToRgba(0.5f)
            activeSmokeCode = IconEffectPreset.RisingSmoke.borderEffectCode
            val smokingIconsRgba = renderToRgba(0f) // dt=0f so only activeSmokeCode changed!
            var exteriorSmokeDiffPixels = 0
            for (i in cleanIconsRgba.indices step 4) {
                if (cleanIconsRgba[i] != smokingIconsRgba[i] ||
                    cleanIconsRgba[i + 1] != smokingIconsRgba[i + 1] ||
                    cleanIconsRgba[i + 2] != smokingIconsRgba[i + 2]
                ) {
                    exteriorSmokeDiffPixels++
                }
            }
            assertTrue(
                "IconEffectPreset.RisingSmoke must render visible exterior smoke plumes & rims (diff=$exteriorSmokeDiffPixels)",
                exteriorSmokeDiffPixels > 800,
            )

            // 2. Verify Global Raindrops Shader across Size Scale, Density & Irregularity (0% Perfectly Round .. 100% Max Irregular)
            activeGlobalMode = GlobalShaderMode.Raindrops
            activeScale = 1.00f
            activeDensity = 0.25f
            activeIrreg = 0.0f
            val rainRoundSparseRgba = renderToRgba(1.35f, "verified_raindrops_round_low_density.png")

            activeDensity = 0.50f
            activeIrreg = 0.60f
            val rainRgba = renderToRgba(0f, "verified_polygons_smoke_raindrops.png")

            activeScale = 0.55f
            val rainSmallDropsRgba = renderToRgba(0f)
            activeScale = 1.65f
            val rainGiantDropsRgba = renderToRgba(0f)
            activeScale = 1.00f

            activeDensity = 1.0f
            activeIrreg = 1.0f
            val rainDenseMaxIrregRgba = renderToRgba(0f)

            // 3. Verify touches pass STRAIGHT THROUGH the full-screen Global Raindrops overlay onto the Hexagon icon!
            session.onPointerDown(82f, 384f, false)
            session.onPointerUp(82f, 384f)
            assertEquals("Full-screen Global Shader overlay must never block icon taps", 1, iconTapCount)

            // 4. Verify Global Fog, Global Rising Smoke, and Global Candlelight each produce distinct visual frames & respond to Density/Irregularity
            activeDensity = 0.20f
            activeIrreg = 0.0f
            activeGlobalMode = GlobalShaderMode.Fog
            val fogSparseSmoothRgba = renderToRgba(0.4f)
            activeDensity = 0.90f
            activeIrreg = 1.0f
            val fogRgba = renderToRgba(0f)

            activeDensity = 0.20f
            activeIrreg = 0.0f
            activeGlobalMode = GlobalShaderMode.RisingSmoke
            val smokeSparseLaminarRgba = renderToRgba(0.4f)
            activeDensity = 0.90f
            activeIrreg = 1.0f
            val smokeGlobalRgba = renderToRgba(0f)

            activeDensity = 0.20f
            activeIrreg = 0.0f
            activeGlobalMode = GlobalShaderMode.Candlelight
            val candleSingleSteadyRgba = renderToRgba(0.45f)
            activeDensity = 0.85f
            activeIrreg = 0.85f
            val candleRgba = renderToRgba(0f, "verified_freeform_candlelight.png")

            // Global Monarch Butterflies: density, size & variation sliders, icon perching, pass-through taps
            activeScale = 1.00f
            activeDensity = 0.10f
            activeIrreg = 0.0f
            activeGlobalMode = GlobalShaderMode.Monarchs
            val monarchSparseRgba = renderToRgba(0.5f)
            activeDensity = 1.0f
            activeIrreg = 0.8f
            val monarchDenseRgba = renderToRgba(0f, "verified_monarch_butterflies.png")
            activeScale = 1.60f
            val monarchGiantRgba = renderToRgba(0f, "verified_monarch_butterflies_giant.png")
            activeScale = 1.00f
            activeIrreg = 0.0f
            val monarchUniformRgba = renderToRgba(0f)
            renderToRgba(7.5f, "verified_monarch_butterflies_later.png")
            session.onPointerDown(82f, 384f, false)
            session.onPointerUp(82f, 384f)
            assertEquals("Full-screen Monarch overlay must never block icon taps", 2, iconTapCount)

            fun countDiff(a: ByteArray, b: ByteArray): Int {
                var d = 0
                for (i in a.indices step 4) {
                    if (a[i] != b[i] || a[i + 1] != b[i + 1] || a[i + 2] != b[i + 2]) d++
                }
                return d
            }
            fun countDropletPixels(base: ByteArray, withRain: ByteArray): Int {
                var d = 0
                for (i in base.indices step 4) {
                    val dr = kotlin.math.abs((base[i].toInt() and 0xFF) - (withRain[i].toInt() and 0xFF))
                    val dg = kotlin.math.abs((base[i + 1].toInt() and 0xFF) - (withRain[i + 1].toInt() and 0xFF))
                    val db = kotlin.math.abs((base[i + 2].toInt() and 0xFF) - (withRain[i + 2].toInt() and 0xFF))
                    // Threshold > 32 isolates true 3D water-drop specular/caustic/refraction pixels from subtle 2% background mist
                    if (dr + dg + db > 32) d++
                }
                return d
            }
            val sparseRainDropletPx = countDropletPixels(smokingIconsRgba, rainRoundSparseRgba)
            val denseRainDropletPx = countDropletPixels(smokingIconsRgba, rainDenseMaxIrregRgba)
            assertTrue("Raindrops global shader must alter desktop pixels", countDiff(smokingIconsRgba, rainRgba) > 1500)
            assertTrue(
                "100% dense raindrops must render significantly more 3D droplet pixels than 25% sparse raindrops ($denseRainDropletPx vs $sparseRainDropletPx)",
                denseRainDropletPx > (sparseRainDropletPx * 1.8).toInt(),
            )
            assertTrue(
                "Raindrop Size slider (55% small vs 165% giant) must strongly scale rendered 3D raindrops",
                countDiff(rainSmallDropsRgba, rainGiantDropsRgba) > 12_000,
            )
            assertTrue("Raindrops 0% round vs 60% irregular must alter drop silhouettes", countDiff(rainRoundSparseRgba, rainRgba) > 10_000)
            assertTrue("Fog density/turbulence controls must alter GPU output", countDiff(fogSparseSmoothRgba, fogRgba) > 10_000)
            assertTrue("RisingSmoke density/curl controls must alter GPU output", countDiff(smokeSparseLaminarRgba, smokeGlobalRgba) > 10_000)
            assertTrue("Candlelight density/flicker controls must alter GPU output", countDiff(candleSingleSteadyRgba, candleRgba) > 5_000)
            assertTrue("Fog global shader must alter desktop pixels", countDiff(smokingIconsRgba, fogRgba) > 10_000)
            assertTrue("RisingSmoke global shader must alter desktop pixels", countDiff(fogRgba, smokeGlobalRgba) > 10_000)
            assertTrue("Candlelight global shader must alter desktop pixels", countDiff(smokeGlobalRgba, candleRgba) > 10_000)
            assertTrue("Monarch global shader must alter desktop pixels", countDiff(smokingIconsRgba, monarchDenseRgba) > 2_000)
            assertTrue(
                "Monarch density slider must add butterflies (${countDiff(monarchSparseRgba, monarchDenseRgba)})",
                countDiff(monarchSparseRgba, monarchDenseRgba) > 2_000,
            )
            assertTrue("Monarch size slider must scale butterflies", countDiff(monarchDenseRgba, monarchGiantRgba) > 2_000)
            assertTrue("Monarch variation slider must alter wings & bodies", countDiff(monarchDenseRgba, monarchUniformRgba) > 300)

            // 5. Verify printable ASCII (32..126) labels & JSON serialization roundtrip for Raindrop Size, Density & Irregularity
            assertEquals("Raindrop Size", GlobalShaderMode.Raindrops.scaleLabel)
            for (m in GlobalShaderMode.entries) {
                for (s in listOf(
                    m.displayName,
                    m.subtitle,
                    m.scaleLabel,
                    m.densityLabel,
                    m.irregularityLabel,
                    m.formatScaleValue(50),
                    m.formatScaleValue(100),
                    m.formatScaleValue(170),
                    m.formatDensityValue(10),
                    m.formatDensityValue(50),
                    m.formatDensityValue(100),
                    m.formatIrregularityValue(0),
                    m.formatIrregularityValue(50),
                    m.formatIrregularityValue(100),
                )) {
                    assertTrue("Non-ASCII char in '$s'", s.all { it.code in 32..126 })
                }
            }
            val json = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
            val customAtmo = LauncherSettings(
                globalShader = GlobalShaderMode.Raindrops,
                globalShaderScale = 1.45f,
                globalShaderDensity = 0.30f,
                globalShaderIrregularity = 0.0f,
            )
            val decodedAtmo = json.decodeFromString(LauncherSettings.serializer(), json.encodeToString(LauncherSettings.serializer(), customAtmo))
            assertEquals(1.45f, decodedAtmo.globalShaderScale, 1e-4f)
            assertEquals(0.30f, decodedAtmo.globalShaderDensity, 1e-4f)
            assertEquals(0.0f, decodedAtmo.globalShaderIrregularity, 1e-4f)

            // 6. Verify 120Hz `SettingSliderRow` touch-drag & tap-to-seek updates `Raindrop Size` and tracks `hasActiveSliderDrag`
            var sliderSize by mutableStateOf(1.00f)
            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(settings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(modifier = Modifier.size(vw.dp, vh.dp).padding(16.dp)) {
                        dev.hadrosaur.iguanodonlauncher.ui.SettingSliderRow(
                            title = GlobalShaderMode.Raindrops.scaleLabel,
                            valueText = GlobalShaderMode.Raindrops.formatScaleValue((sliderSize * 100).toInt()),
                            value = sliderSize,
                            minValue = 0.50f,
                            maxValue = 1.70f,
                            step = 0.05f,
                            onValueChange = { sliderSize = it },
                        )
                    }
                }
            }
            renderToRgba(0.016f)
            // Touch down near left side of slider track (y ~ 68dp inside 84dp card + 16dp outer padding)
            session.onPointerMove(120f, 68f)
            session.onPointerDown(120f, 68f, false)
            assertTrue("Touching SettingSliderRow track must activate hasActiveSliderDrag", session.hasActiveSliderDrag)
            val lowDragged = sliderSize
            // Drag across to right side of slider track
            session.onPointerMove(340f, 68f)
            val highDragged = sliderSize
            session.onPointerUp(340f, 68f)
            assertFalse("Releasing touch must clear hasActiveSliderDrag", session.hasActiveSliderDrag)
            assertTrue(
                "Dragging Raindrop Size slider right must increase scale ($lowDragged -> $highDragged)",
                highDragged > lowDragged + 0.35f,
            )
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanRendersAdjustableGlowTallSmokeFireAndTranslucentWallpaperJellyfishWithColorSelector() {
        // 1. Verify default glowIntensity is refined (0.45f) & JSON Backup/Restore + PowerPolicyEvaluator support wallpaper jellyfish
        val defaultSt = LauncherSettings()
        assertEquals(0.45f, defaultSt.glowIntensity, 0.001f)
        assertFalse(defaultSt.wallpaperJellyfishEnabled)
        assertEquals(JellyfishColorPreset.CyanBiolume, defaultSt.jellyfishColorPreset)

        val jellySt = defaultSt.copy(
            backdropMode = BackdropMode.SystemWallpaperGlass,
            wallpaperJellyfishEnabled = true,
            wallpaperJellyfishIntensity = 0.84f,
            jellyfishColorPreset = JellyfishColorPreset.ElectricMagenta,
            glowIntensity = 0.55f,
            iconEffect = IconEffectPreset.RisingSmoke,
        )
        val decoded = LauncherJsonCodec.decodeBackup(LauncherJsonCodec.encodeBackup(LauncherBackupPayload(settings = jellySt)))
        assertNotNull(decoded)
        assertEquals(7, decoded!!.schemaVersion)
        assertTrue(decoded.settings.wallpaperJellyfishEnabled)
        assertEquals(0.84f, decoded.settings.wallpaperJellyfishIntensity, 0.001f)
        assertEquals(JellyfishColorPreset.ElectricMagenta, decoded.settings.jellyfishColorPreset)
        assertEquals(0.55f, decoded.settings.glowIntensity, 0.001f)

        val jellyPowerOn = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = true,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = jellySt.copy(iconEffect = IconEffectPreset.None, borderGlowMode = BorderGlowMode.None),
        )
        assertEquals(60, jellyPowerOn.ambientFps)
        val jellyPowerOff = PowerPolicyEvaluator.evaluate(
            isScreenInteractive = false,
            isActivityStarted = true,
            isSystemBatterySaver = false,
            settings = jellySt,
        )
        assertTrue(jellyPowerOff.suspendVulkanEngine)
        assertEquals(0, jellyPowerOff.ambientFps)

        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        session.setTransparentBackdrop(true)
        val host = IguanodonCompositionHost(session)
        try {
            fun buildIcon(rBase: Int, gBase: Int, bBase: Int): ByteArray {
                val out = ByteArray(64 * 64 * 4)
                for (y in 0 until 64) {
                    for (x in 0 until 64) {
                        val i = (y * 64 + x) * 4
                        out[i] = (rBase + x * 2).coerceIn(0, 255).toByte()
                        out[i + 1] = (gBase + y * 2).coerceIn(0, 255).toByte()
                        out[i + 2] = (bBase + (63 - x)).coerceIn(0, 255).toByte()
                        out[i + 3] = 255.toByte()
                    }
                }
                return out
            }
            val iconTeal = buildIcon(20, 145, 225)
            val iconAmber = buildIcon(225, 118, 28)
            val iconViolet = buildIcon(124, 62, 235)
            val iconEmerald = buildIcon(24, 178, 118)

            var activeJellyEnabled by mutableStateOf(false)
            var activePreset by mutableStateOf(JellyfishColorPreset.CyanBiolume)
            var activeGlow by mutableStateOf(0.22f)
            var smokeFireEnabled by mutableStateOf(true)

            host.setContent {
                val liveSettings = LauncherSettings(
                    backdropMode = BackdropMode.SystemWallpaperGlass,
                    wallpaperJellyfishEnabled = activeJellyEnabled,
                    wallpaperJellyfishIntensity = 0.88f,
                    jellyfishColorPreset = activePreset,
                    glowIntensity = activeGlow,
                    borderGlowMode = BorderGlowMode.GentleSmoke,
                )
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(liveSettings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(modifier = Modifier.size(vw.dp, vh.dp)) {
                        // Layer 1B: Translucent Bioluminescent Jellyfish UNDERNEATH all Home icons & dock
                        if (activeJellyEnabled) {
                            Box(
                                modifier = Modifier
                                    .size((vw * 2.20f).dp, vh.dp)
                                    .graphicsTransform(offsetXDp = -0.05f * (vw * 1.20f))
                                    .translucentJellyfishOverlay(
                                        primaryColor = Color(activePreset.primaryArgb),
                                        secondaryColor = Color(activePreset.secondaryArgb),
                                        intensity = 0.88f,
                                        rainbowCycle = activePreset.rainbowCycle,
                                    ),
                            )
                        }

                        // Top Glass Header
                        Box(
                            modifier = Modifier
                                .size(448.dp, 56.dp)
                                .graphicsTransform(offsetXDp = 10f, offsetYDp = 38f)
                                .luminousGlassSurface(liveSettings)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text("13:50  Jellyfish Wallpaper + Tall Plumes", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        // Row of icons at y = 440..508 leaving y = 355..438 clear above them to measure tall upward smoke & fire!
                        val iconRow = listOf(
                            Triple("Smoke 1", IconEffectPreset.RisingSmoke.borderEffectCode, iconTeal) to 38f,
                            Triple("Fire 1", IconEffectPreset.VolcanicFire.borderEffectCode, iconAmber) to 146f,
                            Triple("Smoke 2", IconEffectPreset.RisingSmoke.borderEffectCode, iconViolet) to 254f,
                            Triple("Fire 2", IconEffectPreset.VolcanicFire.borderEffectCode, iconEmerald) to 362f,
                        )
                        for ((spec, xDp) in iconRow) {
                            val (lbl, fxCode, bytes) = spec
                            Column(
                                modifier = Modifier
                                    .size(84.dp, 96.dp)
                                    .graphicsTransform(offsetXDp = xDp, offsetYDp = 436f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                RgbaImage(
                                    width = 64,
                                    height = 64,
                                    rgbaBytes = bytes,
                                    contentKey = "tall_$lbl",
                                    cornerRadius = 18.dp,
                                    shapeExponentP = 3.8f,
                                    sheenIntensity = 0.20f,
                                    borderEffectCode = if (smokeFireEnabled) fxCode else 0,
                                    glowIntensity = activeGlow,
                                    modifier = Modifier.size(64.dp),
                                )
                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }

                        // Bottom Glass Dock
                        Row(
                            modifier = Modifier
                                .size(448.dp, 82.dp)
                                .graphicsTransform(offsetXDp = 10f, offsetYDp = 932f)
                                .luminousGlassSurface(liveSettings.copy(borderGlowMode = BorderGlowMode.VolcanicFire), cornerRadius = 28.dp)
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RgbaImage(64, 64, iconTeal, "jd_1", 15.dp, 3.8f, 0.2f, IconEffectPreset.RisingSmoke.borderEffectCode, Modifier.size(50.dp), glowIntensity = activeGlow)
                            RgbaImage(64, 64, iconAmber, "jd_2", 15.dp, 3.8f, 0.2f, IconEffectPreset.VolcanicFire.borderEffectCode, Modifier.size(50.dp), glowIntensity = activeGlow)
                            GlassActionPill(label = "Colour: ${activePreset.displayName}", selected = true, onClick = {})
                        }
                    }
                }
            }

            fun renderRgba(dt: Float): ByteArray {
                host.doFrame(16_000_000L)
                val buf = ByteArray(vw * vh * 4)
                session.renderFrame(dt, buf)
                return buf
            }

            // A. Measure adjustable glow intensity AND tall upward plume reach (42..72px ABOVE icon top edge y ~ 444!)
            activeJellyEnabled = false
            smokeFireEnabled = false
            val noPlumeRgba = renderRgba(1.15f)

            smokeFireEnabled = true
            activeGlow = 0.22f
            val lowGlowRgba = renderRgba(0f)

            activeGlow = 0.90f
            val highGlowRgba = renderRgba(0f)

            var lowUpperAlphaSum = 0L
            var highUpperAlphaSum = 0L
            var tallPlumePixelsAbove42Px = 0
            // Icon top is near y = 444; y = 374..402 is 42..70px ABOVE the icons!
            for (py in 374..402) {
                for (px in 30 until (vw - 30)) {
                    val idx = (py * vw + px) * 4
                    val baseA = noPlumeRgba[idx + 3].toInt() and 0xFF
                    val lowA = (lowGlowRgba[idx + 3].toInt() and 0xFF) - baseA
                    val highA = (highGlowRgba[idx + 3].toInt() and 0xFF) - baseA
                    if (lowA > 0) lowUpperAlphaSum += lowA
                    if (highA > 0) {
                        highUpperAlphaSum += highA
                        if (highA >= 10) tallPlumePixelsAbove42Px++
                    }
                }
            }
            assertTrue(
                "Tall Smoke & Fire plumes must extend 42..70px above icon top edges (tallPixels=$tallPlumePixelsAbove42Px)",
                tallPlumePixelsAbove42Px > 140,
            )
            assertTrue(
                "Higher glowIntensity (0.90 vs 0.22) must measurably boost plume intensity ($highUpperAlphaSum vs $lowUpperAlphaSum)",
                highUpperAlphaSum > lowUpperAlphaSum * 2,
            )

            // B. Enable Translucent Wallpaper Jellyfish ("Underneath" icons) & verify alpha == 0 in empty corners + Colour Selector!
            activeGlow = 0.52f
            activeJellyEnabled = true
            activePreset = JellyfishColorPreset.CyanBiolume
            val cyanJellyRgba = renderRgba(0.35f)

            activePreset = JellyfishColorPreset.CrimsonCoral
            val crimsonJellyRgba = renderRgba(0f)

            // Top-left corner (px=4, py=4) is empty wallpaper space -> alpha MUST be 0 so Android system wallpaper shines through!
            val cornerAlpha = cyanJellyRgba[(4 * vw + 4) * 4 + 3].toInt() and 0xFF
            assertEquals("Empty wallpaper corner must remain alpha == 0 for system wallpaper show-through", 0, cornerAlpha)

            // Verify jellyfish pixels in upper-left water area (y = 140..340, x = 40..280) shift from Blue/Cyan to Red when switching preset!
            var cyanBlueAdvantage = 0L
            var crimsonRedAdvantage = 0L
            var jellyVisiblePixels = 0
            for (py in 140..340) {
                for (px in 40..280) {
                    val i = (py * vw + px) * 4
                    val ca = cyanJellyRgba[i + 3].toInt() and 0xFF
                    if (ca > 24) {
                        jellyVisiblePixels++
                        val cr = cyanJellyRgba[i].toInt() and 0xFF
                        val cb = cyanJellyRgba[i + 2].toInt() and 0xFF
                        val mr = crimsonJellyRgba[i].toInt() and 0xFF
                        val mb = crimsonJellyRgba[i + 2].toInt() and 0xFF
                        cyanBlueAdvantage += (cb - cr)
                        crimsonRedAdvantage += (mr - mb)
                    }
                }
            }
            assertTrue("Translucent jellyfish must render visible bioluminescent pixels (got $jellyVisiblePixels)", jellyVisiblePixels > 1200)
            assertTrue("CyanBiolume preset must be blue/cyan-dominant ($cyanBlueAdvantage)", cyanBlueAdvantage > 15_000L)
            assertTrue("CrimsonCoral preset must be red-dominant ($crimsonRedAdvantage)", crimsonRedAdvantage > 15_000L)

            // C. Verify icon pixels at icon center (e.g. Fire 1 icon at x=188, y=476) remain opaque ON TOP of the jellyfish layer!
            val iconCenterA = cyanJellyRgba[(476 * vw + 188) * 4 + 3].toInt() and 0xFF
            assertEquals("Desktop app icons must render on top of the underneath jellyfish layer", 255, iconCenterA)

            // D. Optionally save composited visual showcase PNG over a simulated scenic dusk wallpaper if IGUANODON_TEST_ARTIFACT_DIR is set
            activePreset = JellyfishColorPreset.CyanBiolume
            val showcaseRgba = renderRgba(0.25f)
            val artifactDir = optionalTestArtifactDir()
            if (artifactDir != null) {
                val img = java.awt.image.BufferedImage(vw, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                for (py in 0 until vh) {
                    val v = py.toFloat() / vh.toFloat()
                    for (px in 0 until vw) {
                        val u = px.toFloat() / vw.toFloat()
                        // Simulated existing user dusk mountain/ocean wallpaper underneath the translucent Vulkan surface
                        val wpR = (18f + 52f * v + 22f * u).toInt().coerceIn(0, 255)
                        val wpG = (24f + 38f * (1f - v) + 28f * v).toInt().coerceIn(0, 255)
                        val wpB = (54f + 68f * (1f - v * 0.6f)).toInt().coerceIn(0, 255)

                        val i = (py * vw + px) * 4
                        val fgR = showcaseRgba[i].toInt() and 0xFF
                        val fgG = showcaseRgba[i + 1].toInt() and 0xFF
                        val fgB = showcaseRgba[i + 2].toInt() and 0xFF
                        val fgA = (showcaseRgba[i + 3].toInt() and 0xFF) / 255f

                        // Vulkan swapchain outputs premultiplied RGBA (VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR):
                        // Android SurfaceFlinger composites `out = wp * (1 - fgA) + fgPremult`
                        val outR = (wpR * (1f - fgA) + fgR).toInt().coerceIn(0, 255)
                        val outG = (wpG * (1f - fgA) + fgG).toInt().coerceIn(0, 255)
                        val outB = (wpB * (1f - fgA) + fgB).toInt().coerceIn(0, 255)
                        img.setRGB(px, py, (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB)
                    }
                }
                javax.imageio.ImageIO.write(img, "png", java.io.File(artifactDir, "verified_jellyfish_wallpaper_and_tall_smoke_fire.png"))
            }
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun widgetSearchImeEditingNovaFilteringAppGroupingAndAppsFreeDockWorkEndToEnd() {
        // 1. Verify Nova Launcher / AOSP widget visibility filtering excludes hidden internal system providers!
        assertTrue(
            "Standard Home Screen widget must be visible",
            isVisibleHomeWidgetProvider(
                packageName = "com.google.android.deskclock",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 1, // WIDGET_CATEGORY_HOME_SCREEN
                widgetFeatures = 0,
                minWidthPx = 240,
                minHeightPx = 160,
            ),
        )
        assertFalse(
            "Internal system widget with WIDGET_FEATURE_HIDE_FROM_PICKER (0x2) MUST be excluded!",
            isVisibleHomeWidgetProvider(
                packageName = "com.google.android.as",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 1,
                widgetFeatures = 0x2, // WIDGET_FEATURE_HIDE_FROM_PICKER
                minWidthPx = 240,
                minHeightPx = 160,
            ),
        )
        assertFalse(
            "Keyguard-only (0x2) or Searchbox-only (0x4) widget MUST be excluded from Home widget picker!",
            isVisibleHomeWidgetProvider(
                packageName = "com.google.android.googlequicksearchbox",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 0x4, // WIDGET_CATEGORY_SEARCHBOX only
                widgetFeatures = 0,
                minWidthPx = 300,
                minHeightPx = 80,
            ),
        )
        assertTrue(
            "Unexported widget receivers (Google Clock / Orologio Analog & Digital) MUST stay visible like Nova & Pixel Launcher!",
            isVisibleHomeWidgetProvider(
                packageName = "com.google.android.deskclock",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 3, // HOME_SCREEN | KEYGUARD
                widgetFeatures = 0x1, // WIDGET_FEATURE_RECONFIGURABLE
                minWidthPx = 280,
                minHeightPx = 280,
                targetCellWidth = 2,
                targetCellHeight = 2,
                providerExported = false,
                hasConfigureActivity = true,
                configureActivityValid = true,
            ),
        )
        assertFalse(
            "Disabled receiver MUST be excluded!",
            isVisibleHomeWidgetProvider(
                packageName = "com.android.systemui",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 1,
                widgetFeatures = 0,
                minWidthPx = 200,
                minHeightPx = 200,
                providerEnabled = false,
            ),
        )
        assertFalse(
            "Widget with disabled required configure Activity MUST be excluded!",
            isVisibleHomeWidgetProvider(
                packageName = "com.google.android.apps.weather",
                selfPackageName = "dev.hadrosaur.iguanodonlauncher",
                widgetCategory = 1,
                widgetFeatures = 0, // configuration NOT optional
                minWidthPx = 200,
                minHeightPx = 200,
                hasConfigureActivity = true,
                configureActivityValid = false,
            ),
        )
        assertEquals("Clock - World", sanitizeWidgetLabelAscii("Clock \u2014 World"))

        // 2. Verify Nova-style App Grouping & Instant Multi-Field Search (App Name + Widget Label + Description)
        val sampleCatalog = listOf(
            WidgetProviderCatalogItem("com.google.android.deskclock", ".AnalogWidget", "Analog", 140, 140, 2, 2, appName = "Clock", description = "Classic analog timepiece"),
            WidgetProviderCatalogItem("com.google.android.deskclock", ".DigitalWidget", "Digital", 220, 140, 3, 2, appName = "Clock", description = "Digital time and date"),
            WidgetProviderCatalogItem("com.google.android.deskclock", ".WorldWidget", "World", 280, 160, 4, 2, appName = "Clock", description = "Multiple time zones"),
            WidgetProviderCatalogItem("com.google.android.calendar", ".MonthWidget", "Month", 280, 280, 4, 4, appName = "Calendar", description = "Monthly schedule"),
            WidgetProviderCatalogItem("com.google.android.calendar", ".AgendaWidget", "Schedule", 280, 160, 4, 2, appName = "Calendar", description = "Upcoming events"),
            WidgetProviderCatalogItem("com.google.android.googlequicksearchbox", ".SmartspaceWidget", "At a Glance", 320, 100, 4, 1, appName = "Google", description = "Upcoming reminders and weather"),
            WidgetProviderCatalogItem("com.google.android.apps.weather", ".ForecastWidget", "Forecast", 280, 160, 4, 2, appName = "Pixel Weather", description = "Hourly rain and temperature"),
        )
        val allGroups = filterAndGroupWidgetCatalog(sampleCatalog, "")
        assertEquals("7 raw widgets across 4 apps must group into 4 compact Nova-style App rows", 4, allGroups.size)
        assertEquals("Calendar", allGroups[0].appName)
        assertEquals("Clock", allGroups[1].appName)
        assertEquals(3, allGroups[1].widgets.size)
        assertEquals("Google", allGroups[2].appName)
        assertEquals("Pixel Weather", allGroups[3].appName)

        // Searching by App Name ("Clock") matches all 3 Clock widgets + At a Glance!
        val clockSearch = filterAndGroupWidgetCatalog(sampleCatalog, "clock")
        assertTrue(clockSearch.any { it.appName == "Clock" && it.widgets.size == 3 })

        // Searching "date" matches Calendar (Month/Schedule), Google (At a Glance), and Clock (Digital)!
        val dateSearch = filterAndGroupWidgetCatalog(sampleCatalog, "date")
        val datePackages = dateSearch.map { it.packageName }.toSet()
        assertTrue("Searching 'date' must find Calendar widgets", datePackages.contains("com.google.android.calendar"))
        assertTrue("Searching 'date' must find At a Glance widget", datePackages.contains("com.google.android.googlequicksearchbox"))
        assertTrue("Searching 'date' must find Clock widgets", datePackages.contains("com.google.android.deskclock"))

        // Searching multi-token ("clock world") narrows to the exact World Clock widget!
        val worldClockSearch = filterAndGroupWidgetCatalog(sampleCatalog, "clock world")
        assertEquals(1, worldClockSearch.size)
        assertEquals(1, worldClockSearch[0].widgets.size)
        assertEquals("World", worldClockSearch[0].widgets[0].label)

        // Verify JSON Backup & Restore preserves Wheel transition, 112dp space-filling icons & borderless dock
        val italianClockCatalog = listOf(
            WidgetProviderCatalogItem("com.google.android.deskclock", "com.android.alarmclock.AnalogAppWidgetProvider", "Analogico", 140, 140, 2, 2, appName = "Orologio"),
            WidgetProviderCatalogItem("com.google.android.deskclock", "com.android.alarmclock.DigitalAppWidgetProvider", "Digitale", 220, 140, 2, 2, appName = "Orologio"),
        )
        for (q in listOf("orologio", "Orologio", "clock", "ora")) {
            val res = filterAndGroupWidgetCatalog(italianClockCatalog, q)
            assertEquals("Searching '$q' must find the Orologio/Clock widgets", 1, res.size)
            assertEquals(2, res[0].widgets.size)
        }
        val wheelDockSettings = LauncherSettings(
            screenTransition = ScreenTransitionEffect.Wheel,
            iconSizeDp = 112f,
            dockShowBorder = false,
        )
        val decodedWheel = LauncherJsonCodec.decodeBackup(
            LauncherJsonCodec.encodeBackup(LauncherBackupPayload(settings = wheelDockSettings)),
        )
        assertNotNull(decodedWheel)
        assertEquals(ScreenTransitionEffect.Wheel, decodedWheel!!.settings.screenTransition)
        assertEquals(112f, decodedWheel.settings.iconSizeDp, 0.01f)
        assertFalse(decodedWheel.settings.dockShowBorder)

        // 3. Verify live Vulkan `TextField` tap -> IME soft-keyboard focus trigger -> Gboard composing/commit/backspace/clear!
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var imeFocusHistory = emptyList<Boolean>()
            session.onTextInputFocusChanged = { focused ->
                imeFocusHistory = imeFocusHistory + focused
            }
            var showWidgetPicker by mutableStateOf(true)
            var widgetQuery by mutableStateOf("")

            host.setContent {
                MaterialExpressiveTheme(darkTheme = true) {
                    if (showWidgetPicker) {
                        Box(modifier = Modifier.size(vw.dp, vh.dp).padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                iguanodon.compose.TextField(
                                    value = widgetQuery,
                                    placeholder = "Search 3 apps (6 widgets)...",
                                    onValueChange = { widgetQuery = it },
                                    modifier = Modifier.weight(1f),
                                )
                                GlassActionPill(
                                    label = "Clear",
                                    onClick = { widgetQuery = "" },
                                )
                            }
                        }
                    }
                }
            }
            val rgba = ByteArray(vw * vh * 4)
            host.doFrame(16_000_000L)
            session.renderFrame(0.016f, rgba)

            // Tap the Search TextField (x=120, y=42) -> must request Android soft keyboard (true)!
            session.onPointerMove(120f, 42f)
            session.onPointerDown(120f, 42f, false)
            session.onPointerUp(120f, 42f)
            assertEquals("Tapping Search TextField must request soft keyboard", listOf(true), imeFocusHistory)

            // Simulate Gboard predictive composing ("cl" -> "clo") followed by commitText("clock")
            assertTrue(session.applyImeTextEdit(deleteBeforeCount = 0, insertText = "cl"))
            assertEquals("cl", widgetQuery)
            host.doFrame(32_000_000L)
            assertTrue(session.applyImeTextEdit(deleteBeforeCount = 2, insertText = "clo"))
            assertEquals("clo", widgetQuery)
            host.doFrame(48_000_000L)
            assertTrue(session.applyImeTextEdit(deleteBeforeCount = 3, insertText = "clock"))
            assertEquals("clock", widgetQuery)
            host.doFrame(64_000_000L)

            // Simulate Gboard backspace (`deleteSurroundingText(2, 0)`) -> "clo"
            assertTrue(session.applyImeTextEdit(deleteBeforeCount = 2, insertText = ""))
            assertEquals("clo", widgetQuery)
            host.doFrame(80_000_000L)

            // Tap "Clear" button on the right (x=415, y=42) and immediately type 'w' via hardware/JNI keyChar:
            // clicking "Clear" MUST NOT steal keyboard focus away from the Search TextField!
            session.onPointerMove(415f, 42f)
            session.onPointerDown(415f, 42f, false)
            session.onPointerUp(415f, 42f)
            assertEquals("", widgetQuery)
            host.doFrame(96_000_000L)
            session.onKeyChar('w')
            assertEquals("w", widgetQuery)

            // Closing the WidgetPicker overlay must automatically dismiss the soft keyboard (false)!
            showWidgetPicker = false
            host.doFrame(112_000_000L)
            assertEquals(
                "Unmounting WidgetPicker TextField must dismiss soft keyboard",
                listOf(true, false),
                imeFocusHistory,
            )
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanRendersWheelTransitionSpaceFilling112DpIconsAndBorderlessFullWidthDock() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            session.setTransparentBackdrop(true)
            val settings = LauncherSettings(
                screenTransition = ScreenTransitionEffect.Wheel,
                iconSizeDp = 108f,
                dockShowBorder = false,
                dockSlots = 4,
                dockPages = 1,
                homeCols = 4,
                homeRows = 5,
            )
            fun buildIcon(rBase: Int, gBase: Int, bBase: Int): ByteArray {
                val out = ByteArray(48 * 48 * 4)
                for (y in 0 until 48) {
                    for (x in 0 until 48) {
                        val i = (y * 48 + x) * 4
                        out[i] = (rBase + x * 2).coerceIn(0, 255).toByte()
                        out[i + 1] = (gBase + y * 2).coerceIn(0, 255).toByte()
                        out[i + 2] = bBase.coerceIn(0, 255).toByte()
                        out[i + 3] = 255.toByte()
                    }
                }
                return out
            }
            val iconTeal = buildIcon(24, 155, 245)
            val iconCoral = buildIcon(238, 66, 92)
            val iconGold = buildIcon(242, 178, 40)
            val iconEmerald = buildIcon(34, 188, 128)

            var contPage by mutableStateOf(0.50f)
            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(settings.themeIdName),
                    darkTheme = true,
                ) {
                    val leftTx = computePageTransform(ScreenTransitionEffect.Wheel, -contPage, vw.toFloat(), 850f)
                    val rightTx = computePageTransform(ScreenTransitionEffect.Wheel, 1f - contPage, vw.toFloat(), 850f)
                    Column(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .padding(top = 34.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(modifier = Modifier.size(vw.dp, 850.dp)) {
                            if (rightTx.isVisible) {
                                Column(
                                    modifier = Modifier
                                        .size(vw.dp, 850.dp)
                                        .padding(horizontal = 2.dp)
                                        .graphicsTransform(
                                            alpha = rightTx.alpha,
                                            rotationZRad = rightTx.rotationZRad,
                                        ),
                                    verticalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for (r in 0 until 4) {
                                        Row(modifier = Modifier.fillMaxWidth().height(122.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                            for (c in 0 until 4) {
                                                RgbaImage(
                                                    48,
                                                    48,
                                                    if ((r + c) % 2 == 0) iconCoral else iconGold,
                                                    "wr_${r}_$c",
                                                    cornerRadius = 28.dp,
                                                    shapeExponentP = 3.8f,
                                                    modifier = Modifier.size(106.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (leftTx.isVisible) {
                                Column(
                                    modifier = Modifier
                                        .size(vw.dp, 850.dp)
                                        .padding(horizontal = 2.dp)
                                        .graphicsTransform(
                                            alpha = leftTx.alpha,
                                            rotationZRad = leftTx.rotationZRad,
                                        ),
                                    verticalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for (r in 0 until 4) {
                                        Row(modifier = Modifier.fillMaxWidth().height(122.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                            for (c in 0 until 4) {
                                                RgbaImage(
                                                    48,
                                                    48,
                                                    if ((r + c) % 2 == 0) iconTeal else iconEmerald,
                                                    "wl_${r}_$c",
                                                    cornerRadius = 28.dp,
                                                    shapeExponentP = 3.8f,
                                                    modifier = Modifier.size(106.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Borderless full-width 4-slot 108dp dock (`dockShowBorder = false`)
                        Row(
                            modifier = Modifier.size(vw.dp, 114.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for ((di, bmp) in listOf(iconEmerald, iconTeal, iconCoral, iconGold).withIndex()) {
                                RgbaImage(
                                    48,
                                    48,
                                    bmp,
                                    "wdock_$di",
                                    cornerRadius = 28.dp,
                                    shapeExponentP = 3.8f,
                                    modifier = Modifier.size(108.dp),
                                )
                            }
                        }
                    }
                }
            }

            host.doFrame(16_000_000L)
            val midWheelRgba = ByteArray(vw * vh * 4)
            session.renderFrame(1f / 120f, midWheelRgba)

            // Settled end state (`contPage = 1.0f`): ONLY Page 1 is visible (`leftTx.isVisible == false`)
            contPage = 1.0f
            host.doFrame(32_000_000L)
            val settledRgba = ByteArray(vw * vh * 4)
            session.renderFrame(1f / 120f, settledRgba)

            // 1. Mid-wheel pixels MUST differ substantially from settled single-screen pixels (proving GPU rot_z_rad is live!)
            var wheelChangedPixels = 0
            for (i in 0 until (vw * 850 * 4) step 4) {
                if (midWheelRgba[i] != settledRgba[i] || midWheelRgba[i + 1] != settledRgba[i + 1]) {
                    wheelChangedPixels++
                }
            }
            assertTrue(
                "Vulkan 2D Wheel Z-rotation must actively rotate desktop screen pixels ($wheelChangedPixels changed)",
                wheelChangedPixels > 25_000,
            )

            // 2. Borderless full-width dock (`dockShowBorder = false`): top gap between dock slot 1 and slot 2 (x = 234, y = 912)
            //    MUST remain transparent (`alpha == 0`) with no glass border/card box behind the edge-to-edge 108dp dock icons,
            //    while the 108dp dock icon center (x = 60, y = 965) is opaque (`alpha == 255`)!
            val dockGapAlpha = settledRgba[(912 * vw + 234) * 4 + 3].toInt() and 0xFF
            val dockIconCenterAlpha = settledRgba[(965 * vw + 60) * 4 + 3].toInt() and 0xFF
            assertTrue(
                "Borderless dock must have no glass card/border between 108dp icons (expected <= 4 shadow tail, got $dockGapAlpha)",
                dockGapAlpha <= 4,
            )
            assertEquals("108dp space-filling dock icon must render crisp & opaque edge-to-edge", 255, dockIconCenterAlpha)

            // Optionally save composited visual verification PNG if IGUANODON_TEST_ARTIFACT_DIR is set
            val artifactDir = optionalTestArtifactDir()
            if (artifactDir != null) {
                val img = java.awt.image.BufferedImage(vw, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                for (py in 0 until vh) {
                    val v = py.toFloat() / vh.toFloat()
                    for (px in 0 until vw) {
                        val u = px.toFloat() / vw.toFloat()
                        val wpR = (16f + 38f * v + 18f * u).toInt().coerceIn(0, 255)
                        val wpG = (24f + 44f * (1f - v)).toInt().coerceIn(0, 255)
                        val wpB = (52f + 72f * (1f - v * 0.5f)).toInt().coerceIn(0, 255)
                        val i = (py * vw + px) * 4
                        val fgR = midWheelRgba[i].toInt() and 0xFF
                        val fgG = midWheelRgba[i + 1].toInt() and 0xFF
                        val fgB = midWheelRgba[i + 2].toInt() and 0xFF
                        val fgA = (midWheelRgba[i + 3].toInt() and 0xFF) / 255f
                        val outR = (wpR * (1f - fgA) + fgR).toInt().coerceIn(0, 255)
                        val outG = (wpG * (1f - fgA) + fgG).toInt().coerceIn(0, 255)
                        val outB = (wpB * (1f - fgA) + fgB).toInt().coerceIn(0, 255)
                        img.setRGB(px, py, (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB)
                    }
                }
                javax.imageio.ImageIO.write(img, "png", java.io.File(artifactDir, "verified_wheel_large_icons_borderless_dock.png"))
            }
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun homeButtonSearchDefaultsToOffAndHomeOptionsMenuClearsBottomSystemInsets() {
        val defaultSettings = LauncherSettings()
        assertFalse(
            "showSearchOnHomeButton must default to false",
            defaultSettings.showSearchOnHomeButton,
        )
        assertEquals(
            "HomeButtonOnHome gesture must default to None (off)",
            dev.hadrosaur.iguanodonlauncher.model.GestureAction.None,
            defaultSettings.gestureBindings[dev.hadrosaur.iguanodonlauncher.model.GestureType.HomeButtonOnHome],
        )
        assertEquals(7, LauncherBackupPayload().schemaVersion)

        // Roundtrip showSearchOnHomeButton = true via JSON backup/restore
        val optedIn = LauncherBackupPayload(settings = defaultSettings.copy(showSearchOnHomeButton = true))
        val decoded = LauncherJsonCodec.decodeBackup(LauncherJsonCodec.encodeBackup(optedIn))
        assertTrue(decoded.settings.showSearchOnHomeButton)

        // Verify Vulkan rendering of HomeOptionsOverlay ("Iguanodon Launcher Settings" at bottom)
        // stays strictly above bottomSafe (e.g. 56dp 3-button system navigation bar)
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val bottomInsetDp = 56
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var settingsOpened = 0
            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(defaultSettings.themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .absorbOverlayTouches()
                            .padding(
                                start = 20.dp,
                                top = 44.dp,
                                end = 20.dp,
                                bottom = (bottomInsetDp + 20).dp,
                            ),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .luminousGlassSurface(defaultSettings, alphaOverride = 0.92f, cornerRadius = 28.dp, highlightAccent = true)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassActionPill(
                                label = "Iguanodon Launcher Settings",
                                selected = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { settingsOpened++ },
                            )
                        }
                    }
                }
            }

            host.doFrame(16_000_000L)
            val rgba = ByteArray(vw * vh * 4)
            session.renderFrame(1f / 120f, rgba)

            // Tapping inside the bottom system navigation bar region (y = vh - 24) must NOT trigger the Settings pill
            session.onPointerDown(vw / 2f, (vh - 24).toFloat(), false)
            session.onPointerUp(vw / 2f, (vh - 24).toFloat())
            assertEquals("System button region inside bottomSafe must not overlap Settings button", 0, settingsOpened)

            // Tapping above bottomSafe + 20dp + 16dp card padding (y = vh - bottomInsetDp - 20 - 16 - 23) MUST trigger the Settings pill
            val buttonCenterY = (vh - bottomInsetDp - 20 - 16 - 23).toFloat()
            session.onPointerDown(vw / 2f, buttonCenterY, false)
            session.onPointerUp(vw / 2f, buttonCenterY)
            assertEquals("Settings button positioned above bottomSafe must be clickable", 1, settingsOpened)
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun perShaderSettingsSaveAndRestoreIndependentlyAcrossModesAndJsonBackups() {
        // 1. Configure Raindrops, switch to Monarchs, tune Monarchs, and verify Raindrops restores cleanly
        var st = LauncherSettings()
            .withGlobalShaderMode(GlobalShaderMode.Raindrops)
            .withGlobalShaderParams(intensity = 0.92f, scale = 1.45f, density = 0.85f, irregularity = 0.25f)

        st = st.withGlobalShaderMode(GlobalShaderMode.Monarchs)
        // Monarchs should begin with fresh defaults rather than inheriting Raindrops' tweaks
        assertEquals(0.68f, st.globalShaderIntensity, 0.001f)
        assertEquals(1.00f, st.globalShaderScale, 0.001f)
        assertEquals(0.50f, st.globalShaderDensity, 0.001f)
        assertEquals(0.50f, st.globalShaderIrregularity, 0.001f)

        st = st.withGlobalShaderParams(intensity = 0.40f, scale = 0.70f, density = 0.30f, irregularity = 0.90f)
        // Also tune Fog independently
        st = st.withGlobalShaderMode(GlobalShaderMode.Fog)
            .withGlobalShaderParams(intensity = 0.55f, scale = 1.20f, density = 0.65f, irregularity = 0.15f)

        // Switching back to Raindrops restores exact Raindrops settings
        st = st.withGlobalShaderMode(GlobalShaderMode.Raindrops)
        assertEquals(0.92f, st.globalShaderIntensity, 0.001f)
        assertEquals(1.45f, st.globalShaderScale, 0.001f)
        assertEquals(0.85f, st.globalShaderDensity, 0.001f)
        assertEquals(0.25f, st.globalShaderIrregularity, 0.001f)

        // Switching through None back to Monarchs restores exact Monarchs settings
        st = st.withGlobalShaderMode(GlobalShaderMode.None)
            .withGlobalShaderMode(GlobalShaderMode.Monarchs)
        assertEquals(0.40f, st.globalShaderIntensity, 0.001f)
        assertEquals(0.70f, st.globalShaderScale, 0.001f)
        assertEquals(0.30f, st.globalShaderDensity, 0.001f)
        assertEquals(0.90f, st.globalShaderIrregularity, 0.001f)

        // 2. Icon Shader Effect presets save/restore independent intensities
        st = st.withIconEffect(IconEffectPreset.RisingSmoke)
            .withIconEffectIntensity(0.85f)
            .withIconEffect(IconEffectPreset.FrostCrystal)
        assertEquals(0.45f, st.iconEffectIntensity, 0.001f)
        st = st.withIconEffectIntensity(0.25f)
            .withIconEffect(IconEffectPreset.RisingSmoke)
        assertEquals(0.85f, st.iconEffectIntensity, 0.001f)
        st = st.withIconEffect(IconEffectPreset.FrostCrystal)
        assertEquals(0.25f, st.iconEffectIntensity, 0.001f)

        // 3. Border Glow Shader modes save/restore independent intensities
        st = st.withBorderGlowMode(BorderGlowMode.VolcanicFire)
            .withGlowIntensity(0.90f)
            .withBorderGlowMode(BorderGlowMode.SubtleGlass)
        assertEquals(0.45f, st.glowIntensity, 0.001f)
        st = st.withGlowIntensity(0.30f)
            .withBorderGlowMode(BorderGlowMode.VolcanicFire)
        assertEquals(0.90f, st.glowIntensity, 0.001f)

        // 4. JSON backup roundtrip preserves every saved mode config
        val decoded = LauncherJsonCodec.decodeBackup(
            LauncherJsonCodec.encodeBackup(LauncherBackupPayload(settings = st)),
        )
        val restoredRain = decoded.settings.withGlobalShaderMode(GlobalShaderMode.Raindrops)
        assertEquals(0.92f, restoredRain.globalShaderIntensity, 0.001f)
        assertEquals(1.45f, restoredRain.globalShaderScale, 0.001f)
        val restoredFog = restoredRain.withGlobalShaderMode(GlobalShaderMode.Fog)
        assertEquals(0.55f, restoredFog.globalShaderIntensity, 0.001f)
        val restoredSmokeIcon = restoredFog.withIconEffect(IconEffectPreset.RisingSmoke)
        assertEquals(0.85f, restoredSmokeIcon.iconEffectIntensity, 0.001f)
        val restoredGlassGlow = restoredSmokeIcon.withBorderGlowMode(BorderGlowMode.SubtleGlass)
        assertEquals(0.30f, restoredGlassGlow.glowIntensity, 0.001f)

        // 5. Legacy pre-v6 migration seeds the active mode into per-mode maps
        val legacyPreV6 = LauncherSettings(
            globalShader = GlobalShaderMode.Raindrops,
            globalShaderIntensity = 0.88f,
            globalShaderScale = 1.35f,
            iconEffect = IconEffectPreset.CandlelightHalo,
            iconEffectIntensity = 0.72f,
            borderGlowMode = BorderGlowMode.GentleSmoke,
            glowIntensity = 0.61f,
        ).seedPerModeShaderConfigs()
        val afterSwitch = legacyPreV6
            .withGlobalShaderMode(GlobalShaderMode.Monarchs)
            .withGlobalShaderMode(GlobalShaderMode.Raindrops)
        assertEquals(0.88f, afterSwitch.globalShaderIntensity, 0.001f)
        assertEquals(1.35f, afterSwitch.globalShaderScale, 0.001f)
    }

    @Test
    fun vulkanTelemetryHudRendersCompactTopRightPillBelowStatusBarWithoutFullscreenScrim() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 468
        val vh = 1042
        val topSafe = 44f
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var underlyingClicks = 0
            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(LauncherSettings().themeIdName),
                    darkTheme = true,
                ) {
                    // Bright sky-blue backdrop with a clickable target underneath the top-right area
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF1E88E5))
                            .copyWith(onClick = { underlyingClicks++ }),
                    ) {
                        dev.hadrosaur.iguanodonlauncher.ui.VulkanTelemetryHudPill(
                            viewportW = vw.dp,
                            viewportH = vh.dp,
                            topSafe = topSafe,
                            fallbackTargetFps = 120,
                        )
                    }
                }
            }

            host.doFrame(16_000_000L)
            val rgba = ByteArray(vw * vh * 4)
            session.renderFrame(1f / 120f, rgba)

            // Center, bottom-left, top-left, and status bar rows MUST stay bright blue (no dark full-screen scrim!)
            for ((px, py) in listOf(vw / 2 to vh / 2, 40 to vh - 60, 40 to 60, vw - 40 to 20)) {
                val i = (py * vw + px) * 4
                val r = rgba[i].toInt() and 0xFF
                val g = rgba[i + 1].toInt() and 0xFF
                val b = rgba[i + 2].toInt() and 0xFF
                assertTrue(
                    "Pixel ($px,$py) must stay bright sky-blue without a scrim (got rgb=$r,$g,$b)",
                    b > 190 && g > 110 && r < 60,
                )
            }

            // Inside top-right below status bar (y in 48..76, x in vw-140..vw-16), the compact dark pill must be visible
            var darkPillPixels = 0
            for (py in 48..76) {
                for (px in (vw - 150) until (vw - 14)) {
                    val i = (py * vw + px) * 4
                    val b = rgba[i + 2].toInt() and 0xFF
                    if (b < 160) darkPillPixels++
                }
            }
            assertTrue(
                "Compact telemetry HUD pill must render in top-right corner below status bar (pixels=$darkPillPixels)",
                darkPillPixels > 300,
            )

            // Taps over the HUD pill and center must pass straight through to the underlying layer (`event_mask == 0`)
            session.onPointerDown((vw - 60).toFloat(), topSafe + 16f, false)
            session.onPointerUp((vw - 60).toFloat(), topSafe + 16f)
            assertEquals("Telemetry HUD must never block underlying taps", 1, underlyingClicks)
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun `per-screen monarch butterfly flocks stay on their screen pause offscreen and lazy evict 2 screens away`() {
        if (!IguanodonNativeBridge.isNativeLoaded) return
        val vw = 420
        val vh = 880
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var currentPage by mutableStateOf(0f)
            val totalPages = 4

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(LauncherSettings().themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF0A0E17)),
                    ) {
                        for (pageIdx in 0 until totalPages) {
                            val delta = pageIdx.toFloat() - currentPage
                            val absDelta = kotlin.math.abs(delta)
                            val isVisible = absDelta < 0.995f
                            val keepPaused = absDelta < 1.95f
                            if (!isVisible && !keepPaused) continue

                            androidx.compose.runtime.key(pageIdx) {
                                if (!isVisible) {
                                    Box(
                                        modifier = Modifier
                                            .size(vw.dp, vh.dp)
                                            .graphicsTransform(alpha = 0f)
                                            .globalMonarchButterfliesShader(
                                                intensity = 0.95f,
                                                density = 1.0f,
                                                variation = 0.55f,
                                                sizeScale = 1.15f,
                                                flockSeed = pageIdx + 1,
                                                paused = true,
                                            ),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(vw.dp, vh.dp)
                                            .graphicsTransform(offsetXDp = delta * vw.toFloat()),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(vw.dp, vh.dp)
                                                .globalMonarchButterfliesShader(
                                                    intensity = 0.95f,
                                                    density = 1.0f,
                                                    variation = 0.55f,
                                                    sizeScale = 1.15f,
                                                    flockSeed = pageIdx + 1,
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

            fun render(dtSec: Float): ByteArray {
                host.doFrame(16_000_000L)
                val out = ByteArray(vw * vh * 4)
                session.renderFrame(dtSec, out)
                return out
            }

            fun pixelDiffCount(a: ByteArray, b: ByteArray): Int {
                var diff = 0
                // Exclude the 4 outer 8dp rounded corners where the underlying animated theme backdrop peeks through
                for (py in 12 until (vh - 12)) {
                    for (px in 12 until (vw - 12)) {
                        val i = (py * vw + px) * 4
                        if (a[i] != b[i] || a[i + 1] != b[i + 1] || a[i + 2] != b[i + 2]) {
                            diff++
                        }
                    }
                }
                return diff
            }

            // 1. Advance Page 0 (flockSeed=1) by 3.2s and capture its rendered butterfly frame
            currentPage = 0f
            render(1.6f)
            val page0BeforeSwipe = render(1.6f)

            // 2. Switch to Page 1 (flockSeed=2): Page 1 must show a distinct set of butterflies,
            //    while Page 0 (1 screen away) stays paused!
            currentPage = 1f
            val page1Initial = render(0f)
            assertTrue(
                "Page 1 must have its own distinct butterfly flock separate from Page 0",
                pixelDiffCount(page0BeforeSwipe, page1Initial) > 600,
            )

            // Advance Page 1 for 4.5s while Page 0 is off-screen (1 screen away -> paused!)
            render(2.25f)
            render(2.25f)

            // Return to Page 0 with dt=0f: Page 0's butterflies must be frozen at the exact state we left them!
            currentPage = 0f
            val page0ResumedFrom1ScreenAway = render(0f)
            assertEquals(
                "Page 0 butterflies must stay paused while 1 screen off-screen and resume identically",
                0,
                pixelDiffCount(page0BeforeSwipe, page0ResumedFrom1ScreenAway),
            )

            // 3. Swipe 2 screens away to Page 2 (`|0 - 2| == 2 >= 1.95f` -> Page 0 lazy-unmounts & evicts!),
            //    then come back to Page 0: Page 0 lazy-reloads fresh at local t=0s (different from t=3.2s!).
            currentPage = 2f
            render(1.0f)
            currentPage = 0f
            val page0AfterTwoScreenEviction = render(0f)
            assertTrue(
                "Page 0 flock must lazy-evict once >= 2 screens away and lazy-reload fresh upon return",
                pixelDiffCount(page0BeforeSwipe, page0AfterTwoScreenEviction) > 400,
            )
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun firstInstallDefaultsToSingleDockPageAndThreeHomeScreensWithMiddleDefault() {
        val defaults = LauncherSettings()
        assertEquals(3, defaults.pageCount)
        assertEquals(1, defaults.defaultHomePage)
        assertEquals(1, defaults.dockPages)
    }

    @Test
    fun placeholderAndRasterizedIconsHaveDistinctContentKeysAndUpdateMountedHomeIconInPlace() {
        val cacheKey = IconPackAndRasterEngine.buildCacheKey(
            packageName = "com.example.camera",
            activityName = "com.example.camera.MainActivity",
            iconPackPackage = null,
        )
        assertEquals("system:com.example.camera/com.example.camera.MainActivity", cacheKey)

        val iconPx = 64
        val placeholderBytes = ByteArray(iconPx * iconPx * 4) { idx ->
            when (idx % 4) {
                0 -> 0xE0.toByte() // R (crimson placeholder)
                1 -> 0x20.toByte() // G
                2 -> 0x30.toByte() // B
                else -> 0xFF.toByte()
            }
        }
        val realIconBytes = ByteArray(iconPx * iconPx * 4) { idx ->
            when (idx % 4) {
                0 -> 0x10.toByte() // R
                1 -> 0xE8.toByte() // G (emerald rasterized icon)
                2 -> 0x58.toByte() // B
                else -> 0xFF.toByte()
            }
        }
        val updatedIconBytes = ByteArray(iconPx * iconPx * 4) { idx ->
            when (idx % 4) {
                0 -> 0x20.toByte()
                1 -> 0x60.toByte()
                2 -> 0xF0.toByte()
                else -> 0xFF.toByte()
            }
        }

        val placeholderKey = IconPackAndRasterEngine.buildPlaceholderContentKey(cacheKey, "Camera")
        val rasterKey = IconPackAndRasterEngine.buildRasterContentKey(cacheKey, realIconBytes)
        val updatedRasterKey = IconPackAndRasterEngine.buildRasterContentKey(cacheKey, updatedIconBytes)

        assertNotEquals(
            "Placeholder contentKey must never collide with real rasterized icon contentKey",
            placeholderKey,
            rasterKey,
        )
        assertNotEquals(
            "Updated icon pixels for the same component must produce a new contentKey",
            rasterKey,
            updatedRasterKey,
        )

        if (!IguanodonNativeBridge.isNativeLoaded) return

        val placeholderBmp = RgbaIconBitmap(placeholderKey, iconPx, iconPx, placeholderBytes, isPlaceholder = true)
        val realBmp = RgbaIconBitmap(rasterKey, iconPx, iconPx, realIconBytes, isPlaceholder = false)

        val vw = 200
        val vh = 200
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        val host = IguanodonCompositionHost(session)
        try {
            var activeBitmap by mutableStateOf(placeholderBmp)

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(LauncherSettings().themeIdName),
                    darkTheme = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(vw.dp, vh.dp)
                            .background(Color(0xFF000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        RgbaImage(
                            width = activeBitmap.width,
                            height = activeBitmap.height,
                            rgbaBytes = activeBitmap.rgbaBytes,
                            contentKey = activeBitmap.key,
                            cornerRadius = 16.dp,
                            sheenIntensity = 0f,
                            modifier = Modifier.size(96.dp),
                        )
                    }
                }
            }

            // Frame 1: Home Screen mounts while icon is still a placeholder
            host.doFrame(16_000_000L)
            val frame1 = ByteArray(vw * vh * 4)
            session.renderFrame(0.016f, frame1)
            val centerIdx = ((vh / 2) * vw + (vw / 2)) * 4
            val r1 = frame1[centerIdx].toInt() and 0xFF
            val g1 = frame1[centerIdx + 1].toInt() and 0xFF
            assertTrue("Initial placeholder frame should be red-dominant (r=$r1, g=$g1)", r1 > g1 + 80)

            // Frame 2: Background rasterization completes; recompose in place WITHOUT unmounting Home Screen
            activeBitmap = realBmp
            host.doFrame(32_000_000L)
            val frame2 = ByteArray(vw * vh * 4)
            session.renderFrame(0.016f, frame2)
            val r2 = frame2[centerIdx].toInt() and 0xFF
            val g2 = frame2[centerIdx + 1].toInt() and 0xFF
            assertTrue(
                "Mounted Home Screen icon must update in place to real rasterized icon without opening/closing App Drawer (r=$r2, g=$g2)",
                g2 > r2 + 80,
            )
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanFrostExpandedRangeAndCalmerSmokierFireWorkEndToEnd() {
        // 1. Per-preset IconEffectDistance + pre-v7 Frost 100% -> 50% midpoint migration
        var st = LauncherSettings()
            .withIconEffect(IconEffectPreset.FrostCrystal)
            .withIconEffectIntensity(1.00f)
            .withIconEffectDistance(0.95f)
            .withIconEffect(IconEffectPreset.VolcanicFire)
        assertEquals(0.45f, st.iconEffectIntensity, 0.001f)
        assertEquals(0.50f, st.iconEffectDistance, 0.001f)
        st = st.withIconEffectDistance(0.70f)
            .withIconEffect(IconEffectPreset.FrostCrystal)
        assertEquals(1.00f, st.iconEffectIntensity, 0.001f)
        assertEquals(0.95f, st.iconEffectDistance, 0.001f)

        val migratedPreV7 = LauncherSettings(
            iconEffect = IconEffectPreset.FrostCrystal,
            iconEffectIntensity = 1.00f,
            iconEffectIntensities = mapOf(
                IconEffectPreset.FrostCrystal to 1.00f,
                IconEffectPreset.VolcanicFire to 0.80f,
            ),
        ).migratePreV7FrostRange()
        assertEquals(0.50f, migratedPreV7.iconEffectIntensity, 0.001f)
        assertEquals(0.50f, migratedPreV7.iconEffectDistance, 0.001f)
        assertEquals(0.80f, migratedPreV7.withIconEffect(IconEffectPreset.VolcanicFire).iconEffectIntensity, 0.001f)

        if (!IguanodonNativeBridge.isNativeLoaded) return

        // 2. Vulkan GPU verification of Frost mid vs max distance/intensity & Fire extended smoke plume
        val vw = 360
        val vh = 320
        val iconBytes = ByteArray(64 * 64 * 4).also { arr ->
            for (i in 0 until 64 * 64) {
                arr[i * 4] = 40
                arr[i * 4 + 1] = 75
                arr[i * 4 + 2] = 120
                arr[i * 4 + 3] = 255.toByte()
            }
        }
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        session.setTransparentBackdrop(true)
        val host = IguanodonCompositionHost(session)
        try {
            var frostGlow by mutableStateOf(0.50f)
            var frostDist by mutableStateOf(0.50f)
            var fireGlow by mutableStateOf(0.85f)
            var fireDist by mutableStateOf(0.60f)

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = resolveIguanodonThemeId(LauncherSettings().themeIdName),
                    darkTheme = true,
                ) {
                    Box(modifier = Modifier.size(vw.dp, vh.dp)) {
                        // Frost icon at (60, 180), size 64x64 (top edge y=180)
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .graphicsTransform(offsetXDp = 60f, offsetYDp = 180f),
                        ) {
                            RgbaImage(
                                width = 64,
                                height = 64,
                                rgbaBytes = iconBytes,
                                contentKey = "frost_verify",
                                cornerRadius = 18.dp,
                                shapeExponentP = 3.8f,
                                sheenIntensity = 0.16f,
                                borderEffectCode = IconEffectPreset.FrostCrystal.borderEffectCode,
                                glowIntensity = frostGlow,
                                effectDistance = frostDist,
                                modifier = Modifier.size(64.dp),
                            )
                        }
                        // Fire icon at (220, 180), size 64x64 (top edge y=180)
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .graphicsTransform(offsetXDp = 220f, offsetYDp = 180f),
                        ) {
                            RgbaImage(
                                width = 64,
                                height = 64,
                                rgbaBytes = iconBytes,
                                contentKey = "fire_verify",
                                cornerRadius = 18.dp,
                                shapeExponentP = 3.8f,
                                sheenIntensity = 0.16f,
                                borderEffectCode = IconEffectPreset.VolcanicFire.borderEffectCode,
                                glowIntensity = fireGlow,
                                effectDistance = fireDist,
                                modifier = Modifier.size(64.dp),
                            )
                        }
                    }
                }
            }

            fun render(dt: Float): ByteArray {
                host.doFrame(16_000_000L)
                val out = ByteArray(vw * vh * 4)
                session.renderFrame(dt, out)
                return out
            }

            val midRgba = render(0.8f)
            frostGlow = 1.00f
            frostDist = 1.00f
            fireDist = 1.00f
            val maxRgba = render(0.0f)

            // Frost outer band 22..38px above icon top (y = 142..158, x = 64..120) must light up strongly at max!
            var midOuterFrostPixels = 0
            var maxOuterFrostPixels = 0
            var midFrostTotalAlpha = 0L
            var maxFrostTotalAlpha = 0L
            for (py in 140..178) {
                for (px in 52..132) {
                    val i = (py * vw + px) * 4 + 3
                    val ma = midRgba[i].toInt() and 0xFF
                    val xa = maxRgba[i].toInt() and 0xFF
                    midFrostTotalAlpha += ma
                    maxFrostTotalAlpha += xa
                    if (py <= 158) {
                        if (ma >= 12) midOuterFrostPixels++
                        if (xa >= 18) maxOuterFrostPixels++
                    }
                }
            }
            assertEquals("Midpoint frost (50%) must stay within the classic ~18px halo", 0, midOuterFrostPixels)
            assertTrue(
                "Max frost (100% distance & intensity) must extend brightly into 22..38px outer halo (got $maxOuterFrostPixels px)",
                maxOuterFrostPixels > 220,
            )
            assertTrue(
                "Max frost must deliver >2.4x total exterior alpha vs midpoint ($maxFrostTotalAlpha vs $midFrostTotalAlpha)",
                maxFrostTotalAlpha > (midFrostTotalAlpha * 24) / 10,
            )

            // Fire smoke band 52..80px above fire icon top edge y=180 at 100% max distance (former 40% reach: y = 100..128, x = 212..292)
            var smokePlumePixels = 0
            for (py in 100..128) {
                for (px in 212..292) {
                    val a = maxRgba[(py * vw + px) * 4 + 3].toInt() and 0xFF
                    if (a >= 12) smokePlumePixels++
                }
            }
            assertTrue(
                "Max-distance Fire (former 40% setting) must emit visible rising smoke 52..80px above icon top edge (got $smokePlumePixels px)",
                smokePlumePixels > 180,
            )

            // Verify rapid varied flame-edge activity across consecutive 120ms steps while overall glow remains cohesive
            val f0 = maxRgba
            val f1 = render(0.12f)
            val f2 = render(0.12f)
            val f3 = render(0.12f)
            var edgeDeltaSum = 0L
            for (py in 126..176) {
                for (px in 210..294) {
                    val i = (py * vw + px) * 4
                    val r0 = f0[i].toInt() and 0xFF
                    val r1 = f1[i].toInt() and 0xFF
                    edgeDeltaSum += kotlin.math.abs(r1 - r0)
                }
            }
            assertTrue("Flame tongue edges must dance rapidly over 120ms (edgeDeltaSum=$edgeDeltaSum)", edgeDeltaSum > 12_000L)

            val artifactDir = optionalTestArtifactDir()
            if (artifactDir != null) {
                val frames = listOf(f0, f1, f2, f3)
                val stripW = vw * frames.size
                val img = java.awt.image.BufferedImage(stripW, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                for ((fi, buf) in frames.withIndex()) {
                    for (py in 0 until vh) {
                        val v = py.toFloat() / vh.toFloat()
                        for (px in 0 until vw) {
                            val wpR = (16f + 20f * v).toInt()
                            val wpG = (20f + 18f * v).toInt()
                            val wpB = (34f + 24f * (1f - v)).toInt()
                            val idx = (py * vw + px) * 4
                            val fgR = buf[idx].toInt() and 0xFF
                            val fgG = buf[idx + 1].toInt() and 0xFF
                            val fgB = buf[idx + 2].toInt() and 0xFF
                            val fgA = (buf[idx + 3].toInt() and 0xFF) / 255f
                            val outR = (wpR * (1f - fgA) + fgR).toInt().coerceIn(0, 255)
                            val outG = (wpG * (1f - fgA) + fgG).toInt().coerceIn(0, 255)
                            val outB = (wpB * (1f - fgA) + fgB).toInt().coerceIn(0, 255)
                            img.setRGB(fi * vw + px, py, (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB)
                        }
                    }
                }
                javax.imageio.ImageIO.write(img, "png", java.io.File(artifactDir, "verified_frost_and_crisp_smoky_fire_strip.png"))
            }
        } finally {
            host.dispose()
            session.close()
        }
    }

    @Test
    fun vulkanDeepRedFireLowIntensityAndIguanodonBorderGlowDistanceWorkEndToEnd() {
        // 1. Per-mode BorderGlowDistance, BorderGlowBrightness, IconEffectBrightness persistence & seeding
        var st = LauncherSettings()
            .withBorderGlowMode(BorderGlowMode.VolcanicFire)
            .withGlowIntensity(0.85f)
            .withBorderGlowDistance(0.90f)
            .withBorderGlowBrightness(0.95f)
            .withBorderGlowMode(BorderGlowMode.SubtleGlass)
        assertEquals(0.45f, st.glowIntensity, 0.001f)
        assertEquals(0.50f, st.borderGlowDistance, 0.001f)
        assertEquals(0.50f, st.borderGlowBrightness, 0.001f)
        st = st.withBorderGlowDistance(0.25f)
            .withBorderGlowBrightness(0.20f)
            .withBorderGlowMode(BorderGlowMode.VolcanicFire)
        assertEquals(0.85f, st.glowIntensity, 0.001f)
        assertEquals(0.90f, st.borderGlowDistance, 0.001f)
        assertEquals(0.95f, st.borderGlowBrightness, 0.001f)

        var ist = LauncherSettings()
            .withIconEffect(IconEffectPreset.VolcanicFire)
            .withIconEffectBrightness(0.15f)
            .withIconEffect(IconEffectPreset.FrostCrystal)
        assertEquals(0.50f, ist.iconEffectBrightness, 0.001f)
        ist = ist.withIconEffect(IconEffectPreset.VolcanicFire)
        assertEquals(0.15f, ist.iconEffectBrightness, 0.001f)

        val seeded = LauncherSettings(
            borderGlowMode = BorderGlowMode.GentleSmoke,
            glowIntensity = 0.70f,
            borderGlowDistance = 0.80f,
            borderGlowBrightness = 0.65f,
            iconEffect = IconEffectPreset.VolcanicFire,
            iconEffectBrightness = 0.85f,
        ).seedPerModeShaderConfigs()
        assertEquals(0.80f, seeded.borderGlowDistances[BorderGlowMode.GentleSmoke] ?: 0f, 0.001f)
        assertEquals(0.65f, seeded.borderGlowBrightnesses[BorderGlowMode.GentleSmoke] ?: 0f, 0.001f)
        assertEquals(0.85f, seeded.iconEffectBrightnesses[IconEffectPreset.VolcanicFire] ?: 0f, 0.001f)

        if (!IguanodonNativeBridge.isNativeLoaded) return

        // 2. Vulkan GPU verification across 3 panels (10% min distance, 50% midpoint distance, 100% max candle-tapered distance):
        //    - Row 1 (y=118): 3 VolcanicFire icons at Brightness = 10% (Embers), 50% (Flame Tongue), 100% (Bonfire) [Intensity=90%]
        //    - Row 2 (y=248): 2 VolcanicFire icons comparing Intensity = 15% (transparent) vs 95% (opaque) [Brightness=50%]
        //    - Row 3 (y=350): IguanodonDefault theme controls (GlassActionPill + SettingSliderRow)
        val vw = 440
        val vh = 560
        val iconBytes = ByteArray(64 * 64 * 4).also { arr ->
            for (i in 0 until 64 * 64) {
                arr[i * 4] = 28
                arr[i * 4 + 1] = 36
                arr[i * 4 + 2] = 52
                arr[i * 4 + 3] = 255.toByte()
            }
        }
        val session = IguanodonSession(vw.toFloat(), vh.toFloat())
        session.setTransparentBackdrop(true)
        val host = IguanodonCompositionHost(session)
        try {
            var ctrlDist by mutableStateOf(0.50f)
            var ctrlGlow by mutableStateOf(0.75f)
            var ctrlBright by mutableStateOf(0.50f)

            host.setContent {
                MaterialExpressiveTheme(
                    themeId = iguanodon.compose.IguanodonThemeId.IguanodonDefault,
                    darkTheme = true,
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        dev.hadrosaur.iguanodonlauncher.ui.LocalLauncherBorderGlowDistance provides ctrlDist,
                        dev.hadrosaur.iguanodonlauncher.ui.LocalLauncherBorderGlowIntensity provides ctrlGlow,
                        dev.hadrosaur.iguanodonlauncher.ui.LocalLauncherBorderGlowBrightness provides ctrlBright,
                    ) {
                        Box(modifier = Modifier.size(vw.dp, vh.dp)) {
                            // Row 1: Brightness sweep — 10% (Embers), 50% (Flame Tongue), 100% (Bonfire) at y = 118
                            val brightnessRow = listOf(0.10f to 48f, 0.50f to 188f, 1.00f to 328f)
                            for ((idx, pair) in brightnessRow.withIndex()) {
                                val (br, ox) = pair
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .graphicsTransform(offsetXDp = ox, offsetYDp = 118f),
                                ) {
                                    RgbaImage(
                                        width = 64,
                                        height = 64,
                                        rgbaBytes = iconBytes,
                                        contentKey = "fire_br_$idx",
                                        cornerRadius = 18.dp,
                                        shapeExponentP = 3.8f,
                                        sheenIntensity = 0.14f,
                                        borderEffectCode = IconEffectPreset.VolcanicFire.borderEffectCode,
                                        glowIntensity = 0.90f,
                                        effectDistance = ctrlDist,
                                        effectBrightness = br,
                                        modifier = Modifier.size(64.dp),
                                    )
                                }
                            }

                            // Row 2: Intensity (= transparency) comparison — 15% vs 95% at Brightness=50%, y = 252
                            val intensityRow = listOf(0.15f to 118f, 0.95f to 258f)
                            for ((idx, pair) in intensityRow.withIndex()) {
                                val (inten, ox) = pair
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .graphicsTransform(offsetXDp = ox, offsetYDp = 252f),
                                ) {
                                    RgbaImage(
                                        width = 64,
                                        height = 64,
                                        rgbaBytes = iconBytes,
                                        contentKey = "fire_int_$idx",
                                        cornerRadius = 18.dp,
                                        shapeExponentP = 3.8f,
                                        sheenIntensity = 0.14f,
                                        borderEffectCode = IconEffectPreset.VolcanicFire.borderEffectCode,
                                        glowIntensity = inten,
                                        effectDistance = ctrlDist,
                                        effectBrightness = 0.50f,
                                        modifier = Modifier.size(64.dp),
                                    )
                                }
                            }

                            // Row 3: IguanodonDefault controls starting at y = 356
                            Column(
                                modifier = Modifier
                                    .size(380.dp, 185.dp)
                                    .graphicsTransform(offsetXDp = 30f, offsetYDp = 356f),
                                verticalArrangement = iguanodon.compose.Arrangement.spacedBy(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.size(380.dp, 46.dp),
                                    horizontalArrangement = iguanodon.compose.Arrangement.spacedBy(14.dp),
                                    verticalAlignment = iguanodon.compose.Alignment.CenterVertically,
                                ) {
                                    dev.hadrosaur.iguanodonlauncher.ui.GlassActionPill(
                                        label = "Iguanodon",
                                        selected = true,
                                        onClick = {},
                                    )
                                    dev.hadrosaur.iguanodonlauncher.ui.GlassActionPill(
                                        label = "Active",
                                        selected = true,
                                        onClick = {},
                                    )
                                    dev.hadrosaur.iguanodonlauncher.ui.GlassActionPill(
                                        label = "Idle",
                                        selected = false,
                                        onClick = {},
                                    )
                                }
                                dev.hadrosaur.iguanodonlauncher.ui.SettingSliderRow(
                                    title = "Border Glow Distance",
                                    valueText = "${(ctrlDist * 100).toInt()}%",
                                    value = ctrlDist,
                                    minValue = 0.10f,
                                    maxValue = 1.00f,
                                    step = 0.05f,
                                    onValueChange = {},
                                )
                            }
                        }
                    }
                }
            }

            fun render(dt: Float): ByteArray {
                host.doFrame(16_000_000L)
                val out = ByteArray(vw * vh * 4)
                session.renderFrame(dt, out)
                return out
            }

            ctrlDist = 0.10f
            ctrlBright = 0.25f
            val minDistFrame = render(0.85f)
            ctrlDist = 0.50f
            ctrlBright = 0.50f
            val midDistFrame = render(0.0f)
            ctrlDist = 1.00f
            ctrlBright = 0.90f
            val highDistFrame = render(0.0f)

            // A) Verify Brightness sweep on Row 1 of highDistFrame (py = 96..115, above icon top y=118):
            //    Embers (x=64..96) < Flame Tongue (x=204..236) < Bonfire (x=344..376) in unpremultiplied luminance & green/blue highlight peaks
            data class FlameStats(val avgLuma: Double, val peakG: Double, val peakB: Double, val avgAlpha: Double)
            fun measureBand(buf: ByteArray, xStart: Int, xEnd: Int, yStart: Int, yEnd: Int): FlameStats {
                var sumLuma = 0.0
                var maxG = 0.0
                var maxB = 0.0
                var sumAlpha = 0.0
                var total = 0
                var count = 0
                for (py in yStart..yEnd) {
                    for (px in xStart..xEnd) {
                        val idx = (py * vw + px) * 4
                        val a = (buf[idx + 3].toInt() and 0xFF) / 255.0
                        sumAlpha += a
                        total++
                        if (a > 0.05) {
                            val ur = ((buf[idx].toInt() and 0xFF) / 255.0 / a).coerceIn(0.0, 1.0)
                            val ug = ((buf[idx + 1].toInt() and 0xFF) / 255.0 / a).coerceIn(0.0, 1.0)
                            val ub = ((buf[idx + 2].toInt() and 0xFF) / 255.0 / a).coerceIn(0.0, 1.0)
                            sumLuma += 0.299 * ur + 0.587 * ug + 0.114 * ub
                            if (ug > maxG) maxG = ug
                            if (ub > maxB) maxB = ub
                            count++
                        }
                    }
                }
                assertTrue("Expected active flame pixels in x=$xStart..$xEnd, y=$yStart..$yEnd (got $count)", count > 25)
                return FlameStats(sumLuma / count, maxG, maxB, sumAlpha / total)
            }

            val emberStats = measureBand(highDistFrame, 62, 98, 96, 115)
            val tongueStats = measureBand(highDistFrame, 202, 238, 96, 115)
            val bonfireStats = measureBand(highDistFrame, 342, 378, 96, 115)
            assertTrue("Embers (10%) must retain dynamic range with warm orange/gold highlights (peakG=${emberStats.peakG})", emberStats.peakG > 0.35)
            assertTrue("Midpoint Flame Tongue (50%) must be brighter than Embers (${tongueStats.avgLuma} vs ${emberStats.avgLuma})", tongueStats.avgLuma > emberStats.avgLuma * 1.18)
            assertTrue("Max Bonfire (100%) must be brighter with yellow/white-hot peaks than Midpoint (${bonfireStats.avgLuma} vs ${tongueStats.avgLuma}, peakB=${bonfireStats.peakB})", bonfireStats.avgLuma > tongueStats.avgLuma * 1.15 && bonfireStats.peakB > tongueStats.peakB)

            // B) Verify Intensity (= mostly transparency) on Row 2 of highDistFrame (y=252 -> py=232..249)
            val sheerStats = measureBand(highDistFrame, 134, 166, 232, 249)
            val denseStats = measureBand(highDistFrame, 274, 306, 232, 249)
            assertTrue("15% intensity must be primarily more transparent than 95% (${sheerStats.avgAlpha} vs ${denseStats.avgAlpha})", sheerStats.avgAlpha < denseStats.avgAlpha * 0.35)
            assertTrue("Intensity slider must preserve RGB brightness (${sheerStats.avgLuma} vs ${denseStats.avgLuma})", sheerStats.avgLuma > denseStats.avgLuma * 0.78)

            // C) Verify narrow candle taper & minimal horizontal side protrusion at 100% distance, and barely-visible flame at 10% min distance
            var minDistFlameAlpha = 0L
            var highDistFlameAlpha = 0L
            for (py in 65..116) {
                for (px in 196..244) {
                    minDistFlameAlpha += minDistFrame[(py * vw + px) * 4 + 3].toInt() and 0xFF
                    highDistFlameAlpha += highDistFrame[(py * vw + px) * 4 + 3].toInt() and 0xFF
                }
            }
            assertTrue("Minimum distance (10%) must be barely visible compared to 100% ($minDistFlameAlpha vs $highDistFlameAlpha)", highDistFlameAlpha > minDistFlameAlpha * 12)

            // Horizontal side check on highDistFrame middle icon (x=188..252, y=118..182 -> 6px outside right side px=258, py=145..160)
            var sideLeak = 0
            for (py in 145..160) {
                val a = highDistFrame[(py * vw + 258) * 4 + 3].toInt() and 0xFF
                if (a >= 8) sideLeak++
            }
            assertEquals("Flames must not bulge horizontally off the sides", 0, sideLeak)

            // D) Verify IguanodonDefault controls (pill top y = 357 -> exterior py = 340..356; measure premultiplied R to exclude black drop shadow)
            fun controlFlameEnergy(buf: ByteArray): Long {
                var totalRed = 0L
                for (py in 340..356) {
                    for (px in 30..230) {
                        totalRed += buf[(py * vw + px) * 4].toInt() and 0xFF
                    }
                }
                return totalRed
            }
            val eLow = controlFlameEnergy(minDistFrame)
            val eMid = controlFlameEnergy(midDistFrame)
            val eHigh = controlFlameEnergy(highDistFrame)
            assertTrue("50% Border Glow Distance must strongly exceed barely-visible 10% on Iguanodon controls ($eMid vs $eLow)", eMid > eLow * 4)
            assertTrue("100% Border Glow Distance must exceed 50% on Iguanodon controls ($eHigh vs $eMid)", eHigh > (eMid * 13) / 10)

            val artifactDir = optionalTestArtifactDir()
            if (artifactDir != null) {
                val frames = listOf(minDistFrame, midDistFrame, highDistFrame)
                val stripW = vw * frames.size
                val img = java.awt.image.BufferedImage(stripW, vh, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                for ((fi, buf) in frames.withIndex()) {
                    for (py in 0 until vh) {
                        val v = py.toFloat() / vh.toFloat()
                        for (px in 0 until vw) {
                            val wpR = (10f + 10f * v).toInt()
                            val wpG = (11f + 10f * v).toInt()
                            val wpB = (18f + 14f * (1f - v)).toInt()
                            val idx = (py * vw + px) * 4
                            val fgR = buf[idx].toInt() and 0xFF
                            val fgG = buf[idx + 1].toInt() and 0xFF
                            val fgB = buf[idx + 2].toInt() and 0xFF
                            val fgA = (buf[idx + 3].toInt() and 0xFF) / 255f
                            val outR = (wpR * (1f - fgA) + fgR).toInt().coerceIn(0, 255)
                            val outG = (wpG * (1f - fgA) + fgG).toInt().coerceIn(0, 255)
                            val outB = (wpB * (1f - fgA) + fgB).toInt().coerceIn(0, 255)
                            img.setRGB(fi * vw + px, py, (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB)
                        }
                    }
                }
                javax.imageio.ImageIO.write(img, "png", java.io.File(artifactDir, "verified_tapered_fire_brightness_and_controls.png"))
            }
        } finally {
            host.dispose()
            session.close()
        }
    }
}
