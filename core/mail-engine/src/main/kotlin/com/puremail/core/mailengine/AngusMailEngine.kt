package com.puremail.core.mailengine

import android.content.Context
import com.puremail.core.database.dao.AccountDao
import com.puremail.core.database.dao.AttachmentDao
import com.puremail.core.database.dao.ContactDao
import com.puremail.core.database.dao.FolderDao
import com.puremail.core.database.dao.MessageDao
import com.puremail.core.database.dao.OperationDao
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.database.entity.AttachmentEntity
import com.puremail.core.database.entity.ContactEntity
import com.puremail.core.database.entity.FolderEntity
import com.puremail.core.database.entity.MessageEntity
import com.puremail.core.database.entity.OperationEntity
import com.puremail.core.database.prefs.SettingsDataStore
import com.puremail.core.database.prefs.StoredMailPreferences
import com.puremail.core.database.security.CredentialCipher
import com.puremail.core.model.DeliveryType
import com.puremail.core.model.DownloadState
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailAccount
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.UIDFolder
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import jakarta.mail.search.ComparisonTerm
import jakarta.mail.search.MessageIDTerm
import jakarta.mail.search.ReceivedDateTerm
import jakarta.mail.search.SentDateTerm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.eclipse.angus.mail.imap.IMAPFolder
import org.eclipse.angus.mail.imap.IMAPStore
import java.io.File
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SyncSummary(
    val syncedAccounts: Int,
    val newMessages: Int,
    val processedOperations: Int,
    val skippedDemoAccounts: Int,
    val errors: List<String>,
)

/**
 * 基于 Eclipse Angus Mail 的生产级 IMAP/SMTP 协议引擎（对标 FairEmail + Thunderbird）：
 * 1. 按服务器能力条件发送 RFC 2971 IMAP ID（完美兼容 QQ / 163 / 126 / 139）；
 * 2. 两阶段识别 RFC 6154 SPECIAL-USE 与中文文件夹名，同步收件箱/已发送/草稿/已删除/垃圾邮件/自建文件夹；
 * 3. UIDVALIDITY 校验 + UID 增量拉取，支持防状态闪回（仅当无待执行操作时才由远端 FLAGS 覆盖本地）；
 * 4. 离线队列复用单连接批量回写，支持 MOVE/ARCHIVE/RESTORE/DELETE+EXPUNGE 与死信自动清理；
 * 5. 大 HTML 正文落盘私有文件，附件与 cid: 内嵌图按需通过 sectionId 流式下载。
 */
