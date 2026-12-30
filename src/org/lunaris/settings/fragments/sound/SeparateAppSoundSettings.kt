/*
 * Copyright (C) 2026 Lunaris
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.sound

import android.app.AlertDialog
import android.content.ContentResolver
import android.icu.text.ListFormatter
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.widget.Toast
import androidx.preference.Preference
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable
import org.lunaris.settings.fragments.themes.AuroraApp
import org.lunaris.settings.fragments.themes.AuroraAppPicker
import org.lunaris.settings.fragments.themes.AuroraApps

/** Selects the apps that keep playing on the speaker while a game plays to Bluetooth. */
@SearchIndexable
class SeparateAppSoundSettings : SettingsPreferenceFragment() {
    private lateinit var appsPreference: Preference
    private var apps = emptyList<AuroraApp>()
    private var picker: AlertDialog? = null
    private var request = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.separate_app_sound_settings)
        appsPreference = findPreference<Preference>(Settings.Secure.SEPARATE_APP_SOUND_APPS)!!
        appsPreference.setOnPreferenceClickListener {
            pickApps()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        val generation = ++request
        appsPreference.isEnabled = apps.isNotEmpty()
        AuroraApps.load(context) { installed ->
            if (generation != request || !isResumed) return@load

            val user = Process.myUserHandle()
            apps = installed.filter { it.user == user && UserHandle.isApp(it.info.uid) }
            updateSummary(selected(context.contentResolver))
            appsPreference.isEnabled = true
        }
    }

    override fun onPause() {
        request++
        picker?.dismiss()
        picker = null
        super.onPause()
    }

    private fun pickApps() {
        val context = requireContext()
        val resolver = context.contentResolver
        val packages = selected(resolver)
        val initial = apps.map { it.info.packageName }.filterTo(mutableSetOf()) { it in packages }
        val ordered = apps.sortedByDescending { it.info.packageName in initial }
        picker = AuroraAppPicker.show(context, R.string.separate_app_sound_apps, ordered, initial,
            showSystemInitially = apps.any { it.isSystem && it.info.packageName in initial }) {
            val updated = (selected(resolver) - (initial - it)) + (it - initial)
            if (Settings.Secure.putStringForUser(resolver, Settings.Secure.SEPARATE_APP_SOUND_APPS,
                    updated.sorted().joinToString(":"), UserHandle.USER_CURRENT)) {
                updateSummary(updated)
            } else {
                Toast.makeText(context, R.string.hybrid_rendering_save_failed, Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }

    private fun updateSummary(packages: Set<String>) {
        val labels = apps.filter { it.info.packageName in packages }.map { it.label }
        appsPreference.summary = if (labels.isEmpty()) {
            getString(R.string.no_apps_selected)
        } else {
            resources.getQuantityString(R.plurals.hybrid_rendering_selection, labels.size,
                labels.size, ListFormatter.getInstance().format(labels))
        }
    }

    private fun selected(resolver: ContentResolver) =
        Settings.Secure.getStringForUser(resolver, Settings.Secure.SEPARATE_APP_SOUND_APPS,
            UserHandle.USER_CURRENT).orEmpty().split(':').filter(String::isNotEmpty).toSet()

    override fun getMetricsCategory() = MetricsEvent.LUNARIS

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            BaseSearchIndexProvider(R.xml.separate_app_sound_settings)
    }
}
