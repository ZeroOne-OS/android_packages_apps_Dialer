/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.dialer.R;
import com.android.dialer.app.BaseActivity;
import com.android.dialer.app.settings.DialerSettingsActivity;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-app Call Recordings Manager with inline playback, seekbar, share, and delete.
 */
public class ZeroOneRecordingsActivity extends BaseActivity {

  private static final class RecordingItem {
    final long id;
    final Uri uri;
    final String displayName;
    final String mimeType;
    final long dateAddedMs;
    final long durationMs;
    final long sizeBytes;

    RecordingItem(
        long id,
        Uri uri,
        String displayName,
        String mimeType,
        long dateAddedMs,
        long durationMs,
        long sizeBytes) {
      this.id = id;
      this.uri = uri;
      this.displayName = displayName;
      this.mimeType = mimeType;
      this.dateAddedMs = dateAddedMs;
      this.durationMs = durationMs;
      this.sizeBytes = sizeBytes;
    }
  }

  private RecyclerView mRecyclerView;
  private TextView mEmptyView;
  private TextView mHeroSubtitle;
  private RecordingsAdapter mAdapter;
  private final List<RecordingItem> mItems = new ArrayList<>();

  @Nullable private MediaPlayer mPlayer;
  private long mPlayingId = -1L;
  private final Handler mHandler = new Handler(Looper.getMainLooper());

