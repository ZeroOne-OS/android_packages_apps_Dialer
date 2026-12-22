/*
 * Copyright (C) 2017 The Android Open Source Project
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

package com.android.dialer.main.impl;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.AttrRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.android.contacts.common.dialog.ClearFrequentsDialog;
import com.android.dialer.R;
import com.android.dialer.app.calllog.CallLogActivity;
import com.android.dialer.app.settings.DialerSettingsActivity;
import com.android.dialer.callintent.CallInitiationType;
import com.android.dialer.common.LogUtil;
import com.android.dialer.dialpadview.DialpadFragment;
import com.android.dialer.dialpadview.DialpadFragment.DialpadListener;
import com.android.dialer.dialpadview.DialpadFragment.OnDialpadQueryChangedListener;
import com.android.dialer.helplines.HelplineActivity;
import com.android.dialer.main.impl.bottomnav.BottomNavBar;
import com.android.dialer.main.impl.toolbar.MainToolbar;
import com.android.dialer.main.impl.toolbar.SearchBarListener;
import com.android.dialer.searchfragment.list.NewSearchFragment;
import com.android.dialer.searchfragment.list.NewSearchFragment.SearchFragmentListener;
import com.android.dialer.smartdial.util.SmartDialNameMatcher;
import com.android.dialer.util.DialerUtils;
import com.android.dialer.util.TransactionSafeActivity;
import com.android.dialer.zeroone.ZeroOneRecordingsActivity;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Search controller for handling all the logic related to entering and exiting the search UI.
 *
 * <p>Components modified are:
 *
 * <ul>
 *   <li>Bottom Nav Bar, completely hidden when in search ui.
 *   <li>FAB, hidden in search and with the dialpad.
 *   <li>Toolbar, expanded in search. It stays as it is with the dialpad.
 *   <li>Dialpad, shown through fab clicks and hidden by swiping it down or with back.
 * </ul>
 *
 * <p>The page above the dialpad stays in use. What is typed on the dialpad is searched for in a
 * list of its own, which covers the page while there is something to search for.
 *
 * @see #onBackPressed()
 */
public class MainSearchController implements SearchBarListener {

  private static final String KEY_IS_FAB_HIDDEN = "is_fab_hidden";
  private static final String KEY_IS_TOOLBAR_EXPANDED = "is_toolbar_expanded";
  private static final String KEY_IS_TOOLBAR_SLIDE_UP = "is_toolbar_slide_up";

  private static final String DIALPAD_FRAGMENT_TAG = "dialpad_fragment_tag";
  private static final String SEARCH_FRAGMENT_TAG = "search_fragment_tag";
  private static final String DIALPAD_MATCHES_TAG = "dialpad_matches_tag";

  private final TransactionSafeActivity activity;
  private final BottomNavBar bottomNav;
  private final FloatingActionButton fab;
  private final MainToolbar toolbar;

  /** View located underneath the toolbar that needs to animate with it. */
  private final View fragmentContainer;

  private final List<OnSearchShowListener> onSearchShowListenerList = new ArrayList<>();

  /**
   * True when an action happens that closes search (like leaving the app or placing a call). We
   * want to wait until onPause is called otherwise the transition will look extremely janky.
   */
  private boolean closeSearchOnPause;

  private boolean callPlacedFromSearch;
  private boolean requestingPermission;

  private DialpadFragment dialpadFragment;
  private NewSearchFragment searchFragment;
  /** People and actions for the number on the dialpad. */
  @Nullable private NewSearchFragment dialpadMatches;
  private boolean dialpadMatchesShown;

  private final ActivityResultLauncher<Intent> mVoiceSearchLauncher;

