/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

import com.android.dialer.R;

/**
 * Answers a call when its knob is dragged to the right, and declines it to the left.
 *
 * <p>Not for screen readers or small windows: those get two buttons, see TwoButtonMethod.
 */
public class ZeroOneAnswerSlider extends View {

  /** Called once, when the knob is let go at one of the ends. */
  public interface Listener {
    void onAnswer();

    void onDecline();
  }

  private static final int TRACK = 0x2EFFFFFF;
  private static final int KNOB = 0xFFF4F6FC;
  private static final int ANSWER = 0xFF4BE395;
  private static final int DECLINE = 0xFFE5343F;
  private static final int DECLINE_TEXT = 0xFFFF8A91;
  private static final int ON_LIGHT = 0xFF10131A;

  /** Part of the way to an end after which letting go counts. */
  private static final float THRESHOLD = 0.62f;

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final RectF track = new RectF();
  private final ArgbEvaluator colors = new ArgbEvaluator();
  private final Drawable callIcon;
  private final Drawable endIcon;
  private final float knobRadius;
  private final float inset;

  @Nullable private Listener listener;
  @Nullable private ValueAnimator animator;
  private float offset;
  private float downX;
  private boolean dragging;
  private boolean pastThreshold;
  private boolean done;

  public ZeroOneAnswerSlider(Context context) {
    this(context, null);
  }

  public ZeroOneAnswerSlider(Context context, @Nullable AttributeSet attrs) {
    super(context, attrs);
    knobRadius = ZeroOneStyleEngine.dp(context, 33f);
    inset = ZeroOneStyleEngine.dp(context, 7f);
    callIcon = AppCompatResources.getDrawable(context, R.drawable.quantum_ic_call_vd_theme_24)
        .mutate();
    endIcon = AppCompatResources.getDrawable(context, R.drawable.quantum_ic_call_end_vd_theme_24)
        .mutate();
    textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
    textPaint.setTextSize(16f * getResources().getDisplayMetrics().scaledDensity);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  public void setListener(@Nullable Listener listener) {
    this.listener = listener;
  }

  @Override
  protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(
        widthMeasureSpec,
        MeasureSpec.makeMeasureSpec(
            Math.round((knobRadius + inset) * 2f), MeasureSpec.EXACTLY));
  }

  private float reach() {
    return Math.max(1f, getWidth() / 2f - knobRadius - inset);
  }

  @SuppressLint("ClickableViewAccessibility") // Not shown to accessibility services
  @Override
  public boolean onTouchEvent(MotionEvent event) {
    if (done) {
      return true;
    }
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        // Only from the knob, so that a touch in a pocket or while lifting the phone does nothing
        if (Math.abs(event.getX() - getWidth() / 2f - offset) > knobRadius * 1.5f) {
          return false;
        }
        if (animator != null) {
          animator.cancel();
        }
        dragging = true;
        downX = event.getX() - offset;
        getParent().requestDisallowInterceptTouchEvent(true);
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        return true;
      case MotionEvent.ACTION_MOVE:
        if (dragging) {
          setOffset(event.getX() - downX);
          boolean past = Math.abs(offset) >= reach() * THRESHOLD;
          if (past != pastThreshold) {
            pastThreshold = past;
            performHapticFeedback(
                past
                    ? HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                    : HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE);
          }
        }
        return true;
      case MotionEvent.ACTION_UP:
        if (dragging) {
          dragging = false;
          if (Math.abs(offset) >= reach() * THRESHOLD) {
            finish(offset > 0);
          } else {
            settle();
          }
        }
        return true;
      case MotionEvent.ACTION_CANCEL:
        dragging = false;
        settle();
        return true;
      default:
        return true;
    }
  }

  private void setOffset(float value) {
    offset = Math.max(-reach(), Math.min(reach(), value));
    invalidate();
  }

  private void settle() {
    pastThreshold = false;
    animateTo(0f, new OvershootInterpolator(1.1f), 260);
  }

  private void finish(boolean answer) {
    done = true;
    animateTo(answer ? reach() : -reach(), null, 90);
    performHapticFeedback(
        answer ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.REJECT);
    if (listener != null) {
      if (answer) {
        listener.onAnswer();
      } else {
        listener.onDecline();
      }
    }
  }

  private void animateTo(float target, @Nullable android.view.animation.Interpolator how, int ms) {
    if (animator != null) {
      animator.cancel();
    }
    animator = ValueAnimator.ofFloat(offset, target);
    animator.setDuration(ms);
    if (how != null) {
      animator.setInterpolator(how);
    }
    animator.addUpdateListener(a -> setOffset((float) a.getAnimatedValue()));
    animator.start();
  }

  @Override
  protected void onDetachedFromWindow() {
    super.onDetachedFromWindow();
    if (animator != null) {
      animator.cancel();
    }
  }

  @Override
  protected void onDraw(Canvas canvas) {
    float cy = getHeight() / 2f;
    float cx = getWidth() / 2f + offset;
    float progress = offset / reach();

    track.set(0f, 0f, getWidth(), getHeight());
    paint.setColor(TRACK);
    canvas.drawRoundRect(track, cy, cy, paint);

    // The words make room for the knob, and the one it leaves behind fades
    float side = getWidth() / 2f - knobRadius;
    drawLabel(
        canvas, R.string.call_incoming_decline, side / 2f, side, DECLINE_TEXT, 1f - progress);
    drawLabel(
        canvas,
        R.string.call_incoming_answer,
        getWidth() - side / 2f,
        side,
        ANSWER,
        1f + progress);

    float amount = Math.min(1f, Math.abs(progress) / THRESHOLD);
    paint.setColor((int) colors.evaluate(amount, KNOB, progress > 0 ? ANSWER : DECLINE));
    canvas.drawCircle(cx, cy, knobRadius, paint);

    Drawable icon = progress < -0.15f ? endIcon : callIcon;
    icon.setTint(progress < -0.15f ? 0xFFFFFFFF : ON_LIGHT);
    int half = Math.round(knobRadius * 0.42f);
    icon.setBounds(
        Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
    icon.draw(canvas);
  }

  private void drawLabel(
      Canvas canvas, int textRes, float cx, float width, int color, float alpha) {
    CharSequence text =
        TextUtils.ellipsize(
            getResources().getText(textRes),
            textPaint,
            width - knobRadius * 0.6f,
            TextUtils.TruncateAt.END);
    textPaint.setColor(color);
    textPaint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, alpha))));
    float baseline = (getHeight() - textPaint.ascent() - textPaint.descent()) / 2f;
    float half = textPaint.measureText(text, 0, text.length()) / 2f;
    canvas.drawText(text, 0, text.length(), cx - half, baseline, textPaint);
  }
}
