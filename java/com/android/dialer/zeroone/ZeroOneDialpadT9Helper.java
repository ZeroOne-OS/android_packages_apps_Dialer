/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.zeroone;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.dialer.R;
import com.android.dialer.util.PermissionsUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Populates the horizontal Speed Dial & Live T9 Contact Match pill bar at the top
 * of the ZeroOne Phone 2.0 floating dialpad sheet.
 */
public final class ZeroOneDialpadT9Helper {

  public static final class T9Match {
    public final String name;
    public final String initials;
    public final String subtitle;
    public final String number;

    public T9Match(String name, String initials, String subtitle, String number) {
      this.name = name;
      this.initials = initials;
      this.subtitle = subtitle;
      this.number = number;
    }
  }

  public interface OnMatchCallListener {
    void onCallNumber(@NonNull String number);
  }

  private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
  private static final AtomicInteger REQUEST_SEQ = new AtomicInteger(0);

  private ZeroOneDialpadT9Helper() {}

  public static void updateBar(
      @NonNull Context context,
      @NonNull LinearLayout container,
      @Nullable String rawQuery,
      @NonNull OnMatchCallListener callListener) {
    final int seq = REQUEST_SEQ.incrementAndGet();
    final String query = rawQuery == null ? "" : rawQuery.trim();
    final String digitsOnly = query.replaceAll("\\D", "");

    if (TextUtils.isEmpty(digitsOnly)) {
      // Show Speed Dial / VIP pills immediately from cache, then refresh async if needed
      List<ZeroOneVipSpeedDialHelper.VipEntry> cached = ZeroOneVipSpeedDialHelper.getCachedEntries();
      if (!cached.isEmpty()) {
        renderVipPills(context, container, cached, callListener);
      }
      ZeroOneVipSpeedDialHelper.loadAsync(
          context,
          entries -> {
            if (seq != REQUEST_SEQ.get()) {
              return;
            }
            renderVipPills(context, container, entries, callListener);
          });
      return;
    }

    final Context appCtx = context.getApplicationContext();
    new Thread(() -> {
      List<T9Match> matches = queryContactsT9(appCtx, digitsOnly);
      MAIN_HANDLER.post(() -> {
        if (seq != REQUEST_SEQ.get()) {
          return;
        }
        renderT9Pills(context, container, query, matches, callListener);
      });
    }, "zo-t9-match").start();
  }

  private static void renderVipPills(
      @NonNull Context context,
      @NonNull LinearLayout container,
      @NonNull List<ZeroOneVipSpeedDialHelper.VipEntry> entries,
      @NonNull OnMatchCallListener callListener) {
    container.removeAllViews();
    if (entries.isEmpty()) {
      container.setVisibility(View.GONE);
      return;
    }
    container.setVisibility(View.VISIBLE);
    for (ZeroOneVipSpeedDialHelper.VipEntry e : entries) {
      String sub =
          e.speedDigit >= 2
              ? context.getString(R.string.zo_vip_speed_label, e.speedDigit)
              : e.number;
      View pill = buildPill(context, e.initials, e.name, sub);
      pill.setOnClickListener(
          v -> {
            ZeroOneStyleEngine.animateSpringBounce(v);
            callListener.onCallNumber(e.number);
          });
      container.addView(pill);
    }
  }

  private static void renderT9Pills(
      @NonNull Context context,
      @NonNull LinearLayout container,
      @NonNull String rawQuery,
      @NonNull List<T9Match> matches,
      @NonNull OnMatchCallListener callListener) {
    container.removeAllViews();
    container.setVisibility(View.VISIBLE);
    if (!matches.isEmpty()) {
      for (T9Match m : matches) {
        View pill = buildPill(context, m.initials, m.name, m.subtitle);
        pill.setOnClickListener(
            v -> {
              ZeroOneStyleEngine.animateSpringBounce(v);
              callListener.onCallNumber(m.number);
            });
        container.addView(pill);
      }
      return;
    }

    // No match: offer 1-tap "+ New contact (digits)" and "Send SMS" pills
    View addPill =
        buildPill(
            context,
            "+",
            context.getString(R.string.zo_dialpad_new_contact, rawQuery),
            context.getString(R.string.zo_quick_save_contact));
    addPill.setOnClickListener(
        v -> {
          ZeroOneStyleEngine.animateSpringBounce(v);
          Intent intent = new Intent(ContactsContract.Intents.Insert.ACTION);
          intent.setType(ContactsContract.RawContacts.CONTENT_TYPE);
          intent.putExtra(ContactsContract.Intents.Insert.PHONE, rawQuery);
          try {
            context.startActivity(intent);
          } catch (Exception ignored) {
          }
        });
    container.addView(addPill);

    View smsPill =
        buildPill(
            context,
            "✉",
            context.getString(R.string.zo_quick_sms),
            rawQuery);
    smsPill.setOnClickListener(
        v -> {
          ZeroOneStyleEngine.animateSpringBounce(v);
          Intent smsIntent = new Intent(Intent.ACTION_VIEW, Uri.fromParts("sms", rawQuery, null));
          try {
            context.startActivity(smsIntent);
          } catch (Exception ignored) {
          }
        });
    container.addView(smsPill);
  }

