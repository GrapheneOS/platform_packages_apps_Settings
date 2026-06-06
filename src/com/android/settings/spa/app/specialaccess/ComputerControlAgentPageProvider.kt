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

import android.Manifest
import android.app.role.RoleManager
import android.companion.virtual.VirtualDeviceManager
import android.companion.virtual.computercontrol.ComputerControlConsentManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.android.settings.R
import com.android.settings.spa.app.specialaccess.ComputerControlAppInfoPageProvider.COMPUTER_CONTROL_APP_INFO_PAGE
import com.android.settingslib.spa.framework.common.SettingsEntry
import com.android.settingslib.spa.framework.common.SettingsEntryBuilder
import com.android.settingslib.spa.framework.common.SettingsPage
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.compose.navigator
import com.android.settingslib.spa.framework.compose.rememberContext
import com.android.settingslib.spa.framework.compose.rememberDrawablePainter
import com.android.settingslib.spa.framework.theme.SettingsDimension
import com.android.settingslib.spa.framework.theme.SettingsRadius
import com.android.settingslib.spa.framework.theme.SettingsSpace
import com.android.settingslib.spa.framework.util.formatString
import com.android.settingslib.spa.widget.preference.ListPreferenceOption
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spa.widget.preference.Radio2
import com.android.settingslib.spa.widget.preference.ZeroStatePreference
import com.android.settingslib.spa.widget.scaffold.RegularScaffold
import com.android.settingslib.spa.widget.scaffold.SettingsScaffold
import com.android.settingslib.spa.widget.ui.Category
import com.android.settingslib.spa.widget.ui.Footer
import com.android.settingslib.spaprivileged.model.app.AppEntry
import com.android.settingslib.spaprivileged.model.app.AppListModel
import com.android.settingslib.spaprivileged.model.app.PackageManagers
import com.android.settingslib.spaprivileged.model.app.PackageManagers.hasRequestPermission
import com.android.settingslib.spaprivileged.model.app.rememberAppRepository
import com.android.settingslib.spaprivileged.model.app.toRoute
import com.android.settingslib.spaprivileged.model.app.userId
import com.android.settingslib.spaprivileged.template.app.AppList
import com.android.settingslib.spaprivileged.template.app.AppListConfig
import com.android.settingslib.spaprivileged.template.app.AppListInput
import com.android.settingslib.spaprivileged.template.app.AppListItemModel
import com.android.settingslib.spaprivileged.template.app.AppListState
import com.android.settingslib.spaprivileged.template.app.NoAppInfo
import com.android.settingslib.spaprivileged.template.common.UserProfilePager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * A page provider for the special access page listing apps that can automate other apps.
 *
 * This page displays a list of applications that have requested the
 * [Manifest.permission.ACCESS_COMPUTER_CONTROL] permission and are allowed to run automation.
 */
object ComputerControlAutomationAppListProvider : SettingsPageProvider {

    private const val PAGE_NAME = "ComputerControlPermissionPage"

    private val PAGE_PARAMETER =
        listOf(
            navArgument(PACKAGE_NAME) { type = NavType.StringType },
            navArgument(USER_ID) { type = NavType.IntType },
        )

    override val name: String = PAGE_NAME

