/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Local anti-spam call blocker & contact lookup helper for ZeroOne Dialer.
 * Supports blocking private/hidden numbers, unknown non-contacts (with 5-minute repeat-caller
 * emergency bypass), custom prefixes, and VIP whitelist overrides.
 */
public final class ZeroOneCallBlocker {

  private static final String TAG = "ZeroOneCallBlocker";
  private static final long REPEAT_CALLER_WINDOW_MS = 5 * 60 * 1000L;

  private static final Map<String, Long> sRecentBlockedCalls = new HashMap<>();

  private ZeroOneCallBlocker() {}

  /**
   * Returns true if the incoming call should be automatically rejected by local ZeroOne rules.
   */
  public static boolean shouldBlockIncomingCall(
      @NonNull Context context, @Nullable String phoneNumber, int numberPresentation) {
    if (numberPresentation != TelecomManager.PRESENTATION_ALLOWED
        || TextUtils.isEmpty(phoneNumber)) {
      if (ZeroOneDialerPrefs.isBlockPrivateEnabled(context)) {
        Log.i(TAG, "Blocking private/hidden incoming call");
        return true;
      }
      return false;
    }

    // VIP whitelist always bypasses every local blocking rule.
    List<String> vipList = ZeroOneDialerPrefs.getVipWhitelist(context);
    if (!vipList.isEmpty() && ZeroOneDialerPrefs.matchesAnyNumber(phoneNumber, vipList)) {
      return false;
    }

    // Check blocked prefixes (e.g., 021508, 1500, +91).
    List<String> prefixes = ZeroOneDialerPrefs.getBlockedPrefixes(context);
    if (!prefixes.isEmpty() && matchesAnyPrefix(phoneNumber, prefixes)) {
      Log.i(TAG, "Blocking incoming call matching blocked prefix");
      return true;
    }

    // Block unknown non-contacts (with 5-minute repeat-caller emergency bypass).
    if (ZeroOneDialerPrefs.isBlockUnknownNonContactsEnabled(context)) {
      if (!isSavedContact(context, phoneNumber)) {
        String key = ZeroOneDialerPrefs.stripLeadingPlus(
            ZeroOneDialerPrefs.normalizeDigits(phoneNumber));
        long now = System.currentTimeMillis();
        synchronized (sRecentBlockedCalls) {
          Long previous = sRecentBlockedCalls.get(key);
          if (previous != null && (now - previous) <= REPEAT_CALLER_WINDOW_MS) {
            sRecentBlockedCalls.remove(key);
            Log.i(TAG, "Allowing repeat caller within 5-minute emergency window");
            return false;
          }
          sRecentBlockedCalls.put(key, now);
        }
        Log.i(TAG, "Blocking unknown non-contact incoming call");
        return true;
      }
    }

    return false;
  }

  @Nullable
  public static String lookupDisplayName(@NonNull Context context, @Nullable String phoneNumber) {
    if (TextUtils.isEmpty(phoneNumber)) {
      return null;
    }
    if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
        != PackageManager.PERMISSION_GRANTED) {
      return null;
    }
    Uri lookupUri = Uri.withAppendedPath(
        ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber));
    try (Cursor cursor = context.getContentResolver().query(
        lookupUri,
        new String[] {ContactsContract.PhoneLookup.DISPLAY_NAME},
        null,
        null,
        null)) {
      if (cursor != null && cursor.moveToFirst()) {
        return cursor.getString(0);
      }
    } catch (Exception e) {
      Log.w(TAG, "Contact display name lookup failed", e);
    }
    return null;
  }

  public static boolean isSavedContact(@NonNull Context context, @Nullable String phoneNumber) {
    if (TextUtils.isEmpty(phoneNumber)) {
      return false;
    }
    if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
        != PackageManager.PERMISSION_GRANTED) {
      // Fail open if contacts permission is unavailable so we never accidentally block everyone.
      return true;
    }
    Uri lookupUri = Uri.withAppendedPath(
        ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber));
    try (Cursor cursor = context.getContentResolver().query(
        lookupUri,
        new String[] {ContactsContract.PhoneLookup._ID},
        null,
        null,
        null)) {
      return cursor != null && cursor.moveToFirst();
    } catch (Exception e) {
      Log.w(TAG, "Contact lookup failed", e);
      return true;
    }
  }

  private static boolean matchesAnyPrefix(@NonNull String number, @NonNull List<String> prefixes) {
    String normWithPlus = ZeroOneDialerPrefs.normalizeDigits(number);
    String normDigits = ZeroOneDialerPrefs.stripLeadingPlus(normWithPlus);
    // Also support Indonesian local/international equivalence (0xxx <-> 62xxx).
    String altLocal = normDigits.startsWith("62") && normDigits.length() > 2
        ? "0" + normDigits.substring(2) : null;
    for (String prefix : prefixes) {
      String pDigits = ZeroOneDialerPrefs.stripLeadingPlus(prefix);
      if (TextUtils.isEmpty(pDigits)) {
        continue;
      }
      if (normWithPlus.startsWith(prefix)
          || normDigits.startsWith(pDigits)
          || (altLocal != null && altLocal.startsWith(pDigits))) {
        return true;
      }
    }
    return false;
  }
}
