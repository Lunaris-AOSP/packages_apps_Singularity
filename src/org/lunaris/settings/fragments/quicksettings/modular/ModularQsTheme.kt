/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.Context
import android.content.res.Configuration
import android.view.WindowManager

class ModularQsTheme private constructor(
    val dark: Boolean,
    val blur: Boolean,
    val primary: Int,
    val secondary: Int,
    val onPrimary: Int,
    val surface: Int,
    val surfaceBright: Int,
    val surfaceContainerHigh: Int,
    val onSurface: Int,
    val effect1: Int,
    val effect2: Int,
    val backdropStart: Int,
    val backdropEnd: Int,
) {
    val tileBackgroundStart: Int
        get() = if (blur) effect1 else surfaceBright

    val tileBackgroundEnd: Int
        get() = if (blur) effect2 else surfaceContainerHigh

    companion object {
        fun read(context: Context): ModularQsTheme {
            val blur = context.getSystemService(WindowManager::class.java)
                ?.isCrossWindowBlurEnabled == true &&
                ModularQsKeys.isShadeBlurEnabled(context.contentResolver)
            val nightMode =
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val dark = nightMode == Configuration.UI_MODE_NIGHT_YES
            fun color(darkId: Int, lightId: Int) =
                context.getColor(if (dark) darkId else lightId)
            return ModularQsTheme(
                dark = dark,
                blur = blur,
                primary = color(android.R.color.system_primary_dark,
                    android.R.color.system_primary_light),
                secondary = color(android.R.color.system_secondary_dark,
                    android.R.color.system_secondary_light),
                onPrimary = color(android.R.color.system_on_primary_dark,
                    android.R.color.system_on_primary_light),
                surface = color(android.R.color.system_surface_dark,
                    android.R.color.system_surface_light),
                surfaceBright = color(android.R.color.system_surface_bright_dark,
                    android.R.color.system_surface_bright_light),
                surfaceContainerHigh = color(android.R.color.system_surface_container_high_dark,
                    android.R.color.system_surface_container_high_light),
                onSurface = color(android.R.color.system_on_surface_dark,
                    android.R.color.system_on_surface_light),
                effect1 = context.getColor(com.android.internal.R.color.surface_effect_1),
                effect2 = context.getColor(com.android.internal.R.color.surface_effect_2),
                backdropStart = color(android.R.color.system_accent3_800,
                    android.R.color.system_accent3_100),
                backdropEnd = color(android.R.color.system_accent1_900,
                    android.R.color.system_accent1_200),
            )
        }
    }
}
