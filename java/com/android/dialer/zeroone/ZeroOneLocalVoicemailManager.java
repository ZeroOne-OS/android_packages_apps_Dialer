/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telecom.CallAudioState;
import android.telecom.VideoProfile;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;
import com.android.incallui.InCallPresenter.InCallState;
import com.android.incallui.call.CallList;
import com.android.incallui.call.DialerCall;
import com.android.incallui.call.TelecomAdapter;

import java.io.File;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coordinates ZeroOne Local Voicemail (On-Device Answering Machine):
 * - Auto-answers incoming voice calls after a configurable delay (or immediately when user taps
 *   "Voicemail" on AnswerFragment)
 * - Mutes local mic & earpiece, streams greeting WAV + beep into OUT_TELEPHONY_TX, records
 *   caller voice from VOICE_DOWNLINK into private app storage, disconnects after max duration
 * - Lets user tap "Pick Up" at any moment to take over the live call seamlessly
 * - Posts a clickable notification that opens the Local Voicemail inbox in Call Vault
 */
public final class ZeroOneLocalVoicemailManager {

  private static final String TAG = "ZeroOneLocalVmMgr";
  private static final String CHANNEL_ID = "zeroone_local_voicemail";
  private static final int NOTIF_ID = 9042;

  public enum State {
    IDLE,
    PENDING_ANSWER,
    PLAYING_GREETING,
    RECORDING
  }

  public interface Listener {
    void onVoicemailStateChanged(@NonNull State state, long elapsedSec, @Nullable String callerLabel);
  }

  private static volatile ZeroOneLocalVoicemailManager sInstance;

  public static ZeroOneLocalVoicemailManager getInstance(@NonNull Context context) {
    if (sInstance == null) {
      synchronized (ZeroOneLocalVoicemailManager.class) {
        if (sInstance == null) {
          sInstance = new ZeroOneLocalVoicemailManager(context.getApplicationContext());
        }
      }
    }
    return sInstance;
  }

  private final Context mContext;
  private final Handler mMain = new Handler(Looper.getMainLooper());
  private final ExecutorService mExec = Executors.newSingleThreadExecutor();
  private final Set<Listener> mListeners = new CopyOnWriteArraySet<>();

  private State mState = State.IDLE;
  @Nullable private String mPendingAutoAnswerCallId;
  @Nullable private String mActiveCallId;
  @Nullable private String mActiveCallerName;
  @Nullable private String mActivePhoneNumber;
  @Nullable private File mActiveOutputFile;
  @Nullable private ZeroOneLocalVoicemailAudio mAudio;
  private long mRecordStartMs;
  private int mSavedVoiceCallVolume = -1;
  private boolean mAudioMutedByVoicemail = false;

  private final Runnable mAutoAnswerTimer = this::onAutoAnswerTimerFired;
  private final Runnable mMaxDurationTimer = this::onMaxDurationReached;
  private final Runnable mTickRunnable = new Runnable() {
    @Override
    public void run() {
      if (mState == State.RECORDING) {
        long sec = Math.max(0L, (System.currentTimeMillis() - mRecordStartMs) / 1000L);
        notifyListeners(sec);
        mMain.postDelayed(this, 1000L);
      }
    }
  };

  private ZeroOneLocalVoicemailManager(@NonNull Context context) {
    mContext = context;
  }

  public void addListener(@NonNull Listener listener) {
    mListeners.add(listener);
    long sec = (mState == State.RECORDING)
        ? Math.max(0L, (System.currentTimeMillis() - mRecordStartMs) / 1000L) : 0L;
    listener.onVoicemailStateChanged(mState, sec, currentCallerLabel());
  }

  public void removeListener(@NonNull Listener listener) {
    mListeners.remove(listener);
  }

  @NonNull
  public State getState() {
    return mState;
  }

  public boolean isVoicemailSessionActive() {
    return mState != State.IDLE;
  }

