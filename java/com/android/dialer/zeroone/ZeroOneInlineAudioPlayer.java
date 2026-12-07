/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight singleton manager that indexes MediaStore call recordings and drives
 * single-active inline playback inside expanded Recents call log cards.
 */
public final class ZeroOneInlineAudioPlayer {

  public static final class RecordingMatch {
    public final Uri uri;
    public final String displayName;
    public final long dateAddedMs;
    public final long durationMs;

    public RecordingMatch(Uri uri, String displayName, long dateAddedMs, long durationMs) {
      this.uri = uri;
      this.displayName = displayName;
      this.dateAddedMs = dateAddedMs;
      this.durationMs = durationMs;
    }

    @NonNull
    public String formatDuration() {
      long totalSec = Math.max(0L, durationMs / 1000L);
      long min = totalSec / 60L;
      long sec = totalSec % 60L;
      return String.format(Locale.US, "%02d:%02d", min, sec);
    }
  }

  public interface PlaybackListener {
    void onPlaybackStateChanged(@Nullable Uri activeUri, boolean playing, float progress);
  }

  private static final long CACHE_TTL_MS = 15_000L;
  private static final long MATCH_TIME_WINDOW_MS = 180_000L; // 3 minutes around call end

  private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
  private static final List<RecordingMatch> sCache = new ArrayList<>();
  private static volatile long sLastRefreshMs = 0L;
  private static volatile boolean sLoading = false;

  @Nullable private static MediaPlayer sPlayer;
  @Nullable private static Uri sPlayingUri;
  @Nullable private static PlaybackListener sListener;

  private static final Runnable TICK_RUNNABLE = new Runnable() {
    @Override
    public void run() {
      if (sPlayer != null && sPlayer.isPlaying() && sPlayingUri != null) {
        int dur = Math.max(1, sPlayer.getDuration());
        float progress = Math.max(0f, Math.min(1f, (float) sPlayer.getCurrentPosition() / dur));
        if (sListener != null) {
          sListener.onPlaybackStateChanged(sPlayingUri, true, progress);
        }
        MAIN_HANDLER.postDelayed(this, 160L);
      }
    }
  };

  private ZeroOneInlineAudioPlayer() {}

  public static void warmCacheAsync(@NonNull Context context, @Nullable Runnable onReady) {
    long now = System.currentTimeMillis();
    if (!sCache.isEmpty() && now - sLastRefreshMs < CACHE_TTL_MS) {
      if (onReady != null) {
        MAIN_HANDLER.post(onReady);
      }
      return;
    }
    if (sLoading) {
      return;
    }
    sLoading = true;
    final Context appCtx = context.getApplicationContext();
    new Thread(() -> {
      List<RecordingMatch> fresh = queryRecordings(appCtx);
      synchronized (sCache) {
        sCache.clear();
        sCache.addAll(fresh);
        sLastRefreshMs = System.currentTimeMillis();
      }
      sLoading = false;
      if (onReady != null) {
        MAIN_HANDLER.post(onReady);
      }
    }, "zo-rec-index").start();
  }

  @Nullable
  public static RecordingMatch findForCall(
      @Nullable String number, long callDateMs, long callDurationSec) {
    List<RecordingMatch> snapshot;
    synchronized (sCache) {
      if (sCache.isEmpty()) {
        return null;
      }
      snapshot = new ArrayList<>(sCache);
    }
    String norm = ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(number));
    String tail = norm.length() >= 7 ? norm.substring(norm.length() - 7) : norm;
    long callEndMs = callDateMs + Math.max(0L, callDurationSec) * 1000L;

