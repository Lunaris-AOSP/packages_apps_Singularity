/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.miscellaneous

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Bundle
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

@SearchIndexable
class MotionCuesSettings : SettingsPreferenceFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.motion_cues_settings)
    }

    override fun getMetricsCategory() = MetricsEvent.LUNARIS

    companion object {
        @JvmStatic
        fun isSupported(context: Context): Boolean {
            val sensors = context.getSystemService(SensorManager::class.java) ?: return false
            return sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) != null &&
                sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null
        }

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.motion_cues_settings) {
                override fun isPageSearchEnabled(context: Context) = isSupported(context)
            }
    }
}
