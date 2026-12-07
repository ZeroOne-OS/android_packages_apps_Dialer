/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.android.dialer.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dialog for configuring the Local Voicemail greeting:
 * - TTS greeting (editable text, offline synthesized to WAV)
 * - Custom voice greeting (recorded directly from mic as 16 kHz mono PCM WAV)
 * - Instant preview playback
 */
public final class ZeroOneVoicemailGreetingDialog {

  private static final int SAMPLE_RATE = 16000;
  private static final int MAX_GREETING_SECONDS = 25;

  private ZeroOneVoicemailGreetingDialog() {}

  public static void show(@NonNull Context context, @Nullable Runnable onUpdated) {
    final Handler main = new Handler(Looper.getMainLooper());
    final AtomicBoolean recording = new AtomicBoolean(false);
    final MediaPlayer[] playerHolder = new MediaPlayer[1];

    int pad = ZeroOneStyleEngine.dpInt(context, 18f);
    LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(pad, pad, pad, pad);

    RadioGroup modeGroup = new RadioGroup(context);
    RadioButton rbTts = new RadioButton(context);
    rbTts.setText(R.string.zo_vm_greeting_mode_tts);
    RadioButton rbCustom = new RadioButton(context);
    rbCustom.setText(R.string.zo_vm_greeting_mode_custom);
    modeGroup.addView(rbTts);
    modeGroup.addView(rbCustom);
    boolean initCustom = ZeroOneDialerPrefs.isLocalVoicemailCustomGreeting(context);
    rbCustom.setChecked(initCustom);
    rbTts.setChecked(!initCustom);
    root.addView(modeGroup);

    TextView ttsLabel = new TextView(context);
    ttsLabel.setText(R.string.zo_vm_greeting_text_label);
    ttsLabel.setTextSize(12.5f);
    ttsLabel.setPadding(0, ZeroOneStyleEngine.dpInt(context, 10f), 0, 0);
    root.addView(ttsLabel);

    EditText ttsInput = new EditText(context);
    ttsInput.setText(ZeroOneDialerPrefs.getLocalVoicemailGreetingText(context));
    ttsInput.setMinLines(2);
    ttsInput.setMaxLines(4);
    root.addView(ttsInput);

    // Custom recording controls row
    LinearLayout recRow = new LinearLayout(context);
    recRow.setOrientation(LinearLayout.HORIZONTAL);
    recRow.setGravity(Gravity.CENTER_VERTICAL);
    recRow.setPadding(0, ZeroOneStyleEngine.dpInt(context, 10f), 0, 0);

    Button recBtn = new Button(context);
    recBtn.setText(R.string.zo_vm_record_greeting);
    Button previewBtn = new Button(context);
    previewBtn.setText(R.string.zo_vm_preview_greeting);

    LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    recRow.addView(recBtn, bLp);
    recRow.addView(previewBtn, bLp);
    root.addView(recRow);

    Runnable stopPreview = () -> {
      if (playerHolder[0] != null) {
        try {
          if (playerHolder[0].isPlaying()) playerHolder[0].stop();
          playerHolder[0].release();
        } catch (Exception ignored) {}
        playerHolder[0] = null;
      }
    };

    recBtn.setOnClickListener(v -> {
      if (recording.get()) {
        recording.set(false);
        recBtn.setText(R.string.zo_vm_record_greeting);
        return;
      }
      if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
          != PackageManager.PERMISSION_GRANTED) {
        Toast.makeText(context, R.string.zo_vm_mic_permission_needed, Toast.LENGTH_SHORT).show();
        return;
      }
      stopPreview.run();
      recording.set(true);
      recBtn.setText(R.string.zo_vm_stop_recording);
      rbCustom.setChecked(true);

      new Thread(() -> {
        int minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf * 2, 4096);
        AudioRecord ar = null;
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        try {
          ar = new AudioRecord(
              MediaRecorder.AudioSource.MIC,
              SAMPLE_RATE,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
              bufSize);
          if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
            throw new IllegalStateException("AudioRecord init failed");
          }
          ar.startRecording();
          byte[] chunk = new byte[2048];
          long deadline = System.currentTimeMillis() + MAX_GREETING_SECONDS * 1000L;
          while (recording.get() && System.currentTimeMillis() < deadline) {
            int n = ar.read(chunk, 0, chunk.length);
            if (n > 0) pcm.write(chunk, 0, n);
          }
          ar.stop();
          byte[] raw = pcm.toByteArray();
          File dest = ZeroOneLocalVoicemailStore.getCustomGreetingFile(context);
          boolean saved = raw.length > 3200
              && ZeroOneLocalVoicemailStore.writePcm16MonoWav(dest, raw, SAMPLE_RATE);
          main.post(() -> {
            recording.set(false);
            recBtn.setText(R.string.zo_vm_record_greeting);
            if (saved) {
              ZeroOneDialerPrefs.setLocalVoicemailCustomGreeting(context, true);
              Toast.makeText(context, R.string.zo_vm_custom_greeting_saved,
                  Toast.LENGTH_SHORT).show();
            } else {
              Toast.makeText(context, R.string.zo_recordings_play_error,
                  Toast.LENGTH_SHORT).show();
            }
          });
        } catch (Exception e) {
          main.post(() -> {
            recording.set(false);
            recBtn.setText(R.string.zo_vm_record_greeting);
            Toast.makeText(context, R.string.zo_recordings_play_error, Toast.LENGTH_SHORT).show();
          });
        } finally {
          if (ar != null) {
            try { ar.release(); } catch (Exception ignored) {}
          }
        }
      }).start();
    });

    previewBtn.setOnClickListener(v -> {
      stopPreview.run();
      boolean useCustom = rbCustom.isChecked();
      if (useCustom) {
        File custom = ZeroOneLocalVoicemailStore.getCustomGreetingFile(context);
        if (!custom.exists() || custom.length() <= 44) {
          Toast.makeText(context, R.string.zo_vm_no_custom_greeting, Toast.LENGTH_SHORT).show();
          return;
        }
        playWavPreview(context, custom, playerHolder);
      } else {
        String txt = ttsInput.getText().toString().trim();
        if (!TextUtils.isEmpty(txt)) {
          ZeroOneDialerPrefs.setLocalVoicemailGreetingText(context, txt);
        }
        Toast.makeText(context, R.string.zo_vm_synthesizing_tts, Toast.LENGTH_SHORT).show();
        ZeroOneLocalVoicemailManager.ensureTtsGreetingReadyAsync(context, () -> {
          File ttsWav = ZeroOneLocalVoicemailStore.getTtsGreetingFile(context);
          if (ttsWav.exists() && ttsWav.length() > 44) {
            playWavPreview(context, ttsWav, playerHolder);
          }
        });
      }
    });

    AlertDialog dialog = new AlertDialog.Builder(context)
        .setTitle(R.string.zo_vm_greeting_title)
        .setView(root)
        .setPositiveButton(android.R.string.ok, (d, w) -> {
          recording.set(false);
          stopPreview.run();
          String txt = ttsInput.getText().toString().trim();
          if (!TextUtils.isEmpty(txt)) {
            ZeroOneDialerPrefs.setLocalVoicemailGreetingText(context, txt);
          }
          boolean useCustom = rbCustom.isChecked()
              && ZeroOneLocalVoicemailStore.getCustomGreetingFile(context).exists();
          ZeroOneDialerPrefs.setLocalVoicemailCustomGreeting(context, useCustom);
          if (!useCustom) {
            ZeroOneLocalVoicemailManager.ensureTtsGreetingReadyAsync(context, onUpdated);
          } else if (onUpdated != null) {
            onUpdated.run();
          }
        })
        .setNegativeButton(android.R.string.cancel, (d, w) -> {
          recording.set(false);
          stopPreview.run();
        })
        .create();
    dialog.setOnDismissListener(d -> {
      recording.set(false);
      stopPreview.run();
    });
    dialog.show();
  }

  private static void playWavPreview(
      @NonNull Context context, @NonNull File file, @NonNull MediaPlayer[] holder) {
    try {
      MediaPlayer mp = new MediaPlayer();
      mp.setAudioAttributes(new AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build());
      mp.setDataSource(file.getAbsolutePath());
      mp.setOnCompletionListener(p -> {
        try { p.release(); } catch (Exception ignored) {}
        if (holder[0] == p) holder[0] = null;
      });
      mp.prepare();
      mp.start();
      holder[0] = mp;
    } catch (Exception e) {
      Toast.makeText(context, R.string.zo_recordings_play_error, Toast.LENGTH_SHORT).show();
    }
  }
}
