/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;

/**
 * Deletes call recordings older than the user-configured retention window.
 */
public final class ZeroOneRecordingPruner {

  private static final String TAG = "ZeroOneRecPruner";

  private ZeroOneRecordingPruner() {}

  public static int pruneExpiredRecordings(@NonNull Context context) {
    int days = ZeroOneDialerPrefs.getRecordRetentionDays(context);
    if (days <= 0) {
      return 0;
    }
    long cutoffSec = (System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)) / 1000L;
    int deleted = 0;
    String selection =
        "("
            + MediaStore.Audio.Media.RELATIVE_PATH
            + " LIKE ? OR "
            + MediaStore.Audio.Media.DISPLAY_NAME
            + " LIKE ?) AND "
            + MediaStore.Audio.Media.DATE_ADDED
            + " > 0 AND "
            + MediaStore.Audio.Media.DATE_ADDED
            + " < ?";
    String[] args = new String[] {"%Call recordings%", "CallRecord_%", String.valueOf(cutoffSec)};
    try (Cursor c = context.getContentResolver().query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        new String[] {MediaStore.Audio.Media._ID},
        selection,
        args,
        null)) {
      if (c != null) {
        while (c.moveToNext()) {
          long id = c.getLong(0);
          Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
          if (context.getContentResolver().delete(uri, null, null) > 0) {
            deleted++;
          }
        }
      }
    } catch (Exception e) {
      Log.w(TAG, "Failed to prune expired call recordings", e);
    }
    if (deleted > 0) {
      Log.i(TAG, "Pruned " + deleted + " expired call recordings (>" + days + " days)");
    }
    return deleted;
  }
}
