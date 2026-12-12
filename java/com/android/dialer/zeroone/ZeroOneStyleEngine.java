/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;
import org.zeroone.support.appstyle.ZeroOnePalette;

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
    return ZeroOnePalette.isNight(context);
  }

  public static boolean isSoftDepth(@NonNull Context context) {
    return ZeroOneDialerPrefs.isSoftDepthStyle(context);
  }

  /** Settings > Dark theme > Pure black (see ZeroOnePalette#isPureBlack). */
  public static boolean isAmoled(@NonNull Context context) {
    return ZeroOnePalette.isPureBlack(context);
  }

  public static float dp(@NonNull Context context, float dp) {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
  }

  public static int dpInt(@NonNull Context context, float dp) {
    return Math.round(dp(context, dp));
  }

  /**
   * Applies ZeroOne Phone 2.0 seamless canvas + Pure Black AMOLED + zero-elevation ActionBar
   * chrome to secondary activities (Call Details, Settings, etc.).
   */
  public static void applyActivityChrome(@Nullable Activity activity) {
    if (activity == null) {
      return;
    }
    int canvas = getCanvasColor(activity);
    boolean night = isNightMode(activity);
    Window window = activity.getWindow();
    if (window != null) {
      window.setStatusBarColor(canvas);
      window.setNavigationBarColor(canvas);
      View decor = window.getDecorView();
      if (decor != null) {
        decor.setBackgroundColor(canvas);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          WindowInsetsController ctrl = decor.getWindowInsetsController();
          if (ctrl != null) {
            int flags =
                night
                    ? 0
                    : (WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            ctrl.setSystemBarsAppearance(
                flags,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
          }
        }
      }
    }
    if (activity instanceof AppCompatActivity) {
      ActionBar actionBar = ((AppCompatActivity) activity).getSupportActionBar();
      if (actionBar != null) {
        actionBar.setElevation(0f);
        actionBar.setBackgroundDrawable(new ColorDrawable(canvas));
        CharSequence title = actionBar.getTitle();
        if (!TextUtils.isEmpty(title)) {
          SpannableString styled = new SpannableString(title.toString());
          styled.setSpan(
              new ForegroundColorSpan(getTextPrimary(activity)),
              0,
              styled.length(),
              Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          styled.setSpan(
              new StyleSpan(android.graphics.Typeface.BOLD),
              0,
              styled.length(),
              Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          actionBar.setTitle(styled);
        }
      }
    }
  }

  @ColorInt
  public static int getPrimary(@NonNull Context context) {
    return ZeroOnePalette.primary(context);
  }

  @ColorInt
  public static int getOnPrimary(@NonNull Context context) {
    return ZeroOnePalette.onPrimary(context);
  }

  @ColorInt
  public static int getPrimaryContainer(@NonNull Context context) {
    return ZeroOnePalette.primaryContainer(context);
  }

  @ColorInt
  public static int getOnPrimaryContainer(@NonNull Context context) {
    return ZeroOnePalette.onPrimaryContainer(context);
  }

  @ColorInt
  public static int getSecondaryContainer(@NonNull Context context) {
    return ZeroOnePalette.secondaryContainer(context);
  }

  @ColorInt
  public static int getOnSecondaryContainer(@NonNull Context context) {
    return ZeroOnePalette.onSecondaryContainer(context);
  }

  @ColorInt
  public static int getTertiaryContainer(@NonNull Context context) {
    return ZeroOnePalette.tertiaryContainer(context);
  }

  @ColorInt
  public static int getOnTertiaryContainer(@NonNull Context context) {
    return ZeroOnePalette.onTertiaryContainer(context);
  }

  @ColorInt
  public static int getCanvasColor(@NonNull Context context) {
    return ZeroOnePalette.canvas(context);
  }

  @ColorInt
  public static int getSurfaceLow(@NonNull Context context) {
    return ZeroOnePalette.surfaceLow(context);
  }

  @ColorInt
  public static int getSurfaceMid(@NonNull Context context) {
    return ZeroOnePalette.surfaceMid(context);
  }

  @ColorInt
  public static int getSurfaceHigh(@NonNull Context context) {
    return ZeroOnePalette.surfaceHigh(context);
  }

  @ColorInt
  public static int getTextPrimary(@NonNull Context context) {
    return ZeroOnePalette.textPrimary(context);
  }

  @ColorInt
  public static int getTextSecondary(@NonNull Context context) {
    return ZeroOnePalette.textSecondary(context);
  }

  @ColorInt
  public static int getDanger(@NonNull Context context) {
    return ZeroOnePalette.danger(context);
  }

  @ColorInt
  public static int getDangerContainer(@NonNull Context context) {
    return ZeroOnePalette.dangerContainer(context);
  }

  @ColorInt
  public static int getSuccess(@NonNull Context context) {
    return ZeroOnePalette.success(context);
  }

  @ColorInt
  public static int getOnSuccess(@NonNull Context context) {
    return ZeroOnePalette.onSuccess(context);
  }

  @ColorInt
  public static int getWarn(@NonNull Context context) {
    return ZeroOnePalette.warn(context);
  }

  @ColorInt
  public static int getWarnContainer(@NonNull Context context) {
    return ZeroOnePalette.warnContainer(context);
  }

  @ColorInt
  public static int getOutlineColor(@NonNull Context context) {
    return ZeroOnePalette.outline(context);
  }

  @ColorInt
  public static int getOutlineStrongColor(@NonNull Context context) {
    return ZeroOnePalette.outlineStrong(context);
  }

  @ColorInt
  public static int getRippleColor(@NonNull Context context) {
    return ZeroOnePalette.ripple(context);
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
   * Shape-morphing In-Call control tile background (36dp pill unchecked <-> 20dp squircle checked
   * in M3 Expressive; Ceramic frosted 26dp <-> Accent squircle 20dp in Soft Depth).
   */
  @NonNull
  public static Drawable createInCallTileBackground(@NonNull Context context) {
    return createInCallTileBackground(context, false);
  }

  /**
   * Shape-morphing In-Call control tile background with optional crimson danger state when checked
   * (used for active Call Recording).
   */
  @NonNull
  public static Drawable createInCallTileBackground(
      @NonNull Context context, boolean dangerWhenChecked) {
    boolean soft = isSoftDepth(context);
    boolean amoled = isAmoled(context);
    int primary = context.getColor(android.R.color.system_accent1_200);
    int danger = 0xFFFF525E;

    Drawable disabled;
    {
      GradientDrawable d = new GradientDrawable();
      d.setCornerRadius(dp(context, soft ? 24f : 36f));
      d.setColor(amoled ? 0xFF10121A : 0x0CFFFFFF);
      disabled = d;
    }

    Drawable unchecked;
    if (soft) {
      float r = dp(context, 24f);
      GradientDrawable base =
          new GradientDrawable(
              GradientDrawable.Orientation.TOP_BOTTOM,
              amoled ? new int[] {0xFF1F2330, 0xFF151822} : new int[] {0x2EFFFFFF, 0x18FFFFFF});
      base.setCornerRadius(r);
      base.setStroke(Math.max(1, dpInt(context, 1f)), 0x26FFFFFF);
      unchecked = base;
    } else {
      GradientDrawable pill = new GradientDrawable();
      pill.setCornerRadius(dp(context, 36f));
      pill.setColor(amoled ? 0xFF1A1D28 : 0x1CFFFFFF);
      unchecked = pill;
    }

    int checkedFill = dangerWhenChecked ? danger : primary;
    Drawable checked;
    float checkedR = dp(context, 20f);
    if (soft) {
      int top = ColorUtils.blendARGB(checkedFill, Color.WHITE, 0.16f);
      GradientDrawable grad =
          new GradientDrawable(
              GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, checkedFill});
      grad.setCornerRadius(checkedR);
      grad.setStroke(Math.max(1, dpInt(context, 1f)), 0x38FFFFFF);
      checked = grad;
    } else {
      GradientDrawable squircle = new GradientDrawable();
      squircle.setCornerRadius(checkedR);
      squircle.setColor(checkedFill);
      checked = squircle;
    }

    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {-android.R.attr.state_enabled}, disabled);
    states.addState(new int[] {android.R.attr.state_checked}, checked);
    states.addState(new int[] {}, unchecked);

    return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), states, null);
  }

  /** Floating bottom control dock for InCallUI 2.0 (30dp expressive card / frosted ceramic). */
  @NonNull
  public static Drawable createInCallDockBackground(@NonNull Context context) {
    boolean soft = isSoftDepth(context);
    boolean amoled = isAmoled(context);
    float r = dp(context, 30f);
    if (soft) {
      int top = amoled ? 0xF2171A24 : 0xEB222636;
      int bottom = amoled ? 0xF80D0F16 : 0xF2151824;
      GradientDrawable grad =
          new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, bottom});
      grad.setCornerRadius(r);
      grad.setStroke(Math.max(1, dpInt(context, 1f)), 0x26FFFFFF);
      return grad;
    }
    GradientDrawable solid = new GradientDrawable();
    solid.setCornerRadius(r);
    solid.setColor(amoled ? 0xF20F1118 : 0xE8171A26);
    solid.setStroke(Math.max(1, dpInt(context, 1f)), 0x1AFFFFFF);
    return solid;
  }

  /** Full-width vibrant crimson pill for the End Call primary action. */
  @NonNull
  public static Drawable createInCallEndCallPillBackground(@NonNull Context context) {
    GradientDrawable enabled =
        new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFFF5864, 0xFFDC2D3C});
    enabled.setCornerRadius(dp(context, 999f));

    GradientDrawable disabled = new GradientDrawable();
    disabled.setCornerRadius(dp(context, 999f));
    disabled.setColor(0x66DC2D3C);

    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {-android.R.attr.state_enabled}, disabled);
    states.addState(new int[] {}, enabled);
    return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), states, null);
  }

  /** Balanced 60dp squircle button for Quick Call Notes next to the End Call pill. */
  @NonNull
  public static Drawable createInCallQuickNoteBackground(
      @NonNull Context context, boolean hasNote) {
    boolean amoled = isAmoled(context);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 22f));
    if (hasNote) {
      int accent = context.getColor(android.R.color.system_accent1_200);
      bg.setColor(ColorUtils.setAlphaComponent(accent, 0x38));
      bg.setStroke(Math.max(1, dpInt(context, 1f)), ColorUtils.setAlphaComponent(accent, 0x80));
    } else {
      bg.setColor(amoled ? 0xFF1A1D28 : 0x1CFFFFFF);
      bg.setStroke(Math.max(1, dpInt(context, 1f)), 0x1FFFFFFF);
    }
    return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null);
  }

  /** Rounded capsule for top status bar (`Calling via XL`), REC badge, and note context chip. */
  @NonNull
  public static Drawable createInCallCapsuleBackground(
      @NonNull Context context, boolean isDanger) {
    boolean amoled = isAmoled(context);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 999f));
    if (isDanger) {
      bg.setColor(0x36FF525E);
      bg.setStroke(Math.max(1, dpInt(context, 1f)), 0x66FF525E);
    } else {
      bg.setColor(amoled ? 0xCC161924 : 0x20FFFFFF);
      bg.setStroke(Math.max(1, dpInt(context, 1f)), 0x1EFFFFFF);
    }
    return new RippleDrawable(ColorStateList.valueOf(0x28FFFFFF), bg, null);
  }

  /** Soft glowing expressive squircle backdrop behind the caller avatar. */
  @NonNull
  public static Drawable createInCallAvatarHaloBackground(
      @NonNull Context context, boolean isSpam) {
    int baseColor = isSpam ? 0xFFFF525E : context.getColor(android.R.color.system_accent1_300);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 38f));
    bg.setColor(ColorUtils.setAlphaComponent(baseColor, isSpam ? 0x30 : 0x26));
    bg.setStroke(
        Math.max(1, dpInt(context, 1.5f)),
        ColorUtils.setAlphaComponent(baseColor, isSpam ? 0x88 : 0x55));
    return bg;
  }

  /** Rounded pill background for incoming Answer / Decline expressive buttons. */
  @NonNull
  public static Drawable createInCallAnswerPillBackground(
      @NonNull Context context, boolean isAnswer) {
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 999f));
    if (isAnswer) {
      bg.setColor(0xFF4BE395);
    } else {
      bg.setColor(0x36FF525E);
      bg.setStroke(Math.max(1, dpInt(context, 1f)), 0x66FF525E);
    }
    return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, null);
  }

  /** Floating rounded banner for secondary call On Hold header. */
  @NonNull
  public static Drawable createInCallOnHoldBannerBackground(@NonNull Context context) {
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 22f));
    bg.setColor(isAmoled(context) ? 0xEB151822 : 0xE0212534);
    bg.setStroke(Math.max(1, dpInt(context, 1f)), 0x2AFFFFFF);
    return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null);
  }

  /** Small amber/accent badge pill for ON HOLD label. */
  @NonNull
  public static Drawable createInCallBadgeBackground(@NonNull Context context, @ColorInt int color) {
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(context, 999f));
    bg.setColor(ColorUtils.setAlphaComponent(color, 0x33));
    return bg;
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