    /** Displays the list of apps that can automate other apps. */
    @Composable
    override fun Page(arguments: Bundle?) {
        val context = LocalContext.current
        val pageViewModel: ComputerControlAutomationViewModel = viewModel {
            ComputerControlAutomationViewModel(context)
        }
        val model = pageViewModel.model
        val perAppConsentV2Enabled = remember {
            android.companion.virtualdevice.flags.Flags.computerControlPerAppConsentV2()
        }
        // Refresh list on focus gain (in case it changed externally, e.g. in split-screen)
        // TODO (b/485637560): Consider a listener style callback API for app list changes
        val view = LocalView.current
        DisposableEffect(view) {
            val listener =
                ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                    if (hasFocus) {
                        model.refresh()
                    }
                }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }
        SettingsScaffold(title = stringResource(model.pageTitleResId)) { paddingValues ->
            Box(Modifier.padding(top = paddingValues.calculateTopPadding()).fillMaxSize()) {
                UserProfilePager { userGroup ->
                    val userIds = remember(userGroup) { userGroup.userInfos.map { it.id } }
                    val hasItemsUsers by model.hasItemsUsers.collectAsState()
                    val hasItemsForThisUser =
                        remember(hasItemsUsers, userIds) { userIds.any { it in hasItemsUsers } }

                    val header =
                        @Composable {
                            if (hasItemsForThisUser) {
                                Spacer(modifier = Modifier.height(SettingsSpace.extraSmall4))
                                Text(
                                    text =
                                        stringResource(
                                            R.string.computer_control_automation_agent_list_header
                                        ),
                                    modifier =
                                        Modifier.padding(horizontal = SettingsSpace.extraSmall2),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(
                                    modifier =
                                        Modifier.height(
                                            if (perAppConsentV2Enabled) SettingsSpace.extraSmall4
                                            else SettingsSpace.small4
                                        )
                                )
                            }
                        }

                    val footer =
                        @Composable {
                            if (hasItemsForThisUser) {
                                Column(Modifier.padding(SettingsDimension.paddingSmall)) {
                                    Spacer(modifier = Modifier.height(SettingsSpace.small1))
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(SettingsDimension.itemIconSize),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(SettingsSpace.extraSmall4))
                                    AssistantLinkedRequirementFooter()
                                }
                            }
                        }

                    AppListInput(
                            config =
                                AppListConfig(
                                    userIds = userIds,
                                    showInstantApps = false,
                                    matchAnyUserForAdmin = false,
                                ),
                            listModel = model,
                            state = AppListState(showSystem = { false }, searchQuery = { "" }),
                            header = header,
                            footer = footer,
                            bottomPadding = paddingValues.calculateBottomPadding(),
                        )
                        .AppList(
                            noAppInfo =
                                NoAppInfo(
                                    icon = Icons.Filled.Apps,
                                    title =
                                        R.string.computer_control_automation_agent_list_empty_title,
                                )
                        )
                }
            }
        }
    }

    /** A preference entry for the app info page for apps that can automate. */
    @Composable
    fun InfoPageEntryItem(app: ApplicationInfo) {
        val model = rememberContext(::ComputerControlAgentPageModel)
        val isValidAgentState by
            produceState<Boolean?>(initialValue = null, app) {
                value = withContext(Dispatchers.IO) { model.isValidAgent(app) }
            }
        if (isValidAgentState != true) {
            return
        }
        // Refresh summary on focus gain (in case it changed externally, by removing/adding new
        // automatable apps through dialog)
        // TODO (b/485637560): Consider a listener style callback API for app list changes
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
        val context = LocalContext.current
        val summary = remember(app, reloadState) { model.getSummary(context, app) }
        Preference(
            object : PreferenceModel {
                override val title = stringResource(model.pageTitleResId)
                override val summary: () -> CharSequence = { summary }

                override val onClick = navigator(app)
            }
        )
    }

    /** Gets the route prefix to this page. */
    fun getAppInfoRoutePrefix() = COMPUTER_CONTROL_APP_INFO_PAGE

    @Composable
    fun navigator(app: ApplicationInfo) =
        navigator(route = "$COMPUTER_CONTROL_APP_INFO_PAGE/${app.toRoute()}")

    fun buildPageData(): SettingsPage {
        return SettingsPage.create(
            name = COMPUTER_CONTROL_APP_INFO_PAGE,
            parameter = PAGE_PARAMETER,
        )
    }

    override fun buildEntry(arguments: Bundle?): List<SettingsEntry> {
        val appListPage = SettingsPage.create(name, parameter = parameter, arguments = arguments)
        val appInfoPage = buildPageData()
        return listOf(
            SettingsEntryBuilder.createLinkFrom("AppList", appListPage)
                .setLink(toPage = appInfoPage)
                .build()
        )
    }

    fun buildAppListInjectEntry(): SettingsEntryBuilder {
        val appListPage =
            SettingsPage.create(name = PAGE_NAME, parameter = listOf(), arguments = bundleOf())
        return SettingsEntryBuilder.createInject(owner = appListPage).setUiLayoutFn {
            val listModel = rememberContext(::ComputerControlAgentPageModel)
            Preference(
                object : PreferenceModel {
                    override val title = stringResource(listModel.pageTitleResId)
                    override val onClick = navigator(route = PAGE_NAME)
                }
            )
        }
    }

    fun getAppListRoute(): String = PAGE_NAME
}