  @NonNull
  private static View buildPill(
      @NonNull Context context,
      @NonNull String avatarText,
      @NonNull String title,
      @NonNull String subtitle) {
    LinearLayout pill = new LinearLayout(context);
    pill.setOrientation(LinearLayout.HORIZONTAL);
    pill.setGravity(Gravity.CENTER_VERTICAL);
    pill.setClickable(true);
    pill.setFocusable(true);
    pill.setBackground(ZeroOneStyleEngine.createT9PillBackground(context));
    pill.setPadding(
        ZeroOneStyleEngine.dpInt(context, 7f),
        ZeroOneStyleEngine.dpInt(context, 6f),
        ZeroOneStyleEngine.dpInt(context, 12f),
        ZeroOneStyleEngine.dpInt(context, 6f));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.setMarginEnd(ZeroOneStyleEngine.dpInt(context, 8f));
    pill.setLayoutParams(lp);

    int avSize = ZeroOneStyleEngine.dpInt(context, 28f);
    TextView av = new TextView(context);
    av.setLayoutParams(new LinearLayout.LayoutParams(avSize, avSize));
    av.setGravity(Gravity.CENTER);
    av.setText(avatarText);
    av.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
    av.setTypeface(Typeface.DEFAULT_BOLD);
    av.setTextColor(ZeroOneStyleEngine.getOnPrimaryContainer(context));
    av.setBackground(
        ZeroOneStyleEngine.createMiniBadgeBackground(
            context, ZeroOneStyleEngine.getPrimaryContainer(context)));

    LinearLayout textCol = new LinearLayout(context);
    textCol.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams colLp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    colLp.setMarginStart(ZeroOneStyleEngine.dpInt(context, 8f));
    textCol.setLayoutParams(colLp);

    TextView titleTv = new TextView(context);
    titleTv.setText(title);
    titleTv.setMaxLines(1);
    titleTv.setEllipsize(TextUtils.TruncateAt.END);
    titleTv.setMaxWidth(ZeroOneStyleEngine.dpInt(context, 150f));
    titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
    titleTv.setTypeface(Typeface.DEFAULT_BOLD);
    titleTv.setTextColor(ZeroOneStyleEngine.getTextPrimary(context));

    TextView subTv = new TextView(context);
    subTv.setText(subtitle);
    subTv.setMaxLines(1);
    subTv.setEllipsize(TextUtils.TruncateAt.END);
    subTv.setMaxWidth(ZeroOneStyleEngine.dpInt(context, 150f));
    subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
    subTv.setTypeface(Typeface.MONOSPACE);
    subTv.setTextColor(ZeroOneStyleEngine.getTextSecondary(context));

    textCol.addView(titleTv);
    textCol.addView(subTv);

    pill.addView(av);
    pill.addView(textCol);
    return pill;
  }

  @NonNull
  private static List<T9Match> queryContactsT9(
      @NonNull Context context, @NonNull String digitsOnly) {
    List<T9Match> out = new ArrayList<>();
    if (!PermissionsUtil.hasContactsReadPermissions(context) || TextUtils.isEmpty(digitsOnly)) {
      return out;
    }
    Set<String> seen = new HashSet<>();
    String[] projection = new String[] {
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    };
    try (Cursor c = context.getContentResolver().query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        projection,
        null,
        null,
        ContactsContract.CommonDataKinds.Phone.STARRED
            + " DESC, "
            + ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY
            + " ASC")) {
      if (c != null) {
        int scanned = 0;
        while (c.moveToNext() && out.size() < 8 && scanned < 600) {
          scanned++;
          String name = c.getString(0);
          String phone = c.getString(1);
          if (TextUtils.isEmpty(phone)) {
            continue;
          }
          String cleanPhone = phone.replaceAll("\\D", "");
          boolean matched = cleanPhone.contains(digitsOnly);
          if (!matched && !TextUtils.isEmpty(name)) {
            matched = toT9Digits(name).contains(digitsOnly);
          }
          if (!matched) {
            continue;
          }
          String key = cleanPhone + "|" + (name == null ? "" : name);
          if (seen.contains(key)) {
            continue;
          }
          seen.add(key);
          String label = TextUtils.isEmpty(name) ? phone : name;
          out.add(
              new T9Match(
                  label,
                  ZeroOneVipSpeedDialHelper.extractInitials(label),
                  phone,
                  phone));
        }
      }
    } catch (Exception ignored) {
    }
    return out;
  }

  @NonNull
  private static String toT9Digits(@NonNull String name) {
    String lower = name.toLowerCase(Locale.US);
    StringBuilder sb = new StringBuilder(lower.length());
    for (int i = 0; i < lower.length(); i++) {
      char ch = lower.charAt(i);
      if (ch >= 'a' && ch <= 'c') sb.append('2');
      else if (ch >= 'd' && ch <= 'f') sb.append('3');
      else if (ch >= 'g' && ch <= 'i') sb.append('4');
      else if (ch >= 'j' && ch <= 'l') sb.append('5');
      else if (ch >= 'm' && ch <= 'o') sb.append('6');
      else if (ch >= 'p' && ch <= 's') sb.append('7');
      else if (ch >= 't' && ch <= 'v') sb.append('8');
      else if (ch >= 'w' && ch <= 'z') sb.append('9');
    }
    return sb.toString();
  }
}
