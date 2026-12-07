/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;
import com.android.dialer.callintent.CallInitiationType;
import com.android.dialer.callintent.CallIntentBuilder;
import com.android.dialer.precall.PreCall;
import com.android.dialer.util.PermissionsUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Populates the ZeroOne Phone 2.0 VIP Speed Dial scallop orbit on Recents
 * and provides fast cached lookups for VIP badges and Dialpad keycap labels.
 */
public final class ZeroOneVipSpeedDialHelper {

  public static final class VipEntry {
    public final String name;
    public final String firstName;
    public final String initials;
    public final String number;
    public final int speedDigit; // 2..9 or 0 if starred-only
    public final int toneIndex;  // 0=primary, 1=secondary, 2=tertiary

    public VipEntry(
        String name,
        String firstName,
        String initials,
        String number,
        int speedDigit,
        int toneIndex) {
      this.name = name;
      this.firstName = firstName;
      this.initials = initials;
      this.number = number;
      this.speedDigit = speedDigit;
      this.toneIndex = toneIndex;
    }
  }

  public interface Callback {
    void onLoaded(@NonNull List<VipEntry> entries);
  }

  private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
  private static final Map<Integer, String> sCachedFirstNames = new HashMap<>();
  private static volatile List<VipEntry> sLastEntries = new ArrayList<>();

  private ZeroOneVipSpeedDialHelper() {}

  public static void loadAsync(@NonNull Context context, @NonNull Callback callback) {
    final Context appCtx = context.getApplicationContext();
    new Thread(() -> {
      List<VipEntry> result = loadSync(appCtx);
      sLastEntries = result;
      MAIN_HANDLER.post(() -> callback.onLoaded(result));
    }, "zo-vip-loader").start();
  }

  @NonNull
  public static List<VipEntry> loadSync(@NonNull Context context) {
    List<VipEntry> entries = new ArrayList<>();
    Set<String> seenNormalized = new HashSet<>();
    int tone = 0;

    // 1. Explicit Speed Dial slots 2..9
    synchronized (sCachedFirstNames) {
      sCachedFirstNames.clear();
    }
    for (int digit = 2; digit <= 9; digit++) {
      String num = ZeroOneDialerPrefs.getSpeedDialNumber(context, digit);
      if (TextUtils.isEmpty(num)) {
        continue;
      }
      String norm = ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(num));
      String displayName = ZeroOneCallBlocker.lookupDisplayName(context, num);
      if (TextUtils.isEmpty(displayName)) {
        displayName = num;
      }
      String first = extractFirstName(displayName);
      String initials = extractInitials(displayName);
      synchronized (sCachedFirstNames) {
        sCachedFirstNames.put(digit, first);
      }
      entries.add(new VipEntry(displayName, first, initials, num, digit, tone % 3));
      if (!TextUtils.isEmpty(norm)) {
        seenNormalized.add(norm);
      }
      tone++;
    }

