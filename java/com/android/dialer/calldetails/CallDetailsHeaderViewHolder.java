/*
 * Copyright (C) 2017 The Android Open Source Project
 * Copyright (C) 2023-2025 The LineageOS Project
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

package com.android.dialer.calldetails;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View.OnClickListener;
import android.view.View.OnLongClickListener;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.QuickContactBadge;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.recyclerview.widget.RecyclerView;
import com.android.dialer.R;
import com.android.dialer.app.AccountSelectionActivity;
import com.android.dialer.blocking.Blocking;
import com.android.dialer.calldetails.CallDetailsActivityCommon.AssistedDialingNumberParseWorker;
import com.android.dialer.calldetails.CallDetailsEntries.CallDetailsEntry;
import com.android.dialer.callintent.CallInitiationType;
import com.android.dialer.calllogutils.CallbackActionHelper.CallbackAction;
import com.android.dialer.common.Assert;
import com.android.dialer.common.LogUtil;
import com.android.dialer.common.concurrent.DialerExecutor.FailureListener;
import com.android.dialer.common.concurrent.DialerExecutor.SuccessListener;
import com.android.dialer.compat.telephony.TelephonyManagerCompat;
import com.android.dialer.contactphoto.ContactPhotoManager;
import com.android.dialer.dialercontact.DialerContact;
import com.android.dialer.glidephotomanager.GlidePhotoManagerComponent;
import com.android.dialer.location.GeoUtil;
import com.android.dialer.phonenumberutil.PhoneNumberHelper;
import com.android.dialer.util.DialerUtils;
import com.android.dialer.util.IntentUtil;
import com.android.dialer.widget.BidiTextView;
import com.android.dialer.zeroone.ZeroOneCallNotesDialog;
import com.android.dialer.zeroone.ZeroOneDialerPrefs;
import com.android.dialer.zeroone.ZeroOneStyleEngine;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import org.zeroone.support.appstyle.ZeroOneUi;

/**
 * ViewHolder for the header in {@link OldCallDetailsActivity} or {@link CallDetailsActivity}.
 *
 * <p>The header contains contact info and the primary callback button.
 */
