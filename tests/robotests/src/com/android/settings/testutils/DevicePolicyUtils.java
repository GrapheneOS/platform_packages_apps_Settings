/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.testutils;

import android.app.admin.DpcAuthority;
import android.app.admin.EnforcingAdmin;
import android.app.admin.SystemAuthority;
import android.app.supervision.SupervisionManager;
import android.content.ComponentName;
import android.os.UserHandle;

public class DevicePolicyUtils {
    public static final EnforcingAdmin DPC_ADMIN = new EnforcingAdmin("dpc.test.package",
            DpcAuthority.DPC_AUTHORITY, UserHandle.CURRENT,
            new ComponentName("dpc.test.package", "dpc.test.package.class"));

    public static final EnforcingAdmin SYSTEM_ADMIN = new EnforcingAdmin("",
            new SystemAuthority("android"), UserHandle.CURRENT);

    public static final EnforcingAdmin SUPERVISION_SYSTEM_ADMIN = new EnforcingAdmin("",
            new SystemAuthority(SupervisionManager.SUPERVISION_SYSTEM_ENTITY), UserHandle.CURRENT);
}
