package com.puremail.app.data.repository

import com.puremail.app.data.ai.AiApiConfig
import com.puremail.app.data.ai.AiProvider
import com.puremail.app.data.mock.MailContact
import com.puremail.app.data.mock.MailProviderPresets
import com.puremail.app.data.mock.MailSettings
import com.puremail.app.data.mock.MessageDetailExtra
import com.puremail.app.data.mock.MessageThreadingMode
import com.puremail.app.data.mock.MockMailRepository
import com.puremail.app.data.signature.SignatureTemplates
import com.puremail.core.database.dao.AccountDao
import com.puremail.core.database.dao.AttachmentDao
import com.puremail.core.database.dao.CalendarEventDao
import com.puremail.core.database.dao.ContactDao
import com.puremail.core.database.dao.FolderDao
import com.puremail.core.database.dao.MessageDao
import com.puremail.core.database.dao.OperationDao
import com.puremail.core.database.dao.SyncProfileDao
import com.puremail.core.database.entity.AccountAliasEntity
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.database.entity.AttachmentEntity
import com.puremail.core.database.entity.CalendarEventEntity
import com.puremail.core.database.entity.ContactEntity
import com.puremail.core.database.entity.FolderEntity
import com.puremail.core.database.entity.MessageEntity
import com.puremail.core.database.entity.OperationEntity
import com.puremail.core.database.entity.SyncProfileEntity
import com.puremail.core.database.prefs.SettingsDataStore
import com.puremail.core.database.security.CredentialCipher
import com.puremail.core.designsystem.theme.AppLanguage
import com.puremail.core.designsystem.theme.PureMailThemeMode
import com.puremail.core.mailengine.AngusMailEngine
import com.puremail.core.model.AttachmentCategory
import com.puremail.core.model.DeliveryType
import com.puremail.core.model.DownloadState
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailAccount
import com.puremail.core.model.MailAlias
import com.puremail.core.model.MailAttachment
import com.puremail.core.model.MailFolder
import com.puremail.core.model.MailMessage
import com.puremail.feature.tbqrcode.TbQrAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room SSOT + 离线 Operation 队列 + DataStore 持久化仓库。
 * UI 层只观察本仓库暴露的 Flow；所有写操作先乐观更新本地 Room 并入队 Operation。
 */
