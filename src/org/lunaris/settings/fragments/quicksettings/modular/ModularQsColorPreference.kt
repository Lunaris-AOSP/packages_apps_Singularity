/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import org.lunaris.settings.preferences.colorpicker.ColorPickerDialog
import java.util.Locale

class ModularQsColorPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : Preference(context, attrs) {

    var fallbackColor: () -> Int = { 0xFFFFFFFF.toInt() }
        set(value) {
            field = value
            notifyChanged()
        }

    init {
        isPersistent = false
        widgetLayoutResource = R.layout.modular_qs_color_widget
    }

    private val storedColor: Int?
        get() = ModularQsKeys.secureOptionalInt(context.contentResolver, key)

    val color: Int
        get() = storedColor ?: fallbackColor()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val current = color
        val swatch = holder.findViewById(R.id.modular_qs_color_swatch) as ImageView
        swatch.setImageDrawable(GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(current)
            setStroke(
                (context.resources.displayMetrics.density).toInt().coerceAtLeast(1),
                0x40808080,
            )
        })
        swatch.alpha = if (isEnabled) 1f else 0.38f
        val reset = holder.findViewById(R.id.modular_qs_color_reset) as ImageView
        reset.visibility = if (storedColor != null && isEnabled) View.VISIBLE else View.GONE
        reset.setOnClickListener {
            ModularQsKeys.clearSecure(context.contentResolver, key)
            notifyChanged()
        }
    }

    override fun getSummary(): CharSequence = format(color)

    override fun onClick() {
        ColorPickerDialog(context, color).apply {
            setAlphaSliderVisible(true)
            setOnColorChangedListener { picked ->
                ModularQsKeys.putSecureInt(context.contentResolver, key, picked)
                notifyChanged()
            }
        }.show()
    }

    private fun format(argb: Int): String {
        val alpha = (argb ushr 24) and 0xFF
        return if (alpha == 0xFF) {
            String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
        } else {
            String.format(Locale.ROOT, "#%08X", argb.toLong() and 0xFFFFFFFFL)
        }
    }
}
