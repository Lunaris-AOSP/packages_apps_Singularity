/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import androidx.annotation.XmlRes
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable
import com.android.settingslib.widget.LayoutPreference
import org.lunaris.settings.preferences.SecureSettingListPreference
import org.lunaris.settings.preferences.SecureSettingSeekBarPreference
import org.lunaris.settings.preferences.SecureSettingsStore
import org.lunaris.settings.utils.pinPreview
import org.lunaris.settings.fragments.quicksettings.modular.ModularQsKeys as Keys

abstract class ModularQsPage(@param:XmlRes private val xml: Int) : SettingsPreferenceFragment() {
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { if (isAdded) updateState() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (!Keys.isObserved(uri)) return
            handler.removeCallbacks(refresh)
            handler.post(refresh)
        }
    }

    private var pinnedPreview: ModularQsPreviewView? = null

    protected val resolver: ContentResolver
        get() = requireContext().contentResolver

    protected val preview: ModularQsPreviewView?
        get() = pinnedPreview
            ?: findPreference<LayoutPreference>(PREVIEW_KEY)
                ?.findViewById<ModularQsPreviewView>(R.id.modular_qs_preview_view)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBeforeInflate()
        addPreferencesFromResource(xml)
        onPreferencesCreated()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        pinnedPreview = pinPreview(PREVIEW_KEY, R.layout.modular_qs_preview)
            ?.findViewById<ModularQsPreviewView>(R.id.modular_qs_preview_view)
        pinnedPreview?.maxHeight =
            (resources.displayMetrics.heightPixels * PINNED_PREVIEW_HEIGHT_FRACTION).toInt()
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        resolver.registerContentObserver(
            Settings.Secure.CONTENT_URI, true, observer, UserHandle.USER_CURRENT
        )
        resolver.registerContentObserver(
            Settings.System.CONTENT_URI, true, observer, UserHandle.USER_CURRENT
        )
        updateState()
    }

    override fun onPause() {
        resolver.unregisterContentObserver(observer)
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onDestroyView() {
        pinnedPreview = null
        super.onDestroyView()
    }

    protected open fun onBeforeInflate() {}

    protected open fun onPreferencesCreated() {}

    protected open fun updateState() {}

    protected fun visible(key: String, visible: Boolean) {
        findPreference<Preference>(key)?.isVisible = visible
    }

    protected fun enabled(key: String, enabled: Boolean) {
        findPreference<Preference>(key)?.isEnabled = enabled
    }

    protected fun color(key: String, fallback: () -> Int) {
        findPreference<ModularQsColorPreference>(key)?.fallbackColor = fallback
    }

    override fun getMetricsCategory(): Int = MetricsEvent.LUNARIS

    private companion object {
        const val PREVIEW_KEY = "modular_qs_preview"
        const val PINNED_PREVIEW_HEIGHT_FRACTION = 0.36f
    }
}

class ModularQsSearchIndexProvider(@XmlRes xml: Int) : BaseSearchIndexProvider(xml) {
    override fun isPageSearchEnabled(context: Context): Boolean =
        Keys.isMistEnabled(context.contentResolver)
}

@SearchIndexable
class ModularQsSettings : ModularQsPage(R.xml.modular_qs_settings) {
    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_settings)
    }
}

@SearchIndexable
class ModularQsAppearanceSettings : ModularQsPage(R.xml.modular_qs_appearance) {

    override fun onBeforeInflate() {
        for (key in arrayOf(Keys.TILE_STROKE_STYLE, Keys.SLIDER_STROKE_STYLE)) {
            val unset =
                Settings.Secure.getStringForUser(resolver, key, UserHandle.USER_CURRENT) == null
            if (unset && Keys.secureBool(resolver, Keys.LEGACY_STROKE_STYLE, false)) {
                Keys.putSecureInt(resolver, key, 1)
            }
        }
    }

