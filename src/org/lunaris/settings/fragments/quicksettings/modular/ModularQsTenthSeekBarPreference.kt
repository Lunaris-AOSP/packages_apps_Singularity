/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.Context
import android.util.AttributeSet
import java.text.NumberFormat
import org.lunaris.settings.preferences.SecureSettingSeekBarPreference

class ModularQsTenthSeekBarPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SecureSettingSeekBarPreference(context, attrs) {

    override fun getTextValue(v: Int): String {
        if (mDefaultValueTextExists && mDefaultValueExists && v == mDefaultValue) {
            return mDefaultValueText
        }
        val format = NumberFormat.getNumberInstance().apply {
            isGroupingUsed = false
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
        return format.format(v / 10f) + mUnits
    }
}
