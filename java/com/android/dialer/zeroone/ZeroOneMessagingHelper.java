/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;
import com.android.dialer.location.GeoUtil;

/**
 * Direct WhatsApp & Telegram chat launcher straight from the Dialpad or Recents
 * without needing to save the phone number to Contacts first.
 */
public final class ZeroOneMessagingHelper {

  private ZeroOneMessagingHelper() {}

  public static void openWhatsApp(@NonNull Context context, @Nullable String rawNumber) {
    String e164 = toInternationalDigits(context, rawNumber);
    if (TextUtils.isEmpty(e164)) {
      Toast.makeText(context, R.string.zo_direct_chat_invalid_number, Toast.LENGTH_SHORT).show();
      return;
    }
    Uri uri = Uri.parse("https://wa.me/" + e164);
    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      context.startActivity(intent);
    } catch (ActivityNotFoundException e) {
      Toast.makeText(context, R.string.zo_whatsapp_not_found, Toast.LENGTH_SHORT).show();
    }
  }

  public static void openTelegram(@NonNull Context context, @Nullable String rawNumber) {
    String e164 = toInternationalDigits(context, rawNumber);
    if (TextUtils.isEmpty(e164)) {
      Toast.makeText(context, R.string.zo_direct_chat_invalid_number, Toast.LENGTH_SHORT).show();
      return;
    }
    Uri uri = Uri.parse("https://t.me/+" + e164);
    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      context.startActivity(intent);
    } catch (ActivityNotFoundException e) {
      Toast.makeText(context, R.string.zo_telegram_not_found, Toast.LENGTH_SHORT).show();
    }
  }

  @NonNull
  static String toInternationalDigits(@NonNull Context context, @Nullable String raw) {
    String norm = ZeroOneDialerPrefs.normalizeDigits(raw);
    if (TextUtils.isEmpty(norm)) {
      return "";
    }
    if (norm.startsWith("+")) {
      return norm.substring(1);
    }
    if (norm.startsWith("00") && norm.length() > 2) {
      return norm.substring(2);
    }
    if (norm.startsWith("0") && norm.length() > 1) {
      String countryIso = GeoUtil.getCurrentCountryIso(context);
      String callingCode = callingCodeForIso(countryIso);
      if (!TextUtils.isEmpty(callingCode)) {
        return callingCode + norm.substring(1);
      }
    }
    return norm;
  }

  @NonNull
  private static String callingCodeForIso(@Nullable String iso) {
    if (TextUtils.isEmpty(iso)) {
      return "62";
    }
    switch (iso.toUpperCase()) {
      case "ID":
        return "62";
      case "MY":
        return "60";
      case "SG":
        return "65";
      case "US":
      case "CA":
        return "1";
      case "GB":
        return "44";
      case "IN":
        return "91";
      case "AU":
        return "61";
      case "JP":
        return "81";
      case "KR":
        return "82";
      case "DE":
        return "49";
      default:
        return "62";
    }
  }
}
