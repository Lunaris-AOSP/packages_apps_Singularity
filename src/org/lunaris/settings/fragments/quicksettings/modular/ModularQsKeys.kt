/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.ContentResolver
import android.net.Uri
import android.os.UserHandle
import android.provider.Settings

object ModularQsKeys {
    const val COMPACT_STYLE = "ax_qs_compact_style"
    const val SHOW_WEATHER = "ax_qs_show_weather"
    const val SHOW_CARRIER_LABEL = "ax_qs_show_carrier_label"
    const val CUSTOM_CARRIER_LABEL = "ax_qs_custom_carrier_label"
    const val SHOW_SLIDER_PERCENTAGE = "ax_qs_show_slider_percentage"
    const val SMOOTH_VOLUME_SLIDER = "ax_qs_smooth_volume_slider"
    const val FLUID_SLIDER_ANIMATION = "lunaris_qs_fluid_slider_animation"
    const val ARC_FLASHLIGHT = "lunaris_qs_arc_flashlight"
    const val AUTO_HIDE_TILE_PAGE_INDICATOR = "ax_qs_auto_hide_tile_page_indicator"
    const val TILE_STYLE = "ax_qs_tile_style"
    const val BLUETOOTH_TILE_STYLE = "lunaris_qs_bluetooth_tile_style"
    const val MEDIA_STYLE = "ax_qs_media_style"
    const val MEDIA_WIDE_STYLE = "ax_qs_media_wide_style"
    const val MEDIA_MOTION_ART = "ax_qs_media_motion_art"
    const val MEDIA_TILE_STATUS_GLOW = "ax_qs_media_tile_status_glow"
    const val NOTIFICATION_MEDIA_STATUS_GLOW = "ax_qs_notification_media_status_glow"
    const val ICON_ONLY_ACTIVE_COLOR = "ax_qs_icon_only_active_color"
    const val LEGACY_STROKE_STYLE = "ax_qs_stroke_style"
    const val TILE_STROKE_STYLE = "ax_qs_tile_stroke_style"
    const val TILE_STROKE_WIDTH = "ax_qs_tile_stroke_width"
    const val SLIDER_STROKE_STYLE = "ax_qs_slider_stroke_style"
    const val SLIDER_STROKE_WIDTH = "ax_qs_slider_stroke_width"
    const val COS_TILE_BACKGROUND = "ax_qs_cos_tile_bg"

    const val GRADIENT_ENABLED = "ax_qs_gradient_enabled"
    const val GRADIENT_SLIDER_ONLY = "ax_qs_gradient_slider_only"
    const val GRADIENT_COLOR_MODE = "ax_qs_gradient_color_mode"
    const val GRADIENT_AUTO_STYLE = "ax_qs_gradient_auto_style"
    const val GRADIENT_ROTATION = "ax_qs_gradient_rotation"
    const val GRADIENT_START_COLOR = "ax_qs_gradient_start_color"
    const val GRADIENT_END_COLOR = "ax_qs_gradient_end_color"

    const val TILE_BG_GRADIENT_ENABLED = "ax_qs_tile_bg_gradient_enabled"
    const val TILE_BG_GRADIENT_NOTIFICATIONS = "ax_qs_tile_bg_gradient_notifications"
    const val TILE_BG_GRADIENT_COLOR_MODE = "ax_qs_tile_bg_gradient_color_mode"
    const val TILE_BG_GRADIENT_AUTO_STYLE = "ax_qs_tile_bg_gradient_auto_style"
    const val TILE_BG_GRADIENT_ROTATION = "ax_qs_tile_bg_gradient_rotation"
    const val TILE_BG_GRADIENT_START_COLOR = "ax_qs_tile_bg_gradient_start_color"
    const val TILE_BG_GRADIENT_END_COLOR = "ax_qs_tile_bg_gradient_end_color"

