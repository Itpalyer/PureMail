package com.puremail.app.data.mock

import com.puremail.app.data.ai.AiApiConfig
import com.puremail.app.data.ai.AiProvider
import com.puremail.app.data.signature.MailSignature
import com.puremail.core.designsystem.theme.AppLanguage
import com.puremail.core.designsystem.theme.PureMailThemeMode
import com.puremail.core.designsystem.theme.ResolvedLanguage
import com.puremail.core.designsystem.theme.trSync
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 联系人领域模型（对应侧边栏左下角联系人入口）。
 */
data class MailContact(
    val id: Long,
    val name: String,
    val email: String,
    val isVip: Boolean = false,
    val messageCount: Int = 1,
    val note: String = "",
)

/**
 * 邮件聚合模式（支持用户自主选择）。
 */
enum class MessageThreadingMode(val displayName: String, val displayNameEn: String) {
    OFF("关闭聚合", "Off"),
    BY_SENDER("同一发送者邮箱聚合", "By Sender"),
    BY_SUBJECT("同一主题聚合", "By Subject"),
    BY_CONVERSATION("往来邮件聚合", "By Conversation"),
    ;

    fun displayName(isEnglish: Boolean): String = if (isEnglish) displayNameEn else displayName

    fun displayName(lang: ResolvedLanguage): String = when (this) {
        OFF -> trSync(lang, "关闭聚合", "Off", "スレッド無効", "스레드 끄기")
        BY_SENDER -> trSync(lang, "同一发送者邮箱聚合", "By Sender", "送信者ごとにまとめる", "보낸 사람별 묶기")
        BY_SUBJECT -> trSync(lang, "同一主题聚合", "By Subject", "件名ごとにまとめる", "제목별 묶기")
        BY_CONVERSATION -> trSync(lang, "往来邮件聚合", "By Conversation", "スレッド表示", "대화별 묶기")
    }
}

/**
 * 用户偏好设置（包含 AI 总开关、HTML 多签名模板、外观主题、四语切换及过滤规则）。
 */
data class MailSettings(
    val previewLines: Int = 1,
    val showAvatarInList: Boolean = true,
    val autoThreadMessages: Boolean = true,
    val threadingMode: MessageThreadingMode = MessageThreadingMode.BY_CONVERSATION,
    val enabledThreadingRules: Set<MessageThreadingMode> = setOf(MessageThreadingMode.BY_CONVERSATION),
    val bccSelfOnSend: Boolean = false,
    val loadFullBodyOnMobileData: Boolean = true,
    val aiMasterEnabled: Boolean = true,
    val aiSmartNamingEnabled: Boolean = true,
    val aiSummaryEnabled: Boolean = true,
    val aiTranslateEnabled: Boolean = true,
    val aiTranslateTargetLanguage: String = "简体中文",
    val aiApiConfig: AiApiConfig = AiApiConfig(provider = AiProvider.DEEPSEEK),
    val aiProviderConfigs: Map<AiProvider, AiApiConfig> = emptyMap(),
    val trustedImageOrigins: Set<String> = emptySet(),
    val syncBatchSize: Int = 20,
    val newMailNotificationEnabled: Boolean = true,
    val syncIntervalMinutes: Int = 15,
    val filterRules: Set<String> = emptySet(),
    val blockedSenders: Set<String> = emptySet(),
    val themeMode: PureMailThemeMode = PureMailThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val signatureEnabled: Boolean = true,
    val signatures: List<MailSignature> = emptyList(),
    val defaultSignatureId: String = "",
) {
    val effectiveAiSummaryEnabled: Boolean
        get() = aiMasterEnabled && aiSummaryEnabled

    val effectiveAiTranslateEnabled: Boolean
        get() = aiMasterEnabled && aiTranslateEnabled

    val effectiveAiSmartNamingEnabled: Boolean
        get() = aiMasterEnabled && aiSmartNamingEnabled

    fun resolveSignatureForAccount(accountId: Long?): MailSignature? {
        if (!signatureEnabled || signatures.isEmpty()) return null
        if (accountId != null) {
            signatures.firstOrNull { it.boundAccountId == accountId }?.let { return it }
        }
        return signatures.firstOrNull { it.id == defaultSignatureId }
            ?: signatures.firstOrNull { it.boundAccountId == null }
            ?: signatures.firstOrNull()
    }

    fun threadingSummaryText(isEnglish: Boolean = false): String {
        val active = enabledThreadingRules.filter { it != MessageThreadingMode.OFF }
        return if (active.isEmpty()) {
            if (isEnglish) "Off" else "已关闭"
        } else {
            active.joinToString(" · ") { it.displayName(isEnglish) }
        }
    }

    fun threadingSummaryText(lang: ResolvedLanguage): String {
        val active = enabledThreadingRules.filter { it != MessageThreadingMode.OFF }
        return if (active.isEmpty()) {
            trSync(lang, "已关闭", "Off", "オフ", "꺼짐")
        } else {
            active.joinToString(" · ") { it.displayName(lang) }
        }
    }

    fun configForProvider(provider: AiProvider): AiApiConfig {
        return aiProviderConfigs[provider]
            ?: if (aiApiConfig.provider == provider) aiApiConfig else AiApiConfig(
                provider = provider,
                apiKey = "",
                baseUrl = provider.defaultBaseUrl,
                model = provider.defaultModel,
            )
    }

    fun isImageOriginTrusted(senderEmail: String): Boolean {
        val normalized = senderEmail.trim().lowercase()
        if (normalized.isEmpty()) return false
        val domain = normalized.substringAfter("@", "")
        return normalized in trustedImageOrigins || (domain.isNotEmpty() && "@$domain" in trustedImageOrigins)
    }
}