public class CallDetailsHeaderViewHolder extends RecyclerView.ViewHolder
    implements OnClickListener, OnLongClickListener, FailureListener {

  private final CallDetailsHeaderListener callDetailsHeaderListener;
  private final ImageView callbackButton;
  private final View callRow;
  private final LinearLayout actions;
  private final TextView noteView;
  private final BidiTextView nameView;
  private final BidiTextView numberView;
  private final TextView networkView;
  private final QuickContactBadge contactPhoto;
  private final Context context;
  private final TextView assistedDialingInternationalDirectDialCodeAndCountryCodeText;
  private final RelativeLayout assistedDialingContainer;

  private final String number;
  private final String postDialDigits;

  private @CallbackAction int callbackAction;

  CallDetailsHeaderViewHolder(
      View container,
      String number,
      String postDialDigits,
      CallDetailsHeaderListener callDetailsHeaderListener) {
    super(container);
    context = container.getContext();
    callbackButton = container.findViewById(R.id.call_back_button);
    nameView = container.findViewById(R.id.contact_name);
    numberView = container.findViewById(R.id.phone_number);
    networkView = container.findViewById(R.id.network);
    contactPhoto = container.findViewById(R.id.quick_contact_photo);
    assistedDialingInternationalDirectDialCodeAndCountryCodeText =
        container.findViewById(R.id.assisted_dialing_text);
    assistedDialingContainer = container.findViewById(R.id.assisted_dialing_container);

    // ZeroOne Phone 2.0 expressive card styling for call details header
    callRow = container.findViewById(R.id.zo_call_row);
    actions = container.findViewById(R.id.zo_actions);
    noteView = container.findViewById(R.id.zo_note);

    container.setPadding(0, ZeroOneStyleEngine.dpInt(context, 4f), 0,
        ZeroOneStyleEngine.dpInt(context, 10f));
    nameView.setTextColor(ZeroOneStyleEngine.getTextPrimary(context));
    numberView.setTextColor(ZeroOneStyleEngine.getTextSecondary(context));
    networkView.setTextColor(ZeroOneStyleEngine.getTextSecondary(context));
    noteView.setTextColor(ZeroOneStyleEngine.getTextPrimary(context));
    noteView.setBackground(ZeroOneStyleEngine.createHeaderPillBackground(context, false));
    noteView.setOnClickListener(v -> editNote());
    ZeroOneUi.round(contactPhoto, 36f);
    int ink = ZeroOneStyleEngine.getOnSuccess(context);
    callRow.setBackground(
        ZeroOneUi.pressable(context, ZeroOneStyleEngine.getSuccess(context), 32f));
    callbackButton.setColorFilter(ink);
    ((TextView) container.findViewById(R.id.zo_call_label)).setTextColor(ink);
    assistedDialingContainer.setOnClickListener(
        callDetailsHeaderListener::openAssistedDialingSettings);

    callRow.setOnClickListener(this);
    callRow.setOnLongClickListener(this);

    this.number = number;
    this.postDialDigits = postDialDigits;
    this.callDetailsHeaderListener = callDetailsHeaderListener;
  }

  private boolean hasAssistedDialingFeature(Integer features) {
    return (features & TelephonyManagerCompat.FEATURES_ASSISTED_DIALING)
        == TelephonyManagerCompat.FEATURES_ASSISTED_DIALING;
  }

  void updateAssistedDialingInfo(CallDetailsEntry callDetailsEntry) {

    if (callDetailsEntry != null && hasAssistedDialingFeature(callDetailsEntry.getFeatures())) {
      showAssistedDialingContainer(true);
      callDetailsHeaderListener.createAssistedDialerNumberParserTask(
          new CallDetailsActivityCommon.AssistedDialingNumberParseWorker(),
          this::updateAssistedDialingText,
          this::onFailure);

    } else {
      showAssistedDialingContainer(false);
    }
  }

  private void showAssistedDialingContainer(boolean shouldShowContainer) {
    if (shouldShowContainer) {
      assistedDialingContainer.setVisibility(View.VISIBLE);
    } else {
      LogUtil.i(
          "CallDetailsHeaderViewHolder.updateAssistedDialingInfo",
          "hiding assisted dialing ui elements");
      assistedDialingContainer.setVisibility(View.GONE);
    }
  }

  private void updateAssistedDialingText(Integer countryCode) {

    // Try and handle any poorly formed inputs.
    if (countryCode <= 0) {
      onFailure(new IllegalStateException());
      return;
    }

    LogUtil.i(
        "CallDetailsHeaderViewHolder.updateAssistedDialingText", "Updating Assisted Dialing Text");
    assistedDialingInternationalDirectDialCodeAndCountryCodeText.setText(
        context.getString(
            R.string.assisted_dialing_country_code_entry, String.valueOf(countryCode)));
  }

  @Override
  public void onFailure(Throwable unused) {
    assistedDialingInternationalDirectDialCodeAndCountryCodeText.setText(
        R.string.assisted_dialing_country_code_entry_failure);
  }

  /** Populates the contact info fields based on the current contact information. */
  void updateContactInfo(DialerContact contact, @CallbackAction int callbackAction) {
    ContactPhotoManager.getInstance(context)
        .loadDialerThumbnailOrPhoto(
            contactPhoto,
            contact.getContactUri().isEmpty() ? null : Uri.parse(contact.getContactUri()),
            contact.getPhotoId(),
            contact.getPhotoUri().isEmpty() ? null : Uri.parse(contact.getPhotoUri()),
            contact.getNameOrNumber(),
            contact.getContactType());

    // Hide the secondary text of the header by default.
    // We will show it if needed (see below).
    numberView.setVisibility(View.GONE);
    numberView.setText(null);

    if (PhoneNumberHelper.isEmergencyNumber(context, contact.getNumber())) {
      nameView.setText(context.getResources().getString(R.string.emergency_number));
    } else {
      nameView.setText(contact.getNameOrNumber());
      if (!TextUtils.isEmpty(contact.getDisplayNumber())) {
        numberView.setVisibility(View.VISIBLE);
        String secondaryInfo =
            TextUtils.isEmpty(contact.getNumberLabel())
                ? contact.getDisplayNumber()
                : context.getString(R.string.call_subject_type_and_number,
                    contact.getNumberLabel(),
                    contact.getDisplayNumber());
        numberView.setText(secondaryInfo);
      }
    }

    if (!TextUtils.isEmpty(contact.getSimDetails().getNetwork())) {
      networkView.setVisibility(View.VISIBLE);
      networkView.setText(contact.getSimDetails().getNetwork());
    }

    setCallbackAction(callbackAction);
  }

  void updateContactInfo(CallDetailsHeaderInfo headerInfo, @CallbackAction int callbackAction) {
    GlidePhotoManagerComponent.get(context)
        .glidePhotoManager()
        .loadQuickContactBadge(contactPhoto, headerInfo.getPhotoInfo());

    nameView.setText(headerInfo.getPrimaryText());
    if (!headerInfo.getSecondaryText().isEmpty()) {
      numberView.setVisibility(View.VISIBLE);
      numberView.setText(headerInfo.getSecondaryText());
    } else {
      numberView.setVisibility(View.GONE);
      numberView.setText(null);
    }

    setCallbackAction(callbackAction);
  }

  private void setCallbackAction(@CallbackAction int callbackAction) {
    this.callbackAction = callbackAction;
    showActions();
    showNote();
    switch (callbackAction) {
      case CallbackAction.IMS_VIDEO:
        callRow.setVisibility(View.VISIBLE);
        callbackButton.setImageResource(R.drawable.quantum_ic_videocam_vd_theme_24);
        break;
      case CallbackAction.VOICE:
        callRow.setVisibility(View.VISIBLE);
        callbackButton.setImageResource(R.drawable.quantum_ic_call_vd_theme_24);
        break;
      case CallbackAction.NONE:
        callRow.setVisibility(View.GONE);
        break;
      default:
        throw Assert.createIllegalStateFailException("Invalid action: " + callbackAction);
    }
  }

  /** The other things that can be done with this number. */
  private void showActions() {
    actions.removeAllViews();
    if (TextUtils.isEmpty(number) || callbackAction == CallbackAction.NONE) {
      return;
    }
    addAction(R.drawable.quantum_ic_message_vd_theme_24, R.string.zo_ended_message,
        () -> DialerUtils.startActivityWithErrorToast(
            context, IntentUtil.getSendSmsIntent(number)));
    addAction(R.drawable.ic_zo_note, R.string.zo_quick_note, this::editNote);
    if (callbackAction == CallbackAction.IMS_VIDEO) {
      // The large button calls with video then, so calling without it is here
      addAction(R.drawable.quantum_ic_call_vd_theme_24, R.string.call,
          () -> callDetailsHeaderListener.placeVoiceCall(number, postDialDigits));
    }
    if (!PhoneNumberHelper.isEmergencyNumber(context, number)) {
      addAction(R.drawable.quantum_ic_block_vd_theme_24, R.string.zo_details_block, this::askBlock);
    }
  }

  private void addAction(int icon, int label, Runnable run) {
    actions.addView(
        ZeroOneUi.tile(context, icon, context.getString(label),
            ZeroOneStyleEngine.getSurfaceMid(context), ZeroOneStyleEngine.getTextPrimary(context),
            v -> run.run()),
        ZeroOneUi.share(context));
  }

  private void showNote() {
    String note = ZeroOneDialerPrefs.getCallNote(context, number);
    noteView.setVisibility(TextUtils.isEmpty(note) ? View.GONE : View.VISIBLE);
    noteView.setText(note);
  }

  private void editNote() {
    ZeroOneCallNotesDialog.show(
        context, number, String.valueOf(nameView.getText()), this::showNote);
  }

  private void askBlock() {
    new AlertDialog.Builder(context)
        .setTitle(context.getString(R.string.zo_details_block_ask, nameView.getText()))
        .setMessage(R.string.zo_details_block_text)
        .setPositiveButton(R.string.zo_details_block, (dialog, which) ->
            Futures.addCallback(
                Blocking.block(context.getApplicationContext(), ImmutableList.of(number),
                    GeoUtil.getCurrentCountryIso(context)),
                new FutureCallback<Void>() {
                  @Override
                  public void onSuccess(Void unused) {
                    Toast.makeText(context, R.string.zo_details_blocked, Toast.LENGTH_SHORT).show();
                  }

                  @Override
                  public void onFailure(Throwable throwable) {
                    LogUtil.e("CallDetailsHeaderViewHolder.askBlock", "blocking failed", throwable);
                    Toast.makeText(context, R.string.zo_details_block_failed, Toast.LENGTH_SHORT)
                        .show();
                  }
                },
                context.getMainExecutor()))
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  @Override
  public void onClick(View view) {
    if (view == callRow) {
      switch (callbackAction) {
        case CallbackAction.IMS_VIDEO:
          callDetailsHeaderListener.placeImsVideoCall(number);
          break;
        case CallbackAction.VOICE:
          callDetailsHeaderListener.placeVoiceCall(number, postDialDigits);
          break;
        case CallbackAction.NONE:
        default:
          throw Assert.createIllegalStateFailException("Invalid action: " + callbackAction);
      }
    } else {
      throw Assert.createIllegalStateFailException("View OnClickListener not implemented: " + view);
    }
  }

  @Override
  public boolean onLongClick(View view) {
    if (view == callRow) {
      Intent intent = AccountSelectionActivity.createIntent(view.getContext(),
          number, CallInitiationType.Type.CALL_DETAILS);
      if (intent != null) {
        DialerUtils.startActivityWithErrorToast(view.getContext(), intent);
        return true;
      }
    }
    return false;
  }

  /** Listener for the call details header */
  interface CallDetailsHeaderListener {

    /** Places an IMS video call. */
    void placeImsVideoCall(String phoneNumber);

    /** Place a traditional voice call. */
    void placeVoiceCall(String phoneNumber, String postDialDigits);

    /** Access the Assisted Dialing settings * */
    void openAssistedDialingSettings(View view);

    void createAssistedDialerNumberParserTask(
        AssistedDialingNumberParseWorker worker,
        SuccessListener<Integer> onSuccess,
        FailureListener onFailure);
  }
}
