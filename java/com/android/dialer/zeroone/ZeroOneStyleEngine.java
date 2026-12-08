/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;

/**
 * ZeroOne Phone 2.0 dual-variant visual style engine.
 *
 * <p>Supports two cohesive Monet-aware visual languages across Light, Dark, and AMOLED surfaces:
 * <ul>
 *   <li><b>Material 3 Expressive</b> ({@link ZeroOneDialerPrefs#UI_STYLE_EXPRESSIVE}): solid tonal
 *       containers, organic connected radii, bold primary pills, and expressive shape morphing.
 *   <li><b>Soft Depth UI</b> ({@link ZeroOneDialerPrefs#UI_STYLE_SOFT_DEPTH}): calm semi-solid
 *       ceramic surfaces with subtle vertical light falloff, hairline top edge highlight, and
 *       gentle elevation without loud glass translucency or neon glare.
 * </ul>
 */
public final class ZeroOneStyleEngine {

  private ZeroOneStyleEngine() {}

  public static boolean isNightMode(@NonNull Context context) {
    int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
    return mode == Configuration.UI_MODE_NIGHT_YES;
  }

  public static boolean isSoftDepth(@NonNull Context context) {
    return ZeroOneDialerPrefs.isSoftDepthStyle(context);
  }

  /**
   * Pure black follows Settings > Dark theme > Pure black. That setting enables the
   * black theme overlay, which turns system_neutral1_900 into #000000 for every app; an
   * app-only switch could not reach the AOSP views that draw neutral1_900 directly.
   */
  public static boolean isAmoled(@NonNull Context context) {
    return isNightMode(context)
        && context.getColor(android.R.color.system_neutral1_900) == Color.BLACK;
  }

  public static float dp(@NonNull Context context, float dp) {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
  }

  public static int dpInt(@NonNull Context context, float dp) {
    return Math.round(dp(context, dp));
  }

  @ColorInt
  private static int sysColor(@NonNull Context context, int resId) {
    return ContextCompat.getColor(context, resId);
  }