/**
 * 邮件详情扩展信息。
 */
data class MessageDetailExtra(
    val messageId: Long,
    val toAddresses: List<String>,
    val ccAddresses: List<String> = emptyList(),
    val bodyParagraphs: List<String>,
    val bodyHtml: String? = null,
    val hasBlockedRemoteImages: Boolean = true,
    val aiSummary: String? = null,
    val isBodyLoaded: Boolean = true,
)

/**
 * 全虚构示例数据仓库（已彻底去除任何个人真实账号与邮件信息）：
 * 支持标准文件夹（含已删除邮件）、各账号自建文件夹、批量归档/删除/标已读、联系人/VIP 联动与手动/扫码新增账号。
 */
@Singleton
class MockMailRepository @Inject constructor() {

    companion object {
        const val FOLDER_INBOX = 1L
        const val FOLDER_VIP = 2L
        const val FOLDER_STARRED = 3L
        const val FOLDER_UNREAD = 4L
        const val FOLDER_HAS_ATTACHMENT = 5L
        const val FOLDER_SENT = 6L
        const val FOLDER_DRAFTS = 7L
        const val FOLDER_ARCHIVE = 8L
        const val FOLDER_SPAM = 9L
        const val FOLDER_TRASH = 10L
    }

    private val _accounts = MutableStateFlow(initialAccounts())
    val accounts: StateFlow<List<MailAccount>> = _accounts.asStateFlow()

    private val _folders = MutableStateFlow(initialFolders())
    val folders: StateFlow<List<MailFolder>> = _folders.asStateFlow()

    private val _messages = MutableStateFlow(initialMessages())
    val messages: StateFlow<List<MailMessage>> = _messages.asStateFlow()

    private val _attachments = MutableStateFlow(initialAttachments())
    val attachments: StateFlow<List<MailAttachment>> = _attachments.asStateFlow()

    private val _contacts = MutableStateFlow(initialContacts())
    val contacts: StateFlow<List<MailContact>> = _contacts.asStateFlow()

    private val _settings = MutableStateFlow(MailSettings())
    val settings: StateFlow<MailSettings> = _settings.asStateFlow()

    private val detailExtras: MutableMap<Long, MessageDetailExtra> = initialDetailExtras().toMutableMap()

