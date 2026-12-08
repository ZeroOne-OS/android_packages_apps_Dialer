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

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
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

  public BottomNavBar(Context context, @Nullable AttributeSet attrs) {
    super(context, attrs);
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
   * Selects the tab next to the current one, in the order shown in the bar. The Vault item opens
   * another screen and hidden tabs (voicemail without a voicemail source) are skipped.
   *
   * @param direction +1 for the next tab, -1 for the previous one
   * @return whether the selected tab changed
   */
  public boolean selectAdjacentTab(int direction) {
    if (direction != 1 && direction != -1) {
      return false;
    }
    List<BottomNavItem> items = new ArrayList<>();
    List<Integer> tabs = new ArrayList<>();
    addIfShown(items, tabs, speedDial, TabIndex.SPEED_DIAL);
    addIfShown(items, tabs, callLog, TabIndex.CALL_LOG);
    addIfShown(items, tabs, contacts, TabIndex.CONTACTS);
    addIfShown(items, tabs, voicemail, TabIndex.VOICEMAIL);

    int current = tabs.indexOf(selectedTab);
    if (current < 0) {
      return false;
    }
    int target = current + direction;
    if (target < 0 || target >= tabs.size()) {
      return false;
    }
    ZeroOneStyleEngine.animateSpringBounce(items.get(target));
    selectTab(tabs.get(target));
    return true;
  }

  private static void addIfShown(
      List<BottomNavItem> items, List<Integer> tabs, @Nullable BottomNavItem item, int tab) {
    if (item != null && item.getVisibility() == View.VISIBLE) {
      items.add(item);
      tabs.add(tab);
    }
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
