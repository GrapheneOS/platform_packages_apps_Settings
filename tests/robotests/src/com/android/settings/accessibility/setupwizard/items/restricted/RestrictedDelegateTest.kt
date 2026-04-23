/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.accessibility.setupwizard.items.restricted

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [RestrictedDelegate]. */
@RunWith(RobolectricTestRunner::class)
class RestrictedDelegateTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var stateChangedCount = 0
    private val delegate =
        RestrictedDelegate().apply { onRestrictionStateChanged = { stateChangedCount++ } }

    @Test
    fun syncState_withEnforcedAdmin_notifiesChange() {
        val admin = EnforcedAdmin()
        delegate.restrictionPolicy = RestrictionPolicy { PolicyResult(enforcedAdmin = admin) }

        delegate.syncState(context)

        assertThat(delegate.isRestricted).isTrue()
        assertThat(delegate.enforcedAdmin).isEqualTo(admin)
        assertThat(stateChangedCount).isEqualTo(1)
    }

    @Test
    fun syncState_sameEnforcedAdmin_doesNotNotifyTwice() {
        val admin = EnforcedAdmin()
        delegate.restrictionPolicy = RestrictionPolicy { PolicyResult(enforcedAdmin = admin) }
        delegate.syncState(context)
        stateChangedCount = 0

        delegate.syncState(context)

        assertThat(stateChangedCount).isEqualTo(0)
    }

    @Test
    fun syncState_baseRestriction_notifiesChange() {
        delegate.restrictionPolicy = RestrictionPolicy { PolicyResult(hasBaseRestriction = true) }

        delegate.syncState(context)

        assertThat(delegate.isRestricted).isTrue()
        assertThat(delegate.hasBaseRestriction).isTrue()
        assertThat(stateChangedCount).isEqualTo(1)
    }

    @Test
    fun syncState_ecmRestriction_notifiesChange() {
        val ecmIntent = Intent("test_action")
        delegate.restrictionPolicy = RestrictionPolicy { PolicyResult(ecmIntent = ecmIntent) }

        delegate.syncState(context)

        assertThat(delegate.isRestricted).isTrue()
        assertThat(delegate.ecmIntent).isEqualTo(ecmIntent)
        assertThat(stateChangedCount).isEqualTo(1)
    }
}
