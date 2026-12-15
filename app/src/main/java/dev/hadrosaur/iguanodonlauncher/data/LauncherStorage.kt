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

import android.content.Context
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.AppEntry
import dev.hadrosaur.iguanodonlauncher.model.DockItem
import dev.hadrosaur.iguanodonlauncher.model.FolderCoverStyle
import dev.hadrosaur.iguanodonlauncher.model.FolderMember
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.LauncherBackupPayload
import dev.hadrosaur.iguanodonlauncher.model.LauncherSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Atomic JSON workspace persistence & portable Backup/Restore engine.
 */
object LauncherJsonCodec {
    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "kind"
    }

    fun encodeBackup(payload: LauncherBackupPayload): String = json.encodeToString(payload)

    fun decodeBackup(rawJson: String): LauncherBackupPayload =
        json.decodeFromString(LauncherBackupPayload.serializer(), rawJson)
}

class LauncherStorage(context: Context) {
    private val workspaceFile = File(context.filesDir, "launcher_workspace_v1.json")
    private val tempFile = File(context.filesDir, "launcher_workspace_v1.json.tmp")

    fun hasSavedWorkspace(): Boolean = workspaceFile.isFile && workspaceFile.length() > 8L

    @Synchronized
    fun loadWorkspaceOrNull(): LauncherBackupPayload? {
        if (!hasSavedWorkspace()) return null
        return runCatching {
            LauncherJsonCodec.decodeBackup(workspaceFile.readText())
        }.getOrNull()
    }

    @Synchronized
    fun saveWorkspace(payload: LauncherBackupPayload) {
        runCatching {
            val stamped = payload.copy(exportedAtEpochMs = System.currentTimeMillis())
            val encoded = LauncherJsonCodec.encodeBackup(stamped)
            tempFile.writeText(encoded)
            if (!tempFile.renameTo(workspaceFile)) {
                workspaceFile.writeText(encoded)
                tempFile.delete()
            }
        }
    }

    /**
     * Auto-populates a refined Pixel 11 multi-page home workspace & 2-page glass dock on first run
     * using the user's actual installed applications.
     */
    fun buildInitialPixel11Workspace(
        installedApps: List<AppEntry>,
        settings: LauncherSettings = LauncherSettings(),
    ): LauncherBackupPayload {
        if (installedApps.isEmpty()) {
            return LauncherBackupPayload(settings = settings)
        }

        fun pickFirst(predicate: (AppEntry) -> Boolean, exclude: MutableSet<String>): AppEntry? {
            val match = installedApps.firstOrNull { !exclude.contains(it.componentKey) && predicate(it) }
            if (match != null) exclude.add(match.componentKey)
            return match
        }

        val usedDock = HashSet<String>()
        val phoneApp = pickFirst({
            val s = "${it.packageName} ${it.label}".lowercase()
            s.contains("dialer") || s.contains("phone") || s.contains("telecom")
        }, usedDock)
        val msgApp = pickFirst({
            val s = "${it.packageName} ${it.label}".lowercase()
            s.contains("messaging") || s.contains("messages") || s.contains("mms") || s.contains("sms")
        }, usedDock)
        val browserApp = pickFirst({
            val s = "${it.packageName} ${it.label}".lowercase()
            s.contains("chrome") || s.contains("browser") || s.contains("firefox") || s.contains("brave")
        }, usedDock)
        val cameraApp = pickFirst({
            val s = "${it.packageName} ${it.label}".lowercase()
            s.contains("camera")
        }, usedDock)
        val settingsOrPhotos = pickFirst({
            val s = "${it.packageName} ${it.label}".lowercase()
            s.contains("photos") || s.contains("gallery") || s.contains("settings")
        }, usedDock)

        val dockPage0Candidates = listOfNotNull(phoneApp, msgApp, browserApp, cameraApp, settingsOrPhotos)
            .ifEmpty { installedApps.take(settings.dockSlots) }

        val dockItems = ArrayList<DockItem>()
        dockPage0Candidates.take(settings.dockSlots).forEachIndexed { slot, app ->
            dockItems.add(
                DockItem.DockAppItem(
                    id = "dock_0_$slot",
                    dockPage = 0,
                    slot = slot,
                    packageName = app.packageName,
                    activityName = app.activityName,
                ),
            )
            usedDock.add(app.componentKey)
        }

        // Populate Dock Page 2 only when multi-page dock is enabled
        if (settings.dockPages >= 2) {
            val remainingForDock2 = installedApps.filterNot { usedDock.contains(it.componentKey) }
                .sortedByDescending {
                    val s = "${it.packageName} ${it.label}".lowercase()
                    when {
                        s.contains("settings") -> 5
                        s.contains("clock") || s.contains("deskclock") -> 4
                        s.contains("calculator") -> 3
                        s.contains("files") || s.contains("documents") -> 2
                        else -> 0
                    }
                }
                .take(settings.dockSlots)

            remainingForDock2.forEachIndexed { slot, app ->
                dockItems.add(
                    DockItem.DockAppItem(
                        id = "dock_1_$slot",
                        dockPage = 1,
                        slot = slot,
                        packageName = app.packageName,
                        activityName = app.activityName,
                    ),
                )
            }
        }

        val homeItems = ArrayList<HomeItem>()
        val homeCandidates = installedApps.filterNot { usedDock.contains(it.componentKey) }

        // Place an "Essentials" luminous glass folder on Page 0 bottom-left row + favorite apps
        val folderApps = homeCandidates.take(4)
        if (folderApps.size >= 2) {
            homeItems.add(
                HomeItem.FolderItem(
                    id = "folder_${UUID.randomUUID()}",
                    page = 0,
                    row = (settings.homeRows - 2).coerceAtLeast(1),
                    col = 0,
                    title = "Essentials",
                    coverStyle = FolderCoverStyle.Grid2x2,
                    swipeUpOpensFirstApp = true,
                    members = folderApps.map {
                        FolderMember(packageName = it.packageName, activityName = it.activityName)
                    },
                ),
            )
        }

        val page0Apps = homeCandidates.drop(if (folderApps.size >= 2) 4 else 0)
            .take((settings.homeCols - 1).coerceAtLeast(3))
        page0Apps.forEachIndexed { idx, app ->
            homeItems.add(
                HomeItem.AppShortcutItem(
                    id = "home_0_$idx",
                    page = 0,
                    row = (settings.homeRows - 1).coerceAtLeast(0),
                    col = (idx + 1).coerceAtMost(settings.homeCols - 1),
                    packageName = app.packageName,
                    activityName = app.activityName,
                ),
            )
        }

        // Populate Page 1 with Productivity & Media favorites
        val page1Apps = homeCandidates.drop(4 + page0Apps.size)
            .filter { it.category == AppCategory.Productivity || it.category == AppCategory.Media || it.category == AppCategory.Social }
            .ifEmpty { homeCandidates.drop(4 + page0Apps.size) }
            .take(settings.homeCols * 2)

        page1Apps.forEachIndexed { idx, app ->
            val r = (settings.homeRows - 2 + (idx / settings.homeCols)).coerceIn(0, settings.homeRows - 1)
            val c = idx % settings.homeCols
            homeItems.add(
                HomeItem.AppShortcutItem(
                    id = "home_1_$idx",
                    page = 1,
                    row = r,
                    col = c,
                    packageName = app.packageName,
                    activityName = app.activityName,
                ),
            )
        }

        return LauncherBackupPayload(
            settings = settings,
            homeItems = homeItems,
            dockItems = dockItems,
        )
    }
}