    override fun onPreferencesCreated() {
        findPreference<SwitchPreferenceCompat>(STEP_VOLUME)?.apply {
            isChecked = !Keys.secureBool(resolver, Keys.SMOOTH_VOLUME_SLIDER, false)
            setOnPreferenceChangeListener { _, value ->
                val smooth = if (value as Boolean) 0 else 1
                Keys.putSecureInt(resolver, Keys.SMOOTH_VOLUME_SLIDER, smooth)
                true
            }
        }
        findPreference<EditTextPreference>(Keys.CUSTOM_CARRIER_LABEL)?.apply {
            text = carrierLabel()
            setOnBindEditTextListener { it.setSingleLine(true) }
            setOnPreferenceChangeListener { _, value ->
                val label = (value as String).lineSequence().joinToString(" ").trim()
                Settings.Secure.putStringForUser(
                    resolver, Keys.CUSTOM_CARRIER_LABEL, label, UserHandle.USER_CURRENT
                )
                text = label
                updateState()
                false
            }
        }
        visible(Keys.ARC_FLASHLIGHT, supportsFlashStrength(requireContext()))
    }

    override fun updateState() {
        val separate = Keys.isSeparate(resolver)
        enabled(Keys.COMPACT_STYLE, !separate)
        findPreference<EditTextPreference>(Keys.CUSTOM_CARRIER_LABEL)?.apply {
            isEnabled = Keys.secureBool(resolver, Keys.SHOW_CARRIER_LABEL, true)
            summary = carrierLabel().ifEmpty {
                getString(R.string.modular_qs_default_carrier_label)
            }
        }
        enabled(
            Keys.NOTIFICATION_MEDIA_STATUS_GLOW,
            separate && Keys.secureInt(resolver, Keys.SHOW_NOTIFICATION_MEDIA, 1) != 0,
        )
        enabled(Keys.TILE_STROKE_WIDTH, Keys.tileStrokeStyle(resolver, Keys.TILE_STROKE_STYLE))
        enabled(Keys.SLIDER_STROKE_WIDTH, Keys.tileStrokeStyle(resolver, Keys.SLIDER_STROKE_STYLE))
    }

    private fun carrierLabel(): String =
        Settings.Secure.getStringForUser(
            resolver, Keys.CUSTOM_CARRIER_LABEL, UserHandle.USER_CURRENT
        )?.trim().orEmpty()

    companion object {
        private const val STEP_VOLUME = "modular_qs_step_based_volume"

        private fun supportsFlashStrength(context: Context): Boolean =
            runCatching {
                val manager = context.getSystemService(CameraManager::class.java)
                    ?: return@runCatching false
                manager.cameraIdList.any { id ->
                    val characteristics = manager.getCameraCharacteristics(id)
                    characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        (characteristics.get(
                            CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL
                        ) ?: 1) > 1
                }
            }.getOrDefault(false)

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_appearance)
    }
}

@SearchIndexable
class ModularQsActiveGradientSettings : ModularQsPage(R.xml.modular_qs_active_gradient) {

    override fun onPreferencesCreated() {
        color(Keys.GRADIENT_START_COLOR) { ModularQsTheme.read(requireContext()).primary }
        color(Keys.GRADIENT_END_COLOR) { ModularQsTheme.read(requireContext()).secondary }
    }

    override fun updateState() {
        val enabled = Keys.secureBool(resolver, Keys.GRADIENT_ENABLED, false)
        val manual = Keys.secureInt(resolver, Keys.GRADIENT_COLOR_MODE, 0) == 1
        enabled(Keys.GRADIENT_SLIDER_ONLY, enabled)
        enabled(Keys.GRADIENT_COLOR_MODE, enabled)
        enabled(Keys.GRADIENT_ROTATION, enabled)
        visible(Keys.GRADIENT_AUTO_STYLE, enabled && !manual)
        visible(Keys.GRADIENT_START_COLOR, enabled && manual)
        visible(Keys.GRADIENT_END_COLOR, enabled && manual)
    }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            ModularQsSearchIndexProvider(R.xml.modular_qs_active_gradient)
    }
}

