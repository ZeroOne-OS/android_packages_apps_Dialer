/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared device-protected preferences for ZeroOne OS Dialer features.
 * Uses device-protected storage with MODE_MULTI_PROCESS so both com.android.dialer
 * and com.android.incallui read consistent values even during Direct Boot.
 */
public final class ZeroOneDialerPrefs {

  public static final String AUTO_RECORD_ALL = "all";
  public static final String AUTO_RECORD_UNKNOWN = "unknown";
  public static final String AUTO_RECORD_CONTACTS = "contacts";
  public static final String AUTO_RECORD_WHITELIST = "whitelist";
  public static final String AUTO_RECORD_BLACKLIST = "blacklist";

  public static final String FLASH_OFF = "off";
  public static final String FLASH_ALWAYS = "always";
  public static final String FLASH_SILENT_ONLY = "silent_only";
  public static final String FLASH_SCREEN_OFF = "screen_off";

  public static final String ANNOUNCE_OFF = "off";
  public static final String ANNOUNCE_HEADSET_ONLY = "headset_only";
  public static final String ANNOUNCE_ALWAYS = "always";

  public static final String UI_STYLE_EXPRESSIVE = "expressive";
  public static final String UI_STYLE_SOFT_DEPTH = "soft_depth";

  public static final String KEY_ANSWER_BY_SLIDING = "zo_answer_by_sliding";
  public static final String KEY_CALL_ENDED_SCREEN = "zo_call_ended_screen";
  public static final String KEY_UI_STYLE = "zo_ui_style";

  public static final String KEY_AUTO_RECORD_MODE = "zo_call_record_auto_mode";
  public static final String KEY_AUTO_RECORD_FILTER_NUMBERS = "zo_call_record_filter_numbers";
  public static final String KEY_RECORD_RETENTION_DAYS = "zo_call_record_retention_days";

  public static final String KEY_FLASH_ON_RING = "zo_flash_on_ring_mode";
  public static final String KEY_AUTO_SPEAKER_PROXIMITY = "zo_auto_speaker_proximity";
  public static final String KEY_CALLER_ANNOUNCE = "zo_caller_announce_mode";

  public static final String KEY_BLOCK_PRIVATE = "zo_block_private_numbers";
  public static final String KEY_BLOCK_UNKNOWN_NON_CONTACTS = "zo_block_unknown_non_contacts";
  public static final String KEY_BLOCK_PREFIXES = "zo_block_prefixes";
  public static final String KEY_VIP_WHITELIST = "zo_vip_whitelist";

  public static final String KEY_LOCAL_VOICEMAIL_ENABLED = "zo_local_voicemail_enabled";
  public static final String KEY_LOCAL_VOICEMAIL_DELAY = "zo_local_voicemail_delay";
  public static final String KEY_LOCAL_VOICEMAIL_MAX_DURATION = "zo_local_voicemail_max_duration";
  public static final String KEY_LOCAL_VOICEMAIL_GREETING_TEXT = "zo_local_voicemail_greeting_text";
  public static final String KEY_LOCAL_VOICEMAIL_USE_CUSTOM_WAV =
      "zo_local_voicemail_use_custom_wav";

  private static final String KEY_SPEED_DIAL_PREFIX = "zo_speed_dial_";
  private static final String KEY_CALL_NOTE_PREFIX = "zo_call_note_";

  private ZeroOneDialerPrefs() {}