/** A page provider for the target app consent page. */
object ComputerControlTargetAppConsentPageProvider : SettingsPageProvider {
    const val COMPUTER_CONTROL_TARGET_APP_CONSENT_PAGE = "ComputerControlTargetAppConsentPage"
    private val PAGE_PARAMETER =
        listOf(
            navArgument(PACKAGE_NAME) { type = NavType.StringType },
            navArgument(USER_ID) { type = NavType.IntType },
            navArgument(TARGET_PACKAGE_NAME) { type = NavType.StringType },
        )

    override val name = COMPUTER_CONTROL_TARGET_APP_CONSENT_PAGE
    override val parameter = PAGE_PARAMETER

    override fun buildEntry(arguments: Bundle?): List<SettingsEntry> {
        val owner = SettingsPage.create(name, parameter = parameter, arguments = arguments)
        return listOf(SettingsEntryBuilder.create("TargetAppConsent", owner).build())
    }

    @Composable
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun Page(arguments: Bundle?) {
        val agentPackageName = arguments?.getString(PACKAGE_NAME)!!
        val agentUserId = arguments.getInt(USER_ID)
        val targetPackageName = arguments.getString(TARGET_PACKAGE_NAME)!!

        val agentPackageInfo =
            remember(agentPackageName, agentUserId) {
                PackageManagers.getPackageInfoAsUser(agentPackageName, agentUserId)
            } ?: return
        val targetPackageInfo =
            remember(targetPackageName, agentUserId) {
                PackageManagers.getPackageInfoAsUser(targetPackageName, agentUserId)
            } ?: return

        val agentApp = agentPackageInfo.applicationInfo!!
        val targetApp = targetPackageInfo.applicationInfo!!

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

        val appRepository = rememberAppRepository()
        val agentLabel = appRepository.produceLabel(agentApp).value
        val targetLabel = appRepository.produceLabel(targetApp).value

        val roleManager = rememberContext { context.getSystemService(RoleManager::class.java) }
        val userManager = rememberContext { context.getSystemService(UserManager::class.java) }
        val isDefaultAssistant =
            remember(agentApp.packageName, agentApp.userId, reloadState) {
                val agentUser = UserHandle.of(agentApp.userId)
                val userToCheck = userManager?.getProfileParent(agentUser) ?: agentUser
                roleManager
                    ?.getRoleHoldersAsUser(RoleManager.ROLE_ASSISTANT, userToCheck)
                    ?.contains(agentApp.packageName) ?: false
            }
        val blockAccessForNonAssistantApp = !isDefaultAssistant

        val consentController = rememberContext { ComputerControlConsentController(it, agentApp) }
        var currentConsent by
            remember(agentApp.uid, agentApp.packageName, targetPackageName, reloadState) {
                mutableIntStateOf(
                    consentController.getUserConsents()[targetPackageName]
                        ?: ComputerControlConsentManager.DEFAULT
                )
            }

        RegularScaffold(title = stringResource(R.string.computer_control_automation_page_title)) {
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(
                            horizontal = SettingsSpace.small4,
                            vertical = SettingsSpace.small1,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val agentIconSize = SettingsDimension.itemIconContainerSize
                val targetIconSize = SettingsDimension.itemIconContainerSizeSmall
                val borderWidth = SettingsSpace.extraSmall5
                val agentContainerSize = agentIconSize + borderWidth * 2
                val targetContainerSize = targetIconSize + borderWidth * 2
                val targetOffset = agentContainerSize - borderWidth
                val totalWidth = agentContainerSize + targetContainerSize - borderWidth
                val borderColor = MaterialTheme.colorScheme.surfaceContainerHighest
                Box(
                    modifier = Modifier.size(width = totalWidth, height = agentContainerSize),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier =
                            Modifier.size(agentContainerSize)
                                .background(color = borderColor, shape = CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter =
                                rememberDrawablePainter(appRepository.produceIcon(agentApp).value),
                            contentDescription =
                                appRepository.produceIconContentDescription(agentApp).value,
                            modifier = Modifier.size(agentIconSize).clip(CircleShape),
                        )
                    }
                    Box(
                        modifier =
                            Modifier.offset(x = targetOffset)
                                .size(targetContainerSize)
                                .background(color = borderColor, shape = CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter =
                                rememberDrawablePainter(appRepository.produceIcon(targetApp).value),
                            contentDescription =
                                appRepository.produceIconContentDescription(targetApp).value,
                            modifier = Modifier.size(targetIconSize).clip(CircleShape),
                        )
                    }
                }
                Spacer(Modifier.height(SettingsSpace.small1))
                Text(
                    text = agentLabel,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        stringResource(
                            R.string.computer_control_automation_target_app_sub_heading,
                            targetLabel,
                        ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = SettingsSpace.extraSmall2),
                )
            }

            Text(
                text =
                    stringResource(
                        R.string.computer_control_automation_target_app_content_heading,
                        agentLabel,
                        targetLabel,
                    ),
                modifier =
                    Modifier.padding(
                        horizontal = SettingsSpace.small3,
                        vertical = SettingsDimension.itemPaddingVertical,
                    ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (blockAccessForNonAssistantApp) {
                AssistantRequirementCard(
                    agentLabel,
                    modifier = Modifier.padding(SettingsDimension.itemPadding),
                )
                Spacer(modifier = Modifier.height(SettingsSpace.extraSmall4))
            }
            val options =
                listOf(
                    ListPreferenceOption(
                        id = ComputerControlConsentManager.ALLOWED,
                        text = stringResource(R.string.computer_control_automation_always_allow),
                    ),
                    ListPreferenceOption(
                        id = ComputerControlConsentManager.DEFAULT,
                        text = stringResource(R.string.computer_control_automation_ask_every_time),
                    ),
                    ListPreferenceOption(
                        id = ComputerControlConsentManager.NOT_ALLOWED,
                        text = stringResource(R.string.computer_control_automation_dont_allow),
                    ),
                )
            Category(modifier = Modifier.selectableGroup()) {
                for (option in options) {
                    Radio2(option, currentConsent, enabled = true) {
                        consentController.setUserConsent(targetPackageName, it)
                        currentConsent = it
                    }
                }
            }
            Footer {
                Text(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    text =
                        AnnotatedString.fromHtml(
                            stringResource(
                                R.string.computer_control_automation_target_app_footer_summary,
                                agentLabel,
                            )
                        ),
                )
                Spacer(Modifier.height(SettingsSpace.small1))
                AssistantLinkedRequirementFooter()
            }
        }
    }
}

/** A page provider for the special access page of an app that can automate other apps. */
object ComputerControlAppInfoPageProvider : SettingsPageProvider {

