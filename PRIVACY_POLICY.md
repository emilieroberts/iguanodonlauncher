# Privacy Policy for Iguanodon Launcher

**Effective Date:** December 15, 2026  
**App Name:** Iguanodon Launcher (`dev.hadrosaur.iguanodonlauncher`)  
**Developer:** Emilie Roberts  
**Source & Support:** https://github.com/emilieroberts/IguanodonLauncher

---

## 1. Overview — Zero Data Collection

**Iguanodon Launcher** is an open-source, offline-only Android home screen launcher. We respect your privacy completely: **the app collects, transmits, sells, and shares absolutely no personal or non-personal data.**

Iguanodon Launcher does **not** request the `android.permission.INTERNET` permission in its Android manifest (`AndroidManifest.xml`), which means the application has no network access and is technically incapable of sending data to the developer or any third party.

---

## 2. Information We Do Not Collect

Iguanodon Launcher does **not** collect, access for tracking, or transmit:

- Personal identifiers (name, email address, phone number, account IDs)
- Device or advertising identifiers (Google Advertising ID, IMEI, hardware serials)
- Location data (GPS, IP-based location, Wi-Fi/cell metadata)
- Usage analytics, telemetry, behavioral tracking, or crash reports
- Installed app lists, notification contents, or home screen layouts off-device

---

## 3. Permissions and On-Device Data Processing

All permissions requested by Iguanodon Launcher are used **exclusively on your device** to provide core launcher functionality:

| Permission / Service | Purpose & Privacy Guarantee |
| :--- | :--- |
| **Installed Apps (`QUERY_ALL_PACKAGES`)** | Required by Android 11+ home launchers to list installed applications in your App Drawer, place shortcuts on your Home Screen, bind App Widgets, and discover installed third-party Icon Packs. This list is processed strictly in memory and local workspace configuration on your device and is never transmitted anywhere. |
| **Notification Access (`BIND_NOTIFICATION_LISTENER_SERVICE`)** *(Optional)* | Disabled by default and used only if you explicitly grant Notification Access in Android Settings to show unread notification dots or numeric badges on app icons and folders. The launcher reads only active notification counts per package name in volatile memory and **never** reads, stores, logs, or transmits notification titles, message content, or sender information. |
| **Expand Status Bar (`EXPAND_STATUS_BAR`)** | Enables the optional swipe-down gesture on the Home Screen to open Android's Notification Shade and Quick Settings. |
| **Request Delete Packages (`REQUEST_DELETE_PACKAGES`)** | Opens the standard Android system confirmation dialog when you choose to uninstall an app from its long-press menu. |
| **Wallpaper (`SET_WALLPAPER` / `SET_WALLPAPER_HINTS`)** | Synchronizes desired dimensions and horizontal parallax scroll offsets with Android's system `WallpaperManager`. |
| **Vibrate (`VIBRATE`)** | Provides tactile haptic feedback during drag-and-drop, page snapping, and long-press interactions. |

---

## 4. Local Storage and Backups

- **App-Private Storage:** Your Home Screen layout, folders, dock configuration, and visual preferences are stored locally in app-private storage (`launcher_workspace_v1.json`) solely so your setup persists across restarts.
- **Manual JSON Backup & Restore:** If you choose to export or import a launcher backup file, the JSON file is written to or read from the location you select via Android's system file picker. The developer never receives a copy.
- **Android System Auto Backup:** The app permits standard Android OS backup (`android:allowBackup="true"`). If you have device backup enabled in your Android system settings, Android may back up your local app-private layout file to your personal Google Drive account under Google's own Terms of Service and Privacy Policy. The developer has no access to your backups.

---

## 5. Third-Party Services, Ads, and Analytics

Iguanodon Launcher contains **no** advertisements, **no** analytics frameworks, **no** crash-reporting SDKs, and **no** third-party tracking libraries.

---

## 6. Children's Privacy

Because Iguanodon Launcher collects no data from any user, it does not knowingly collect personal information from children under the age of 13 (or the applicable age of digital consent in your jurisdiction).

---

## 7. Data Deletion and Control

Because all settings and layout files are stored locally on your device, you have full control over your data at all times. You can permanently delete all launcher data by:

1. Clearing the app's storage in **Android Settings → Apps → Iguanodon Launcher → Storage → Clear storage**, or
2. Uninstalling Iguanodon Launcher from your device.

---

## 8. Changes to This Privacy Policy

If this Privacy Policy is ever updated (for example, to reflect new local features), the updated policy and a new Effective Date will be published at this same URL.

---

## 9. Contact

If you have any questions about this Privacy Policy or Iguanodon Launcher's privacy practices, you may submit an inquiry through:

- **Developer:** Emilie Roberts  
- **GitHub Issues:** https://github.com/emilieroberts/IguanodonLauncher/issues  
- **Google Play Store Listing:** Use the developer contact details provided on the Iguanodon Launcher Google Play Store page.
