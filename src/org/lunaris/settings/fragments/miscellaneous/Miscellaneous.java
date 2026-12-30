/*
 * Copyright (C) 2016-2025 crDroid Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.lunaris.settings.fragments.miscellaneous;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Resources;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.UserHandle;
import android.view.View;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

import org.lunaris.settings.fragments.miscellaneous.SensorBlock;
import org.lunaris.settings.preferences.GlobalSettingPrimarySwitchPreference;
import org.lunaris.settings.preferences.SecureSettingPrimarySwitchPreference;
import org.lunaris.settings.preferences.SystemSettingPrimarySwitchPreference;

import java.util.List;

import lineageos.providers.LineageSettings;

import com.android.internal.util.lunaris.VibrationUtils;

import static org.lineageos.internal.util.DeviceKeysConstants.*;

@SearchIndexable
public class Miscellaneous extends SettingsPreferenceFragment implements
        Preference.OnPreferenceChangeListener {

    public static final String TAG = "Miscellaneous";

    private static final String POCKET_JUDGE = "pocket_judge";
    private static final String KEY_THREE_FINGERS_SWIPE = "three_fingers_swipe";
    private static final String KEY_MOTION_CUES = "motion_cues_enabled";
    private static final String KEY_LINK_CLEANER = "link_cleaner_enabled";
    private static final String KEY_FILE_DOCK = "file_dock_enabled";
    private static final String KEY_INSTALL_BYPASS = "install_bypass_settings";
    private static final long INSTALL_BYPASS_WARNING_DELAY_MS = 4000;

    private Preference mPocketJudge;
    private ListPreference mThreeFingersSwipeAction;
    private AlertDialog mInstallBypassDialog;
    private CountDownTimer mInstallBypassTimer;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        addPreferencesFromResource(R.xml.lunaris_settings_miscellaneous);

        final PreferenceScreen prefScreen = getPreferenceScreen();
        final Resources res = getResources();

        mPocketJudge = (Preference) prefScreen.findPreference(POCKET_JUDGE);
        boolean mPocketJudgeSupported = res.getBoolean(
                com.android.internal.R.bool.config_pocketModeSupported);
        if (!mPocketJudgeSupported)
            prefScreen.removePreference(mPocketJudge);

        Preference motionCues = findPreference(KEY_MOTION_CUES);
        if (motionCues != null && !MotionCuesSettings.isSupported(getContext())) {
            motionCues.setVisible(false);
        }

        Action threeFingersSwipeAction = Action.fromSettings(getContentResolver(),
                LineageSettings.System.KEY_THREE_FINGERS_SWIPE_ACTION,
                Action.NOTHING);
        mThreeFingersSwipeAction = initList(KEY_THREE_FINGERS_SWIPE, threeFingersSwipeAction);
    }

    @Override
    public void onResume() {
        super.onResume();
        GlobalSettingPrimarySwitchPreference sensorBlock = findPreference("sensor_block");
        if (sensorBlock != null) {
            sensorBlock.loadValue();
        }
        GlobalSettingPrimarySwitchPreference playStoreDetach =
                findPreference("play_store_detach_enabled");
        if (playStoreDetach != null) {
            playStoreDetach.loadValue();
        }
        SystemSettingPrimarySwitchPreference motionCues = findPreference(KEY_MOTION_CUES);
        if (motionCues != null) {
            motionCues.loadValue();
        }
        SecureSettingPrimarySwitchPreference linkCleaner = findPreference(KEY_LINK_CLEANER);
        if (linkCleaner != null) {
            linkCleaner.loadValue();
        }
        SecureSettingPrimarySwitchPreference fileDock = findPreference(KEY_FILE_DOCK);
        if (fileDock != null) {
            fileDock.loadValue();
        }
    }

    private ListPreference initList(String key, Action value) {
        return initList(key, value.ordinal());
    }

    private ListPreference initList(String key, int value) {
        ListPreference list = (ListPreference) getPreferenceScreen().findPreference(key);
        if (list == null) return null;
        list.setValue(Integer.toString(value));
        list.setSummary(list.getEntry());
        list.setOnPreferenceChangeListener(this);
        return list;
    }

    private void handleListChange(ListPreference pref, Object newValue, String setting) {
        String value = (String) newValue;
        int index = pref.findIndexOfValue(value);
        pref.setSummary(pref.getEntries()[index]);
        LineageSettings.System.putIntForUser(getContentResolver(), setting, Integer.valueOf(value), UserHandle.USER_CURRENT);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (preference == mThreeFingersSwipeAction) {
            handleListChange((ListPreference) preference, newValue,
                    LineageSettings.System.KEY_THREE_FINGERS_SWIPE_ACTION);
            return true;
        }
        return false;
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    public boolean onPreferenceTreeClick(Preference preference) {
        if (preference != null && preference.getKey() != null) {
            VibrationUtils.triggerVibration(getContext(), 3);
            if (KEY_INSTALL_BYPASS.equals(preference.getKey())) {
                showInstallBypassWarning(preference);
                return true;
            }
        }
        return super.onPreferenceTreeClick(preference);
    }

    private void showInstallBypassWarning(Preference preference) {
        dismissInstallBypassWarning();
        mInstallBypassDialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.install_bypass_warning_title)
                .setMessage(R.string.install_bypass_warning_message)
                .setPositiveButton(android.R.string.ok,
                        (dialog, which) -> super.onPreferenceTreeClick(preference))
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(dialog -> cancelInstallBypassTimer())
                .show();

        final Button okButton = mInstallBypassDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final String okText = getString(android.R.string.ok);
        okButton.setEnabled(false);
        mInstallBypassTimer = new CountDownTimer(INSTALL_BYPASS_WARNING_DELAY_MS, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                okButton.setText(okButton.getContext().getString(
                        R.string.install_bypass_warning_countdown, okText,
                        (int) Math.ceil(millisUntilFinished / 1000.0)));
            }

            @Override
            public void onFinish() {
                okButton.setText(okText);
                okButton.setEnabled(true);
            }
        }.start();
    }

    private void cancelInstallBypassTimer() {
        if (mInstallBypassTimer != null) {
            mInstallBypassTimer.cancel();
            mInstallBypassTimer = null;
        }
    }

    private void dismissInstallBypassWarning() {
        cancelInstallBypassTimer();
        if (mInstallBypassDialog != null) {
            mInstallBypassDialog.setOnDismissListener(null);
            mInstallBypassDialog.dismiss();
            mInstallBypassDialog = null;
        }
    }

    @Override
    public void onPause() {
        dismissInstallBypassWarning();
        super.onPause();
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.LUNARIS;
    }

    /**
     * For search
     */
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.lunaris_settings_miscellaneous) {

                @Override
                public List<String> getNonIndexableKeys(Context context) {
                    List<String> keys = super.getNonIndexableKeys(context);
                    final Resources res = context.getResources();

                    boolean mPocketJudgeSupported = res.getBoolean(
                            com.android.internal.R.bool.config_pocketModeSupported);
                    if (!mPocketJudgeSupported)
                        keys.add(POCKET_JUDGE);

                    if (!MotionCuesSettings.isSupported(context))
                        keys.add(KEY_MOTION_CUES);

                    return keys;
                }
            };
}
