/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles in-call audio injection (greeting WAV + 880 Hz beep -> OUT_TELEPHONY_TX)
 * and caller downlink recording (VOICE_DOWNLINK -> .m4a) for ZeroOne Local Voicemail.
 */
public final class ZeroOneLocalVoicemailAudio {

  private static final String TAG = "ZeroOneVmAudio";

  private final Context mContext;
  private final AtomicBoolean mCancelled = new AtomicBoolean(false);
  @Nullable private volatile AudioTrack mTrack;
  @Nullable private volatile MediaRecorder mRecorder;

  public ZeroOneLocalVoicemailAudio(@NonNull Context context) {
    mContext = context.getApplicationContext();
  }

  public void cancel() {
    mCancelled.set(true);
    stopTrack();
    stopRecorder();
  }

  public boolean isCancelled() {
    return mCancelled.get();
  }

  /**
   * Streams a RIFF PCM WAV greeting (if available) followed by a 400 ms 880 Hz beep
   * directly into the telephony uplink device (AudioDeviceInfo.TYPE_TELEPHONY).
   * Blocking call — run on a background thread.
   */
  public void playGreetingAndBeepBlocking(@Nullable File greetingWav) {
    mCancelled.set(false);
    AudioDeviceInfo txDevice = findTelephonyTxDevice();
    if (greetingWav != null && greetingWav.exists() && greetingWav.length() > 44) {
      playWavFile(greetingWav, txDevice);
    }
    if (!mCancelled.get()) {
      playBeepTone(txDevice, 16000, 880.0, 420);
    }
  }

  public boolean startRecordingCaller(@NonNull File destFile) {
    if (mCancelled.get()) return false;
    // Prefer VOICE_DOWNLINK (caller audio only); fall back to VOICE_CALL if unsupported.
    int[] sources = {
        MediaRecorder.AudioSource.VOICE_DOWNLINK,
        MediaRecorder.AudioSource.VOICE_CALL,
        MediaRecorder.AudioSource.VOICE_COMMUNICATION
    };
    for (int src : sources) {
      MediaRecorder rec = new MediaRecorder();
      try {
        rec.setAudioSource(src);
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        rec.setAudioSamplingRate(16000);
        rec.setAudioEncodingBitRate(32000);
        rec.setOutputFile(destFile.getAbsolutePath());
        rec.prepare();
        rec.start();
        mRecorder = rec;
        Log.i(TAG, "Voicemail recording started with source=" + src);
        return true;
      } catch (Exception e) {
        Log.w(TAG, "AudioSource " + src + " failed, trying fallback", e);
        try {
          rec.reset();
          rec.release();
        } catch (Exception ignored) {}
      }
    }
    return false;
  }

  public void stopRecorder() {
    MediaRecorder rec = mRecorder;
    mRecorder = null;
    if (rec != null) {
      try {
        rec.stop();
      } catch (Exception ignored) {}
      try {
        rec.reset();
        rec.release();
      } catch (Exception ignored) {}
    }
  }

  private void stopTrack() {
    AudioTrack t = mTrack;
    mTrack = null;
    if (t != null) {
      try {
        t.pause();
        t.flush();
        t.stop();
      } catch (Exception ignored) {}
      try {
        t.release();
      } catch (Exception ignored) {}
    }
  }

  @Nullable
  private AudioDeviceInfo findTelephonyTxDevice() {
    AudioManager am = mContext.getSystemService(AudioManager.class);
    if (am == null) return null;
    AudioDeviceInfo[] outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
    for (AudioDeviceInfo dev : outputs) {
      if (dev.getType() == AudioDeviceInfo.TYPE_TELEPHONY) {
        return dev;
      }
    }
    return null;
  }