@Singleton
class AngusMailEngine @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val accountDao: AccountDao,
    private val folderDao: FolderDao,
    private val messageDao: MessageDao,
    private val attachmentDao: AttachmentDao,
    private val contactDao: ContactDao,
    private val operationDao: OperationDao,
    private val settingsDataStore: SettingsDataStore,
    private val credentialCipher: CredentialCipher,
) : MailEngineContract {

    private val syncMutex = Mutex()

    companion object {
        const val BODY_FILE_PREFIX = "file://"
        private const val MAX_INLINE_HTML_CHARS = 32_000
        private const val MAX_INLINE_TEXT_CHARS = 16_000
        private const val INITIAL_INBOX_SYNC_LIMIT = 50
        private const val DEFAULT_REFRESH_BATCH_SIZE = 20
        private const val SEARCH_WINDOW_DAYS = 90L
        private const val MAX_OPERATION_RETRIES = 5

        // 与系统通用标准文件夹 ID 保持一致
        const val STD_FOLDER_INBOX = 1L
        const val STD_FOLDER_SENT = 6L
        const val STD_FOLDER_DRAFTS = 7L
        const val STD_FOLDER_ARCHIVE = 8L
        const val STD_FOLDER_SPAM = 9L
        const val STD_FOLDER_TRASH = 10L

        /**
         * 结合 RFC 6154 SPECIAL-USE 属性与中英文名称回退识别远端文件夹类型。
         */
        fun classifyRemoteFolderType(
            serverPath: String,
            attributes: Array<String>? = null,
            alreadyAssigned: Set<FolderType> = emptySet(),
        ): FolderType? {
            val attrs = attributes.orEmpty().map { it.lowercase() }
            if ("\\noselect" in attrs || "\\all" in attrs) return null

            val byAttr = when {
                "\\inbox" in attrs -> FolderType.INBOX
                "\\sent" in attrs -> FolderType.SENT
                "\\drafts" in attrs -> FolderType.DRAFTS
                "\\trash" in attrs -> FolderType.TRASH
                "\\junk" in attrs -> FolderType.SPAM
                "\\archive" in attrs -> FolderType.ARCHIVE
                else -> null
            }

            val normalized = serverPath.lowercase().trim()
            val leafName = normalized.substringAfterLast('/').substringAfterLast('.')
            val byName = when {
                normalized == "inbox" || leafName == "inbox" -> FolderType.INBOX
                leafName in setOf("sent", "sent messages", "sent items", "sent mail", "已发送") ||
                    normalized.contains("已发送") -> FolderType.SENT
                leafName in setOf("drafts", "draft", "草稿箱", "草稿") ||
                    normalized.contains("草稿") -> FolderType.DRAFTS
                leafName in setOf("trash", "deleted", "deleted messages", "deleted items", "bin", "已删除", "废纸篓", "回收站") ||
                    normalized.contains("已删除") -> FolderType.TRASH
                leafName in setOf("junk", "junk e-mail", "spam", "bulk mail", "垃圾邮件", "广告邮件") ||
                    normalized.contains("垃圾") -> FolderType.SPAM
                leafName in setOf("archive", "archives", "归档", "归档邮件") -> FolderType.ARCHIVE
                else -> FolderType.CUSTOM
            }

            val candidate = byAttr ?: byName
            // 参照 FairEmail：同一特殊文件夹已被占用时降级为自建文件夹，避免双 Sent/双 Trash
            return if (candidate != FolderType.CUSTOM && candidate in alreadyAssigned) {
                FolderType.CUSTOM
            } else {
                candidate
            }
        }
    }

    override suspend fun verifyConnection(account: MailAccount): Result<Unit> {
        val entity = accountDao.getById(account.id)
            ?: return Result.failure(IllegalArgumentException("账号不存在"))
        return verifyAccountEntity(entity)
    }

    suspend fun verifyAccountEntity(account: AccountEntity): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(account.incomingHost.isNotBlank()) { "未配置收件服务器地址" }
            require(!account.incomingPassword.isNullOrBlank()) { "未填写密码或客户端授权码" }

            val store = connectImapStore(account)
            try {
                val inbox = store.getFolder("INBOX")
                if (!inbox.exists()) error("无法访问收件箱 INBOX")
            } finally {
                runCatching { store.close() }
            }
        }
    }

    suspend fun syncAllConfiguredAccounts(
        refreshBatchSize: Int = DEFAULT_REFRESH_BATCH_SIZE,
        targetAccountId: Long? = null,
        targetFolderId: Long = STD_FOLDER_INBOX,
        targetFolderType: FolderType = FolderType.INBOX,
    ): SyncSummary = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            // 自动清理可能由旧版本并发同步遗留的重复邮件
            runCatching {
                messageDao.deduplicateByUid()
                messageDao.deduplicateBySignature()
            }

            val prefs = runCatching { settingsDataStore.preferences.first() }.getOrDefault(StoredMailPreferences())
            val allAccounts = if (targetAccountId != null) {
                listOfNotNull(accountDao.getById(targetAccountId))
            } else {
                accountDao.getAll()
            }
            var syncedCount = 0
            var totalNew = 0
            var totalOps = 0
            var skippedDemo = 0
            val errors = mutableListOf<String>()

            for (account in allAccounts) {
                if (account.incomingHost.isBlank() || account.incomingPassword.isNullOrBlank()) {
                    skippedDemo++
                    continue
                }
                syncSingleAccount(
                    account = account,
                    refreshBatchSize = refreshBatchSize,
                    targetFolderId = targetFolderId,
                    targetFolderType = targetFolderType,
                    prefs = prefs,
                )
                    .onSuccess { (newMsgs, opsDone) ->
                        syncedCount++
                        totalNew += newMsgs
                        totalOps += opsDone
                    }
                    .onFailure { err ->
                        val detail = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
                        errors.add("${account.emailAddress}: $detail")
                    }
            }

            SyncSummary(
                syncedAccounts = syncedCount,
                newMessages = totalNew,
                processedOperations = totalOps,
                skippedDemoAccounts = skippedDemo,
                errors = errors,
            )
        }
    }

    /**
     * 底部上滑分页加载更早的老邮件（仅限收件箱调用）：每次最多拉取 pageSize 封，按真实时间倒序紧接当前列表末尾。
     */
    suspend fun loadOlderMessages(
        selectedAccountId: Long?,
        selectedFolderId: Long,
        folderType: FolderType,
        pageSize: Int = DEFAULT_REFRESH_BATCH_SIZE,
    ): SyncSummary = withContext(Dispatchers.IO) {
        if (folderType != FolderType.INBOX) {
            return@withContext SyncSummary(0, 0, 0, 0, emptyList())
        }
        syncMutex.withLock {
            val targetAccounts = if (selectedAccountId != null) {
                listOfNotNull(accountDao.getById(selectedAccountId))
            } else {
                accountDao.getAll()
            }.filter { it.incomingHost.isNotBlank() && !it.incomingPassword.isNullOrBlank() }

            var syncedCount = 0
            var totalLoaded = 0
            val errors = mutableListOf<String>()
            val effectiveFolderId = STD_FOLDER_INBOX
            val prefs = runCatching { settingsDataStore.preferences.first() }.getOrDefault(StoredMailPreferences())

            for (account in targetAccounts) {
                runCatching {
                    val store = connectImapStore(account)
                    try {
                        val remotePath = resolveRemoteFolderPath(account.id, effectiveFolderId)
                        val remoteFolder = store.getFolder(remotePath) as? IMAPFolder
                            ?: return@runCatching 0
                        if (!remoteFolder.exists()) return@runCatching 0
                        remoteFolder.open(Folder.READ_ONLY)
                        try {
                            val totalCount = remoteFolder.messageCount
                            if (totalCount <= 0) return@runCatching 0

                            val localUids = messageDao.getUidsByAccountAndFolder(account.id, effectiveFolderId).toHashSet()

                            // 全量 UID 差集分页（零漏信）：先用极轻量 FetchProfile(UID) 拉全箱 UID，绝不按 oldestLocalTs 截断漏信
                            val allMsgs = remoteFolder.getMessages(1, totalCount)
                            if (allMsgs.isEmpty()) return@runCatching 0

                            val uidProfile = FetchProfile().apply {
                                add(UIDFolder.FetchProfileItem.UID)
                            }
                            runCatching { remoteFolder.fetch(allMsgs, uidProfile) }

                            val missingCandidates = allMsgs
                                .map { msg -> msg to runCatching { remoteFolder.getUID(msg) }.getOrDefault(0L) }
                                .filter { (_, uid) -> uid > 0L && uid !in localUids }
                                .sortedByDescending { it.second }

                            if (missingCandidates.isEmpty()) return@runCatching 0

                            // 取候选窗口（最多 max(pageSize*3, 120) 封）拉信头并按真实收件时间降序取 pageSize 封
                            val windowSize = maxOf(pageSize * 3, 120).coerceAtMost(missingCandidates.size)
                            val candidateMsgs = missingCandidates.take(windowSize).map { it.first }.toTypedArray()

                            val headerProfile = FetchProfile().apply {
                                add(FetchProfile.Item.FLAGS)
                                add(FetchProfile.Item.ENVELOPE)
                            }
                            runCatching { remoteFolder.fetch(candidateMsgs, headerProfile) }

                            val nextOlderBatch = missingCandidates.take(windowSize)
                                .map { (msg, uid) ->
                                    val ts = runCatching { (msg.receivedDate ?: msg.sentDate)?.time }.getOrNull() ?: 0L
                                    Triple(msg, uid, ts)
                                }
                                .sortedWith(compareByDescending<Triple<Message, Long, Long>> { it.third }.thenByDescending { it.second })
                                .take(pageSize)

                            var loaded = 0
                            for ((remoteMsg, uid, _) in nextOlderBatch) {
                                runCatching {
                                    if (persistSingleRemoteMessage(account, effectiveFolderId, uid, remoteMsg, prefs)) {
                                        loaded++
                                    }
                                }
                            }
                            loaded
                        } finally {
                            runCatching { remoteFolder.close(false) }
                        }
                    } finally {
                        runCatching { store.close() }
                    }
                }.onSuccess { loaded ->
                    syncedCount++
                    totalLoaded += loaded
                }.onFailure { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
                    errors.add("${account.emailAddress}: $detail")
                }
            }

            SyncSummary(
                syncedAccounts = syncedCount,
                newMessages = totalLoaded,
                processedOperations = 0,
                skippedDemoAccounts = 0,
                errors = errors,
            )
        }
    }

    private suspend fun syncSingleAccount(
        account: AccountEntity,
        refreshBatchSize: Int,
        targetFolderId: Long,
        targetFolderType: FolderType,
        prefs: StoredMailPreferences,
    ): Result<Pair<Int, Int>> = runCatching {
        val store = connectImapStore(account)
        var newMessagesCount = 0
        var opsDone = 0

        try {
            val existingFolders = folderDao.getByAccount(account.id)
            val isFirstSync = existingFolders.none { it.type == FolderType.INBOX.name && it.lastSyncedUid > 0L }
            val discoveredFolders = if (isFirstSync || existingFolders.isEmpty()) {
                discoverAndRegisterFolders(account, store)
            } else {
                existingFolders
            }

            // 1. 复用同一 IMAP 连接先回写离线队列
            opsDone = processPendingOperations(account, store)

            if (isFirstSync) {
                // 首次登录：同步大收件箱 + 其余所有标准文件夹与自建文件夹，每个最近 50 封
                val inboxFolder = discoveredFolders.firstOrNull { it.type == FolderType.INBOX.name }
                if (inboxFolder != null) {
                    newMessagesCount += syncRemoteFolder(
                        account = account,
                        store = store,
                        cursorFolder = inboxFolder,
                        targetMessageFolderId = STD_FOLDER_INBOX,
                        initialLimit = INITIAL_INBOX_SYNC_LIMIT,
                        prefs = prefs,
                    )
                }

                val secondaryTypes = listOf(
                    FolderType.SENT to STD_FOLDER_SENT,
                    FolderType.TRASH to STD_FOLDER_TRASH,
                    FolderType.DRAFTS to STD_FOLDER_DRAFTS,
                    FolderType.SPAM to STD_FOLDER_SPAM,
                    FolderType.ARCHIVE to STD_FOLDER_ARCHIVE,
                )
                for ((folderType, stdFolderId) in secondaryTypes) {
                    val cursor = discoveredFolders.firstOrNull { it.type == folderType.name } ?: continue
                    runCatching {
                        newMessagesCount += syncRemoteFolder(
                            account = account,
                            store = store,
                            cursorFolder = cursor,
                            targetMessageFolderId = stdFolderId,
                            initialLimit = INITIAL_INBOX_SYNC_LIMIT,
                            prefs = prefs,
                        )
                    }
                }

                val customFolders = discoveredFolders.filter { it.type == FolderType.CUSTOM.name }
                for (customCursor in customFolders) {
                    runCatching {
                        newMessagesCount += syncRemoteFolder(
                            account = account,
                            store = store,
                            cursorFolder = customCursor,
                            targetMessageFolderId = customCursor.id,
                            initialLimit = INITIAL_INBOX_SYNC_LIMIT,
                            prefs = prefs,
                        )
                    }
                }
            } else {
                // 对应文件夹对应刷新机制：仅刷新当前所在文件夹，大收件箱收到新邮件后自动通过 Room SSOT 联动所有小文件夹
                val limit = refreshBatchSize.coerceIn(1, 50)
                val (cursorFolder, mappedTargetFolderId) = when (targetFolderType) {
                    FolderType.SENT -> discoveredFolders.firstOrNull { it.type == FolderType.SENT.name } to STD_FOLDER_SENT
                    FolderType.DRAFTS -> discoveredFolders.firstOrNull { it.type == FolderType.DRAFTS.name } to STD_FOLDER_DRAFTS
                    FolderType.ARCHIVE -> discoveredFolders.firstOrNull { it.type == FolderType.ARCHIVE.name } to STD_FOLDER_ARCHIVE
                    FolderType.SPAM -> discoveredFolders.firstOrNull { it.type == FolderType.SPAM.name } to STD_FOLDER_SPAM
                    FolderType.TRASH -> discoveredFolders.firstOrNull { it.type == FolderType.TRASH.name } to STD_FOLDER_TRASH
                    FolderType.CUSTOM -> discoveredFolders.firstOrNull { it.id == targetFolderId } to targetFolderId
                    else -> discoveredFolders.firstOrNull { it.type == FolderType.INBOX.name } to STD_FOLDER_INBOX
                }
                if (cursorFolder != null) {
                    newMessagesCount += syncRemoteFolder(
                        account = account,
                        store = store,
                        cursorFolder = cursorFolder,
                        targetMessageFolderId = mappedTargetFolderId,
                        initialLimit = limit,
                        prefs = prefs,
                    )
                }
            }
        } finally {
            runCatching { store.close() }
        }
        newMessagesCount to opsDone
    }

    private suspend fun discoverAndRegisterFolders(
        account: AccountEntity,
        store: IMAPStore,
    ): List<FolderEntity> {
        val result = mutableListOf<FolderEntity>()
        val assignedSpecialTypes = mutableSetOf<FolderType>()

        val remoteFolders = runCatching { store.defaultFolder.list("*") }
            .getOrElse { listOfNotNull(runCatching { store.getFolder("INBOX") }.getOrNull()).toTypedArray() }

        for (remote in remoteFolders) {
            val fullName = remote.fullName ?: continue
            val attrs = (remote as? IMAPFolder)?.let { runCatching { it.attributes }.getOrNull() }
            val mappedType = classifyRemoteFolderType(fullName, attrs, assignedSpecialTypes) ?: continue
            if (mappedType != FolderType.CUSTOM) {
                assignedSpecialTypes.add(mappedType)
            }

            val existing = folderDao.getByAccountAndPath(account.id, fullName)
            val entity = if (existing != null) {
                existing
            } else {
                val insertedId = folderDao.insert(
                    FolderEntity(
                        accountId = account.id,
                        name = remote.name?.takeIf { it.isNotBlank() } ?: fullName,
                        serverPath = fullName,
                        type = mappedType.name,
                    ),
                )
                folderDao.getById(insertedId) ?: continue
            }
            result.add(entity)
        }

        // 兜底保证 INBOX 始终存在
        if (result.none { it.type == FolderType.INBOX.name }) {
            val existingInbox = folderDao.getByAccountAndPath(account.id, "INBOX")
            val inboxEntity = existingInbox ?: run {
                val id = folderDao.insert(
                    FolderEntity(
                        accountId = account.id,
                        name = "收件箱",
                        serverPath = "INBOX",
                        type = FolderType.INBOX.name,
                    ),
                )
                folderDao.getById(id)
            }
            if (inboxEntity != null) result.add(0, inboxEntity)
        }
        return result
    }

    /**
     * 对单个远端文件夹执行生产级增量同步（参照 FairEmail Core.java）：
     * 1. UIDVALIDITY 校验；
     * 2. IMAP SEARCH 最近 90 天窗口 + 首尾双向兜底（彻底无视 QQ 邮箱序号/UID 与时间乱序问题）；
     * 3. 轻量 FetchProfile(UID, FLAGS, ENVELOPE) 按真实收件时间降序取最新 N 封；
     * 4. 与本地已有 UID 集合求差集（缺哪封补哪封，绝不因单调 lastSyncedUid 永久漏信）。
     */
    private suspend fun syncRemoteFolder(
        account: AccountEntity,
        store: IMAPStore,
        cursorFolder: FolderEntity,
        targetMessageFolderId: Long,
        initialLimit: Int,
        prefs: StoredMailPreferences = StoredMailPreferences(),
    ): Int {
        val remoteFolder = store.getFolder(cursorFolder.serverPath) as? IMAPFolder ?: return 0
        if (!remoteFolder.exists()) return 0

        var newCount = 0
        remoteFolder.open(Folder.READ_ONLY)
        try {
            val totalCount = remoteFolder.messageCount
            if (totalCount <= 0) return 0

            val remoteUidValidity = runCatching { remoteFolder.uidValidity }.getOrDefault(0L)
            var uidValidityChanged = false
            if (remoteUidValidity > 0L && cursorFolder.uidValidity > 0L && cursorFolder.uidValidity != remoteUidValidity) {
                messageDao.deleteByAccountAndFolder(account.id, targetMessageFolderId)
                folderDao.updateSyncCursor(cursorFolder.id, remoteUidValidity, 0L)
                uidValidityChanged = true
            }

            // 极速通道（Fast-Path）：非首次同步且 UIDVALIDITY 未变化时，仅拉取 > lastSyncedUid 的新邮件，无新邮件立即秒停！
            if (!uidValidityChanged && cursorFolder.lastSyncedUid > 0L) {
                val uidNext = runCatching { remoteFolder.uidNext }.getOrDefault(0L)
                if (uidNext > 0L && uidNext <= cursorFolder.lastSyncedUid + 1L) {
                    return 0
                }
                val freshMessages = runCatching {
                    remoteFolder.getMessagesByUID(cursorFolder.lastSyncedUid + 1L, UIDFolder.LASTUID)
                        .filter { msg ->
                            val uid = runCatching { remoteFolder.getUID(msg) }.getOrDefault(0L)
                            uid > cursorFolder.lastSyncedUid
                        }
                        .toTypedArray()
                }.getOrDefault(emptyArray())

                if (freshMessages.isEmpty()) {
                    return 0
                }

                val headerProfile = FetchProfile().apply {
                    add(UIDFolder.FetchProfileItem.UID)
                    add(FetchProfile.Item.FLAGS)
                    add(FetchProfile.Item.ENVELOPE)
                }
                runCatching { remoteFolder.fetch(freshMessages, headerProfile) }

                val localUids = messageDao.getUidsByAccountAndFolder(account.id, targetMessageFolderId).toHashSet()
                var maxUidSuccess = cursorFolder.lastSyncedUid
                val batch = freshMessages
                    .map { msg -> msg to runCatching { remoteFolder.getUID(msg) }.getOrDefault(0L) }
                    .filter { (_, uid) -> uid > cursorFolder.lastSyncedUid && uid !in localUids }
                    .sortedByDescending { it.second }
                    .take(initialLimit)

                for ((remoteMsg, uid) in batch) {
                    runCatching {
                        if (persistSingleRemoteMessage(account, targetMessageFolderId, uid, remoteMsg, prefs)) {
                            newCount++
                            if (uid > maxUidSuccess) maxUidSuccess = uid
                        }
                    }
                }
                if (maxUidSuccess > cursorFolder.lastSyncedUid) {
                    folderDao.updateSyncCursor(
                        folderId = cursorFolder.id,
                        uidValidity = if (remoteUidValidity > 0L) remoteUidValidity else cursorFolder.uidValidity,
                        lastUid = maxUidSuccess,
                    )
                }
                return newCount
            }

            // 1. 首次同步收集候选邮件：优先 IMAP SEARCH 最近 90 天，同时兼顾首尾双向兜底，避免 QQ 邮箱序号乱序漏拉新邮件
            val candidatesByNumber = LinkedHashMap<Int, Message>()
            val sinceDate = Date(System.currentTimeMillis() - SEARCH_WINDOW_DAYS * 24L * 3600L * 1000L)
            val searched = runCatching {
                remoteFolder.search(ReceivedDateTerm(ComparisonTerm.GE, sinceDate))
            }.recoverCatching {
                remoteFolder.search(SentDateTerm(ComparisonTerm.GE, sinceDate))
            }.getOrDefault(emptyArray())

            // 若 90 天搜索结果过多（如上千封），仅保留首尾各最多 120 封，防止单次信头拉取过慢
            val trimmedSearched = if (searched.size > 240) {
                searched.take(120) + searched.takeLast(120)
            } else {
                searched.toList()
            }
            trimmedSearched.forEach { msg -> candidatesByNumber[msg.messageNumber] = msg }

            // 若时间窗口内不足 initialLimit 封，补充首尾双向兜底（或 <=200 封时全量）
            if (candidatesByNumber.size < initialLimit) {
                if (totalCount <= 200) {
                    runCatching { remoteFolder.getMessages(1, totalCount) }
                        .getOrDefault(emptyArray())
                        .forEach { msg -> candidatesByNumber[msg.messageNumber] = msg }
                } else {
                    val tailStart = (totalCount - initialLimit + 1).coerceAtLeast(1)
                    runCatching { remoteFolder.getMessages(tailStart, totalCount) }
                        .getOrDefault(emptyArray())
                        .forEach { msg -> candidatesByNumber[msg.messageNumber] = msg }

                    val headEnd = initialLimit.coerceAtMost(totalCount)
                    runCatching { remoteFolder.getMessages(1, headEnd) }
                        .getOrDefault(emptyArray())
                        .forEach { msg -> candidatesByNumber[msg.messageNumber] = msg }
                }
            }

            val candidateArray = candidatesByNumber.values.toTypedArray()
            if (candidateArray.isEmpty()) return 0

            // 2. 使用最稳妥的轻量 FetchProfile（不批量拉 CONTENT_INFO，避开 QQ 邮箱 BODYSTRUCTURE 异常）
            val headerProfile = FetchProfile().apply {
                add(UIDFolder.FetchProfileItem.UID)
                add(FetchProfile.Item.FLAGS)
                add(FetchProfile.Item.ENVELOPE)
            }
            runCatching { remoteFolder.fetch(candidateArray, headerProfile) }

            // 3. 按真实收件/发件时间严格降序排列，取最新的 initialLimit 封
            val sortedLatest = candidateArray
                .map { msg ->
                    val ts = runCatching { (msg.receivedDate ?: msg.sentDate)?.time }.getOrNull() ?: 0L
                    val uid = runCatching { remoteFolder.getUID(msg) }.getOrDefault(0L)
                    Triple(msg, uid, ts)
                }
                .sortedWith(compareByDescending<Triple<Message, Long, Long>> { it.third }.thenByDescending { it.second })
                .take(initialLimit)

            // 4. 与本地已有 UID 集合求差集：缺哪封补哪封，已有邮件同步远端 FLAGS（防乐观状态闪回）
            val localUids = messageDao.getUidsByAccountAndFolder(account.id, targetMessageFolderId).toHashSet()
            var maxUidSuccess = cursorFolder.lastSyncedUid

            for ((remoteMsg, uid, _) in sortedLatest) {
                if (uid <= 0L) continue
                if (uid in localUids) {
                    runCatching {
                        val local = messageDao.getByAccountFolderAndUid(account.id, targetMessageFolderId, uid)
                            ?: return@runCatching
                        if (operationDao.countPendingForMessage(local.id) == 0) {
                            val remoteRead = runCatching { remoteMsg.isSet(Flags.Flag.SEEN) }.getOrDefault(local.isRead)
                            val remoteStarred = runCatching { remoteMsg.isSet(Flags.Flag.FLAGGED) }.getOrDefault(local.isStarred)
                            if (remoteRead != local.isRead || remoteStarred != local.isStarred) {
                                messageDao.updateRemoteFlags(local.id, remoteRead, remoteStarred)
                            }
                        }
                    }
                    continue
                }

                runCatching {
                    val inserted = persistSingleRemoteMessage(
                        account = account,
                        targetFolderId = targetMessageFolderId,
                        uid = uid,
                        remoteMsg = remoteMsg,
                        prefs = prefs,
                    )
                    if (inserted) {
                        newCount++
                        localUids.add(uid)
                        if (uid > maxUidSuccess) maxUidSuccess = uid
                    }
                }
            }

            // 5. 更新同步游标：推进至 max(maxUidSuccess, uidNext - 1)，确保下次无新邮件时 uidNext 检查瞬间秒停
            val remoteUidNext = runCatching { remoteFolder.uidNext }.getOrDefault(0L)
            val resolvedLastUid = maxOf(
                maxUidSuccess,
                if (remoteUidNext > 1L) remoteUidNext - 1L else 0L,
            )
            if (remoteUidValidity > 0L || resolvedLastUid > cursorFolder.lastSyncedUid) {
                folderDao.updateSyncCursor(
                    folderId = cursorFolder.id,
                    uidValidity = if (remoteUidValidity > 0L) remoteUidValidity else cursorFolder.uidValidity,
                    lastUid = resolvedLastUid,
                )
            }
        } finally {
            runCatching { remoteFolder.close(false) }
        }
        return newCount
    }

    private suspend fun persistSingleRemoteMessage(
        account: AccountEntity,
        targetFolderId: Long,
        uid: Long,
        remoteMsg: Message,
        prefs: StoredMailPreferences = StoredMailPreferences(),
    ): Boolean {
        val fromAddr = runCatching { remoteMsg.from?.firstOrNull() as? InternetAddress }.getOrNull()
        val senderEmail = fromAddr?.address.orEmpty().trim().ifBlank { "unknown@mail" }
        val senderName = fromAddr?.personal
            ?.let(MimeMessageExtractor::decodeMimeHeader)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: senderEmail.substringBefore("@")
        val subject = runCatching { remoteMsg.subject }
            .getOrNull()
            ?.let(MimeMessageExtractor::decodeMimeHeader)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "(无主题)"

        val extracted = runCatching { MimeMessageExtractor.extract(remoteMsg) }
            .getOrElse { ExtractedMimeContent("", null, emptyList()) }
        val sanitized = extracted.htmlBody?.let {
            runCatching { HtmlSanitizer.sanitize(it, blockRemoteImages = true) }.getOrNull()
        }
        val preview = sanitized?.plainTextPreview
            ?.takeIf { it.isNotBlank() }
            ?: extracted.plainText.replace(Regex("\\s+"), " ").trim().take(140)
                .ifBlank { "(无正文摘要)" }

        val toList = runCatching {
            remoteMsg.getRecipients(Message.RecipientType.TO)
                ?.mapNotNull { (it as? InternetAddress)?.address }
                .orEmpty()
        }.getOrDefault(emptyList())
        val ccList = runCatching {
            remoteMsg.getRecipients(Message.RecipientType.CC)
                ?.mapNotNull { (it as? InternetAddress)?.address }
                .orEmpty()
        }.getOrDefault(emptyList())

        val delivery = when {
            toList.any { it.equals(account.emailAddress, ignoreCase = true) } -> DeliveryType.TO
            ccList.any { it.equals(account.emailAddress, ignoreCase = true) } -> DeliveryType.CC
            else -> DeliveryType.BCC
        }

        val storedHtml = persistBodyIfLarge(
            accountId = account.id,
            folderId = targetFolderId,
            uid = uid,
            rawHtml = sanitized?.safeHtml,
        )
        val safeBodyText = extracted.plainText.ifBlank { preview }.take(MAX_INLINE_TEXT_CHARS)
        val timestamp = runCatching { (remoteMsg.receivedDate ?: remoteMsg.sentDate)?.time }
            .getOrNull() ?: System.currentTimeMillis()
        val subjectTrimmed = subject.take(300)

        // 双重防重校验：先按 UID 查重，再按 (发件人 + 主题 + 时间戳) 签名查重，彻底根除重复拉取 Bug
        if (uid > 0L && messageDao.getByAccountFolderAndUid(account.id, targetFolderId, uid) != null) {
            return false
        }
        if (messageDao.findDuplicateBySignature(account.id, targetFolderId, senderEmail, subjectTrimmed, timestamp) != null) {
            return false
        }

        var effectiveFolderId = targetFolderId
        var isRead = runCatching { remoteMsg.isSet(Flags.Flag.SEEN) }.getOrDefault(false)
        var isStarred = runCatching { remoteMsg.isSet(Flags.Flag.FLAGGED) }.getOrDefault(false)
        val visibleAttachments = extracted.attachments.filter { !it.isInline }

        // 应用本地邮件黑名单与过滤规则（仅针对收件箱新邮件）
        if (effectiveFolderId == STD_FOLDER_INBOX) {
            val senderLower = senderEmail.lowercase()
            val senderDomain = senderLower.substringAfter("@", "")
            val isBlocked = prefs.blockedSenders.any { raw ->
                val rule = raw.trim().lowercase()
                rule.isNotEmpty() && (senderLower == rule || (senderDomain.isNotEmpty() && rule == "@$senderDomain"))
            }
            if (isBlocked) {
                effectiveFolderId = STD_FOLDER_SPAM
                isRead = true
            } else {
                val subjectLower = subjectTrimmed.lowercase()
                for (rawRule in prefs.filterRules) {
                    val parts = rawRule.split("|", limit = 2)
                    if (parts.size != 2) continue
                    val keyword = parts[0].trim().lowercase()
                    val action = parts[1].trim().uppercase()
                    if (keyword.isNotEmpty() && (subjectLower.contains(keyword) || senderLower.contains(keyword))) {
                        when (action) {
                            "MARK_READ" -> isRead = true
                            "STAR" -> isStarred = true
                            "ARCHIVE" -> effectiveFolderId = STD_FOLDER_ARCHIVE
                            "TRASH" -> effectiveFolderId = STD_FOLDER_TRASH
                        }
                    }
                }
            }
        }

        val insertedId = messageDao.insert(
            MessageEntity(
                accountId = account.id,
                folderId = effectiveFolderId,
                serverUid = uid,
                senderName = senderName,
                senderEmail = senderEmail,
                toAddresses = toList.joinToString(", ").take(500),
                ccAddresses = ccList.joinToString(", ").take(500),
                subject = subjectTrimmed,
                preview = preview,
                bodyText = safeBodyText,
                bodyHtml = storedHtml,
                hasBlockedRemoteImages = sanitized?.hasBlockedRemoteImages ?: false,
                timestampMillis = timestamp,
                isRead = isRead,
                isStarred = isStarred,
                hasAttachments = visibleAttachments.isNotEmpty(),
                deliveryType = delivery.name,
            ),
        )

        if (extracted.attachments.isNotEmpty()) {
            attachmentDao.insertAll(
                extracted.attachments.map { meta ->
                    AttachmentEntity(
                        messageId = insertedId,
                        accountId = account.id,
                        fileName = meta.fileName,
                        mimeType = meta.mimeType,
                        sizeBytes = meta.sizeBytes,
                        senderName = senderName,
                        receivedAtMillis = timestamp,
                        category = meta.category.name,
                        downloadState = DownloadState.CLOUD.name,
                        partId = meta.partId,
                        contentId = meta.contentId,
                    )
                },
            )
        }
        return true
    }

    private fun persistBodyIfLarge(accountId: Long, folderId: Long, uid: Long, rawHtml: String?): String? {
        if (rawHtml.isNullOrBlank()) return null
        if (rawHtml.length <= MAX_INLINE_HTML_CHARS) return rawHtml
        return runCatching {
            val dir = File(appContext.filesDir, "bodies").apply { mkdirs() }
            val file = File(dir, "body_${accountId}_${folderId}_${uid}.html")
            file.writeText(rawHtml, Charsets.UTF_8)
            BODY_FILE_PREFIX + file.absolutePath
        }.getOrElse {
            rawHtml.take(MAX_INLINE_HTML_CHARS)
        }
    }

    private suspend fun processPendingOperations(account: AccountEntity, store: IMAPStore): Int {
        operationDao.purgeExceededRetries(MAX_OPERATION_RETRIES)
        val pending = operationDao.getPendingByAccount(account.id)
        if (pending.isEmpty()) return 0

        var processed = 0
        for (op in pending) {
            runCatching {
                when (op.action) {
                    "SEND" -> sendQueuedMessage(account, store, op)
                    "MARK_READ", "MARK_UNREAD", "STAR", "UNSTAR" -> applyImapFlagOp(account, store, op)
                    "DELETE" -> moveImapMessage(account, store, op, targetType = FolderType.TRASH)
                    "ARCHIVE" -> moveImapMessage(account, store, op, targetType = FolderType.ARCHIVE)
                    "RESTORE" -> moveImapMessage(account, store, op, targetType = FolderType.INBOX)
                    "MOVE" -> moveImapMessageToFolderId(account, store, op)
                    "EXPUNGE" -> expungeImapMessage(account, store, op)
                    else -> Unit
                }
            }.onSuccess {
                operationDao.remove(op.id)
                processed++
            }.onFailure { err ->
                operationDao.recordFailure(op.id, err.message ?: "回写失败")
            }
        }
        return processed
    }

    private suspend fun sendQueuedMessage(account: AccountEntity, store: IMAPStore, op: OperationEntity) {
        val msgId = op.messageId ?: return
        val entity = messageDao.getById(msgId) ?: return
        val password = credentialCipher.decrypt(account.outgoingPassword ?: account.incomingPassword)
            ?.takeIf { it.isNotBlank() }
            ?: error("缺少发件密码/授权码")

        val fromAddr = entity.senderEmail.ifBlank { account.emailAddress }
        val domain = fromAddr.substringAfter("@", "puremail.local").ifBlank { "puremail.local" }
        val generatedMessageId = "<puremail.${UUID.randomUUID()}@$domain>"

        val session = MailSessionFactory.createSmtpSession(account)
        val mime = object : MimeMessage(session) {
            override fun updateMessageID() {
                setHeader("Message-ID", generatedMessageId)
            }
        }.apply {
            setFrom(InternetAddress(fromAddr, account.displayName, "UTF-8"))
            entity.toAddresses.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { addr ->
                addRecipient(Message.RecipientType.TO, InternetAddress(addr))
            }
            entity.ccAddresses.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { addr ->
                addRecipient(Message.RecipientType.CC, InternetAddress(addr))
            }
            setHeader("X-Mailer", "PureMail Android")
            sentDate = Date()
            setSubject(entity.subject, "UTF-8")
            setText(entity.bodyText, "UTF-8")
            saveChanges()
        }

        val proto = if (account.outgoingSecurity.equals("TLS", ignoreCase = true) || account.outgoingPort == 465) {
            "smtps"
        } else {
            "smtp"
        }
        val transport = session.getTransport(proto)
        try {
            transport.connect(account.outgoingHost.trim(), account.outgoingPort, account.outgoingUsername.trim(), password)
            transport.sendMessage(mime, mime.allRecipients)
        } finally {
            runCatching { transport.close() }
        }

        // 参照 FairEmail EXISTS 探测机制：检查远端 Sent 是否已自动落盘，未自动存时才手动 APPEND，杜绝双份已发送
        runCatching {
            val sentPath = folderDao.getByAccountAndType(account.id, FolderType.SENT.name)?.serverPath
                ?: return@runCatching
            val sentFolder = store.getFolder(sentPath) as? IMAPFolder ?: return@runCatching
            if (!sentFolder.exists()) return@runCatching
            sentFolder.open(Folder.READ_WRITE)
            try {
                val alreadySaved = runCatching {
                    sentFolder.search(MessageIDTerm(generatedMessageId)).isNotEmpty()
                }.getOrDefault(false)
                if (!alreadySaved) {
                    mime.setFlag(Flags.Flag.SEEN, true)
                    sentFolder.appendMessages(arrayOf(mime))
                }
            } finally {
                runCatching { sentFolder.close(false) }
            }
        }
    }

    private suspend fun resolveRemoteFolderPath(accountId: Long, folderId: Long): String {
        val targetType = when (folderId) {
            STD_FOLDER_INBOX -> FolderType.INBOX
            STD_FOLDER_SENT -> FolderType.SENT
            STD_FOLDER_DRAFTS -> FolderType.DRAFTS
            STD_FOLDER_ARCHIVE -> FolderType.ARCHIVE
            STD_FOLDER_SPAM -> FolderType.SPAM
            STD_FOLDER_TRASH -> FolderType.TRASH
            else -> null
        }
        if (targetType != null) {
            folderDao.getByAccountAndType(accountId, targetType.name)?.serverPath?.let { return it }
            return if (targetType == FolderType.INBOX) "INBOX" else targetType.name
        }
        return folderDao.getById(folderId)?.serverPath ?: "INBOX"
    }

    private suspend fun applyImapFlagOp(account: AccountEntity, store: IMAPStore, op: OperationEntity) {
        val msgId = op.messageId ?: return
        val entity = messageDao.getById(msgId) ?: return
        if (entity.serverUid <= 0L) return

        val remotePath = resolveRemoteFolderPath(account.id, entity.folderId)
        val folder = store.getFolder(remotePath) as? IMAPFolder ?: return
        if (!folder.exists()) return
        folder.open(Folder.READ_WRITE)
        try {
            val remote = folder.getMessageByUID(entity.serverUid) ?: return
            when (op.action) {
                "MARK_READ" -> remote.setFlag(Flags.Flag.SEEN, true)
                "MARK_UNREAD" -> remote.setFlag(Flags.Flag.SEEN, false)
                "STAR" -> remote.setFlag(Flags.Flag.FLAGGED, true)
                "UNSTAR" -> remote.setFlag(Flags.Flag.FLAGGED, false)
            }
        } finally {
            runCatching { folder.close(false) }
        }
    }

    private suspend fun moveImapMessage(
        account: AccountEntity,
        store: IMAPStore,
        op: OperationEntity,
        targetType: FolderType,
    ) {
        val msgId = op.messageId ?: return
        val entity = messageDao.getById(msgId) ?: return
        if (entity.serverUid <= 0L) return

        val sourceFolderId = op.payloadJson.toLongOrNull() ?: STD_FOLDER_INBOX
        val sourcePath = resolveRemoteFolderPath(account.id, sourceFolderId)
        val targetPath = folderDao.getByAccountAndType(account.id, targetType.name)?.serverPath
            ?: if (targetType == FolderType.INBOX) "INBOX" else null

        val source = store.getFolder(sourcePath) as? IMAPFolder ?: return
        if (!source.exists()) return
        source.open(Folder.READ_WRITE)
        try {
            val remote = source.getMessageByUID(entity.serverUid) ?: return
            if (targetPath != null && !targetPath.equals(sourcePath, ignoreCase = true)) {
                val target = store.getFolder(targetPath)
                if (target.exists()) {
                    source.copyMessages(arrayOf(remote), target)
                }
            }
            remote.setFlag(Flags.Flag.DELETED, true)
            runCatching { source.expunge() }
        } finally {
            runCatching { source.close(false) }
        }
    }

    private suspend fun moveImapMessageToFolderId(
        account: AccountEntity,
        store: IMAPStore,
        op: OperationEntity,
    ) {
        val msgId = op.messageId ?: return
        val targetFolderId = op.folderId ?: return
        val entity = messageDao.getById(msgId) ?: return
        if (entity.serverUid <= 0L) return

        val sourceFolderId = op.payloadJson.toLongOrNull() ?: STD_FOLDER_INBOX
        val sourcePath = resolveRemoteFolderPath(account.id, sourceFolderId)
        val targetPath = resolveRemoteFolderPath(account.id, targetFolderId)

        val source = store.getFolder(sourcePath) as? IMAPFolder ?: return
        if (!source.exists()) return
        source.open(Folder.READ_WRITE)
        try {
            val remote = source.getMessageByUID(entity.serverUid) ?: return
            if (!targetPath.equals(sourcePath, ignoreCase = true)) {
                val target = store.getFolder(targetPath)
                if (target.exists()) {
                    source.copyMessages(arrayOf(remote), target)
                }
            }
            remote.setFlag(Flags.Flag.DELETED, true)
            runCatching { source.expunge() }
        } finally {
            runCatching { source.close(false) }
        }
    }

    private suspend fun expungeImapMessage(account: AccountEntity, store: IMAPStore, op: OperationEntity) {
        val uid = op.payloadJson.toLongOrNull() ?: return
        val sourcePath = resolveRemoteFolderPath(account.id, op.folderId ?: STD_FOLDER_TRASH)
        val folder = store.getFolder(sourcePath) as? IMAPFolder ?: return
        if (!folder.exists()) return
        folder.open(Folder.READ_WRITE)
        try {
            val remote = folder.getMessageByUID(uid) ?: return
            remote.setFlag(Flags.Flag.DELETED, true)
            runCatching { folder.expunge() }
        } finally {
            runCatching { folder.close(false) }
        }
    }

    /**
     * 供详情页 WebView 拦截 cid: 内嵌图片时按需下载并返回本地文件（支持精确匹配 + 前缀/文件名模糊兜底）。
     */
    suspend fun resolveInlineCidFile(messageId: Long, contentId: String): Pair<File, String>? =
        withContext(Dispatchers.IO) {
            val normalizedCid = contentId.trim().trim('<', '>')
            val att = attachmentDao.findByMessageAndContentId(messageId, normalizedCid)
                ?: attachmentDao.getByMessageId(messageId).firstOrNull { candidate ->
                    val cid = candidate.contentId?.trim()?.trim('<', '>').orEmpty()
                    cid.equals(normalizedCid, ignoreCase = true) ||
                        (cid.isNotEmpty() && normalizedCid.startsWith(cid.substringBefore("@"), ignoreCase = true)) ||
                        candidate.fileName.substringBeforeLast(".").equals(normalizedCid.substringBefore("@"), ignoreCase = true)
                }
                ?: return@withContext null
            val file = downloadAttachment(att.id).getOrNull() ?: return@withContext null
            file to att.mimeType
        }

    suspend fun downloadAttachment(attachmentId: Long): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val att = attachmentDao.getById(attachmentId) ?: error("附件记录不存在")
            att.localUri?.let { existingPath ->
                val existingFile = File(existingPath)
                if (existingFile.exists() && existingFile.length() > 0L) {
                    return@runCatching existingFile
                }
            }

            val dir = File(appContext.filesDir, "attachments").apply { mkdirs() }
            val safeName = att.fileName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")
            val targetFile = File(dir, "${att.id}_$safeName")

            val msg = messageDao.getById(att.messageId) ?: error("关联邮件不存在")
            val account = accountDao.getById(att.accountId) ?: error("关联账号不存在")
            require(msg.serverUid > 0L && !account.incomingPassword.isNullOrBlank()) { "缺少服务器信息，无法下载附件" }

            val remotePath = resolveRemoteFolderPath(account.id, msg.folderId)
            val store = connectImapStore(account)
            try {
                val folder = store.getFolder(remotePath) as? IMAPFolder ?: error("无法打开远程文件夹")
                folder.open(Folder.READ_ONLY)
                try {
                    val remoteMsg = folder.getMessageByUID(msg.serverUid) ?: error("服务器上未找到原邮件")
                    val targetPart = findAttachmentPart(
                        part = remoteMsg,
                        currentPath = "1",
                        targetPartId = att.partId,
                        targetContentId = att.contentId,
                        targetFileName = att.fileName,
                    ) ?: error("邮件中未找到附件：${att.fileName}")
                    targetPart.inputStream.use { input ->
                        targetFile.outputStream().use { output -> input.copyTo(output) }
                    }
                } finally {
                    runCatching { folder.close(false) }
                }
            } finally {
                runCatching { store.close() }
            }

            attachmentDao.updateDownloadState(att.id, DownloadState.LOCAL.name, targetFile.absolutePath)
            targetFile
        }
    }

    private fun findAttachmentPart(
        part: Part,
        currentPath: String,
        targetPartId: String?,
        targetContentId: String?,
        targetFileName: String,
    ): Part? {
        if (!targetPartId.isNullOrBlank() && currentPath == targetPartId) return part

        val currentCid = runCatching { part.getHeader("Content-ID")?.firstOrNull() }
            .getOrNull()?.trim()?.trim('<', '>')
        if (!targetContentId.isNullOrBlank() && currentCid.equals(targetContentId, ignoreCase = true)) return part

        val name = runCatching { part.fileName?.let(MimeMessageExtractor::decodeFileName) }.getOrNull()
        if (name != null && name.equals(targetFileName, ignoreCase = true)) return part

        if (runCatching { part.isMimeType("multipart/*") }.getOrDefault(false)) {
            val mp = runCatching { part.content as? Multipart }.getOrNull() ?: return null
            for (i in 0 until mp.count) {
                val found = findAttachmentPart(
                    part = mp.getBodyPart(i),
                    currentPath = "$currentPath.${i + 1}",
                    targetPartId = targetPartId,
                    targetContentId = targetContentId,
                    targetFileName = targetFileName,
                )
                if (found != null) return found
            }
        }
        return null
    }

    private fun connectImapStore(account: AccountEntity): IMAPStore {
        val session = MailSessionFactory.createImapSession(account)
        val proto = if (account.incomingSecurity.equals("TLS", ignoreCase = true) || account.incomingPort == 993) {
            "imaps"
        } else {
            "imap"
        }
        val store = session.getStore(proto) as IMAPStore
        val rawPassword = credentialCipher.decrypt(account.incomingPassword)
        store.connect(
            account.incomingHost.trim(),
            account.incomingPort,
            account.incomingUsername.trim(),
            rawPassword,
        )
        // 参考 FairEmail：仅当服务器声明支持 ID 能力时才发送 RFC 2971 IMAP ID
        if (runCatching { store.hasCapability("ID") }.getOrDefault(false)) {
            runCatching { store.id(MailSessionFactory.imapIdClientInfo) }
        }
        return store
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MailEngineModule {
    @Binds
    @Singleton
    abstract fun bindMailEngine(impl: AngusMailEngine): MailEngineContract
}