  public MainSearchController(
      TransactionSafeActivity activity,
      BottomNavBar bottomNav,
      FloatingActionButton fab,
      MainToolbar toolbar,
      View fragmentContainer) {
    this.activity = activity;
    this.bottomNav = bottomNav;
    this.fab = fab;
    this.toolbar = toolbar;
    this.fragmentContainer = fragmentContainer;

    dialpadFragment = (DialpadFragment) activity.getSupportFragmentManager()
            .findFragmentByTag(DIALPAD_FRAGMENT_TAG);
    searchFragment = (NewSearchFragment) activity.getSupportFragmentManager()
            .findFragmentByTag(SEARCH_FRAGMENT_TAG);
    dialpadMatches = (NewSearchFragment) activity.getSupportFragmentManager()
            .findFragmentByTag(DIALPAD_MATCHES_TAG);
    dialpadMatchesShown =
        dialpadMatches != null && dialpadMatches.isAdded() && !dialpadMatches.isHidden();

    mVoiceSearchLauncher = activity.registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
              onVoiceResults(result.getResultCode(), result.getData());
            });
  }

  /** Should be called if we're showing the dialpad because of a new ACTION_DIAL intent. */
  public void showDialpadFromNewIntent() {
    LogUtil.enterBlock("MainSearchController.showDialpadFromNewIntent");
    if (isDialpadVisible()) {
      // One scenario where this can happen is if the user has the dialpad open when the receive a
      // call and press add call in the in call ui which calls this method.
      LogUtil.i("MainSearchController.showDialpadFromNewIntent", "Dialpad is already visible.");

      // Mark started from new intent in case there is a phone number in the intent
      dialpadFragment.setStartedFromNewIntent(true);
      return;
    }
    showDialpad(/* animate=*/ false, /* fromNewIntent=*/ true);
  }

  /** Shows the dialpad, hides the FAB and slides the toolbar off screen. */
  public void showDialpad(boolean animate) {
    LogUtil.enterBlock("MainSearchController.showDialpad");
    showDialpad(animate, false);
  }

  /**
   * Shows what the number on the dialpad stands for, or the page again when nothing is typed.
   *
   * @param query what is typed; empty to show the page
   */
  private void showDialpadMatches(String query) {
    boolean show = !TextUtils.isEmpty(query);
    if (show) {
      boolean create = dialpadMatches == null;
      if (create) {
        dialpadMatches = NewSearchFragment.newInstance();
      }
      dialpadMatches.setRawNumber(query);
      dialpadMatches.setQuery(
          SmartDialNameMatcher.normalizeNumber(/* context = */ activity, query),
          CallInitiationType.Type.DIALPAD);
      if (create) {
        if (!activity.isSafeToCommitTransactions()) {
          dialpadMatches = null;
          return;
        }
        activity.getSupportFragmentManager()
            .beginTransaction()
            .add(R.id.search_fragment_container, dialpadMatches, DIALPAD_MATCHES_TAG)
            .commit();
        dialpadMatchesShown = true;
        return;
      }
    }
    if (dialpadMatches == null
        || show == dialpadMatchesShown
        || !activity.isSafeToCommitTransactions()) {
      return;
    }
    FragmentTransaction transaction = activity.getSupportFragmentManager().beginTransaction();
    if (show) {
      transaction.show(dialpadMatches);
    } else {
      transaction.hide(dialpadMatches);
    }
    transaction.commit();
    dialpadMatchesShown = show;
  }

  /** Ends the lists where the dialpad begins, so that their last rows can be reached. */
  private void keepListsClearOfDialpad(boolean shown) {
    if (!(fragmentContainer.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
      return;
    }
    ViewGroup.MarginLayoutParams params =
        (ViewGroup.MarginLayoutParams) fragmentContainer.getLayoutParams();
    int size = shown && dialpadFragment != null ? dialpadFragment.getCoveredSize() : 0;
    boolean landscape = size > 0 && dialpadFragment.isLandscape();
    int bottom = landscape ? 0 : size;
    int end = landscape ? size : 0;
    if (params.bottomMargin != bottom || params.getMarginEnd() != end) {
      params.bottomMargin = bottom;
      params.setMarginEnd(end);
      fragmentContainer.setLayoutParams(params);
    }
  }

  private void showDialpad(boolean animate, boolean fromNewIntent) {
    if (isDialpadVisible()) {
      LogUtil.e("MainSearchController.showDialpad", "Dialpad is already visible.");
      return;
    }

    if (isSearchVisible()) {
      // A new ACTION_DIAL intent while searching
      closeSearch(false);
    }
    fab.hide();
    hideBottomNav();

    activity.setTitle(R.string.dialpad_activity_title);

    if (dialpadFragment != null && dialpadFragment.isAdded() && !dialpadFragment.isHidden()) {
      // Still sliding away: turn it around, it isn't going to be told that it is shown again
      dialpadFragment.setStartedFromNewIntent(fromNewIntent);
      onDialpadShown();
      notifyListenersOnSearchOpen();
      return;
    }

    FragmentTransaction transaction = activity.getSupportFragmentManager().beginTransaction();

    if (dialpadFragment == null) {
      dialpadFragment = new DialpadFragment();
      dialpadFragment.setStartedFromNewIntent(fromNewIntent);
      transaction.add(R.id.dialpad_fragment_container, dialpadFragment, DIALPAD_FRAGMENT_TAG);
    } else {
      dialpadFragment.setStartedFromNewIntent(fromNewIntent);
      transaction.show(dialpadFragment);
    }
    transaction.commit();

    notifyListenersOnSearchOpen();
  }

  /**
   * Hides the dialpad, reveals the FAB and slides the toolbar back onto the screen.
   *
   * <p>This method intentionally "hides" and does not "remove" the dialpad in order to preserve its
   * state (i.e. we call {@link FragmentTransaction#hide(Fragment)} instead of {@link
   * FragmentTransaction#remove(Fragment)}.
   *
   * @see {@link #closeSearch(boolean)} to "remove" the dialpad.
   */
  private void hideDialpad(boolean animate) {
    LogUtil.enterBlock("MainSearchController.hideDialpad");
    if (dialpadFragment == null) {
      LogUtil.e("MainSearchController.hideDialpad", "Dialpad fragment is null.");
      return;
    }

    if (!dialpadFragment.isAdded()) {
      LogUtil.e("MainSearchController.hideDialpad", "Dialpad fragment is not added.");
      return;
    }

    if (dialpadFragment.isHidden()) {
      LogUtil.e("MainSearchController.hideDialpad", "Dialpad fragment is already hidden.");
      return;
    }

    if (!dialpadFragment.isDialpadSlideUp()) {
      LogUtil.e("MainSearchController.hideDialpad", "Dialpad fragment is already slide down.");
      return;
    }

    keepListsClearOfDialpad(false);
    showDialpadMatches("");
    fab.show();
    showBottomNav();
    activity.setTitle(R.string.main_activity_label);

    dialpadFragment.setAnimate(animate);
    dialpadFragment.slideDown(
        animate,
        () -> {
          if (activity.isSafeToCommitTransactions()
              && !(activity.isFinishing() || activity.isDestroyed())) {
            activity.getSupportFragmentManager().beginTransaction().hide(dialpadFragment).commit();
          }
        });
  }

  private void hideBottomNav() {
    bottomNav.setVisibility(View.GONE);
  }

  private void showBottomNav() {
    bottomNav.setVisibility(View.VISIBLE);
  }

  /** Should be called when {@link DialpadListener#onDialpadShown()} is called. */
  public void onDialpadShown() {
    LogUtil.enterBlock("MainSearchController.onDialpadShown");
    dialpadFragment.slideUp(true);
    hideBottomNav();
    // Number that was left on the dialpad, or that came with an intent
    showDialpadMatches(dialpadFragment.getQuery());
    View sheet = dialpadFragment.getView();
    if (sheet != null) {
      sheet.post(() -> keepListsClearOfDialpad(isDialpadVisible()));
    }
  }

  /** The dialpad was swiped down, or its handle was tapped. */
  public void onDialpadDismissed() {
    LogUtil.enterBlock("MainSearchController.onDialpadDismissed");
    if (isDialpadVisible()) {
      hideDialpad(/* animate= */ true);
      notifyListenersOnSearchClose();
    }
  }

  /**
   * @see SearchFragmentListener#onSearchListTouch()
   *     <p>With the dialpad, the list is used together with it, so touching it changes nothing.
   *     Otherwise this closes the search if nothing was typed, or else the keyboard.
   */
  public void onSearchListTouch() {
    LogUtil.enterBlock("MainSearchController.onSearchListTouched");
    if (!isDialpadVisible() && isSearchVisible()) {
      if (TextUtils.isEmpty(toolbar.getQuery())) {
        closeSearch(true);
      } else {
        closeKeyboard();
      }
    }
  }

  /**
   * Should be called when the user presses the back button.
   *
   * @return true if #onBackPressed() handled to action.
   */
  public boolean onBackPressed() {
    if (isDialpadVisible()) {
      LogUtil.i("MainSearchController.onBackPressed", "Dialpad visible");
      hideDialpad(/* animate=*/ true);
      if (!isSearchVisible()) {
        notifyListenersOnSearchClose();
      }
      return true;
    } else if (isSearchVisible()) {
      LogUtil.i("MainSearchController.onBackPressed", "Search is visible");
      closeSearch(true);
      return true;
    } else {
      return false;
    }
  }

  /** Calls {@link #hideDialpad(boolean)}, removes the search fragment and clears the dialpad. */
  private void closeSearch(boolean animate) {
    LogUtil.enterBlock("MainSearchController.closeSearch");
    if (searchFragment == null || !searchFragment.isAdded() || searchFragment.isHidden()) {
      if (isDialpadVisible()) {
        hideDialpad(animate);
        if (dialpadFragment != null) {
          dialpadFragment.clearDialpad();
        }
        notifyListenersOnSearchClose();
      }
      return;
    }

    if (isDialpadVisible()) {
      hideDialpad(animate);
    } else if (!fab.isShown()) {
      fab.show();
    }
    showBottomNav();
    updateStatusBarColor(android.R.attr.statusBarColor);
    toolbar.collapse(animate);
    activity.getSupportFragmentManager().beginTransaction().hide(searchFragment).commit();

    // Clear the dialpad so the phone number isn't persisted between search sessions.
    if (dialpadFragment != null) {
      // Temporarily disable accessibility when we clear the dialpad, since it should be
      // invisible and should not announce anything.
      dialpadFragment
          .getDigitsWidget()
          .setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      dialpadFragment.clearDialpad();
      dialpadFragment
          .getDigitsWidget()
          .setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    notifyListenersOnSearchClose();
  }

  @Nullable
  protected DialpadFragment getDialpadFragment() {
    return dialpadFragment;
  }

  private boolean isDialpadVisible() {
    return dialpadFragment != null
        && dialpadFragment.isAdded()
        && !dialpadFragment.isHidden()
        && dialpadFragment.isDialpadSlideUp();
  }

  private boolean isSearchVisible() {
    return searchFragment != null && searchFragment.isAdded() && !searchFragment.isHidden();
  }

  /** Returns true if the search or floating dialpad UI is visible. */
  public boolean isInSearch() {
    return isSearchVisible() || isDialpadVisible();
  }

  /** Closes the keyboard if necessary. */
  private void closeKeyboard() {
    if (searchFragment != null && searchFragment.isAdded()) {
      toolbar.hideKeyboard();
    }
  }

  /**
   * Opens search in regular/search bar search mode.
   *
   * <p>Hides fab, expands toolbar and starts the search fragment.
   */
  @Override
  public void onSearchBarClicked() {
    LogUtil.enterBlock("MainSearchController.onSearchBarClicked");
    openSearch(Optional.empty());
  }

  private void openSearch(Optional<String> query) {
    LogUtil.enterBlock("MainSearchController.openSearch");

    fab.hide();
    toolbar.expand(/* animate=*/ true, query, /* requestFocus */ true);
    toolbar.showKeyboard();
    hideBottomNav();
    updateStatusBarColor(android.R.attr.colorBackgroundFloating);

    FragmentTransaction transaction = activity.getSupportFragmentManager().beginTransaction();
    // Show Search
    if (searchFragment == null) {
      searchFragment = NewSearchFragment.newInstance();
      transaction.add(R.id.search_fragment_container, searchFragment, SEARCH_FRAGMENT_TAG);
      transaction.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE);
    } else if (!isSearchVisible()) {
      transaction.show(searchFragment);
    }

    searchFragment.setQuery(query.orElse(""), CallInitiationType.Type.REGULAR_SEARCH);

    if (activity.isSafeToCommitTransactions()) {
      transaction.commit();
    }

    notifyListenersOnSearchOpen();
  }

  @Override
  public void onSearchBackButtonClicked() {
    LogUtil.enterBlock("MainSearchController.onSearchBackButtonClicked");
    closeSearch(true);
  }

  @Override
  public void onSearchQueryUpdated(String query) {
    if (searchFragment != null) {
      searchFragment.setQuery(query, CallInitiationType.Type.REGULAR_SEARCH);
    }
  }

  /** @see OnDialpadQueryChangedListener#onDialpadQueryChanged(java.lang.String) */
  public void onDialpadQueryChanged(String query) {
    if (isDialpadVisible()) {
      showDialpadMatches(query);
    }
    dialpadFragment.process_quote_emergency_unquote(
        SmartDialNameMatcher.normalizeNumber(/* context = */ activity, query));
  }

  @Override
  public void onVoiceButtonClicked(VoiceSearchResultCallback voiceSearchResultCallback) {
    try {
      Intent voiceIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
      mVoiceSearchLauncher.launch(voiceIntent);
    } catch (ActivityNotFoundException e) {
      Toast.makeText(activity, R.string.voice_search_not_available, Toast.LENGTH_SHORT).show();
    }
  }

  @Override
  public boolean onMenuItemClicked(MenuItem menuItem) {
    if (menuItem.getItemId() == R.id.settings) {
      activity.startActivity(new Intent(activity, DialerSettingsActivity.class));
      return true;
    } else if (menuItem.getItemId() == R.id.clear_frequents) {
      ClearFrequentsDialog.show(activity.getSupportFragmentManager());
      return true;
    } else if (menuItem.getItemId() == R.id.menu_call_history) {
      final Intent intent = new Intent(activity, CallLogActivity.class);
      activity.startActivity(intent);
    } else if (menuItem.getItemId() == R.id.menu_call_recordings) {
      activity.startActivity(new Intent(activity, ZeroOneRecordingsActivity.class));
      return true;
    } else if (menuItem.getItemId() == R.id.menu_helplines) {
      activity.startActivity(new Intent(activity, HelplineActivity.class));
    }
    return false;
  }

  @Override
  public void onActivityPause() {
    LogUtil.enterBlock("MainSearchController.onActivityPause");
    closeKeyboard();

    if (closeSearchOnPause) {
      if (isInSearch() && (callPlacedFromSearch || !isDialpadVisible())) {
        closeSearch(false);
      }
      closeSearchOnPause = false;
      callPlacedFromSearch = false;
    }
  }

  @Override
  public void onUserLeaveHint() {
    if (isInSearch()) {
      // Requesting a permission causes this to be called and we want search to remain open when
      // that happens. Otherwise, close search.
      closeSearchOnPause = !requestingPermission;

      // Always hide the keyboard when the user leaves dialer (including permission requests)
      closeKeyboard();
    }
  }

  @Override
  public void onCallPlacedFromSearch() {
    closeSearchOnPause = true;
    callPlacedFromSearch = true;
  }

  @Override
  public void requestingPermission() {
    LogUtil.enterBlock("MainSearchController.requestingPermission");
    requestingPermission = true;
  }

  public void onVoiceResults(int resultCode, Intent data) {
    if (resultCode == AppCompatActivity.RESULT_OK) {
      ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (matches.size() > 0) {
        LogUtil.i("MainSearchController.onVoiceResults", "voice search - match found");
        openSearch(Optional.of(matches.get(0)));
      } else {
        LogUtil.i("MainSearchController.onVoiceResults", "voice search - nothing heard");
      }
    } else {
      LogUtil.e("MainSearchController.onVoiceResults", "voice search failed");
    }
  }

  public void onSaveInstanceState(Bundle bundle) {
    bundle.putBoolean(KEY_IS_FAB_HIDDEN, !fab.isShown());
    bundle.putBoolean(KEY_IS_TOOLBAR_EXPANDED, toolbar.isExpanded());
    bundle.putBoolean(KEY_IS_TOOLBAR_SLIDE_UP, toolbar.isSlideUp());
  }

  public void onRestoreInstanceState(Bundle savedInstanceState) {
    if (savedInstanceState.getBoolean(KEY_IS_FAB_HIDDEN, false)) {
      fab.hide();
    }
    boolean isSlideUp = savedInstanceState.getBoolean(KEY_IS_TOOLBAR_SLIDE_UP, false);
    if (isSlideUp) {
      toolbar.slideUp(false, fragmentContainer);
    }
    if (savedInstanceState.getBoolean(KEY_IS_TOOLBAR_EXPANDED, false)) {
      // If the toolbar is slide up, that means the dialpad is showing. Thus we don't want to
      // request focus or we'll break physical/bluetooth keyboards typing.
      toolbar.expand(/* animate */ false, Optional.empty(), /* requestFocus */ !isSlideUp);
    }
    if (isDialpadVisible()) {
      hideBottomNav();
      fragmentContainer.post(() -> keepListsClearOfDialpad(isDialpadVisible()));
    }
  }

  private void updateStatusBarColor(@AttrRes int colorAttribute) {
      if (colorAttribute == android.R.attr.statusBarColor) {
        activity.getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        return;
      }
      int color = DialerUtils.resolveColor(activity, colorAttribute);
      activity.getWindow().setStatusBarColor(color);
  }

  private void notifyListenersOnSearchOpen() {
    for (OnSearchShowListener listener : onSearchShowListenerList) {
      listener.onSearchOpen();
    }
  }

  private void notifyListenersOnSearchClose() {
    for (OnSearchShowListener listener : onSearchShowListenerList) {
      listener.onSearchClose();
    }
  }

  /** Listener for search fragment show states change */
  public interface OnSearchShowListener {
    void onSearchOpen();

    void onSearchClose();
  }
}
