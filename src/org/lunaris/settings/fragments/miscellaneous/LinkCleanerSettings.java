/*
 * SPDX-FileCopyrightText: 2026 ASCP OS
 * SPDX-FileCopyrightText: 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.miscellaneous;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.preference.Preference;

import com.android.internal.linkcleaner.LinkCleaner;
import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.widget.LayoutPreference;

/** Settings page for Link Cleaner. */
@SearchIndexable
public class LinkCleanerSettings extends SettingsPreferenceFragment {

    private static final String KEY_TOOL = "link_cleaner_tool";
    private static final String KEY_CLEAR_CLIPBOARD = "link_cleaner_clear_clipboard";

    private EditText mInput;
    private Button mCleanButton;
    private View mResultContainer;
    private TextView mResult;
    private int mCleanGeneration;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.link_cleaner_settings);
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindToolPreference();
    }

    @Override
    public void onDestroyView() {
        mCleanGeneration++;
        if (mCleanButton != null) {
            mCleanButton.setEnabled(true);
        }
        mInput = null;
        mCleanButton = null;
        mResultContainer = null;
        mResult = null;
        super.onDestroyView();
    }

    @Override
    public boolean onPreferenceTreeClick(Preference preference) {
        if (preference != null && KEY_CLEAR_CLIPBOARD.equals(preference.getKey())) {
            final Context context = getContext();
            if (context != null) {
                final ClipboardManager clipboard =
                        context.getSystemService(ClipboardManager.class);
                if (clipboard != null) {
                    clipboard.clearPrimaryClip();
                    Toast.makeText(context, R.string.link_cleaner_clipboard_cleared,
                            Toast.LENGTH_SHORT).show();
                }
            }
            return true;
        }
        return super.onPreferenceTreeClick(preference);
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.LUNARIS;
    }

    private void bindToolPreference() {
        final LayoutPreference preference = findPreference(KEY_TOOL);
        if (preference == null) {
            return;
        }
        mInput = preference.findViewById(R.id.link_cleaner_input);
        mCleanButton = preference.findViewById(R.id.link_cleaner_clean);
        mResultContainer = preference.findViewById(R.id.link_cleaner_result_container);
        mResult = preference.findViewById(R.id.link_cleaner_result);

        final View pasteButton = preference.findViewById(R.id.link_cleaner_paste);
        if (pasteButton != null) {
            pasteButton.setOnClickListener(v -> paste());
        }
        if (mCleanButton != null) {
            mCleanButton.setEnabled(true);
            mCleanButton.setOnClickListener(v -> clean());
        }
        final View copyButton = preference.findViewById(R.id.link_cleaner_copy);
        if (copyButton != null) {
            copyButton.setOnClickListener(v -> copy());
        }
    }

    private void paste() {
        final Context context = getContext();
        if (context == null || mInput == null) {
            return;
        }
        final ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
        final ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
        if (clip == null || clip.getItemCount() == 0) {
            return;
        }
        final CharSequence text = clip.getItemAt(0).coerceToText(context);
        mInput.setError(null);
        mInput.setText(text);
        mInput.setSelection(mInput.length());
    }

    private void clean() {
        final Context context = getContext();
        if (context == null || mInput == null || mCleanButton == null) {
            return;
        }
        final CharSequence text = mInput.getText();
        if (!LinkCleaner.containsLink(text)) {
            mInput.setError(context.getString(R.string.link_cleaner_tool_no_links));
            return;
        }
        mInput.setError(null);
        mCleanButton.setEnabled(false);
        final int generation = ++mCleanGeneration;
        final Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        LinkCleaner.clean(appContext, text.toString(), cleanedText -> {
            if (generation != mCleanGeneration || !isAdded() || mCleanButton == null
                    || mResult == null || mResultContainer == null) {
                return;
            }
            mCleanButton.setEnabled(true);
            if (!TextUtils.isEmpty(cleanedText)) {
                mResult.setText(cleanedText);
                mResultContainer.setVisibility(View.VISIBLE);
            }
        });
    }

    private void copy() {
        final Context context = getContext();
        if (context == null || mResult == null || mResult.length() == 0) {
            return;
        }
        final ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
        if (clipboard != null) {
            final String cleanedText = mResult.getText().toString();
            clipboard.setPrimaryClip(LinkCleaner.newCleanedClip(cleanedText));
            LinkCleaner.onCopied(context, cleanedText);
        }
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.link_cleaner_settings);
}
