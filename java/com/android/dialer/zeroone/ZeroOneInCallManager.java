/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.tts.TextToSpeech;
import android.telecom.CallAudioState;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.incallui.InCallPresenter;
import com.android.incallui.InCallPresenter.InCallState;
import com.android.incallui.audiomode.AudioModeProvider;
import com.android.incallui.call.CallList;
import com.android.incallui.call.DialerCall;
import com.android.incallui.call.TelecomAdapter;

import java.util.Locale;

/**
 * Coordinates ZeroOne OS in-call smart features:
 * - Flashlight blink on incoming ring (always / silent-only / screen-off)
 * - Caller name announcer via TextToSpeech (headset-only / always)
 * - Smart Auto-Speaker using proximity sensor (skips Bluetooth / wired headsets)
 */
public class ZeroOneInCallManager
    implements InCallPresenter.InCallStateListener,
        InCallPresenter.IncomingCallListener,
        SensorEventListener {

  private static final String TAG = "ZeroOneInCallMgr";
  private static final long FLASH_ON_MS = 320L;
  private static final long FLASH_OFF_MS = 480L;
  private static final long AUTO_SPEAKER_DEBOUNCE_MS = 420L;

  private final Context mContext;
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private final CameraManager mCameraManager;
  private final SensorManager mSensorManager;
  private final Sensor mProximitySensor;
  private final AudioManager mAudioManager;
  private final PowerManager mPowerManager;

  @Nullable private String mRearCameraId;
  private boolean mFlashBlinking;
  private boolean mTorchOn;

  private boolean mProximityRegistered;
  private boolean mLastNear = true;
  private Boolean mPendingFarState;

  @Nullable private TextToSpeech mTts;
  private boolean mTtsReady;
  @Nullable private String mPendingAnnouncement;

  private final Runnable mFlashRunnable = new Runnable() {
    @Override
    public void run() {
      if (!mFlashBlinking) {
        setTorchSafe(false);
        return;
      }
      mTorchOn = !mTorchOn;
      setTorchSafe(mTorchOn);
      mHandler.postDelayed(this, mTorchOn ? FLASH_ON_MS : FLASH_OFF_MS);
    }
  };

  private final Runnable mAutoSpeakerRunnable = new Runnable() {
    @Override
    public void run() {
      if (!mProximityRegistered || mPendingFarState == null) {
        return;
      }
      applyAutoSpeakerRoute(mPendingFarState);
      mPendingFarState = null;
    }
  };

  public ZeroOneInCallManager(@NonNull Context context) {
    mContext = context.getApplicationContext();
    mCameraManager = mContext.getSystemService(CameraManager.class);
    mSensorManager = mContext.getSystemService(SensorManager.class);
    mProximitySensor = mSensorManager != null
        ? mSensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        : null;
    mAudioManager = mContext.getSystemService(AudioManager.class);
    mPowerManager = mContext.getSystemService(PowerManager.class);
    mRearCameraId = findRearFlashCameraId();
  }

  /**
   * Evaluates local anti-spam rules for a newly arrived call.
   * Returns true if the call was blocked and rejected.
   */
  public boolean maybeBlockIncomingCall(@Nullable DialerCall call) {
    if (call == null) {
      return false;
    }
    if (ZeroOneCallBlocker.shouldBlockIncomingCall(
        mContext, call.getNumber(), call.getNumberPresentation())) {
      call.reject(false, null);
      return true;
    }
    return false;
  }

  @Override
  public void onIncomingCall(InCallState oldState, InCallState newState, DialerCall call) {
    if (newState.isIncoming()) {
      maybeStartFlashBlink();
      maybeAnnounceCaller(call);
      ZeroOneLocalVoicemailManager.getInstance(mContext).onIncomingCall(call);
    }
  }

  @Override
  public void onStateChange(InCallState oldState, InCallState newState, CallList callList) {
    ZeroOneLocalVoicemailManager vm = ZeroOneLocalVoicemailManager.getInstance(mContext);
    vm.onStateChange(newState, callList);

    if (!newState.isIncoming()) {
      stopFlashBlink();
      stopAnnouncement();
    }

    DialerCall activeCall = callList != null ? callList.getActiveCall() : null;
    boolean shouldMonitorProximity =
        newState == InCallState.INCALL
            && activeCall != null
            && !activeCall.isVideoCall()
            && !vm.isVoicemailSessionActive()
            && ZeroOneDialerPrefs.isAutoSpeakerProximityEnabled(mContext);

    if (shouldMonitorProximity) {
      startProximityMonitor();
    } else {
      stopProximityMonitor();
    }

    if (newState == InCallState.NO_CALLS) {
      stopFlashBlink();
      stopAnnouncement();
      stopProximityMonitor();
    }
  }

  public void tearDown() {
    stopFlashBlink();
    stopProximityMonitor();
    stopAnnouncement();
    if (mTts != null) {
      try {
        mTts.shutdown();
      } catch (Exception ignored) {
      }
      mTts = null;
      mTtsReady = false;
    }
  }

  // ---- Flashlight on Ring ----

  private void maybeStartFlashBlink() {
    String mode = ZeroOneDialerPrefs.getFlashOnRingMode(mContext);
    if (ZeroOneDialerPrefs.FLASH_OFF.equals(mode)) {
      return;
    }
    if (ZeroOneDialerPrefs.FLASH_SILENT_ONLY.equals(mode)
        && mAudioManager != null
        && mAudioManager.getRingerMode() == AudioManager.RINGER_MODE_NORMAL) {
      return;
    }
    if (ZeroOneDialerPrefs.FLASH_SCREEN_OFF.equals(mode)
        && mPowerManager != null
        && mPowerManager.isInteractive()) {
      return;
    }
    if (mRearCameraId == null) {
      mRearCameraId = findRearFlashCameraId();
    }
    if (mRearCameraId == null || mFlashBlinking) {
      return;
    }
    mFlashBlinking = true;
    mTorchOn = false;
    mHandler.removeCallbacks(mFlashRunnable);
    mHandler.post(mFlashRunnable);
  }

  private void stopFlashBlink() {
    if (!mFlashBlinking && !mTorchOn) {
      return;
    }
    mFlashBlinking = false;
    mHandler.removeCallbacks(mFlashRunnable);
    if (mTorchOn) {
      mTorchOn = false;
      setTorchSafe(false);
    }
  }

  private void setTorchSafe(boolean enabled) {
    if (mCameraManager == null || mRearCameraId == null) {
      return;
    }
    try {
      mCameraManager.setTorchMode(mRearCameraId, enabled);
    } catch (Exception e) {
      Log.w(TAG, "Torch toggle skipped: " + e.getMessage());
      mFlashBlinking = false;
    }
  }

  @Nullable
  private String findRearFlashCameraId() {
    if (mCameraManager == null) {
      return null;
    }
    try {
      for (String id : mCameraManager.getCameraIdList()) {
        CameraCharacteristics chars = mCameraManager.getCameraCharacteristics(id);
        Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
        if (Boolean.TRUE.equals(hasFlash)
            && facing != null
            && facing == CameraCharacteristics.LENS_FACING_BACK) {
          return id;
        }
      }
    } catch (Exception e) {
      Log.w(TAG, "Unable to query rear flash camera", e);
    }
    return null;
  }

  // ---- Caller Name Announcer (TTS) ----

  private void maybeAnnounceCaller(@Nullable DialerCall call) {
    if (call == null) {
      return;
    }
    String mode = ZeroOneDialerPrefs.getCallerAnnounceMode(mContext);
    if (ZeroOneDialerPrefs.ANNOUNCE_OFF.equals(mode)) {
      return;
    }
    if (ZeroOneDialerPrefs.ANNOUNCE_HEADSET_ONLY.equals(mode) && !isHeadsetConnected()) {
      return;
    }
    String display = ZeroOneCallBlocker.lookupDisplayName(mContext, call.getNumber());
    if (TextUtils.isEmpty(display)) {
      display = call.getCnapName();
    }
    if (TextUtils.isEmpty(display)) {
      String num = call.getNumber();
      if (!TextUtils.isEmpty(num)) {
        StringBuilder spaced = new StringBuilder();
        for (int i = 0; i < num.length(); i++) {
          spaced.append(num.charAt(i)).append(' ');
        }
        display = spaced.toString().trim();
      }
    }
    if (TextUtils.isEmpty(display)) {
      return;
    }
    final String phrase = display;
    if (mTts == null) {
      mPendingAnnouncement = phrase;
      mTts = new TextToSpeech(mContext, status -> {
        if (status == TextToSpeech.SUCCESS && mTts != null) {
          mTts.setLanguage(Locale.getDefault());
          mTtsReady = true;
          if (!TextUtils.isEmpty(mPendingAnnouncement)) {
            speakSafe(mPendingAnnouncement);
            mPendingAnnouncement = null;
          }
        }
      });
    } else if (mTtsReady) {
      speakSafe(phrase);
    } else {
      mPendingAnnouncement = phrase;
    }
  }

  private void speakSafe(@NonNull String text) {
    if (mTts == null) {
      return;
    }
    try {
      mTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zo_caller_announce");
    } catch (Exception e) {
      Log.w(TAG, "TTS speak failed", e);
    }
  }

  private void stopAnnouncement() {
    mPendingAnnouncement = null;
    if (mTts != null && mTtsReady) {
      try {
        mTts.stop();
      } catch (Exception ignored) {
      }
    }
  }

  private boolean isHeadsetConnected() {
    if (mAudioManager == null) {
      return false;
    }
    AudioDeviceInfo[] outputs = mAudioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
    for (AudioDeviceInfo dev : outputs) {
      int type = dev.getType();
      if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET
          || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
          || type == AudioDeviceInfo.TYPE_USB_HEADSET
          || type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
          || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
          || type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
        return true;
      }
    }
    return false;
  }

  // ---- Smart Auto-Speaker on Proximity ----

  private void startProximityMonitor() {
    if (mProximityRegistered || mSensorManager == null || mProximitySensor == null) {
      return;
    }
    mLastNear = true;
    mPendingFarState = null;
    mSensorManager.registerListener(this, mProximitySensor, SensorManager.SENSOR_DELAY_NORMAL);
    mProximityRegistered = true;
  }

  private void stopProximityMonitor() {
    mHandler.removeCallbacks(mAutoSpeakerRunnable);
    mPendingFarState = null;
    if (mProximityRegistered && mSensorManager != null) {
      mSensorManager.unregisterListener(this);
      mProximityRegistered = false;
    }
  }

  @Override
  public void onSensorChanged(SensorEvent event) {
    if (event == null || event.sensor == null
        || event.sensor.getType() != Sensor.TYPE_PROXIMITY
        || event.values.length == 0) {
      return;
    }
    float maxRange = event.sensor.getMaximumRange();
    boolean isNear = event.values[0] < Math.min(maxRange, 5.0f);
    if (isNear == mLastNear) {
      return;
    }
    mLastNear = isNear;
    mPendingFarState = !isNear;
    mHandler.removeCallbacks(mAutoSpeakerRunnable);
    mHandler.postDelayed(mAutoSpeakerRunnable, AUTO_SPEAKER_DEBOUNCE_MS);
  }

  @Override
  public void onAccuracyChanged(Sensor sensor, int accuracy) {}

  private void applyAutoSpeakerRoute(boolean isFar) {
    CallAudioState audioState = AudioModeProvider.getInstance().getAudioState();
    if (audioState == null) {
      return;
    }
    int currentRoute = audioState.getRoute();
    // Never override an active Bluetooth or wired headset route.
    if (currentRoute == CallAudioState.ROUTE_BLUETOOTH
        || currentRoute == CallAudioState.ROUTE_WIRED_HEADSET) {
      return;
    }
    int targetRoute = isFar ? CallAudioState.ROUTE_SPEAKER : CallAudioState.ROUTE_EARPIECE;
    if (currentRoute != targetRoute) {
      TelecomAdapter.getInstance().setAudioRoute(targetRoute);
    }
  }
}