    fun getDetailExtra(message: MailMessage): MessageDetailExtra {
        return detailExtras[message.id] ?: MessageDetailExtra(
            messageId = message.id,
            toAddresses = listOf(accountEmailOf(message.accountId)),
            bodyParagraphs = listOf(
                message.preview,
                "本邮件为演示数据，接入真实 IMAP/SMTP 协议引擎后将展示完整 HTML 安全清洗正文。",
            ),
            hasBlockedRemoteImages = false,
            aiSummary = "要点：${message.subject}（来自 ${message.senderName}）。",
        )
    }

    fun markRead(messageId: Long, isRead: Boolean = true) {
        markMessagesRead(setOf(messageId), isRead)
    }

    fun markMessagesRead(messageIds: Set<Long>, isRead: Boolean) {
        _messages.update { list ->
            list.map { if (it.id in messageIds) it.copy(isRead = isRead) else it }
        }
    }

    fun toggleStar(messageId: Long) {
        _messages.update { list ->
            list.map { if (it.id == messageId) it.copy(isStarred = !it.isStarred) else it }
        }
    }

    fun starMessages(messageIds: Set<Long>, starred: Boolean) {
        _messages.update { list ->
            list.map { if (it.id in messageIds) it.copy(isStarred = starred) else it }
        }
    }

    fun archiveMessages(messageIds: Set<Long>) {
        _messages.update { list ->
            list.map { if (it.id in messageIds) it.copy(folderId = FOLDER_ARCHIVE) else it }
        }
    }

    /**
     * 非回收站邮件先移至「已删除邮件」，已在回收站的邮件执行彻底删除。
     */
    fun deleteMessage(messageId: Long): Boolean {
        var permanentlyDeleted = false
        _messages.update { list ->
            val target = list.firstOrNull { it.id == messageId } ?: return@update list
            if (target.folderId == FOLDER_TRASH) {
                permanentlyDeleted = true
                list.filterNot { it.id == messageId }
            } else {
                list.map { if (it.id == messageId) it.copy(folderId = FOLDER_TRASH) else it }
            }
        }
        return permanentlyDeleted
    }

    fun deleteMessages(messageIds: Set<Long>): Int {
        var affected = 0
        _messages.update { list ->
            list.mapNotNull { msg ->
                if (msg.id !in messageIds) {
                    msg
                } else {
                    affected++
                    if (msg.folderId == FOLDER_TRASH) null else msg.copy(folderId = FOLDER_TRASH)
                }
            }
        }
        return affected
    }

    fun restoreMessage(messageId: Long) {
        _messages.update { list ->
            list.map { if (it.id == messageId) it.copy(folderId = FOLDER_INBOX) else it }
        }
    }

    fun toggleContactVip(contactId: Long) {
        var targetEmail: String? = null
        var newVipState = false
        _contacts.update { list ->
            list.map { contact ->
                if (contact.id == contactId) {
                    targetEmail = contact.email
                    newVipState = !contact.isVip
                    contact.copy(isVip = newVipState)
                } else {
                    contact
                }
            }
        }
        val email = targetEmail ?: return
        _messages.update { list ->
            list.map { msg ->
                if (msg.senderEmail.equals(email, ignoreCase = true)) {
                    msg.copy(isVipSender = newVipState)
                } else {
                    msg
                }
            }
        }
    }

