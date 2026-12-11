/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.incallui;

import static android.telecom.PhoneAccount.NO_HIGHLIGHT_COLOR;

import android.content.Context;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.android.contacts.common.util.MaterialColorMapUtils;
import com.android.contacts.common.util.MaterialColorMapUtils.MaterialPalette;
import com.android.dialer.R;
import com.android.dialer.zeroone.ZeroOneStyleEngine;
import com.android.incallui.call.DialerCall;

/**
 * Calculates the background color for the in call window. The background color is based on the SIM
 * and spam status.
 */
public class ThemeColorManager {
  private final MaterialColorMapUtils colorMap;
  @ColorInt private int primaryColor;
  @ColorInt private int secondaryColor;
  @ColorInt private int backgroundColorTop;
  @ColorInt private int backgroundColorMiddle;
  @ColorInt private int backgroundColorBottom;
  @ColorInt private int backgroundColorSolid;

  public ThemeColorManager(MaterialColorMapUtils colorMap) {
    this.colorMap = colorMap;
  }

  public void onForegroundCallChanged(Context context, @Nullable DialerCall newForegroundCall) {
    if (newForegroundCall == null) {
      updateThemeColors(context, false);
    } else {
      updateThemeColors(context, newForegroundCall.isSpam());
    }
  }

  private void updateThemeColors(Context context, boolean isSpam) {
    MaterialPalette palette;
    boolean amoled = ZeroOneStyleEngine.isAmoled(context);
    if (isSpam) {
      palette =
          colorMap.calculatePrimaryAndSecondaryColor(R.color.incall_call_spam_background_color);
      backgroundColorTop = amoled ? 0xFF2B070C : 0xFF3E0B14;
      backgroundColorMiddle = amoled ? 0xFF140407 : 0xFF22070C;
      backgroundColorBottom = amoled ? 0xFF000000 : 0xFF0F0608;
      backgroundColorSolid = amoled ? 0xFF140407 : 0xFF22070C;
    } else {
      palette = colorMap.calculatePrimaryAndSecondaryColor(NO_HIGHLIGHT_COLOR);
      int accentTop = context.getColor(android.R.color.system_accent1_500);
      int accentMid = context.getColor(android.R.color.system_accent1_700);
      if (amoled) {
        backgroundColorTop = ColorUtils.blendARGB(0xFF000000, accentTop, 0.20f);
        backgroundColorMiddle = ColorUtils.blendARGB(0xFF000000, accentMid, 0.08f);
        backgroundColorBottom = 0xFF000000;
        backgroundColorSolid = 0xFF000000;
      } else {
        backgroundColorTop = ColorUtils.blendARGB(0xFF0D0F18, accentTop, 0.28f);
        backgroundColorMiddle = ColorUtils.blendARGB(0xFF0C0E16, accentMid, 0.14f);
        backgroundColorBottom = 0xFF0A0B11;
        backgroundColorSolid = 0xFF0D0F18;
      }
    }

    primaryColor = palette.mPrimaryColor;
    secondaryColor = palette.mSecondaryColor;
  }

  @ColorInt
  public int getPrimaryColor() {
    return primaryColor;
  }

  @ColorInt
  public int getSecondaryColor() {
    return secondaryColor;
  }

  @ColorInt
  public int getBackgroundColorTop() {
    return backgroundColorTop;
  }

  @ColorInt
  public int getBackgroundColorMiddle() {
    return backgroundColorMiddle;
  }

  @ColorInt
  public int getBackgroundColorBottom() {
    return backgroundColorBottom;
  }

  @ColorInt
  public int getBackgroundColorSolid() {
    return backgroundColorSolid;
  }
}
