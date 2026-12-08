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
 * limitations under the License.
 */

package com.android.dialer.contactsfragment;

import android.content.res.ColorStateList;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.ImageButton;
import android.widget.QuickContactBadge;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.android.dialer.R;
import com.android.dialer.callintent.CallInitiationType;
import com.android.dialer.callintent.CallIntentBuilder;
import com.android.dialer.common.Assert;
import com.android.dialer.contactsfragment.ContactsFragment.OnContactSelectedListener;
import com.android.dialer.precall.PreCall;
import com.android.dialer.widget.BidiTextView;
import com.android.dialer.zeroone.ZeroOneStyleEngine;

/** View holder for a contact. */
final class ContactViewHolder extends RecyclerView.ViewHolder implements OnClickListener {

  private final TextView header;
  private final BidiTextView name;
  private final QuickContactBadge photo;
  private final TextView number;
  private final ImageButton callButton;
  private final OnContactSelectedListener onContactSelectedListener;

  private String headerText;
  private Uri contactUri;
  private long contactId;
  private String phoneNumber;

  ContactViewHolder(View itemView, OnContactSelectedListener onContactSelectedListener) {
    super(itemView);
    this.onContactSelectedListener = Assert.isNotNull(onContactSelectedListener);
    View clickTarget = itemView.findViewById(R.id.click_target);
    clickTarget.setOnClickListener(this);
    clickTarget.setBackground(
        ZeroOneStyleEngine.createCardBackground(itemView.getContext(), false, 20f, 20f));
    clickTarget.setElevation(
        ZeroOneStyleEngine.dp(
            itemView.getContext(), ZeroOneStyleEngine.isSoftDepth(itemView.getContext()) ? 2f : 0f));
    header = itemView.findViewById(R.id.header);
    name = itemView.findViewById(R.id.contact_name);
    photo = itemView.findViewById(R.id.photo);
    number = itemView.findViewById(R.id.contact_number);
    number.setTextColor(ZeroOneStyleEngine.getTextSecondary(itemView.getContext()));
    callButton = itemView.findViewById(R.id.contact_call_button);
    callButton.setImageTintList(
        ColorStateList.valueOf(ZeroOneStyleEngine.getOnPrimaryContainer(itemView.getContext())));
    callButton.setBackground(
        ZeroOneStyleEngine.createHeaderPillBackground(itemView.getContext(), /* accent= */ true));
    callButton.setOnClickListener(
        v -> {
          if (TextUtils.isEmpty(phoneNumber)) {
            return;
          }
          ZeroOneStyleEngine.animateSpringBounce(v);
          PreCall.start(
              v.getContext(),
              new CallIntentBuilder(phoneNumber, CallInitiationType.Type.QUICK_CONTACTS));
        });
  }

  /**
   * Binds the ViewHolder with relevant data.
   *
   * @param headerText populates the header view.
   * @param displayName populates the name view.
   * @param contactUri to be shown by the contact card on photo click.
   * @param showHeader if header view should be shown {@code True}, {@code False} otherwise.
   * @param phoneNumber the contact's primary number, or null while unknown / when it has none.
   */
  public void bind(
      String headerText,
      String displayName,
      Uri contactUri,
      long contactId,
      boolean showHeader,
      String phoneNumber) {
    Assert.checkArgument(!TextUtils.isEmpty(displayName));
    this.contactUri = contactUri;
    this.contactId = contactId;
    this.headerText = headerText;

    name.setText(displayName);
    header.setText(headerText);
    header.setVisibility(showHeader ? View.VISIBLE : View.INVISIBLE);

    this.phoneNumber = phoneNumber;
    boolean hasNumber = !TextUtils.isEmpty(phoneNumber);
    number.setText(hasNumber ? phoneNumber : null);
    number.setVisibility(hasNumber ? View.VISIBLE : View.GONE);
    callButton.setVisibility(hasNumber ? View.VISIBLE : View.GONE);
  }

  public QuickContactBadge getPhoto() {
    return photo;
  }

  public String getHeader() {
    return headerText;
  }

  public TextView getHeaderView() {
    return header;
  }

  @Override
  public void onClick(View v) {
    onContactSelectedListener.onContactSelected(photo, contactUri, contactId);
  }
}
