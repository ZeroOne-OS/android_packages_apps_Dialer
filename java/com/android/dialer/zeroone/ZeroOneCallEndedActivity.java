/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.android.dialer.R;
import com.android.dialer.callintent.CallInitiationType;
import com.android.dialer.callintent.CallIntentBuilder;
import com.android.dialer.precall.PreCall;
import com.android.dialer.util.DialerUtils;
import com.android.dialer.util.IntentUtil;

/**
 * Shown for a few seconds after a call: how long it was, and what people do next. Closes by itself,
 * unless it is touched.
 */
public class ZeroOneCallEndedActivity extends AppCompatActivity {

  private static final String EXTRA_NUMBER = "number";
  private static final String EXTRA_DURATION_MS = "duration_ms";
  private static final long CLOSE_AFTER_MS = 6_000;
  private static final long CLOSE_AFTER_TOUCH_MS = 30_000;
  private static final int REMIND_AFTER_SECONDS = 60 * 60;

  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable close = this::finish;

  private String number;
  private String displayName;
  private TextView nameView;
  private TextView avatarView;
  private LinearLayout actions;

  public static void start(@NonNull Context context, @NonNull String number, long durationMs) {
    context.startActivity(
        new Intent(context, ZeroOneCallEndedActivity.class)
            .putExtra(EXTRA_NUMBER, number)
            .putExtra(EXTRA_DURATION_MS, durationMs)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION));
  }

  @Override
  protected void onCreate(@Nullable Bundle state) {
    super.onCreate(state);
    ZeroOneStyleEngine.applyActivityChrome(this);
    build(getIntent());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    build(intent);
  }

  @Override
  protected void onResume() {
    super.onResume();
    closeIn(CLOSE_AFTER_MS);
  }

  @Override
  protected void onPause() {
    super.onPause();
    handler.removeCallbacks(close);
  }

  @Override
  protected void onStop() {
    super.onStop();
    // Whatever was opened from here, or the next call, is what the user goes back from
    if (!isChangingConfigurations()) {
      finish();
    }
  }

  @Override
  public void onUserInteraction() {
    super.onUserInteraction();
    closeIn(CLOSE_AFTER_TOUCH_MS);
  }

  private void closeIn(long ms) {
    handler.removeCallbacks(close);
    handler.postDelayed(close, ms);
  }

  private void build(Intent intent) {
    number = intent.getStringExtra(EXTRA_NUMBER);
    if (TextUtils.isEmpty(number)) {
      finish();
      return;
    }
    displayName = number;

    int pad = dp(18);
    LinearLayout root = column();
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    root.setBackground(ZeroOneStyleEngine.createCanvasBackground(this));
    ViewCompat.setOnApplyWindowInsetsListener(
        root,
        (v, insets) -> {
          androidx.core.graphics.Insets bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom);
          return insets;
        });

    root.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));
    avatarView = text(48, ZeroOneStyleEngine.getOnPrimaryContainer(this), true);
    avatarView.setBackground(rounded(ZeroOneStyleEngine.getPrimaryContainer(this), 40));
    root.addView(avatarView, new LinearLayout.LayoutParams(dp(116), dp(116)));
    nameView = text(32, ZeroOneStyleEngine.getTextPrimary(this), true);
    nameView.setMaxLines(2);
    nameView.setEllipsize(TextUtils.TruncateAt.END);
    nameView.setPadding(0, dp(18), 0, dp(6));
    root.addView(nameView);
    TextView length = text(16, ZeroOneStyleEngine.getTextSecondary(this), false);
    length.setText(
        getString(
            R.string.zo_ended_length,
            DateUtils.formatElapsedTime(
                Math.max(0, intent.getLongExtra(EXTRA_DURATION_MS, 0)) / 1000)));
    root.addView(length);
    root.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));

    actions = column();
    root.addView(actions, matchWidth());
    TextView call = text(18, ZeroOneStyleEngine.getOnSuccess(this), true);
    call.setText(R.string.zo_ended_call_again);
    call.setBackground(ZeroOneStyleEngine.createDialpadCallPillBackground(this));
    call.setOnClickListener(
        v -> {
          PreCall.start(
              this, new CallIntentBuilder(number, CallInitiationType.Type.CALL_DETAILS));
          finish();
        });
    LinearLayout.LayoutParams callParams = matchWidth();
    callParams.height = dp(66);
    callParams.topMargin = dp(4);
    root.addView(call, callParams);
    TextView closeView = text(16, ZeroOneStyleEngine.getTextPrimary(this), true);
    closeView.setText(R.string.zo_ended_close);
    closeView.setBackground(ZeroOneStyleEngine.createHeaderPillBackground(this, false));
    closeView.setOnClickListener(v -> finish());
    LinearLayout.LayoutParams closeParams = matchWidth();
    closeParams.height = dp(54);
    closeParams.topMargin = dp(8);
    root.addView(closeView, closeParams);

    setContentView(root);
    showPerson(null);
    Context app = getApplicationContext();
    String looked = number;
    new Thread(
            () -> {
              String name = ZeroOneCallBlocker.lookupDisplayName(app, looked);
              handler.post(
                  () -> {
                    if (!isFinishing() && TextUtils.equals(looked, number)) {
                      showPerson(name);
                    }
                  });
            },
            "zo-ended-name")
        .start();
  }

  private void showPerson(@Nullable String name) {
    if (!TextUtils.isEmpty(name)) {
      displayName = name;
    }
    nameView.setText(displayName);
    avatarView.setText(
        TextUtils.isEmpty(name) ? "#" : ZeroOneVipSpeedDialHelper.extractInitials(name));

    actions.removeAllViews();
    LinearLayout first = row();
    first.addView(
        action(R.drawable.quantum_ic_message_vd_theme_24, R.string.zo_ended_message, () ->
            DialerUtils.startActivityWithErrorToast(this, IntentUtil.getSendSmsIntent(number))));
    first.addView(
        action(R.drawable.ic_call_note_white_24dp, R.string.zo_quick_note, () ->
            ZeroOneCallNotesDialog.show(this, number, displayName)));
    LinearLayout second = row();
    second.addView(
        action(R.drawable.quantum_ic_access_time_vd_theme_24, R.string.zo_ended_remind, () ->
            DialerUtils.startActivityWithErrorToast(
                this,
                new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, REMIND_AFTER_SECONDS)
                    .putExtra(
                        AlarmClock.EXTRA_MESSAGE,
                        getString(R.string.zo_ended_remind_label, displayName))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true))));
    if (TextUtils.isEmpty(name)) {
      second.addView(
          action(R.drawable.quantum_ic_person_add_vd_theme_24, R.string.zo_quick_save_contact, () ->
              DialerUtils.startActivityWithErrorToast(
                  this,
                  new Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT)
                      .setData(android.net.Uri.fromParts("tel", number, null)))));
    } else {
      second.addView(
          action(R.drawable.quantum_ic_info_outline_vd_theme_24, R.string.zo_quick_details, () ->
              DialerUtils.startActivityWithErrorToast(
                  this,
                  new Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT)
                      .setData(android.net.Uri.fromParts("tel", number, null)))));
    }
    actions.addView(first, matchWidth());
    actions.addView(second, matchWidth());
  }

  private View action(int icon, int label, Runnable run) {
    LinearLayout button = row();
    button.setGravity(Gravity.CENTER);
    button.setPadding(dp(8), dp(8), dp(8), dp(8));
    button.setMinimumHeight(dp(56));
    button.setBackground(ZeroOneStyleEngine.createDialpadActionTileBackground(this));
    ImageView image = new ImageView(this);
    image.setImageResource(icon);
    image.setImageTintList(
        android.content.res.ColorStateList.valueOf(ZeroOneStyleEngine.getTextPrimary(this)));
    button.addView(image, new LinearLayout.LayoutParams(dp(22), dp(22)));
    TextView text = text(15, ZeroOneStyleEngine.getTextPrimary(this), true);
    text.setText(label);
    text.setMaxLines(2);
    text.setPadding(dp(8), 0, 0, 0);
    button.addView(text);
    button.setOnClickListener(
        v -> {
          ZeroOneStyleEngine.animateSpringBounce(v);
          run.run();
        });
    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
    params.setMargins(dp(4), dp(4), dp(4), dp(4));
    button.setLayoutParams(params);
    return button;
  }

  private TextView text(int sp, int color, boolean bold) {
    TextView view = new TextView(this);
    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    view.setTextColor(color);
    view.setGravity(Gravity.CENTER);
    view.setTypeface(Typeface.create(Typeface.DEFAULT, bold ? 700 : 400, false));
    return view;
  }

  private LinearLayout column() {
    LinearLayout view = new LinearLayout(this);
    view.setOrientation(LinearLayout.VERTICAL);
    return view;
  }

  private LinearLayout row() {
    LinearLayout view = new LinearLayout(this);
    view.setOrientation(LinearLayout.HORIZONTAL);
    return view;
  }

  private static LinearLayout.LayoutParams matchWidth() {
    return new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
  }

  private GradientDrawable rounded(int color, int radiusDp) {
    GradientDrawable shape = new GradientDrawable();
    shape.setColor(color);
    shape.setCornerRadius(dp(radiusDp));
    return shape;
  }

  private int dp(int value) {
    return ZeroOneStyleEngine.dpInt(this, value);
  }
}