    const val QS_ANIMATION_STYLE = "lunaris_qs_animation_style"
    const val LEGACY_MIUI_ANIMATION = "lunaris_qs_miui_animation"
    const val LEGACY_MIUI_SPLIT_ANIMATION = "lunaris_qs_miui_split_animation"
    const val SHARED_QS_LAYOUT = "lunaris_qs_shared_layout"
    const val SHARED_QQS_ROWS = "lunaris_qs_shared_qqs_rows"
    const val TWO_ROW_HEADER = "lunaris_qs_two_row_header"
    const val SPLIT_QS_PAGES = "lunaris_qs_split_pages"
    const val SPLIT_QS_PAGE_INDICATOR_ON_LEFT = "lunaris_qs_split_page_indicator_on_left"
    const val PANEL_SWIPE_ENABLED = "lunaris_qs_panel_swipe_enabled"
    const val SHOW_NOTIFICATION_MEDIA = "ax_qs_show_notification_media"
    const val QUICK_PANEL_ON_LEFT = "ax_qs_quick_panel_on_left"
    const val INDEPENDENT_LANDSCAPE_LAYOUT = "lunaris_qs_independent_landscape_layout"

    const val TILE_GAP = "ax_qs_tile_gap"
    const val SIDE_PADDING = "ax_qs_side_padding"
    const val TOP_PADDING = "ax_qs_top_padding"
    const val HEADER_TOP_OFFSET = "ax_qs_header_top_offset"

    const val SYSTEM_SPLIT_SHADE = "qs_split_shade"
    const val SYSTEM_DATA_USAGE = "qs_show_data_usage_tile"
    const val SYSTEM_DUAL_TARGET = "dual_target_tile_style"
    const val SYSTEM_MIST_ENABLED = "qs_mist_enabled"
    const val SYSTEM_QS_BLUR = "qs_blur_enabled"

    const val DEFAULT_TILE_STROKE_WIDTH = 7
    const val DEFAULT_SLIDER_STROKE_WIDTH = 4
    const val DEFAULT_TILE_GAP = 20
    const val DEFAULT_SIDE_PADDING = 24
    const val DEFAULT_TOP_PADDING = 8
    const val DEFAULT_HEADER_TOP_OFFSET = 0
    const val MAX_SIDE_PADDING = 40

    const val ANIMATION_STYLE_MIUI = 1

    const val TILE_STYLE_PILL = 0
    const val TILE_STYLE_ROUNDED = 1
    const val TILE_STYLE_DYNAMIC = 2
    const val TILE_STYLE_DYNAMIC_INVERTED = 3

    const val SLIDER_STYLE_EXPRESSIVE = 0
    const val SLIDER_STYLE_CLASSIC = 1
    const val SLIDER_STYLE_ROUNDED = 2
    const val SLIDER_STYLE_PILL_FLAT = 3
    const val SLIDER_STYLE_ROUNDED_FLAT = 4

    enum class Spacing(val key: String, val landscapeKey: String, val default: Int) {
        TILE_GAP(ModularQsKeys.TILE_GAP, "ax_qs_landscape_tile_gap", DEFAULT_TILE_GAP),
        SIDE_PADDING(
            ModularQsKeys.SIDE_PADDING, "ax_qs_landscape_side_padding", DEFAULT_SIDE_PADDING
        ),
        TOP_PADDING(ModularQsKeys.TOP_PADDING, "ax_qs_landscape_top_padding", DEFAULT_TOP_PADDING),
        HEADER_TOP_OFFSET(
            ModularQsKeys.HEADER_TOP_OFFSET,
            "ax_qs_landscape_header_top_offset",
            DEFAULT_HEADER_TOP_OFFSET,
        );

        fun read(resolver: ContentResolver, landscape: Boolean): Int {
            val portrait = secureInt(resolver, key, default)
            return if (landscape) secureInt(resolver, landscapeKey, portrait) else portrait
        }

        fun pinLandscape(resolver: ContentResolver) {
            if (isLandscapeIndependent(resolver) &&
                secureOptionalInt(resolver, landscapeKey) == null
            ) {
                putSecureInt(resolver, landscapeKey, read(resolver, landscape = false))
            }
        }
    }