@SearchIndexable
class ModularQsTileBackgroundSettings : ModularQsPage(R.xml.modular_qs_tile_background) {

    override fun onPreferencesCreated() {
        color(Keys.TILE_BG_GRADIENT_START_COLOR) {
            ModularQsTheme.read(requireContext()).tileBackgroundStart
        }
        color(Keys.TILE_BG_GRADIENT_END_COLOR) {
            ModularQsTheme.read(requireContext()).tileBackgroundEnd
        }
    }

    override fun updateState() {
        val cos = Keys.secureBool(resolver, Keys.COS_TILE_BACKGROUND, false)
        val enabled = Keys.secureBool(resolver, Keys.TILE_BG_GRADIENT_ENABLED, false)
        val controls = enabled && !cos
        val manual = Keys.secureInt(resolver, Keys.TILE_BG_GRADIENT_COLOR_MODE, 0) == 1
        findPreference<Preference>(Keys.TILE_BG_GRADIENT_ENABLED)?.apply {
            isEnabled = !cos
            setSummary(
                if (cos) R.string.modular_qs_cos_override_summary
                else R.string.modular_qs_tile_bg_enabled_summary
            )
        }
        enabled(Keys.TILE_BG_GRADIENT_NOTIFICATIONS, controls)
        enabled(Keys.TILE_BG_GRADIENT_COLOR_MODE, controls)
        enabled(Keys.TILE_BG_GRADIENT_AUTO_STYLE, controls)
        enabled(Keys.TILE_BG_GRADIENT_START_COLOR, controls)
        enabled(Keys.TILE_BG_GRADIENT_END_COLOR, controls)
        enabled(Keys.TILE_BG_GRADIENT_ROTATION, controls)
        visible(Keys.TILE_BG_GRADIENT_AUTO_STYLE, enabled && !manual)
        visible(Keys.TILE_BG_GRADIENT_START_COLOR, enabled && manual)
        visible(Keys.TILE_BG_GRADIENT_END_COLOR, enabled && manual)
    }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            ModularQsSearchIndexProvider(R.xml.modular_qs_tile_background)
    }
}

@SearchIndexable
class ModularQsRimSettings : ModularQsPage(R.xml.modular_qs_rim) {

    override fun onPreferencesCreated() {
        color(RimOption.START_COLOR.key) { RimOption.START_COLOR.default }
        color(RimOption.END_COLOR.key) { RimOption.END_COLOR.default }
    }

    override fun updateState() {
        val cos = Keys.secureBool(resolver, Keys.COS_TILE_BACKGROUND, false)
        val rim = RimValues.read(resolver)
        val shown = rim.enabled && !cos
        findPreference<Preference>(RimOption.ENABLED.key)?.apply {
            isEnabled = !cos
            summary = if (cos) getString(R.string.modular_qs_cos_override_summary) else null
        }
        visible(RimOption.NOTIFICATIONS.key, shown)
        visible(SHAPE_CATEGORY, shown)
        visible(LIGHT_CATEGORY, shown)
        visible(COLOR_CATEGORY, shown)
        val mode = rim[RimOption.COLOR_MODE]
        enabled(RimOption.DIRECTION.key, rim[RimOption.SPREAD] < 360)
        visible(RimOption.END_COLOR.key, mode != RimOption.SOLID)
        visible(RimOption.GRADIENT_DIRECTION.key, mode != RimOption.SOLID)
        visible(RimOption.GRADIENT_MIDPOINT.key, mode != RimOption.SOLID)
        findPreference<Preference>(RimOption.START_COLOR.key)?.setTitle(
            if (mode == RimOption.SOLID) R.string.modular_qs_rim_color
            else R.string.modular_qs_gradient_start_color
        )
        findPreference<Preference>(RimOption.GRADIENT_MIDPOINT.key)?.setTitle(
            if (mode == RimOption.SWEEP) R.string.modular_qs_rim_end_position
            else R.string.modular_qs_rim_midpoint
        )
    }

