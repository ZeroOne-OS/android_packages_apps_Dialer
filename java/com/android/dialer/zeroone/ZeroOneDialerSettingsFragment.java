/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.android.dialer.R;

import java.util.List;

/**
 * Settings screen for ZeroOne OS Dialer features:
 * selective call recording, recordings manager, flash on ring, auto-speaker,
 * caller name announcer, local anti-spam blocking, and speed dial keys 2-9.
 */
public class ZeroOneDialerSettingsFragment extends PreferenceFragmentCompat {

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getPreferenceManager().setStorageDeviceProtected();
  }

  @Override
  public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
    getPreferenceManager().setStorageDeviceProtected();
    addPreferencesFromResource(R.xml.zeroone_dialer_settings);

    Preference openRec = findPreference("zo_open_recordings");
    if (openRec != null) {
      openRec.setOnPreferenceClickListener(p -> {
        startActivity(new Intent(requireContext(), ZeroOneRecordingsActivity.class));
        return true;
      });
    }

    Preference vmToggle = findPreference(ZeroOneDialerPrefs.KEY_LOCAL_VOICEMAIL_ENABLED);
    if (vmToggle != null) {
      vmToggle.setOnPreferenceChangeListener((p, newVal) -> {
        if (Boolean.TRUE.equals(newVal)) {
          ZeroOneLocalVoicemailManager.ensureTtsGreetingReadyAsync(requireContext(), null);
        }
        return true;
      });
    }

    Preference vmGreeting = findPreference("zo_local_voicemail_greeting");
    if (vmGreeting != null) {
      updateVmGreetingSummary(vmGreeting);
      vmGreeting.setOnPreferenceClickListener(p -> {
        ZeroOneVoicemailGreetingDialog.show(
            requireContext(), () -> updateVmGreetingSummary(vmGreeting));
        return true;
      });
    }

    Preference openVm = findPreference("zo_open_voicemails");
    if (openVm != null) {
      openVm.setOnPreferenceClickListener(p -> {
        Intent i = new Intent(requireContext(), ZeroOneRecordingsActivity.class);
        i.putExtra(ZeroOneRecordingsActivity.EXTRA_INITIAL_TAB,
            ZeroOneRecordingsActivity.TAB_VOICEMAILS);
        startActivity(i);
        return true;
      });
    }

    bindNumberListPref(
        ZeroOneDialerPrefs.KEY_AUTO_RECORD_FILTER_NUMBERS,
        R.string.zo_auto_record_filter_title,
        R.string.zo_auto_record_filter_hint,
        R.string.zo_auto_record_filter_summary_empty);

    bindNumberListPref(
        ZeroOneDialerPrefs.KEY_BLOCK_PREFIXES,
        R.string.zo_block_prefixes_title,
        R.string.zo_block_prefixes_hint,
        R.string.zo_block_prefixes_summary_empty);

    bindNumberListPref(
        ZeroOneDialerPrefs.KEY_VIP_WHITELIST,
        R.string.zo_vip_whitelist_title,
        R.string.zo_vip_whitelist_hint,
        R.string.zo_vip_whitelist_summary_empty);

    Preference speedDial = findPreference("zo_speed_dial_config");
    if (speedDial != null) {
      speedDial.setOnPreferenceClickListener(p -> {
        showSpeedDialPicker();
        return true;
      });
    }
  }

  private void updateVmGreetingSummary(@NonNull Preference pref) {
    Context ctx = requireContext();
    if (ZeroOneDialerPrefs.isLocalVoicemailCustomGreeting(ctx)
        && ZeroOneLocalVoicemailStore.getCustomGreetingFile(ctx).exists()) {
      pref.setSummary(R.string.zo_vm_greeting_summary_custom);
    } else {
      pref.setSummary(getString(
          R.string.zo_vm_greeting_summary_tts,
          ZeroOneDialerPrefs.getLocalVoicemailGreetingText(ctx)));
    }
  }

  private void bindNumberListPref(
      @NonNull String key,
      @StringRes int titleRes,
      @StringRes int hintRes,
      @StringRes int emptySummaryRes) {
    Preference pref = findPreference(key);
    if (pref == null) {
      return;
    }
    updateNumberListSummary(pref, key, emptySummaryRes);
    pref.setOnPreferenceClickListener(p -> {
      showNumberListDialog(pref, key, titleRes, hintRes, emptySummaryRes);
      return true;
    });
  }

  private void updateNumberListSummary(
      @NonNull Preference pref, @NonNull String key, @StringRes int emptySummaryRes) {
    Context ctx = requireContext();
    String raw = ZeroOneDialerPrefs.getPrefs(ctx).getString(key, "");
    List<String> list = ZeroOneDialerPrefs.parseNumberList(raw);
    if (list.isEmpty()) {
      pref.setSummary(emptySummaryRes);
    } else {
      pref.setSummary(getString(R.string.zo_list_count_summary, list.size()));
    }
  }

  private void showNumberListDialog(
      @NonNull Preference pref,
      @NonNull String key,
      @StringRes int titleRes,
      @StringRes int hintRes,
      @StringRes int emptySummaryRes) {
    Context ctx = requireContext();
    EditText input = new EditText(ctx);
    input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    input.setMinLines(3);
    input.setHint(hintRes);
    input.setText(ZeroOneDialerPrefs.getPrefs(ctx).getString(key, ""));

    int pad = (int) (20 * ctx.getResources().getDisplayMetrics().density);
    FrameLayout container = new FrameLayout(ctx);
    container.setPadding(pad, pad / 2, pad, pad / 2);
    container.addView(input);

    new AlertDialog.Builder(ctx)
        .setTitle(titleRes)
        .setView(container)
        .setPositiveButton(R.string.zo_save, (d, w) -> {
          ZeroOneDialerPrefs.getPrefs(ctx)
              .edit()
              .putString(key, input.getText().toString().trim())
              .apply();
          updateNumberListSummary(pref, key, emptySummaryRes);
        })
        .setNeutralButton(R.string.zo_clear, (d, w) -> {
          ZeroOneDialerPrefs.getPrefs(ctx).edit().remove(key).apply();
          updateNumberListSummary(pref, key, emptySummaryRes);
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void showSpeedDialPicker() {
    Context ctx = requireContext();
    CharSequence[] labels = new CharSequence[8];
    for (int i = 0; i < 8; i++) {
      int digit = i + 2;
      String current = ZeroOneDialerPrefs.getSpeedDialNumber(ctx, digit);
      String shown = TextUtils.isEmpty(current) ? getString(R.string.zo_speed_dial_empty) : current;
      labels[i] = getString(R.string.zo_speed_dial_key_label, digit, shown);
    }
    new AlertDialog.Builder(ctx)
        .setTitle(R.string.zo_speed_dial_title)
        .setItems(labels, (d, which) -> showSpeedDialEditor(which + 2))
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void showSpeedDialEditor(int digit) {
    Context ctx = requireContext();
    EditText input = new EditText(ctx);
    input.setInputType(InputType.TYPE_CLASS_PHONE);
    input.setHint(R.string.zo_speed_dial_edit_hint);
    String existing = ZeroOneDialerPrefs.getSpeedDialNumber(ctx, digit);
    if (!TextUtils.isEmpty(existing)) {
      input.setText(existing);
      input.setSelection(existing.length());
    }

    int pad = (int) (20 * ctx.getResources().getDisplayMetrics().density);
    FrameLayout container = new FrameLayout(ctx);
    container.setPadding(pad, pad / 2, pad, pad / 2);
    container.addView(input);

    new AlertDialog.Builder(ctx)
        .setTitle(getString(R.string.zo_speed_dial_edit_title, digit))
        .setView(container)
        .setPositiveButton(R.string.zo_save, (d, w) -> {
          ZeroOneDialerPrefs.setSpeedDialNumber(ctx, digit, input.getText().toString());
        })
        .setNeutralButton(R.string.zo_clear, (d, w) -> {
          ZeroOneDialerPrefs.setSpeedDialNumber(ctx, digit, null);
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }
}
