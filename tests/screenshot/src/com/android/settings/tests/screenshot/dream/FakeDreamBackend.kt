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

package com.android.settings.tests.screenshot.dream

import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import com.android.settingslib.dream.DreamBackend
import platform.test.screenshot.GoldenPathManager

class DreamsGoldenPathManager(appContext: Context) : GoldenPathManager(appContext) {
    override fun goldenIdentifierResolver(testName: String, extension: String): String {
        val relativePath = pathConfig.resolveRelativePath(appContext)
        return "${relativePath}dreams/$testName.$extension"
    }
}

class FakeDreamBackend(context: Context) : DreamBackend(context) {
    private val dream1 =
        DreamInfo().apply {
            caption = "Colors"
            icon = context.getDrawable(android.R.drawable.ic_menu_gallery)!!
            isActive = true
            order = 0
            supportsComplications = true
            componentName = ComponentName("com.android.systemui", ".ColorsDream")
        }
    private val dream2 =
        DreamInfo().apply {
            caption = "Photos"
            icon = context.getDrawable(android.R.drawable.ic_menu_gallery)!!
            isActive = true
            order = 1
            supportsComplications = false
            componentName = ComponentName("com.android.apps.photos", ".PhotosDream")
        }
    private val dream3 =
        DreamInfo().apply {
            caption = "Clock"
            icon = context.getDrawable(android.R.drawable.ic_menu_gallery)!!
            isActive = false
            order = DreamInfo.ORDER_UNSELECTED
            supportsComplications = true
            componentName = ComponentName("com.android.deskclock", ".ClockDream")
        }

    override fun isEnabled(): Boolean = true

    override fun isDreamSwitcherEnabled(): Boolean = true

    override fun getLowLightDisplayBehaviorEnabled(): Boolean = true

    override fun getWhenToDreamSetting(): Int = DreamBackend.WHILE_CHARGING

    override fun getComplicationsEnabled(user: UserHandle): Boolean = true

    override fun getDreamInfos(): List<DreamInfo> {
        return listOf(dream1, dream2, dream3)
    }

    override fun getActiveDreams(): List<ComponentName> {
        return listOf(dream1.componentName, dream2.componentName)
    }
}