    companion object {
        private const val SHAPE_CATEGORY = "modular_qs_rim_shape_category"
        private const val LIGHT_CATEGORY = "modular_qs_rim_light_category"
        private const val COLOR_CATEGORY = "modular_qs_rim_color_category"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_rim)
    }
}

@SearchIndexable
class ModularQsSpacingSettings : ModularQsPage(R.xml.modular_qs_spacing) {

    override fun onPreferencesCreated() {
        for (spacing in Keys.Spacing.entries) {
            findPreference<Preference>(spacing.key)?.setOnPreferenceChangeListener { _, _ ->
                spacing.pinLandscape(resolver)
                preview?.landscapeSpacing = false
                true
            }
            findPreference<SecureSettingSeekBarPreference>(spacing.landscapeKey)?.apply {
                setValue(spacing.read(resolver, landscape = true))
                setOnPreferenceChangeListener { _, _ ->
                    preview?.landscapeSpacing = true
                    true
                }
            }
        }
    }

    override fun updateState() {
        val landscape = Keys.isLandscapeIndependent(resolver)
        visible(LANDSCAPE_CATEGORY, landscape)
        findPreference<Preference>(PORTRAIT_CATEGORY)?.setTitle(
            if (landscape) R.string.modular_qs_spacing_portrait
            else R.string.modular_qs_spacing_title
        )
        if (!landscape) preview?.landscapeSpacing = false
    }

    companion object {
        private const val PORTRAIT_CATEGORY = "modular_qs_spacing_portrait_category"
        private const val LANDSCAPE_CATEGORY = "modular_qs_spacing_landscape_category"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_spacing)
    }
}

@SearchIndexable
class ModularQsBehaviorSettings : ModularQsPage(R.xml.modular_qs_behavior) {

    override fun onBeforeInflate() {
        val legacyMiui =
            Keys.secureBool(resolver, Keys.LEGACY_MIUI_ANIMATION, false) ||
                Keys.secureBool(resolver, Keys.LEGACY_MIUI_SPLIT_ANIMATION, false)
        if (legacyMiui && Keys.secureOptionalInt(resolver, Keys.QS_ANIMATION_STYLE) == null) {
            Keys.putSecureInt(resolver, Keys.QS_ANIMATION_STYLE, Keys.ANIMATION_STYLE_MIUI)
        }
    }

    override fun onPreferencesCreated() {
        findPreference<Preference>(Keys.SPLIT_QS_PAGES)?.setOnPreferenceChangeListener { _, value ->
            if (value as Boolean) {
                Keys.Spacing.SIDE_PADDING.pinLandscape(resolver)
                Keys.putSecureInt(resolver, Keys.SIDE_PADDING, Keys.MAX_SIDE_PADDING)
            }
            true
        }
    }

    override fun updateState() {
        val separate = Keys.isSeparate(resolver)
        val shared = Keys.secureBool(resolver, Keys.SHARED_QS_LAYOUT, false)
        val pages = Keys.secureBool(resolver, Keys.SPLIT_QS_PAGES, false)
        enabled(Keys.SHARED_QS_LAYOUT, !separate)
        visible(Keys.SHARED_QQS_ROWS, shared && !separate)
        visible(Keys.TWO_ROW_HEADER, separate)
        visible(Keys.SPLIT_QS_PAGES, separate)
        visible(Keys.SPLIT_QS_PAGE_INDICATOR_ON_LEFT, separate && pages)
        enabled(Keys.PANEL_SWIPE_ENABLED, separate)
        enabled(Keys.SHOW_NOTIFICATION_MEDIA, separate)
        enabled(Keys.QUICK_PANEL_ON_LEFT, separate)
    }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_behavior)
    }
}