  public void onIncomingCall(@Nullable DialerCall call) {
    cancelAutoAnswerTimer();
    if (call == null || call.isVideoCall() || isVoicemailSessionActive()) {
      return;
    }
    // Don't auto-answer if another call is already active
    CallList list = CallList.getInstance();
    if (list != null && list.getActiveCall() != null) {
      return;
    }
    if (!ZeroOneDialerPrefs.isLocalVoicemailEnabled(mContext)) {
      return;
    }
    int delaySec = ZeroOneDialerPrefs.getLocalVoicemailDelaySeconds(mContext);
    if (delaySec <= 0) {
      return; // Manual-only mode
    }
    mPendingAutoAnswerCallId = call.getId();
    // Ensure a TTS greeting WAV exists in background while ringing
    ensureTtsGreetingReadyAsync(mContext, null);
    mMain.postDelayed(mAutoAnswerTimer, delaySec * 1000L);
  }

  /**
   * Immediately sends the current incoming call to Local Voicemail (manual button tap).
   */
  public boolean sendCurrentIncomingToVoicemail() {
    CallList list = CallList.getInstance();
    DialerCall incoming = list != null ? list.getIncomingCall() : null;
    if (incoming == null || incoming.isVideoCall()) {
      return false;
    }
    return triggerVoicemailForCall(incoming);
  }

  private void onAutoAnswerTimerFired() {
    String targetId = mPendingAutoAnswerCallId;
    mPendingAutoAnswerCallId = null;
    if (TextUtils.isEmpty(targetId) || isVoicemailSessionActive()) {
      return;
    }
    CallList list = CallList.getInstance();
    DialerCall incoming = list != null ? list.getIncomingCall() : null;
    if (incoming == null || !targetId.equals(incoming.getId())) {
      return;
    }
    triggerVoicemailForCall(incoming);
  }

  private boolean triggerVoicemailForCall(@NonNull DialerCall call) {
    cancelAutoAnswerTimer();
    if (isVoicemailSessionActive()) {
      return false;
    }
    mActiveCallId = call.getId();
    mActivePhoneNumber = call.getNumber();
    String callerName = ZeroOneCallBlocker.lookupDisplayName(mContext, mActivePhoneNumber);
    if (TextUtils.isEmpty(callerName)) {
      callerName = call.getCnapName();
    }
    mActiveCallerName = !TextUtils.isEmpty(callerName) ? callerName : mActivePhoneNumber;
    mState = State.PENDING_ANSWER;
    notifyListeners(0L);

    // Silence local mic & earpiece before answering so caller doesn't hear background noise
    silenceLocalAudioForVoicemail();
    try {
      call.answer(VideoProfile.STATE_AUDIO_ONLY);
      return true;
    } catch (Exception e) {
      Log.e(TAG, "Failed answering call for Local Voicemail", e);
      abortAndCleanup(false);
      return false;
    }
  }

  public void onStateChange(InCallState newState, @Nullable CallList callList) {
    if (!newState.isIncoming()) {
      cancelAutoAnswerTimer();
    }

    if (mState == State.PENDING_ANSWER && newState == InCallState.INCALL) {
      DialerCall active = callList != null ? callList.getActiveCall() : null;
      if (active != null && active.getId().equals(mActiveCallId)) {
        beginGreetingAndRecordPipeline();
      } else {
        abortAndCleanup(false);
      }
      return;
    }

    if (isVoicemailSessionActive() && newState == InCallState.NO_CALLS) {
      // Caller hung up — save recording if we captured >= 2 seconds
      finishVoicemailSession(true);
    }
  }

  /**
   * User tapped "Pick Up" while Local Voicemail was playing greeting or recording:
   * stop voicemail immediately, restore mic & audio, and continue the call live.
   */
  public void pickUpActiveVoicemail() {
    if (!isVoicemailSessionActive()) return;
    Log.i(TAG, "User picked up live call from Local Voicemail");
    abortAndCleanup(false);
  }

