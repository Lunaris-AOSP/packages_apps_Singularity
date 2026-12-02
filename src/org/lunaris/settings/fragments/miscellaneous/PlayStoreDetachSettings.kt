/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.miscellaneous

import android.content.ContentResolver
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings.Global
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.SearchView
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.SimpleItemAnimator
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.internal.util.lunaris.VibrationUtils
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable
import java.util.concurrent.Executors

@SearchIndexable
class PlayStoreDetachSettings : SettingsPreferenceFragment() {

    private data class AppEntry(
        val packageName: String,
        val label: String,
        val icon: Drawable,
        val isSystem: Boolean,
    )

    private lateinit var appsCategory: PreferenceCategory
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var allApps: List<AppEntry> = emptyList()
    private var selectedPackages: MutableSet<String> = mutableSetOf()
    private var showSystemApps = false
    private var searchQuery = ""
    private var isLoading = false
    private var hasLoaded = false
    private var loadGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.play_store_detach)
        setHasOptionsMenu(true)
        appsCategory = findPreference(KEY_APPS_CATEGORY)!!
        if (savedInstanceState != null) {
            showSystemApps = savedInstanceState.getBoolean(STATE_SHOW_SYSTEM, false)
            searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY, "")
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (listView?.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_SYSTEM, showSystemApps)
        outState.putString(STATE_SEARCH_QUERY, searchQuery)
    }

    override fun onResume() {
        super.onResume()
        if (hasLoaded) {
            syncSelectionFromSettings()
        } else {
            loadApps()
        }
    }

    override fun onPause() {
        loadGeneration++
        super.onPause()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != null) {
            VibrationUtils.triggerVibration(context, 3)
        }
        return super.onPreferenceTreeClick(preference)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.play_store_detach_menu, menu)

        val searchItem = menu.findItem(R.id.search)
        val searchView = searchItem?.actionView as? SearchView
        searchView?.apply {
            maxWidth = Integer.MAX_VALUE
            queryHint = getString(R.string.search)
            if (searchQuery.isNotEmpty()) {
                searchItem.expandActionView()
                setQuery(searchQuery, false)
                clearFocus()
            }
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean {
                    updateSearchQuery(query)
                    return true
                }

                override fun onQueryTextChange(newText: String?): Boolean {
                    updateSearchQuery(newText)
                    return true
                }
            })
        }

        updateMenuVisibility(menu)
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)
        updateMenuVisibility(menu)
    }

    private fun updateMenuVisibility(menu: Menu) {
        menu.findItem(R.id.show_system)?.isVisible = !showSystemApps
        menu.findItem(R.id.hide_system)?.isVisible = showSystemApps
    }

    private fun updateSearchQuery(query: String?) {
        val normalized = query.orEmpty().trim()
        if (normalized == searchQuery) return
        searchQuery = normalized
        renderAppList()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.show_system -> {
                showSystemApps = true
                activity?.invalidateOptionsMenu()
                renderAppList()
                true
            }
            R.id.hide_system -> {
                showSystemApps = false
                activity?.invalidateOptionsMenu()
                renderAppList()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun readSelected(resolver: ContentResolver): MutableSet<String> =
        Global.getString(resolver, Global.PLAY_STORE_DETACH_APPS).orEmpty()
            .split(':')
            .filter(String::isNotEmpty)
            .toMutableSet()

    private fun saveSelected(resolver: ContentResolver): Boolean =
        Global.putString(
            resolver,
            Global.PLAY_STORE_DETACH_APPS,
            selectedPackages.sorted().joinToString(":")
        )

    private fun syncSelectionFromSettings() {
        val context = context ?: return
        selectedPackages = readSelected(context.contentResolver)
        updateCategoryTitle()
        for (i in 0 until appsCategory.preferenceCount) {
            val pref = appsCategory.getPreference(i) as? SwitchPreferenceCompat ?: continue
            val pkg = pref.key?.removePrefix(KEY_APP_PREFIX) ?: continue
            val checked = pkg in selectedPackages
            if (pref.isChecked != checked) {
                pref.isChecked = checked
            }
        }
    }

    private fun loadApps() {
        val context = context ?: return
        val pm = context.packageManager
        val resolver = context.contentResolver
        val generation = ++loadGeneration

        isLoading = true
        renderLoadingState()

        executor.execute {
            val currentSelected = readSelected(resolver)
            val installed = pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            val entries = installed
                .asSequence()
                .filter { it.packageName !in RESERVED_PACKAGES }
                .filter { !it.isResourceOverlay }
                .map { info ->
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = info.loadLabel(pm).toString().ifBlank { info.packageName }
                    val icon = info.loadIcon(pm)
                    AppEntry(
                        packageName = info.packageName,
                        label = label,
                        icon = icon,
                        isSystem = isSystem,
                    )
                }
                .sortedWith(
                    compareByDescending<AppEntry> { it.packageName in currentSelected }
                        .thenBy { it.label.lowercase() }
                        .thenBy { it.packageName }
                )
                .toList()

            mainHandler.post {
                if (generation != loadGeneration || !isAdded) return@post
                isLoading = false
                hasLoaded = true
                allApps = entries
                selectedPackages = currentSelected
                if (!showSystemApps && entries.any { it.isSystem && it.packageName in selectedPackages }) {
                    showSystemApps = true
                    activity?.invalidateOptionsMenu()
                }
                renderAppList()
            }
        }
    }

    private fun renderLoadingState() {
        val context = context ?: return
        appsCategory.removeAll()
        appsCategory.title = getString(R.string.play_store_detach_apps)
        appsCategory.addPreference(Preference(context).apply {
            title = getString(R.string.play_store_detach_loading)
            isSelectable = false
            isPersistent = false
        })
    }

    private fun updateCategoryTitle() {
        val count = allApps.count { it.packageName in selectedPackages }
        appsCategory.title = if (count > 0) {
            getString(R.string.play_store_detach_apps_count, count)
        } else {
            getString(R.string.play_store_detach_apps)
        }
    }

    private fun renderAppList() {
        val context = context ?: return
        if (isLoading) return

        updateCategoryTitle()
        appsCategory.removeAll()

        val query = searchQuery.lowercase()
        val filtered = allApps
            .filter { showSystemApps || !it.isSystem || it.packageName in selectedPackages }
            .filter {
                query.isEmpty() ||
                    it.label.lowercase().contains(query) ||
                    it.packageName.lowercase().contains(query)
            }
            .sortedWith(
                compareByDescending<AppEntry> { it.packageName in selectedPackages }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName }
            )

        if (filtered.isEmpty()) {
            appsCategory.addPreference(Preference(context).apply {
                title = getString(R.string.play_store_detach_no_apps)
                isSelectable = false
                isPersistent = false
            })
            return
        }

        val resolver = context.contentResolver
        for (app in filtered) {
            val pref = SwitchPreferenceCompat(context).apply {
                key = "$KEY_APP_PREFIX${app.packageName}"
                title = app.label
                summary = app.packageName
                icon = app.icon
                isPersistent = false
                isIconSpaceReserved = true
                isChecked = app.packageName in selectedPackages
                setOnPreferenceChangeListener { _, newValue ->
                    val enabled = newValue as Boolean
                    val previous = HashSet(selectedPackages)
                    if (enabled) {
                        selectedPackages.add(app.packageName)
                    } else {
                        selectedPackages.remove(app.packageName)
                    }
                    if (saveSelected(resolver)) {
                        updateCategoryTitle()
                        true
                    } else {
                        selectedPackages = previous
                        Toast.makeText(
                            context,
                            R.string.play_store_detach_save_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                        false
                    }
                }
            }
            appsCategory.addPreference(pref)
        }
    }

    override fun getMetricsCategory() = MetricsEvent.LUNARIS

    companion object {
        private const val KEY_APPS_CATEGORY = "play_store_detach_apps_category"
        private const val KEY_APP_PREFIX = "detach_"
        private const val STATE_SHOW_SYSTEM = "show_system"
        private const val STATE_SEARCH_QUERY = "search_query"
        private val RESERVED_PACKAGES = setOf("android", "com.android.vending")

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = BaseSearchIndexProvider(R.xml.play_store_detach)
    }
}
