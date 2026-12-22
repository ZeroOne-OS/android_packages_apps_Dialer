/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;
import android.preference.PreferenceManager;

import androidx.annotation.NonNull;

/**
 * The app's default preferences for code that runs in a call.
 *
 * <p>A call can come in after a restart and before the first unlock. The settings are in storage
 * that is still encrypted then, and asking for them throws, which took the whole in-call UI down:
 * the call could not be answered. Until the first unlock this gives the preferences of the device
 * protected storage instead, which have none of the user's choices, so every setting has its
 * default.
 */
public final class InCallPrefs {

  private InCallPrefs() {}

  @NonNull
  public static SharedPreferences get(@NonNull Context context) {
    boolean unlocked = context.getSystemService(UserManager.class).isUserUnlocked();
    return PreferenceManager.getDefaultSharedPreferences(
        unlocked ? context : context.createDeviceProtectedStorageContext());
  }
}
