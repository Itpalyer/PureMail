package com.puremail.app.ui.navigation

import android.app.Activity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.puremail.app.data.mock.MessageDetailExtra
import com.puremail.app.data.mock.MockMailRepository
import com.puremail.app.ui.accounts.AccountDetailScreen
import com.puremail.app.ui.accounts.AddAccountScreen
import com.puremail.app.ui.attachments.AttachmentFileOpener
import com.puremail.app.ui.attachments.AttachmentsScreen
import com.puremail.app.ui.calendar.CalendarScreen
import com.puremail.app.ui.composer.ComposeScreen
import com.puremail.app.ui.contacts.ContactsScreen
import com.puremail.app.ui.detail.MessageDetailScreen
import com.puremail.app.ui.inbox.DualPaneDrawerContent
import com.puremail.app.ui.inbox.FilterBottomSheet
import com.puremail.app.ui.inbox.InboxScreen
import com.puremail.app.ui.inbox.ThreadGroupScreen
import com.puremail.app.ui.settings.AboutScreen
import com.puremail.app.ui.settings.SettingsScreen
import com.puremail.app.ui.settings.SignatureSettingsScreen
import com.puremail.app.ui.state.PureMailViewModel
import com.puremail.core.designsystem.component.SwipeBackContainer
import com.puremail.core.designsystem.theme.LocalAppLanguage
import com.puremail.core.designsystem.theme.LocalIsEnglish
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailTheme
import com.puremail.core.designsystem.theme.ResolvedLanguage
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.model.FolderType
import kotlinx.coroutines.launch

private object PureMailRoutes {
    const val INBOX = "inbox"
    const val CONTACTS = "contacts"
    const val CALENDAR = "calendar"
    const val ATTACHMENTS = "attachments"
    const val SETTINGS = "settings"
    const val SIGNATURES = "signatures"
    const val ABOUT = "about"
    const val ADD_ACCOUNT = "add_account"
    const val ACCOUNT_DETAIL = "account_detail/{accountId}"
    const val THREAD_GROUP = "thread/{repId}"
    const val DETAIL = "detail/{messageId}?threadRepId={threadRepId}"
    const val COMPOSE = "compose?to={to}&subject={subject}"

    fun accountDetail(accountId: Long) = "account_detail/$accountId"
    fun threadGroup(repId: Long) = "thread/$repId"
    fun detail(messageId: Long, threadRepId: Long = -1L) = "detail/$messageId?threadRepId=$threadRepId"
    fun compose(to: String = "", subject: String = "") =
        "compose?to=${android.net.Uri.encode(to)}&subject=${android.net.Uri.encode(subject)}"
}

/**
 * PureMail 全局根容器：
 * - 所有页面切换采用横向视差滑动转场；
 * - 所有叠加页包裹 SwipeBackContainer 支持跟手右滑返回；
 * - 串联双栏抽屉、收件箱、联系人、附件中心、设置、添加邮箱/扫码、详情与写信页。
 */
@Composable
fun PureMailAppRoot(
    viewModel: PureMailViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isLoadingOlder by viewModel.isLoadingOlder.collectAsStateWithLifecycle()
    val downloadingAttachmentIds by viewModel.downloadingAttachmentIds.collectAsStateWithLifecycle()
    val isInitialized by viewModel.isInitialized.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val isAtInbox = backStackEntry?.destination?.route == PureMailRoutes.INBOX

    val resolvedLang = uiState.settings.appLanguage.resolve()
    val isEnglish = resolvedLang != ResolvedLanguage.ZH

    CompositionLocalProvider(
        LocalAppLanguage provides resolvedLang,
        LocalIsEnglish provides isEnglish,
    ) {
        PureMailTheme(themeMode = uiState.settings.themeMode) {
            val isDarkTheme = PureMailColors.IsDark
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }
            }
            PureMailAppContent(
                uiState = uiState,
                isSyncing = isSyncing,
                isLoadingOlder = isLoadingOlder,
                downloadingAttachmentIds = downloadingAttachmentIds,
                isInitialized = isInitialized,
                isAtInbox = isAtInbox,
                navController = navController,
                viewModel = viewModel,
                context = context,
            )
        }
    }
}