  /** Whether an incoming call is answered with a knob to drag, and not with two buttons. */
  public static boolean isAnswerBySliding(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_ANSWER_BY_SLIDING, true);
  }

  /** Whether a screen with what people do next is shown for a moment after a call. */
  public static boolean isCallEndedScreenEnabled(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_CALL_ENDED_SCREEN, true);
  }

  @SuppressWarnings("deprecation")
  @NonNull
  public static SharedPreferences getPrefs(@NonNull Context context) {
    Context dpContext = context.createDeviceProtectedStorageContext();
    String prefName = dpContext.getPackageName() + "_preferences";
    return dpContext.getSharedPreferences(prefName, Context.MODE_MULTI_PROCESS);
  }

  @NonNull
  public static String getUiStyle(@NonNull Context context) {
    String style = getPrefs(context).getString(KEY_UI_STYLE, UI_STYLE_EXPRESSIVE);
    return UI_STYLE_SOFT_DEPTH.equals(style) ? UI_STYLE_SOFT_DEPTH : UI_STYLE_EXPRESSIVE;
  }

  public static boolean isSoftDepthStyle(@NonNull Context context) {
    return UI_STYLE_SOFT_DEPTH.equals(getUiStyle(context));
  }

  public static void setUiStyle(@NonNull Context context, @NonNull String style) {
    String normalized =
        UI_STYLE_SOFT_DEPTH.equals(style) ? UI_STYLE_SOFT_DEPTH : UI_STYLE_EXPRESSIVE;
    getPrefs(context).edit().putString(KEY_UI_STYLE, normalized).apply();
  }

  @NonNull
  public static String toggleUiStyle(@NonNull Context context) {
    String next = isSoftDepthStyle(context) ? UI_STYLE_EXPRESSIVE : UI_STYLE_SOFT_DEPTH;
    setUiStyle(context, next);
    return next;
  }

  @NonNull
  public static String getAutoRecordMode(@NonNull Context context) {
    return getPrefs(context).getString(KEY_AUTO_RECORD_MODE, AUTO_RECORD_ALL);
  }

  @NonNull
  public static List<String> getAutoRecordFilterNumbers(@NonNull Context context) {
    return parseNumberList(getPrefs(context).getString(KEY_AUTO_RECORD_FILTER_NUMBERS, ""));
  }

  public static int getRecordRetentionDays(@NonNull Context context) {
    try {
      return Integer.parseInt(getPrefs(context).getString(KEY_RECORD_RETENTION_DAYS, "0"));
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  @NonNull
  public static String getFlashOnRingMode(@NonNull Context context) {
    return getPrefs(context).getString(KEY_FLASH_ON_RING, FLASH_OFF);
  }

  public static boolean isAutoSpeakerProximityEnabled(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_AUTO_SPEAKER_PROXIMITY, false);
  }

  @NonNull
  public static String getCallerAnnounceMode(@NonNull Context context) {
    return getPrefs(context).getString(KEY_CALLER_ANNOUNCE, ANNOUNCE_OFF);
  }

  public static boolean isBlockPrivateEnabled(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_BLOCK_PRIVATE, false);
  }

  public static boolean isBlockUnknownNonContactsEnabled(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_BLOCK_UNKNOWN_NON_CONTACTS, false);
  }

  @NonNull
  public static List<String> getBlockedPrefixes(@NonNull Context context) {
    return parseNumberList(getPrefs(context).getString(KEY_BLOCK_PREFIXES, ""));
  }

  @NonNull
  public static List<String> getVipWhitelist(@NonNull Context context) {
    return parseNumberList(getPrefs(context).getString(KEY_VIP_WHITELIST, ""));
  }

  @Nullable
  public static String getSpeedDialNumber(@NonNull Context context, int digit) {
    if (digit < 2 || digit > 9) {
      return null;
    }
    String raw = getPrefs(context).getString(KEY_SPEED_DIAL_PREFIX + digit, "");
    return TextUtils.isEmpty(raw) ? null : raw.trim();
  }

  public static void setSpeedDialNumber(@NonNull Context context, int digit, @Nullable String num) {
    if (digit < 2 || digit > 9) {
      return;
    }
    SharedPreferences.Editor editor = getPrefs(context).edit();
    if (TextUtils.isEmpty(num) || TextUtils.isEmpty(num.trim())) {
      editor.remove(KEY_SPEED_DIAL_PREFIX + digit);
    } else {
      editor.putString(KEY_SPEED_DIAL_PREFIX + digit, num.trim());
    }
    editor.apply();
  }

  @NonNull
  public static String getCallNote(@NonNull Context context, @Nullable String number) {
    String key = normalizeDigits(number);
    if (TextUtils.isEmpty(key)) {
      return "";
    }
    return getPrefs(context).getString(KEY_CALL_NOTE_PREFIX + key, "");
  }

  public static void setCallNote(
      @NonNull Context context, @Nullable String number, @Nullable String note) {
    String key = normalizeDigits(number);
    if (TextUtils.isEmpty(key)) {
      return;
    }
    SharedPreferences.Editor editor = getPrefs(context).edit();
    if (TextUtils.isEmpty(note) || TextUtils.isEmpty(note.trim())) {
      editor.remove(KEY_CALL_NOTE_PREFIX + key);
    } else {
      editor.putString(KEY_CALL_NOTE_PREFIX + key, note.trim());
    }
    editor.apply();
  }

  @NonNull
  public static String normalizeDigits(@Nullable String raw) {
    if (TextUtils.isEmpty(raw)) {
      return "";
    }
    StringBuilder sb = new StringBuilder(raw.length());
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (Character.isDigit(c)) {
        sb.append(c);
      } else if (c == '+' && sb.length() == 0) {
        sb.append(c);
      }
    }
    return sb.toString();
  }

  @NonNull
  public static List<String> parseNumberList(@Nullable String raw) {
    List<String> out = new ArrayList<>();
    if (TextUtils.isEmpty(raw)) {
      return out;
    }
    String[] parts = raw.split("[,;\n]+");
    for (String part : parts) {
      String cleaned = normalizeDigits(part.trim());
      if (!TextUtils.isEmpty(cleaned)) {
        out.add(cleaned);
      }
    }
    return out;
  }

  public static boolean matchesAnyNumber(@Nullable String candidate, @NonNull List<String> list) {
    String norm = stripLeadingPlus(normalizeDigits(candidate));
    if (TextUtils.isEmpty(norm)) {
      return false;
    }
    for (String entry : list) {
      String target = stripLeadingPlus(entry);
      if (TextUtils.isEmpty(target)) {
        continue;
      }
      if (norm.equals(target)
          || (norm.length() >= 8 && target.length() >= 8
              && (norm.endsWith(target) || target.endsWith(norm)))) {
        return true;
      }
    }
    return false;
  }

  @NonNull
  public static String stripLeadingPlus(@NonNull String s) {
    return s.startsWith("+") ? s.substring(1) : s;
  }

  // ---- Local Voicemail (On-Device Answering Machine) ----

  public static boolean isLocalVoicemailEnabled(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_LOCAL_VOICEMAIL_ENABLED, false);
  }

  public static int getLocalVoicemailDelaySeconds(@NonNull Context context) {
    String val = getPrefs(context).getString(KEY_LOCAL_VOICEMAIL_DELAY, "15");
    try {
      return Math.max(0, Integer.parseInt(val));
    } catch (NumberFormatException ignored) {
      return 15;
    }
  }

  public static int getLocalVoicemailMaxDurationSeconds(@NonNull Context context) {
    String val = getPrefs(context).getString(KEY_LOCAL_VOICEMAIL_MAX_DURATION, "60");
    try {
      int sec = Integer.parseInt(val);
      return Math.max(15, Math.min(180, sec));
    } catch (NumberFormatException ignored) {
      return 60;
    }
  }

  @NonNull
  public static String getLocalVoicemailGreetingText(@NonNull Context context) {
    String stored = getPrefs(context).getString(KEY_LOCAL_VOICEMAIL_GREETING_TEXT, "");
    if (!TextUtils.isEmpty(stored)) {
      return stored;
    }
    return context.getString(com.android.dialer.R.string.zo_vm_default_greeting_text);
  }

  public static void setLocalVoicemailGreetingText(
      @NonNull Context context, @NonNull String text) {
    getPrefs(context).edit().putString(KEY_LOCAL_VOICEMAIL_GREETING_TEXT, text.trim()).apply();
  }

  public static boolean isLocalVoicemailCustomGreeting(@NonNull Context context) {
    return getPrefs(context).getBoolean(KEY_LOCAL_VOICEMAIL_USE_CUSTOM_WAV, false);
  }

  public static void setLocalVoicemailCustomGreeting(
      @NonNull Context context, boolean useCustom) {
    getPrefs(context).edit().putBoolean(KEY_LOCAL_VOICEMAIL_USE_CUSTOM_WAV, useCustom).apply();
  }
}
