package com.puremail.app.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.puremail.app.data.ai.AiApiConfig
import com.puremail.app.data.ai.AiMailService
import com.puremail.app.data.calendar.PhoneCalendarSyncManager
import com.puremail.app.data.mock.MailContact
import com.puremail.app.data.mock.MailSettings
import com.puremail.app.data.mock.MessageDetailExtra
import com.puremail.app.data.mock.MessageThreadingMode
import com.puremail.app.data.mock.MockMailRepository
import com.puremail.app.data.repository.PureMailRepository
import com.puremail.app.data.signature.MailSignature
import com.puremail.app.ui.composer.ComposeAttachmentDraft
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.database.entity.CalendarEventEntity
import com.puremail.core.database.entity.SyncProfileEntity
import com.puremail.core.designsystem.theme.PureMailThemeMode
import com.puremail.core.mailengine.AngusMailEngine
import com.puremail.core.mailengine.ExchangeAndDavSyncEngine
import com.puremail.core.mailengine.MailNotificationHelper
import com.puremail.core.model.AttachmentCategory
import com.puremail.core.model.DeliveryType
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailAccount
import com.puremail.core.model.MailAttachment
import com.puremail.core.model.MailFilter
import com.puremail.core.model.MailFolder
import com.puremail.core.model.MailMessage
import com.puremail.feature.tbqrcode.TbQrAccount
import com.puremail.feature.tbqrcode.TbQrPayloadParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 附件排序方式。
 */
enum class AttachmentSortOrder {
    NEWEST_FIRST,
    LARGEST_FIRST,
    NAME_ASC,
}

/**
 * 收件箱与全局核心 UI 状态（由 Room + DataStore 驱动的 SSOT）。
 */