  private final Runnable mProgressUpdater = new Runnable() {
    @Override
    public void run() {
      if (mPlayer != null && mPlayer.isPlaying() && mPlayingId != -1L) {
        mAdapter.notifyDataSetChanged();
        mHandler.postDelayed(this, 300L);
      }
    }
  };

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.zeroone_recordings_activity);

    View mainLayout = findViewById(R.id.main_layout);
    mainLayout.setBackground(ZeroOneStyleEngine.createCanvasBackground(this));
    getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
    getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);

    Toolbar toolbar = findViewById(R.id.zo_recordings_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
      getSupportActionBar().setTitle(R.string.zo_recordings_title);
    }
    toolbar.setNavigationOnClickListener(v -> finish());

    View heroCard = findViewById(R.id.zo_vault_hero_card);
    TextView heroTitle = findViewById(R.id.zo_vault_hero_title);
    mHeroSubtitle = findViewById(R.id.zo_vault_hero_subtitle);
    TextView studioBtn = findViewById(R.id.zo_vault_studio_btn);
    if (heroCard != null) {
      heroCard.setBackground(ZeroOneStyleEngine.createVaultHeroBackground(this));
      heroCard.setElevation(
          ZeroOneStyleEngine.dp(this, ZeroOneStyleEngine.isSoftDepth(this) ? 4f : 0f));
    }
    if (heroTitle != null) {
      heroTitle.setTextColor(ZeroOneStyleEngine.getOnPrimaryContainer(this));
    }
    if (mHeroSubtitle != null) {
      mHeroSubtitle.setTextColor(ZeroOneStyleEngine.getOnPrimaryContainer(this));
      mHeroSubtitle.setAlpha(0.84f);
    }
    if (studioBtn != null) {
      studioBtn.setBackground(
          ZeroOneStyleEngine.createHeaderPillBackground(this, /* accent= */ false));
      studioBtn.setTextColor(ZeroOneStyleEngine.getTextPrimary(this));
      studioBtn.setOnClickListener(
          v -> {
            ZeroOneStyleEngine.animateSpringBounce(v);
            startActivity(new Intent(this, DialerSettingsActivity.class));
          });
    }

    mEmptyView = findViewById(R.id.zo_recordings_empty);
    mRecyclerView = findViewById(R.id.zo_recordings_list);
    mRecyclerView.setLayoutManager(new LinearLayoutManager(this));
    mAdapter = new RecordingsAdapter();
    mRecyclerView.setAdapter(mAdapter);

    setupInsets(mainLayout);
    updateVaultHeroSummary();
    loadRecordingsAsync();
  }

  private void updateVaultHeroSummary() {
    if (mHeroSubtitle == null) {
      return;
    }
    String modeVal = ZeroOneDialerPrefs.getAutoRecordMode(this);
    String[] values = getResources().getStringArray(R.array.zo_auto_record_mode_values);
    String[] entries = getResources().getStringArray(R.array.zo_auto_record_mode_entries);
    String modeLabel = modeVal;
    for (int i = 0; i < values.length && i < entries.length; i++) {
      if (values[i].equals(modeVal)) {
        modeLabel = entries[i];
        break;
      }
    }
    mHeroSubtitle.setText(getString(R.string.zo_vault_hero_subtitle, mItems.size(), modeLabel));
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    stopPlayback();
  }

  private void loadRecordingsAsync() {
    new Thread(() -> {
      ZeroOneRecordingPruner.pruneExpiredRecordings(this);
      List<RecordingItem> loaded = queryRecordings();
      runOnUiThread(() -> {
        mItems.clear();
        mItems.addAll(loaded);
        mEmptyView.setVisibility(mItems.isEmpty() ? View.VISIBLE : View.GONE);
        updateVaultHeroSummary();
        mAdapter.notifyDataSetChanged();
      });
    }).start();
  }

  private List<RecordingItem> queryRecordings() {
    List<RecordingItem> list = new ArrayList<>();
    String[] projection = new String[] {
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.MIME_TYPE,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.SIZE,
    };
    String selection =
        MediaStore.Audio.Media.RELATIVE_PATH
            + " LIKE ? OR "
            + MediaStore.Audio.Media.DISPLAY_NAME
            + " LIKE ?";
    String[] args = new String[] {"%Call recordings%", "CallRecord_%"};
    String sortOrder = MediaStore.Audio.Media.DATE_ADDED + " DESC";

    try (Cursor c = getContentResolver().query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        args,
        sortOrder)) {
      if (c != null) {
        while (c.moveToNext()) {
          long id = c.getLong(0);
          String name = c.getString(1);
          String mime = c.getString(2);
          long dateAddedMs = c.getLong(3) * 1000L;
          long durationMs = c.getLong(4);
          long size = c.getLong(5);
          Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
          list.add(new RecordingItem(id, uri, name, mime, dateAddedMs, durationMs, size));
        }
      }
    } catch (Exception ignored) {
    }
    return list;
  }

  private void togglePlay(@NonNull RecordingItem item) {
    if (mPlayingId == item.id && mPlayer != null) {
      if (mPlayer.isPlaying()) {
        mPlayer.pause();
        mHandler.removeCallbacks(mProgressUpdater);
      } else {
        mPlayer.start();
        mHandler.post(mProgressUpdater);
      }
      mAdapter.notifyDataSetChanged();
      return;
    }

    stopPlayback();
    try {
      MediaPlayer mp = new MediaPlayer();
      mp.setAudioAttributes(
          new AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build());
      mp.setDataSource(this, item.uri);
      mp.setOnCompletionListener(player -> {
        stopPlayback();
        mAdapter.notifyDataSetChanged();
      });
      mp.prepare();
      mp.start();
      mPlayer = mp;
      mPlayingId = item.id;
      mHandler.post(mProgressUpdater);
      mAdapter.notifyDataSetChanged();
    } catch (Exception e) {
      stopPlayback();
      Toast.makeText(this, R.string.zo_recordings_play_error, Toast.LENGTH_SHORT).show();
    }
  }

  private void stopPlayback() {
    mHandler.removeCallbacks(mProgressUpdater);
    if (mPlayer != null) {
      try {
        if (mPlayer.isPlaying()) {
          mPlayer.stop();
        }
        mPlayer.release();
      } catch (Exception ignored) {
      }
      mPlayer = null;
    }
    mPlayingId = -1L;
  }

  private void shareRecording(@NonNull RecordingItem item) {
    Intent share = new Intent(Intent.ACTION_SEND);
    share.setType(item.mimeType != null ? item.mimeType : "audio/*");
    share.putExtra(Intent.EXTRA_STREAM, item.uri);
    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    startActivity(Intent.createChooser(share, getString(R.string.zo_share)));
  }

  private void confirmDelete(@NonNull RecordingItem item) {
    new AlertDialog.Builder(this)
        .setTitle(R.string.zo_delete)
        .setMessage(getString(R.string.zo_recordings_delete_confirm, item.displayName))
        .setPositiveButton(R.string.zo_delete, (d, w) -> {
          if (mPlayingId == item.id) {
            stopPlayback();
          }
          try {
            getContentResolver().delete(item.uri, null, null);
          } catch (Exception ignored) {
          }
          loadRecordingsAsync();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private static String formatMs(long ms) {
    long totalSec = Math.max(0L, ms / 1000L);
    long min = totalSec / 60L;
    long sec = totalSec % 60L;
    return String.format(Locale.US, "%02d:%02d", min, sec);
  }

  private final class RecordingsAdapter extends RecyclerView.Adapter<RecordingsAdapter.Holder> {

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
      View v = LayoutInflater.from(parent.getContext())
          .inflate(R.layout.zeroone_recording_item, parent, false);
      return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
      RecordingItem item = mItems.get(position);
      h.title.setText(item.displayName);
      String dateText = DateFormat.getMediumDateFormat(ZeroOneRecordingsActivity.this)
          .format(new Date(item.dateAddedMs));
      String sizeText = Formatter.formatShortFileSize(ZeroOneRecordingsActivity.this, item.sizeBytes);
      h.subtitle.setText(dateText + " · " + formatMs(item.durationMs) + " · " + sizeText);

      boolean isCurrent = mPlayingId == item.id && mPlayer != null;
      boolean isPlaying = isCurrent && mPlayer.isPlaying();
      if (h.cardSurface != null) {
        h.cardSurface.setBackground(
            ZeroOneStyleEngine.createCardBackground(
                ZeroOneRecordingsActivity.this, isCurrent, 22f, 22f));
        h.cardSurface.setElevation(
            ZeroOneStyleEngine.dp(
                ZeroOneRecordingsActivity.this,
                ZeroOneStyleEngine.isSoftDepth(ZeroOneRecordingsActivity.this)
                    ? (isCurrent ? 5f : 2.5f)
                    : 0f));
      }
      h.playBtn.setText(isPlaying ? R.string.zo_pause : R.string.zo_play);
      h.playBtn.setOnClickListener(v -> togglePlay(item));
      h.shareBtn.setOnClickListener(v -> shareRecording(item));
      h.deleteBtn.setOnClickListener(v -> confirmDelete(item));

      if (isCurrent) {
        h.playerRow.setVisibility(View.VISIBLE);
        int dur = Math.max(1, mPlayer.getDuration());
        int pos = Math.max(0, Math.min(dur, mPlayer.getCurrentPosition()));
        h.seekBar.setMax(dur);
        h.seekBar.setProgress(pos);
        h.timeText.setText(formatMs(pos) + " / " + formatMs(dur));
        h.seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
          @Override
          public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            if (fromUser && mPlayer != null && mPlayingId == item.id) {
              mPlayer.seekTo(progress);
              h.timeText.setText(formatMs(progress) + " / " + formatMs(dur));
            }
          }

          @Override
          public void onStartTrackingTouch(SeekBar seekBar) {}

          @Override
          public void onStopTrackingTouch(SeekBar seekBar) {}
        });
      } else {
        h.playerRow.setVisibility(View.GONE);
        h.seekBar.setOnSeekBarChangeListener(null);
      }
    }

    @Override
    public int getItemCount() {
      return mItems.size();
    }

    final class Holder extends RecyclerView.ViewHolder {
      final View cardSurface;
      final TextView title;
      final TextView subtitle;
      final Button playBtn;
      final Button shareBtn;
      final Button deleteBtn;
      final View playerRow;
      final SeekBar seekBar;
      final TextView timeText;

      Holder(@NonNull View itemView) {
        super(itemView);
        cardSurface = itemView.findViewById(R.id.zo_rec_card_surface);
        title = itemView.findViewById(R.id.zo_rec_title);
        subtitle = itemView.findViewById(R.id.zo_rec_subtitle);
        playBtn = itemView.findViewById(R.id.zo_rec_play_btn);
        shareBtn = itemView.findViewById(R.id.zo_rec_share_btn);
        deleteBtn = itemView.findViewById(R.id.zo_rec_delete_btn);
        playerRow = itemView.findViewById(R.id.zo_rec_player_row);
        seekBar = itemView.findViewById(R.id.zo_rec_seekbar);
        timeText = itemView.findViewById(R.id.zo_rec_time);
      }
    }
  }
}
