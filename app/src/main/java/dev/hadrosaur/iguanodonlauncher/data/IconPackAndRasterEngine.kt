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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.UserManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import dev.hadrosaur.iguanodonlauncher.model.InstalledIconPack
import dev.hadrosaur.iguanodonlauncher.model.RgbaIconBitmap
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure parser helper for third-party `appfilter.xml` icon pack mappings.
 */
object AppFilterXmlParser {
    private val itemRegex = Regex("<item\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
    private val componentAttrRegex = Regex("component\\s*=\\s*\"ComponentInfo\\{([^}]+)\\}\"")
    private val drawableAttrRegex = Regex("drawable\\s*=\\s*\"([^\"]+)\"")

    /**
     * Parses raw `appfilter.xml` text into `"packageName/activityName" -> "drawable_resource_name"` entries,
     * plus wildcard package-level fallbacks.
     */
    fun parseRawXml(xmlText: String): Map<String, String> {
        if (xmlText.isBlank()) return emptyMap()
        val result = HashMap<String, String>(512)
        for (match in itemRegex.findAll(xmlText)) {
            val attrs = match.groupValues[1]
            val comp = componentAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim() ?: continue
            val draw = drawableAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim() ?: continue
            if (comp.isNotEmpty() && draw.isNotEmpty()) {
                result[comp] = draw
                val pkg = comp.substringBefore('/', "")
                if (pkg.isNotEmpty() && !result.containsKey("$pkg/*")) {
                    result["$pkg/*"] = draw
                }
            }
        }
        return result
    }
}

/**
 * Discovers installed Icon Packs, resolves per-component drawables, and rasterizes Android
 * `AdaptiveIconDrawable` / legacy drawables into straight-alpha `RGBA8888` byte buffers (`88×88`)
 * ready for Iguanodon's hardware Vulkan `DynamicImageAtlas` (`u_icon_atlas`, binding 4).
 */
class IconPackAndRasterEngine(
    private val context: Context,
    private val iconPx: Int = 88,
) {
    private val pm: PackageManager = context.packageManager
    private val memoryCache = ConcurrentHashMap<String, RgbaIconBitmap>(256)
    private val placeholderCache = ConcurrentHashMap<String, RgbaIconBitmap>(64)
    private val diskCacheDir = File(context.cacheDir, "rgba_icons_v1").apply { mkdirs() }

    companion object {
        internal fun buildCacheKey(
            packageName: String,
            activityName: String,
            iconPackPackage: String?,
        ): String {
            val packTag = iconPackPackage?.takeIf { it.isNotBlank() } ?: "system"
            return "$packTag:$packageName/$activityName"
        }

        /**
         * Produces a `contentKey` distinct from [buildPlaceholderContentKey] and tied to the RGBA
         * pixel digest so `RgbaImage` (`Updater.set(contentKey)`) always re-uploads to the Vulkan
         * `DynamicImageAtlas` when transitioning from a monogram placeholder (or stale icon) to a
         * real rasterized icon in place without unmounting the Home Screen.
         */
        internal fun buildRasterContentKey(cacheKey: String, rgbaBytes: ByteArray): String =
            "icon:$cacheKey#${rgbaBytes.contentHashCode().toUInt().toString(16)}"

        internal fun buildPlaceholderContentKey(cacheKey: String, label: String): String {
            val initial = label.trim().firstOrNull()?.uppercaseChar() ?: 'A'
            return "placeholder:$cacheKey:$initial"
        }
    }

    @Volatile
    private var loadedIconPackPkg: String? = null

    @Volatile
    private var loadedIconPackRes: Resources? = null

    @Volatile
    private var loadedAppFilterMap: Map<String, String> = emptyMap()

    fun discoverInstalledIconPacks(): List<InstalledIconPack> {
        val actions = listOf(
            "com.novalauncher.THEME",
            "org.adw.launcher.THEMES",
            "com.gau.go.launcherex.theme",
        )
        val seen = HashSet<String>()
        val packs = ArrayList<InstalledIconPack>()
        for (action in actions) {
            val infos = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())
            for (ri in infos) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg != context.packageName && seen.add(pkg)) {
                    val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                    packs.add(InstalledIconPack(packageName = pkg, label = label))
                }
            }
        }
        return packs.sortedBy { it.label.lowercase() }
    }

    @Synchronized
    fun setActiveIconPack(iconPackPackage: String?) {
        if (iconPackPackage.isNullOrBlank()) {
            loadedIconPackPkg = null
            loadedIconPackRes = null
            loadedAppFilterMap = emptyMap()
            return
        }
        if (loadedIconPackPkg == iconPackPackage && loadedIconPackRes != null) return
        val res = runCatching { pm.getResourcesForApplication(iconPackPackage) }.getOrNull()
        if (res == null) {
            loadedIconPackPkg = null
            loadedIconPackRes = null
            loadedAppFilterMap = emptyMap()
            return
        }
        val map = HashMap<String, String>(1024)
        // 1. Try compiled res/xml/appfilter.xml
        val xmlId = res.getIdentifier("appfilter", "xml", iconPackPackage)
        if (xmlId != 0) {
            runCatching {
                val parser = res.getXml(xmlId)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name.equals("item", ignoreCase = true)) {
                        val rawComp = parser.getAttributeValue(null, "component")
                        val draw = parser.getAttributeValue(null, "drawable")
                        if (!rawComp.isNullOrBlank() && !draw.isNullOrBlank()) {
                            val clean = rawComp.removePrefix("ComponentInfo{").removeSuffix("}")
                            map[clean] = draw
                            val pkg = clean.substringBefore('/', "")
                            if (pkg.isNotEmpty() && !map.containsKey("$pkg/*")) {
                                map["$pkg/*"] = draw
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        // 2. Fallback to raw assets/appfilter.xml if res/xml was empty
        if (map.isEmpty()) {
            runCatching {
                res.assets.open("appfilter.xml").bufferedReader().use { reader ->
                    map.putAll(AppFilterXmlParser.parseRawXml(reader.readText()))
                }
            }
        }
        loadedIconPackPkg = iconPackPackage
        loadedIconPackRes = res
        loadedAppFilterMap = map
    }

    fun hasMemoryCachedIcon(
        packageName: String,
        activityName: String,
        iconPackPackage: String?,
    ): Boolean = memoryCache.containsKey(buildCacheKey(packageName, activityName, iconPackPackage))

    private fun diskFileFor(cacheKey: String): File =
        File(diskCacheDir, "${cacheKey.hashCode().toUInt().toString(16)}_${iconPx}.rgba")

    private fun tryLoadFromDiskCache(cacheKey: String): RgbaIconBitmap? {
        val expectedBytes = iconPx * iconPx * 4
        val diskFile = diskFileFor(cacheKey)
        if (diskFile.isFile && diskFile.length() == expectedBytes.toLong()) {
            val raw = runCatching { diskFile.readBytes() }.getOrNull()
            if (raw != null && raw.size == expectedBytes) {
                val loaded = RgbaIconBitmap(
                    key = buildRasterContentKey(cacheKey, raw),
                    width = iconPx,
                    height = iconPx,
                    rgbaBytes = raw,
                    isPlaceholder = false,
                )
                memoryCache[cacheKey] = loaded
                return loaded
            }
        }
        return null
    }

    private fun getOrCreatePlaceholder(cacheKey: String, label: String): RgbaIconBitmap {
        val placeholderKey = buildPlaceholderContentKey(cacheKey, label)
        placeholderCache[placeholderKey]?.let { return it }
        val created = generateMonogramPlaceholder(cacheKey, placeholderKey, label, isPlaceholder = true)
        placeholderCache.putIfAbsent(placeholderKey, created)
        return placeholderCache[placeholderKey] ?: created
    }

    fun getCachedIconOrPlaceholder(
        packageName: String,
        activityName: String,
        label: String,
        iconPackPackage: String?,
    ): RgbaIconBitmap {
        val cacheKey = buildCacheKey(packageName, activityName, iconPackPackage)
        memoryCache[cacheKey]?.let { return it }
        tryLoadFromDiskCache(cacheKey)?.let { return it }
        return getOrCreatePlaceholder(cacheKey, label)
    }

    fun loadOrRasterizeIcon(
        packageName: String,
        activityName: String,
        label: String,
        iconPackPackage: String?,
    ): RgbaIconBitmap {
        val packTag = iconPackPackage?.takeIf { it.isNotBlank() } ?: "system"
        val cacheKey = "$packTag:$packageName/$activityName"
        memoryCache[cacheKey]?.let { return it }
        tryLoadFromDiskCache(cacheKey)?.let { return it }

        val drawable = if (packTag != "system") {
            setActiveIconPack(packTag)
            loadIconPackDrawable(packageName, activityName)
        } else {
            null
        } ?: loadSystemActivityDrawable(packageName, activityName)

        val iconBitmap = if (drawable != null) {
            val rgba = rasterizeDrawableToStraightRgba(drawable, iconPx)
            runCatching { diskFileFor(cacheKey).writeBytes(rgba) }
            RgbaIconBitmap(
                key = buildRasterContentKey(cacheKey, rgba),
                width = iconPx,
                height = iconPx,
                rgbaBytes = rgba,
                isPlaceholder = false,
            )
        } else {
            val placeholder = getOrCreatePlaceholder(cacheKey, label)
            RgbaIconBitmap(
                key = placeholder.key,
                width = placeholder.width,
                height = placeholder.height,
                rgbaBytes = placeholder.rgbaBytes,
                isPlaceholder = false,
            )
        }
        memoryCache[cacheKey] = iconBitmap
        return iconBitmap
    }

    fun evictPackage(packageName: String) {
        if (packageName.isBlank()) return
        val needle = ":$packageName/"
        val evictedKeys = memoryCache.keys.filter { it.contains(needle) }
        for (k in evictedKeys) {
            memoryCache.remove(k)
            runCatching { diskFileFor(k).delete() }
        }
    }

    fun clearCaches() {
        memoryCache.clear()
        placeholderCache.clear()
        runCatching { diskCacheDir.listFiles()?.forEach { it.delete() } }
    }

    private fun loadIconPackDrawable(packageName: String, activityName: String): Drawable? {
        val packPkg = loadedIconPackPkg ?: return null
        val packRes = loadedIconPackRes ?: return null
        val drawName = loadedAppFilterMap["$packageName/$activityName"]
            ?: loadedAppFilterMap["$packageName/*"]
            ?: return null
        val resId = packRes.getIdentifier(drawName, "drawable", packPkg)
            .takeIf { it != 0 }
            ?: packRes.getIdentifier(drawName, "mipmap", packPkg)
        if (resId == 0) return null
        return runCatching { packRes.getDrawable(resId, null) }.getOrNull()
    }

    private fun loadSystemActivityDrawable(packageName: String, activityName: String): Drawable? {
        if (activityName.isNotBlank()) {
            runCatching { pm.getActivityIcon(ComponentName(packageName, activityName)) }
                .getOrNull()?.let { return it }
        }
        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
            ?: loadProfileActivityDrawable(packageName, activityName)
    }

    /** Work-profile-only apps are invisible to the personal [PackageManager]; ask [LauncherApps] per profile. */
    private fun loadProfileActivityDrawable(packageName: String, activityName: String): Drawable? {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps ?: return null
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return null
        val density = context.resources.displayMetrics.densityDpi
        for (profile in runCatching { um.userProfiles }.getOrDefault(emptyList())) {
            val infos = runCatching { la.getActivityList(packageName, profile) }.getOrDefault(emptyList())
            val info = infos.firstOrNull { activityName.isBlank() || it.componentName.className == activityName }
                ?: infos.firstOrNull()
                ?: continue
            runCatching { info.getIcon(density) }.getOrNull()?.let { return it }
        }
        return null
    }

    /**
     * Rasterizes an Android [Drawable] into full-bleed straight-alpha `RGBA8888` bytes so
     * Iguanodon's Vulkan SDF superellipse shader (`ShaderMaterialId::IconAtlas = 15`) masks
     * corners cleanly to Circle, Pixel Squircle, Liquid Superellipse, Rounded Square, or Chamfer
     * in real time on the GPU!
     */
    private fun rasterizeDrawableToStraightRgba(drawable: Drawable, sizePx: Int): ByteArray {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (drawable is AdaptiveIconDrawable) {
            // AdaptiveIconDrawable layers include an outer 18dp safe-zone margin (108dp vs 72dp viewport).
            // Inset bounds outward by -18% so the full-bleed square fills [0..sizePx] cleanly for GPU SDF masking!
            val bleed = (sizePx * 0.17f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
                fg.draw(canvas)
            }
        } else {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        }
        return bitmapToStraightRgbaBytes(bmp)
    }

    private fun generateMonogramPlaceholder(
        seedKey: String,
        contentKey: String,
        label: String,
        isPlaceholder: Boolean,
    ): RgbaIconBitmap {
        val bmp = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val hueSeed = seedKey.hashCode() and 0x7FFFFFFF
        val palettes = arrayOf(
            intArrayOf(0xFF1A73E8.toInt(), 0xFF00C9B7.toInt()),
            intArrayOf(0xFF7B2FF7.toInt(), 0xFFF107A3.toInt()),
            intArrayOf(0xFFFF512F.toInt(), 0xFFDD2476.toInt()),
            intArrayOf(0xFF0F2027.toInt(), 0xFF2C5364.toInt()),
            intArrayOf(0xFF11998E.toInt(), 0xFF38EF7D.toInt()),
        )
        val pair = palettes[hueSeed % palettes.size]
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                iconPx.toFloat(),
                iconPx.toFloat(),
                pair[0],
                pair[1],
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, iconPx.toFloat(), iconPx.toFloat(), bgPaint)
        val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
        val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = iconPx * 0.46f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val yPos = iconPx * 0.5f - (txtPaint.descent() + txtPaint.ascent()) * 0.5f
        canvas.drawText(initial, iconPx * 0.5f, yPos, txtPaint)
        return RgbaIconBitmap(
            key = contentKey,
            width = iconPx,
            height = iconPx,
            rgbaBytes = bitmapToStraightRgbaBytes(bmp),
            isPlaceholder = isPlaceholder,
        )
    }

    private fun bitmapToStraightRgbaBytes(bmp: Bitmap): ByteArray {
        val w = bmp.width
        val h = bmp.height
        val argbPixels = IntArray(w * h)
        bmp.getPixels(argbPixels, 0, w, 0, 0, w, h)
        bmp.recycle()
        val out = ByteArray(w * h * 4)
        var dst = 0
        for (px in argbPixels) {
            out[dst] = ((px ushr 16) and 0xFF).toByte()     // R
            out[dst + 1] = ((px ushr 8) and 0xFF).toByte()  // G
            out[dst + 2] = (px and 0xFF).toByte()           // B
            out[dst + 3] = ((px ushr 24) and 0xFF).toByte() // A (un-premultiplied straight alpha)
            dst += 4
        }
        return out
    }
}
