/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.spa.app.specialaccess

import android.app.role.RoleManager
import android.companion.virtual.VirtualDeviceManager
import android.companion.virtual.computercontrol.ComputerControlConsentManager
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.view.ViewTreeObserver
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.android.settings.R
import com.android.settingslib.spa.framework.common.SettingsEntryBuilder
import com.android.settingslib.spa.framework.common.SettingsPage
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.compose.navigator
import com.android.settingslib.spa.framework.compose.rememberContext
import com.android.settingslib.spa.framework.compose.rememberDrawablePainter
import com.android.settingslib.spa.framework.theme.SettingsDimension
import com.android.settingslib.spa.framework.theme.SettingsSpace
import com.android.settingslib.spa.framework.util.formatString
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spa.widget.preference.ZeroStatePreference
import com.android.settingslib.spa.widget.scaffold.RegularScaffold
import com.android.settingslib.spa.widget.ui.Category
import com.android.settingslib.spa.widget.ui.Footer
import com.android.settingslib.spaprivileged.model.app.PackageManagers
import com.android.settingslib.spaprivileged.model.app.rememberAppRepository
import com.android.settingslib.spaprivileged.model.app.toRoute
import com.android.settingslib.spaprivileged.model.app.userId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A page provider for the target app pages for screen automation.
 *
 * This page displays a list of agent apps that can automate the target app.
 */
object ComputerControlTargetAppPageProvider : SettingsPageProvider {
    override val name = "ComputerControlTargetApp"

    override val parameter =
        listOf(
            navArgument(PACKAGE_NAME) { type = NavType.StringType },
            navArgument(USER_ID) { type = NavType.IntType },
        )

    @Composable
    override fun Page(arguments: Bundle?) {
        val packageName = arguments?.getString(PACKAGE_NAME)!!
        val userId = arguments.getInt(USER_ID)
        val packageInfo =
            remember(packageName, userId) {
                PackageManagers.getPackageInfoAsUser(packageName, userId)
            } ?: return
        val targetApp = packageInfo.applicationInfo!!
        val appRepository = rememberAppRepository()
        val app = checkNotNull(packageInfo.applicationInfo)
        val appLabel = appRepository.produceLabel(app).value

        val context = LocalContext.current
        var reloadState by remember { mutableIntStateOf(0) }
        val view = LocalView.current
        DisposableEffect(view) {
            val listener =
                ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                    if (hasFocus) {
                        reloadState++
                    }
                }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }

        val roleManager = rememberContext { context.getSystemService(RoleManager::class.java) }
        val perAppConsentV2Enabled = remember {
            android.companion.virtualdevice.flags.Flags.computerControlPerAppConsentV2()
        }
        val agentsWithConsentMap =
            remember(targetApp, reloadState) { getAgentsWithConsentForTarget(context, targetApp) }
        val eligibleAgents =
            remember(agentsWithConsentMap, perAppConsentV2Enabled) {
                agentsWithConsentMap.filter { (_, userConsent) ->
                    perAppConsentV2Enabled || userConsent == ComputerControlConsentManager.ALLOWED
                }
            }
        val userManager = rememberContext { context.getSystemService(UserManager::class.java) }
        val defaultAssistantPackage =
            remember(userId, reloadState) {
                val appUser = UserHandle.of(userId)
                val userToCheck = userManager?.getProfileParent(appUser) ?: appUser
                roleManager?.getRoleHoldersAsUser(RoleManager.ROLE_ASSISTANT, userToCheck)
                    ?: emptyList()
            }

        val records =
            remember(eligibleAgents, defaultAssistantPackage) {
                eligibleAgents
                    .map { (agent, userConsent) ->
                        ComputerControlAgentRecord(
                            app = agent,
                            isDefaultAssistant =
                                defaultAssistantPackage.contains(agent.packageName),
                            userConsent = userConsent,
                        )
                    }
                    .sortedByDescending { it.isDefaultAssistant }
            }

        val hasItems = records.isNotEmpty()