    fun addManualAccount(
        emailAddress: String,
        displayName: String,
        providerTag: String,
        isPendingAuth: Boolean = false,
    ): MailAccount {
        val existing = _accounts.value.firstOrNull { it.emailAddress.equals(emailAddress, ignoreCase = true) }
        if (existing != null) return existing

        val nextId = (_accounts.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val resolvedTag = providerTag.ifBlank {
            emailAddress.substringAfter("@", "M").substringBefore(".").take(3).uppercase()
        }
        val account = MailAccount(
            id = nextId,
            emailAddress = emailAddress.trim(),
            displayName = displayName.ifBlank { emailAddress.substringBefore("@") },
            accountName = displayName.ifBlank { emailAddress },
            providerTag = resolvedTag,
            isPendingAuth = isPendingAuth,
            aliases = listOf(
                MailAlias(id = nextId * 10 + 1, label = "默认账号", emailAddress = emailAddress.trim(), isDefault = true),
            ),
        )
        _accounts.update { it + account }

        val nextFolderId = (_folders.value.maxOfOrNull { it.id } ?: 400L) + 1L
        _folders.update {
            it + MailFolder(
                id = nextFolderId,
                accountId = account.id,
                name = "重要归档",
                serverPath = "Custom/Important",
                type = FolderType.CUSTOM,
                unreadCount = 0,
            )
        }
        return account
    }

    fun importThunderbirdAccounts(qrAccounts: List<TbQrAccount>): List<MailAccount> {
        return qrAccounts.map { tbAccount ->
            val preset = MailProviderPresets.detectByEmail(tbAccount.primaryEmail)
            addManualAccount(
                emailAddress = tbAccount.primaryEmail,
                displayName = tbAccount.accountName,
                providerTag = preset?.tag ?: tbAccount.primaryEmail.substringAfter("@", "TB").take(2).uppercase(),
                isPendingAuth = tbAccount.needsCredentials,
            )
        }
    }

    fun toggleDownloadAttachment(attachmentId: Long) {
        _attachments.update { list ->
            list.map { att ->
                if (att.id == attachmentId) att.copy(downloadState = DownloadState.LOCAL) else att
            }
        }
    }

    fun sendMessage(
        fromAccountId: Long,
        to: String,
        cc: String,
        subject: String,
        body: String,
    ) {
        val nextId = (_messages.value.maxOfOrNull { it.id } ?: 100L) + 1L
        val senderAccount = _accounts.value.firstOrNull { it.id == fromAccountId } ?: _accounts.value.first()
        val newMsg = MailMessage(
            id = nextId,
            accountId = fromAccountId,
            folderId = FOLDER_SENT,
            senderName = "发给 ${to.substringBefore("@").ifBlank { to }}",
            senderEmail = senderAccount.emailAddress,
            subject = subject.ifBlank { "(无主题)" },
            preview = body.replace("\n", " ").take(80).ifBlank { "(无正文)" },
            timestampMillis = System.currentTimeMillis(),
            isRead = true,
            isStarred = false,
            hasAttachments = false,
            deliveryType = DeliveryType.TO,
            threadCount = 1,
        )
        detailExtras[nextId] = MessageDetailExtra(
            messageId = nextId,
            toAddresses = to.split(",", ";", " ").filter { it.isNotBlank() },
            ccAddresses = cc.split(",", ";", " ").filter { it.isNotBlank() },
            bodyParagraphs = body.split("\n").filter { it.isNotBlank() }.ifEmpty { listOf("(无正文)") },
            hasBlockedRemoteImages = false,
            aiSummary = "你发送给 $to 的邮件：${newMsg.subject}",
        )
        _messages.update { listOf(newMsg) + it }
    }

    fun updateSettings(transform: (MailSettings) -> MailSettings) {
        _settings.update(transform)
    }

    private fun accountEmailOf(accountId: Long): String =
        _accounts.value.firstOrNull { it.id == accountId }?.emailAddress ?: "demo@puremail.app"

    private fun initialAccounts(): List<MailAccount> = listOf(
        MailAccount(
            id = 1L,
            emailAddress = "alex.chen@qq.com",
            displayName = "QQ 演示邮箱",
            accountName = "QQ 邮箱",
            providerTag = "QQ",
            aliases = listOf(
                MailAlias(11L, "默认账号", "alex.chen@qq.com", isDefault = true),
                MailAlias(12L, "数字账号", "100860001@qq.com"),
                MailAlias(13L, "字母账号", "alex_studio@foxmail.com"),
            ),
        ),
        MailAccount(
            id = 2L,
            emailAddress = "studio.demo@163.com",
            displayName = "网易 163 演示邮箱",
            accountName = "163 邮箱",
            providerTag = "163",
            aliases = listOf(
                MailAlias(21L, "默认账号", "studio.demo@163.com", isDefault = true),
                MailAlias(22L, "手机号别名", "13800138000@163.com"),
            ),
        ),
        MailAccount(
            id = 3L,
            emailAddress = "cloud.sample@139.com",
            displayName = "139 演示邮箱",
            accountName = "139 邮箱",
            providerTag = "139",
            aliases = listOf(
                MailAlias(31L, "默认账号", "cloud.sample@139.com", isDefault = true),
            ),
        ),
    )

    private fun initialFolders(): List<MailFolder> = listOf(
        MailFolder(id = FOLDER_INBOX, accountId = null, name = "收件箱", serverPath = "INBOX", type = FolderType.INBOX),
        MailFolder(id = FOLDER_VIP, accountId = null, name = "VIP 收件箱", serverPath = "VIP", type = FolderType.VIP),
        MailFolder(id = FOLDER_STARRED, accountId = null, name = "星标邮件", serverPath = "STARRED", type = FolderType.STARRED),
        MailFolder(id = FOLDER_UNREAD, accountId = null, name = "未读邮件", serverPath = "UNREAD", type = FolderType.UNREAD),
        MailFolder(id = FOLDER_HAS_ATTACHMENT, accountId = null, name = "含附件邮件", serverPath = "ATTACHMENTS", type = FolderType.HAS_ATTACHMENT),
        MailFolder(id = FOLDER_SENT, accountId = null, name = "已发送", serverPath = "Sent", type = FolderType.SENT),
        MailFolder(id = FOLDER_DRAFTS, accountId = null, name = "草稿箱", serverPath = "Drafts", type = FolderType.DRAFTS),
        MailFolder(id = FOLDER_ARCHIVE, accountId = null, name = "归档邮件", serverPath = "Archive", type = FolderType.ARCHIVE),
        MailFolder(id = FOLDER_SPAM, accountId = null, name = "垃圾邮件", serverPath = "Junk", type = FolderType.SPAM),
        MailFolder(id = FOLDER_TRASH, accountId = null, name = "已删除邮件", serverPath = "Trash", type = FolderType.TRASH),
        MailFolder(id = 101L, accountId = 1L, name = "研发项目", serverPath = "Projects", type = FolderType.CUSTOM),
        MailFolder(id = 102L, accountId = 1L, name = "技术周刊", serverPath = "Weekly", type = FolderType.CUSTOM),
        MailFolder(id = 201L, accountId = 2L, name = "电子发票", serverPath = "Invoices", type = FolderType.CUSTOM),
        MailFolder(id = 202L, accountId = 2L, name = "安全审计", serverPath = "Security", type = FolderType.CUSTOM),
        MailFolder(id = 301L, accountId = 3L, name = "账单回执", serverPath = "Receipts", type = FolderType.CUSTOM),
        MailFolder(id = 302L, accountId = 3L, name = "旅行行程", serverPath = "Travel", type = FolderType.CUSTOM),
    )

    private fun initialMessages(): List<MailMessage> {
        val today2122 = timeAt(daysAgo = 0, hour = 21, minute = 22)
        val today2015 = timeAt(daysAgo = 0, hour = 20, minute = 15)
        val today1430 = timeAt(daysAgo = 0, hour = 14, minute = 30)
        val today1020 = timeAt(daysAgo = 0, hour = 10, minute = 20)
        val today0905 = timeAt(daysAgo = 0, hour = 9, minute = 5)
        val today0812 = timeAt(daysAgo = 0, hour = 8, minute = 12)
        val yesterday1840 = timeAt(daysAgo = 1, hour = 18, minute = 40)
        val yesterday1125 = timeAt(daysAgo = 1, hour = 11, minute = 25)
        val earlier = timeAt(daysAgo = 3, hour = 15, minute = 10)

        return listOf(
            MailMessage(
                id = 1L,
                accountId = 2L,
                folderId = FOLDER_INBOX,
                senderName = "星河安全中心",
                senderEmail = "security@nebula-cloud.example",
                subject = "新客户端授权登录提醒",
                preview = "检测到您的邮箱账号在 Android 设备完成 IMAP 授权登录，请确认是否为本人操作",
                timestampMillis = today2122,
                isRead = false,
                isStarred = true,
                hasAttachments = false,
                isVipSender = true,
                deliveryType = DeliveryType.TO,
                threadCount = 2,
            ),
            MailMessage(
                id = 2L,
                accountId = 1L,
                folderId = FOLDER_INBOX,
                senderName = "产品设计组",
                senderEmail = "design@aurora-lab.example",
                subject = "PureMail v1.0 交互走查意见汇总",
                preview = "附件包含新版收件箱顶部毛玻璃滚动规范与长按滑动多选交互说明，请评审",
                timestampMillis = today2015,
                isRead = false,
                isStarred = true,
                hasAttachments = true,
                isVipSender = true,
                deliveryType = DeliveryType.TO,
                threadCount = 3,
            ),
            MailMessage(
                id = 3L,
                accountId = 1L,
                folderId = FOLDER_INBOX,
                senderName = "OpenSource Weekly",
                senderEmail = "digest@osweekly.example",
                subject = "Issue #412: Modern Android Compose & Mail Protocols",
                preview = "This week we explore Jetpack Compose transitions, IMAP IDLE optimization, and Rust mail cores.",
                timestampMillis = today1430,
                isRead = false,
                hasAttachments = false,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
            MailMessage(
                id = 4L,
                accountId = 2L,
                folderId = FOLDER_INBOX,
                senderName = "极光云服务",
                senderEmail = "billing@aurora-cloud.example",
                subject = "本月云主机资源账单与使用报告",
                preview = "您的 11 月份计算与对象存储账单已生成，明细报表 PDF 见邮件附件",
                timestampMillis = today1020,
                isRead = true,
                isStarred = false,
                hasAttachments = true,
                isVipSender = false,
                deliveryType = DeliveryType.CC,
                threadCount = 1,
            ),
            MailMessage(
                id = 5L,
                accountId = 3L,
                folderId = FOLDER_INBOX,
                senderName = "团队日程助手",
                senderEmail = "calendar@workspace.example",
                subject = "邀请：周五下午 15:00 架构评审会",
                preview = "议题：Room 离线队列与多账号别名发信流程确认，会议链接见正文",
                timestampMillis = today0905,
                isRead = false,
                hasAttachments = false,
                isVipSender = true,
                isCalendarInvite = true,
                deliveryType = DeliveryType.TO,
                threadCount = 2,
            ),
            MailMessage(
                id = 6L,
                accountId = 1L,
                folderId = FOLDER_INBOX,
                senderName = "Nordic Design Store",
                senderEmail = "hello@nordic-demo.example",
                subject = "Autumn Studio Collection Preview",
                preview = "Explore minimal desk accessories and lighting crafted for calm workspaces.",
                timestampMillis = today0812,
                isRead = true,
                deliveryType = DeliveryType.BCC,
                threadCount = 1,
            ),
            MailMessage(
                id = 7L,
                accountId = 3L,
                folderId = FOLDER_INBOX,
                senderName = "航旅管家",
                senderEmail = "ticket@skyway-demo.example",
                subject = "【行程确认】上海虹桥 -> 北京首都 电子客票行程单",
                preview = "您的机票已出票，值机柜台信息及电子行程单 PDF 请查收附件",
                timestampMillis = yesterday1840,
                isRead = false,
                hasAttachments = true,
                isVipSender = true,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
            MailMessage(
                id = 8L,
                accountId = 1L,
                folderId = 102L, // QQ 自建文件夹：技术周刊
                senderName = "前端与移动端月刊",
                senderEmail = "editor@mobile-monthly.example",
                subject = "2026 第 11 期：Compose 性能调优与渲染管线",
                preview = "深度拆解 LazyColumn 重组优化、WebView 池化复用与暗黑模式样式注入方案",
                timestampMillis = yesterday1125,
                isRead = false,
                isStarred = true,
                hasAttachments = true,
                isVipSender = false,
                deliveryType = DeliveryType.TO,
                threadCount = 2,
            ),
            MailMessage(
                id = 9L,
                accountId = 1L,
                folderId = 101L, // QQ 自建文件夹：研发项目
                senderName = "CI 构建机器人",
                senderEmail = "ci@build-bot.example",
                subject = "PureMail #128 构建与单元测试报告",
                preview = "全部 6 个模块编译通过，附带覆盖率报告与 UI 截图压缩包",
                timestampMillis = earlier,
                isRead = true,
                hasAttachments = true,
                deliveryType = DeliveryType.CC,
                threadCount = 1,
            ),
            MailMessage(
                id = 10L,
                accountId = 2L,
                folderId = 201L, // 163 自建文件夹：电子发票
                senderName = "云端发票助手",
                senderEmail = "invoice@einvoice-demo.example",
                subject = "【电子发票】办公外设采购增值税普通发票",
                preview = "价税合计 ¥399.00，PDF 电子发票已随附件送达，请及时归档报销",
                timestampMillis = yesterday1125,
                isRead = true,
                hasAttachments = true,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
            MailMessage(
                id = 11L,
                accountId = 3L,
                folderId = 301L, // 139 自建文件夹：账单回执
                senderName = "通信账单中心",
                senderEmail = "bill@carrier-demo.example",
                subject = "11 月通信服务电子对账单",
                preview = "本月套餐使用情况与流量明细已整理完成，点击查看详情",
                timestampMillis = earlier,
                isRead = false,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
            MailMessage(
                id = 12L,
                accountId = 1L,
                folderId = FOLDER_TRASH,
                senderName = "活动推广中心",
                senderEmail = "promo@demo-store.example",
                subject = "限时会员权益即将到期（已删除示例）",
                preview = "此邮件位于「已删除邮件」中，支持恢复至收件箱或确认后彻底删除",
                timestampMillis = yesterday1840,
                isRead = true,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
            MailMessage(
                id = 13L,
                accountId = 2L,
                folderId = FOLDER_TRASH,
                senderName = "历史归档提醒",
                senderEmail = "noreply@archive-demo.example",
                subject = "季度清理汇总通知（已删除示例）",
                preview = "这是 163 演示账号下的已删除邮件记录，可在详情页一键恢复",
                timestampMillis = earlier,
                isRead = true,
                deliveryType = DeliveryType.TO,
                threadCount = 1,
            ),
        )
    }

    private fun initialContacts(): List<MailContact> = listOf(
        MailContact(1L, "星河安全中心", "security@nebula-cloud.example", isVip = true, messageCount = 6, note = "安全提醒"),
        MailContact(2L, "产品设计组", "design@aurora-lab.example", isVip = true, messageCount = 9, note = "交互评审"),
        MailContact(3L, "团队日程助手", "calendar@workspace.example", isVip = true, messageCount = 5, note = "会议日程"),
        MailContact(4L, "航旅管家", "ticket@skyway-demo.example", isVip = true, messageCount = 4, note = "差旅行程"),
        MailContact(5L, "OpenSource Weekly", "digest@osweekly.example", isVip = false, messageCount = 11, note = "技术订阅"),
        MailContact(6L, "极光云服务", "billing@aurora-cloud.example", isVip = false, messageCount = 7, note = "云账单"),
        MailContact(7L, "CI 构建机器人", "ci@build-bot.example", isVip = false, messageCount = 14, note = "研发构建"),
    )

    private fun initialAttachments(): List<MailAttachment> = listOf(
        MailAttachment(
            id = 101L,
            messageId = 2L,
            accountId = 1L,
            fileName = "PureMail-UI交互走查规范-v1.0.pdf",
            mimeType = "application/pdf",
            sizeBytes = 3_420_160L,
            senderName = "产品设计组",
            receivedAtMillis = timeAt(daysAgo = 0, hour = 20, minute = 15),
            category = AttachmentCategory.DOCUMENT,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 102L,
            messageId = 9L,
            accountId = 1L,
            fileName = "compose-preview-inbox.png",
            mimeType = "image/png",
            sizeBytes = 248_320L,
            senderName = "CI 构建机器人",
            receivedAtMillis = timeAt(daysAgo = 3, hour = 15, minute = 10),
            category = AttachmentCategory.IMAGE,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 103L,
            messageId = 9L,
            accountId = 1L,
            fileName = "compose-preview-drawer.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 164_800L,
            senderName = "CI 构建机器人",
            receivedAtMillis = timeAt(daysAgo = 3, hour = 15, minute = 10),
            category = AttachmentCategory.IMAGE,
            downloadState = DownloadState.LOCAL,
        ),
        MailAttachment(
            id = 104L,
            messageId = 4L,
            accountId = 2L,
            fileName = "2026-11-云资源账单明细.pdf",
            mimeType = "application/pdf",
            sizeBytes = 1_920_400L,
            senderName = "极光云服务",
            receivedAtMillis = timeAt(daysAgo = 0, hour = 10, minute = 20),
            category = AttachmentCategory.DOCUMENT,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 105L,
            messageId = 7L,
            accountId = 3L,
            fileName = "电子客票行程单-SHA-PEK.pdf",
            mimeType = "application/pdf",
            sizeBytes = 285_600L,
            senderName = "航旅管家",
            receivedAtMillis = timeAt(daysAgo = 1, hour = 18, minute = 40),
            category = AttachmentCategory.DOCUMENT,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 106L,
            messageId = 10L,
            accountId = 2L,
            fileName = "11月电子发票合集.zip",
            mimeType = "application/zip",
            sizeBytes = 1_452_000L,
            senderName = "云端发票助手",
            receivedAtMillis = timeAt(daysAgo = 1, hour = 11, minute = 25),
            category = AttachmentCategory.ARCHIVE,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 107L,
            messageId = 2L,
            accountId = 1L,
            fileName = "评审会语音备忘.m4a",
            mimeType = "audio/mp4",
            sizeBytes = 4_820_000L,
            senderName = "产品设计组",
            receivedAtMillis = timeAt(daysAgo = 0, hour = 20, minute = 15),
            category = AttachmentCategory.AUDIO,
            downloadState = DownloadState.CLOUD,
        ),
        MailAttachment(
            id = 108L,
            messageId = 8L,
            accountId = 1L,
            fileName = "过渡动画录屏演示.mp4",
            mimeType = "video/mp4",
            sizeBytes = 11_240_000L,
            senderName = "前端与移动端月刊",
            receivedAtMillis = timeAt(daysAgo = 1, hour = 11, minute = 25),
            category = AttachmentCategory.VIDEO,
            downloadState = DownloadState.CLOUD,
        ),
    )

    private fun initialDetailExtras(): Map<Long, MessageDetailExtra> = mapOf(
        1L to MessageDetailExtra(
            messageId = 1L,
            toAddresses = listOf("studio.demo@163.com"),
            bodyParagraphs = listOf(
                "尊敬的用户：",
                "系统检测到您的演示账号 studio.demo@163.com 于 21:22 在新 Android 设备（PureMail）通过 IMAP 协议完成登录。",
                "如为本人操作，可忽略此通知；如非本人操作，请及时在安全设置中重置客户端授权码。",
            ),
            hasBlockedRemoteImages = true,
            aiSummary = "安全提醒：演示邮箱于 21:22 在新 Android 设备通过 IMAP 登录，非本人操作请修改授权码。",
        ),
        3L to MessageDetailExtra(
            messageId = 3L,
            toAddresses = listOf("alex.chen@qq.com"),
            bodyParagraphs = listOf(
                "Hello Developers,",
                "In Issue #412 of OpenSource Weekly, we dive into building fluid Jetpack Compose navigation transitions, drag-to-select batch interactions, and reliable IMAP IDLE synchronization on modern Android.",
                "Try tapping the AI Translate button above once your DeepSeek API key is configured in Settings!",
            ),
            hasBlockedRemoteImages = false,
            aiSummary = "开源周刊第 412 期：介绍现代 Android Compose 滑动转场、批量手势多选与 IMAP IDLE 同步实践。",
        ),
    )

    private fun timeAt(daysAgo: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
