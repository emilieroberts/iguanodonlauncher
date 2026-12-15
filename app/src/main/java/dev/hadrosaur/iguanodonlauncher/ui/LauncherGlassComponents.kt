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
import androidx.compose.runtime.compositionLocalOf
import dev.hadrosaur.iguanodonlauncher.model.AppCategory
import dev.hadrosaur.iguanodonlauncher.model.AppEntry
import dev.hadrosaur.iguanodonlauncher.model.BorderGlowMode
import dev.hadrosaur.iguanodonlauncher.model.DrawerProfileTab
import dev.hadrosaur.iguanodonlauncher.model.FolderCoverStyle
import dev.hadrosaur.iguanodonlauncher.model.HomeItem
import dev.hadrosaur.iguanodonlauncher.model.LauncherSettings
import iguanodon.compose.Alignment
import iguanodon.compose.Arrangement
import iguanodon.compose.Box
import iguanodon.compose.Color
import iguanodon.compose.Column
import iguanodon.compose.Dp
import iguanodon.compose.FontWeight
import iguanodon.compose.IguanodonThemeId
import iguanodon.compose.LocalIguanodonThemeId
import iguanodon.compose.MaterialTheme
import iguanodon.compose.Modifier
import iguanodon.compose.RgbaImage
import iguanodon.compose.RoundedCornerShape
import iguanodon.compose.Row
import iguanodon.compose.Spacer
import iguanodon.compose.Text
import iguanodon.compose.TextAlign
import iguanodon.compose.background
import iguanodon.compose.border
import iguanodon.compose.borderEffectDistance
import iguanodon.compose.clickable
import iguanodon.compose.clip
import iguanodon.compose.colorCyclingGlowbar
import iguanodon.compose.combinedClickable
import iguanodon.compose.dp
import iguanodon.compose.fillMaxWidth
import iguanodon.compose.fireBorder
import iguanodon.compose.frostedGlass
import iguanodon.compose.gentleSmokeBorder
import iguanodon.compose.height
import iguanodon.compose.heightIn
import iguanodon.compose.horizontalScroll
import iguanodon.compose.iconBorderEffect
import iguanodon.compose.normalizedDrag
import iguanodon.compose.padding
import iguanodon.compose.polygonShape
import iguanodon.compose.reflectiveGlass
import iguanodon.compose.rememberScrollState
import iguanodon.compose.verticalScroll
import iguanodon.compose.size
import iguanodon.compose.sp
import iguanodon.compose.subtleReflection
import iguanodon.compose.weight
import iguanodon.compose.width
import iguanodon.compose.widthIn
import kotlin.math.roundToInt

val LocalLauncherBorderGlowDistance = compositionLocalOf { 0.50f }
val LocalLauncherBorderGlowIntensity = compositionLocalOf { 0.45f }
val LocalLauncherBorderGlowBrightness = compositionLocalOf { 0.50f }

fun resolveIguanodonThemeId(name: String): IguanodonThemeId =
    IguanodonThemeId.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: IguanodonThemeId.IosLiquidGlass

/**
 * Subscribes a node ONLY to long-press (`LONG_CLICK`) without subscribing to single-tap (`CLICK`),
 * ideal for empty Home Grid wallpaper cells and empty Dock slots.
 */
fun Modifier.longPressOnly(
    enabled: Boolean = true,
    onLongClick: () -> Unit,
): Modifier = if (enabled) copyWith(onLongClick = onLongClick) else this

/**
 * Absorbs both primary taps (`CLICK`) and long-presses (`LONG_CLICK`) on an overlay scrim or modal card
 * so touch events can never leak through to any layer underneath.
 */
fun Modifier.absorbOverlayTouches(
    onDismiss: (() -> Unit)? = null,
): Modifier {
    val handler = onDismiss ?: {}
    return copyWith(onClick = handler, onLongClick = handler)
}

/**
 * Applies the user's per-surface Transparency, Luminosity sheen, and Volumetric Border Shader
 * directly onto an Iguanodon Vulkan SDF node.
 */
