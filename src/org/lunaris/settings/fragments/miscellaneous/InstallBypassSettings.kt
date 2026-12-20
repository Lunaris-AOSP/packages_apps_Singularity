/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.miscellaneous

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.internal.util.lunaris.InstallBypassUtils
import com.android.internal.util.lunaris.VibrationUtils
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

@SearchIndexable
class InstallBypassSettings : SettingsPreferenceFragment() {

    private var warningDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.install_bypass_settings)

        val usePrevSigPref = findPreference<TwoStatePreference>(
            InstallBypassUtils.PROP_USE_PREVIOUS_SIGNATURES
        )
        usePrevSigPref?.setOnPreferenceChangeListener { _, newValue ->
            if (newValue as Boolean) {
                warningDialog?.dismiss()
                warningDialog = AlertDialog.Builder(requireContext())
                    .setTitle(R.string.install_bypass_use_previous_signatures_title)
                    .setMessage(R.string.install_bypass_use_previous_signatures_warning)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        usePrevSigPref.isChecked = true
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                false
            } else {
                true
            }
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != null) {
            VibrationUtils.triggerVibration(context, 3)
        }
        return super.onPreferenceTreeClick(preference)
    }

    override fun onPause() {
        warningDialog?.dismiss()
        warningDialog = null
        super.onPause()
    }

    override fun getMetricsCategory() = MetricsEvent.LUNARIS

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.install_bypass_settings) {
                override fun isPageSearchEnabled(context: Context): Boolean = false
            }
    }
}