  private void beginGreetingAndRecordPipeline() {
    mState = State.PLAYING_GREETING;
    notifyListeners(0L);

    final ZeroOneLocalVoicemailAudio audio = new ZeroOneLocalVoicemailAudio(mContext);
    mAudio = audio;
    final String callId = mActiveCallId;
    final int maxDurSec = ZeroOneDialerPrefs.getLocalVoicemailMaxDurationSeconds(mContext);

    mExec.execute(() -> {
      try {
        // Give QCOM audio HAL a brief moment to settle into MODE_IN_CALL
        Thread.sleep(650L);
      } catch (InterruptedException ignored) {}
      if (audio.isCancelled() || !TextUtils.equals(callId, mActiveCallId)) {
        return;
      }

      // Re-assert mute once call is connected
      mMain.post(() -> {
        if (isVoicemailSessionActive()) {
          TelecomAdapter.getInstance().mute(true);
        }
      });

      File greetingWav = ZeroOneLocalVoicemailStore.getActiveGreetingFile(mContext);
      audio.playGreetingAndBeepBlocking(greetingWav);

      if (audio.isCancelled() || !TextUtils.equals(callId, mActiveCallId)) {
        return;
      }

      String id = String.valueOf(System.currentTimeMillis());
      File outFile = ZeroOneLocalVoicemailStore.createNewVoicemailFile(mContext, id);
      mActiveOutputFile = outFile;
      boolean started = audio.startRecordingCaller(outFile);
      if (!started) {
        Log.e(TAG, "Unable to start caller voicemail recorder");
        mMain.post(() -> finishVoicemailSession(false));
        return;
      }

      mRecordStartMs = System.currentTimeMillis();
      mMain.post(() -> {
        if (!TextUtils.equals(callId, mActiveCallId)) return;
        mState = State.RECORDING;
        notifyListeners(0L);
        mMain.postDelayed(mTickRunnable, 1000L);
        mMain.postDelayed(mMaxDurationTimer, maxDurSec * 1000L);
      });
    });
  }

  private void onMaxDurationReached() {
    if (mState != State.RECORDING) return;
    Log.i(TAG, "Local voicemail max duration reached, hanging up");
    String targetCallId = mActiveCallId;
    CallList list = CallList.getInstance();
    DialerCall active = list != null ? list.getActiveCall() : null;
    finishVoicemailSession(true);
    if (active != null && TextUtils.equals(active.getId(), targetCallId)) {
      try {
        active.disconnect();
      } catch (Exception ignored) {}
    }
  }

  private void finishVoicemailSession(boolean saveIfValid) {
    mMain.removeCallbacks(mMaxDurationTimer);
    mMain.removeCallbacks(mTickRunnable);

    long durationMs = (mState == State.RECORDING && mRecordStartMs > 0)
        ? Math.max(0L, System.currentTimeMillis() - mRecordStartMs) : 0L;
    File file = mActiveOutputFile;
    String callerName = mActiveCallerName;
    String phoneNumber = mActivePhoneNumber;

    if (mAudio != null) {
      mAudio.cancel();
      mAudio = null;
    }

    restoreLocalAudio();

    mState = State.IDLE;
    mActiveCallId = null;
    mActiveOutputFile = null;
    mRecordStartMs = 0L;
    notifyListeners(0L);

    if (saveIfValid && file != null && file.exists() && file.length() > 1024 && durationMs >= 1500L) {
      ZeroOneLocalVoicemailStore.VoicemailEntry entry =
          new ZeroOneLocalVoicemailStore.VoicemailEntry();
      entry.id = String.valueOf(System.currentTimeMillis());
      entry.filePath = file.getAbsolutePath();
      entry.callerName = callerName != null ? callerName : "";
      entry.phoneNumber = phoneNumber != null ? phoneNumber : "";
      entry.timestampMs = System.currentTimeMillis();
      entry.durationMs = durationMs;
      entry.read = false;
      ZeroOneLocalVoicemailStore.save(mContext, entry);
      postNewVoicemailNotification(entry);
    } else if (file != null && file.exists()) {
      file.delete();
    }
  }

  private void abortAndCleanup(boolean saveIfValid) {
    finishVoicemailSession(saveIfValid);
  }

  private void cancelAutoAnswerTimer() {
    mMain.removeCallbacks(mAutoAnswerTimer);
    mPendingAutoAnswerCallId = null;
  }