@SearchIndexable
class ModularQsLayoutSettings : ModularQsPage(R.xml.modular_qs_layout) {

    override fun onPreferencesCreated() {
        val context = requireContext()
        val styleEntries = resources.getStringArray(R.array.modular_qs_slider_style_entries)
        val styleValues = resources.getStringArray(R.array.modular_qs_five_values)
        Keys.Layout.entries.forEachIndexed { index, layout ->
            val category = PreferenceCategory(context).apply {
                key = categoryKey(layout)
                setTitle(layoutTitle(layout))
                order = index + 1
            }
            preferenceScreen.addPreference(category)
            category.addPreference(list(context, layout.controlColumnsKey,
                R.string.modular_qs_control_columns,
                choices(getString(R.string.modular_qs_automatic_count, CONTROL_COLUMNS), 2..4)))
            category.addPreference(list(context, layout.tileColumnsKey,
                R.string.modular_qs_tile_columns,
                choices(getString(R.string.modular_qs_automatic), 2..6)))
            category.addPreference(list(context, layout.tileRowsKey,
                R.string.modular_qs_tile_rows,
                choices(getString(R.string.modular_qs_automatic_count, layout.defaultRows), 1..3)))
            for ((key, title) in listOf(
                layout.brightnessStyleKey to R.string.modular_qs_brightness_style,
                layout.volumeStyleKey to R.string.modular_qs_volume_style,
                layout.flashlightStyleKey to R.string.modular_qs_flashlight_style,
            )) {
                category.addPreference(list(context, key, title, styleEntries to styleValues))
            }
            layout.labelsKey?.let { labelsKey ->
                category.addPreference(SwitchPreferenceCompat(context).apply {
                    key = labelsKey
                    preferenceDataStore = SecureSettingsStore(context.contentResolver)
                    setTitle(R.string.modular_qs_tile_labels)
                    setDefaultValue(true)
                })
            }
        }
    }

    override fun updateState() {
        val separate = Keys.isSeparate(resolver)
        val shared = Keys.secureBool(resolver, Keys.SHARED_QS_LAYOUT, false) && !separate
        val landscape = Keys.isLandscapeIndependent(resolver)
        val pages = separate && Keys.secureBool(resolver, Keys.SPLIT_QS_PAGES, false)
        visible(categoryKey(Keys.Layout.QQS), !shared)
        visible(categoryKey(Keys.Layout.QS_NETWORK), pages)
        visible(categoryKey(Keys.Layout.QS_CUSTOM), pages)
        visible(categoryKey(Keys.Layout.SPLIT_SHADE), landscape)
    }

    private fun list(
        context: Context,
        key: String,
        title: Int,
        options: Pair<Array<String>, Array<String>>,
    ): ListPreference =
        SecureSettingListPreference(context).apply {
            this.key = key
            setTitle(title)
            entries = options.first
            entryValues = options.second
            setDialogTitle(title)
            setDefaultValue(options.second.first())
        }

    private fun choices(automatic: String, range: IntRange): Pair<Array<String>, Array<String>> =
        (arrayOf(automatic) + range.map(Int::toString)) to
            (arrayOf("0") + range.map(Int::toString))

    private fun categoryKey(layout: Keys.Layout) = "modular_qs_layout_${layout.prefix}"

    private fun layoutTitle(layout: Keys.Layout): Int =
        when (layout) {
            Keys.Layout.QQS -> R.string.modular_qs_layout_top
            Keys.Layout.QS -> R.string.modular_qs_layout_full
            Keys.Layout.QS_NETWORK -> R.string.modular_qs_layout_network
            Keys.Layout.QS_CUSTOM -> R.string.modular_qs_layout_custom
            Keys.Layout.SPLIT_SHADE -> R.string.modular_qs_layout_landscape
        }

    companion object {
        private const val CONTROL_COLUMNS = 4

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER = ModularQsSearchIndexProvider(R.xml.modular_qs_layout)
    }
}