    // 2. Fill remaining slots up to 8 with Starred Contacts so the VIP orbit feels alive immediately
    if (entries.size() < 8 && PermissionsUtil.hasContactsReadPermissions(context)) {
      String[] projection = new String[] {
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
          ContactsContract.CommonDataKinds.Phone.NUMBER
      };
      try (Cursor c = context.getContentResolver().query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          projection,
          ContactsContract.CommonDataKinds.Phone.STARRED + "=1",
          null,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY + " ASC")) {
        if (c != null) {
          while (c.moveToNext() && entries.size() < 8) {
            String name = c.getString(0);
            String num = c.getString(1);
            if (TextUtils.isEmpty(num)) {
              continue;
            }
            String norm =
                ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(num));
            if (TextUtils.isEmpty(norm) || seenNormalized.contains(norm)) {
              continue;
            }
            seenNormalized.add(norm);
            String label = TextUtils.isEmpty(name) ? num : name;
            entries.add(
                new VipEntry(
                    label,
                    extractFirstName(label),
                    extractInitials(label),
                    num,
                    0,
                    tone % 3));
            tone++;
          }
        }
      } catch (Exception ignored) {
      }
    }

    return entries;
  }

  @Nullable
  public static String getCachedSpeedDialFirstName(int digit) {
    synchronized (sCachedFirstNames) {
      return sCachedFirstNames.get(digit);
    }
  }

  @NonNull
  public static List<VipEntry> getCachedEntries() {
    return sLastEntries;
  }

  public static boolean isVipNumber(@NonNull Context context, @Nullable String number) {
    if (TextUtils.isEmpty(number)) {
      return false;
    }
    String norm = ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(number));
    if (TextUtils.isEmpty(norm)) {
      return false;
    }
    if (ZeroOneDialerPrefs.matchesAnyNumber(number, ZeroOneDialerPrefs.getVipWhitelist(context))) {
      return true;
    }
    for (int d = 2; d <= 9; d++) {
      String sd = ZeroOneDialerPrefs.getSpeedDialNumber(context, d);
      if (!TextUtils.isEmpty(sd)) {
        String sdNorm = ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(sd));
        if (norm.equals(sdNorm)
            || (norm.length() >= 8 && sdNorm.length() >= 8
                && (norm.endsWith(sdNorm) || sdNorm.endsWith(norm)))) {
          return true;
        }
      }
    }
    for (VipEntry e : sLastEntries) {
      String eNorm = ZeroOneDialerPrefs.stripLeadingPlus(ZeroOneDialerPrefs.normalizeDigits(e.number));
      if (!TextUtils.isEmpty(eNorm)
          && (norm.equals(eNorm)
              || (norm.length() >= 8 && eNorm.length() >= 8
                  && (norm.endsWith(eNorm) || eNorm.endsWith(norm))))) {
        return true;
      }
    }
    return false;
  }

  @NonNull
  public static String extractFirstName(@Nullable String raw) {
    if (TextUtils.isEmpty(raw)) {
      return "";
    }
    String trimmed = raw.trim();
    int space = trimmed.indexOf(' ');
    String first = space > 0 ? trimmed.substring(0, space) : trimmed;
    return first.length() > 10 ? first.substring(0, 10) : first;
  }

  @NonNull
  public static String extractInitials(@Nullable String raw) {
    if (TextUtils.isEmpty(raw)) {
      return "#";
    }
    String trimmed = raw.trim();
    String[] parts = trimmed.split("\\s+");
    StringBuilder sb = new StringBuilder();
    for (String p : parts) {
      if (!p.isEmpty() && Character.isLetter(p.charAt(0))) {
        sb.append(Character.toUpperCase(p.charAt(0)));
        if (sb.length() == 2) {
          return sb.toString();
        }
      }
    }
    if (sb.length() == 1 && parts[0].length() >= 2 && Character.isLetter(parts[0].charAt(1))) {
      sb.append(Character.toUpperCase(parts[0].charAt(1)));
    }
    return sb.length() > 0 ? sb.toString() : "#";
  }

  /** Renders the horizontal VIP Scallop Orbit into {@code container}. */
  public static void populateStrip(
      @NonNull Context context,
      @NonNull LinearLayout container,
      @NonNull List<VipEntry> entries,
      @NonNull Runnable onRefreshRequested) {
    container.removeAllViews();
    boolean soft = ZeroOneStyleEngine.isSoftDepth(context);

    for (VipEntry entry : entries) {
      View item = buildVipItemView(context, entry, soft, onRefreshRequested);
      container.addView(item);
    }

    // Always append a sleek "+ Add VIP" scallop tile at the end so users can assign speed dials in 1 tap
    container.addView(buildAddVipTile(context, soft, onRefreshRequested));
  }

  @NonNull
  private static View buildVipItemView(
      @NonNull Context context,
      @NonNull VipEntry entry,
      boolean soft,
      @NonNull Runnable onRefreshRequested) {
    LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    LinearLayout.LayoutParams rootLp =
        new LinearLayout.LayoutParams(
            ZeroOneStyleEngine.dpInt(context, 68f), ViewGroup.LayoutParams.WRAP_CONTENT);
    rootLp.setMarginEnd(ZeroOneStyleEngine.dpInt(context, 10f));
    root.setLayoutParams(rootLp);
    root.setClickable(true);
    root.setFocusable(true);

    int sizePx = ZeroOneStyleEngine.dpInt(context, 56f);
    FrameLayout avatarWrap = new FrameLayout(context);
    avatarWrap.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));

    @ColorInt int fillColor = toneFill(context, entry.toneIndex);
    @ColorInt int inkColor = toneInk(context, entry.toneIndex);

    if (soft) {
      View squircle = new View(context);
      squircle.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
      squircle.setBackground(
          ZeroOneStyleEngine.createTintedActionTileBackground(context, fillColor, 20f));
      avatarWrap.addView(squircle);
    } else {
      ImageView scallop = new ImageView(context);
      scallop.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
      scallop.setImageResource(R.drawable.ic_zo_scallop);
      scallop.setImageTintList(ColorStateList.valueOf(fillColor));
      avatarWrap.addView(scallop);
    }

    TextView initialsTv = new TextView(context);
    initialsTv.setLayoutParams(
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    initialsTv.setGravity(Gravity.CENTER);
    initialsTv.setText(entry.initials);
    initialsTv.setTextColor(inkColor);
    initialsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
    initialsTv.setTypeface(Typeface.DEFAULT_BOLD);
    avatarWrap.addView(initialsTv);

    if (entry.speedDigit >= 2 && entry.speedDigit <= 9) {
      int badgePx = ZeroOneStyleEngine.dpInt(context, 20f);
      TextView badge = new TextView(context);
      FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(badgePx, badgePx);
      badgeLp.gravity = Gravity.BOTTOM | Gravity.END;
      badge.setLayoutParams(badgeLp);
      badge.setGravity(Gravity.CENTER);
      badge.setText(String.valueOf(entry.speedDigit));
      badge.setTextColor(ZeroOneStyleEngine.getTextPrimary(context));
      badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
      badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
      badge.setBackground(ZeroOneStyleEngine.createSpeedBadgeBackground(context));
      avatarWrap.addView(badge);
    }

    TextView nameTv = new TextView(context);
    LinearLayout.LayoutParams nameLp =
        new LinearLayout.LayoutParams(
            ZeroOneStyleEngine.dpInt(context, 66f), ViewGroup.LayoutParams.WRAP_CONTENT);
    nameLp.topMargin = ZeroOneStyleEngine.dpInt(context, 5f);
    nameTv.setLayoutParams(nameLp);
    nameTv.setGravity(Gravity.CENTER);
    nameTv.setMaxLines(1);
    nameTv.setEllipsize(TextUtils.TruncateAt.END);
    nameTv.setText(entry.firstName);
    nameTv.setTextColor(ZeroOneStyleEngine.getTextPrimary(context));
    nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);

    root.addView(avatarWrap);
    root.addView(nameTv);

    root.setOnClickListener(
        v -> {
          ZeroOneStyleEngine.animateSpringBounce(v);
          CallIntentBuilder builder =
              new CallIntentBuilder(entry.number, CallInitiationType.Type.SPEED_DIAL);
          PreCall.start(context, builder);
        });
    root.setOnLongClickListener(
        v -> {
          int slot = entry.speedDigit >= 2 ? entry.speedDigit : findFirstEmptySlot(context);
          showEditSlotDialog(context, slot, onRefreshRequested);
          return true;
        });

    return root;
  }

  @NonNull
  private static View buildAddVipTile(
      @NonNull Context context, boolean soft, @NonNull Runnable onRefreshRequested) {
    LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    LinearLayout.LayoutParams rootLp =
        new LinearLayout.LayoutParams(
            ZeroOneStyleEngine.dpInt(context, 68f), ViewGroup.LayoutParams.WRAP_CONTENT);
    root.setLayoutParams(rootLp);
    root.setClickable(true);
    root.setFocusable(true);

    int sizePx = ZeroOneStyleEngine.dpInt(context, 56f);
    FrameLayout avatarWrap = new FrameLayout(context);
    avatarWrap.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));

    if (soft) {
      View squircle = new View(context);
      squircle.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
      squircle.setBackground(
          ZeroOneStyleEngine.createTintedActionTileBackground(
              context, ZeroOneStyleEngine.getSurfaceMid(context), 20f));
      avatarWrap.addView(squircle);
    } else {
      ImageView scallop = new ImageView(context);
      scallop.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
      scallop.setImageResource(R.drawable.ic_zo_scallop);
      scallop.setImageTintList(ColorStateList.valueOf(ZeroOneStyleEngine.getSurfaceMid(context)));
      avatarWrap.addView(scallop);
    }

    TextView plusTv = new TextView(context);
    plusTv.setLayoutParams(
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    plusTv.setGravity(Gravity.CENTER);
    plusTv.setText("+");
    plusTv.setTextColor(ZeroOneStyleEngine.getPrimary(context));
    plusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
    plusTv.setTypeface(Typeface.DEFAULT_BOLD);
    avatarWrap.addView(plusTv);

    TextView labelTv = new TextView(context);
    LinearLayout.LayoutParams nameLp =
        new LinearLayout.LayoutParams(
            ZeroOneStyleEngine.dpInt(context, 66f), ViewGroup.LayoutParams.WRAP_CONTENT);
    nameLp.topMargin = ZeroOneStyleEngine.dpInt(context, 5f);
    labelTv.setLayoutParams(nameLp);
    labelTv.setGravity(Gravity.CENTER);
    labelTv.setMaxLines(1);
    labelTv.setEllipsize(TextUtils.TruncateAt.END);
    labelTv.setText(R.string.zo_vip_add_label);
    labelTv.setTextColor(ZeroOneStyleEngine.getTextSecondary(context));
    labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);

    root.addView(avatarWrap);
    root.addView(labelTv);
    root.setOnClickListener(
        v -> {
          ZeroOneStyleEngine.animateSpringBounce(v);
          showSpeedDialSlotPicker(context, onRefreshRequested);
        });
    return root;
  }

  public static void showSpeedDialSlotPicker(
      @NonNull Context context, @NonNull Runnable onRefreshRequested) {
    String[] items = new String[8];
    for (int i = 0; i < 8; i++) {
      int digit = i + 2;
      String current = ZeroOneDialerPrefs.getSpeedDialNumber(context, digit);
      String summary;
      if (TextUtils.isEmpty(current)) {
        summary = context.getString(R.string.zo_speed_dial_empty);
      } else {
        String name = ZeroOneCallBlocker.lookupDisplayName(context, current);
        summary = TextUtils.isEmpty(name) ? current : name + " · " + current;
      }
      items[i] = context.getString(R.string.zo_speed_dial_key_label, digit, summary);
    }
    new AlertDialog.Builder(context)
        .setTitle(R.string.zo_vip_slot_picker_title)
        .setItems(items, (dialog, which) -> showEditSlotDialog(context, which + 2, onRefreshRequested))
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private static void showEditSlotDialog(
      @NonNull Context context, int digit, @NonNull Runnable onRefreshRequested) {
    EditText input = new EditText(context);
    input.setInputType(InputType.TYPE_CLASS_PHONE);
    input.setHint(R.string.zo_speed_dial_edit_hint);
    String current = ZeroOneDialerPrefs.getSpeedDialNumber(context, digit);
    if (!TextUtils.isEmpty(current)) {
      input.setText(current);
      input.setSelection(current.length());
    }
    int pad = ZeroOneStyleEngine.dpInt(context, 20f);
    FrameLayout wrapper = new FrameLayout(context);
    wrapper.setPadding(pad, ZeroOneStyleEngine.dpInt(context, 8f), pad, 0);
    wrapper.addView(input);

    new AlertDialog.Builder(context)
        .setTitle(context.getString(R.string.zo_speed_dial_edit_title, digit))
        .setView(wrapper)
        .setPositiveButton(
            R.string.zo_save,
            (d, w) -> {
              ZeroOneDialerPrefs.setSpeedDialNumber(context, digit, input.getText().toString());
              onRefreshRequested.run();
            })
        .setNeutralButton(
            R.string.zo_clear,
            (d, w) -> {
              ZeroOneDialerPrefs.setSpeedDialNumber(context, digit, null);
              onRefreshRequested.run();
            })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private static int findFirstEmptySlot(@NonNull Context context) {
    for (int d = 2; d <= 9; d++) {
      if (TextUtils.isEmpty(ZeroOneDialerPrefs.getSpeedDialNumber(context, d))) {
        return d;
      }
    }
    return 2;
  }

  @ColorInt
  private static int toneFill(@NonNull Context ctx, int idx) {
    if (idx == 1) return ZeroOneStyleEngine.getSecondaryContainer(ctx);
    if (idx == 2) return ZeroOneStyleEngine.getTertiaryContainer(ctx);
    return ZeroOneStyleEngine.getPrimaryContainer(ctx);
  }

  @ColorInt
  private static int toneInk(@NonNull Context ctx, int idx) {
    if (idx == 1) return ZeroOneStyleEngine.getOnSecondaryContainer(ctx);
    if (idx == 2) return ZeroOneStyleEngine.getOnTertiaryContainer(ctx);
    return ZeroOneStyleEngine.getOnPrimaryContainer(ctx);
  }
}
