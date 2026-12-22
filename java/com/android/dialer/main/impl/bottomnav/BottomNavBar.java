/*
 * Copyright (C) 2018 The Android Open Source Project
 * Copyright (C) 2023 The LineageOS Project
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
 * limitations under the License
 */

package com.android.dialer.main.impl.bottomnav;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

import androidx.annotation.IntDef;
import androidx.annotation.Nullable;

import com.android.dialer.R;
import com.android.dialer.common.Assert;
import com.android.dialer.common.LogUtil;
import com.android.dialer.main.impl.MainActivity;
import com.android.dialer.zeroone.ZeroOneStyleEngine;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.List;

/** Dialer Bottom Nav Bar for {@link MainActivity}. */
public final class BottomNavBar extends LinearLayout {

  /** Index for each tab in the bottom nav. */
  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    TabIndex.NONE,
    TabIndex.SPEED_DIAL,
    TabIndex.CALL_LOG,
    TabIndex.CONTACTS,
    TabIndex.VOICEMAIL,
  })
  public @interface TabIndex {
    int NONE = -1;
    int SPEED_DIAL = 0;
    int CALL_LOG = 1;
    int CONTACTS = 2;
    int VOICEMAIL = 3;
  }

  private final List<OnBottomNavTabSelectedListener> listeners = new ArrayList<>();

  private BottomNavItem speedDial;
  private BottomNavItem callLog;
  private BottomNavItem contacts;
  private BottomNavItem zoVault;
  private BottomNavItem voicemail;
  @Nullable private View.OnClickListener vaultClickListener;
  private @TabIndex int selectedTab;

  private final int touchSlop;
  @Nullable private VelocityTracker velocityTracker;
  private float downX;
  private float downY;
  private boolean swiping;
  /** The tab a swipe would select if it ended now. */
  private @TabIndex int swipeTarget;

  public BottomNavBar(Context context, @Nullable AttributeSet attrs) {
    super(context, attrs);
    touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
  }

  /**
   * Swiping along the bar moves the selection with the finger, and selects the tab it is on at the
   * end. The Vault opens a screen of its own and is skipped.
   */
  @Override
  public boolean onInterceptTouchEvent(MotionEvent ev) {
    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = ev.getX();
        downY = ev.getY();
        swiping = false;
        swipeTarget = selectedTab;
        startTracking(ev);
        return false;
      case MotionEvent.ACTION_MOVE:
        return maybeStartSwipe(ev);
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        stopTracking();
        return false;
      default:
        return false;
    }
  }

  @SuppressLint("ClickableViewAccessibility") // The tabs themselves are the buttons for this
  @Override
  public boolean onTouchEvent(MotionEvent ev) {
    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_MOVE:
        if (swiping || maybeStartSwipe(ev)) {
          track(ev);
          moveSelection(ev.getX() - downX, 0);
        }
        break;
      case MotionEvent.ACTION_UP:
        if (swiping) {
          track(ev);
          moveSelection(ev.getX() - downX, flingDirection());
          swiping = false;
          if (swipeTarget != selectedTab) {
            selectTab(swipeTarget);
          }
        }
        stopTracking();
        break;
      case MotionEvent.ACTION_CANCEL:
        if (swiping) {
          swiping = false;
          setSelected(itemFor(selectedTab));
        }
        stopTracking();
        break;
      default:
        break;
    }
    // Also between the tabs, so that nothing behind the bar is touched
    return true;
  }

  private boolean maybeStartSwipe(MotionEvent ev) {
    track(ev);
    float dx = Math.abs(ev.getX() - downX);
    if (dx <= touchSlop || dx < Math.abs(ev.getY() - downY)) {
      return false;
    }
    swiping = true;
    return true;
  }

  private void moveSelection(float dx, int fling) {
    List<Integer> tabs = shownTabs();
    int start = tabs.indexOf(selectedTab);
    if (start < 0 || tabs.size() < 2) {
      return;
    }
    float step = Math.abs(centerOf(tabs.get(1)) - centerOf(tabs.get(0))) * 0.7f;
    int steps = Math.round(dx / Math.max(1f, step));
    if (steps == 0) {
      steps = fling;
    }
    int target = tabs.get(Math.max(0, Math.min(tabs.size() - 1, start + steps)));
    if (target != swipeTarget) {
      swipeTarget = target;
      setSelected(itemFor(target));
      performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
  }

  /** The tabs that can be swiped to, from left to right on the screen. */
  private List<Integer> shownTabs() {
    List<Integer> tabs = new ArrayList<>();
    int[] all = {
      TabIndex.SPEED_DIAL, TabIndex.CALL_LOG, TabIndex.CONTACTS, TabIndex.VOICEMAIL
    };
    for (int tab : all) {
      if (itemFor(tab).getVisibility() == View.VISIBLE) {
        tabs.add(tab);
      }
    }
    tabs.sort((a, b) -> Float.compare(centerOf(a), centerOf(b)));
    return tabs;
  }

  private float centerOf(@TabIndex int tab) {
    View item = itemFor(tab);
    return (item.getLeft() + item.getRight()) / 2f;
  }

  private BottomNavItem itemFor(@TabIndex int tab) {
    switch (tab) {
      case TabIndex.CALL_LOG:
        return callLog;
      case TabIndex.CONTACTS:
        return contacts;
      case TabIndex.VOICEMAIL:
        return voicemail;
      default:
        return speedDial;
    }
  }

  private int flingDirection() {
    if (velocityTracker == null) {
      return 0;
    }
    velocityTracker.computeCurrentVelocity(1000);
    float velocity = velocityTracker.getXVelocity();
    float minimum = 300f * getResources().getDisplayMetrics().density;
    return Math.abs(velocity) < minimum ? 0 : (int) Math.signum(velocity);
  }

  private void startTracking(MotionEvent ev) {
    stopTracking();
    velocityTracker = VelocityTracker.obtain();
    velocityTracker.addMovement(ev);
  }

  private void track(MotionEvent ev) {
    if (velocityTracker != null) {
      velocityTracker.addMovement(ev);
    }
  }

  private void stopTracking() {
    if (velocityTracker != null) {
      velocityTracker.recycle();
      velocityTracker = null;
    }
  }

  @Override
  protected void onFinishInflate() {
    super.onFinishInflate();
    speedDial = findViewById(R.id.speed_dial_tab);
    callLog = findViewById(R.id.call_log_tab);
    contacts = findViewById(R.id.contacts_tab);
    zoVault = findViewById(R.id.zo_vault_tab);
    voicemail = findViewById(R.id.voicemail_tab);

    speedDial.setup(R.string.tab_title_speed_dial, R.drawable.quantum_ic_star_outline_vd_theme_24,
            R.drawable.quantum_ic_star_vd_theme_24);
    callLog.setup(R.string.zo_tab_recents, R.drawable.quantum_ic_access_time_vd_theme_24,
            R.drawable.quantum_ic_clock_filled_vd_theme_24);
    contacts.setup(R.string.tab_all_contacts, R.drawable.quantum_ic_people_outline_vd_theme_24,
            R.drawable.quantum_ic_people_vd_theme_24);
    if (zoVault != null) {
      zoVault.setup(R.string.zo_tab_vault, R.drawable.quantum_ic_mic_vd_theme_24,
              R.drawable.quantum_ic_mic_vd_theme_24);
      zoVault.setOnClickListener(v -> {
        ZeroOneStyleEngine.animateSpringBounce(zoVault);
        if (vaultClickListener != null) {
          vaultClickListener.onClick(v);
        }
      });
    }
    voicemail.setup(R.string.tab_title_voicemail, R.drawable.quantum_ic_voicemail_vd_theme_24,
            R.drawable.quantum_ic_voicemail_vd_theme_24);

    speedDial.setOnClickListener(v -> {
      ZeroOneStyleEngine.animateSpringBounce(speedDial);
      selectTab(TabIndex.SPEED_DIAL);
    });
    callLog.setOnClickListener(v -> {
      ZeroOneStyleEngine.animateSpringBounce(callLog);
      selectTab(TabIndex.CALL_LOG);
    });
    contacts.setOnClickListener(v -> {
      ZeroOneStyleEngine.animateSpringBounce(contacts);
      selectTab(TabIndex.CONTACTS);
    });
    voicemail.setOnClickListener(v -> {
      ZeroOneStyleEngine.animateSpringBounce(voicemail);
      selectTab(TabIndex.VOICEMAIL);
    });

    applyZeroOneStyle();
  }

  public void applyZeroOneStyle() {
    Context ctx = getContext();
    setBackground(ZeroOneStyleEngine.createFloatingNavBackground(ctx));
    setElevation(ZeroOneStyleEngine.dp(ctx, ZeroOneStyleEngine.isSoftDepth(ctx) ? 10f : 5f));
    if (speedDial != null) {
      speedDial.applyZeroOneStyle();
      callLog.applyZeroOneStyle();
      contacts.applyZeroOneStyle();
      if (zoVault != null) {
        zoVault.applyZeroOneStyle();
      }
      voicemail.applyZeroOneStyle();
    }
  }

  public void setOnVaultTabClickListener(@Nullable View.OnClickListener listener) {
    this.vaultClickListener = listener;
  }

  private void setSelected(View view) {
    speedDial.setSelected(view == speedDial);
    callLog.setSelected(view == callLog);
    contacts.setSelected(view == contacts);
    if (zoVault != null) {
      zoVault.setSelected(false);
    }
    voicemail.setSelected(view == voicemail);
  }

  /**
   * Select tab for uesr and non-user click.
   *
   * @param tab {@link TabIndex}
   */
  public void selectTab(@TabIndex int tab) {
    if (tab == TabIndex.SPEED_DIAL) {
      selectedTab = TabIndex.SPEED_DIAL;
      setSelected(speedDial);
    } else if (tab == TabIndex.CALL_LOG) {
      selectedTab = TabIndex.CALL_LOG;
      setSelected(callLog);
    } else if (tab == TabIndex.CONTACTS) {
      selectedTab = TabIndex.CONTACTS;
      setSelected(contacts);
    } else if (tab == TabIndex.VOICEMAIL) {
      selectedTab = TabIndex.VOICEMAIL;
      setSelected(voicemail);
    } else {
      throw new IllegalStateException("Invalid tab: " + tab);
    }

    updateListeners(selectedTab);
  }

  /**
   * Displays or hides the voicemail tab.
   *
   * <p>In the event that the voicemail tab was earlier visible but is now no longer visible, we
   * move to the speed dial tab.
   *
   * @param showTab whether to hide or show the voicemail
   */
  public void showVoicemail(boolean showTab) {
    LogUtil.i("OldMainActivityPeer.showVoicemail", "showing Tab:%b", showTab);
    int voicemailpreviousVisibility = voicemail.getVisibility();
    voicemail.setVisibility(showTab ? View.VISIBLE : View.GONE);
    int voicemailcurrentVisibility = voicemail.getVisibility();

    if (voicemailpreviousVisibility != voicemailcurrentVisibility
        && voicemailpreviousVisibility == View.VISIBLE
        && getSelectedTab() == TabIndex.VOICEMAIL) {
      LogUtil.i("OldMainActivityPeer.showVoicemail", "hid VM tab and moved to speed dial tab");
      selectTab(TabIndex.SPEED_DIAL);
    }
  }

  public void setNotificationCount(@TabIndex int tab, int count) {
    if (tab == TabIndex.SPEED_DIAL) {
      speedDial.setNotificationCount(count);
    } else if (tab == TabIndex.CALL_LOG) {
      callLog.setNotificationCount(count);
    } else if (tab == TabIndex.CONTACTS) {
      contacts.setNotificationCount(count);
    } else if (tab == TabIndex.VOICEMAIL) {
      voicemail.setNotificationCount(count);
    } else {
      throw new IllegalStateException("Invalid tab: " + tab);
    }
  }

  public void addOnTabSelectedListener(OnBottomNavTabSelectedListener listener) {
    listeners.add(listener);
  }

  private void updateListeners(@TabIndex int tabIndex) {
    for (OnBottomNavTabSelectedListener listener : listeners) {
      switch (tabIndex) {
        case TabIndex.SPEED_DIAL:
          listener.onSpeedDialSelected();
          break;
        case TabIndex.CALL_LOG:
          listener.onCallLogSelected();
          break;
        case TabIndex.CONTACTS:
          listener.onContactsSelected();
          break;
        case TabIndex.VOICEMAIL:
          listener.onVoicemailSelected();
          break;
        default:
          throw Assert.createIllegalStateFailException("Invalid tab: " + tabIndex);
      }
    }
  }

  @TabIndex
  public int getSelectedTab() {
    return selectedTab;
  }

  /** Listener for bottom nav tab's on click events. */
  public interface OnBottomNavTabSelectedListener {

    /** Speed dial tab was clicked. */
    void onSpeedDialSelected();

    /** Call Log tab was clicked. */
    void onCallLogSelected();

    /** Contacts tab was clicked. */
    void onContactsSelected();

    /** Voicemail tab was clicked. */
    void onVoicemailSelected();
  }
}