@Composable
fun Modifier.luminousGlassSurface(
    settings: LauncherSettings,
    baseColor: Color = MaterialTheme.colorScheme.surface,
    alphaOverride: Float? = null,
    cornerRadius: Dp = 24.dp,
    highlightAccent: Boolean = false,
): Modifier {
    val targetAlpha = (alphaOverride ?: settings.surfaceGlassAlpha).coerceIn(0.05f, 0.96f)
    val luma = settings.luminosityIntensity.coerceIn(0f, 1f)
    val glow = settings.glowIntensity.coerceIn(0.10f, 1.0f)
    val dist = settings.borderGlowDistance.coerceIn(0.10f, 1.0f)
    val bright = settings.borderGlowBrightness.coerceIn(0.10f, 1.0f)
    val distT = ((dist - 0.10f) / 0.90f).coerceIn(0f, 1f)
    val distScale = 0.025f + 0.895f * distT
    val isIguanodonAccent = LocalIguanodonThemeId.current == IguanodonThemeId.IguanodonDefault && highlightAccent
    val isShaderBorder = settings.borderGlowMode == BorderGlowMode.ColorGlowbar ||
        settings.borderGlowMode == BorderGlowMode.GentleSmoke ||
        settings.borderGlowMode == BorderGlowMode.VolcanicFire
    val shape = RoundedCornerShape(cornerRadius)
    val baseRimColor = if (highlightAccent) {
        MaterialTheme.colorScheme.primary.copy(alpha = (0.30f + 0.50f * luma * glow).coerceIn(0.16f, 0.92f))
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = (0.14f + 0.40f * luma * glow).coerceIn(0.08f, 0.76f))
    }
    val rimColor = if (isShaderBorder || isIguanodonAccent) baseRimColor.copy(alpha = glow) else baseRimColor
    val rimWidthDp = (0.85f + 0.75f * luma * (0.45f + 0.55f * glow)).dp

    var mod = this
        .background(baseColor.copy(alpha = targetAlpha), shape)
        .border(width = rimWidthDp, color = rimColor, shape = shape)

    mod = when (settings.borderGlowMode) {
        BorderGlowMode.None -> {
            if (luma > 0.25f) mod.frostedGlass(blurRadius = (18f + 14f * luma) * (0.70f + 0.60f * dist)) else mod
        }
        BorderGlowMode.SubtleGlass -> {
            val glowScale = (0.35f + 0.65f * glow) * (0.65f + 0.60f * dist) * (0.68f + 0.64f * bright)
            if (luma >= 0.65f && glow >= 0.55f) {
                mod.reflectiveGlass(fresnelPower = 2.0f, sheenIntensity = (0.32f + 0.44f * luma) * glowScale)
            } else {
                mod.subtleReflection(
                    sheenIntensity = (0.08f + 0.16f * luma) * glowScale,
                    topGlint = (0.04f + 0.08f * luma) * glowScale,
                )
            }
        }
        BorderGlowMode.ColorGlowbar -> {
            mod.colorCyclingGlowbar(
                cycleSpeedHz = 0.055f,
                bloomRadiusPx = (5f + 9f * luma) * (0.55f + 0.45f * glow) * distScale,
                distance = dist,
                brightness = bright,
            )
        }
        BorderGlowMode.GentleSmoke -> {
            mod.gentleSmokeBorder(
                borderWidthDp = 0.9f + 0.8f * glow,
                plumeReachPx = (36f + 46f * luma) * (0.65f + 0.35f * glow) * distScale,
                driftSpeed = 0.26f,
                distance = dist,
                brightness = bright,
            )
        }
        BorderGlowMode.VolcanicFire -> {
            mod.fireBorder(
                borderWidthDp = 0.90f + 0.80f * glow,
                coronaReachPx = (34f + 42f * luma) * (0.65f + 0.35f * glow) * distScale,
                intensity = glow,
                distance = dist,
                brightness = bright,
            )
        }
    }
    return mod.borderEffectDistance(dist, bright)
}

/** Small round badge with a briefcase glyph, marking apps that live in the Work profile. */
@Composable
fun WorkProfileBriefcaseBadge(height: Dp = 16.dp) {
    val width = (height.value * 1.5f).dp
    Box(
        modifier = Modifier
            .size(width, height)
            .background(Color(0xFF7A6A5D), RoundedCornerShape(99.dp))
            .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(99.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val glyph = Color.White
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Handle
            Box(modifier = Modifier.size((height.value * 0.24f).dp, (height.value * 0.1f).dp).background(glyph, RoundedCornerShape(1.dp)))
            // Body
            Box(modifier = Modifier.size((height.value * 0.5f).dp, (height.value * 0.32f).dp).background(glyph, RoundedCornerShape(1.5.dp)))
        }
    }
}

