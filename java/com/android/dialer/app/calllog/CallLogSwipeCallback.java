/*
 * SPDX-FileCopyrightText: 2026 ZeroOne OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.dialer.app.calllog;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.android.dialer.R;
import com.android.dialer.zeroone.ZeroOneStyleEngine;

/**
 * Swipes on a call in the call history: right deletes it, left writes a message to its number.
 *
 * <p>Only the card of the call moves, not the day heading above it. The color and the icon behind
 * the card show what will happen, and a tick is felt where letting go does it.
 */
abstract class CallLogSwipeCallback extends ItemTouchHelper.SimpleCallback {

  /** Part of the width after which letting go counts as a swipe. A fling needs less. */
  private static final float THRESHOLD = 0.3f;

  private static final float ICON_SIZE_DP = 24f;
  private static final float ICON_MARGIN_DP = 22f;

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF area = new RectF();
  private boolean pastThreshold;

  CallLogSwipeCallback() {
    super(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT);
  }

  /** Whether calls can be swiped at all right now. */
  abstract boolean isSwipeEnabled();

  abstract void onDelete(@NonNull CallLogListItemViewHolder call);

  abstract void onMessage(@NonNull CallLogListItemViewHolder call);

  @Override
  public int getSwipeDirs(
      @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
    if (!isSwipeEnabled() || !(holder instanceof CallLogListItemViewHolder)) {
      return 0;
    }
    CallLogListItemViewHolder call = (CallLogListItemViewHolder) holder;
    int directions = 0;
    if (call.callIds != null && call.callIds.length > 0) {
      directions |= ItemTouchHelper.RIGHT;
    }
    if (!TextUtils.isEmpty(call.number)) {
      directions |= ItemTouchHelper.LEFT;
    }
    return directions;
  }

  @Override
  public boolean onMove(
      @NonNull RecyclerView recyclerView,
      @NonNull RecyclerView.ViewHolder holder,
      @NonNull RecyclerView.ViewHolder target) {
    return false;
  }

  @Override
  public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder holder) {
    return THRESHOLD;
  }

  @Override
  public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
    if (!(holder instanceof CallLogListItemViewHolder)) {
      return;
    }
    if (direction == ItemTouchHelper.RIGHT) {
      onDelete((CallLogListItemViewHolder) holder);
    } else {
      onMessage((CallLogListItemViewHolder) holder);
    }
  }

  @Override
  public void onSelectedChanged(RecyclerView.ViewHolder holder, int actionState) {
    pastThreshold = false;
    if (holder != null) {
      getDefaultUIUtil().onSelected(cardOf(holder));
    }
  }

  @Override
  public void clearView(
      @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
    getDefaultUIUtil().clearView(cardOf(holder));
  }

  @Override
  public void onChildDraw(
      @NonNull Canvas canvas,
      @NonNull RecyclerView recyclerView,
      @NonNull RecyclerView.ViewHolder holder,
      float dX,
      float dY,
      int actionState,
      boolean isCurrentlyActive) {
    View card = cardOf(holder);
    if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0) {
      boolean past = Math.abs(dX) >= recyclerView.getWidth() * THRESHOLD;
      if (isCurrentlyActive && past != pastThreshold) {
        recyclerView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
      }
      pastThreshold = past;
      drawAction(canvas, holder.itemView, card, dX, past || !isCurrentlyActive);
    }
    getDefaultUIUtil()
        .onDraw(canvas, recyclerView, card, dX, dY, actionState, isCurrentlyActive);
  }

  private void drawAction(Canvas canvas, View item, View card, float dX, boolean armed) {
    Context context = item.getContext();
    boolean delete = dX > 0;
    int left = item.getLeft() + card.getLeft();
    int right = item.getLeft() + card.getRight();
    int top = Math.round(item.getY()) + card.getTop();
    int bottom = Math.round(item.getY()) + card.getBottom();

    // Reaches under the card, so that no gap shows at its rounded corners
    float radius = ZeroOneStyleEngine.dp(context, 22f);
    if (delete) {
      area.set(left, top, Math.min(right, left + dX + radius * 2f), bottom);
    } else {
      area.set(Math.max(left, right + dX - radius * 2f), top, right, bottom);
    }
    paint.setColor(
        delete
            ? ZeroOneStyleEngine.getDangerContainer(context)
            : ZeroOneStyleEngine.getPrimaryContainer(context));
    canvas.drawRoundRect(area, radius, radius, paint);

    Drawable icon =
        AppCompatResources.getDrawable(
            context,
            delete
                ? R.drawable.quantum_ic_delete_vd_theme_24
                : R.drawable.quantum_ic_message_vd_theme_24);
    if (icon == null) {
      return;
    }
    float size = ZeroOneStyleEngine.dp(context, ICON_SIZE_DP) * (armed ? 1.15f : 0.9f);
    float margin = ZeroOneStyleEngine.dp(context, ICON_MARGIN_DP);
    float half = ZeroOneStyleEngine.dp(context, ICON_SIZE_DP) / 2f;
    float cx = delete ? left + margin + half : right - margin - half;
    float cy = (top + bottom) / 2f;
    icon = icon.mutate();
    icon.setTint(
        delete
            ? ZeroOneStyleEngine.getDanger(context)
            : ZeroOneStyleEngine.getOnPrimaryContainer(context));
    icon.setBounds(
        Math.round(cx - size / 2f),
        Math.round(cy - size / 2f),
        Math.round(cx + size / 2f),
        Math.round(cy + size / 2f));
    canvas.save();
    // The icon comes into view with the card, it is never drawn on top of it
    canvas.clipRect(delete ? left : right + dX, top, delete ? left + dX : right, bottom);
    icon.draw(canvas);
    canvas.restore();
  }

  private static View cardOf(@NonNull RecyclerView.ViewHolder holder) {
    return holder instanceof CallLogListItemViewHolder
        ? ((CallLogListItemViewHolder) holder).callLogEntryView
        : holder.itemView;
  }
}
