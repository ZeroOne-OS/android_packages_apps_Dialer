/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;

/**
 * Quick Notes dialog usable during an active phone call or from call details.
 * Saves notes per phone number in device-protected ZeroOne Dialer preferences.
 */
public final class ZeroOneCallNotesDialog {

  private ZeroOneCallNotesDialog() {}

  public static void show(
      @NonNull Context context, @Nullable String phoneNumber, @Nullable String displayName) {
    show(context, phoneNumber, displayName, null);
  }

  public static void show(
      @NonNull Context context,
      @Nullable String phoneNumber,
      @Nullable String displayName,
      @Nullable Runnable onSaved) {
    if (TextUtils.isEmpty(phoneNumber)) {
      Toast.makeText(context, R.string.zo_call_notes_no_number, Toast.LENGTH_SHORT).show();
      return;
    }

    String existing = ZeroOneDialerPrefs.getCallNote(context, phoneNumber);
    EditText input = new EditText(context);
    input.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    input.setMinLines(4);
    input.setMaxLines(8);
    input.setGravity(Gravity.TOP | Gravity.START);
    input.setHint(R.string.zo_call_notes_hint);
    input.setText(existing);
    if (!TextUtils.isEmpty(existing)) {
      input.setSelection(existing.length());
    }

    int padH = (int) (20 * context.getResources().getDisplayMetrics().density);
    int padV = (int) (12 * context.getResources().getDisplayMetrics().density);
    FrameLayout container = new FrameLayout(context);
    container.setPadding(padH, padV, padH, padV);
    container.addView(input);

    String titleLabel = !TextUtils.isEmpty(displayName) ? displayName : phoneNumber;
    new AlertDialog.Builder(context)
        .setTitle(context.getString(R.string.zo_call_notes_title, titleLabel))
        .setView(container)
        .setPositiveButton(R.string.zo_save, (d, w) -> {
          ZeroOneDialerPrefs.setCallNote(context, phoneNumber, input.getText().toString());
          Toast.makeText(context, R.string.zo_call_notes_saved, Toast.LENGTH_SHORT).show();
          if (onSaved != null) {
            onSaved.run();
          }
        })
        .setNeutralButton(R.string.zo_copy, (d, w) -> {
          String text = input.getText().toString().trim();
          if (!TextUtils.isEmpty(text)) {
            ClipboardManager cm = context.getSystemService(ClipboardManager.class);
            if (cm != null) {
              cm.setPrimaryClip(ClipData.newPlainText("Call note", text));
              Toast.makeText(context, R.string.zo_copied, Toast.LENGTH_SHORT).show();
            }
          }
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }
}
