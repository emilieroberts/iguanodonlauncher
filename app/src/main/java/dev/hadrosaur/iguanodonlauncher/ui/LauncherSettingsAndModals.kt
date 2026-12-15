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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.BackdropMode
import dev.hadrosaur.iguanodonlauncher.model.BorderGlowMode
import dev.hadrosaur.iguanodonlauncher.model.DrawerProfileTab
import dev.hadrosaur.iguanodonlauncher.model.DrawerStyle
import dev.hadrosaur.iguanodonlauncher.model.FolderCoverStyle
import dev.hadrosaur.iguanodonlauncher.model.GestureAction
import dev.hadrosaur.iguanodonlauncher.model.GestureType
import dev.hadrosaur.iguanodonlauncher.model.GlobalShaderMode
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.IconEffectPreset
import dev.hadrosaur.iguanodonlauncher.model.IconShapePreset
import dev.hadrosaur.iguanodonlauncher.model.JellyfishColorPreset
import dev.hadrosaur.iguanodonlauncher.model.ScreenTransitionEffect
import dev.hadrosaur.iguanodonlauncher.model.WallpaperScrollMode
import dev.hadrosaur.iguanodonlauncher.model.argbToHsv
import dev.hadrosaur.iguanodonlauncher.model.formatArgbHex
import dev.hadrosaur.iguanodonlauncher.model.hsvToArgb
import dev.hadrosaur.iguanodonlauncher.widgets.filterAndGroupWidgetCatalog
import iguanodon.compose.Alignment
import iguanodon.compose.Arrangement
import iguanodon.compose.Box
import iguanodon.compose.Color
import iguanodon.compose.Column
import iguanodon.compose.Dp
import iguanodon.compose.FontWeight
import iguanodon.compose.HorizontalDivider
import iguanodon.compose.IguanodonThemeId
import iguanodon.compose.MaterialTheme
import iguanodon.compose.Modifier
import iguanodon.compose.RgbaImage
import iguanodon.compose.RoundedCornerShape
import iguanodon.compose.Row
import iguanodon.compose.Spacer
import iguanodon.compose.Text
import iguanodon.compose.TextField
import iguanodon.compose.background
import iguanodon.compose.border
import iguanodon.compose.clickable
import iguanodon.compose.clip
import iguanodon.compose.colorCyclingGlowbar
import iguanodon.compose.dp
import iguanodon.compose.fillMaxHeight
import iguanodon.compose.fillMaxSize
import iguanodon.compose.fillMaxWidth
import iguanodon.compose.frostedGlass
import iguanodon.compose.height
import iguanodon.compose.heightIn
import iguanodon.compose.padding
import iguanodon.compose.rememberScrollState
import iguanodon.compose.size
import iguanodon.compose.sp
import iguanodon.compose.verticalScroll
import iguanodon.compose.weight
import iguanodon.compose.width
import kotlin.math.roundToInt

/**
 * Full-screen translucent frosted-glass App Drawer supporting:
 * - Instant Search bar
 * - Category Tabs (`All`, `Social`, `Work`, `Media`, `Games`, `Tools`, `Hidden`)
 * - Vertical Continuous Scroll + A–Z Fast-Scroll Jump Strip OR Paged Horizontal Cards
 */
