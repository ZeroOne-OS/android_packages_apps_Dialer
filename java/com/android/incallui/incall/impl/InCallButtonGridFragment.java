/*
 * Copyright (C) 2016 The Android Open Source Project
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
 * limitations under the License.
 */

package com.android.incallui.incall.impl;

import android.os.Bundle;
import android.util.ArraySet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.android.dialer.R;
import com.android.dialer.common.Assert;
import com.android.dialer.common.FragmentUtils;
import com.android.incallui.incall.protocol.InCallButtonIds;

import java.util.List;
import java.util.Set;

/** Fragment for the in call buttons (mute, speaker, ect.). */
public class InCallButtonGridFragment extends Fragment {

  private static final int BUTTON_COUNT = 6;
  /** The buttons that are always there. The others are behind More. */
  private static final int PRIMARY_COUNT = 3;

  /** While one of these can be used there is a second call or a conference to deal with. */
  private static final int[] SECOND_CALL_BUTTONS = {
    InCallButtonIds.BUTTON_MERGE,
    InCallButtonIds.BUTTON_SWAP,
    InCallButtonIds.BUTTON_SWITCH_TO_SECONDARY,
    InCallButtonIds.BUTTON_MANAGE_VOICE_CONFERENCE,
  };

  private static final String KEY_EXPANDED = "expanded";

  private final CheckableLabeledButton[] buttons = new CheckableLabeledButton[BUTTON_COUNT];
  private CheckableLabeledButton moreButton;
  private CheckableLabeledButton noteButton;
  private boolean expanded;
  private boolean hadSecondCall;
  private OnButtonGridCreatedListener buttonGridListener;

  public static Fragment newInstance() {
    return new InCallButtonGridFragment();
  }

  @Override
  public void onCreate(@Nullable Bundle bundle) {
    super.onCreate(bundle);
    buttonGridListener = FragmentUtils.getParent(this, OnButtonGridCreatedListener.class);
    Assert.isNotNull(buttonGridListener);
  }

  @Nullable
  @Override
  public View onCreateView(
      LayoutInflater inflater, @Nullable ViewGroup parent, @Nullable Bundle bundle) {
    View view = inflater.inflate(R.layout.incall_button_grid, parent, false);

    buttons[0] = ((CheckableLabeledButton) view.findViewById(R.id.incall_first_button));
    buttons[1] = ((CheckableLabeledButton) view.findViewById(R.id.incall_second_button));
    buttons[2] = ((CheckableLabeledButton) view.findViewById(R.id.incall_third_button));
    buttons[3] = ((CheckableLabeledButton) view.findViewById(R.id.incall_fourth_button));
    buttons[4] = ((CheckableLabeledButton) view.findViewById(R.id.incall_fifth_button));
    buttons[5] = ((CheckableLabeledButton) view.findViewById(R.id.incall_sixth_button));

    moreButton = view.findViewById(R.id.zo_incall_more_button);
    noteButton = view.findViewById(R.id.zo_incall_note_button);
    if (bundle != null) {
      expanded = bundle.getBoolean(KEY_EXPANDED);
    }
    moreButton.setOnClickListener(
        v -> {
          expanded = !expanded;
          applyExpanded();
          buttonGridListener.onButtonGridExpanded();
        });
    noteButton.setOnClickListener(v -> buttonGridListener.onNoteButtonClicked(v));
    applyExpanded();
    return view;
  }

  @Override
  public void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putBoolean(KEY_EXPANDED, expanded);
  }

  /** Whether the second row, behind More, is shown. */
  public boolean isExpanded() {
    return expanded;
  }

  private void applyExpanded() {
    moreButton.setChecked(expanded);
    for (int i = PRIMARY_COUNT; i < BUTTON_COUNT; i++) {
      // Its place stays free while the button isn't offered, so that the others don't move
      boolean used = Boolean.TRUE.equals(buttons[i].getTag());
      buttons[i].setVisibility(!expanded ? View.GONE : used ? View.VISIBLE : View.INVISIBLE);
    }
    noteButton.setVisibility(expanded ? View.VISIBLE : View.GONE);
  }

  @Override
  public void onViewCreated(View view, @Nullable Bundle bundle) {
    super.onViewCreated(view, bundle);
    buttonGridListener.onButtonGridCreated(this);
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    buttonGridListener.onButtonGridDestroyed();
  }

  public void onInCallScreenDialpadVisibilityChange(boolean isShowing) {
    int importance =
        isShowing
            ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
    for (CheckableLabeledButton button : buttons) {
      button.setImportantForAccessibility(importance);
    }
    moreButton.setImportantForAccessibility(importance);
    noteButton.setImportantForAccessibility(importance);
  }

  public int updateButtonStates(
      List<ButtonController> buttonControllers,
      @Nullable ButtonChooser buttonChooser,
      int voiceNetworkType,
      int phoneType) {
    Set<Integer> allowedButtons = new ArraySet<>();
    Set<Integer> disabledButtons = new ArraySet<>();
    for (ButtonController controller : buttonControllers) {
      if (controller.isAllowed()) {
        allowedButtons.add(controller.getInCallButtonId());
        if (!controller.isEnabled()) {
          disabledButtons.add(controller.getInCallButtonId());
        }
      }
    }

    for (ButtonController controller : buttonControllers) {
      controller.setButton(null);
    }

    if (buttonChooser == null) {
      buttonChooser =
          ButtonChooserFactory.newButtonChooser(voiceNetworkType, false /* isWiFi */, phoneType);
    }

    if (getResources().getInteger(R.integer.incall_num_rows) == 0) {
      return 0;
    }

    boolean hasSecondCall = false;
    for (int id : SECOND_CALL_BUTTONS) {
      hasSecondCall |= allowedButtons.contains(id);
    }
    if (hasSecondCall != hadSecondCall) {
      // Merging and changing over are the point of the screen now
      hadSecondCall = hasSecondCall;
      expanded = hasSecondCall;
    }

    List<Integer> buttonsToPlace =
        buttonChooser.getButtonPlacement(BUTTON_COUNT, allowedButtons, disabledButtons);

    for (int i = 0; i < BUTTON_COUNT; ++i) {
      boolean used = i < buttonsToPlace.size();
      buttons[i].setTag(used);
      if (!used) {
        buttons[i].setVisibility(View.INVISIBLE);
        continue;
      }
      @InCallButtonIds int button = buttonsToPlace.get(i);
      buttonGridListener.getButtonController(button).setButton(buttons[i]);
    }
    applyExpanded();

    return BUTTON_COUNT;
  }

  /** Interface to let the listener know the status of the button grid. */
  public interface OnButtonGridCreatedListener {
    void onButtonGridCreated(InCallButtonGridFragment inCallButtonGridFragment);
    void onButtonGridDestroyed();

    /** The second row was opened or closed with More. */
    void onButtonGridExpanded();

    void onNoteButtonClicked(View button);

    ButtonController getButtonController(@InCallButtonIds int id);
  }
}
