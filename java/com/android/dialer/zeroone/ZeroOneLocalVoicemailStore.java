/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Local storage for ZeroOne on-device voicemails and greeting WAV files.
 * All files stay in app-private storage (files/zeroone_voicemails/).
 */
public final class ZeroOneLocalVoicemailStore {

  private static final String TAG = "ZeroOneVmStore";
  private static final String DIR_NAME = "zeroone_voicemails";
  private static final String INDEX_FILE = "index.json";
  private static final String CUSTOM_GREETING_WAV = "greeting_custom.wav";
  private static final String TTS_GREETING_WAV = "greeting_tts.wav";

  private ZeroOneLocalVoicemailStore() {}

  public static final class VoicemailEntry {
    public String id;
    public String filePath;
    public String callerName;
    public String phoneNumber;
    public long timestampMs;
    public long durationMs;
    public boolean read;
  }

  @NonNull
  public static File getDir(@NonNull Context context) {
    File dir = new File(context.getApplicationContext().getFilesDir(), DIR_NAME);
    if (!dir.exists()) {
      dir.mkdirs();
    }
    return dir;
  }

  @NonNull
  public static File getCustomGreetingFile(@NonNull Context context) {
    return new File(getDir(context), CUSTOM_GREETING_WAV);
  }

  @NonNull
  public static File getTtsGreetingFile(@NonNull Context context) {
    return new File(getDir(context), TTS_GREETING_WAV);
  }

  @Nullable
  public static File getActiveGreetingFile(@NonNull Context context) {
    if (ZeroOneDialerPrefs.isLocalVoicemailCustomGreeting(context)) {
      File custom = getCustomGreetingFile(context);
      if (custom.exists() && custom.length() > 44) {
        return custom;
      }
    }
    File tts = getTtsGreetingFile(context);
    if (tts.exists() && tts.length() > 44) {
      return tts;
    }
    return null;
  }

  @NonNull
  public static File createNewVoicemailFile(@NonNull Context context, @NonNull String id) {
    return new File(getDir(context), "vm_" + id + ".m4a");
  }

  @NonNull
  public static synchronized List<VoicemailEntry> list(@NonNull Context context) {
    List<VoicemailEntry> out = new ArrayList<>();
    File index = new File(getDir(context), INDEX_FILE);
    if (!index.exists()) {
      return out;
    }
    try (FileInputStream fis = new FileInputStream(index)) {
      byte[] raw = new byte[(int) index.length()];
      int read = fis.read(raw);
      if (read <= 0) return out;
      JSONArray arr = new JSONArray(new String(raw, 0, read, StandardCharsets.UTF_8));
      for (int i = 0; i < arr.length(); i++) {
        JSONObject o = arr.optJSONObject(i);
        if (o == null) continue;
        String path = o.optString("filePath", "");
        if (TextUtils.isEmpty(path) || !new File(path).exists()) {
          continue;
        }
        VoicemailEntry e = new VoicemailEntry();
        e.id = o.optString("id", String.valueOf(i));
        e.filePath = path;
        e.callerName = o.optString("callerName", "");
        e.phoneNumber = o.optString("phoneNumber", "");
        e.timestampMs = o.optLong("timestampMs", 0L);
        e.durationMs = o.optLong("durationMs", 0L);
        e.read = o.optBoolean("read", false);
        out.add(e);
      }
    } catch (Exception e) {
      Log.w(TAG, "Failed reading voicemail index", e);
    }
    Collections.sort(out, (a, b) -> Long.compare(b.timestampMs, a.timestampMs));
    return out;
  }

  public static synchronized void save(
      @NonNull Context context, @NonNull VoicemailEntry entry) {
    List<VoicemailEntry> all = list(context);
    all.add(0, entry);
    persist(context, all);
  }

  public static synchronized void markRead(@NonNull Context context, @NonNull String id) {
    List<VoicemailEntry> all = list(context);
    boolean changed = false;
    for (VoicemailEntry e : all) {
      if (id.equals(e.id) && !e.read) {
        e.read = true;
        changed = true;
      }
    }
    if (changed) {
      persist(context, all);
    }
  }

  public static synchronized void delete(@NonNull Context context, @NonNull String id) {
    List<VoicemailEntry> all = list(context);
    List<VoicemailEntry> remaining = new ArrayList<>();
    for (VoicemailEntry e : all) {
      if (id.equals(e.id)) {
        if (!TextUtils.isEmpty(e.filePath)) {
          new File(e.filePath).delete();
        }
      } else {
        remaining.add(e);
      }
    }
    persist(context, remaining);
  }

  public static int getUnreadCount(@NonNull Context context) {
    int count = 0;
    for (VoicemailEntry e : list(context)) {
      if (!e.read) count++;
    }
    return count;
  }

  /**
   * Writes raw 16-bit mono PCM samples into a standard RIFF WAVE file.
   */
  public static boolean writePcm16MonoWav(
      @NonNull File dest, @NonNull byte[] pcmData, int sampleRate) {
    try (FileOutputStream fos = new FileOutputStream(dest)) {
      int dataLen = pcmData.length;
      int totalDataLen = dataLen + 36;
      int byteRate = sampleRate * 2;
      byte[] header = new byte[44];
      header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
      writeIntLe(header, 4, totalDataLen);
      header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
      header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
      writeIntLe(header, 16, 16); // PCM chunk size
      header[20] = 1; header[21] = 0; // AudioFormat = PCM
      header[22] = 1; header[23] = 0; // Mono
      writeIntLe(header, 24, sampleRate);
      writeIntLe(header, 28, byteRate);
      header[32] = 2; header[33] = 0; // BlockAlign = 2
      header[34] = 16; header[35] = 0; // BitsPerSample = 16
      header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
      writeIntLe(header, 40, dataLen);
      fos.write(header);
      fos.write(pcmData);
      fos.flush();
      return true;
    } catch (Exception e) {
      Log.e(TAG, "writePcm16MonoWav failed", e);
      return false;
    }
  }

  private static void writeIntLe(byte[] b, int off, int val) {
    b[off] = (byte) (val & 0xFF);
    b[off + 1] = (byte) ((val >>> 8) & 0xFF);
    b[off + 2] = (byte) ((val >>> 16) & 0xFF);
    b[off + 3] = (byte) ((val >>> 24) & 0xFF);
  }

  private static void persist(@NonNull Context context, @NonNull List<VoicemailEntry> entries) {
    File dir = getDir(context);
    File tmp = new File(dir, INDEX_FILE + ".tmp");
    File dst = new File(dir, INDEX_FILE);
    try {
      JSONArray arr = new JSONArray();
      for (VoicemailEntry e : entries) {
        JSONObject o = new JSONObject();
        o.put("id", e.id);
        o.put("filePath", e.filePath);
        o.put("callerName", e.callerName != null ? e.callerName : "");
        o.put("phoneNumber", e.phoneNumber != null ? e.phoneNumber : "");
        o.put("timestampMs", e.timestampMs);
        o.put("durationMs", e.durationMs);
        o.put("read", e.read);
        arr.put(o);
      }
      try (FileOutputStream fos = new FileOutputStream(tmp)) {
        fos.write(arr.toString().getBytes(StandardCharsets.UTF_8));
        fos.flush();
      }
      tmp.renameTo(dst);
    } catch (Exception e) {
      Log.e(TAG, "Failed persisting voicemail index", e);
    }
  }
}
