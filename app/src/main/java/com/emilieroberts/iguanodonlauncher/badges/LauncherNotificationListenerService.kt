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

package com.emilieroberts.iguanodonlauncher.badges

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Zero-polling reactive unread badge store fed directly by [LauncherNotificationListenerService].
 * Consumes zero CPU/battery when the screen is off because updates occur strictly on OS push callbacks.
 */
object LauncherBadgeStore {
    private val _countsByPackage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val countsByPackage: StateFlow<Map<String, Int>> = _countsByPackage.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    internal fun updateConnected(connected: Boolean) {
        _listenerConnected.value = connected
        if (!connected) {
            _countsByPackage.value = emptyMap()
        }
    }

    internal fun updateFromActiveNotifications(notifications: Array<StatusBarNotification>?) {
        if (notifications == null || notifications.isEmpty()) {
            _countsByPackage.value = emptyMap()
            return
        }
        val counts = HashMap<String, Int>(notifications.size)
        for (sbn in notifications) {
            val pkg = sbn.packageName ?: continue
            val notif = sbn.notification ?: continue
            // Skip ongoing foreground service bars & duplicate group summary headers
            val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
            val isGroupSummary = (notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            if (isOngoing || isGroupSummary) continue
            val increment = notif.number.takeIf { it > 1 } ?: 1
            counts[pkg] = (counts[pkg] ?: 0) + increment
        }
        _countsByPackage.value = counts
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        val cn = ComponentName(context, LauncherNotificationListenerService::class.java)
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return false
        return flat.split(':').any { ComponentName.unflattenFromString(it) == cn }
    }
}

class LauncherNotificationListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        LauncherBadgeStore.updateConnected(true)
        refreshSnapshot()
    }

    override fun onListenerDisconnected() {
        LauncherBadgeStore.updateConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshSnapshot()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshSnapshot()
    }

    private fun refreshSnapshot() {
        runCatching {
            LauncherBadgeStore.updateFromActiveNotifications(activeNotifications)
        }
    }
}