@Composable
fun AppDrawerOverlay(
    controller: LauncherController,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp,
    bottomSafe: Dp,
) {
    val settings = controller.settings
    val scheme = MaterialTheme.colorScheme
    val workAppCount = controller.allApps.count { it.isWorkProfile }
    val hasWorkProfile = workAppCount > 0
    val activeProfileTab = if (hasWorkProfile) controller.drawerProfileTab else null
    val filteredApps = filterDrawerApps(
        allApps = controller.allApps,
        category = controller.drawerCategory,
        searchQuery = controller.drawerSearchQuery,
        letterFilter = controller.drawerLetterFilter,
        hiddenPackages = settings.hiddenPackages,
        customLabels = settings.customAppLabels,
        profileTab = activeProfileTab,
    )

    val cols = settings.drawerCols.coerceIn(3, 7)
    val azStripWidth = if (settings.showAzFastScroll && settings.drawerStyle == DrawerStyle.VerticalScroll) 34.dp else 0.dp
    val gridAvailW = (viewportW - 24.dp - azStripWidth).coerceAtLeast(240.dp)
    val cellW = (gridAvailW.value / cols.toFloat()).dp
    val effDrawerIconH = settings.iconSizeDp.coerceAtMost((cellW.value - 3f).coerceAtLeast(40f))
    val cellH = (effDrawerIconH + (if (settings.showDrawerLabels) 28f else 12f)).dp

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(scheme.background.copy(alpha = settings.drawerScrimAlpha.coerceIn(0.45f, 0.96f)))
            .frostedGlass(blurRadius = 28f)
            .absorbOverlayTouches()
            .padding(
                start = 12.dp,
                top = topSafe + 8.dp,
                end = 12.dp,
                bottom = bottomSafe + 10.dp,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Drawer Search & Quick Actions Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .luminousGlassSurface(settings = settings, alphaOverride = 0.78f, cornerRadius = 22.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = controller.drawerSearchQuery,
                    placeholder = "Search ${controller.allApps.size} apps...",
                    onValueChange = {
                        controller.drawerSearchQuery = it
                        controller.activeDrawerPage = 0
                    },
                    modifier = Modifier.weight(1f),
                )
                if (controller.drawerSearchQuery.isNotEmpty() || controller.drawerLetterFilter != null) {
                    GlassActionPill(
                        label = "Clear",
                        onClick = {
                            controller.drawerSearchQuery = ""
                            controller.drawerLetterFilter = null
                        },
                    )
                }
                GlassActionPill(
                    label = "Settings",
                    onClick = { controller.openSettings(0) },
                )
                GlassActionPill(
                    label = "Close",
                    selected = true,
                    onClick = { controller.closeOverlay() },
                )
            }

            // 2. Personal / Work profile tabs (only when a Work profile with launchable apps exists)
            if (hasWorkProfile) {
                val personalCount = controller.allApps.size - workAppCount
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceVariant.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (tab in DrawerProfileTab.entries) {
                        val isSel = controller.drawerProfileTab == tab
                        val count = if (tab == DrawerProfileTab.Work) workAppCount else personalCount
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSel) scheme.primary.copy(alpha = 0.88f) else Color.Transparent,
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    controller.drawerProfileTab = tab
                                    controller.drawerLetterFilter = null
                                    controller.activeDrawerPage = 0
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${tab.displayName} ($count)",
                                fontSize = 14.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSel) scheme.onPrimary else scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 3. Category Tabs Strip (All, Social, Work, Media, Games, Tools, Hidden)
            if (settings.showDrawerCategories) {
                val categories = buildList {
                    add(AppCategory.All)
                    add(AppCategory.Social)
                    add(AppCategory.Productivity)
                    add(AppCategory.Media)
                    add(AppCategory.Games)
                    add(AppCategory.Utilities)
                    if (settings.hiddenPackages.isNotEmpty() || controller.drawerCategory == AppCategory.Hidden) {
                        add(AppCategory.Hidden)
                    }
                }
                HorizontalOptionPills(
                    items = categories,
                    selectedItem = controller.drawerCategory,
                    labelOf = { cat ->
                        if (cat == AppCategory.Hidden) "Hidden (${settings.hiddenPackages.size})" else cat.displayName
                    },
                    onSelect = { cat ->
                        controller.drawerCategory = cat
                        controller.drawerLetterFilter = null
                        controller.activeDrawerPage = 0
                    },
                )
            }

            // 3. Main App Grid + Optional Right-Edge A-Z Fast-Scroll Jump Strip
            val bodyH = (
                viewportH - topSafe - bottomSafe -
                    (if (settings.showDrawerCategories) 138.dp else 80.dp) -
                    (if (hasWorkProfile) 56.dp else 0.dp)
                )
                .coerceAtLeast(220.dp)

            if (settings.drawerStyle == DrawerStyle.VerticalScroll) {
                Row(
                    modifier = Modifier.size(viewportW - 24.dp, bodyH),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val rows = filteredApps.chunked(cols)
                    if (rows.isEmpty()) {
                        Column(
                            modifier = Modifier.size(gridAvailW, bodyH),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(gridAvailW, 140.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No matching apps - tap Web Search below",
                                    fontSize = 14.sp,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (controller.drawerSearchQuery.isNotBlank()) {
                                GlassActionPill(
                                    label = "Search Web for \"${controller.drawerSearchQuery}\"",
                                    selected = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { controller.repository.openWebSearch(controller.drawerSearchQuery) },
                                )
                            }
                        }
                    } else {
                        WindowedScrollColumn(
                            modifier = Modifier.size(gridAvailW, bodyH),
                            width = gridAvailW,
                            visibleHeight = bodyH,
                            itemCount = rows.size,
                            itemStride = cellH + 4.dp,
                        ) { rowIndex ->
                            Row(
                                modifier = Modifier.width(gridAvailW).height(cellH + 4.dp),
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                for (app in rows[rowIndex]) {
                                    VulkanAppIconCell(
                                        controller = controller,
                                        packageName = app.packageName,
                                        activityName = app.activityName,
                                        fallbackLabel = app.label,
                                        userSerial = app.userSerial,
                                        showLabel = settings.showDrawerLabels,
                                        cellWidth = cellW,
                                        cellHeight = cellH,
                                        onClick = { controller.launchAppEntry(app) },
                                        onLongClick = { controller.openAppLongPressMenu(app) },
                                    )
                                }
                            }
                        }
                    }

                    if (settings.showAzFastScroll) {
                        val letters = listOf(null, 'A', 'C', 'E', 'G', 'I', 'L', 'M', 'P', 'R', 'S', 'T', 'W', '#')
                        Column(
                            modifier = Modifier
                                .size(30.dp, bodyH)
                                .clip(RoundedCornerShape(15.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.42f), RoundedCornerShape(15.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            for (ch in letters) {
                                val isSel = controller.drawerLetterFilter == ch
                                val label = ch?.toString() ?: "*"
                                Box(
                                    modifier = Modifier
                                        .size(26.dp, 26.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(
                                            if (isSel) scheme.primary else Color.Transparent,
                                            RoundedCornerShape(13.dp),
                                        )
                                        .clickable {
                                            controller.drawerLetterFilter = if (isSel) null else ch
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) scheme.onPrimary else scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Paged Horizontal Cards Mode
                val rowsPerPage = ((bodyH.value - 62f) / cellH.value).toInt().coerceAtLeast(2)
                val perPage = (rowsPerPage * cols).coerceAtLeast(cols)
                val pages = filteredApps.chunked(perPage).ifEmpty { listOf(emptyList()) }
                val curPage = controller.activeDrawerPage.coerceIn(0, pages.size - 1)
                val pageApps = pages[curPage]

                Column(
                    modifier = Modifier.size(viewportW - 24.dp, bodyH),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (rowApps in pageApps.chunked(cols)) {
                            Row(modifier = Modifier.fillMaxWidth().height(cellH)) {
                                for (app in rowApps) {
                                    VulkanAppIconCell(
                                        controller = controller,
                                        packageName = app.packageName,
                                        activityName = app.activityName,
                                        fallbackLabel = app.label,
                                        userSerial = app.userSerial,
                                        showLabel = settings.showDrawerLabels,
                                        cellWidth = ((viewportW.value - 24f) / cols).dp,
                                        cellHeight = cellH,
                                        onClick = { controller.launchAppEntry(app) },
                                        onLongClick = { controller.openAppLongPressMenu(app) },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassActionPill(
                            label = "< Prev",
                            onClick = { controller.stepDrawerPage(-1, pages.size) },
                        )
                        Text(
                            text = "Drawer Page ${curPage + 1} / ${pages.size}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        GlassActionPill(
                            label = "Next >",
                            onClick = { controller.stepDrawerPage(1, pages.size) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Instant Universal Search Modal (Apps, Dynamic Shortcuts & 1-Tap Web Search).
 */
@Composable
fun UniversalSearchOverlay(
    controller: LauncherController,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp,
    bottomSafe: Dp = 18.dp,
) {
    val settings = controller.settings
    val scheme = MaterialTheme.colorScheme
    val q = controller.universalSearchQuery.trim()
    val matches = remember(controller.allApps, q, settings.hiddenPackages, settings.customAppLabels) {
        if (q.isEmpty()) {
            controller.allApps.filterNot { settings.hiddenPackages.contains(it.packageName) }.take(10)
        } else {
            controller.allApps.filter { app ->
                !settings.hiddenPackages.contains(app.packageName) &&
                    (controller.displayLabelFor(app.packageName, app.activityName, app.label).contains(q, ignoreCase = true) ||
                        app.packageName.contains(q, ignoreCase = true))
            }.take(15)
        }
    }

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.66f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(start = 16.dp, top = topSafe + 14.dp, end = 16.dp, bottom = bottomSafe + 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(
                    settings = settings,
                    alphaOverride = 0.92f,
                    cornerRadius = 26.dp,
                    highlightAccent = true,
                )
                .absorbOverlayTouches()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = controller.universalSearchQuery,
                    placeholder = "Search apps, tools, or web...",
                    onValueChange = { controller.universalSearchQuery = it },
                    modifier = Modifier.weight(1f),
                )
                GlassActionPill(label = "Close", selected = true, onClick = { controller.closeOverlay() })
            }

            if (q.isNotEmpty()) {
                GlassActionPill(
                    label = "Search Google for \"$q\"",
                    selected = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        controller.closeOverlay()
                        controller.repository.openWebSearch(q)
                    },
                )
            }

            val cols = 4
            val cardInnerW = (viewportW - 60.dp).coerceAtLeast(220.dp)
            val cw = (cardInnerW.value / cols).dp
            val ch = (settings.iconSizeDp + 30f).dp
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in matches.take(12).chunked(cols)) {
                    Row(modifier = Modifier.fillMaxWidth().height(ch)) {
                        for (app in row) {
                            VulkanAppIconCell(
                                controller = controller,
                                packageName = app.packageName,
                                activityName = app.activityName,
                                fallbackLabel = app.label,
                                userSerial = app.userSerial,
                                showLabel = true,
                                cellWidth = cw,
                                cellHeight = ch,
                                onClick = { controller.launchAppEntry(app) },
                                onLongClick = { controller.openAppLongPressMenu(app) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Luminous Frosted-Glass Open Folder Modal (with cover style, accent color, swipe-up primary app,
 * rename, and member management).
 */
@Composable
fun OpenFolderOverlay(
    controller: LauncherController,
    folderId: String,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp = 28.dp,
    bottomSafe: Dp = 18.dp,
) {
    val folder = controller.homeItems.filterIsInstance<HomeItem.FolderItem>()
        .firstOrNull { it.id == folderId }
    if (folder == null) {
        SideEffect { controller.closeOverlay() }
        return
    }
    val settings = controller.settings
    val scheme = MaterialTheme.colorScheme
    var editingTitle by remember(folder.id) { mutableStateOf(folder.title) }

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.64f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(start = 20.dp, top = topSafe + 28.dp, end = 20.dp, bottom = bottomSafe + 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(
                    settings = settings,
                    alphaOverride = 0.92f,
                    cornerRadius = 28.dp,
                    highlightAccent = true,
                )
                .absorbOverlayTouches()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = editingTitle,
                    placeholder = "Folder Name",
                    onValueChange = { next ->
                        editingTitle = next
                        controller.updateFolder(folder.id) { it.copy(title = next.ifBlank { "Folder" }) }
                    },
                    modifier = Modifier.weight(1f),
                )
                GlassActionPill(label = "+ Apps", onClick = { controller.openAppDrawer() })
                GlassActionPill(label = "Done", selected = true, onClick = { controller.closeOverlay() })
            }

            val cols = 4
            val innerW = (viewportW - 72.dp).coerceAtLeast(220.dp)
            val cw = (innerW.value / cols).dp
            val ch = (settings.iconSizeDp + 32f).dp

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in folder.members.chunked(cols)) {
                    Row(modifier = Modifier.fillMaxWidth().height(ch)) {
                        for (member in row) {
                            val app = controller.resolveApp(member.packageName, member.activityName, member.userSerial)
                            VulkanAppIconCell(
                                controller = controller,
                                packageName = member.packageName,
                                activityName = member.activityName,
                                userSerial = member.userSerial,
                                fallbackLabel = app?.label ?: member.packageName.substringAfterLast('.'),
                                showLabel = true,
                                cellWidth = cw,
                                cellHeight = ch,
                                onClick = {
                                    controller.closeOverlay()
                                    controller.repository.launchApp(member.packageName, member.activityName, app?.userSerial ?: 0L)
                                },
                                onLongClick = {
                                    controller.updateFolder(folder.id) { f ->
                                        val remaining = f.members.filterNot {
                                            it.packageName == member.packageName && it.activityName == member.activityName
                                        }
                                        if (remaining.isEmpty()) null else f.copy(members = remaining)
                                    }
                                    controller.showToastBanner("Removed from ${folder.title}")
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassActionPill(
                    label = "Style: ${folder.coverStyle.displayName}",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val styles = FolderCoverStyle.entries
                        val next = styles[(styles.indexOf(folder.coverStyle) + 1) % styles.size]
                        controller.updateFolder(folder.id) { it.copy(coverStyle = next) }
                    },
                )
                GlassActionPill(
                    label = if (folder.swipeUpOpensFirstApp) "Swipe Up: 1st" else "Swipe Up: Off",
                    selected = folder.swipeUpOpensFirstApp,
                    onClick = {
                        controller.updateFolder(folder.id) {
                            it.copy(swipeUpOpensFirstApp = !it.swipeUpOpensFirstApp)
                        }
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val accents = listOf(0xFF3CEAD8.toInt(), 0xFFD0BCFF.toInt(), 0xFFFF6D24.toInt(), 0xFF0A84FF.toInt(), 0xFFFF3B6B.toInt())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (argb in accents) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(Color(argb), RoundedCornerShape(17.dp))
                                .border(
                                    width = if (folder.accentArgb == argb) 2.5.dp else 1.dp,
                                    color = Color.White,
                                    shape = RoundedCornerShape(17.dp),
                                )
                                .clickable {
                                    controller.updateFolder(folder.id) { it.copy(accentArgb = argb) }
                                },
                        )
                    }
                }
                GlassActionPill(
                    label = "Delete Folder",
                    onClick = { controller.removeHomeItem(folder.id) },
                )
            }
        }
    }
}

/**
 * Long-Press App Popup showing Dynamic/Manifest Android App Shortcuts + Workspace Actions.
 */
@Composable
fun AppContextPopupOverlay(
    controller: LauncherController,
    popup: OverlayState.AppContextPopup,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp = 28.dp,
    bottomSafe: Dp = 18.dp,
) {
    val app = popup.app
    val settings = controller.settings
    val scheme = MaterialTheme.colorScheme
    val displayLabel = controller.displayLabelFor(app.packageName, app.activityName, app.label)
    val isHidden = settings.hiddenPackages.contains(app.packageName)

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.66f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(start = 20.dp, top = topSafe + 24.dp, end = 20.dp, bottom = bottomSafe + 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(
                    settings = settings,
                    alphaOverride = 0.92f,
                    cornerRadius = 26.dp,
                    highlightAccent = true,
                )
                .absorbOverlayTouches()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(text = displayLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1)
                    Text(text = app.packageName, fontSize = 11.sp, color = scheme.onSurfaceVariant, maxLines = 1)
                }
                GlassActionPill(label = "Close", selected = true, onClick = { controller.closeOverlay() })
            }

            if (popup.shortcuts.isNotEmpty()) {
                Text(text = "App Shortcuts", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                for (sc in popup.shortcuts.take(4)) {
                    GlassActionPill(
                        label = "> ${sc.label}",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            controller.closeOverlay()
                            controller.repository.launchShortcut(sc)
                        },
                    )
                }
                HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
            }

            if (popup.sourceHomeItemId == null) {
                GlassActionPill(
                    label = "+ Add to Home Screen",
                    selected = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.addAppToHomeGrid(app) },
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassActionPill(
                        label = "< Page Left",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.moveHomeItemToNextSlotOrPage(popup.sourceHomeItemId, -1) },
                    )
                    GlassActionPill(
                        label = "Page Right >",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.moveHomeItemToNextSlotOrPage(popup.sourceHomeItemId, +1) },
                    )
                }
                Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassActionPill(
                        label = "Move Up",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.moveHomeItemZ(popup.sourceHomeItemId, +1) },
                    )
                    GlassActionPill(
                        label = "Move Down",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.moveHomeItemZ(popup.sourceHomeItemId, -1) },
                    )
                }
                GlassActionPill(
                    label = "Remove from Home",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.removeHomeItem(popup.sourceHomeItemId) },
                )
            }

            if (popup.sourceDockItemId == null) {
                GlassActionPill(
                    label = "Pin to Paged Dock",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.addAppToDock(app) },
                )
            } else {
                GlassActionPill(
                    label = "Unpin from Dock",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.removeDockItem(popup.sourceDockItemId) },
                )
            }

            GlassActionPill(
                label = "Add to / Create Folder",
                modifier = Modifier.fillMaxWidth(),
                onClick = { controller.promptAddAppToFolder(app, popup.sourceHomeItemId) },
            )

            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "Edit Label",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.promptRenameApp(app) },
                )
                GlassActionPill(
                    label = if (isHidden) "Unhide App" else "Hide App",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.toggleHideApp(app.packageName) },
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "App Info",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        controller.closeOverlay()
                        controller.repository.openAppInfo(app.packageName)
                    },
                )
                if (!app.isSystemApp) {
                    GlassActionPill(
                        label = "Uninstall",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            controller.closeOverlay()
                            controller.repository.requestUninstall(app.packageName)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun FolderPickerOverlay(
    controller: LauncherController,
    picker: OverlayState.FolderPickerForApp,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp = 28.dp,
    bottomSafe: Dp = 18.dp,
) {
    var newFolderName by remember { mutableStateOf("Essentials") }
    val existingFolders = controller.homeItems.filterIsInstance<HomeItem.FolderItem>()

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.66f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(start = 24.dp, top = topSafe + 20.dp, end = 24.dp, bottom = bottomSafe + 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(controller.settings, alphaOverride = 0.92f, cornerRadius = 26.dp, highlightAccent = true)
                .absorbOverlayTouches()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Place ${picker.app.label} in Folder",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            for (folder in existingFolders.take(5)) {
                GlassActionPill(
                    label = "${folder.title} (${folder.members.size} apps | Page ${folder.page + 1})",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        controller.addAppToExistingFolder(folder.id, picker.app, picker.sourceHomeItemId)
                    },
                )
            }
            TextField(
                value = newFolderName,
                placeholder = "New Folder Title",
                onValueChange = { newFolderName = it },
            )
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "Cancel",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.closeOverlay() },
                )
                GlassActionPill(
                    label = "Create Folder",
                    selected = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        controller.createNewFolderWithApp(newFolderName, picker.app, picker.sourceHomeItemId)
                    },
                )
            }
        }
    }
}

@Composable
fun RenameAppOverlay(
    controller: LauncherController,
    dialog: OverlayState.RenameAppDialog,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp = 28.dp,
    bottomSafe: Dp = 18.dp,
) {
    var text by remember(dialog.app.componentKey) { mutableStateOf(dialog.currentLabel) }
    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.66f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(start = 24.dp, top = topSafe + 20.dp, end = 24.dp, bottom = bottomSafe + 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(controller.settings, alphaOverride = 0.92f, cornerRadius = 24.dp, highlightAccent = true)
                .absorbOverlayTouches()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "Custom App Label", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            TextField(value = text, placeholder = dialog.app.label, onValueChange = { text = it })
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "Reset Default",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.saveCustomAppLabel(dialog.app, dialog.app.label) },
                )
                GlassActionPill(
                    label = "Save Label",
                    selected = true,
                    modifier = Modifier.weight(1f),
                    onClick = { controller.saveCustomAppLabel(dialog.app, text) },
                )
            }
        }
    }
}