    const val COMPUTER_CONTROL_APP_INFO_PAGE = "ComputerControlAppInfoPage"

    private val PAGE_PARAMETER =
        listOf(
            navArgument(PACKAGE_NAME) { type = NavType.StringType },
            navArgument(USER_ID) { type = NavType.IntType },
        )

    override val name = COMPUTER_CONTROL_APP_INFO_PAGE

    override val parameter = PAGE_PARAMETER

    override fun buildEntry(arguments: Bundle?): List<SettingsEntry> {
        val owner = SettingsPage.create(name, parameter = parameter, arguments = arguments)
        return listOf(SettingsEntryBuilder.create("AllowControl", owner).build())
    }

    @Composable
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun Page(arguments: Bundle?) {
        val context = LocalContext.current
        val model = rememberContext(::ComputerControlAgentPageModel)
        val packageName = arguments?.getString(PACKAGE_NAME)!!
        val userId = arguments.getInt(USER_ID)
        val packageInfo =
            remember(packageName, userId) {
                PackageManagers.getPackageInfoAsUser(packageName, userId)
            } ?: return
        val appRepository = rememberAppRepository()
        val app = checkNotNull(packageInfo.applicationInfo)
        val appLabel = appRepository.produceLabel(app).value
        val perAppConsentV2Enabled = remember {
            android.companion.virtualdevice.flags.Flags.computerControlPerAppConsentV2()
        }

        val consentController = rememberContext { ComputerControlConsentController(it, app) }
        var reloadState by remember { mutableIntStateOf(0) }
        val roleManager = rememberContext { context.getSystemService(RoleManager::class.java) }
        val userManager = rememberContext { context.getSystemService(UserManager::class.java) }
        val isDefaultAssistant =
            remember(app.packageName, app.userId, reloadState) {
                val appUser = UserHandle.of(app.userId)
                val userToCheck = userManager?.getProfileParent(appUser) ?: appUser
                roleManager
                    ?.getRoleHoldersAsUser(RoleManager.ROLE_ASSISTANT, userToCheck)
                    ?.contains(app.packageName) ?: false
            }
        var consents by
            remember(app.uid, app.packageName, reloadState) {
                mutableStateOf(consentController.getUserConsents())
            }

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

        val hasItems =
            remember(consents, perAppConsentV2Enabled) {
                if (perAppConsentV2Enabled) {
                    consents.isNotEmpty()
                } else {
                    consentController.getAllowedApps(consents).isNotEmpty()
                }
            }

        // Custom composable layout for the app info page to support centered app description
        // without any app version information and custom header layout.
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
                    )
                }
                Text(
                    text =
                        stringResource(
                            if (isDefaultAssistant) model.subHeadingResId
                            else model.subHeadingResIdForNonAssistant,
                            appLabel,
                        ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier.padding(
                            horizontal = SettingsSpace.small3,
                            vertical = SettingsDimension.itemPaddingVertical,
                        ),
                )
                if (!isDefaultAssistant && hasItems) {
                    AssistantRequirementCard(
                        appLabel,
                        modifier = Modifier.padding(SettingsDimension.itemPadding),
                    )
                }
            }