/**
 * Hardware Vulkan App Icon + GPU Superellipse / Regular Polygon (`Hexagon`, `Octagon`, `Dodecagon`)
 * Adaptive Mask + Volumetric Icon Effect (`RisingSmoke`, `EmberFire`, `CandlelightHalo`, etc.)
 * + Unread Notification Badge + Crisp Label.
 */
@Composable
fun VulkanAppIconCell(
    controller: LauncherController,
    packageName: String,
    activityName: String,
    fallbackLabel: String,
    userSerial: Long = -1L,
    showLabel: Boolean,
    cellWidth: Dp,
    cellHeight: Dp,
    iconSize: Dp = controller.settings.iconSizeDp.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val settings = controller.settings
    val label = controller.displayLabelFor(packageName, activityName, fallbackLabel)
    val iconBmp = controller.getIconBitmap(packageName, activityName, label)
    val badgeCount = controller.badgeCountFor(packageName)
    val shape = settings.iconShape
    val tight = iconSize.value >= 68f
    val hPad = if (tight) 0.5f else 2f
    val vPad = if (tight) 0.5f else 2f
    val labelReserve = if (showLabel) (settings.labelFontSizeSp + 5f) else 1f
    val maxFit = minOf(
        cellWidth.value - hPad * 2f - 1f,
        cellHeight.value - vPad * 2f - labelReserve,
    ).coerceAtLeast(32f)
    val effIconVal = iconSize.value.coerceIn(32f, maxFit)
    val effIcon = effIconVal.dp
    val outerBox = (effIconVal + if (tight) 1f else 5f)
        .coerceAtMost(minOf(cellWidth.value, cellHeight.value - (if (showLabel) settings.labelFontSizeSp + 3f else 0f)).coerceAtLeast(effIconVal))
        .dp
    val radiusDp = (effIconVal * shape.radiusRatio).dp
    val sheen = (settings.iconSpecularSheen * settings.luminosityIntensity).coerceIn(0f, 0.85f)
    val effectCode = settings.iconEffect.borderEffectCode

    Column(
        modifier = modifier
            .size(cellWidth, cellHeight)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = hPad.dp, vertical = vPad.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(outerBox),
            contentAlignment = Alignment.Center,
        ) {
            RgbaImage(
                width = iconBmp.width,
                height = iconBmp.height,
                rgbaBytes = iconBmp.rgbaBytes,
                contentKey = iconBmp.key,
                cornerRadius = radiusDp,
                shapeExponentP = shape.exponentP,
                sheenIntensity = sheen,
                borderEffectCode = effectCode,
                glowIntensity = settings.iconEffectIntensity,
                effectDistance = settings.iconEffectDistance,
                effectBrightness = settings.iconEffectBrightness,
                modifier = Modifier.size(effIcon),
            )
            if (controller.resolveApp(packageName, activityName, userSerial)?.isWorkProfile == true) {
                Box(
                    modifier = Modifier.size(outerBox),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    WorkProfileBriefcaseBadge()
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier.size(outerBox),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    val badgeText = if (!settings.numericBadges) {
                        ""
                    } else if (badgeCount > 99) {
                        "99+"
                    } else {
                        badgeCount.toString()
                    }
                    val pillW = if (!settings.numericBadges) 14.dp else if (badgeCount >= 10) 24.dp else 19.dp
                    Box(
                        modifier = Modifier
                            .size(pillW, if (!settings.numericBadges) 14.dp else 19.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(99.dp))
                            .border(1.2.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(99.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (settings.numericBadges) {
                            Text(
                                text = badgeText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(if (tight) 1.dp else 3.dp))
            Text(
                text = truncateLabel(label, 12),
                fontSize = settings.labelFontSizeSp.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/**
 * Luminous Frosted-Glass Folder Cell supporting 3 cover styles (`2x2 Grid`, `Cascading Stack`,
 * `Luminosity Halo`) + summed unread notification badges.
 */
@Composable
fun VulkanFolderCell(
    controller: LauncherController,
    folder: HomeItem.FolderItem,
    cellWidth: Dp,
    cellHeight: Dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val settings = controller.settings
    val tight = settings.iconSizeDp >= 68f
    val hPad = if (tight) 0.5f else 2f
    val vPad = if (tight) 0.5f else 2f
    val labelReserve = if (settings.showHomeLabels) (settings.labelFontSizeSp + 5f) else 1f
    val maxFit = minOf(
        cellWidth.value - hPad * 2f - 1f,
        cellHeight.value - vPad * 2f - labelReserve,
    ).coerceAtLeast(32f)
    val effBoxVal = settings.iconSizeDp.coerceIn(32f, maxFit)
    val boxSize = effBoxVal.dp
    val outerBox = (effBoxVal + if (tight) 1f else 5f)
        .coerceAtMost(minOf(cellWidth.value, cellHeight.value - (if (settings.showHomeLabels) settings.labelFontSizeSp + 3f else 0f)).coerceAtLeast(effBoxVal))
        .dp
    val miniSize = ((effBoxVal - 14f) * 0.5f).coerceAtLeast(16f).dp
    val totalBadges = if (settings.badgesEnabled) {
        folder.members.sumOf { controller.badgeCountFor(it.packageName) }
    } else {
        0
    }
    val previewMembers = folder.members.take(4)
    val accentCol = Color(folder.accentArgb)
    val shape = settings.iconShape
    val folderRadius = (boxSize.value * shape.radiusRatio).dp
    val effectCode = settings.iconEffect.borderEffectCode

    Column(
        modifier = modifier
            .size(cellWidth, cellHeight)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = hPad.dp, vertical = vPad.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(outerBox),
            contentAlignment = Alignment.Center,
        ) {
            val glow = settings.glowIntensity.coerceIn(0.10f, 1.0f)
            val plateMod = Modifier
                .size(boxSize)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = (settings.surfaceGlassAlpha + 0.16f).coerceIn(0.18f, 0.90f)),
                    RoundedCornerShape(folderRadius),
                )
                .border(
                    width = (if (folder.coverStyle == FolderCoverStyle.LuminosityRing) 1.4f + 0.9f * glow else 0.9f + 0.5f * glow).dp,
                    color = accentCol.copy(alpha = glow),
                    shape = RoundedCornerShape(folderRadius),
                )
                .let {
                    if (folder.coverStyle == FolderCoverStyle.LuminosityRing) {
                        it.colorCyclingGlowbar(cycleSpeedHz = 0.06f, bloomRadiusPx = 6f + 5f * glow)
                    } else {
                        it.reflectiveGlass(sheenIntensity = 0.25f + 0.30f * glow)
                    }
                }
                .polygonShape(shape.exponentP)
                .iconBorderEffect(
                    effectCode,
                    glowIntensity = settings.iconEffectIntensity.coerceIn(0.10f, 1.0f),
                    effectDistance = settings.iconEffectDistance.coerceIn(0.10f, 1.0f),
                    effectBrightness = settings.iconEffectBrightness.coerceIn(0.10f, 1.0f),
                )

            Box(
                modifier = plateMod.padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (folder.coverStyle) {
                    FolderCoverStyle.DiagonalStack -> {
                        val first = previewMembers.firstOrNull()
                        if (first != null) {
                            val app = controller.resolveApp(first.packageName, first.activityName, first.userSerial)
                            val fallback = first.customLabel ?: app?.label ?: first.packageName.substringAfterLast('.').ifBlank { "F" }
                            val bmp = controller.getIconBitmap(first.packageName, first.activityName, fallback)
                            RgbaImage(
                                width = bmp.width,
                                height = bmp.height,
                                rgbaBytes = bmp.rgbaBytes,
                                contentKey = bmp.key,
                                cornerRadius = ((boxSize.value - 14f) * shape.radiusRatio).dp,
                                shapeExponentP = shape.exponentP,
                                modifier = Modifier.size(boxSize - 14.dp),
                            )
                        }
                    }
                    FolderCoverStyle.Grid2x2,
                    FolderCoverStyle.LuminosityRing,
                    -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            for (r in 0..1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    for (c in 0..1) {
                                        val idx = r * 2 + c
                                        val m = previewMembers.getOrNull(idx)
                                        if (m != null) {
                                            val app = controller.resolveApp(m.packageName, m.activityName, m.userSerial)
                                            val fallback = m.customLabel ?: app?.label ?: m.packageName.substringAfterLast('.').ifBlank { "A" }
                                            val bmp = controller.getIconBitmap(m.packageName, m.activityName, fallback)
                                            RgbaImage(
                                                width = bmp.width,
                                                height = bmp.height,
                                                rgbaBytes = bmp.rgbaBytes,
                                                contentKey = bmp.key,
                                                cornerRadius = (miniSize.value * shape.radiusRatio).dp,
                                                shapeExponentP = shape.exponentP,
                                                modifier = Modifier.size(miniSize),
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.size(miniSize))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (totalBadges > 0) {
                Box(
                    modifier = Modifier.size(outerBox),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp, 18.dp)
                            .background(accentCol, RoundedCornerShape(99.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (totalBadges > 99) "99+" else totalBadges.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (settings.showHomeLabels) {
            Spacer(modifier = Modifier.height(if (tight) 1.dp else 3.dp))
            Text(
                text = truncateLabel(folder.title, 12),
                fontSize = settings.labelFontSizeSp.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun GlassActionPill(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = if (selected) scheme.primary.copy(alpha = 0.88f) else scheme.surfaceVariant.copy(alpha = 0.56f)
    val fg = if (selected) scheme.onPrimary else scheme.onSurface
    val isIguanodon = LocalIguanodonThemeId.current == IguanodonThemeId.IguanodonDefault
    val borderDist = LocalLauncherBorderGlowDistance.current
    val borderGlow = LocalLauncherBorderGlowIntensity.current
    val borderBright = LocalLauncherBorderGlowBrightness.current
    val rim = if (selected) {
        if (isIguanodon) scheme.primary.copy(alpha = borderGlow.coerceIn(0.10f, 1.0f)) else scheme.primary
    } else {
        scheme.outline.copy(alpha = 0.42f)
    }
    Row(
        modifier = modifier
            .height(44.dp)
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg, RoundedCornerShape(16.dp))
            .border(1.2.dp, rim, RoundedCornerShape(16.dp))
            .subtleReflection()
            .borderEffectDistance(borderDist, borderBright)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, fontSize = 11.sp, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        GlassActionPill(
            label = if (checked) "ON" else "OFF",
            selected = checked,
            onClick = { onToggle(!checked) },
        )
    }
}

@Composable
fun SettingSliderRow(
    title: String,
    valueText: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    step: Float = 0.05f,
    onValueChange: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val span = (maxValue - minValue).coerceAtLeast(1e-4f)
    val norm = ((value - minValue) / span).coerceIn(0f, 1f)
    val safeStep = step.coerceAtLeast(0.01f)
    val dragGate = androidx.compose.runtime.remember { FloatArray(2) }

    fun snapAndEmit(raw: Float) {
        val steps = ((raw - minValue) / safeStep).roundToInt()
        val snapped = (minValue + steps * safeStep).coerceIn(minValue, maxValue)
        onValueChange(snapped)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.primary,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassActionPill(
                label = " - ",
                onClick = { snapAndEmit(value - safeStep) },
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .normalizedDrag { isDown, normX, _ ->
                        // A bare touch-down must never change the value (it may be the start of a vertical
                        // scroll); only commit once the finger has clearly travelled horizontally.
                        if (isDown) {
                            dragGate[0] = normX
                            dragGate[1] = 0f
                        } else {
                            if (dragGate[1] == 0f && kotlin.math.abs(normX - dragGate[0]) > 0.05f) dragGate[1] = 1f
                            if (dragGate[1] == 1f) snapAndEmit(minValue + normX.coerceIn(0f, 1f) * span)
                        }
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (norm > 0.015f) {
                    Box(
                        modifier = Modifier
                            .weight(norm.coerceAtLeast(0.015f))
                            .height(10.dp)
                            .background(scheme.primary, RoundedCornerShape(5.dp))
                            .subtleReflection(),
                    )
                }
                val isIguanodon = LocalIguanodonThemeId.current == IguanodonThemeId.IguanodonDefault
                val thumbRim = if (isIguanodon) {
                    scheme.primary.copy(alpha = LocalLauncherBorderGlowIntensity.current.coerceIn(0.10f, 1.0f))
                } else {
                    scheme.primary
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.White, RoundedCornerShape(11.dp))
                        .border(2.4.dp, thumbRim, RoundedCornerShape(11.dp))
                        .borderEffectDistance(LocalLauncherBorderGlowDistance.current, LocalLauncherBorderGlowBrightness.current),
                )
                if (norm < 0.985f) {
                    Box(
                        modifier = Modifier
                            .weight((1f - norm).coerceAtLeast(0.015f))
                            .height(10.dp)
                            .background(scheme.onSurface.copy(alpha = 0.22f), RoundedCornerShape(5.dp)),
                    )
                }
            }
            GlassActionPill(
                label = " + ",
                onClick = { snapAndEmit(value + safeStep) },
            )
        }
    }
}

@Composable
fun SettingStepperRow(
    title: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
            Text(text = valueText, fontSize = 12.sp, color = scheme.primary, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassActionPill(label = " - ", onClick = onDecrement)
            GlassActionPill(label = " + ", onClick = onIncrement)
        }
    }
}

@Composable
fun <T> HorizontalOptionPills(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (item in items) {
            GlassActionPill(
                label = labelOf(item),
                selected = (item == selectedItem),
                onClick = { onSelect(item) },
            )
        }
    }
}

fun truncateLabel(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    return text.take((maxChars - 2).coerceAtLeast(3)).trimEnd() + ".."
}

fun filterDrawerApps(
    allApps: List<AppEntry>,
    category: AppCategory,
    searchQuery: String,
    letterFilter: Char?,
    hiddenPackages: Set<String>,
    customLabels: Map<String, String>,
    profileTab: DrawerProfileTab? = null,
): List<AppEntry> {
    val q = searchQuery.trim().lowercase()
    return allApps.filter { app ->
        if (profileTab != null && app.isWorkProfile != (profileTab == DrawerProfileTab.Work)) return@filter false
        val isHidden = hiddenPackages.contains(app.packageName)
        if (category == AppCategory.Hidden) {
            if (!isHidden) return@filter false
        } else {
            if (isHidden) return@filter false
            if (category != AppCategory.All && app.category != category) return@filter false
        }
        val label = customLabels[app.componentKey] ?: customLabels[app.packageName] ?: app.label
        if (letterFilter != null) {
            val first = label.trim().firstOrNull()?.uppercaseChar()
            if (letterFilter == '#') {
                if (first != null && first in 'A'..'Z') return@filter false
            } else if (first != letterFilter) {
                return@filter false
            }
        }
        if (q.isNotEmpty()) {
            label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
        } else {
            true
        }
    }
}

/**
 * Smooth, windowed vertical scroller for fixed-stride lists (app drawer rows, widget picker rows).
 *
 * The scroll offset is read only inside this small composable, and the (potentially hundreds of) item
 * composables live in [WindowedScrollItems], which is skipped unless the visible row window changes.
 * This avoids recomposing and re-encoding every row (including icon bitmap lookups) on each scroll delta.
 */
@Composable
fun WindowedScrollColumn(
    modifier: Modifier,
    width: Dp,
    visibleHeight: Dp,
    itemCount: Int,
    itemStride: Dp,
    overscanItems: Int = 40,
    itemContent: @Composable (index: Int) -> Unit,
) {
    val scrollState = rememberScrollState()
    val stride = itemStride.value.coerceAtLeast(1f)
    val offset = scrollState.value.toFloat().coerceAtLeast(0f)
    val first = ((offset / stride).toInt() - overscanItems).coerceIn(0, (itemCount - 1).coerceAtLeast(0))
    val visibleCount = (visibleHeight.value / stride).toInt() + 2 * overscanItems + 2
    val last = (first + visibleCount).coerceAtMost(itemCount - 1)
    Column(modifier = modifier.verticalScroll(scrollState)) {
        WindowedScrollItems(width, itemCount, itemStride, first, last, itemContent)
    }
}

@Composable
private fun WindowedScrollItems(
    width: Dp,
    itemCount: Int,
    itemStride: Dp,
    first: Int,
    last: Int,
    itemContent: @Composable (index: Int) -> Unit,
) {
    if (itemCount <= 0) return
    if (first > 0) Spacer(modifier = Modifier.size(width, itemStride * first))
    for (i in first..last) itemContent(i)
    val remaining = itemCount - 1 - last
    if (remaining > 0) Spacer(modifier = Modifier.size(width, itemStride * remaining))
}
