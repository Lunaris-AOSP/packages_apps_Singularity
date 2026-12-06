/*
 * Copyright (C) 2018-2026 crDroid Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lunaris.settings.fragments.themes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.hardware.display.AmbientDisplayConfiguration;
import android.hardware.fingerprint.FingerprintManager;
import android.hardware.fingerprint.FingerprintSensorPropertiesInternal;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.UserHandle;
import android.provider.Settings;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.Preference.OnPreferenceChangeListener;
import androidx.preference.SwitchPreferenceCompat;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

import org.lunaris.settings.fragments.themes.doze.Utils;
import org.lunaris.settings.preferences.SecureSettingSeekBarPreference;

import java.util.List;
import java.util.ArrayList;

@SearchIndexable
public class DozeSettings extends SettingsPreferenceFragment implements
        Preference.OnPreferenceChangeListener {

    public static final String TAG = "DozeSettings";

    private static final String KEY_DOZE_ENABLED = "doze_enabled";
    private static final String KEY_DOZE_ALWAYS_ON = "doze_always_on";
    private static final String KEY_DOZE_ALWAYS_ON_SCHEDULE = "always_on_display_schedule";
    private static final String KEY_DOZE_FP_ONLY = "doze_fp_only";
    private static final String KEY_DOZE_PEEK = "doze_peek";
    private static final String KEY_DOZE_PEEK_DURATION = "doze_peek_duration";

    private static final String CATEG_DOZE_SENSOR = "doze_sensor";

    private static final String KEY_DOZE_TILT_GESTURE = "doze_tilt_gesture";
    private static final String KEY_DOZE_PICK_UP_GESTURE = "doze_pick_up_gesture";
    private static final String KEY_DOZE_HANDWAVE_GESTURE = "doze_handwave_gesture";
    private static final String KEY_DOZE_POCKET_GESTURE = "doze_pocket_gesture";
    private static final String KEY_RAISE_TO_WAKE_GESTURE = "raise_to_wake_gesture";
    private static final String KEY_DOZE_GESTURE_VIBRATE = "doze_gesture_vibrate";

    private static final String CATEG_DOZE_BRIGHTNESS = "doze_brightness_category";
    private static final String KEY_DOZE_BRIGHTNESS = "doze_brightness";
    private static final String KEY_PULSE_BRIGHTNESS = "pulse_brightness";
    private static final String KEY_DOZE_BRIGHTNESS_FORCE = "doze_brightness_force";

    private SwitchPreferenceCompat mDozeEnabledPreference;
    private SwitchPreferenceCompat mDozeAlwaysOnPreference;
    private SwitchPreferenceCompat mDozeFpOnlyPreference;
    private SwitchPreferenceCompat mDozePeekPreference;
    private Preference mDozePeekDurationPreference;
    private PreferenceCategory mAmbientDisplayCategory;
    private SwitchPreferenceCompat mTiltPreference;
    private SwitchPreferenceCompat mPickUpPreference;
    private SwitchPreferenceCompat mHandwavePreference;
    private SwitchPreferenceCompat mPocketPreference;
    private SwitchPreferenceCompat mRaiseToWakePreference;
    private SecureSettingSeekBarPreference mDozeVibratePreference;
    private Preference mDozeBrightnessPreference;
    private Preference mPulseBrightnessPreference;
    private Preference mDozeBrightnessForcePreference;

    private Preference mDozeAlwaysOnSchedulePreference;

    private SharedPreferences mPreferences;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.doze_settings);

        Context context = getContext();
        ContentResolver resolver = context.getContentResolver();

        PreferenceCategory dozeSensorCategory =
                (PreferenceCategory) getPreferenceScreen().findPreference(CATEG_DOZE_SENSOR);

        mDozeEnabledPreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_ENABLED);
        mDozeEnabledPreference.setChecked(Utils.isDozeEnabled(context));

        mDozeAlwaysOnPreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_ALWAYS_ON);
        mDozeAlwaysOnSchedulePreference = findPreference(KEY_DOZE_ALWAYS_ON_SCHEDULE);
        mDozeFpOnlyPreference = findPreference(KEY_DOZE_FP_ONLY);
        mDozePeekPreference = findPreference(KEY_DOZE_PEEK);
        mDozePeekDurationPreference = findPreference(KEY_DOZE_PEEK_DURATION);
        mAmbientDisplayCategory = findPreference("ambient_display_category");
        mDozeBrightnessPreference = findPreference(KEY_DOZE_BRIGHTNESS);
        mPulseBrightnessPreference = findPreference(KEY_PULSE_BRIGHTNESS);
        mDozeBrightnessForcePreference = findPreference(KEY_DOZE_BRIGHTNESS_FORCE);
        mPulseBrightnessPreference.setOnPreferenceChangeListener(this);

        if (new AmbientDisplayConfiguration(context).ambientDisplayAvailable()) {
            mDozePeekPreference.setOnPreferenceChangeListener(this);
        } else {
            getPreferenceScreen().removePreference(mDozePeekDurationPreference);
            getPreferenceScreen().removePreference(mDozePeekPreference);
        }
        if (isFpOnlyAvailable(context)) {
            mDozeFpOnlyPreference.setOnPreferenceChangeListener(this);
        } else {
            getPreferenceScreen().removePreference(mDozeFpOnlyPreference);
        }

        mTiltPreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_TILT_GESTURE);
        mPickUpPreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_PICK_UP_GESTURE);
        mHandwavePreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_HANDWAVE_GESTURE);
        mPocketPreference = (SwitchPreferenceCompat) findPreference(KEY_DOZE_POCKET_GESTURE);
        mRaiseToWakePreference = (SwitchPreferenceCompat) findPreference(KEY_RAISE_TO_WAKE_GESTURE);
        mDozeVibratePreference = (SecureSettingSeekBarPreference) findPreference(KEY_DOZE_GESTURE_VIBRATE);

        // Hide sensor related features if the device doesn't support them
        if (!Utils.getTiltSensor(context) && !Utils.getPickupSensor(context)
                && !Utils.getProximitySensor(context)) {
            getPreferenceScreen().removePreference(dozeSensorCategory);
        } else {
            if (!Utils.getTiltSensor(context)) {
                dozeSensorCategory.removePreference(mTiltPreference);
            } else {
                mTiltPreference.setOnPreferenceChangeListener(this);
            }
            if (!Utils.getPickupSensor(context)) {
                dozeSensorCategory.removePreference(mPickUpPreference);
            } else {
                mPickUpPreference.setChecked(Utils.pickUpEnabled(context));
                mPickUpPreference.setOnPreferenceChangeListener(this);
            }
            if (!Utils.getProximitySensor(context)) {
                dozeSensorCategory.removePreference(mHandwavePreference);
                dozeSensorCategory.removePreference(mPocketPreference);
            } else {
                mHandwavePreference.setOnPreferenceChangeListener(this);
                mPocketPreference.setOnPreferenceChangeListener(this);
            }
            mRaiseToWakePreference.setOnPreferenceChangeListener(this);
            checkService(context);
        }

        // Hides always on toggle if device doesn't support it (based on config_dozeAlwaysOnDisplayAvailable overlay)
        if (!Utils.isDozeAlwaysOnAvailable(context)) {
            getPreferenceScreen().removePreference(mDozeAlwaysOnPreference);
            getPreferenceScreen().removePreference(mDozeAlwaysOnSchedulePreference);
            PreferenceCategory brightnessCategory = findPreference(CATEG_DOZE_BRIGHTNESS);
            brightnessCategory.removePreference(mDozeBrightnessPreference);
            mDozeBrightnessPreference = null;
        } else {
            mDozeAlwaysOnPreference.setChecked(Utils.isDozeAlwaysOnEnabled(context));
            mDozeAlwaysOnPreference.setOnPreferenceChangeListener(this);
            mDozeBrightnessPreference.setOnPreferenceChangeListener(this);
        }

        updateDozeBrightnessForce(getBrightnessSetting(KEY_DOZE_BRIGHTNESS),
                getBrightnessSetting(KEY_PULSE_BRIGHTNESS));
    }

    @Override
    public void onResume() {
        super.onResume();
        mDozeAlwaysOnPreference.setChecked(Utils.isDozeAlwaysOnEnabled(getContext()));
        updateAodPreferences();
    }

    private static boolean isFpOnlyAvailable(Context context) {
        if (!new AmbientDisplayConfiguration(context).ambientDisplayAvailable()) {
            return false;
        }
        FingerprintManager fingerprintManager = context.getSystemService(FingerprintManager.class);
        if (fingerprintManager == null) {
            return false;
        }
        for (FingerprintSensorPropertiesInternal sensor
                : fingerprintManager.getSensorPropertiesInternal()) {
            if (sensor.isAnyUdfpsType()) {
                return true;
            }
        }
        return false;
    }

    private int getBrightnessSetting(String key) {
        return Settings.System.getIntForUser(getContext().getContentResolver(),
                key, 0, UserHandle.USER_CURRENT);
    }

    private void updateDozeBrightnessForce(int dozeBrightness, int pulseBrightness) {
        boolean customDoze = mDozeBrightnessPreference != null && dozeBrightness > 0;
        boolean customPulse = pulseBrightness > 0 || getResources().getInteger(
                com.android.internal.R.integer.config_screenBrightnessPulse) > 0;
        mDozeBrightnessForcePreference.setEnabled(customDoze || customPulse);
    }

    private void updateAodPreferences() {
        ContentResolver resolver = getContext().getContentResolver();
        boolean peekEnabled = Settings.Secure.getIntForUser(resolver,
                KEY_DOZE_PEEK, 0, UserHandle.USER_CURRENT) == 1;
        boolean fpOnlyEnabled = Settings.Secure.getIntForUser(resolver,
                KEY_DOZE_FP_ONLY, 0, UserHandle.USER_CURRENT) == 1;
        boolean alwaysOnEnabled = new AmbientDisplayConfiguration(getContext())
                .alwaysOnEnabledSetting(UserHandle.USER_CURRENT);
        mDozePeekPreference.setChecked(peekEnabled);
        mDozePeekPreference.setEnabled(!alwaysOnEnabled);
        mDozePeekDurationPreference.setEnabled(peekEnabled && mDozePeekPreference.isEnabled());
        mDozeFpOnlyPreference.setChecked(fpOnlyEnabled);
        mAmbientDisplayCategory.setEnabled(!fpOnlyEnabled || !isFpOnlyAvailable(getContext()));
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        Context context = getContext();
        ContentResolver resolver = context.getContentResolver();

        if (preference == mDozeAlwaysOnPreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.DOZE_ALWAYS_ON, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            updateAodPreferences();
            checkService(context);
            return true;
        } else if (preference == mDozeFpOnlyPreference || preference == mDozePeekPreference) {
            Settings.Secure.putIntForUser(resolver, preference.getKey(),
                    (Boolean) newValue ? 1 : 0, UserHandle.USER_CURRENT);
            updateAodPreferences();
            return true;
        } else if (preference == mDozeBrightnessPreference) {
            updateDozeBrightnessForce((Integer) newValue,
                    getBrightnessSetting(KEY_PULSE_BRIGHTNESS));
            return true;
        } else if (preference == mPulseBrightnessPreference) {
            updateDozeBrightnessForce(getBrightnessSetting(KEY_DOZE_BRIGHTNESS),
                    (Integer) newValue);
            return true;
        } else if (preference == mTiltPreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.DOZE_TILT_GESTURE, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            checkService(context);
            return true;
        } else if (preference == mPickUpPreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.DOZE_PICK_UP_GESTURE, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            checkService(context);
            return true;
        } else if (preference == mHandwavePreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.DOZE_HANDWAVE_GESTURE, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            checkService(context);
            return true;
        } else if (preference == mPocketPreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.DOZE_POCKET_GESTURE, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            checkService(context);
            return true;
        } else if (preference == mRaiseToWakePreference) {
            boolean value = (Boolean) newValue;
            Settings.Secure.putIntForUser(resolver, Settings.Secure.RAISE_TO_WAKE_GESTURE, 
                 value ? 1 : 0, UserHandle.USER_CURRENT);
            checkService(context);
            return true;
        }
        return false;
    }

    private void checkService(Context context) {
        boolean serviceEnabled = Utils.enableService(context);
        boolean alwaysOnEnabled = Utils.isDozeAlwaysOnEnabled(context);
        boolean raiseToWakeEnabled = Utils.isRaiseToWakeEnabled(context);
        mRaiseToWakePreference.setEnabled(serviceEnabled);
        mDozeVibratePreference.setEnabled(serviceEnabled &&
                !raiseToWakeEnabled);
        if (mTiltPreference != null) {
            mTiltPreference.setEnabled(!alwaysOnEnabled);
        }
        if (mPickUpPreference != null) {
            mPickUpPreference.setEnabled(!alwaysOnEnabled);
        }
        if (mHandwavePreference != null) {
            mHandwavePreference.setEnabled(!alwaysOnEnabled);
        }
        if (mPocketPreference != null) {
            mPocketPreference.setEnabled(!alwaysOnEnabled);
        }
        if (serviceEnabled) {
            sensorWarning(context);
        }
    }

    private void sensorWarning(Context context) {
        mPreferences = context.getSharedPreferences("dozesettingsfragment", Activity.MODE_PRIVATE);
        if (mPreferences.getBoolean("sensor_warning_shown", false)) {
            return;
        }
        context.getSharedPreferences("dozesettingsfragment", Activity.MODE_PRIVATE)
                .edit()
                .putBoolean("sensor_warning_shown", true)
                .commit();

        new AlertDialog.Builder(context)
                .setTitle(getResources().getString(R.string.caution))
                .setMessage(getResources().getString(R.string.sensor_warning_message))
                .setNegativeButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int whichButton) {
                        }
                }).show();
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.LUNARIS;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.doze_settings) {

                @Override
                public List<String> getNonIndexableKeys(Context context) {
                    List<String> keys = super.getNonIndexableKeys(context);

                    if (!new AmbientDisplayConfiguration(context).ambientDisplayAvailable()) {
                        keys.add(KEY_DOZE_PEEK);
                        keys.add(KEY_DOZE_PEEK_DURATION);
                    }
                    if (!isFpOnlyAvailable(context)) {
                        keys.add(KEY_DOZE_FP_ONLY);
                    }

                    if (!Utils.isDozeAlwaysOnAvailable(context)) {
                        keys.add(KEY_DOZE_ALWAYS_ON);
                        keys.add(KEY_DOZE_ALWAYS_ON_SCHEDULE);
                        keys.add(KEY_DOZE_BRIGHTNESS);
                    }

                    keys.add(KEY_DOZE_GESTURE_VIBRATE);
                    if (!Utils.getTiltSensor(context)) {
                        keys.add(KEY_DOZE_TILT_GESTURE);
                    }
                    if (!Utils.getPickupSensor(context)) {
                        keys.add(KEY_DOZE_PICK_UP_GESTURE);
                    }
                    if (!Utils.getProximitySensor(context)) {
                        keys.add(KEY_DOZE_HANDWAVE_GESTURE);
                        keys.add(KEY_DOZE_POCKET_GESTURE);
                    }

                    return keys;
                }
            };
}