@Composable
fun HomeOptionsOverlay(
    controller: LauncherController,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp = 28.dp,
    bottomSafe: Dp = 18.dp,
) {
    val settings = controller.settings
    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.62f))
            .absorbOverlayTouches(onDismiss = { controller.closeOverlay() })
            .padding(
                start = 20.dp,
                top = topSafe + 16.dp,
                end = 20.dp,
                bottom = bottomSafe + 20.dp,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .luminousGlassSurface(settings, alphaOverride = 0.92f, cornerRadius = 28.dp, highlightAccent = true)
                .absorbOverlayTouches()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Home Options | Page ${controller.activeHomePage + 1} of ${settings.pageCount}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                GlassActionPill(
                    label = "Close",
                    onClick = { controller.closeOverlay() },
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "Widgets",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.openWidgetPicker() },
                )
                GlassActionPill(
                    label = "Wallpaper",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        controller.closeOverlay()
                        controller.repository.openWallpaperPicker()
                    },
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "Shaders & Glass",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.openSettings(0) },
                )
                GlassActionPill(
                    label = "Transitions",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.openSettings(1) },
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = if (settings.freeformPlacement) "Move: Freeform" else "Move: Grid Snap",
                    selected = settings.freeformPlacement,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val next = !settings.freeformPlacement
                        controller.updateSettings { it.copy(freeformPlacement = next) }
                        controller.showToastBanner(
                            if (next) "Freeform Placement ON - Drag anywhere" else "Grid Snap Placement ON",
                        )
                    },
                )
                GlassActionPill(
                    label = "FX: ${settings.globalShader.displayName}",
                    selected = settings.globalShader != GlobalShaderMode.None,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val modes = GlobalShaderMode.entries
                        val next = modes[(modes.indexOf(settings.globalShader) + 1) % modes.size]
                        controller.updateSettings { it.withGlobalShaderMode(next) }
                    },
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassActionPill(
                    label = "+ Add Page",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val nextCount = (settings.pageCount + 1).coerceAtMost(9)
                        controller.updateSettings { it.copy(pageCount = nextCount) }
                        controller.animateToHomePage(nextCount - 1)
                        controller.closeOverlay()
                    },
                )
                GlassActionPill(
                    label = "Set Default Page",
                    selected = (settings.defaultHomePage == controller.activeHomePage),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        controller.updateSettings { it.copy(defaultHomePage = controller.activeHomePage) }
                        controller.showToastBanner("Page ${controller.activeHomePage + 1} set as Default Home")
                        controller.closeOverlay()
                    },
                )
            }
            GlassActionPill(
                label = "Iguanodon Launcher Settings",
                selected = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { controller.openSettings(0) },
            )
        }
    }
}