    enum class Layout(val prefix: String, val labelsKey: String?) {
        QQS("ax_qqs", null),
        QS("ax_qs", "ax_qs_show_tile_labels"),
        QS_NETWORK("ax_qs_network", "ax_qs_network_show_tile_labels"),
        QS_CUSTOM("ax_qs_custom", "ax_qs_custom_show_tile_labels"),
        SPLIT_SHADE("ax_qs_split_shade", "ax_qs_split_shade_show_tile_labels");

        val controlColumnsKey get() = "${prefix}_control_columns"
        val tileColumnsKey get() = "${prefix}_tile_columns"
        val tileRowsKey get() = "${prefix}_tile_rows"
        val brightnessStyleKey get() = "${prefix}_brightness_vertical_slider_style"
        val volumeStyleKey get() = "${prefix}_volume_vertical_slider_style"
        val flashlightStyleKey get() = "${prefix}_flashlight_slider_style"
        val defaultRows get() = if (this == QQS) 2 else 3
    }

    private val observedKeys: Set<String> by lazy {
        setOf(
            COMPACT_STYLE, SHOW_WEATHER, SHOW_CARRIER_LABEL, CUSTOM_CARRIER_LABEL,
            SHOW_SLIDER_PERCENTAGE, SMOOTH_VOLUME_SLIDER, FLUID_SLIDER_ANIMATION, ARC_FLASHLIGHT,
            AUTO_HIDE_TILE_PAGE_INDICATOR, TILE_STYLE, BLUETOOTH_TILE_STYLE, MEDIA_STYLE,
            MEDIA_WIDE_STYLE, MEDIA_MOTION_ART, MEDIA_TILE_STATUS_GLOW,
            NOTIFICATION_MEDIA_STATUS_GLOW, ICON_ONLY_ACTIVE_COLOR, LEGACY_STROKE_STYLE,
            TILE_STROKE_STYLE, TILE_STROKE_WIDTH, SLIDER_STROKE_STYLE, SLIDER_STROKE_WIDTH,
            COS_TILE_BACKGROUND, GRADIENT_ENABLED, GRADIENT_SLIDER_ONLY, GRADIENT_COLOR_MODE,
            GRADIENT_AUTO_STYLE, GRADIENT_ROTATION, GRADIENT_START_COLOR, GRADIENT_END_COLOR,
            TILE_BG_GRADIENT_ENABLED, TILE_BG_GRADIENT_NOTIFICATIONS, TILE_BG_GRADIENT_COLOR_MODE,
            TILE_BG_GRADIENT_AUTO_STYLE, TILE_BG_GRADIENT_ROTATION, TILE_BG_GRADIENT_START_COLOR,
            TILE_BG_GRADIENT_END_COLOR, QS_ANIMATION_STYLE,
            SHARED_QS_LAYOUT, SHARED_QQS_ROWS, TWO_ROW_HEADER, SPLIT_QS_PAGES,
            SPLIT_QS_PAGE_INDICATOR_ON_LEFT, PANEL_SWIPE_ENABLED, SHOW_NOTIFICATION_MEDIA,
            QUICK_PANEL_ON_LEFT, INDEPENDENT_LANDSCAPE_LAYOUT, TILE_GAP, SIDE_PADDING,
            TOP_PADDING, HEADER_TOP_OFFSET, SYSTEM_SPLIT_SHADE, SYSTEM_DATA_USAGE,
            SYSTEM_DUAL_TARGET, SYSTEM_MIST_ENABLED, SYSTEM_QS_BLUR,
        ) + Spacing.entries.map { it.landscapeKey } + RimOption.entries.map { it.key } +
            Layout.entries.flatMap { layout ->
                listOfNotNull(
                    layout.controlColumnsKey, layout.tileColumnsKey, layout.tileRowsKey,
                    layout.brightnessStyleKey, layout.volumeStyleKey, layout.flashlightStyleKey,
                    layout.labelsKey,
                )
            }
    }

    fun isObserved(uri: Uri?): Boolean = uri?.lastPathSegment?.let(observedKeys::contains) ?: true