    RecordingMatch bestTimeMatch = null;
    long bestDelta = Long.MAX_VALUE;
    for (RecordingMatch rec : snapshot) {
      // 1. Exact phone tail in filename + close timestamp
      boolean nameHasNumber = !TextUtils.isEmpty(tail) && rec.displayName != null
          && ZeroOneDialerPrefs.normalizeDigits(rec.displayName).contains(tail);
      long deltaStart = Math.abs(rec.dateAddedMs - callDateMs);
      long deltaEnd = Math.abs(rec.dateAddedMs - callEndMs);
      long delta = Math.min(deltaStart, deltaEnd);
      if (nameHasNumber && delta <= 600_000L) {
        return rec;
      }
      if (callDateMs > 0 && delta <= MATCH_TIME_WINDOW_MS && delta < bestDelta) {
        bestDelta = delta;
        bestTimeMatch = rec;
      }
    }
    return bestTimeMatch;
  }

  public static boolean isPlaying(@Nullable Uri uri) {
    return uri != null && uri.equals(sPlayingUri) && sPlayer != null && sPlayer.isPlaying();
  }

  public static float getProgress(@Nullable Uri uri) {
    if (uri == null || !uri.equals(sPlayingUri) || sPlayer == null) {
      return 0f;
    }
    try {
      int dur = Math.max(1, sPlayer.getDuration());
      return Math.max(0f, Math.min(1f, (float) sPlayer.getCurrentPosition() / dur));
    } catch (Exception ignored) {
      return 0f;
    }
  }

  public static void togglePlay(
      @NonNull Context context, @NonNull Uri uri, @Nullable PlaybackListener listener) {
    if (uri.equals(sPlayingUri) && sPlayer != null && sPlayer.isPlaying()) {
      stop();
      if (listener != null) {
        listener.onPlaybackStateChanged(uri, false, 0f);
      }
      return;
    }
    stop();
    sListener = listener;
    try {
      MediaPlayer player = new MediaPlayer();
      player.setAudioAttributes(
          new AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build());
      player.setDataSource(context.getApplicationContext(), uri);
      player.setOnCompletionListener(mp -> {
        Uri doneUri = sPlayingUri;
        PlaybackListener cb = sListener;
        stop();
        if (cb != null) {
          cb.onPlaybackStateChanged(doneUri, false, 0f);
        }
      });
      player.prepare();
      player.start();
      sPlayer = player;
      sPlayingUri = uri;
      if (listener != null) {
        listener.onPlaybackStateChanged(uri, true, 0.05f);
      }
      MAIN_HANDLER.postDelayed(TICK_RUNNABLE, 160L);
    } catch (Exception e) {
      stop();
      Toast.makeText(context, R.string.zo_recordings_play_error, Toast.LENGTH_SHORT).show();
    }
  }

  public static void stop() {
    MAIN_HANDLER.removeCallbacks(TICK_RUNNABLE);
    if (sPlayer != null) {
      try {
        sPlayer.stop();
      } catch (Exception ignored) {
      }
      try {
        sPlayer.release();
      } catch (Exception ignored) {
      }
      sPlayer = null;
    }
    sPlayingUri = null;
    sListener = null;
  }

  @NonNull
  private static List<RecordingMatch> queryRecordings(@NonNull Context context) {
    List<RecordingMatch> list = new ArrayList<>();
    String[] projection = new String[] {
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.DURATION
    };
    String selection =
        MediaStore.Audio.Media.RELATIVE_PATH
            + " LIKE ? OR "
            + MediaStore.Audio.Media.DISPLAY_NAME
            + " LIKE ?";
    String[] args = new String[] {"%Call recordings%", "CallRecord_%"};
    String sortOrder = MediaStore.Audio.Media.DATE_ADDED + " DESC";

    try (Cursor c = context.getContentResolver().query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        args,
        sortOrder)) {
      if (c != null) {
        int limit = 0;
        while (c.moveToNext() && limit < 120) {
          long id = c.getLong(0);
          String name = c.getString(1);
          long dateAddedMs = c.getLong(2) * 1000L;
          long durationMs = c.getLong(3);
          Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
          list.add(new RecordingMatch(uri, name, dateAddedMs, durationMs));
          limit++;
        }
      }
    } catch (Exception ignored) {
    }
    return list;
  }
}