        val footer =
            @Composable {
                if (hasItems) {
                    Footer {
                        if (!perAppConsentV2Enabled) {
                            Text(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                                text =
                                    AnnotatedString.fromHtml(
                                        stringResource(
                                            R.string.computer_control_automation_footer_info
                                        )
                                    ),
                            )
                            Spacer(Modifier.height(SettingsSpace.small1))
                        }
                        Text(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            text =
                                AnnotatedString.fromHtml(
                                    stringResource(model.footerResId, appLabel)
                                ),
                        )
                        Spacer(Modifier.height(SettingsSpace.small1))
                        AssistantLinkedRequirementFooter()
                    }
                }
            }

        RegularScaffold(
            title = stringResource(model.pageTitleResId),
            actions = {
                if (perAppConsentV2Enabled && hasItems) {
                    AgentAppInfoSettingsMoreOptions(
                        onReset = {
                            consentController.clearAllUserConsents()
                            consents = emptyMap()
                            reloadState++
                            val removeAllMessage =
                                context.getString(
                                    R.string
                                        .computer_control_automation_automatable_all_apps_removed
                                )
                            Toast.makeText(context, removeAllMessage, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            },
        ) {
            header()
            if (!hasItems) {
                Spacer(modifier = Modifier.height(SettingsSpace.small1))
                ZeroStatePreference(
                    icon = Icons.Filled.Apps,
                    text =
                        stringResource(
                            R.string.computer_control_automation_target_list_of_agent_empty_title,
                            appLabel,
                        ),
                )
            } else {
                packageInfo.applicationInfo?.let {
                    if (perAppConsentV2Enabled) {
                        PerAppConsentV2Content(app, consents)
                    } else {
                        PerAppConsentV1Content(
                            app,
                            consents,
                            onConsentsChange = { consents = it },
                            isDefaultAssistant,
                        )
                    }
                }
            }
            footer()
        }
    }

    @Composable
    private fun AgentAppInfoSettingsMoreOptions(onReset: () -> Unit) {
        var showMenu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { showMenu = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription =
                        stringResource(R.string.computer_control_automation_more_options),
                )
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.computer_control_automation_clear_all_apps))
                    },
                    onClick = {
                        onReset()
                        showMenu = false
                    },
                )
            }
        }
    }

    /** The content of the special access page with per app consent enabled. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun PerAppConsentV1Content(
        app: ApplicationInfo,
        consents: Map<String, Int>,
        onConsentsChange: (Map<String, Int>) -> Unit,
        isTargetListEnabled: Boolean,
    ) {
        val context = LocalContext.current
        val consentController = rememberContext { ComputerControlConsentController(it, app) }
        val displayApps = remember(consents) { consentController.getAllowedApps(consents) }
        if (displayApps.isNotEmpty()) {
            // Allowed app list header
            Text(
                text =
                    stringResource(
                        R.string.computer_control_automation_automatable_app_list_header
                    ),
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
            // Allowed app list
            Category {
                Column(modifier = Modifier.fillMaxWidth()) {
                    displayApps.forEachIndexed { index, targetApp ->
                        val removeMessage =
                            stringResource(
                                R.string.computer_control_automation_automatable_app_removed
                            )
                        AllowedAutomatableAppListItem(
                            app = targetApp,
                            enabled = isTargetListEnabled,
                            shape = getAppItemShape(index, displayApps.size),
                        ) {
                            consentController.removeUserConsent(targetApp.packageName)
                            onConsentsChange(consents - targetApp.packageName)
                            Toast.makeText(context, removeMessage, Toast.LENGTH_SHORT).show()
                        }

                        if (index < displayApps.size - 1) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
            // Remove all button
            val removeAllMessage =
                stringResource(R.string.computer_control_automation_automatable_all_apps_removed)
            Button(
                onClick = {
                    consentController.clearAllUserConsents()
                    onConsentsChange(emptyMap())
                    Toast.makeText(context, removeAllMessage, Toast.LENGTH_SHORT).show()
                },
                modifier =
                    Modifier.heightIn(min = SettingsDimension.preferenceMinHeight)
                        .padding(SettingsDimension.itemPadding),
                shape = RoundedCornerShape(SettingsRadius.extraLarge1),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceBright,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Text(text = stringResource(R.string.computer_control_automation_clear_all_apps))
            }
        }
    }

    /** The content of the special access page with per app consent v2 enabled. */
    @Composable
    private fun PerAppConsentV2Content(app: ApplicationInfo, consents: Map<String, Int>) {
        val consentController = rememberContext { ComputerControlConsentController(it, app) }
        val allowedApps =
            remember(consents) {
                consentController.getDisplayApps(
                    consents.filterValues { it == ComputerControlConsentManager.ALLOWED }.keys
                )
            }
        val deniedApps =
            remember(consents) {
                consentController.getDisplayApps(
                    consents.filterValues { it == ComputerControlConsentManager.NOT_ALLOWED }.keys
                )
            }
        val askEveryTimeApps =
            remember(consents) {
                consentController.getDisplayApps(
                    consents.filterValues { it == ComputerControlConsentManager.DEFAULT }.keys
                )
            }

        if (allowedApps.isNotEmpty() || deniedApps.isNotEmpty() || askEveryTimeApps.isNotEmpty()) {
            ConsentedAppList(
                title = stringResource(R.string.computer_control_automation_always_allowed),
                apps = allowedApps,
                agentApp = app,
            )
            ConsentedAppList(
                title = stringResource(R.string.computer_control_automation_ask_every_time),
                apps = askEveryTimeApps,
                agentApp = app,
            )
            ConsentedAppList(
                title = stringResource(R.string.computer_control_automation_never_allowed),
                apps = deniedApps,
                agentApp = app,
            )
        }
    }

    /** A list of consented apps. */
    @Composable
    private fun ConsentedAppList(
        title: String,
        apps: List<ApplicationInfo>,
        agentApp: ApplicationInfo,
    ) {
        if (apps.isEmpty()) {
            return
        }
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
                apps.forEachIndexed { index, targetApp ->
                    val appRepository = rememberAppRepository()
                    val label = appRepository.produceLabel(targetApp).value
                    Preference(
                        object : PreferenceModel {
                            override val title = label
                            override val icon = @Composable { AppIcon(app = targetApp) }
                            override val onClick =
                                navigator(
                                    route =
                                        "${ComputerControlTargetAppConsentPageProvider.COMPUTER_CONTROL_TARGET_APP_CONSENT_PAGE}/" +
                                            "${agentApp.toRoute()}/${targetApp.packageName}"
                                )
                        }
                    )
                    if (index < apps.size - 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

/**
 * The model for the computer control special access agent pages.
 *
 * This model is also responsible for loading the list of apps that have requested the
 * [Manifest.permission.ACCESS_COMPUTER_CONTROL] permission and is allowed to automate other apps.
 */
class ComputerControlAgentPageModel(private val context: Context) :
    AppListModel<ComputerControlAgentRecord> {
    private val roleManager = context.getSystemService(RoleManager::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val vdm = context.getSystemService(VirtualDeviceManager::class.java)
    private var hasDefaultAssistant = false
    val permission = Manifest.permission.ACCESS_COMPUTER_CONTROL
    val hasItemsUsers = MutableStateFlow<Set<Int>>(emptySet())

    val pageTitleResId = R.string.computer_control_automation_page_title
    val perAppConsentV2Enabled =
        android.companion.virtualdevice.flags.Flags.computerControlPerAppConsentV2()
    val subHeadingResId = R.string.computer_control_automation_sub_heading
    val subHeadingResIdForNonAssistant =
        R.string.computer_control_automation_sub_heading_non_default_assistant

    val footerResId =
        if (perAppConsentV2Enabled) {
            R.string.computer_control_automation_footer_summary_flag_per_app_consent_v2
        } else {
            R.string.computer_control_automation_footer_summary
        }

    private val refreshFlow = MutableStateFlow(0)

    fun refresh() {
        refreshFlow.update { it + 1 }
    }

    override fun getComparator(option: Int): Comparator<AppEntry<ComputerControlAgentRecord>> =
        compareByDescending<AppEntry<ComputerControlAgentRecord>> { it.record.isDefaultAssistant }
            .then(super.getComparator(option))

    @Composable
    override fun AppListItemModel<ComputerControlAgentRecord>.AppItem() {
        val onClick = ComputerControlAutomationAppListProvider.navigator(app = record.app)
        Preference(
            remember(record) {
                object : PreferenceModel {
                    override val title = label
                    override val summary = this@AppItem.summary
                    override val icon = @Composable { AppIcon(app = record.app) }
                    override val onClick = onClick
                }
            }
        )
    }

    @Composable
    override fun getSummary(option: Int, record: ComputerControlAgentRecord): (() -> CharSequence) {
        val context = LocalContext.current
        val summary = getSummary(context, record.app)
        return { summary }
    }

    override fun getGroupTitle(option: Int, record: ComputerControlAgentRecord): String? {
        if (!perAppConsentV2Enabled) {
            return null
        }
        return if (record.isDefaultAssistant) {
            context.getString(R.string.computer_control_automation_default_digital_assistant)
        } else if (hasDefaultAssistant) {
            context.getString(R.string.computer_control_automation_other_digital_assistants)
        } else {
            context.getString(R.string.computer_control_automation_digital_assistants)
        }
    }

    fun getSummary(context: Context, app: ApplicationInfo): String {
        val consentController = ComputerControlConsentController(context, app)
        val consents = consentController.getUserConsents()
        val count = consents.filterValues { it == ComputerControlConsentManager.ALLOWED }.size
        if (count == 0) {
            return context.getString(R.string.computer_control_automation_no_apps_allowed)
        }
        return context.formatString(
            R.string.computer_control_automation_apps_allowed,
            "count" to count,
        )
    }

    internal fun isValidAgent(app: ApplicationInfo): Boolean {
        if (!app.hasRequestPermission(permission)) {
            return false
        }
        return vdm?.isPackageApprovedToRunComputerControlAutomation(app.packageName, app.userId) ==
            true
    }

    override fun transform(
        userIdFlow: Flow<Int>,
        appListFlow: Flow<List<ApplicationInfo>>,
    ): Flow<List<ComputerControlAgentRecord>> =
        combine(userIdFlow, appListFlow, refreshFlow) { userId, appList, _ ->
                val user = UserHandle.of(userId)
                val userToCheck = userManager?.getProfileParent(user) ?: user
                val defaultAssistantPackage =
                    roleManager?.getRoleHoldersAsUser(RoleManager.ROLE_ASSISTANT, userToCheck)
                        ?: emptyList()
                val records =
                    appList
                        .filter { app -> isValidAgent(app) }
                        .map {
                            ComputerControlAgentRecord(
                                app = it,
                                isDefaultAssistant =
                                    defaultAssistantPackage.contains(it.packageName),
                            )
                        }
                hasDefaultAssistant = records.any { it.isDefaultAssistant }
                userId to records
            }
            .onEach { (userId, result) ->
                hasItemsUsers.update { if (result.isNotEmpty()) it + userId else it - userId }
            }
            .map { it.second }
            .flowOn(Dispatchers.IO)
}

class ComputerControlAutomationViewModel(context: Context) : ViewModel() {
    val model = ComputerControlAgentPageModel(context)
}