        val header =
            @Composable {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(
                                horizontal = SettingsSpace.small4,
                                vertical = SettingsSpace.small1,
                            ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = rememberDrawablePainter(appRepository.produceIcon(app).value),
                        contentDescription = appRepository.produceIconContentDescription(app).value,
                        modifier = Modifier.size(SettingsDimension.itemIconContainerSize),
                    )
                    Spacer(Modifier.height(SettingsSpace.small1))
                    Text(
                        text = appLabel,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text =
                        stringResource(
                            R.string.computer_control_automation_target_list_header,
                            appLabel,
                        ),
                    modifier =
                        Modifier.padding(
                            horizontal = SettingsSpace.small3,
                            vertical = SettingsDimension.itemPaddingVertical,
                        ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

        val footer =
            @Composable {
                if (hasItems) {
                    Footer { AssistantLinkedRequirementFooter() }
                }
            }

        RegularScaffold(title = stringResource(R.string.computer_control_automation_page_title)) {
            header()
            if (!hasItems) {
                Spacer(modifier = Modifier.height(SettingsSpace.small1))
                ZeroStatePreference(
                    icon = Icons.Filled.Apps,
                    text =
                        stringResource(
                            R.string.computer_control_automation_agent_list_of_target_empty_title,
                            appLabel,
                        ),
                )
            } else {
                if (perAppConsentV2Enabled) {
                    TargetAppConsentV2Content(records, targetApp)
                } else {
                    TargetAppConsentV1Content(records, targetApp)
                }
            }
            footer()
        }
    }

    @Composable
    private fun TargetAppConsentV1Content(
        records: List<ComputerControlAgentRecord>,
        targetApp: ApplicationInfo,
    ) {
        Category {
            Column(modifier = Modifier.fillMaxWidth()) {
                records.forEachIndexed { index, record ->
                    AgentPreferenceItem(record, targetApp, perAppConsentV2Enabled = false)
                    if (index < records.size - 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun TargetAppConsentV2Content(
        records: List<ComputerControlAgentRecord>,
        targetApp: ApplicationInfo,
    ) {
        val defaultAssistantAgents = records.filter { it.isDefaultAssistant }
        val otherAgents = records.filter { !it.isDefaultAssistant }

        if (defaultAssistantAgents.isNotEmpty()) {
            AgentGroupList(
                title =
                    stringResource(R.string.computer_control_automation_default_digital_assistant),
                records = defaultAssistantAgents,
                targetApp = targetApp,
            )
        }

        if (otherAgents.isNotEmpty()) {
            AgentGroupList(
                title =
                    if (defaultAssistantAgents.isNotEmpty()) {
                        stringResource(
                            R.string.computer_control_automation_other_digital_assistants
                        )
                    } else {
                        stringResource(R.string.computer_control_automation_digital_assistants)
                    },
                records = otherAgents,
                targetApp = targetApp,
            )
        }
    }

    @Composable
    private fun AgentGroupList(
        title: String,
        records: List<ComputerControlAgentRecord>,
        targetApp: ApplicationInfo,
    ) {
        Text(
            text = title,
            modifier =
                Modifier.padding(
                    start = SettingsSpace.small4,
                    top = SettingsSpace.extraSmall7,
                    end = SettingsDimension.itemPaddingEnd,
                    bottom = 0.dp,
                ),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLargeEmphasized,
        )
        Category {
            Column(modifier = Modifier.fillMaxWidth()) {
                records.forEachIndexed { index, record ->
                    AgentPreferenceItem(record, targetApp, perAppConsentV2Enabled = true)
                    if (index < records.size - 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun AgentPreferenceItem(
        record: ComputerControlAgentRecord,
        targetApp: ApplicationInfo,
        perAppConsentV2Enabled: Boolean,
    ) {
        val onClick =
            if (perAppConsentV2Enabled) {
                navigator(
                    route =
                        "${ComputerControlTargetAppConsentPageProvider.COMPUTER_CONTROL_TARGET_APP_CONSENT_PAGE}/" +
                            "${record.app.toRoute()}/${targetApp.packageName}"
                )
            } else {
                ComputerControlAutomationAppListProvider.navigator(app = record.app)
            }

        val summary =
            if (perAppConsentV2Enabled) {
                val consentSummary =
                    when (record.userConsent) {
                        ComputerControlConsentManager.ALLOWED ->
                            stringResource(R.string.computer_control_automation_always_allowed)

                        ComputerControlConsentManager.NOT_ALLOWED ->
                            stringResource(R.string.computer_control_automation_never_allowed)

                        else -> stringResource(R.string.computer_control_automation_ask_every_time)
                    }
                consentSummary
            } else if (record.isDefaultAssistant) {
                stringResource(R.string.computer_control_automation_default_digital_assistant)
            } else {
                ""
            }

        val appRepository = rememberAppRepository()
        val label = appRepository.produceLabel(record.app).value
        Preference(
            object : PreferenceModel {
                override val title = label
                override val summary = { summary }
                override val icon = @Composable { AppIcon(app = record.app) }
                override val onClick = onClick
            }
        )
    }

    @Composable
    private fun navigator(app: ApplicationInfo) = navigator(route = "$name/${app.toRoute()}")

    /** A preference entry for the target app's app info page. */
    @Composable
    fun InfoPageEntryItem(app: ApplicationInfo) {
        val context = LocalContext.current
        var reloadState by remember { mutableIntStateOf(0) }
        val view = LocalView.current
        // Refresh list on focus gain (in case it changed externally, e.g. in split-screen)
        // TODO (b/485637560): Consider a listener style callback API for app list changes
        DisposableEffect(view) {
            val listener =
                ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                    if (hasFocus) {
                        reloadState++
                    }
                }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }

        val vdm = remember { context.getSystemService(VirtualDeviceManager::class.java) }
        val perAppConsentV2Enabled = remember {
            android.companion.virtualdevice.flags.Flags.computerControlPerAppConsentV2()
        }
        val agentsWithConsentMap =
            remember(app, reloadState) {
                getAgentsWithConsentForTarget(context, app).mapKeys { it.key.packageName }
            }
        val isTargetAllowed by
            produceState<Boolean?>(initialValue = null, app, agentsWithConsentMap) {
                value =
                    if (agentsWithConsentMap.isNotEmpty()) {
                        true
                    } else {
                        withContext(Dispatchers.IO) {
                            vdm?.isPackageTargetableForComputerControlAutomation(
                                app.packageName,
                                app.userId,
                            ) == true
                        }
                    }
            }
        if (isTargetAllowed != true) {
            return
        }
        val agentsAllowedCount =
            agentsWithConsentMap.values.count { it == ComputerControlConsentManager.ALLOWED }
        val isAlwaysAllowedByAnyAgent = agentsAllowedCount > 0
        val canNavigate = perAppConsentV2Enabled || isAlwaysAllowedByAnyAgent
        val onNavigate = if (canNavigate) navigator(app) else null
        val summary =
            if (perAppConsentV2Enabled) {
                if (agentsWithConsentMap.isNotEmpty()) {
                    context.formatString(
                        R.string.computer_control_automation_agents_allowed_flag_per_app_consent_v2,
                        "count" to agentsWithConsentMap.size,
                    )
                } else {
                    stringResource(R.string.computer_control_automation_no_agents_allowed)
                }
            } else {
                if (isAlwaysAllowedByAnyAgent) {
                    context.formatString(
                        R.string.computer_control_automation_agents_allowed,
                        "count" to agentsAllowedCount,
                    )
                } else {
                    stringResource(R.string.computer_control_automation_ask_every_time)
                }
            }

        Preference(
            object : PreferenceModel {
                override val title = stringResource(R.string.computer_control_automation_page_title)
                override val summary = { summary }
                override val enabled = { canNavigate }
                override val onClick = onNavigate
            }
        )
    }

    override fun buildEntry(arguments: Bundle?) =
        listOf(
            SettingsEntryBuilder.create(
                    "ComputerControlTargetApp",
                    SettingsPage.create(name = name, parameter = parameter, arguments = arguments),
                )
                .build()
        )
}