data class PureMailUiState(
    val accounts: List<MailAccount> = emptyList(),
    val selectedAccountId: Long? = null,
    val folders: List<MailFolder> = emptyList(),
    val selectedFolderId: Long = MockMailRepository.FOLDER_INBOX,
    val selectedFolderType: FolderType = FolderType.INBOX,
    val filter: MailFilter = MailFilter(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val visibleMessages: List<MailMessage> = emptyList(),
    val threadGroupsByRepresentativeId: Map<Long, List<MailMessage>> = emptyMap(),
    val allMessages: List<MailMessage> = emptyList(),
    val contacts: List<MailContact> = emptyList(),
    val selectedAttachmentCategory: AttachmentCategory = AttachmentCategory.ALL,
    val attachmentSearchQuery: String = "",
    val attachmentSortOrder: AttachmentSortOrder = AttachmentSortOrder.NEWEST_FIRST,
    val visibleAttachments: List<MailAttachment> = emptyList(),
    val pendingOperationCount: Int = 0,
    val settings: MailSettings = MailSettings(),
    val calendarEvents: List<CalendarEventEntity> = emptyList(),
    val syncProfiles: List<SyncProfileEntity> = emptyList(),
    val isLoaded: Boolean = false,
) {
    val currentAccountTitle: String
        get() = accounts.firstOrNull { it.id == selectedAccountId }?.accountName ?: "全部邮箱"

    val currentFolderTitle: String
        get() = folders.firstOrNull { it.id == selectedFolderId }?.name ?: "收件箱"

    val customFoldersForSelection: List<MailFolder>
        get() = folders.filter { folder ->
            folder.type == FolderType.CUSTOM &&
                (selectedAccountId == null || folder.accountId == selectedAccountId)
        }

    val quickFolders: List<MailFolder>
        get() = folders.filter {
            it.accountId == null && it.type in setOf(
                FolderType.INBOX,
                FolderType.VIP,
                FolderType.STARRED,
                FolderType.UNREAD,
                FolderType.HAS_ATTACHMENT,
            )
        }

    val systemFolders: List<MailFolder>
        get() = folders.filter {
            it.accountId == null && it.type in setOf(
                FolderType.SENT,
                FolderType.DRAFTS,
                FolderType.ARCHIVE,
                FolderType.SPAM,
                FolderType.TRASH,
            )
        }
}

private data class SelectionParams(
    val selectedAccountId: Long? = null,
    val selectedFolderId: Long = MockMailRepository.FOLDER_INBOX,
    val selectedFolderType: FolderType = FolderType.INBOX,
    val filter: MailFilter = MailFilter(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val attachmentCategory: AttachmentCategory = AttachmentCategory.ALL,
    val attachmentSearchQuery: String = "",
    val attachmentSortOrder: AttachmentSortOrder = AttachmentSortOrder.NEWEST_FIRST,
)

@HiltViewModel
class PureMailViewModel @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val repository: PureMailRepository,
    val qrPayloadParser: TbQrPayloadParser,
    val aiMailService: AiMailService,
    private val githubUpdateChecker: com.puremail.app.data.update.GithubUpdateChecker,
    private val mailEngine: AngusMailEngine,
    private val phoneCalendarSyncManager: PhoneCalendarSyncManager,
    private val exchangeAndDavSyncEngine: ExchangeAndDavSyncEngine,
) : ViewModel() {

    private val selectionParams = MutableStateFlow(SelectionParams())
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing
    private val _isLoadingOlder = MutableStateFlow(false)
    val isLoadingOlder: StateFlow<Boolean> = _isLoadingOlder
    private val _downloadingAttachmentIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadingAttachmentIds: StateFlow<Set<Long>> = _downloadingAttachmentIds
    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            _isInitialized.value = true
        }
    }

    val uiState: StateFlow<PureMailUiState> = combine(
        combine(
            repository.accounts,
            repository.folders,
            repository.messages,
            repository.attachments,
            repository.contacts,
        ) { accounts, folders, messages, attachments, contacts ->
            CoreMailBundle(accounts, folders, messages, attachments, contacts)
        },
        combine(
            repository.settings,
            repository.pendingOperationCount,
            repository.calendarEvents,
            repository.syncProfiles,
            _isInitialized,
        ) { settings, pendingOps, calendarEvents, syncProfiles, seeded ->
            AuxStateBundle(settings, pendingOps, calendarEvents, syncProfiles, seeded)
        },
        selectionParams,
    ) { core, aux, params ->
        val (filteredMessages, threadGroups) = applyMessageThreading(
            messages = applyMessageFilters(
                messages = core.messages,
                selectedAccountId = params.selectedAccountId,
                selectedFolderId = params.selectedFolderId,
                folderType = params.selectedFolderType,
                filter = params.filter,
                query = params.searchQuery,
            ),
            enabledRules = aux.settings.enabledThreadingRules,
        )

        val filteredAttachments = applyAttachmentFilters(
            attachments = core.attachments,
            category = params.attachmentCategory,
            query = params.attachmentSearchQuery,
            sortOrder = params.attachmentSortOrder,
        )

        PureMailUiState(
            accounts = core.accounts,
            selectedAccountId = params.selectedAccountId,
            folders = core.folders,
            selectedFolderId = params.selectedFolderId,
            selectedFolderType = params.selectedFolderType,
            filter = params.filter,
            searchQuery = params.searchQuery,
            isSearchActive = params.isSearchActive,
            visibleMessages = filteredMessages,
            threadGroupsByRepresentativeId = threadGroups,
            allMessages = core.messages,
            contacts = core.contacts,
            selectedAttachmentCategory = params.attachmentCategory,
            attachmentSearchQuery = params.attachmentSearchQuery,
            attachmentSortOrder = params.attachmentSortOrder,
            visibleAttachments = filteredAttachments,
            pendingOperationCount = aux.pendingOps,
            settings = aux.settings,
            calendarEvents = aux.calendarEvents,
            syncProfiles = aux.syncProfiles,
            isLoaded = aux.seeded,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PureMailUiState(),
    )

    private data class CoreMailBundle(
        val accounts: List<MailAccount>,
        val folders: List<MailFolder>,
        val messages: List<MailMessage>,
        val attachments: List<MailAttachment>,
        val contacts: List<MailContact>,
    )

    private data class AuxStateBundle(
        val settings: MailSettings,
        val pendingOps: Int,
        val calendarEvents: List<CalendarEventEntity>,
        val syncProfiles: List<SyncProfileEntity>,
        val seeded: Boolean,
    )

    suspend fun loadAccountEntity(accountId: Long): AccountEntity? =
        repository.getAccountEntity(accountId)

    suspend fun loadMessageDetailExtra(message: MailMessage): MessageDetailExtra {
        val current = repository.getMessageDetailExtra(message)
        if (!current.isBodyLoaded) {
            mailEngine.ensureMessageBodyLoaded(message.id)
            return repository.getMessageDetailExtra(message)
        }
        return current
    }

    fun selectAccount(accountId: Long?) {
        selectionParams.update { current ->
            val shouldResetToInbox = current.selectedFolderType == FolderType.CUSTOM
            current.copy(
                selectedAccountId = accountId,
                selectedFolderId = if (shouldResetToInbox) MockMailRepository.FOLDER_INBOX else current.selectedFolderId,
                selectedFolderType = if (shouldResetToInbox) FolderType.INBOX else current.selectedFolderType,
            )
        }
    }

    fun selectFolder(folder: MailFolder) {
        selectionParams.update {
            it.copy(
                selectedFolderId = folder.id,
                selectedFolderType = folder.type,
            )
        }
    }

    fun toggleUnreadFilter() {
        selectionParams.update { it.copy(filter = it.filter.copy(onlyUnread = !it.filter.onlyUnread)) }
    }

    fun toggleStarredFilter() {
        selectionParams.update { it.copy(filter = it.filter.copy(onlyStarred = !it.filter.onlyStarred)) }
    }

    fun toggleAttachmentFilter() {
        selectionParams.update { it.copy(filter = it.filter.copy(onlyHasAttachment = !it.filter.onlyHasAttachment)) }
    }

    fun toggleDeliveryType(type: DeliveryType) {
        selectionParams.update { params ->
            val current = params.filter.deliveryTypes
            val updated = if (type in current) current - type else current + type
            params.copy(filter = params.filter.copy(deliveryTypes = updated))
        }
    }

    fun toggleVipFilter() {
        selectionParams.update { it.copy(filter = it.filter.copy(onlyVipSenders = !it.filter.onlyVipSenders)) }
    }

    fun toggleCalendarInviteFilter() {
        selectionParams.update { it.copy(filter = it.filter.copy(onlyCalendarInvites = !it.filter.onlyCalendarInvites)) }
    }

    fun toggleFilterAccount(accountId: Long) {
        selectionParams.update { params ->
            val current = params.filter.selectedAccountIds
            val updated = if (accountId in current) current - accountId else current + accountId
            params.copy(filter = params.filter.copy(selectedAccountIds = updated))
        }
    }

    fun resetFilters() {
        selectionParams.update { it.copy(filter = it.filter.reset()) }
    }

    fun setSearchActive(active: Boolean) {
        selectionParams.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (!active) "" else it.searchQuery,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        selectionParams.update { it.copy(searchQuery = query) }
    }

    fun selectAttachmentCategory(category: AttachmentCategory) {
        selectionParams.update { it.copy(attachmentCategory = category) }
    }

    fun updateAttachmentSearchQuery(query: String) {
        selectionParams.update { it.copy(attachmentSearchQuery = query) }
    }

    fun setAttachmentSortOrder(order: AttachmentSortOrder) {
        selectionParams.update { it.copy(attachmentSortOrder = order) }
    }

    fun deleteAttachments(ids: Set<Long>) {
        viewModelScope.launch { repository.deleteAttachments(ids) }
    }

    fun batchDownloadAttachments(ids: Set<Long>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var successCount = 0
            ids.forEach { id ->
                if (mailEngine.downloadAttachment(id).isSuccess) successCount++
            }
            onDone(successCount)
        }
    }

    fun markMessageRead(messageId: Long, isRead: Boolean = true) {
        viewModelScope.launch { repository.markMessagesRead(setOf(messageId), isRead) }
    }

    fun markMessagesRead(messageIds: Set<Long>, isRead: Boolean) {
        viewModelScope.launch { repository.markMessagesRead(messageIds, isRead) }
    }

    fun toggleMessageStar(messageId: Long) {
        viewModelScope.launch { repository.toggleStar(messageId) }
    }

    fun starMessages(messageIds: Set<Long>, starred: Boolean) {
        viewModelScope.launch { repository.starMessages(messageIds, starred) }
    }

    fun archiveMessages(messageIds: Set<Long>) {
        viewModelScope.launch { repository.archiveMessages(messageIds) }
    }

    fun deleteMessage(messageId: Long, onDone: (permanent: Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val permanent = repository.deleteMessage(messageId)
            onDone(permanent)
        }
    }

    fun deleteMessages(messageIds: Set<Long>, onDone: (count: Int) -> Unit = {}) {
        viewModelScope.launch {
            val count = repository.deleteMessages(messageIds)
            onDone(count)
        }
    }

    fun restoreMessage(messageId: Long) {
        viewModelScope.launch { repository.restoreMessage(messageId) }
    }

    fun restoreMessages(messageIds: Set<Long>) {
        viewModelScope.launch { repository.restoreMessages(messageIds) }
    }

    fun moveMessagesToFolder(messageIds: Set<Long>, targetFolderId: Long) {
        viewModelScope.launch { repository.moveMessagesToFolder(messageIds, targetFolderId) }
    }

    fun permanentlyDeleteMessages(messageIds: Set<Long>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val count = repository.permanentlyDeleteMessages(messageIds)
            onDone(count)
        }
    }

    fun toggleContactVip(contactId: Long) {
        viewModelScope.launch { repository.toggleContactVip(contactId) }
    }

    fun addContact(name: String, email: String, note: String = "") {
        viewModelScope.launch { repository.addContact(name, email, note) }
    }

    fun deleteContact(contactId: Long) {
        viewModelScope.launch { repository.deleteContact(contactId) }
    }

    fun setAppLanguage(language: com.puremail.core.designsystem.theme.AppLanguage) {
        viewModelScope.launch { repository.updateSettings { it.copy(appLanguage = language) } }
    }

    suspend fun checkGithubUpdate(): com.puremail.app.data.update.UpdateCheckResult {
        return githubUpdateChecker.checkLatestRelease(com.puremail.app.BuildConfig.VERSION_NAME)
    }

    fun addManualAccount(
        email: String,
        displayName: String,
        providerTag: String,
        incomingProtocol: String = "IMAP",
        incomingHost: String = "",
        incomingPort: Int = 993,
        outgoingHost: String = "",
        outgoingPort: Int = 465,
        password: String? = null,
        syncAfterAdd: Boolean = true,
        onSyncDone: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.addManualAccount(
                emailAddress = email,
                displayName = displayName,
                providerTag = providerTag,
                incomingProtocol = incomingProtocol,
                incomingHost = incomingHost,
                incomingPort = incomingPort,
                outgoingHost = outgoingHost,
                outgoingPort = outgoingPort,
                password = password,
            )
            // 严格等待写入 Room 完成后再触发同步，消除并发竞态
            if (syncAfterAdd) {
                executeSyncInternal(onSyncDone)
            }
        }
    }

    fun syncNow(onDone: (String) -> Unit) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            executeSyncInternal(onDone)
        }
    }

    private suspend fun executeSyncInternal(onDone: (String) -> Unit) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        val currentSettings = repository.settings.first()
        val params = selectionParams.value
        val summary = mailEngine.syncAllConfiguredAccounts(
            refreshBatchSize = currentSettings.syncBatchSize,
            targetAccountId = params.selectedAccountId,
            targetFolderId = params.selectedFolderId,
            targetFolderType = params.selectedFolderType,
        )
        _isSyncing.value = false
        // 第二阶段：后台静默预取最新正文及补充其余文件夹，不阻塞收件箱列表与刷新球
        viewModelScope.launch {
            mailEngine.prefetchRecentBodies(params.selectedAccountId, limit = 12)
            mailEngine.syncSecondaryFoldersInBackground(params.selectedAccountId)
        }
        if (summary.newMessages > 0 && currentSettings.newMailNotificationEnabled) {
            MailNotificationHelper.notifyNewMessages(appContext, summary.newMessages)
        }
        // 首次登录与日常刷新成功时不弹拉取数量提示，仅发生异常时反馈
        if (summary.errors.isNotEmpty()) {
            onDone("同步异常：${summary.errors.joinToString("；")}")
        }
    }

    fun loadOlderMessages(onDone: (String) -> Unit = {}) {
        if (_isLoadingOlder.value || _isSyncing.value) return
        val params = selectionParams.value
        if (params.selectedFolderType != FolderType.INBOX) return
        viewModelScope.launch {
            _isLoadingOlder.value = true
            val batchSize = repository.settings.first().syncBatchSize
            val summary = mailEngine.loadOlderMessages(
                selectedAccountId = params.selectedAccountId,
                selectedFolderId = params.selectedFolderId,
                folderType = params.selectedFolderType,
                pageSize = batchSize,
            )
            _isLoadingOlder.value = false
            // 上滑接收老邮件静默渲染，不再提示拉取数量，仅出错时提示
            if (summary.errors.isNotEmpty()) {
                onDone("加载更早邮件失败：${summary.errors.joinToString("；")}")
            }
        }
    }

    fun importThunderbirdAccounts(
        accounts: List<TbQrAccount>,
        onDone: (Int) -> Unit = {},
        onSyncDone: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val count = repository.importThunderbirdAccounts(accounts)
            onDone(count)
            executeSyncInternal(onSyncDone)
        }
    }

    fun addAccountAlias(accountId: Long, label: String, emailAddress: String) {
        viewModelScope.launch { repository.addAccountAlias(accountId, label, emailAddress) }
    }

    fun setDefaultAlias(accountId: Long, aliasId: Long) {
        viewModelScope.launch { repository.setDefaultAlias(accountId, aliasId) }
    }

    fun deleteAccountAlias(aliasId: Long) {
        viewModelScope.launch { repository.deleteAccountAlias(aliasId) }
    }

    fun deleteAccount(accountId: Long) {
        viewModelScope.launch {
            if (selectionParams.value.selectedAccountId == accountId) {
                selectAccount(null)
            }
            repository.deleteAccount(accountId)
        }
    }

    fun downloadAttachment(
        attachmentId: Long,
        onStart: () -> Unit = {},
        onReady: (File) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        if (attachmentId in _downloadingAttachmentIds.value) return
        viewModelScope.launch {
            _downloadingAttachmentIds.value = _downloadingAttachmentIds.value + attachmentId
            onStart()
            try {
                mailEngine.downloadAttachment(attachmentId)
                    .onSuccess(onReady)
                    .onFailure { err -> onError(err.message ?: "附件下载失败") }
            } finally {
                _downloadingAttachmentIds.value = _downloadingAttachmentIds.value - attachmentId
            }
        }
    }

    fun sendMessage(
        fromAccountId: Long,
        fromEmailAddress: String,
        to: String,
        cc: String,
        subject: String,
        body: String,
        bodyHtml: String? = null,
        attachments: List<ComposeAttachmentDraft> = emptyList(),
        draftId: Long? = null,
    ) {
        viewModelScope.launch {
            repository.sendMessage(
                fromAccountId = fromAccountId,
                fromEmailAddress = fromEmailAddress,
                to = to,
                cc = cc,
                subject = subject,
                body = body,
                bodyHtml = bodyHtml,
                composeAttachments = attachments,
            )
            if (draftId != null) {
                repository.deleteDraft(draftId)
            }
        }
    }

    suspend fun saveDraft(
        draftId: Long?,
        fromAccountId: Long,
        fromEmailAddress: String,
        to: String,
        cc: String,
        subject: String,
        body: String,
    ): Long {
        return repository.saveDraft(draftId, fromAccountId, fromEmailAddress, to, cc, subject, body)
    }

    fun cyclePreviewLines() {
        viewModelScope.launch {
            repository.updateSettings {
                val next = when (it.previewLines) {
                    1 -> 2
                    2 -> 3
                    else -> 1
                }
                it.copy(previewLines = next)
            }
        }
    }

    fun cycleSyncBatchSize() {
        viewModelScope.launch {
            repository.updateSettings {
                val next = when (it.syncBatchSize) {
                    10 -> 20
                    20 -> 30
                    30 -> 50
                    else -> 10
                }
                it.copy(syncBatchSize = next)
            }
        }
    }

    fun setShowAvatarInList(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(showAvatarInList = enabled) } }
    }

    fun setAutoThreadMessages(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    autoThreadMessages = enabled,
                    threadingMode = if (enabled) MessageThreadingMode.BY_CONVERSATION else MessageThreadingMode.OFF,
                )
            }
        }
    }

    fun setThreadingMode(mode: MessageThreadingMode) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    autoThreadMessages = mode != MessageThreadingMode.OFF,
                    threadingMode = mode,
                )
            }
        }
    }

    fun setBccSelfOnSend(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(bccSelfOnSend = enabled) } }
    }

    fun setLoadFullBodyOnMobileData(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(loadFullBodyOnMobileData = enabled) } }
    }

    fun setAiMasterEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(aiMasterEnabled = enabled) } }
    }

    fun setAiSmartNamingEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(aiSmartNamingEnabled = enabled) } }
    }

    fun setSignatureEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(signatureEnabled = enabled) } }
    }

    fun saveSignature(signature: MailSignature, setAsDefault: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val list = current.signatures.toMutableList()
                val idx = list.indexOfFirst { it.id == signature.id }
                if (idx >= 0) {
                    list[idx] = signature
                } else {
                    list.add(signature)
                }
                val nextDefault = if (setAsDefault || current.defaultSignatureId.isBlank()) {
                    signature.id
                } else {
                    current.defaultSignatureId
                }
                current.copy(signatures = list, defaultSignatureId = nextDefault)
            }
        }
    }

    fun setDefaultSignature(signatureId: String) {
        viewModelScope.launch { repository.updateSettings { it.copy(defaultSignatureId = signatureId) } }
    }

    fun deleteSignature(signatureId: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val next = current.signatures.filterNot { it.id == signatureId }
                val nextDefault = if (current.defaultSignatureId == signatureId) {
                    next.firstOrNull()?.id.orEmpty()
                } else {
                    current.defaultSignatureId
                }
                current.copy(signatures = next, defaultSignatureId = nextDefault)
            }
        }
    }

    fun hasCalendarPermissions(): Boolean = phoneCalendarSyncManager.hasCalendarPermissions()

    fun saveCalendarEvent(event: CalendarEventEntity, syncToPhone: Boolean, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val savedId = repository.saveCalendarEvent(event)
            if (syncToPhone && phoneCalendarSyncManager.hasCalendarPermissions()) {
                val persisted = event.copy(id = savedId)
                phoneCalendarSyncManager.exportSingleEventToPhone(persisted)
                    .onSuccess { onDone("已保存日程并同步至手机日历") }
                    .onFailure { err -> onDone("已保存本地日程，但同步手机失败：${err.message}") }
            } else {
                onDone("已保存日程")
            }
        }
    }

    fun toggleCalendarTaskCompleted(eventId: Long, completed: Boolean) {
        viewModelScope.launch { repository.toggleCalendarTaskCompleted(eventId, completed) }
    }

    fun deleteCalendarEvent(eventId: Long) {
        viewModelScope.launch { repository.deleteCalendarEvent(eventId) }
    }

    fun exportEventToPhone(event: CalendarEventEntity, onDone: (String) -> Unit) {
        viewModelScope.launch {
            phoneCalendarSyncManager.exportSingleEventToPhone(event)
                .onSuccess { onDone("已同步到手机系统日历") }
                .onFailure { err -> onDone(err.message ?: "同步到手机日历失败") }
        }
    }

    fun importFromPhoneCalendar(onDone: (String) -> Unit) {
        viewModelScope.launch {
            phoneCalendarSyncManager.importFromPhoneCalendar()
                .onSuccess { count ->
                    onDone("已从手机日历同步导入 $count 条新日程")
                }
                .onFailure { err ->
                    onDone(err.message ?: "从手机日历同步失败")
                }
        }
    }

    fun exportToPhoneCalendar(onDone: (String) -> Unit) {
        viewModelScope.launch {
            phoneCalendarSyncManager.exportToPhoneCalendar()
                .onSuccess { count ->
                    onDone(if (count > 0) "已将 $count 条本地日程同步到手机日历" else "本地日程已全部同步至手机日历")
                }
                .onFailure { err ->
                    onDone(err.message ?: "同步到手机日历失败")
                }
        }
    }

    fun syncPhoneCalendar(onDone: (String) -> Unit) {
        viewModelScope.launch {
            phoneCalendarSyncManager.syncBidirectional()
                .onSuccess { stats ->
                    onDone("双向同步完成：导入 ${stats.importedFromPhone} 条，推送 ${stats.exportedToPhone} 条")
                }
                .onFailure { err ->
                    onDone(err.message ?: "手机日历同步失败")
                }
        }
    }

    fun addAndSyncExternalProfile(
        name: String,
        protocol: String,
        serverUrl: String,
        username: String,
        password: String,
        syncCalendar: Boolean,
        syncContacts: Boolean,
        onDone: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val id = repository.addSyncProfile(name, protocol, serverUrl, username, password, syncCalendar, syncContacts)
            syncExternalProfile(id, onDone)
        }
    }

    fun syncExternalProfile(profileId: Long, onDone: (String) -> Unit) {
        viewModelScope.launch {
            exchangeAndDavSyncEngine.syncProfile(profileId)
                .onSuccess { res ->
                    onDone("同步完成：日程 ${res.importedEvents} 条，联系人 ${res.importedContacts} 条")
                }
                .onFailure { err ->
                    onDone("同步失败：${err.message}")
                }
        }
    }

    fun deleteSyncProfile(profileId: Long) {
        viewModelScope.launch { repository.deleteSyncProfile(profileId) }
    }

    fun setAiSummaryEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(aiSummaryEnabled = enabled) } }
    }

    fun setAiTranslateEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(aiTranslateEnabled = enabled) } }
    }

    fun cycleAiTranslateTargetLanguage() {
        viewModelScope.launch {
            repository.updateSettings {
                val next = when (it.aiTranslateTargetLanguage) {
                    "简体中文" -> "English"
                    "English" -> "日本語"
                    "日本語" -> "한국어"
                    else -> "简体中文"
                }
                it.copy(aiTranslateTargetLanguage = next)
            }
        }
    }

    fun toggleThreadingRule(rule: MessageThreadingMode) {
        if (rule == MessageThreadingMode.OFF) return
        viewModelScope.launch {
            repository.updateSettings { current ->
                val nextRules = if (rule in current.enabledThreadingRules) {
                    current.enabledThreadingRules - rule
                } else {
                    current.enabledThreadingRules + rule
                }
                current.copy(
                    autoThreadMessages = nextRules.isNotEmpty(),
                    enabledThreadingRules = nextRules,
                    threadingMode = nextRules.firstOrNull() ?: MessageThreadingMode.OFF,
                )
            }
        }
    }

    fun updateAiApiConfig(config: AiApiConfig) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                current.copy(
                    aiApiConfig = config,
                    aiProviderConfigs = current.aiProviderConfigs + (config.provider to config),
                )
            }
        }
    }

    fun trustRemoteImageOrigin(senderEmail: String) {
        viewModelScope.launch { repository.trustRemoteImageOrigin(senderEmail) }
    }

    fun setNewMailNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(newMailNotificationEnabled = enabled) }
        }
    }

    fun setSyncIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(syncIntervalMinutes = minutes) }
        }
    }

    fun addFilterRule(keyword: String, action: String) {
        val clean = keyword.trim().replace("|", "")
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateSettings { it.copy(filterRules = it.filterRules + "$clean|$action") }
        }
    }

    fun removeFilterRule(rule: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(filterRules = it.filterRules - rule) }
        }
    }

    fun addBlockedSender(sender: String) {
        val clean = sender.trim().lowercase()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateSettings { it.copy(blockedSenders = it.blockedSenders + clean) }
        }
    }

    fun removeBlockedSender(sender: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(blockedSenders = it.blockedSenders - sender) }
        }
    }

    fun setThemeMode(mode: PureMailThemeMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    suspend fun summarizeMessageWithAi(subject: String, body: String): Result<String> {
        val currentSettings = repository.settings.first()
        return aiMailService.summarizeEmail(currentSettings.aiApiConfig, subject, body)
    }

    suspend fun translateMessageWithAi(
        subject: String,
        body: String,
        rawHtml: String? = null,
    ): Result<com.puremail.app.data.ai.TranslatedEmail> {
        val currentSettings = repository.settings.first()
        return aiMailService.translateEmailInPlace(
            config = currentSettings.aiApiConfig,
            targetLanguage = currentSettings.aiTranslateTargetLanguage,
            subject = subject,
            body = body,
            rawHtml = rawHtml,
        )
    }

    suspend fun suggestSubjectWithAi(body: String): Result<String> {
        val currentSettings = repository.settings.first()
        return aiMailService.suggestSubject(currentSettings.aiApiConfig, body)
    }

    /**
     * 供 SafeHtmlWebView 在后台 IO 线程拦截 cid: 内嵌图时按需解析/下载本地文件。
     */
    fun resolveInlineCidFileBlocking(messageId: Long, contentId: String): Pair<java.io.File, String>? {
        return kotlinx.coroutines.runBlocking {
            mailEngine.resolveInlineCidFile(messageId, contentId)
        }
    }

    companion object {
        fun applyMessageFilters(
            messages: List<MailMessage>,
            selectedAccountId: Long?,
            selectedFolderId: Long = MockMailRepository.FOLDER_INBOX,
            folderType: FolderType,
            filter: MailFilter,
            query: String,
        ): List<MailMessage> {
            val trimmedQuery = query.trim().lowercase()
            return messages.filter { msg ->
                val matchAccount = selectedAccountId == null || msg.accountId == selectedAccountId
                val isTrashOrSpam =
                    msg.folderId == MockMailRepository.FOLDER_TRASH || msg.folderId == MockMailRepository.FOLDER_SPAM

                val matchFolder = when (folderType) {
                    FolderType.INBOX -> msg.folderId == MockMailRepository.FOLDER_INBOX
                    FolderType.VIP -> !isTrashOrSpam && msg.isVipSender
                    FolderType.STARRED -> !isTrashOrSpam && msg.isStarred
                    FolderType.UNREAD -> !isTrashOrSpam && !msg.isRead
                    FolderType.HAS_ATTACHMENT -> !isTrashOrSpam && msg.hasAttachments
                    FolderType.SENT -> msg.folderId == MockMailRepository.FOLDER_SENT
                    FolderType.DRAFTS -> msg.folderId == MockMailRepository.FOLDER_DRAFTS
                    FolderType.ARCHIVE -> msg.folderId == MockMailRepository.FOLDER_ARCHIVE
                    FolderType.SPAM -> msg.folderId == MockMailRepository.FOLDER_SPAM
                    FolderType.TRASH -> msg.folderId == MockMailRepository.FOLDER_TRASH
                    FolderType.CUSTOM -> msg.folderId == selectedFolderId
                }

                val matchUnread = !filter.onlyUnread || !msg.isRead
                val matchStarred = !filter.onlyStarred || msg.isStarred
                val matchAttachment = !filter.onlyHasAttachment || msg.hasAttachments
                val matchDelivery = filter.deliveryTypes.isEmpty() || msg.deliveryType in filter.deliveryTypes
                val matchVip = !filter.onlyVipSenders || msg.isVipSender
                val matchCalendar = !filter.onlyCalendarInvites || msg.isCalendarInvite
                val matchFilterAccounts =
                    filter.selectedAccountIds.isEmpty() || msg.accountId in filter.selectedAccountIds
                val matchQuery = trimmedQuery.isEmpty() ||
                    msg.senderName.lowercase().contains(trimmedQuery) ||
                    msg.senderEmail.lowercase().contains(trimmedQuery) ||
                    msg.subject.lowercase().contains(trimmedQuery) ||
                    msg.preview.lowercase().contains(trimmedQuery)

                matchAccount &&
                    matchFolder &&
                    matchUnread &&
                    matchStarred &&
                    matchAttachment &&
                    matchDelivery &&
                    matchVip &&
                    matchCalendar &&
                    matchFilterAccounts &&
                    matchQuery
            }.sortedByDescending { it.timestampMillis }
        }

        private val SUBJECT_PREFIX_REGEX = Regex("^(?:(?:re|fwd|fw|回复|转发|答复)\\s*[:：]\\s*)+", RegexOption.IGNORE_CASE)

        fun normalizeSubjectForThread(subject: String): String {
            return subject.trim().replace(SUBJECT_PREFIX_REGEX, "").trim().lowercase()
        }

        fun applyMessageThreading(
            messages: List<MailMessage>,
            enabledRules: Set<MessageThreadingMode>,
        ): Pair<List<MailMessage>, Map<Long, List<MailMessage>>> {
            val activeRules = enabledRules.filter { it != MessageThreadingMode.OFF }.toSet()
            if (activeRules.isEmpty() || messages.size <= 1) {
                return messages to emptyMap()
            }

            // 并查集（Union-Find）归并：支持同时勾选多项互不冲突的聚合规则
            val parent = IntArray(messages.size) { it }
            fun find(x: Int): Int {
                var cur = x
                while (parent[cur] != cur) {
                    parent[cur] = parent[parent[cur]]
                    cur = parent[cur]
                }
                return cur
            }
            fun union(a: Int, b: Int) {
                val ra = find(a)
                val rb = find(b)
                if (ra != rb) parent[rb] = ra
            }

            val keyFirstIndex = HashMap<String, Int>()
            messages.forEachIndexed { idx, msg ->
                val normSubj = normalizeSubjectForThread(msg.subject)
                val sender = msg.senderEmail.lowercase()
                val keys = buildList {
                    if (MessageThreadingMode.BY_SENDER in activeRules && sender.isNotBlank()) {
                        add("${msg.accountId}|sender|$sender")
                    }
                    if (MessageThreadingMode.BY_SUBJECT in activeRules && normSubj.isNotBlank()) {
                        add("${msg.accountId}|subj|$normSubj")
                    }
                    if (MessageThreadingMode.BY_CONVERSATION in activeRules && normSubj.isNotBlank()) {
                        add("${msg.accountId}|conv|$normSubj|$sender")
                    }
                }
                for (key in keys) {
                    val prev = keyFirstIndex[key]
                    if (prev != null) {
                        union(prev, idx)
                    } else {
                        keyFirstIndex[key] = idx
                    }
                }
            }

            val buckets = LinkedHashMap<Int, MutableList<MailMessage>>()
            messages.forEachIndexed { idx, msg ->
                buckets.getOrPut(find(idx)) { mutableListOf() }.add(msg)
            }

            val representatives = mutableListOf<MailMessage>()
            val groupsMap = LinkedHashMap<Long, List<MailMessage>>()
            for (group in buckets.values) {
                val sortedGroup = group.sortedByDescending { it.timestampMillis }
                val latest = sortedGroup.first()
                if (sortedGroup.size == 1) {
                    representatives.add(latest)
                } else {
                    val rep = latest.copy(
                        threadCount = sortedGroup.size,
                        isRead = sortedGroup.all { it.isRead },
                        isStarred = sortedGroup.any { it.isStarred },
                        hasAttachments = sortedGroup.any { it.hasAttachments },
                    )
                    representatives.add(rep)
                    groupsMap[rep.id] = sortedGroup
                }
            }
            return representatives.sortedByDescending { it.timestampMillis } to groupsMap
        }

        fun applyAttachmentFilters(
            attachments: List<MailAttachment>,
            category: AttachmentCategory,
            query: String,
            sortOrder: AttachmentSortOrder,
        ): List<MailAttachment> {
            val trimmed = query.trim().lowercase()
            val filtered = attachments.filter { att ->
                val matchCategory = category == AttachmentCategory.ALL || att.category == category
                val matchQuery = trimmed.isEmpty() ||
                    att.fileName.lowercase().contains(trimmed) ||
                    att.senderName.lowercase().contains(trimmed)
                matchCategory && matchQuery
            }
            return when (sortOrder) {
                AttachmentSortOrder.NEWEST_FIRST -> filtered.sortedByDescending { it.receivedAtMillis }
                AttachmentSortOrder.LARGEST_FIRST -> filtered.sortedByDescending { it.sizeBytes }
                AttachmentSortOrder.NAME_ASC -> filtered.sortedBy { it.fileName.lowercase() }
            }
        }
    }
}
