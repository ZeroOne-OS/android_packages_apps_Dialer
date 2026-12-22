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

package com.android.dialer.main.impl.toolbar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.android.dialer.R;
import com.android.dialer.common.Assert;
import com.android.dialer.common.LogUtil;
import com.android.dialer.util.ViewUtil;
import com.android.dialer.zeroone.ZeroOneStyleEngine;

import java.util.Optional;

/** Toolbar for {@link com.android.dialer.main.impl.MainActivity}. */
public final class MainToolbar extends Toolbar implements PopupMenu.OnMenuItemClickListener {

  private static final int SLIDE_DURATION = 300;
  private static final AccelerateDecelerateInterpolator SLIDE_INTERPOLATOR =
      new AccelerateDecelerateInterpolator();

  private SearchBarView searchBar;
  private SearchBarListener listener;
  private MainToolbarMenu overflowMenu;
  private boolean hasGlobalLayoutListener;
  private boolean slidUp;
  @Nullable private View slidContainer;
  @Nullable private View zoHeaderRow;
  @Nullable private TextView zoHeaderTitle;
  @Nullable private View zoShieldPill;
  @Nullable private ImageView zoShieldPillIcon;
  @Nullable private TextView zoShieldPillText;
  @Nullable private ImageButton zoHeaderSearch;
  @Nullable private ImageButton zoHeaderMenu;
  @Nullable private View zoSearchFrame;

  public MainToolbar(Context context, AttributeSet attrs) {
    super(context, attrs);
  }

  @Override
  protected void onFinishInflate() {
    super.onFinishInflate();
    ImageButton optionsMenuButton = findViewById(R.id.main_options_menu_button);
    overflowMenu = new MainToolbarMenu(getContext(), optionsMenuButton);
    overflowMenu.inflate(R.menu.main_menu);
    overflowMenu.setOnMenuItemClickListener(this);
    optionsMenuButton.setOnClickListener(v -> overflowMenu.show());
    optionsMenuButton.setOnTouchListener(overflowMenu.getDragToOpenListener());

    searchBar = findViewById(R.id.search_view_container);
    zoHeaderRow = findViewById(R.id.zo_header_row);
    zoHeaderTitle = findViewById(R.id.zo_header_title);
    zoShieldPill = findViewById(R.id.zo_shield_pill);
    zoShieldPillIcon = findViewById(R.id.zo_shield_pill_icon);
    zoShieldPillText = findViewById(R.id.zo_shield_pill_text);
    zoHeaderMenu = optionsMenuButton;
    zoHeaderSearch = findViewById(R.id.zo_header_search);
    zoSearchFrame = findViewById(R.id.zo_search_frame);
    if (zoHeaderSearch != null) {
      zoHeaderSearch.setOnClickListener(v -> listener.onSearchBarClicked());
    }
    applyZeroOneStyle();
  }

  public void applyZeroOneStyle() {
    Context ctx = getContext();
    boolean soft = ZeroOneStyleEngine.isSoftDepth(ctx);
    if (zoHeaderTitle != null) {
      zoHeaderTitle.setTextColor(ZeroOneStyleEngine.getTextPrimary(ctx));
    }
    if (zoShieldPill != null) {
      // Primary container, like every other accent pill; tertiary is kept for avatars/badges.
      int onAccent = ZeroOneStyleEngine.getOnPrimaryContainer(ctx);
      zoShieldPill.setBackground(
          ZeroOneStyleEngine.createHeaderPillBackground(ctx, /* accent= */ true));
      zoShieldPill.setElevation(ZeroOneStyleEngine.dp(ctx, soft ? 3f : 0f));
      if (zoShieldPillIcon != null) {
        zoShieldPillIcon.setImageTintList(ColorStateList.valueOf(onAccent));
      }
      if (zoShieldPillText != null) {
        zoShieldPillText.setTextColor(onAccent);
      }
    }
    styleHeaderButton(zoHeaderSearch, soft);
    styleHeaderButton(zoHeaderMenu, soft);
    if (searchBar != null) {
      searchBar.applyZeroOneStyle();
    }
  }

  public void setHeaderTitle(@StringRes int titleRes) {
    if (zoHeaderTitle != null) {
      zoHeaderTitle.setText(titleRes);
    }
  }

  public void setOnShieldClickListener(@Nullable OnClickListener clickListener) {
    if (zoShieldPill != null) {
      zoShieldPill.setOnClickListener(clickListener);
    }
  }