  @ColorInt
  public static int getPrimary(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent1_200
            : android.R.color.system_accent1_600);
  }

  @ColorInt
  public static int getOnPrimary(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent1_800
            : android.R.color.system_neutral1_0);
  }

  @ColorInt
  public static int getPrimaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent1_700
            : android.R.color.system_accent1_100);
  }

  @ColorInt
  public static int getOnPrimaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent1_100
            : android.R.color.system_accent1_900);
  }

  @ColorInt
  public static int getSecondaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent2_700
            : android.R.color.system_accent2_100);
  }

  @ColorInt
  public static int getOnSecondaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent2_100
            : android.R.color.system_accent2_900);
  }

  @ColorInt
  public static int getTertiaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent3_700
            : android.R.color.system_accent3_100);
  }

  @ColorInt
  public static int getOnTertiaryContainer(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_accent3_100
            : android.R.color.system_accent3_900);
  }

  @ColorInt
  public static int getCanvasColor(@NonNull Context context) {
    if (isAmoled(context)) {
      return Color.BLACK;
    }
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_neutral1_900
            : android.R.color.system_neutral2_50);
  }

  @ColorInt
  public static int getSurfaceLow(@NonNull Context context) {
    if (isAmoled(context)) {
      return 0xFF101116;
    }
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_neutral1_800
            : android.R.color.system_neutral1_0);
  }

  @ColorInt
  public static int getSurfaceMid(@NonNull Context context) {
    if (isAmoled(context)) {
      return 0xFF181A22;
    }
    return isNightMode(context)
        ? ColorUtils.blendARGB(
            sysColor(context, android.R.color.system_neutral1_800),
            sysColor(context, android.R.color.system_neutral1_700),
            0.48f)
        : sysColor(context, android.R.color.system_neutral2_100);
  }

  @ColorInt
  public static int getSurfaceHigh(@NonNull Context context) {
    if (isAmoled(context)) {
      return 0xFF232631;
    }
    return isNightMode(context)
        ? sysColor(context, android.R.color.system_neutral1_700)
        : ColorUtils.blendARGB(
            sysColor(context, android.R.color.system_neutral2_100),
            sysColor(context, android.R.color.system_accent1_100),
            0.22f);
  }

  @ColorInt
  public static int getTextPrimary(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_neutral1_50
            : android.R.color.system_neutral1_900);
  }

  @ColorInt
  public static int getTextSecondary(@NonNull Context context) {
    return sysColor(
        context,
        isNightMode(context)
            ? android.R.color.system_neutral2_300
            : android.R.color.system_neutral2_600);
  }

  @ColorInt
  public static int getDanger(@NonNull Context context) {
    return isNightMode(context) ? 0xFFFF6B72 : 0xFFD92B3A;
  }

  @ColorInt
  public static int getDangerContainer(@NonNull Context context) {
    return isNightMode(context) ? 0x30FF5460 : 0x1FD92B3A;
  }

  @ColorInt
  public static int getSuccess(@NonNull Context context) {
    return isNightMode(context) ? 0xFF56E39F : 0xFF0D8A53;
  }

  @ColorInt
  public static int getOnSuccess(@NonNull Context context) {
    return isNightMode(context) ? 0xFF032615 : Color.WHITE;
  }

  @ColorInt
  public static int getWarn(@NonNull Context context) {
    return isNightMode(context) ? 0xFFFFBE5C : 0xFFC77400;
  }

  @ColorInt
  public static int getWarnContainer(@NonNull Context context) {
    return isNightMode(context) ? 0x2BFFBE5C : 0x24C77400;
  }

  @ColorInt
  public static int getOutlineColor(@NonNull Context context) {
    return isNightMode(context) ? 0x18FFFFFF : 0x14121624;
  }

  @ColorInt
  public static int getOutlineStrongColor(@NonNull Context context) {
    return isNightMode(context) ? 0x28FFFFFF : 0x24121624;
  }

  @ColorInt
  public static int getRippleColor(@NonNull Context context) {
    return ColorUtils.setAlphaComponent(getPrimary(context), isNightMode(context) ? 44 : 34);
  }

  /**
   * Main screen canvas: flat tonal in M3 Expressive, or calm Monet ambient top glow in Soft Depth.
   */
  @NonNull
  public static Drawable createCanvasBackground(@NonNull Context context) {
    int base = getCanvasColor(context);
    if (!isSoftDepth(context)) {
      return new ColorDrawable(base);
    }
    int tint = getPrimary(context);
    int topGlow =
        ColorUtils.blendARGB(base, tint, isNightMode(context) ? (isAmoled(context) ? 0.14f : 0.16f) : 0.10f);
    int midTint =
        ColorUtils.blendARGB(base, tint, isNightMode(context) ? 0.04f : 0.03f);
    GradientDrawable bg =
        new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[] {topGlow, midTint, base});
    return bg;
  }

  /**
   * Builds a calm ceramic Soft Depth layered drawable with gentle vertical falloff,
   * subtle outer stroke, and a 1dp hairline top sheen.
   */
  @NonNull
  private static Drawable buildCeramicSurface(
      @NonNull Context context,
      @ColorInt int topColor,
      @ColorInt int bottomColor,
      @NonNull float[] cornerRadiiPx) {
    boolean night = isNightMode(context);

    GradientDrawable base =
        new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[] {topColor, bottomColor});
    base.setCornerRadii(cornerRadiiPx);
    int strokeColor = night ? 0x16FFFFFF : 0x10141C38;
    base.setStroke(Math.max(1, dpInt(context, 1f)), strokeColor);

    // Subtle hairline top specular rim (characteristic of calm ceramic Soft Depth UI)
    GradientDrawable topSheen = new GradientDrawable();
    topSheen.setColor(Color.TRANSPARENT);
    topSheen.setCornerRadii(cornerRadiiPx);
    int sheenColor = night ? 0x14FFFFFF : 0xCCFFFFFF;
    topSheen.setStroke(Math.max(1, dpInt(context, 1f)), sheenColor);

    LayerDrawable layer = new LayerDrawable(new Drawable[] {base, topSheen});
    int inset = Math.max(1, dpInt(context, 1f));
    layer.setLayerInset(1, inset, inset, inset, dpInt(context, 2f));
    return layer;
  }

  private static float[] uniformRadii(float r) {
    return new float[] {r, r, r, r, r, r, r, r};
  }

  private static float[] topBottomRadii(float topR, float bottomR) {
    return new float[] {topR, topR, topR, topR, bottomR, bottomR, bottomR, bottomR};
  }

  /** Header quick pill (Style toggle / Vault Shield pill). */
  @NonNull
  public static Drawable createHeaderPillBackground(@NonNull Context context, boolean accent) {
    float r = dp(context, 999f);
    boolean night = isNightMode(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top =
          accent
              ? ColorUtils.blendARGB(getPrimaryContainer(context), getSurfaceHigh(context), 0.25f)
              : (night ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.05f) : Color.WHITE);
      int bottom =
          accent
              ? getPrimaryContainer(context)
              : (night ? getSurfaceLow(context) : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.55f));
      content = buildCeramicSurface(context, top, bottom, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(accent ? getPrimaryContainer(context) : getSurfaceMid(context));
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Main Search pill (collapsed rounded pill vs expanded full-width bar). */
  @NonNull
  public static Drawable createSearchPillBackground(@NonNull Context context, boolean expanded) {
    if (expanded) {
      return new ColorDrawable(getSurfaceLow(context));
    }
    float r = dp(context, 28f);
    boolean night = isNightMode(context);
    if (isSoftDepth(context)) {
      int top =
          night
              ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.05f)
              : Color.WHITE;
      int bottom =
          night
              ? getSurfaceLow(context)
              : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.45f);
      return buildCeramicSurface(context, top, bottom, uniformRadii(r));
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(night ? getSurfaceMid(context) : getSurfaceLow(context));
    if (!night) {
      solid.setStroke(Math.max(1, dpInt(context, 1f)), 0x10141C38);
    }
    return solid;
  }

  /** Floating bottom navigation capsule bar. */
  @NonNull
  public static Drawable createFloatingNavBackground(@NonNull Context context) {
    float r = dp(context, 32f);
    boolean night = isNightMode(context);
    if (isSoftDepth(context)) {
      int top =
          night
              ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.07f)
              : Color.WHITE;
      int bottom =
          night
              ? ColorUtils.blendARGB(getSurfaceLow(context), Color.BLACK, 0.12f)
              : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.65f);
      return buildCeramicSurface(context, top, bottom, uniformRadii(r));
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(night ? getSurfaceMid(context) : getSurfaceLow(context));
    solid.setStroke(
        Math.max(1, dpInt(context, 1f)),
        night ? 0x14FFFFFF : 0x12141C38);
    return solid;
  }

  /** Active tab indicator pill inside floating nav (full capsule matching v2 prototype). */
  @NonNull
  public static Drawable createNavIndicatorBackground(@NonNull Context context) {
    float r = dp(context, 999f);
    int container = getPrimaryContainer(context);
    if (isSoftDepth(context)) {
      int top = ColorUtils.blendARGB(container, Color.WHITE, isNightMode(context) ? 0.10f : 0.25f);
      return buildCeramicSurface(context, top, container, uniformRadii(r));
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(container);
    return solid;
  }

  /** Tertiary tinted pill for Expressive / Shield header actions. */
  @NonNull
  public static Drawable createTertiaryPillBackground(@NonNull Context context) {
    float r = dp(context, 999f);
    int container = getTertiaryContainer(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = ColorUtils.blendARGB(container, Color.WHITE, isNightMode(context) ? 0.10f : 0.22f);
      content = buildCeramicSurface(context, top, container, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(container);
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Compact micro badge pill (REC, VIP, SPAM, SIM 1). */
  @NonNull
  public static Drawable createMiniBadgeBackground(@NonNull Context context, @ColorInt int bgColor) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(context, 999f));
    d.setColor(bgColor);
    return d;
  }

  /** Sculpted 2-row action tile inside expanded call log drawer (WhatsApp, Telegram, Note, Block). */
  @NonNull
  public static Drawable createTintedActionTileBackground(
      @NonNull Context context, @ColorInt int bgColor, float cornerDp) {
    float r = dp(context, cornerDp);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = ColorUtils.blendARGB(bgColor, Color.WHITE, isNightMode(context) ? 0.06f : 0.18f);
      content = buildCeramicSurface(context, top, bgColor, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(bgColor);
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Inline recording waveform container inside expanded call card. */
  @NonNull
  public static Drawable createInlineRecBarBackground(@NonNull Context context) {
    float r = dp(context, 16f);
    if (isSoftDepth(context)) {
      int top = ColorUtils.blendARGB(getSurfaceHigh(context), Color.WHITE, isNightMode(context) ? 0.05f : 0.20f);
      return buildCeramicSurface(context, top, getSurfaceMid(context), uniformRadii(r));
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(getSurfaceHigh(context));
    return solid;
  }

  /** Rounded-square speed dial badge on bottom-right of VIP scallop avatar. */
  @NonNull
  public static Drawable createSpeedBadgeBackground(@NonNull Context context) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(context, 7f));
    d.setColor(getCanvasColor(context));
    d.setStroke(Math.max(1, dpInt(context, 1.5f)), getOutlineStrongColor(context));
    return d;
  }

  /** Floating rounded dialpad sheet (34dp all-around corners matching v2 prototype). */
  @NonNull
  public static Drawable createDialpadFloatingSheetBackground(@NonNull Context context) {
    float r = dp(context, 34f);
    float[] radii = uniformRadii(r);
    boolean night = isNightMode(context);
    if (isSoftDepth(context)) {
      int top =
          night
              ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.06f)
              : Color.WHITE;
      int bottom =
          night
              ? getSurfaceLow(context)
              : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.55f);
      return buildCeramicSurface(context, top, bottom, radii);
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadii(radii);
    solid.setColor(getSurfaceLow(context));
    solid.setStroke(Math.max(1, dpInt(context, 1f)), getOutlineStrongColor(context));
    return solid;
  }

  /** Vibrant green full-pill Call button inside dialpad bottom action row. */
  @NonNull
  public static Drawable createDialpadCallPillBackground(@NonNull Context context) {
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(dp(context, 999f));
    solid.setColor(getSuccess(context));
    return new RippleDrawable(ColorStateList.valueOf(0x33000000), solid, null);
  }

  /** Sculpted 20dp rounded tile for Dialpad SIM switcher and Backspace buttons. */
  @NonNull
  public static Drawable createDialpadActionTileBackground(@NonNull Context context) {
    float r = dp(context, 20f);
    boolean night = isNightMode(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = night ? ColorUtils.blendARGB(getSurfaceHigh(context), Color.WHITE, 0.06f) : Color.WHITE;
      int bottom = night ? getSurfaceMid(context) : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.55f);
      content = buildCeramicSurface(context, top, bottom, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(getSurfaceMid(context));
      solid.setStroke(Math.max(1, dpInt(context, 1f)), getOutlineColor(context));
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Horizontal T9 / Speed-Dial match pill at top of floating dialpad sheet. */
  @NonNull
  public static Drawable createT9PillBackground(@NonNull Context context) {
    float r = dp(context, 999f);
    boolean night = isNightMode(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = night ? ColorUtils.blendARGB(getSurfaceHigh(context), Color.WHITE, 0.05f) : Color.WHITE;
      int bottom = night ? getSurfaceMid(context) : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.45f);
      content = buildCeramicSurface(context, top, bottom, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(getSurfaceMid(context));
      solid.setStroke(Math.max(1, dpInt(context, 1f)), getOutlineColor(context));
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Smart filter chip (All / Missed / Recorded / Blocked / Notes). */
  @NonNull
  public static Drawable createChipBackground(@NonNull Context context, boolean active) {
    boolean soft = isSoftDepth(context);
    float r = dp(context, (active || soft) ? 999f : 14f);
    boolean night = isNightMode(context);
    Drawable content;
    if (active) {
      int container = getPrimaryContainer(context);
      if (soft) {
        int top = ColorUtils.blendARGB(container, Color.WHITE, night ? 0.09f : 0.22f);
        content = buildCeramicSurface(context, top, container, uniformRadii(r));
      } else {
        GradientDrawable solid = new GradientDrawable();
        solid.setCornerRadius(r);
        solid.setColor(container);
        content = solid;
      }
    } else {
      if (soft) {
        int top = night ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.04f) : Color.WHITE;
        int bottom = night ? getSurfaceLow(context) : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.50f);
        content = buildCeramicSurface(context, top, bottom, uniformRadii(r));
      } else {
        GradientDrawable solid = new GradientDrawable();
        solid.setCornerRadius(r);
        solid.setColor(getSurfaceLow(context));
        solid.setStroke(Math.max(1, dpInt(context, 1f)), getOutlineColor(context));
        content = solid;
      }
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /**
   * Call log / Contact / Favorite / Recording card background.
   * Expressive uses connected group radii; Soft Depth uses calm uniform ceramic cards.
   */
  @NonNull
  public static Drawable createCardBackground(
      @NonNull Context context, boolean expanded, float topRadiusDp, float bottomRadiusDp) {
    boolean soft = isSoftDepth(context);
    boolean night = isNightMode(context);
    float topR = dp(context, soft ? 22f : topRadiusDp);
    float botR = dp(context, soft ? 22f : bottomRadiusDp);
    float[] radii = topBottomRadii(topR, botR);

    if (soft) {
      int top;
      int bottom;
      if (expanded) {
        top =
            night
                ? ColorUtils.blendARGB(getSurfaceHigh(context), getPrimary(context), 0.08f)
                : Color.WHITE;
        bottom =
            night
                ? getSurfaceMid(context)
                : ColorUtils.blendARGB(Color.WHITE, getPrimaryContainer(context), 0.28f);
      } else {
        top =
            night
                ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.03f)
                : Color.WHITE;
        bottom =
            night
                ? getSurfaceLow(context)
                : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.40f);
      }
      return buildCeramicSurface(context, top, bottom, radii);
    }

    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadii(radii);
    if (expanded) {
      solid.setColor(
          night
              ? ColorUtils.blendARGB(getSurfaceHigh(context), getPrimaryContainer(context), 0.25f)
              : ColorUtils.blendARGB(getSurfaceLow(context), getPrimaryContainer(context), 0.32f));
    } else {
      solid.setColor(getSurfaceLow(context));
    }
    return solid;
  }

  /** Quick action pill inside expanded call card (WhatsApp, Telegram, Note, Copy). */
  @NonNull
  public static Drawable createQuickActionPillBackground(@NonNull Context context) {
    float r = dp(context, 16f);
    boolean night = isNightMode(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = night ? ColorUtils.blendARGB(getSurfaceHigh(context), Color.WHITE, 0.06f) : Color.WHITE;
      int bottom = night ? getSurfaceMid(context) : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.48f);
      content = buildCeramicSurface(context, top, bottom, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(night ? getSurfaceMid(context) : getSurfaceHigh(context));
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Squircle call button inside call log row (14dp radius matching v2 prototype). */
  @NonNull
  public static Drawable createCallPillButtonBackground(@NonNull Context context) {
    float r = dp(context, 14f);
    int bg = getPrimaryContainer(context);
    Drawable content;
    if (isSoftDepth(context)) {
      int top = ColorUtils.blendARGB(bg, Color.WHITE, isNightMode(context) ? 0.10f : 0.25f);
      content = buildCeramicSurface(context, top, bg, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(bg);
      content = solid;
    }
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), content, null);
  }

  /** Floating dialpad sheet container background (32dp top corners). */
  @NonNull
  public static Drawable createDialpadSheetBackground(@NonNull Context context) {
    float topR = dp(context, 32f);
    float[] radii = topBottomRadii(topR, 0f);
    boolean night = isNightMode(context);
    if (isSoftDepth(context)) {
      int top =
          night
              ? ColorUtils.blendARGB(getSurfaceMid(context), Color.WHITE, 0.05f)
              : Color.WHITE;
      int bottom =
          night
              ? getCanvasColor(context)
              : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.60f);
      return buildCeramicSurface(context, top, bottom, radii);
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadii(radii);
    solid.setColor(night ? getSurfaceLow(context) : getSurfaceLow(context));
    return solid;
  }

  /** Sculpted dialpad keycap (20dp rounded rect in Expressive, 22dp ceramic tactile keycap in Soft Depth). */
  @NonNull
  public static Drawable createDialpadKeyBackground(@NonNull Context context) {
    boolean soft = isSoftDepth(context);
    boolean night = isNightMode(context);
    float r = dp(context, soft ? 22f : 20f);
    int insetH = dpInt(context, 4f);
    int insetV = dpInt(context, 4f);

    Drawable keySurface;
    if (soft) {
      int top =
          night
              ? ColorUtils.blendARGB(getSurfaceHigh(context), Color.WHITE, 0.07f)
              : Color.WHITE;
      int bottom =
          night
              ? getSurfaceMid(context)
              : ColorUtils.blendARGB(Color.WHITE, getSurfaceMid(context), 0.65f);
      keySurface = buildCeramicSurface(context, top, bottom, uniformRadii(r));
    } else {
      GradientDrawable solid = new GradientDrawable();
      solid.setCornerRadius(r);
      solid.setColor(getSurfaceMid(context));
      solid.setStroke(Math.max(1, dpInt(context, 1f)), getOutlineColor(context));
      keySurface = solid;
    }

    InsetDrawable inset = new InsetDrawable(keySurface, insetH, insetV, insetH, insetV);
    return new RippleDrawable(ColorStateList.valueOf(getRippleColor(context)), inset, null);
  }

  /**
   * Shape-morphing In-Call control tile background (Circle 36dp unchecked <-> Squircle 18dp checked
   * in M3 Expressive; Ceramic frosted 24dp <-> Accent squircle 18dp in Soft Depth).
   */
  @NonNull
  public static Drawable createInCallTileBackground(@NonNull Context context) {
    boolean soft = isSoftDepth(context);
    int primary = sysColor(context, android.R.color.system_accent1_200);

    Drawable unchecked;
    if (soft) {
      float r = dp(context, 24f);
      GradientDrawable base =
          new GradientDrawable(
              GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x38FFFFFF, 0x1EFFFFFF});
      base.setCornerRadius(r);
      base.setStroke(Math.max(1, dpInt(context, 1f)), 0x28FFFFFF);
      unchecked = base;
    } else {
      GradientDrawable circle = new GradientDrawable();
      circle.setCornerRadius(dp(context, 36f));
      circle.setColor(0x28FFFFFF);
      unchecked = circle;
    }

    Drawable checked;
    float checkedR = dp(context, 18f);
    if (soft) {
      int top = ColorUtils.blendARGB(primary, Color.WHITE, 0.16f);
      GradientDrawable grad =
          new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, primary});
      grad.setCornerRadius(checkedR);
      grad.setStroke(Math.max(1, dpInt(context, 1f)), 0x38FFFFFF);
      checked = grad;
    } else {
      GradientDrawable squircle = new GradientDrawable();
      squircle.setCornerRadius(checkedR);
      squircle.setColor(primary);
      checked = squircle;
    }

    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_checked}, checked);
    states.addState(new int[] {}, unchecked);

    return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), states, null);
  }

  /** Hero card for ZeroOne Recordings Vault. */
  @NonNull
  public static Drawable createVaultHeroBackground(@NonNull Context context) {
    float r = dp(context, isSoftDepth(context) ? 24f : 28f);
    int container = getPrimaryContainer(context);
    if (isSoftDepth(context)) {
      int bottom =
          ColorUtils.blendARGB(
              container, getSurfaceLow(context), isNightMode(context) ? 0.45f : 0.25f);
      return buildCeramicSurface(context, container, bottom, uniformRadii(r));
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(container);
    return solid;
  }

  /** Styles the detached Dialpad FAB as a sculpted M3 Expressive / Soft Depth squircle. */
  public static void styleDetachedFab(@NonNull FloatingActionButton fab) {
    Context ctx = fab.getContext();
    float cornerPx = dp(ctx, isSoftDepth(ctx) ? 22f : 24f);
    fab.setShapeAppearanceModel(
        ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, cornerPx)
            .build());
    fab.setBackgroundTintList(ColorStateList.valueOf(getPrimary(ctx)));
    fab.setImageTintList(ColorStateList.valueOf(getOnPrimary(ctx)));
    fab.setCompatElevation(dp(ctx, isSoftDepth(ctx) ? 8f : 4f));
  }

  /** Subtle M3 Expressive spring bounce feedback on view interaction. */
  public static void animateSpringBounce(@NonNull View view) {
    view.setScaleX(0.92f);
    view.setScaleY(0.92f);
    SpringAnimation animX = new SpringAnimation(view, DynamicAnimation.SCALE_X, 1f);
    animX.getSpring()
        .setStiffness(SpringForce.STIFFNESS_MEDIUM)
        .setDampingRatio(SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY);
    SpringAnimation animY = new SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f);
    animY.getSpring()
        .setStiffness(SpringForce.STIFFNESS_MEDIUM)
        .setDampingRatio(SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY);
    animX.start();
    animY.start();
  }
}
