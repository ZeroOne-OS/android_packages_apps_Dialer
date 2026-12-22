/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog.Calls;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;

import com.android.dialer.common.LogUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Deletes calls from the call history off the main thread, and puts them back on undo. */
public final class ZeroOneCallLogDeleter {

  /** What every call log entry has, in case the provider refuses one of the other columns. */
  private static final String[] ESSENTIAL_COLUMNS = {
    Calls.NUMBER,
    Calls.NUMBER_PRESENTATION,
    Calls.POST_DIAL_DIGITS,
    Calls.VIA_NUMBER,
    Calls.TYPE,
    Calls.FEATURES,
    Calls.DATE,
    Calls.DURATION,
    Calls.NEW,
    Calls.IS_READ,
    Calls.COUNTRY_ISO,
    Calls.PHONE_ACCOUNT_COMPONENT_NAME,
    Calls.PHONE_ACCOUNT_ID,
  };

  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  private ZeroOneCallLogDeleter() {}

  /**
   * Deletes the calls with the given row ids.
   *
   * @param onDone runs on the main thread with the deleted rows for {@link #restore}; empty if
   *     nothing was deleted
   */
  @MainThread
  public static void delete(
      @NonNull Context context,
      @NonNull long[] callIds,
      @NonNull Consumer<List<ContentValues>> onDone) {
    ContentResolver resolver = context.getApplicationContext().getContentResolver();
    long[] ids = callIds.clone();
    EXECUTOR.execute(
        () -> {
          List<ContentValues> deleted = new ArrayList<>();
          try {
            String where = Calls._ID + " IN (" + join(ids) + ")";
            List<ContentValues> rows = read(resolver, where);
            if (resolver.delete(Calls.CONTENT_URI, where, null) > 0) {
              deleted = rows;
            }
          } catch (RuntimeException e) {
            LogUtil.e("ZeroOneCallLogDeleter.delete", "could not delete the calls", e);
          }
          List<ContentValues> result = deleted;
          MAIN.post(() -> onDone.accept(result));
        });
  }

  /** Inserts rows that {@link #delete} returned. {@code onDone} runs on the main thread. */
  @MainThread
  public static void restore(
      @NonNull Context context, @NonNull List<ContentValues> rows, @NonNull Runnable onDone) {
    ContentResolver resolver = context.getApplicationContext().getContentResolver();
    EXECUTOR.execute(
        () -> {
          for (ContentValues row : rows) {
            try {
              resolver.insert(Calls.CONTENT_URI, row);
            } catch (RuntimeException e) {
              LogUtil.w("ZeroOneCallLogDeleter.restore", "retrying with fewer columns: " + e);
              insertEssential(resolver, row);
            }
          }
          MAIN.post(onDone);
        });
  }

  private static void insertEssential(ContentResolver resolver, ContentValues row) {
    ContentValues essential = new ContentValues();
    for (String column : ESSENTIAL_COLUMNS) {
      if (row.containsKey(column)) {
        essential.put(column, row.getAsString(column));
      }
    }
    try {
      resolver.insert(Calls.CONTENT_URI, essential);
    } catch (RuntimeException e) {
      LogUtil.e("ZeroOneCallLogDeleter.restore", "could not restore a call", e);
    }
  }

  private static List<ContentValues> read(ContentResolver resolver, String where) {
    List<ContentValues> rows = new ArrayList<>();
    try (Cursor cursor = resolver.query(Calls.CONTENT_URI, null, where, null, null)) {
      while (cursor != null && cursor.moveToNext()) {
        ContentValues row = new ContentValues();
        DatabaseUtils.cursorRowToContentValues(cursor, row);
        row.remove(Calls._ID);
        rows.add(row);
      }
    }
    return rows;
  }

  private static String join(long[] ids) {
    StringBuilder joined = new StringBuilder();
    for (long id : ids) {
      if (joined.length() > 0) {
        joined.append(',');
      }
      joined.append(id);
    }
    return joined.toString();
  }
}