  private void playWavFile(@NonNull File wavFile, @Nullable AudioDeviceInfo txDevice) {
    try (FileInputStream fis = new FileInputStream(wavFile)) {
      byte[] riff = new byte[12];
      if (fis.read(riff) < 12) return;
      if (riff[0] != 'R' || riff[1] != 'I' || riff[2] != 'F' || riff[3] != 'F') return;

      int channels = 1;
      int sampleRate = 16000;
      long dataRemaining = -1L;
      byte[] chunkHdr = new byte[8];
      while (fis.read(chunkHdr) == 8) {
        int chunkSize = readIntLe(chunkHdr, 4);
        if (chunkSize < 0) break;
        if (chunkHdr[0] == 'f' && chunkHdr[1] == 'm' && chunkHdr[2] == 't' && chunkHdr[3] == ' ') {
          byte[] fmt = new byte[Math.min(chunkSize, 64)];
          int got = fis.read(fmt);
          if (got >= 16) {
            channels = (fmt[2] & 0xFF) | ((fmt[3] & 0xFF) << 8);
            sampleRate = readIntLe(fmt, 4);
          }
          int extra = chunkSize - Math.max(0, got);
          if (extra > 0) skipFully(fis, extra);
        } else if (chunkHdr[0] == 'd' && chunkHdr[1] == 'a'
            && chunkHdr[2] == 't' && chunkHdr[3] == 'a') {
          dataRemaining = chunkSize;
          break;
        } else {
          // Skip unknown chunk (LIST, JUNK, fact, etc.) + word-alignment pad byte
          skipFully(fis, chunkSize + (chunkSize & 1));
        }
      }
      if (dataRemaining <= 0) return;
      if (sampleRate < 8000 || sampleRate > 48000) sampleRate = 16000;
      int channelMask = channels >= 2
              ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO;

      AudioTrack track = buildTelephonyTrack(sampleRate, channelMask, txDevice);
      if (track == null) return;
      mTrack = track;
      track.play();

      byte[] buf = new byte[4096];
      while (!mCancelled.get() && dataRemaining > 0) {
        int toRead = (int) Math.min(buf.length, dataRemaining);
        int n = fis.read(buf, 0, toRead);
        if (n <= 0) break;
        dataRemaining -= n;
        int written = track.write(buf, 0, n);
        if (written < 0) break;
      }
      if (!mCancelled.get()) {
        try {
          Thread.sleep(220L);
        } catch (InterruptedException ignored) {}
      }
    } catch (Exception e) {
      Log.w(TAG, "playWavFile failed", e);
    } finally {
      stopTrack();
    }
  }

  private static void skipFully(FileInputStream fis, long bytes) throws Exception {
    long rem = bytes;
    while (rem > 0) {
      long skipped = fis.skip(rem);
      if (skipped <= 0) break;
      rem -= skipped;
    }
  }

  private void playBeepTone(
      @Nullable AudioDeviceInfo txDevice, int sampleRate, double freqHz, int durationMs) {
    int numSamples = (sampleRate * durationMs) / 1000;
    short[] pcm = new short[numSamples];
    for (int i = 0; i < numSamples; i++) {
      double env = 1.0;
      int fade = sampleRate / 50; // 20 ms smooth fade in/out
      if (i < fade) env = (double) i / fade;
      else if (i > numSamples - fade) env = (double) (numSamples - i) / fade;
      double val = Math.sin(2.0 * Math.PI * freqHz * i / sampleRate) * 0.45 * env;
      pcm[i] = (short) (val * Short.MAX_VALUE);
    }
    AudioTrack track = buildTelephonyTrack(sampleRate, AudioFormat.CHANNEL_OUT_MONO, txDevice);
    if (track == null) return;
    mTrack = track;
    try {
      track.play();
      int offset = 0;
      while (!mCancelled.get() && offset < pcm.length) {
        int chunk = Math.min(1024, pcm.length - offset);
        int written = track.write(pcm, offset, chunk);
        if (written <= 0) break;
        offset += written;
      }
      if (!mCancelled.get()) {
        try {
          Thread.sleep(160L);
        } catch (InterruptedException ignored) {}
      }
    } catch (Exception e) {
      Log.w(TAG, "playBeepTone failed", e);
    } finally {
      stopTrack();
    }
  }

  @Nullable
  private AudioTrack buildTelephonyTrack(
      int sampleRate, int channelMask, @Nullable AudioDeviceInfo txDevice) {
    int minBuf = AudioTrack.getMinBufferSize(
        sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT);
    int bufSize = Math.max(minBuf * 2, 8192);
    AudioAttributes attrs = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build();
    AudioFormat format = new AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelMask(channelMask)
        .build();
    try {
      AudioTrack track = new AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(format)
          .setBufferSizeInBytes(bufSize)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build();
      if (txDevice != null) {
        boolean routed = track.setPreferredDevice(txDevice);
        Log.i(TAG, "AudioTrack routed to TYPE_TELEPHONY: " + routed);
      }
      return track;
    } catch (Exception e) {
      Log.e(TAG, "Failed creating telephony AudioTrack", e);
      return null;
    }
  }

  private static int readIntLe(byte[] b, int off) {
    return (b[off] & 0xFF)
        | ((b[off + 1] & 0xFF) << 8)
        | ((b[off + 2] & 0xFF) << 16)
        | ((b[off + 3] & 0xFF) << 24);
  }
}