@Composable
private fun PureMailAppContent(
    uiState: com.puremail.app.ui.state.PureMailUiState,
    isSyncing: Boolean,
    isLoadingOlder: Boolean,
    downloadingAttachmentIds: Set<Long>,
    isInitialized: Boolean,
    isAtInbox: Boolean,
    navController: androidx.navigation.NavHostController,
    viewModel: PureMailViewModel,
    context: android.content.Context,
) {

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showFilterSheet by remember { mutableStateOf(false) }

    fun showTip(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun showUndoTip(message: String, onUndo: () -> Unit) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndo()
            }
        }
    }

    // 0. 冷启动首帧尚未从 Room/DataStore 真正加载完成时，展示主题启动过渡页，彻底杜绝闪现「添加账号」引导页
    if (!uiState.isLoaded || !isInitialized) {
        PureMailStartupSplash()
        return
    }

    // 首次启动无任何已绑定账号时，直接进入图一风格「添加账号」引导页（含 Thunderbird 扫码）
    if (uiState.accounts.isEmpty()) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AddAccountScreen(
                    qrPayloadParser = viewModel.qrPayloadParser,
                    canNavigateBack = false,
                    onClose = {},
                    onManualAccountAdded = { input ->
                        viewModel.addManualAccount(
                            email = input.email,
                            displayName = input.displayName,
                            providerTag = input.providerTag,
                            incomingProtocol = input.incomingProtocol,
                            incomingHost = input.incomingHost,
                            incomingPort = input.incomingPort,
                            outgoingHost = input.outgoingHost,
                            outgoingPort = input.outgoingPort,
                            password = input.password,
                            syncAfterAdd = true,
                            onSyncDone = ::showTip,
                        )
                    },
                    onThunderbirdAccountsImported = { tbAccounts ->
                        viewModel.importThunderbirdAccounts(
                            accounts = tbAccounts,
                            onDone = { count -> showTip("已从 Thunderbird 导入 $count 个账号，正在同步邮件…") },
                            onSyncDone = ::showTip,
                        )
                    },
                )
            }
        }
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isAtInbox,
        drawerContent = {
            DualPaneDrawerContent(
                accounts = uiState.accounts,
                selectedAccountId = uiState.selectedAccountId,
                quickFolders = uiState.quickFolders,
                systemFolders = uiState.systemFolders,
                customFolders = uiState.customFoldersForSelection,
                selectedFolderId = uiState.selectedFolderId,
                onSelectAccount = { accountId ->
                    viewModel.selectAccount(accountId)
                },
                onSelectFolder = { folder ->
                    viewModel.selectFolder(folder)
                    scope.launch { drawerState.close() }
                },
                onAddAccountClick = {
                    scope.launch { drawerState.close() }
                    navController.navigate(PureMailRoutes.ADD_ACCOUNT)
                },
                onOpenContacts = {
                    scope.launch { drawerState.close() }
                    navController.navigate(PureMailRoutes.CONTACTS)
                },
                onOpenCalendar = {
                    scope.launch { drawerState.close() }
                    navController.navigate(PureMailRoutes.CALENDAR)
                },
                onOpenAttachments = {
                    scope.launch { drawerState.close() }
                    navController.navigate(PureMailRoutes.ATTACHMENTS)
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    navController.navigate(PureMailRoutes.SETTINGS)
                },
                onEditFoldersClick = {
                    showTip("已自动同步各邮箱服务器自建文件夹")
                },
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = PureMailRoutes.INBOX,
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        )
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            targetOffset = { it / 4 },
                        ) + fadeOut(animationSpec = tween(220), targetAlpha = 0.88f)
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            initialOffset = { it / 4 },
                        ) + fadeIn(animationSpec = tween(220), initialAlpha = 0.88f)
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        )
                    },
                ) {
                    composable(PureMailRoutes.INBOX) {
                        InboxScreen(
                            uiState = uiState,
                            isSyncing = isSyncing,
                            isLoadingOlder = isLoadingOlder,
                            onRefresh = { viewModel.syncNow(::showTip) },
                            onLoadOlderMessages = { viewModel.loadOlderMessages(::showTip) },
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onToggleSearch = viewModel::setSearchActive,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onToggleUnread = viewModel::toggleUnreadFilter,
                            onToggleStarred = viewModel::toggleStarredFilter,
                            onToggleAttachment = viewModel::toggleAttachmentFilter,
                            onOpenFilterSheet = { showFilterSheet = true },
                            onMessageClick = { messageId ->
                                val group = uiState.threadGroupsByRepresentativeId[messageId]
                                if (group != null && group.size > 1) {
                                    navController.navigate(PureMailRoutes.threadGroup(messageId))
                                } else {
                                    viewModel.markMessageRead(messageId, true)
                                    navController.navigate(PureMailRoutes.detail(messageId))
                                }
                            },
                            onToggleMessageStar = viewModel::toggleMessageStar,
                            onSwipeToggleRead = { id, read ->
                                viewModel.markMessageRead(id, read)
                                showUndoTip(if (read) "已标为已读" else "已标为未读") {
                                    viewModel.markMessageRead(id, !read)
                                }
                            },
                            onSwipeDelete = { id ->
                                viewModel.deleteMessage(id) { permanent ->
                                    if (permanent) {
                                        showTip("已彻底删除邮件")
                                    } else {
                                        showUndoTip("已移至「已删除邮件」") {
                                            viewModel.restoreMessage(id)
                                        }
                                    }
                                }
                            },
                            onBatchMarkRead = { ids, markRead ->
                                viewModel.markMessagesRead(ids, markRead)
                                showTip(if (markRead) "已将 ${ids.size} 封邮件标为已读" else "已将 ${ids.size} 封邮件标为未读")
                            },
                            onBatchStar = { ids, starred ->
                                viewModel.starMessages(ids, starred)
                                showTip(if (starred) "已为 ${ids.size} 封邮件添加星标" else "已取消 ${ids.size} 封邮件星标")
                            },
                            onBatchMove = { ids, targetFolderId, targetFolderName ->
                                viewModel.moveMessagesToFolder(ids, targetFolderId)
                                showTip("已将 ${ids.size} 封邮件移至「$targetFolderName」")
                            },
                            onBatchArchive = { ids ->
                                viewModel.archiveMessages(ids)
                                showTip("已将 ${ids.size} 封邮件移至「归档邮件」")
                            },
                            onBatchRestore = { ids ->
                                viewModel.restoreMessages(ids)
                                showTip("已撤销删除，恢复 ${ids.size} 封邮件至收件箱")
                            },
                            onBatchDelete = { ids ->
                                viewModel.deleteMessages(ids) { count ->
                                    showTip("已处理 $count 封邮件")
                                }
                            },
                            onBatchPermanentDelete = { ids ->
                                viewModel.permanentlyDeleteMessages(ids) { count ->
                                    showTip("已彻底删除 $count 封邮件")
                                }
                            },
                            onComposeClick = { navController.navigate(PureMailRoutes.compose()) },
                            onOpenSettings = { navController.navigate(PureMailRoutes.SETTINGS) },
                            onOpenAttachments = { navController.navigate(PureMailRoutes.ATTACHMENTS) },
                        )
                    }

                    composable(PureMailRoutes.CONTACTS) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            ContactsScreen(
                                contacts = uiState.contacts,
                                syncProfiles = uiState.syncProfiles,
                                onClose = { navController.popBackStack() },
                                onToggleVip = { contactId ->
                                    viewModel.toggleContactVip(contactId)
                                    showTip("已更新 VIP 联系人状态")
                                },
                                onComposeToContact = { contact ->
                                    navController.navigate(PureMailRoutes.compose(to = contact.email))
                                },
                                onAddContact = { name, email, note ->
                                    viewModel.addContact(name, email, note)
                                    showTip("已添加联系人：$email")
                                },
                                onDeleteContact = { contactId ->
                                    viewModel.deleteContact(contactId)
                                    showTip("已删除联系人")
                                },
                                onAddSyncProfile = { name, protocol, url, user, pwd, syncCal, syncContacts ->
                                    viewModel.addAndSyncExternalProfile(name, protocol, url, user, pwd, syncCal, syncContacts, ::showTip)
                                },
                                onSyncProfileNow = { profileId ->
                                    viewModel.syncExternalProfile(profileId, ::showTip)
                                },
                                onDeleteSyncProfile = viewModel::deleteSyncProfile,
                            )
                        }
                    }

                    composable(PureMailRoutes.CALENDAR) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            CalendarScreen(
                                events = uiState.calendarEvents,
                                syncProfiles = uiState.syncProfiles,
                                hasCalendarPermission = viewModel.hasCalendarPermissions(),
                                onClose = { navController.popBackStack() },
                                onSaveEvent = { ev, syncPhone ->
                                    viewModel.saveCalendarEvent(ev, syncPhone, ::showTip)
                                },
                                onToggleTaskCompleted = viewModel::toggleCalendarTaskCompleted,
                                onDeleteEvent = { id ->
                                    viewModel.deleteCalendarEvent(id)
                                    showTip("已删除日程")
                                },
                                onExportEventToPhone = { ev ->
                                    viewModel.exportEventToPhone(ev, ::showTip)
                                },
                                onImportFromPhoneCalendar = {
                                    viewModel.importFromPhoneCalendar(::showTip)
                                },
                                onExportToPhoneCalendar = {
                                    viewModel.exportToPhoneCalendar(::showTip)
                                },
                                onSyncPhoneCalendarBidirectional = {
                                    viewModel.syncPhoneCalendar(::showTip)
                                },
                                onAddSyncProfile = { name, protocol, url, user, pwd, syncCal, syncContacts ->
                                    viewModel.addAndSyncExternalProfile(name, protocol, url, user, pwd, syncCal, syncContacts, ::showTip)
                                },
                                onSyncProfileNow = { profileId ->
                                    viewModel.syncExternalProfile(profileId, ::showTip)
                                },
                                onDeleteSyncProfile = viewModel::deleteSyncProfile,
                            )
                        }
                    }

                    composable(PureMailRoutes.ATTACHMENTS) {
                        var attachmentSelectionMode by remember { mutableStateOf(false) }
                        SwipeBackContainer(
                            enabled = !attachmentSelectionMode,
                            onBack = { navController.popBackStack() },
                        ) {
                            AttachmentsScreen(
                                uiState = uiState,
                                downloadingAttachmentIds = downloadingAttachmentIds,
                                onClose = { navController.popBackStack() },
                                onSelectionModeChanged = { attachmentSelectionMode = it },
                                onSelectCategory = viewModel::selectAttachmentCategory,
                                onSearchQueryChange = viewModel::updateAttachmentSearchQuery,
                                onSelectSortOrder = viewModel::setAttachmentSortOrder,
                                onDownloadClick = { attId ->
                                    val attName = uiState.visibleAttachments.firstOrNull { it.id == attId }?.fileName ?: "附件"
                                    viewModel.downloadAttachment(
                                        attachmentId = attId,
                                        onStart = { showTip("正在下载附件：$attName…") },
                                        onReady = { file -> showTip("附件下载完成：${file.name}") },
                                        onError = ::showTip,
                                    )
                                },
                                onBatchDownload = { ids ->
                                    showTip("正在批量下载 ${ids.size} 个附件…")
                                    viewModel.batchDownloadAttachments(ids) { count ->
                                        showTip("已完成 $count 个附件下载")
                                    }
                                },
                                onBatchDelete = { ids ->
                                    viewModel.deleteAttachments(ids)
                                    showTip("已删除 ${ids.size} 个附件记录")
                                },
                                onAttachmentClick = { att ->
                                    viewModel.downloadAttachment(
                                        attachmentId = att.id,
                                        onStart = { showTip("正在下载附件：${att.fileName}…") },
                                        onReady = { file ->
                                            AttachmentFileOpener.openFile(context, file, att.mimeType)
                                                .onFailure { showTip("已保存至本地，但系统未找到可打开此类型的应用") }
                                        },
                                        onError = ::showTip,
                                    )
                                },
                            )
                        }
                    }

                    composable(PureMailRoutes.SETTINGS) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            SettingsScreen(
                                uiState = uiState,
                                onClose = { navController.popBackStack() },
                                onAccountClick = { accountId ->
                                    navController.navigate(PureMailRoutes.accountDetail(accountId))
                                },
                                onAddAccountClick = { navController.navigate(PureMailRoutes.ADD_ACCOUNT) },
                                onCyclePreviewLines = viewModel::cyclePreviewLines,
                                onCycleSyncBatchSize = viewModel::cycleSyncBatchSize,
                                onNewMailNotifyChange = viewModel::setNewMailNotificationEnabled,
                                onSyncIntervalChange = viewModel::setSyncIntervalMinutes,
                                onAddFilterRule = { kw, act ->
                                    viewModel.addFilterRule(kw, act)
                                    showTip("已添加过滤规则：$kw")
                                },
                                onRemoveFilterRule = viewModel::removeFilterRule,
                                onAddBlockedSender = { sender ->
                                    viewModel.addBlockedSender(sender)
                                    showTip("已加入黑名单：$sender")
                                },
                                onRemoveBlockedSender = viewModel::removeBlockedSender,
                                onToggleThreadingRule = viewModel::toggleThreadingRule,
                                onSelectThemeMode = viewModel::setThemeMode,
                                onSelectAppLanguage = viewModel::setAppLanguage,
                                onOpenSignatures = { navController.navigate(PureMailRoutes.SIGNATURES) },
                                onShowAvatarChange = viewModel::setShowAvatarInList,
                                onAiMasterChange = viewModel::setAiMasterEnabled,
                                onAiSummaryChange = viewModel::setAiSummaryEnabled,
                                onAiTranslateChange = viewModel::setAiTranslateEnabled,
                                onCycleAiTranslateLanguage = viewModel::cycleAiTranslateTargetLanguage,
                                onAiSmartNamingChange = viewModel::setAiSmartNamingEnabled,
                                onSaveAiApiConfig = viewModel::updateAiApiConfig,
                                onCheckUpdate = viewModel::checkGithubUpdate,
                                onOpenAbout = { navController.navigate(PureMailRoutes.ABOUT) },
                                onPlaceholderToast = ::showTip,
                            )
                        }
                    }

                    composable(PureMailRoutes.SIGNATURES) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            SignatureSettingsScreen(
                                signatureEnabled = uiState.settings.signatureEnabled,
                                signatures = uiState.settings.signatures,
                                defaultSignatureId = uiState.settings.defaultSignatureId,
                                accounts = uiState.accounts,
                                onClose = { navController.popBackStack() },
                                onToggleEnabled = viewModel::setSignatureEnabled,
                                onSaveSignature = { sig, setDefault ->
                                    viewModel.saveSignature(sig, setDefault)
                                    showTip("已保存签名：${sig.name}")
                                },
                                onSetDefaultSignature = { sigId ->
                                    viewModel.setDefaultSignature(sigId)
                                    showTip("已设为默认签名")
                                },
                                onDeleteSignature = { sigId ->
                                    viewModel.deleteSignature(sigId)
                                    showTip("已删除签名")
                                },
                                onShowTip = ::showTip,
                            )
                        }
                    }

                    composable(PureMailRoutes.ABOUT) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            AboutScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    composable(PureMailRoutes.ADD_ACCOUNT) {
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            AddAccountScreen(
                                qrPayloadParser = viewModel.qrPayloadParser,
                                canNavigateBack = true,
                                onClose = { navController.popBackStack() },
                                onManualAccountAdded = { input ->
                                    viewModel.addManualAccount(
                                        email = input.email,
                                        displayName = input.displayName,
                                        providerTag = input.providerTag,
                                        incomingProtocol = input.incomingProtocol,
                                        incomingHost = input.incomingHost,
                                        incomingPort = input.incomingPort,
                                        outgoingHost = input.outgoingHost,
                                        outgoingPort = input.outgoingPort,
                                        password = input.password,
                                        syncAfterAdd = true,
                                        onSyncDone = ::showTip,
                                    )
                                    navController.popBackStack()
                                    showTip("已添加 ${input.email}，正在同步邮件…")
                                },
                                onThunderbirdAccountsImported = { tbAccounts ->
                                    viewModel.importThunderbirdAccounts(
                                        accounts = tbAccounts,
                                        onDone = { count -> showTip("已从 Thunderbird 导入 $count 个账号，正在同步邮件…") },
                                        onSyncDone = ::showTip,
                                    )
                                    navController.popBackStack()
                                },
                            )
                        }
                    }

                    composable(
                        route = PureMailRoutes.ACCOUNT_DETAIL,
                        arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
                    ) { entry ->
                        val accountId = entry.arguments?.getLong("accountId") ?: -1L
                        val account = uiState.accounts.firstOrNull { it.id == accountId }
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            AccountDetailScreen(
                                account = account,
                                loadServerEntity = viewModel::loadAccountEntity,
                                onBack = { navController.popBackStack() },
                                onAddAlias = { accId, label, email ->
                                    viewModel.addAccountAlias(accId, label, email)
                                    showTip("已添加多账户别名：$label ($email)")
                                },
                                onSetDefaultAlias = { accId, aliasId ->
                                    viewModel.setDefaultAlias(accId, aliasId)
                                    showTip("已切换默认发件别名")
                                },
                                onDeleteAlias = { aliasId ->
                                    viewModel.deleteAccountAlias(aliasId)
                                    showTip("已移除该发件别名")
                                },
                                onDeleteAccount = { accId ->
                                    viewModel.deleteAccount(accId)
                                    navController.popBackStack()
                                    showTip("已移除邮箱账号")
                                },
                            )
                        }
                    }

                    composable(
                        route = PureMailRoutes.THREAD_GROUP,
                        arguments = listOf(navArgument("repId") { type = NavType.LongType }),
                    ) { entry ->
                        val repId = entry.arguments?.getLong("repId") ?: -1L
                        val groupMessages = uiState.threadGroupsByRepresentativeId[repId].orEmpty()
                        val groupTitle = groupMessages.firstOrNull()?.subject ?: "聚合邮件"
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            ThreadGroupScreen(
                                title = groupTitle,
                                messages = groupMessages,
                                showAvatar = uiState.settings.showAvatarInList,
                                previewLines = uiState.settings.previewLines,
                                onBack = { navController.popBackStack() },
                                onMessageClick = { msgId ->
                                    viewModel.markMessageRead(msgId, true)
                                    navController.navigate(PureMailRoutes.detail(msgId, threadRepId = repId))
                                },
                                onToggleStar = viewModel::toggleMessageStar,
                            )
                        }
                    }

                    composable(
                        route = PureMailRoutes.DETAIL,
                        arguments = listOf(
                            navArgument("messageId") { type = NavType.LongType },
                            navArgument("threadRepId") {
                                type = NavType.LongType
                                defaultValue = -1L
                            },
                        ),
                    ) { entry ->
                        val initialMessageId = entry.arguments?.getLong("messageId") ?: -1L
                        val threadRepId = entry.arguments?.getLong("threadRepId") ?: -1L
                        val navList = remember(threadRepId, uiState.threadGroupsByRepresentativeId, uiState.visibleMessages, uiState.allMessages, initialMessageId) {
                            val base = if (threadRepId > 0L) {
                                uiState.threadGroupsByRepresentativeId[threadRepId].orEmpty()
                            } else {
                                uiState.visibleMessages
                            }
                            if (base.any { it.id == initialMessageId }) {
                                base
                            } else {
                                listOfNotNull(uiState.allMessages.firstOrNull { it.id == initialMessageId }) + base
                            }
                        }
                        val initialIndex = remember(initialMessageId, navList) {
                            navList.indexOfFirst { it.id == initialMessageId }.coerceAtLeast(0)
                        }
                        val pagerState = rememberPagerState(
                            initialPage = initialIndex,
                            pageCount = { navList.size.coerceAtLeast(1) },
                        )

                        // 顺滑翻页到上一封 / 下一封时自动标记当前邮件已读
                        LaunchedEffect(pagerState.currentPage, navList) {
                            val currentMsg = navList.getOrNull(pagerState.currentPage)
                            if (currentMsg != null && !currentMsg.isRead) {
                                viewModel.markMessageRead(currentMsg.id, true)
                            }
                        }

                        // HorizontalPager 原生顺滑左右滑动：往左滑是下一封，往右滑是上一封
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val pageMessage = navList.getOrNull(page)
                            val pageMsgId = pageMessage?.id ?: initialMessageId
                            val fullMessage = uiState.allMessages.firstOrNull { it.id == pageMsgId } ?: pageMessage
                            var detailExtra by remember(pageMsgId) { mutableStateOf<MessageDetailExtra?>(null) }
                            LaunchedEffect(pageMsgId, fullMessage) {
                                detailExtra = fullMessage?.let { viewModel.loadMessageDetailExtra(it) }
                            }
                            val msgAttachments = uiState.visibleAttachments.filter { it.messageId == pageMsgId }
                            val isInTrash = fullMessage?.folderId == MockMailRepository.FOLDER_TRASH

                            MessageDetailScreen(
                                message = fullMessage,
                                detailExtra = detailExtra ?: fullMessage?.let {
                                    MessageDetailExtra(
                                        messageId = it.id,
                                        toAddresses = emptyList(),
                                        bodyParagraphs = emptyList(),
                                        isBodyLoaded = false,
                                    )
                                },
                                attachments = msgAttachments,
                                downloadingAttachmentIds = downloadingAttachmentIds,
                                isInTrash = isInTrash,
                                isImageOriginTrusted = fullMessage?.let {
                                    uiState.settings.isImageOriginTrusted(it.senderEmail)
                                } ?: false,
                                aiSummaryEnabled = uiState.settings.effectiveAiSummaryEnabled,
                                aiTranslateEnabled = uiState.settings.effectiveAiTranslateEnabled,
                                aiTranslateTargetLanguage = uiState.settings.aiTranslateTargetLanguage,
                                onRequestAiSummary = viewModel::summarizeMessageWithAi,
                                onRequestAiTranslate = viewModel::translateMessageWithAi,
                                onBack = { navController.popBackStack() },
                                onToggleStar = { viewModel.toggleMessageStar(pageMsgId) },
                                onRestore = {
                                    viewModel.restoreMessage(pageMsgId)
                                    navController.popBackStack()
                                    showTip("已恢复至收件箱")
                                },
                                onDelete = {
                                    viewModel.deleteMessage(pageMsgId) { permanent ->
                                        showTip(if (permanent) "已彻底删除邮件" else "已移至「已删除邮件」")
                                    }
                                    navController.popBackStack()
                                },
                                onReply = { msg ->
                                    navController.navigate(
                                        PureMailRoutes.compose(
                                            to = msg.senderEmail,
                                            subject = "Re: ${msg.subject}",
                                        ),
                                    )
                                },
                                onDownloadAttachment = { attId ->
                                    val att = msgAttachments.firstOrNull { it.id == attId }
                                    viewModel.downloadAttachment(
                                        attachmentId = attId,
                                        onStart = { showTip("正在下载附件：${att?.fileName ?: "附件"}…") },
                                        onReady = { file ->
                                            AttachmentFileOpener.openFile(context, file, att?.mimeType.orEmpty())
                                                .onFailure { showTip("附件已下载：${file.name}") }
                                        },
                                        onError = ::showTip,
                                    )
                                },
                                onTrustImageOrigin = { senderEmail ->
                                    viewModel.trustRemoteImageOrigin(senderEmail)
                                    val domain = senderEmail.substringAfter("@", senderEmail)
                                    showTip("已信任 @$domain，后续同源邮件将自动加载图像")
                                },
                                onResolveCidResource = { cid ->
                                    viewModel.resolveInlineCidFileBlocking(pageMsgId, cid)
                                },
                            )
                        }
                    }

                    composable(
                        route = PureMailRoutes.COMPOSE,
                        arguments = listOf(
                            navArgument("to") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("subject") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { entry ->
                        val toArg = entry.arguments?.getString("to").orEmpty()
                        val subjectArg = entry.arguments?.getString("subject").orEmpty()
                        SwipeBackContainer(onBack = { navController.popBackStack() }) {
                            ComposeScreen(
                                accounts = uiState.accounts,
                                contacts = uiState.contacts,
                                signatures = uiState.settings.signatures,
                                defaultSignatureId = uiState.settings.defaultSignatureId,
                                signatureEnabled = uiState.settings.signatureEnabled,
                                defaultAccountId = uiState.selectedAccountId,
                                bccSelfOnSend = uiState.settings.bccSelfOnSend,
                                aiSmartNamingEnabled = uiState.settings.effectiveAiSmartNamingEnabled,
                                onSuggestSubject = viewModel::suggestSubjectWithAi,
                                onShowTip = ::showTip,
                                initialTo = toArg,
                                initialSubject = subjectArg,
                                onSaveDraft = viewModel::saveDraft,
                                onClose = { navController.popBackStack() },
                                onSend = { fromId, fromEmail, to, cc, subject, bodyText, bodyHtml, attachments, draftId ->
                                    viewModel.sendMessage(
                                        fromAccountId = fromId,
                                        fromEmailAddress = fromEmail,
                                        to = to,
                                        cc = cc,
                                        subject = subject,
                                        body = bodyText,
                                        bodyHtml = bodyHtml,
                                        attachments = attachments,
                                        draftId = draftId,
                                    )
                                    navController.popBackStack()
                                    showTip("邮件已加入发送队列并保存至「已发送」")
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            filter = uiState.filter,
            accounts = uiState.accounts,
            onToggleUnread = viewModel::toggleUnreadFilter,
            onToggleStarred = viewModel::toggleStarredFilter,
            onToggleAttachment = viewModel::toggleAttachmentFilter,
            onToggleDeliveryType = viewModel::toggleDeliveryType,
            onToggleVip = viewModel::toggleVipFilter,
            onToggleCalendarInvite = viewModel::toggleCalendarInviteFilter,
            onToggleAccount = viewModel::toggleFilterAccount,
            onReset = viewModel::resetFilters,
            onDismiss = { showFilterSheet = false },
        )
    }
}

@Composable
private fun PureMailStartupSplash() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureMailColors.CanvasBg),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                color = PureMailColors.PrimaryBlueSoft,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MailOutline,
                        contentDescription = "PureMail",
                        tint = PureMailColors.PrimaryBlue,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Text(
                text = "PureMail",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PureMailColors.TextPrimary,
            )
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.2.dp,
                color = PureMailColors.PrimaryBlue,
            )
        }
    }
}
