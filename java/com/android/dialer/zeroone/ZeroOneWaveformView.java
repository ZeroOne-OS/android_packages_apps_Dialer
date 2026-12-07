/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

/**
 * Sculpted 18-bar M3 Expressive audio waveform visualizer matching the
 * ZeroOne Phone 2.0 inline recording player inside Recents cards.
 */
public class ZeroOneWaveformView extends View {

  private static final float[] BAR_WEIGHTS = new float[] {
      0.35f, 0.65f, 0.90f, 0.50f, 0.80f, 1.00f,
      0.60f, 0.45f, 0.85f, 0.72f, 0.40f, 0.95f,
      0.62f, 0.50f, 0.78f, 0.42f, 0.88f, 0.55f
  };

  private final Paint mPlayedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mIdlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF mBarRect = new RectF();
  private float mProgress = 0f;

  public ZeroOneWaveformView(@NonNull Context context) {
    this(context, null);
  }

  public ZeroOneWaveformView(@NonNull Context context, @Nullable AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public ZeroOneWaveformView(
      @NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    applyThemeColors();
  }

  public void applyThemeColors() {
    Context ctx = getContext();
    @ColorInt int primary = ZeroOneStyleEngine.getPrimary(ctx);
    @ColorInt int muted =
        ColorUtils.setAlphaComponent(ZeroOneStyleEngine.getTextSecondary(ctx), 115);
    mPlayedPaint.setColor(primary);
    mIdlePaint.setColor(muted);
    invalidate();
  }

  /** Sets playback progress in [0f, 1f]. */
  public void setProgress(float progress) {
    float clamped = Math.max(0f, Math.min(1f, progress));
    if (Math.abs(clamped - mProgress) > 0.005f || clamped == 0f) {
      mProgress = clamped;
      invalidate();
    }
  }

  @Override
  protected void onDraw(@NonNull Canvas canvas) {
    super.onDraw(canvas);
    int w = getWidth() - getPaddingLeft() - getPaddingRight();
    int h = getHeight() - getPaddingTop() - getPaddingBottom();
    if (w <= 0 || h <= 0) {
      return;
    }

    int count = BAR_WEIGHTS.length;
    float gap = ZeroOneStyleEngine.dp(getContext(), 3f);
    float barW = Math.max(ZeroOneStyleEngine.dp(getContext(), 2.5f), (w - gap * (count - 1)) / count);
    float totalW = barW * count + gap * (count - 1);
    float startX = getPaddingLeft() + Math.max(0f, (w - totalW) * 0.5f);
    float centerY = getPaddingTop() + h * 0.5f;
    float radius = barW * 0.5f;
    int playedBars = mProgress <= 0f ? -1 : (int) Math.floor(mProgress * count);

    for (int i = 0; i < count; i++) {
      float barH = Math.max(barW, h * BAR_WEIGHTS[i]);
      float left = startX + i * (barW + gap);
      float top = centerY - barH * 0.5f;
      mBarRect.set(left, top, left + barW, top + barH);
      canvas.drawRoundRect(mBarRect, radius, radius, i <= playedBars ? mPlayedPaint : mIdlePaint);
    }
  }
}