    fun isMistEnabled(resolver: ContentResolver): Boolean =
        systemInt(resolver, SYSTEM_MIST_ENABLED, 0) == 1

    fun isShadeBlurEnabled(resolver: ContentResolver): Boolean =
        systemInt(resolver, SYSTEM_QS_BLUR, 1) != 0

    fun secureInt(resolver: ContentResolver, key: String, default: Int): Int =
        Settings.Secure.getIntForUser(resolver, key, default, UserHandle.USER_CURRENT)

    fun secureBool(resolver: ContentResolver, key: String, default: Boolean): Boolean =
        secureInt(resolver, key, if (default) 1 else 0) != 0

    fun secureOptionalInt(resolver: ContentResolver, key: String): Int? =
        Settings.Secure.getStringForUser(resolver, key, UserHandle.USER_CURRENT)?.toIntOrNull()

    fun putSecureInt(resolver: ContentResolver, key: String, value: Int) {
        Settings.Secure.putIntForUser(resolver, key, value, UserHandle.USER_CURRENT)
    }

    fun clearSecure(resolver: ContentResolver, key: String) {
        Settings.Secure.putStringForUser(resolver, key, null, UserHandle.USER_CURRENT)
    }

    fun systemInt(resolver: ContentResolver, key: String, default: Int): Int =
        Settings.System.getIntForUser(resolver, key, default, UserHandle.USER_CURRENT)

    fun isSeparate(resolver: ContentResolver): Boolean =
        systemInt(resolver, SYSTEM_SPLIT_SHADE, 0) == 1

    fun isLandscapeIndependent(resolver: ContentResolver): Boolean =
        secureBool(resolver, INDEPENDENT_LANDSCAPE_LAYOUT, true)

    fun tileStrokeStyle(resolver: ContentResolver, key: String): Boolean =
        secureInt(resolver, key, secureInt(resolver, LEGACY_STROKE_STYLE, 0)) != 0
}

enum class RimOption(
    suffix: String,
    val default: Int,
    val range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE,
) {
    ENABLED("enabled", 0, 0..1),
    NOTIFICATIONS("notifications", 0, 0..1),
    THICKNESS("thickness_tenths", 8, 0..240),
    GLOW_DEPTH("glow_depth_tenths", 125, 0..320),
    GLOW_OPACITY("glow_opacity", 30, 0..100),
    TOP_OPACITY("top_opacity", 14, 0..100),
    BOTTOM_OPACITY("bottom_opacity", 50, 0..100),
    SIDE_OPACITY("side_opacity", 0, 0..100),
    CORNER_WIDTH("corner_width", 100, 0..100),
    CORNER_OPACITY("corner_opacity", 80, 0..100),
    CORNER_TAPER("corner_taper_tenths", 68, 1..100),
    INSET("inset_tenths", 0, 0..240),
    RADIUS("radius", -1, -1..64),
    INTENSITY("intensity", 75, 0..100),
    DIRECTION("direction", 0, 0..360),
    SPREAD("spread", 360, 1..360),
    COLOR_MODE("color_mode", 0, 0..2),
    START_COLOR("start_color", 0xFFFFFFFF.toInt()),
    END_COLOR("end_color", 0xFF80BFFF.toInt()),
    GRADIENT_DIRECTION("gradient_direction", 0, 0..360),
    GRADIENT_MIDPOINT("gradient_midpoint", 50, 1..99);

    val key = "ax_qs_tile_rim_$suffix"

    companion object {
        const val SOLID = 0
        const val LINEAR = 1
        const val SWEEP = 2
    }
}

data class RimValues(private val values: Map<RimOption, Int> = emptyMap()) {
    operator fun get(option: RimOption): Int =
        (values[option] ?: option.default).coerceIn(option.range)

    val enabled: Boolean
        get() = this[RimOption.ENABLED] != 0

    companion object {
        fun read(resolver: ContentResolver): RimValues =
            RimValues(
                RimOption.entries.associateWith {
                    ModularQsKeys.secureInt(resolver, it.key, it.default)
                }
            )
    }
}