  private void silenceLocalAudioForVoicemail() {
    TelecomAdapter.getInstance().mute(true);
    TelecomAdapter.getInstance().setAudioRoute(CallAudioState.ROUTE_EARPIECE);
    AudioManager am = mContext.getSystemService(AudioManager.class);
    if (am != null && !mAudioMutedByVoicemail) {
      try {
        mSavedVoiceCallVolume = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL);
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, 0, 0);
        mAudioMutedByVoicemail = true;
      } catch (Exception ignored) {}
    }
  }

  private void restoreLocalAudio() {
    TelecomAdapter.getInstance().mute(false);
    AudioManager am = mContext.getSystemService(AudioManager.class);
    if (am != null && mAudioMutedByVoicemail && mSavedVoiceCallVolume >= 0) {
      try {
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, mSavedVoiceCallVolume, 0);
      } catch (Exception ignored) {}
    }
    mAudioMutedByVoicemail = false;
    mSavedVoiceCallVolume = -1;
  }

  @Nullable
  private String currentCallerLabel() {
    if (!TextUtils.isEmpty(mActiveCallerName)) return mActiveCallerName;
    return mActivePhoneNumber;
  }

  private void notifyListeners(long elapsedSec) {
    String label = currentCallerLabel();
    for (Listener l : mListeners) {
      mMain.post(() -> l.onVoicemailStateChanged(mState, elapsedSec, label));
    }
  }

  private void postNewVoicemailNotification(
      @NonNull ZeroOneLocalVoicemailStore.VoicemailEntry entry) {
    NotificationManager nm = mContext.getSystemService(NotificationManager.class);
    if (nm == null) return;
    NotificationChannel ch = new NotificationChannel(
        CHANNEL_ID,
        mContext.getString(R.string.zo_vm_channel_name),
        NotificationManager.IMPORTANCE_HIGH);
    nm.createNotificationChannel(ch);

    Intent openIntent = new Intent(mContext, ZeroOneRecordingsActivity.class);
    openIntent.putExtra(ZeroOneRecordingsActivity.EXTRA_INITIAL_TAB,
        ZeroOneRecordingsActivity.TAB_VOICEMAILS);
    openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    PendingIntent pi = PendingIntent.getActivity(
        mContext, NOTIF_ID, openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    String who = !TextUtils.isEmpty(entry.callerName) ? entry.callerName : entry.phoneNumber;
    if (TextUtils.isEmpty(who)) who = mContext.getString(R.string.zo_vm_unknown_caller);
    long sec = Math.max(1L, entry.durationMs / 1000L);

    Notification notif = new Notification.Builder(mContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.quantum_ic_voicemail_vd_theme_24)
        .setContentTitle(mContext.getString(R.string.zo_vm_notif_title, who))
        .setContentText(mContext.getString(R.string.zo_vm_notif_body, sec))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build();
    try {
      nm.notify(NOTIF_ID, notif);
    } catch (SecurityException ignored) {}
  }

  /**
   * Synthesizes the configured TTS greeting text into greeting_tts.wav offline so it's ready
   * for zero-latency telephony uplink playback.
   */
  public static void ensureTtsGreetingReadyAsync(
      @NonNull Context context, @Nullable Runnable onDone) {
    final Context appCtx = context.getApplicationContext();
    final String text = ZeroOneDialerPrefs.getLocalVoicemailGreetingText(appCtx);
    final File outFile = ZeroOneLocalVoicemailStore.getTtsGreetingFile(appCtx);
    final TextToSpeech[] holder = new TextToSpeech[1];
    holder[0] = new TextToSpeech(appCtx, status -> {
      TextToSpeech tts = holder[0];
      if (status != TextToSpeech.SUCCESS || tts == null) {
        if (tts != null) tts.shutdown();
        if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        return;
      }
      tts.setLanguage(Locale.getDefault());
      tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        @Override public void onStart(String utteranceId) {}
        @Override public void onDone(String utteranceId) {
          tts.shutdown();
          if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        }
        @Override public void onError(String utteranceId) {
          tts.shutdown();
          if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        }
      });
      tts.synthesizeToFile(text, null, outFile, "zo_vm_greeting");
    });
  }
}