  private void styleHeaderButton(@Nullable ImageButton button, boolean soft) {
    if (button == null) {
      return;
    }
    Context ctx = getContext();
    button.setImageTintList(ColorStateList.valueOf(ZeroOneStyleEngine.getTextPrimary(ctx)));
    button.setBackground(ZeroOneStyleEngine.createHeaderPillBackground(ctx, /* accent= */ false));
    button.setElevation(ZeroOneStyleEngine.dp(ctx, soft ? 3f : 0f));
  }

  /** The header with the title, or the search field in its place. */
  private void showSearchField(boolean show) {
    if (zoHeaderRow != null) {
      zoHeaderRow.setVisibility(show ? View.GONE : View.VISIBLE);
    }
    if (zoSearchFrame != null) {
      zoSearchFrame.setVisibility(show ? View.VISIBLE : View.GONE);
    }
  }

  @Override
  public boolean onMenuItemClick(MenuItem menuItem) {
    return listener.onMenuItemClicked(menuItem);
  }

  public void setSearchBarListener(@NonNull SearchBarListener listener) {
    this.listener = Assert.isNotNull(listener);
    searchBar.setSearchBarListener(listener);
  }

  /** Slides the toolbar up and off the screen. */
  public void slideUp(boolean animate, View container) {
    if (hasGlobalLayoutListener) {
      // Return early since we've already scheduled the toolbar to slide up
      return;
    }

    if (getHeight() == 0) {
      hasGlobalLayoutListener = true;
      ViewUtil.doOnGlobalLayout(
          this,
          view -> {
            hasGlobalLayoutListener = false;
            slideUp(animate, container);
          });
      return;
    }

    if (isSlideUp()) {
      LogUtil.e("MainToolbar.slideDown", "Already slide up.");
      return;
    }

    slidUp = true;
    slidContainer = container;
    animate()
        .translationY(-getHeight())
        .setDuration(animate ? SLIDE_DURATION : 0)
        .setInterpolator(SLIDE_INTERPOLATOR)
        .start();
    container
        .animate()
        .translationY(-getHeight())
        .setDuration(animate ? SLIDE_DURATION : 0)
        .setInterpolator(SLIDE_INTERPOLATOR)
        .start();
  }

  /** Slides the toolbar down and back onto the screen. */
  public void slideDown(boolean animate, View container) {
    if (!slidUp && getTranslationY() == 0) {
      LogUtil.e("MainToolbar.slideDown", "Already slide down.");
      return;
    }
    slidUp = false;
    slidContainer = null;
    animate()
        .translationY(0)
        .setDuration(animate ? SLIDE_DURATION : 0)
        .setInterpolator(SLIDE_INTERPOLATOR)
        .start();
    container
        .animate()
        .translationY(0)
        .setDuration(animate ? SLIDE_DURATION : 0)
        .setInterpolator(SLIDE_INTERPOLATOR)
        .start();
  }

  /** @see SearchBarView#collapse(boolean) */
  public void collapse(boolean animate) {
    // The field leaves at once, so there is nothing to animate back to
    searchBar.collapse(/* animate= */ false);
    showSearchField(false);
  }

  /** @see SearchBarView#expand(boolean, Optional, boolean) */
  public void expand(boolean animate, Optional<String> text, boolean requestFocus) {
    showSearchField(true);
    searchBar.expand(animate, text, requestFocus);
    if (slidUp) {
      ViewUtil.doOnGlobalLayout(
          this,
          view -> {
            if (slidUp && getHeight() > 0) {
              animate().cancel();
              setTranslationY(-getHeight());
              if (slidContainer != null) {
                slidContainer.animate().cancel();
                slidContainer.setTranslationY(-getHeight());
              }
            }
          });
    }
  }

  public boolean isSlideUp() {
    return slidUp || (getHeight() != 0 && getTranslationY() == -getHeight());
  }

  public boolean isExpanded() {
    return searchBar.isExpanded();
  }

  public String getQuery() {
    return searchBar.getQuery();
  }

  public void transferQueryFromDialpad(String query) {
    searchBar.setQueryWithoutUpdate(query);
  }

  public void hideKeyboard() {
    searchBar.hideKeyboard();
  }

  public void showKeyboard() {
    searchBar.showKeyboard();
  }

  public MainToolbarMenu getOverflowMenu() {
    return overflowMenu;
  }

  public void setHint(@StringRes int hint) {
    searchBar.setHint(hint);
  }

  public void showClearFrequents(boolean show) {
    overflowMenu.showClearFrequents(show);
  }

  public void maybeShowSimulator(AppCompatActivity appCompatActivity) {
    overflowMenu.maybeShowSimulator(appCompatActivity);
  }
}