@Singleton
class PureMailRepository @Inject constructor(
    private val accountDao: AccountDao,
    private val folderDao: FolderDao,
    private val messageDao: MessageDao,
    private val attachmentDao: AttachmentDao,
    private val contactDao: ContactDao,
    private val operationDao: OperationDao,
    private val calendarEventDao: CalendarEventDao,
    private val syncProfileDao: SyncProfileDao,
    private val settingsDataStore: SettingsDataStore,
    private val credentialCipher: CredentialCipher,
    private val seedSource: MockMailRepository,
) {
    val accounts: Flow<List<MailAccount>> = combine(
        accountDao.observeAll(),
        accountDao.observeAllAliases(),
    ) { accountEntities, aliasEntities ->
        val aliasesByAccount = aliasEntities.groupBy { it.accountId }
        accountEntities.map { entity ->
            MailAccount(
                id = entity.id,
                emailAddress = entity.emailAddress,
                displayName = entity.displayName,
                accountName = entity.accountName,
                providerTag = entity.providerTag,
                isActive = entity.isActive,
                isPendingAuth = entity.isPendingAuth,
                aliases = aliasesByAccount[entity.id].orEmpty().map { alias ->
                    MailAlias(
                        id = alias.id,
                        label = alias.label,
                        emailAddress = alias.emailAddress,
                        isDefault = alias.isDefault,
                    )
                },
            )
        }
    }

    val folders: Flow<List<MailFolder>> = folderDao.observeAll().map { list ->
        list.map { entity ->
            MailFolder(
                id = entity.id,
                accountId = entity.accountId,
                name = entity.name,
                serverPath = entity.serverPath,
                type = runCatching { FolderType.valueOf(entity.type) }.getOrDefault(FolderType.CUSTOM),
                unreadCount = entity.unreadCount,
            )
        }
    }

    val messages: Flow<List<MailMessage>> = messageDao.observeSummaries().map { list ->
        list.map { row ->
            MailMessage(
                id = row.id,
                accountId = row.accountId,
                folderId = row.folderId,
                senderName = row.senderName,
                senderEmail = row.senderEmail,
                subject = row.subject,
                preview = row.preview,
                timestampMillis = row.timestampMillis,
                isRead = row.isRead,
                isStarred = row.isStarred,
                hasAttachments = row.hasAttachments,
                isVipSender = row.isVipSender,
                isCalendarInvite = row.isCalendarInvite,
                deliveryType = runCatching { DeliveryType.valueOf(row.deliveryType) }.getOrDefault(DeliveryType.TO),
                threadCount = row.threadCount,
                bodyLoaded = row.bodyLoaded,
            )
        }
    }

    val calendarEvents: Flow<List<CalendarEventEntity>> = calendarEventDao.observeAll()

    val syncProfiles: Flow<List<SyncProfileEntity>> = syncProfileDao.observeAll()

    val attachments: Flow<List<MailAttachment>> = attachmentDao.observeAll().map { list ->
        list.map { entity ->
            MailAttachment(
                id = entity.id,
                messageId = entity.messageId,
                accountId = entity.accountId,
                fileName = entity.fileName,
                mimeType = entity.mimeType,
                sizeBytes = entity.sizeBytes,
                senderName = entity.senderName,
                receivedAtMillis = entity.receivedAtMillis,
                category = runCatching { AttachmentCategory.valueOf(entity.category) }.getOrDefault(AttachmentCategory.DOCUMENT),
                downloadState = runCatching { DownloadState.valueOf(entity.downloadState) }.getOrDefault(DownloadState.CLOUD),
                localUri = entity.localUri,
            )
        }
    }

    val contacts: Flow<List<MailContact>> = contactDao.observeAll().map { list ->
        list.map { entity ->
            MailContact(
                id = entity.id,
                name = entity.name,
                email = entity.email,
                isVip = entity.isVip,
                messageCount = entity.messageCount,
                note = entity.note,
            )
        }
    }

    val pendingOperationCount: Flow<Int> = operationDao.observePendingCount()

    val settings: Flow<MailSettings> = settingsDataStore.preferences.map { prefs ->
        val provider = runCatching { AiProvider.valueOf(prefs.aiProviderName) }.getOrDefault(AiProvider.DEEPSEEK)
        val threadingMode = runCatching { MessageThreadingMode.valueOf(prefs.threadingModeName) }
            .getOrDefault(if (prefs.autoThreadMessages) MessageThreadingMode.BY_CONVERSATION else MessageThreadingMode.OFF)
        val enabledRules = prefs.enabledThreadingRules
            .mapNotNull { name -> runCatching { MessageThreadingMode.valueOf(name) }.getOrNull() }
            .filter { it != MessageThreadingMode.OFF }
            .toSet()
        val perProviderMap = decodeProviderConfigs(prefs.aiProviderConfigsRaw).toMutableMap()
        val legacyKey = credentialCipher.decrypt(prefs.aiApiKey).orEmpty()
        if (perProviderMap[provider] == null && legacyKey.isNotBlank()) {
            perProviderMap[provider] = AiApiConfig(
                provider = provider,
                apiKey = legacyKey,
                baseUrl = prefs.aiBaseUrl,
                model = prefs.aiModel,
            )
        }
        val activeConfig = perProviderMap[provider] ?: AiApiConfig(
            provider = provider,
            apiKey = "",
            baseUrl = provider.defaultBaseUrl,
            model = provider.defaultModel,
        )
        MailSettings(
            previewLines = prefs.previewLines,
            showAvatarInList = prefs.showAvatarInList,
            autoThreadMessages = enabledRules.isNotEmpty(),
            threadingMode = threadingMode,
            enabledThreadingRules = enabledRules,
            bccSelfOnSend = false,
            loadFullBodyOnMobileData = true,
            aiSmartNamingEnabled = prefs.aiSmartNamingEnabled,
            aiSummaryEnabled = prefs.aiSummaryEnabled,
            aiTranslateEnabled = prefs.aiTranslateEnabled,
            aiTranslateTargetLanguage = prefs.aiTranslateTargetLanguage,
            aiApiConfig = activeConfig,
            aiProviderConfigs = perProviderMap,
            trustedImageOrigins = prefs.trustedImageOrigins,
            syncBatchSize = prefs.syncBatchSize,
            newMailNotificationEnabled = prefs.newMailNotificationEnabled,
            syncIntervalMinutes = prefs.syncIntervalMinutes,
            filterRules = prefs.filterRules,
            blockedSenders = prefs.blockedSenders,
            themeMode = runCatching { PureMailThemeMode.valueOf(prefs.themeModeName) }
                .getOrDefault(PureMailThemeMode.SYSTEM),
            appLanguage = runCatching { AppLanguage.valueOf(prefs.appLanguageName) }
                .getOrDefault(AppLanguage.SYSTEM),
            aiMasterEnabled = prefs.aiMasterEnabled,
            signatureEnabled = prefs.signatureEnabled,
            signatures = SignatureTemplates.decodeList(prefs.signaturesJson),
            defaultSignatureId = prefs.defaultSignatureId,
        )
    }

    /**
     * 首次启动仅初始化系统标准文件夹骨架，不再灌入任何测试邮箱或演示邮件；
     * 同时清理早期版本误将所有发件人（含系统/营销号）自动收录进联系人的脏数据。
     */
    suspend fun ensureSeeded() {
        contactDao.purgeAutoCollectedNoise()
        if (folderDao.count() > 0) return

        val systemAndQuickFolders = listOf(
            FolderEntity(id = MockMailRepository.FOLDER_INBOX, accountId = null, name = "收件箱", serverPath = "INBOX", type = FolderType.INBOX.name),
            FolderEntity(id = MockMailRepository.FOLDER_VIP, accountId = null, name = "VIP 收件箱", serverPath = "VIP", type = FolderType.VIP.name),
            FolderEntity(id = MockMailRepository.FOLDER_STARRED, accountId = null, name = "星标邮件", serverPath = "STARRED", type = FolderType.STARRED.name),
            FolderEntity(id = MockMailRepository.FOLDER_UNREAD, accountId = null, name = "未读邮件", serverPath = "UNREAD", type = FolderType.UNREAD.name),
            FolderEntity(id = MockMailRepository.FOLDER_HAS_ATTACHMENT, accountId = null, name = "含附件邮件", serverPath = "ATTACHMENTS", type = FolderType.HAS_ATTACHMENT.name),
            FolderEntity(id = MockMailRepository.FOLDER_SENT, accountId = null, name = "已发送", serverPath = "Sent", type = FolderType.SENT.name),
            FolderEntity(id = MockMailRepository.FOLDER_DRAFTS, accountId = null, name = "草稿箱", serverPath = "Drafts", type = FolderType.DRAFTS.name),
            FolderEntity(id = MockMailRepository.FOLDER_ARCHIVE, accountId = null, name = "归档邮件", serverPath = "Archive", type = FolderType.ARCHIVE.name),
            FolderEntity(id = MockMailRepository.FOLDER_SPAM, accountId = null, name = "垃圾邮件", serverPath = "Junk", type = FolderType.SPAM.name),
            FolderEntity(id = MockMailRepository.FOLDER_TRASH, accountId = null, name = "已删除邮件", serverPath = "Trash", type = FolderType.TRASH.name),
        )
        folderDao.insertAll(systemAndQuickFolders)
    }

    suspend fun deleteAttachments(ids: Set<Long>) {
        if (ids.isEmpty()) return
        attachmentDao.deleteByIds(ids)
    }

    suspend fun getAccountEntity(accountId: Long): AccountEntity? = accountDao.getById(accountId)

    suspend fun getMessageDetailExtra(message: MailMessage): MessageDetailExtra {
        val entity = messageDao.getById(message.id)
        if (entity != null) {
            val resolvedHtml = resolveStoredHtml(entity.bodyHtml)
            return MessageDetailExtra(
                messageId = entity.id,
                toAddresses = entity.toAddresses.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                ccAddresses = entity.ccAddresses.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                bodyParagraphs = entity.bodyText.split("\n\n").filter { it.isNotBlank() }
                    .ifEmpty { listOf(entity.preview) },
                bodyHtml = resolvedHtml,
                hasBlockedRemoteImages = entity.hasBlockedRemoteImages,
                aiSummary = entity.aiSummary,
                isBodyLoaded = entity.bodyLoaded,
            )
        }
        return seedSource.getDetailExtra(message)
    }

    suspend fun saveCalendarEvent(event: CalendarEventEntity): Long {
        return calendarEventDao.insert(event)
    }

    suspend fun toggleCalendarTaskCompleted(eventId: Long, completed: Boolean) {
        calendarEventDao.updateCompleted(eventId, completed)
    }

    suspend fun deleteCalendarEvent(eventId: Long) {
        calendarEventDao.deleteById(eventId)
    }

    suspend fun addSyncProfile(
        name: String,
        protocol: String,
        serverUrl: String,
        username: String,
        password: String,
        syncCalendar: Boolean,
        syncContacts: Boolean,
    ): Long {
        val encrypted = credentialCipher.encrypt(password)
        return syncProfileDao.insert(
            SyncProfileEntity(
                name = name.trim(),
                protocol = protocol.trim().uppercase(),
                serverUrl = serverUrl.trim(),
                username = username.trim(),
                encryptedPassword = encrypted,
                syncCalendar = syncCalendar,
                syncContacts = syncContacts,
            ),
        )
    }

    suspend fun deleteSyncProfile(profileId: Long) {
        syncProfileDao.deleteById(profileId)
    }

    private suspend fun resolveStoredHtml(stored: String?): String? {
        if (stored.isNullOrBlank()) return null
        if (!stored.startsWith(AngusMailEngine.BODY_FILE_PREFIX)) return stored
        return withContext(Dispatchers.IO) {
            runCatching {
                val path = stored.removePrefix(AngusMailEngine.BODY_FILE_PREFIX)
                File(path).takeIf { it.exists() }?.readText(Charsets.UTF_8)
            }.getOrNull()
        }
    }

    suspend fun markMessagesRead(messageIds: Set<Long>, isRead: Boolean) {
        if (messageIds.isEmpty()) return
        messageDao.updateRead(messageIds, isRead)
        messageIds.forEach { id ->
            val msg = messageDao.getById(id) ?: return@forEach
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = msg.folderId,
                    messageId = id,
                    action = if (isRead) "MARK_READ" else "MARK_UNREAD",
                ),
            )
        }
    }

    suspend fun toggleStar(messageId: Long) {
        val msg = messageDao.getById(messageId) ?: return
        val next = !msg.isStarred
        messageDao.updateStarred(listOf(messageId), next)
        operationDao.enqueue(
            OperationEntity(
                accountId = msg.accountId,
                folderId = msg.folderId,
                messageId = messageId,
                action = if (next) "STAR" else "UNSTAR",
            ),
        )
    }

    suspend fun starMessages(messageIds: Set<Long>, starred: Boolean) {
        if (messageIds.isEmpty()) return
        messageDao.updateStarred(messageIds, starred)
        messageIds.forEach { id ->
            val msg = messageDao.getById(id) ?: return@forEach
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = msg.folderId,
                    messageId = id,
                    action = if (starred) "STAR" else "UNSTAR",
                ),
            )
        }
    }

    suspend fun archiveMessages(messageIds: Set<Long>) {
        if (messageIds.isEmpty()) return
        val originals = messageIds.mapNotNull { id -> messageDao.getById(id) }
        messageDao.moveToFolder(messageIds, MockMailRepository.FOLDER_ARCHIVE)
        originals.forEach { msg ->
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = MockMailRepository.FOLDER_ARCHIVE,
                    messageId = msg.id,
                    action = "ARCHIVE",
                    payloadJson = msg.folderId.toString(),
                ),
            )
        }
    }

    suspend fun deleteMessage(messageId: Long): Boolean {
        val msg = messageDao.getById(messageId) ?: return false
        return if (msg.folderId == MockMailRepository.FOLDER_TRASH) {
            messageDao.deleteByIds(listOf(messageId))
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = msg.folderId,
                    messageId = messageId,
                    action = "EXPUNGE",
                    payloadJson = msg.serverUid.toString(),
                ),
            )
            true
        } else {
            val previousFolderId = msg.folderId
            messageDao.moveToFolder(listOf(messageId), MockMailRepository.FOLDER_TRASH)
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = MockMailRepository.FOLDER_TRASH,
                    messageId = messageId,
                    action = "DELETE",
                    payloadJson = previousFolderId.toString(),
                ),
            )
            false
        }
    }

    suspend fun deleteMessages(messageIds: Set<Long>): Int {
        var count = 0
        messageIds.forEach { id ->
            if (messageDao.getById(id) != null) {
                deleteMessage(id)
                count++
            }
        }
        return count
    }

    suspend fun restoreMessage(messageId: Long) {
        val msg = messageDao.getById(messageId) ?: return
        val previousFolderId = msg.folderId
        messageDao.moveToFolder(listOf(messageId), MockMailRepository.FOLDER_INBOX)
        operationDao.enqueue(
            OperationEntity(
                accountId = msg.accountId,
                folderId = MockMailRepository.FOLDER_INBOX,
                messageId = messageId,
                action = "RESTORE",
                payloadJson = previousFolderId.toString(),
            ),
        )
    }

    suspend fun restoreMessages(messageIds: Set<Long>) {
        messageIds.forEach { id -> restoreMessage(id) }
    }

    suspend fun moveMessagesToFolder(messageIds: Set<Long>, targetFolderId: Long) {
        if (messageIds.isEmpty()) return
        val originals = messageIds.mapNotNull { id -> messageDao.getById(id) }
        messageDao.moveToFolder(messageIds, targetFolderId)
        originals.forEach { msg ->
            if (msg.folderId == targetFolderId) return@forEach
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = targetFolderId,
                    messageId = msg.id,
                    action = "MOVE",
                    payloadJson = msg.folderId.toString(),
                ),
            )
        }
    }

    suspend fun permanentlyDeleteMessages(messageIds: Set<Long>): Int {
        if (messageIds.isEmpty()) return 0
        val originals = messageIds.mapNotNull { id -> messageDao.getById(id) }
        messageDao.deleteByIds(messageIds)
        originals.forEach { msg ->
            operationDao.enqueue(
                OperationEntity(
                    accountId = msg.accountId,
                    folderId = msg.folderId,
                    messageId = msg.id,
                    action = "EXPUNGE",
                    payloadJson = msg.serverUid.toString(),
                ),
            )
        }
        return originals.size
    }

    suspend fun toggleContactVip(contactId: Long) {
        val contact = contactDao.getById(contactId) ?: return
        val nextVip = !contact.isVip
        contactDao.updateVip(contactId, nextVip)
        messageDao.updateVipBySenderEmail(contact.email, nextVip)
    }

    suspend fun addContact(name: String, email: String, note: String = "") {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank() || !normalizedEmail.contains("@")) return
        val existing = contactDao.getByEmail(normalizedEmail)
        if (existing != null) {
            contactDao.insertAll(
                listOf(
                    existing.copy(
                        name = name.trim().ifBlank { existing.name },
                        note = note.trim().ifBlank { existing.note },
                        messageCount = maxOf(existing.messageCount, 2),
                    ),
                ),
            )
        } else {
            contactDao.insert(
                ContactEntity(
                    name = name.trim().ifBlank { normalizedEmail.substringBefore("@") },
                    email = normalizedEmail,
                    isVip = false,
                    messageCount = 2,
                    note = note.trim(),
                ),
            )
        }
    }

    suspend fun deleteContact(contactId: Long) {
        contactDao.deleteById(contactId)
    }

    private fun isAutomatedAddress(email: String): Boolean {
        val lower = email.trim().lowercase()
        val local = lower.substringBefore("@")
        return local.contains("noreply") ||
            local.contains("no-reply") ||
            local.contains("donotreply") ||
            local.contains("do-not-reply") ||
            local.contains("mailer-daemon") ||
            local.contains("postmaster") ||
            local.contains("newsletter") ||
            local.contains("notification") ||
            local == "news" ||
            local == "bounce"
    }

    suspend fun addManualAccount(
        emailAddress: String,
        displayName: String,
        providerTag: String,
        incomingProtocol: String = "IMAP",
        incomingHost: String = "",
        incomingPort: Int = 993,
        outgoingHost: String = "",
        outgoingPort: Int = 465,
        password: String? = null,
        isPendingAuth: Boolean = false,
    ): Long {
        val existing = accountDao.getByEmail(emailAddress.trim())
        if (existing != null) return existing.id

        val preset = MailProviderPresets.detectByEmail(emailAddress)
        val resolvedTag = providerTag.ifBlank {
            preset?.tag ?: emailAddress.substringAfter("@", "M").substringBefore(".").take(3).uppercase()
        }
        val encryptedPwd = credentialCipher.encrypt(password)
        val newId = accountDao.insert(
            AccountEntity(
                emailAddress = emailAddress.trim(),
                displayName = displayName.ifBlank { emailAddress.substringBefore("@") },
                accountName = displayName.ifBlank { emailAddress.trim() },
                providerTag = resolvedTag,
                incomingProtocol = incomingProtocol,
                incomingHost = incomingHost.ifBlank { preset?.incomingHost.orEmpty() },
                incomingPort = incomingPort,
                outgoingHost = outgoingHost.ifBlank { preset?.outgoingHost.orEmpty() },
                outgoingPort = outgoingPort,
                incomingPassword = encryptedPwd,
                outgoingPassword = encryptedPwd,
                isPendingAuth = isPendingAuth,
            ),
        )
        accountDao.insertAlias(
            AccountAliasEntity(
                accountId = newId,
                label = "默认账号",
                emailAddress = emailAddress.trim(),
                isDefault = true,
            ),
        )
        return newId
    }

    suspend fun importThunderbirdAccounts(qrAccounts: List<TbQrAccount>): Int {
        var count = 0
        qrAccounts.forEach { tb ->
            val out = tb.outgoingGroups.firstOrNull()?.outgoingServer
            val id = addManualAccount(
                emailAddress = tb.primaryEmail,
                displayName = tb.accountName,
                providerTag = MailProviderPresets.detectByEmail(tb.primaryEmail)?.tag.orEmpty(),
                incomingProtocol = tb.incomingServer.protocol.name,
                incomingHost = tb.incomingServer.hostname,
                incomingPort = tb.incomingServer.port,
                outgoingHost = out?.hostname.orEmpty(),
                outgoingPort = out?.port ?: 465,
                password = tb.incomingServer.password,
                isPendingAuth = tb.needsCredentials,
            )
            // 如果 Thunderbird 导出了多个身份，自动全部写入多账户别名表
            tb.outgoingGroups.flatMap { it.identities }.drop(1).forEachIndexed { idx, identity ->
                accountDao.insertAlias(
                    AccountAliasEntity(
                        accountId = id,
                        label = identity.displayName.ifBlank { "别名 ${idx + 1}" },
                        emailAddress = identity.emailAddress,
                        isDefault = false,
                    ),
                )
            }
            count++
        }
        return count
    }

    suspend fun addAccountAlias(accountId: Long, label: String, emailAddress: String) {
        accountDao.insertAlias(
            AccountAliasEntity(
                accountId = accountId,
                label = label.trim().ifBlank { "子账号" },
                emailAddress = emailAddress.trim(),
                isDefault = false,
            ),
        )
    }

    suspend fun setDefaultAlias(accountId: Long, aliasId: Long) {
        accountDao.setDefaultAlias(accountId, aliasId)
    }

    suspend fun deleteAccountAlias(aliasId: Long) {
        accountDao.deleteAliasById(aliasId)
    }

    suspend fun deleteAccount(accountId: Long) {
        attachmentDao.deleteByAccount(accountId)
        messageDao.deleteByAccount(accountId)
        folderDao.deleteByAccount(accountId)
        accountDao.deleteById(accountId)
    }

    suspend fun markAttachmentDownloaded(attachmentId: Long) {
        attachmentDao.updateDownloadState(attachmentId, DownloadState.LOCAL.name, "local://cache/$attachmentId")
    }

    suspend fun sendMessage(
        fromAccountId: Long,
        fromEmailAddress: String,
        to: String,
        cc: String,
        subject: String,
        body: String,
        bodyHtml: String? = null,
        composeAttachments: List<com.puremail.app.ui.composer.ComposeAttachmentDraft> = emptyList(),
    ) {
        val insertedId = messageDao.insert(
            MessageEntity(
                accountId = fromAccountId,
                folderId = MockMailRepository.FOLDER_SENT,
                senderName = "发给 ${to.substringBefore("@").ifBlank { to }}",
                senderEmail = fromEmailAddress,
                toAddresses = to,
                ccAddresses = cc,
                subject = subject.ifBlank { "(无主题)" },
                preview = body.replace("\n", " ").take(80).ifBlank { "(无正文)" },
                bodyText = body.ifBlank { "(无正文)" },
                bodyHtml = bodyHtml,
                hasAttachments = composeAttachments.isNotEmpty(),
                timestampMillis = System.currentTimeMillis(),
                isRead = true,
                deliveryType = DeliveryType.TO.name,
            ),
        )
        if (composeAttachments.isNotEmpty()) {
            attachmentDao.insertAll(
                composeAttachments.map { draft ->
                    AttachmentEntity(
                        messageId = insertedId,
                        accountId = fromAccountId,
                        fileName = draft.fileName,
                        mimeType = draft.mimeType,
                        sizeBytes = draft.sizeBytes,
                        senderName = fromEmailAddress,
                        receivedAtMillis = System.currentTimeMillis(),
                        category = com.puremail.core.mailengine.MimeMessageExtractor.classifyAttachment(
                            draft.fileName,
                            draft.mimeType,
                        ).name,
                        downloadState = DownloadState.LOCAL.name,
                        localUri = draft.localPath,
                    )
                },
            )
        }
        operationDao.enqueue(
            OperationEntity(
                accountId = fromAccountId,
                folderId = MockMailRepository.FOLDER_SENT,
                messageId = insertedId,
                action = "SEND",
                payloadJson = """{"from":"$fromEmailAddress","to":"$to"}""",
            ),
        )
        // 仅在用户主动发信/回复给真实收件人时，将其自动收录为往来联系人
        listOf(to, cc)
            .flatMap { it.split(",", ";") }
            .map { it.trim() }
            .filter { it.contains("@") && !isAutomatedAddress(it) }
            .forEach { recipient ->
                addContact(
                    name = recipient.substringBefore("@"),
                    email = recipient,
                )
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
        return messageDao.insert(
            MessageEntity(
                id = draftId ?: 0L,
                accountId = fromAccountId,
                folderId = MockMailRepository.FOLDER_DRAFTS,
                senderName = if (to.isBlank()) "草稿" else "发给 ${to.substringBefore("@").ifBlank { to }}",
                senderEmail = fromEmailAddress,
                toAddresses = to,
                ccAddresses = cc,
                subject = subject.ifBlank { "(无主题草稿)" },
                preview = body.replace("\n", " ").take(80).ifBlank { "(空草稿)" },
                bodyText = body,
                timestampMillis = System.currentTimeMillis(),
                isRead = true,
                deliveryType = DeliveryType.TO.name,
            ),
        )
    }

    suspend fun deleteDraft(draftId: Long) {
        messageDao.deleteByIds(listOf(draftId))
    }

    suspend fun updateSettings(transform: (MailSettings) -> MailSettings) {
        settingsDataStore.update { stored ->
            val currentProvider = runCatching { AiProvider.valueOf(stored.aiProviderName) }.getOrDefault(AiProvider.DEEPSEEK)
            val currentThreadingMode = runCatching { MessageThreadingMode.valueOf(stored.threadingModeName) }
                .getOrDefault(if (stored.autoThreadMessages) MessageThreadingMode.BY_CONVERSATION else MessageThreadingMode.OFF)
            val currentRules = stored.enabledThreadingRules
                .mapNotNull { name -> runCatching { MessageThreadingMode.valueOf(name) }.getOrNull() }
                .filter { it != MessageThreadingMode.OFF }
                .toSet()
            val perProviderMap = decodeProviderConfigs(stored.aiProviderConfigsRaw).toMutableMap()
            val legacyKey = credentialCipher.decrypt(stored.aiApiKey).orEmpty()
            if (perProviderMap[currentProvider] == null && legacyKey.isNotBlank()) {
                perProviderMap[currentProvider] = AiApiConfig(
                    provider = currentProvider,
                    apiKey = legacyKey,
                    baseUrl = stored.aiBaseUrl,
                    model = stored.aiModel,
                )
            }
            val activeConfig = perProviderMap[currentProvider] ?: AiApiConfig(
                provider = currentProvider,
                apiKey = "",
                baseUrl = currentProvider.defaultBaseUrl,
                model = currentProvider.defaultModel,
            )
            val currentModel = MailSettings(
                previewLines = stored.previewLines,
                showAvatarInList = stored.showAvatarInList,
                autoThreadMessages = currentRules.isNotEmpty(),
                threadingMode = currentThreadingMode,
                enabledThreadingRules = currentRules,
                bccSelfOnSend = false,
                loadFullBodyOnMobileData = true,
                aiSmartNamingEnabled = stored.aiSmartNamingEnabled,
                aiSummaryEnabled = stored.aiSummaryEnabled,
                aiTranslateEnabled = stored.aiTranslateEnabled,
                aiTranslateTargetLanguage = stored.aiTranslateTargetLanguage,
                aiApiConfig = activeConfig,
                aiProviderConfigs = perProviderMap,
                trustedImageOrigins = stored.trustedImageOrigins,
                syncBatchSize = stored.syncBatchSize,
                newMailNotificationEnabled = stored.newMailNotificationEnabled,
                syncIntervalMinutes = stored.syncIntervalMinutes,
                filterRules = stored.filterRules,
                blockedSenders = stored.blockedSenders,
                themeMode = runCatching { PureMailThemeMode.valueOf(stored.themeModeName) }
                    .getOrDefault(PureMailThemeMode.SYSTEM),
                appLanguage = runCatching { AppLanguage.valueOf(stored.appLanguageName) }
                    .getOrDefault(AppLanguage.SYSTEM),
                aiMasterEnabled = stored.aiMasterEnabled,
                signatureEnabled = stored.signatureEnabled,
                signatures = SignatureTemplates.decodeList(stored.signaturesJson),
                defaultSignatureId = stored.defaultSignatureId,
            )
            val next = transform(currentModel)
            val mergedProviderConfigs = next.aiProviderConfigs.toMutableMap().apply {
                put(next.aiApiConfig.provider, next.aiApiConfig)
            }
            stored.copy(
                previewLines = next.previewLines,
                showAvatarInList = next.showAvatarInList,
                autoThreadMessages = next.enabledThreadingRules.isNotEmpty(),
                bccSelfOnSend = next.bccSelfOnSend,
                loadFullBodyOnMobileData = next.loadFullBodyOnMobileData,
                aiSmartNamingEnabled = next.aiSmartNamingEnabled,
                aiSummaryEnabled = next.aiSummaryEnabled,
                aiTranslateEnabled = next.aiTranslateEnabled,
                aiTranslateTargetLanguage = next.aiTranslateTargetLanguage,
                aiProviderName = next.aiApiConfig.provider.name,
                aiApiKey = credentialCipher.encrypt(next.aiApiConfig.apiKey).orEmpty(),
                aiBaseUrl = next.aiApiConfig.baseUrl,
                aiModel = next.aiApiConfig.model,
                trustedImageOrigins = next.trustedImageOrigins,
                syncBatchSize = next.syncBatchSize,
                newMailNotificationEnabled = next.newMailNotificationEnabled,
                syncIntervalMinutes = next.syncIntervalMinutes,
                filterRules = next.filterRules,
                blockedSenders = next.blockedSenders,
                threadingModeName = next.enabledThreadingRules.firstOrNull()?.name ?: MessageThreadingMode.OFF.name,
                enabledThreadingRules = next.enabledThreadingRules.map { it.name }.toSet(),
                aiProviderConfigsRaw = encodeProviderConfigs(mergedProviderConfigs),
                themeModeName = next.themeMode.name,
                appLanguageName = next.appLanguage.name,
                aiMasterEnabled = next.aiMasterEnabled,
                signatureEnabled = next.signatureEnabled,
                signaturesJson = SignatureTemplates.encodeList(next.signatures),
                defaultSignatureId = next.defaultSignatureId,
            )
        }
    }

    private fun encodeProviderConfigs(configs: Map<AiProvider, AiApiConfig>): String {
        return configs.entries.joinToString("\n") { (provider, cfg) ->
            val encKey = credentialCipher.encrypt(cfg.apiKey).orEmpty()
            "${provider.name}\t$encKey\t${cfg.baseUrl}\t${cfg.model}"
        }
    }

    private fun decodeProviderConfigs(raw: String): Map<AiProvider, AiApiConfig> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<AiProvider, AiApiConfig>()
        raw.lines().forEach { line ->
            val parts = line.split("\t")
            if (parts.size >= 4) {
                val provider = runCatching { AiProvider.valueOf(parts[0]) }.getOrNull() ?: return@forEach
                val decKey = credentialCipher.decrypt(parts[1]).orEmpty()
                result[provider] = AiApiConfig(
                    provider = provider,
                    apiKey = decKey,
                    baseUrl = parts[2].ifBlank { provider.defaultBaseUrl },
                    model = parts[3].ifBlank { provider.defaultModel },
                )
            }
        }
        return result
    }

    suspend fun trustRemoteImageOrigin(senderEmail: String) {
        val normalized = senderEmail.trim().lowercase()
        if (normalized.isEmpty()) return
        val domain = normalized.substringAfter("@", "")
        updateSettings { current ->
            val updated = buildSet {
                addAll(current.trustedImageOrigins)
                add(normalized)
                if (domain.isNotEmpty()) add("@$domain")
            }
            current.copy(trustedImageOrigins = updated)
        }
    }
}
