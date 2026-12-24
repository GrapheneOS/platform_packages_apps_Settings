package com.android.settings.network;

import static com.google.common.truth.Truth.assertThat;

import android.telephony.SubscriptionInfo;
import android.telephony.TelephonyManager;
import android.telephony.UiccCardInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class GoogleEuiccLpaControllerTest {
    private static final int EUICC_CARD_ID = 1;
    private static final int PSIM_CARD_ID = 2;

    private static final List<UiccCardInfo> CARDS = List.of(
            createCard(true /* isEuicc */, EUICC_CARD_ID),
            createCard(false /* isEuicc */, PSIM_CARD_ID));

    @Test
    public void hasEsims_noSubscriptions() {
        assertThat(GoogleEuiccLpaController.hasEsims(List.of(), CARDS)).isFalse();
    }

    @Test
    public void hasEsims_physicalSim() {
        List<SubscriptionInfo> subs = List.of(createSub(false /* isEmbedded */, PSIM_CARD_ID));
        assertThat(GoogleEuiccLpaController.hasEsims(subs, CARDS)).isFalse();
    }

    @Test
    public void hasEsims_embedded() {
        List<SubscriptionInfo> subs = List.of(createSub(true /* isEmbedded */, EUICC_CARD_ID));
        assertThat(GoogleEuiccLpaController.hasEsims(subs, CARDS)).isTrue();
    }

    @Test
    public void hasEsims_notEmbeddedOnEuicc() {
        List<SubscriptionInfo> subs = List.of(createSub(false /* isEmbedded */, EUICC_CARD_ID));
        assertThat(GoogleEuiccLpaController.hasEsims(subs, CARDS)).isTrue();
    }

    @Test
    public void hasEsims_unknownCardId() {
        List<SubscriptionInfo> subs = List.of(
                createSub(false /* isEmbedded */, TelephonyManager.UNINITIALIZED_CARD_ID));
        List<UiccCardInfo> cards = List.of(
                createCard(true /* isEuicc */, TelephonyManager.UNINITIALIZED_CARD_ID));
        assertThat(GoogleEuiccLpaController.hasEsims(subs, cards)).isFalse();
    }

    private static SubscriptionInfo createSub(boolean isEmbedded, int cardId) {
        return new SubscriptionInfo.Builder()
                .setEmbedded(isEmbedded)
                .setCardId(cardId)
                .build();
    }

    private static UiccCardInfo createCard(boolean isEuicc, int cardId) {
        return new UiccCardInfo(isEuicc, cardId, null /* eid */, 0 /* physicalSlotIndex */,
                false /* isRemovable */, false /* isMultipleEnabledProfileSupported */,
                Collections.emptyList());
    }
}