@Composable
fun WidgetPickerOverlay(
    controller: LauncherController,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp,
    bottomSafe: Dp,
) {
    var query by remember { mutableStateOf("") }
    var expandedPackages by remember { mutableStateOf(setOf<String>()) }
    val scheme = MaterialTheme.colorScheme
    val shape = controller.settings.iconShape

    val totalAppCount = remember(controller.widgetCatalog) {
        controller.widgetCatalog.map { it.providerPackage }.distinct().size
    }
    val groupedApps = remember(controller.widgetCatalog, query) {
        filterAndGroupWidgetCatalog(controller.widgetCatalog, query)
    }
    val isSearching = query.isNotBlank()

    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(Color.Black.copy(alpha = 0.80f))
            .absorbOverlayTouches()
            .padding(start = 14.dp, top = topSafe + 10.dp, end = 14.dp, bottom = bottomSafe + 10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .luminousGlassSurface(controller.settings, alphaOverride = 0.92f, cornerRadius = 26.dp, highlightAccent = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = query,
                    placeholder = "Search $totalAppCount apps (${controller.widgetCatalog.size} widgets)...",
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                )
                if (query.isNotEmpty()) {
                    GlassActionPill(
                        label = "Clear",
                        onClick = { query = "" },
                    )
                }
                GlassActionPill(label = "Close", selected = true, onClick = { controller.closeOverlay() })
            }

            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (groupedApps.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isSearching) "No widgets matching \"$query\"" else "No Home Screen widgets installed",
                            fontSize = 14.sp,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                } else {
                    val listW = viewportW - 56.dp
                    val entries = buildList {
                        for (g in groupedApps) {
                            add(g to null)
                            if (isSearching || expandedPackages.contains(g.packageName)) {
                                for (w in g.widgets) add(g to w)
                            }
                        }
                    }
                    WindowedScrollColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        width = listW,
                        visibleHeight = viewportH,
                        itemCount = entries.size,
                        itemStride = 64.dp,
                    ) { entryIndex ->
                        val group = entries[entryIndex].first
                        val item = entries[entryIndex].second
                        Box(modifier = Modifier.width(listW).height(64.dp)) {
                        if (item == null) {
                        val isExpanded = isSearching || expandedPackages.contains(group.packageName)
                        val matchingApp = controller.resolveApp(group.packageName, "")
                        val iconBmp = controller.getIconBitmap(
                            group.packageName,
                            matchingApp?.activityName ?: "",
                            group.appName,
                        )
                        val countWord = if (group.widgets.size == 1) "1 widget" else "${group.widgets.size} widgets"

                        // App Group Header Row (tap to expand/collapse widgets for this App)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    scheme.surfaceVariant.copy(alpha = if (isExpanded) 0.52f else 0.34f),
                                    RoundedCornerShape(16.dp),
                                )
                                .border(
                                    width = if (isExpanded) 1.3.dp else 0.8.dp,
                                    color = if (isExpanded) scheme.primary.copy(alpha = 0.65f) else scheme.outline.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    if (!isSearching) {
                                        expandedPackages = if (expandedPackages.contains(group.packageName)) {
                                            expandedPackages - group.packageName
                                        } else {
                                            expandedPackages + group.packageName
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RgbaImage(
                                width = iconBmp.width,
                                height = iconBmp.height,
                                rgbaBytes = iconBmp.rgbaBytes,
                                contentKey = iconBmp.key,
                                cornerRadius = (38f * shape.radiusRatio).dp,
                                shapeExponentP = shape.exponentP,
                                sheenIntensity = 0.14f,
                                modifier = Modifier.size(38.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                Text(
                                    text = group.appName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                )
                                Text(
                                    text = countWord,
                                    fontSize = 11.sp,
                                    color = scheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = if (isExpanded) "Hide ^" else "Show v",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isExpanded) scheme.primary else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }

                        } else {
                                val subtitle = if (item.description.isNotBlank()) {
                                    "${item.targetSpanX}x${item.targetSpanY} cells | ${truncateLabel(item.description, 34)}"
                                } else {
                                    "${item.targetSpanX}x${item.targetSpanY} cells | ${group.appName}"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp)
                                        .height(58.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(scheme.surface.copy(alpha = 0.48f), RoundedCornerShape(14.dp))
                                        .border(0.8.dp, scheme.outline.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                        .clickable { controller.requestPlaceWidget(item) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                        Text(
                                            text = item.label,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = subtitle,
                                            fontSize = 11.sp,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    GlassActionPill(
                                        label = "Place",
                                        selected = true,
                                        onClick = { controller.requestPlaceWidget(item) },
                                    )
                                }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WidgetResizerFloatingBar(
    controller: LauncherController,
    widgetItemId: String,
) {
    val widget = controller.homeItems.filterIsInstance<HomeItem.WidgetItem>()
        .firstOrNull { it.id == widgetItemId }
    if (widget == null) {
        SideEffect { controller.closeOverlay() }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .luminousGlassSurface(controller.settings, alphaOverride = 0.92f, cornerRadius = 22.dp, highlightAccent = true)
            .absorbOverlayTouches()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(46.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = "Resize ${truncateLabel(widget.label, 22)}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "Drag the corner handles to resize | Drag the widget to move",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            GlassActionPill(label = "Done", selected = true, onClick = { controller.closeOverlay() })
        }
        Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassActionPill(label = "W -", modifier = Modifier.weight(1f), onClick = { controller.resizeWidget(widget.id, -1, 0) })
            GlassActionPill(label = "W +", modifier = Modifier.weight(1f), onClick = { controller.resizeWidget(widget.id, +1, 0) })
            GlassActionPill(label = "H -", modifier = Modifier.weight(1f), onClick = { controller.resizeWidget(widget.id, 0, -1) })
            GlassActionPill(label = "H +", modifier = Modifier.weight(1f), onClick = { controller.resizeWidget(widget.id, 0, +1) })
            GlassActionPill(label = "Delete", onClick = { controller.removeHomeItem(widget.id) })
        }
        Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassActionPill(label = "Move Up", modifier = Modifier.weight(1f), onClick = { controller.moveHomeItemZ(widget.id, +1) })
            GlassActionPill(label = "Move Down", modifier = Modifier.weight(1f), onClick = { controller.moveHomeItemZ(widget.id, -1) })
        }
    }
}

/**
 * Inline HSV colour picker for the Custom Jellyfish colour: live preview + hex, a quick hue palette,
 * and 120Hz draggable Hue / Saturation / Brightness sliders.
 */
@Composable
fun JellyfishCustomColorPicker(
    argb: Int,
    onColorChange: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val hsv = argbToHsv(argb)
    // Remember hue separately so it survives fully desaturated / black colours (where hue is undefined)
    var hue by remember { mutableStateOf(hsv[0]) }
    val sat = hsv[1]
    val value = hsv[2]
    fun emit(h: Float, s: Float, v: Float) = onColorChange(hsvToArgb(h, s, v))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
            .border(1.dp, Color(argb).copy(alpha = 0.85f), RoundedCornerShape(18.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(argb), RoundedCornerShape(22.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(22.dp)),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text("Custom Jellyfish Colour", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1)
                Text(formatArgbHex(argb), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary, maxLines = 1)
            }
            GlassActionPill(label = "Done", selected = true, onClick = onDone)
        }

        // Quick hue palette (full-saturation swatches + white)
        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val quickHues = listOf(0f, 25f, 45f, 90f, 150f, 185f, 210f, 245f, 275f, 310f, 335f)
            for (qh in quickHues) {
                val qArgb = hsvToArgb(qh, 0.85f, 1f)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(qArgb), RoundedCornerShape(13.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                        .clickable {
                            hue = qh
                            emit(qh, 0.85f, 1f)
                        },
                )
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFFEAF6FF.toInt()), RoundedCornerShape(13.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                    .clickable { emit(hue, 0.08f, 1f) },
            )
        }

        SettingSliderRow(
            title = "Hue",
            valueText = "${hue.roundToInt()} deg",
            value = hue,
            minValue = 0f,
            maxValue = 359f,
            step = 1f,
            onValueChange = { h ->
                hue = h
                emit(h, if (sat < 0.05f) 0.85f else sat, if (value < 0.05f) 1f else value)
            },
        )
        SettingSliderRow(
            title = "Saturation",
            valueText = "${(sat * 100).roundToInt()}%",
            value = sat,
            minValue = 0f,
            maxValue = 1f,
            step = 0.01f,
            onValueChange = { s -> emit(hue, s, value) },
        )
        SettingSliderRow(
            title = "Brightness",
            valueText = "${(value * 100).roundToInt()}%",
            value = value,
            minValue = 0.15f,
            maxValue = 1f,
            step = 0.01f,
            onValueChange = { v -> emit(hue, sat, v) },
        )
    }
}

/**
 * Full 5-Tab Launcher Settings & Live Vulkan Luminosity Studio.
 */
@Composable
fun LauncherSettingsStudioOverlay(
    controller: LauncherController,
    activeTabIdx: Int,
    viewportW: Dp,
    viewportH: Dp,
    topSafe: Dp,
    bottomSafe: Dp,
) {
    val settings = controller.settings
    val scheme = MaterialTheme.colorScheme
    val tabs = SettingsTab.entries
    val selectedTab = tabs[activeTabIdx.coerceIn(0, tabs.size - 1)]
    var showJellyColorPicker by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalLauncherBorderGlowDistance provides settings.borderGlowDistance,
        LocalLauncherBorderGlowIntensity provides settings.glowIntensity,
        LocalLauncherBorderGlowBrightness provides settings.borderGlowBrightness,
    ) {
    Box(
        modifier = Modifier
            .size(viewportW, viewportH)
            .background(scheme.background.copy(alpha = 0.92f))
            .frostedGlass(blurRadius = 30f)
            .absorbOverlayTouches()
            .padding(start = 14.dp, top = topSafe + 8.dp, end = 14.dp, bottom = bottomSafe + 10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .luminousGlassSurface(settings, alphaOverride = 0.76f, cornerRadius = 22.dp, highlightAccent = true)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Iguanodon Launcher v1",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                GlassActionPill(label = "Close", selected = true, onClick = { controller.closeOverlay() })
            }

            // 5 Settings Section Tabs
            HorizontalOptionPills(
                items = tabs,
                selectedItem = selectedTab,
                labelOf = { it.title },
                onSelect = { tab -> controller.openSettings(tabs.indexOf(tab)) },
            )

            // Scrollable Settings Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (selectedTab) {
                    SettingsTab.Visuals -> {
                        Text("Global Atmospheric Screen Shader", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = GlobalShaderMode.entries,
                            selectedItem = settings.globalShader,
                            labelOf = { it.displayName },
                            onSelect = { gs -> controller.updateSettings { it.withGlobalShaderMode(gs) } },
                        )
                        Text(
                            text = settings.globalShader.subtitle,
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        SettingSliderRow(
                            title = settings.globalShader.scaleLabel,
                            valueText = settings.globalShader.formatScaleValue((settings.globalShaderScale * 100).roundToInt()),
                            value = settings.globalShaderScale,
                            minValue = 0.50f,
                            maxValue = 1.70f,
                            step = 0.05f,
                            onValueChange = { nextScale ->
                                controller.updateSettings { it.withGlobalShaderParams(scale = nextScale) }
                            },
                        )
                        SettingSliderRow(
                            title = "Global Shader Intensity",
                            valueText = "${(settings.globalShaderIntensity * 100).roundToInt()}%",
                            value = settings.globalShaderIntensity,
                            minValue = 0.15f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { nextInt ->
                                controller.updateSettings { it.withGlobalShaderParams(intensity = nextInt) }
                            },
                        )
                        SettingSliderRow(
                            title = settings.globalShader.densityLabel,
                            valueText = settings.globalShader.formatDensityValue((settings.globalShaderDensity * 100).roundToInt()),
                            value = settings.globalShaderDensity,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { nextDens ->
                                controller.updateSettings { it.withGlobalShaderParams(density = nextDens) }
                            },
                        )
                        SettingSliderRow(
                            title = settings.globalShader.irregularityLabel,
                            valueText = settings.globalShader.formatIrregularityValue((settings.globalShaderIrregularity * 100).roundToInt()),
                            value = settings.globalShaderIrregularity,
                            minValue = 0.00f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { nextIrreg ->
                                controller.updateSettings { it.withGlobalShaderParams(irregularity = nextIrreg) }
                            },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        Text("Wallpaper Transparency & Vulkan Backdrops", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = BackdropMode.entries,
                            selectedItem = settings.backdropMode,
                            labelOf = { it.displayName },
                            onSelect = { mode -> controller.updateSettings { it.copy(backdropMode = mode) } },
                        )

                        SettingToggleRow(
                            title = "Jellyfish on Existing Wallpaper (Underneath)",
                            subtitle = "Soft drifting bioluminescent circle lights over your wallpaper, underneath icons",
                            checked = settings.wallpaperJellyfishEnabled,
                            onToggle = { enabled ->
                                controller.updateSettings { st ->
                                    val nextBackdrop = if (enabled && st.backdropMode == BackdropMode.ElectricJellyfish) {
                                        BackdropMode.SystemWallpaperGlass
                                    } else {
                                        st.backdropMode
                                    }
                                    st.copy(
                                        wallpaperJellyfishEnabled = enabled,
                                        backdropMode = nextBackdrop,
                                    )
                                }
                            },
                        )

                        val isCustomJelly = settings.jellyfishColorPreset == JellyfishColorPreset.Custom
                        Text(
                            text = if (isCustomJelly) {
                                "Jellyfish Colour (Custom ${formatArgbHex(settings.jellyfishCustomArgb)})"
                            } else {
                                "Jellyfish Colour (${settings.jellyfishColorPreset.displayName})"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                        )
                        fun selectJellyPreset(preset: JellyfishColorPreset) {
                            if (preset == JellyfishColorPreset.Custom) {
                                // Tapping Custom opens (or toggles) the colour picker
                                showJellyColorPicker = if (isCustomJelly) !showJellyColorPicker else true
                            } else {
                                showJellyColorPicker = false
                            }
                            controller.updateSettings { it.copy(jellyfishColorPreset = preset) }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (preset in JellyfishColorPreset.entries) {
                                val isSel = settings.jellyfishColorPreset == preset
                                val swatchArgb = if (preset == JellyfishColorPreset.Custom) settings.jellyfishCustomArgb else preset.primaryArgb
                                var swatchMod = Modifier
                                    .size(if (isSel) 34.dp else 30.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(swatchArgb), RoundedCornerShape(18.dp))
                                    .border(
                                        width = if (isSel) 2.6.dp else 1.1.dp,
                                        color = if (isSel) Color.White else Color.White.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                if (preset.rainbowCycle) {
                                    swatchMod = swatchMod.colorCyclingGlowbar(cycleSpeedHz = 0.12f, bloomRadiusPx = 6f)
                                }
                                Box(
                                    modifier = swatchMod.clickable { selectJellyPreset(preset) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (preset == JellyfishColorPreset.Custom) {
                                        Text(
                                            text = "+",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                        )
                                    } else if (isSel) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color.White, RoundedCornerShape(6.dp))
                                                .border(1.dp, Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp)),
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalOptionPills(
                            items = JellyfishColorPreset.entries,
                            selectedItem = settings.jellyfishColorPreset,
                            labelOf = { it.displayName },
                            onSelect = { preset -> selectJellyPreset(preset) },
                        )
                        if (isCustomJelly && showJellyColorPicker) {
                            JellyfishCustomColorPicker(
                                argb = settings.jellyfishCustomArgb,
                                onColorChange = { next ->
                                    controller.updateSettings { it.copy(jellyfishCustomArgb = next) }
                                },
                                onDone = { showJellyColorPicker = false },
                            )
                        }
                        if (settings.wallpaperJellyfishEnabled) {
                            SettingStepperRow(
                                title = "Wallpaper Jellyfish Intensity",
                                valueText = "${(settings.wallpaperJellyfishIntensity * 100).roundToInt()}%",
                                onDecrement = {
                                    controller.updateSettings {
                                        it.copy(wallpaperJellyfishIntensity = (it.wallpaperJellyfishIntensity - 0.10f).coerceIn(0.15f, 1.0f))
                                    }
                                },
                                onIncrement = {
                                    controller.updateSettings {
                                        it.copy(wallpaperJellyfishIntensity = (it.wallpaperJellyfishIntensity + 0.10f).coerceIn(0.15f, 1.0f))
                                    }
                                },
                            )
                        }

                        SettingStepperRow(
                            title = "Glass Surface Transparency",
                            valueText = "${(settings.surfaceGlassAlpha * 100).roundToInt()}% Opacity (${100 - (settings.surfaceGlassAlpha * 100).roundToInt()}% Translucent)",
                            onDecrement = {
                                controller.updateSettings { it.copy(surfaceGlassAlpha = (it.surfaceGlassAlpha - 0.06f).coerceIn(0.06f, 0.94f)) }
                            },
                            onIncrement = {
                                controller.updateSettings { it.copy(surfaceGlassAlpha = (it.surfaceGlassAlpha + 0.06f).coerceIn(0.06f, 0.94f)) }
                            },
                        )

                        SettingStepperRow(
                            title = "Luminosity & Specular Refraction",
                            valueText = "${(settings.luminosityIntensity * 100).roundToInt()}% Luminosity",
                            onDecrement = {
                                controller.updateSettings { it.copy(luminosityIntensity = (it.luminosityIntensity - 0.08f).coerceIn(0f, 1f)) }
                            },
                            onIncrement = {
                                controller.updateSettings { it.copy(luminosityIntensity = (it.luminosityIntensity + 0.08f).coerceIn(0f, 1f)) }
                            },
                        )

                        Text("Volumetric Border Glow Shader", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = BorderGlowMode.entries,
                            selectedItem = settings.borderGlowMode,
                            labelOf = { it.displayName },
                            onSelect = { b -> controller.updateSettings { it.withBorderGlowMode(b) } },
                        )

                        SettingSliderRow(
                            title = "Border Glow Intensity",
                            valueText = "${(settings.glowIntensity * 100).roundToInt()}%",
                            value = settings.glowIntensity,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withGlowIntensity(v) } },
                        )
                        SettingSliderRow(
                            title = "Border Glow Distance",
                            valueText = "${(settings.borderGlowDistance * 100).roundToInt()}%",
                            value = settings.borderGlowDistance,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withBorderGlowDistance(v) } },
                        )
                        SettingSliderRow(
                            title = "Border Glow Brightness",
                            valueText = "${(settings.borderGlowBrightness * 100).roundToInt()}%",
                            value = settings.borderGlowBrightness,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withBorderGlowBrightness(v) } },
                        )

                        Text("Iguanodon Theme Family & Polarity", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = IguanodonThemeId.entries,
                            selectedItem = resolveIguanodonThemeId(settings.themeIdName),
                            labelOf = { it.name },
                            onSelect = { th -> controller.updateSettings { it.copy(themeIdName = th.name) } },
                        )
                        SettingToggleRow(
                            title = "Dark Mode Polarity",
                            subtitle = "Automatically syncs Pixel 11 status & nav bar icon contrast",
                            checked = settings.darkMode,
                            onToggle = { dark -> controller.updateSettings { it.copy(darkMode = dark) } },
                        )

                        Text("GPU SDF Icon Shape (Polygons & Superellipses)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = IconShapePreset.entries,
                            selectedItem = settings.iconShape,
                            labelOf = { it.displayName },
                            onSelect = { sh -> controller.updateSettings { it.copy(iconShape = sh) } },
                        )

                        Text("Icon Shader Effect (Smoke, Ember, Candle, Frost)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = IconEffectPreset.entries,
                            selectedItem = settings.iconEffect,
                            labelOf = { it.displayName },
                            onSelect = { fx -> controller.updateSettings { it.withIconEffect(fx) } },
                        )
                        SettingSliderRow(
                            title = "Icon Shader Intensity",
                            valueText = "${(settings.iconEffectIntensity * 100).roundToInt()}%",
                            value = settings.iconEffectIntensity,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withIconEffectIntensity(v) } },
                        )
                        SettingSliderRow(
                            title = "Icon Shader Distance",
                            valueText = "${(settings.iconEffectDistance * 100).roundToInt()}%",
                            value = settings.iconEffectDistance,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withIconEffectDistance(v) } },
                        )
                        SettingSliderRow(
                            title = "Icon Shader Brightness",
                            valueText = "${(settings.iconEffectBrightness * 100).roundToInt()}%",
                            value = settings.iconEffectBrightness,
                            minValue = 0.10f,
                            maxValue = 1.00f,
                            step = 0.05f,
                            onValueChange = { v -> controller.updateSettings { it.withIconEffectBrightness(v) } },
                        )

                        Text("Installed Icon Packs", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        val packOptions = listOf<String?>(null) + controller.installedIconPacks.map { it.packageName }
                        HorizontalOptionPills(
                            items = packOptions,
                            selectedItem = settings.selectedIconPackPackage,
                            labelOf = { pkg ->
                                if (pkg == null) "System Adaptive Icons"
                                else controller.installedIconPacks.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            },
                            onSelect = { pkg -> controller.updateSettings { it.copy(selectedIconPackPackage = pkg) } },
                        )

                        val iconDpInt = settings.iconSizeDp.roundToInt()
                        val iconValText = when {
                            iconDpInt >= 108 -> "$iconDpInt dp (Max Fill)"
                            iconDpInt >= 84 -> "$iconDpInt dp (XL Fill)"
                            else -> "$iconDpInt dp"
                        }
                        SettingSliderRow(
                            title = "Icon Size (Fill Space)",
                            valueText = iconValText,
                            value = settings.iconSizeDp,
                            minValue = 40f,
                            maxValue = 112f,
                            step = 2f,
                            onValueChange = { nextSz ->
                                controller.updateSettings { it.copy(iconSizeDp = nextSz.coerceIn(40f, 112f)) }
                            },
                        )
                        SettingToggleRow(
                            title = "Dock Glass Border & Background",
                            subtitle = "Turn off for a borderless edge-to-edge dock so icons fill the screen",
                            checked = settings.dockShowBorder,
                            onToggle = { v -> controller.updateSettings { it.copy(dockShowBorder = v) } },
                        )
                    }

                    SettingsTab.HomeAndDock -> {
                        Text("Freeform Drag & Desktop Placement", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        SettingToggleRow(
                            title = "Freeform Icon & Widget Placement",
                            subtitle = "Hold & drag icons, folders, and widgets freely anywhere without grid lock",
                            checked = settings.freeformPlacement,
                            onToggle = { free -> controller.updateSettings { it.copy(freeformPlacement = free) } },
                        )
                        GlassActionPill(
                            label = "Align All Home Items to ${settings.homeCols}x${settings.homeRows} Grid",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { controller.snapAllHomeItemsToGrid() },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        Text("Screen-Changing Animation", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = ScreenTransitionEffect.entries,
                            selectedItem = settings.screenTransition,
                            labelOf = { it.displayName },
                            onSelect = { fx -> controller.updateSettings { it.copy(screenTransition = fx) } },
                        )
                        Text(
                            text = settings.screenTransition.subtitle,
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        GlassActionPill(
                            label = "Preview \"${settings.screenTransition.displayName}\" Live on Home",
                            selected = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { controller.previewScreenTransitionNow() },
                        )

                        Text("Wallpaper Scrolling (Parallax)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = WallpaperScrollMode.entries,
                            selectedItem = settings.wallpaperScrollMode,
                            labelOf = { it.displayName },
                            onSelect = { wm -> controller.updateSettings { it.copy(wallpaperScrollMode = wm) } },
                        )

                        SettingStepperRow(
                            title = "Transition Animation Speed",
                            valueText = "${(settings.animationSpeedMultiplier * 100).roundToInt()}%",
                            onDecrement = {
                                controller.updateSettings { it.copy(animationSpeedMultiplier = (it.animationSpeedMultiplier - 0.25f).coerceIn(0.5f, 2.25f)) }
                            },
                            onIncrement = {
                                controller.updateSettings { it.copy(animationSpeedMultiplier = (it.animationSpeedMultiplier + 0.25f).coerceIn(0.5f, 2.25f)) }
                            },
                        )

                        SettingStepperRow(
                            title = "Home Desktop Pages",
                            valueText = "${settings.pageCount} Pages (Default: Page ${settings.defaultHomePage + 1})",
                            onDecrement = { controller.updateSettings { it.copy(pageCount = (it.pageCount - 1).coerceIn(1, 9)) } },
                            onIncrement = { controller.updateSettings { it.copy(pageCount = (it.pageCount + 1).coerceIn(1, 9)) } },
                        )
                        SettingStepperRow(
                            title = "Home Grid Columns",
                            valueText = "${settings.homeCols} Columns",
                            onDecrement = { controller.updateSettings { it.copy(homeCols = (it.homeCols - 1).coerceIn(3, 7)) } },
                            onIncrement = { controller.updateSettings { it.copy(homeCols = (it.homeCols + 1).coerceIn(3, 7)) } },
                        )
                        SettingStepperRow(
                            title = "Home Grid Rows",
                            valueText = "${settings.homeRows} Rows",
                            onDecrement = { controller.updateSettings { it.copy(homeRows = (it.homeRows - 1).coerceIn(4, 8)) } },
                            onIncrement = { controller.updateSettings { it.copy(homeRows = (it.homeRows + 1).coerceIn(4, 8)) } },
                        )
                        val homeIconInt = settings.iconSizeDp.roundToInt()
                        SettingSliderRow(
                            title = "Icon Size (Fill Space)",
                            valueText = if (homeIconInt >= 108) "$homeIconInt dp (Max Fill)" else "$homeIconInt dp",
                            value = settings.iconSizeDp,
                            minValue = 40f,
                            maxValue = 112f,
                            step = 2f,
                            onValueChange = { nextSz ->
                                controller.updateSettings { it.copy(iconSizeDp = nextSz.coerceIn(40f, 112f)) }
                            },
                        )
                        SettingToggleRow(
                            title = "Show Home Icon Labels",
                            checked = settings.showHomeLabels,
                            onToggle = { v -> controller.updateSettings { it.copy(showHomeLabels = v) } },
                        )
                        SettingToggleRow(
                            title = "Show Search on Home Button",
                            subtitle = "Open \"Search apps, tools, or web...\" dialog when pressing Home",
                            checked = settings.showSearchOnHomeButton,
                            onToggle = { v -> controller.updateSettings { it.copy(showSearchOnHomeButton = v) } },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        Text("Paged Refractive Glass Dock", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        SettingToggleRow(
                            title = "Enable Dock",
                            checked = settings.dockEnabled,
                            onToggle = { v -> controller.updateSettings { it.copy(dockEnabled = v) } },
                        )
                        SettingToggleRow(
                            title = "Dock Glass Border & Background",
                            subtitle = "Turn off for a borderless edge-to-edge dock so icons fill the screen",
                            checked = settings.dockShowBorder,
                            onToggle = { v -> controller.updateSettings { it.copy(dockShowBorder = v) } },
                        )
                        SettingStepperRow(
                            title = "Dock Icons per Page",
                            valueText = "${settings.dockSlots} Icons",
                            onDecrement = { controller.updateSettings { it.copy(dockSlots = (it.dockSlots - 1).coerceIn(3, 7)) } },
                            onIncrement = { controller.updateSettings { it.copy(dockSlots = (it.dockSlots + 1).coerceIn(3, 7)) } },
                        )
                        SettingStepperRow(
                            title = "Dock Pages",
                            valueText = "${settings.dockPages} Pages",
                            onDecrement = { controller.updateSettings { it.copy(dockPages = (it.dockPages - 1).coerceIn(1, 4)) } },
                            onIncrement = { controller.updateSettings { it.copy(dockPages = (it.dockPages + 1).coerceIn(1, 4)) } },
                        )
                        if (settings.dockShowBorder) {
                            SettingStepperRow(
                                title = "Dock Glass Opacity",
                                valueText = "${(settings.dockGlassAlpha * 100).roundToInt()}%",
                                onDecrement = { controller.updateSettings { it.copy(dockGlassAlpha = (it.dockGlassAlpha - 0.06f).coerceIn(0.06f, 0.94f)) } },
                                onIncrement = { controller.updateSettings { it.copy(dockGlassAlpha = (it.dockGlassAlpha + 0.06f).coerceIn(0.06f, 0.94f)) } },
                            )
                        }
                    }

                    SettingsTab.DrawerAndFolders -> {
                        Text("App Drawer Layout & Transparency", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = DrawerStyle.entries,
                            selectedItem = settings.drawerStyle,
                            labelOf = { it.displayName },
                            onSelect = { st -> controller.updateSettings { it.copy(drawerStyle = st) } },
                        )
                        SettingStepperRow(
                            title = "Drawer Scrim Opacity",
                            valueText = "${(settings.drawerScrimAlpha * 100).roundToInt()}%",
                            onDecrement = { controller.updateSettings { it.copy(drawerScrimAlpha = (it.drawerScrimAlpha - 0.06f).coerceIn(0.45f, 0.96f)) } },
                            onIncrement = { controller.updateSettings { it.copy(drawerScrimAlpha = (it.drawerScrimAlpha + 0.06f).coerceIn(0.45f, 0.96f)) } },
                        )
                        SettingStepperRow(
                            title = "Drawer Grid Columns",
                            valueText = "${settings.drawerCols} Columns",
                            onDecrement = { controller.updateSettings { it.copy(drawerCols = (it.drawerCols - 1).coerceIn(3, 7)) } },
                            onIncrement = { controller.updateSettings { it.copy(drawerCols = (it.drawerCols + 1).coerceIn(3, 7)) } },
                        )
                        SettingToggleRow(
                            title = "Show Drawer Category Tabs",
                            subtitle = "All, Social, Work, Media, Games, Tools & Hidden",
                            checked = settings.showDrawerCategories,
                            onToggle = { v -> controller.updateSettings { it.copy(showDrawerCategories = v) } },
                        )
                        SettingToggleRow(
                            title = "Show A-Z Fast-Scroll Rail",
                            checked = settings.showAzFastScroll,
                            onToggle = { v -> controller.updateSettings { it.copy(showAzFastScroll = v) } },
                        )
                        SettingToggleRow(
                            title = "Show Drawer App Labels",
                            checked = settings.showDrawerLabels,
                            onToggle = { v -> controller.updateSettings { it.copy(showDrawerLabels = v) } },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        Text("Default Folder Style & Hidden Apps", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        HorizontalOptionPills(
                            items = FolderCoverStyle.entries,
                            selectedItem = settings.folderCoverStyle,
                            labelOf = { it.displayName },
                            onSelect = { fc -> controller.updateSettings { it.copy(folderCoverStyle = fc) } },
                        )
                        if (settings.hiddenPackages.isNotEmpty()) {
                            GlassActionPill(
                                label = "Unhide All ${settings.hiddenPackages.size} Hidden Apps",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    controller.updateSettings { it.copy(hiddenPackages = emptySet()) }
                                    controller.showToastBanner("Unhid all apps")
                                },
                            )
                        }
                    }

                    SettingsTab.GesturesAndBadges -> {
                        Text("Default Home Launcher Role", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        GlassActionPill(
                            label = if (controller.isDefaultHome) "[OK] Iguanodon is Default Home Launcher" else "Set Iguanodon as Default Home Launcher",
                            selected = !controller.isDefaultHome,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { controller.requestDefaultHomePrompt() },
                        )

                        Text("Unread Notification Badges", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        GlassActionPill(
                            label = if (controller.notificationAccessGranted) {
                                "[OK] Notification Badge Listener Connected"
                            } else {
                                "Grant Notification Access for Unread Badges"
                            },
                            selected = !controller.notificationAccessGranted,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { controller.repository.openNotificationListenerSettings() },
                        )
                        SettingToggleRow(
                            title = "Show Notification Badges on Icons & Folders",
                            checked = settings.badgesEnabled,
                            onToggle = { v -> controller.updateSettings { it.copy(badgesEnabled = v) } },
                        )
                        SettingToggleRow(
                            title = "Numeric Count Badges (vs Minimal Dot)",
                            checked = settings.numericBadges,
                            onToggle = { v -> controller.updateSettings { it.copy(numericBadges = v) } },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        SettingToggleRow(
                            title = "Show Search on Home Button",
                            subtitle = "Open \"Search apps, tools, or web...\" dialog when pressing Home",
                            checked = settings.showSearchOnHomeButton,
                            onToggle = { v -> controller.updateSettings { it.copy(showSearchOnHomeButton = v) } },
                        )
                        Text("Gesture Bindings (Tap to Cycle Action)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        val actions = GestureAction.entries
                        for (gType in GestureType.entries) {
                            val current = settings.gestureBindings[gType] ?: GestureAction.None
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(scheme.surfaceVariant.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
                                    .clickable {
                                        val nextAct = actions[(actions.indexOf(current) + 1) % actions.size]
                                        controller.updateSettings { st ->
                                            st.copy(gestureBindings = st.gestureBindings + (gType to nextAct))
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                    Text(text = gType.displayName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
                                    Text(text = current.displayName, fontSize = 12.sp, color = scheme.primary, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                GlassActionPill(
                                    label = "Cycle >",
                                    onClick = {
                                        val nextAct = actions[(actions.indexOf(current) + 1) % actions.size]
                                        controller.updateSettings { st ->
                                            st.copy(gestureBindings = st.gestureBindings + (gType to nextAct))
                                        }
                                    },
                                )
                            }
                        }
                    }

                    SettingsTab.PowerAndBackup -> {
                        SettingToggleRow(
                            title = "120Hz High-Refresh LTPO Interactive Rendering",
                            subtitle = "Full 120 FPS during page transitions, flings & gestures",
                            checked = settings.highRefresh120Hz,
                            onToggle = { v -> controller.updateSettings { it.copy(highRefresh120Hz = v) } },
                        )
                        SettingSliderRow(
                            title = "Global Max Refresh Rate",
                            valueText = "${settings.maxRefreshRateFps} FPS",
                            value = settings.maxRefreshRateFps.toFloat(),
                            minValue = 15f,
                            maxValue = 120f,
                            step = 15f,
                            onValueChange = { v ->
                                controller.updateSettings { it.copy(maxRefreshRateFps = v.roundToInt().coerceIn(15, 120)) }
                            },
                        )
                        Text(
                            text = "Caps the frame rate of all animations, shaders and scrolling. Lower it to trade smoothness for speed and battery.",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        SettingToggleRow(
                            title = "0 FPS Static Idle Sleep (Screen On)",
                            subtitle = "Parks GPU at 0 FPS when idle over system wallpaper until touched",
                            checked = settings.zeroFpsStaticIdle,
                            onToggle = { v -> controller.updateSettings { it.copy(zeroFpsStaticIdle = v) } },
                        )
                        SettingToggleRow(
                            title = "Auto-Eco on Android Battery Saver",
                            subtitle = "Automatically caps at 30 FPS & trims exterior shader halos",
                            checked = settings.autoEcoOnBatterySaver,
                            onToggle = { v -> controller.updateSettings { it.copy(autoEcoOnBatterySaver = v) } },
                        )
                        SettingToggleRow(
                            title = "Show Live Vulkan Frame Telemetry HUD",
                            checked = settings.showPerfTelemetryHud,
                            onToggle = { v -> controller.updateSettings { it.copy(showPerfTelemetryHud = v) } },
                        )

                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.25f))
                        Text("Portable JSON Backup & Restore", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                        Row(modifier = Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassActionPill(
                                label = "Export JSON",
                                selected = true,
                                modifier = Modifier.weight(1f),
                                onClick = { controller.requestExportBackup() },
                            )
                            GlassActionPill(
                                label = "Restore JSON",
                                modifier = Modifier.weight(1f),
                                onClick = { controller.requestImportBackup() },
                            )
                        }
                        GlassActionPill(
                            label = "Reset Default Pixel 11 Workspace",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { controller.resetToDefaultPixel11Workspace() },
                        )
                    }
                }
            }
        }
    }
    }
}
