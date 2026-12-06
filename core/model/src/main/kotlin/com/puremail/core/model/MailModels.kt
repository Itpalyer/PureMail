package com.puremail.core.model

/**
 * 邮箱账号下的多账户/别名（如默认账号、数字账号、字母账号），供 M2 账号详情页管理。
 */
data class MailAlias(
    val id: Long,
    val label: String,
    val emailAddress: String,
    val isDefault: Boolean = false,
)

/**
 * 邮箱账号配置与展示摘要模型。
 */
data class MailAccount(
    val id: Long,
    val emailAddress: String,
    val displayName: String,
    val accountName: String,
    val providerTag: String = "",
    val isActive: Boolean = true,
    val isPendingAuth: Boolean = false,
    val aliases: List<MailAlias> = emptyList(),
)

/**
 * 邮箱文件夹语义类型。
 */
enum class FolderType {
    INBOX,
    VIP,
    STARRED,
    UNREAD,
    HAS_ATTACHMENT,
    SENT,
    DRAFTS,
    TRASH,
    ARCHIVE,
    SPAM,
    CUSTOM,
}

/**
 * 文件夹领域模型。
 */
data class MailFolder(
    val id: Long,
    val accountId: Long?,
    val name: String,
    val serverPath: String,
    val type: FolderType,
    val unreadCount: Int = 0,
)

/**
 * 邮件投递角色（发给我 / 抄送我 / 密送我），支撑图 2 多维筛选。
 */
enum class DeliveryType {
    TO,
    CC,
    BCC,
}

/**
 * 邮件列表项领域模型。
 */
data class MailMessage(
    val id: Long,
    val accountId: Long,
    val folderId: Long,
    val senderName: String,
    val senderEmail: String,
    val subject: String,
    val preview: String,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val isStarred: Boolean = false,
    val hasAttachments: Boolean = false,
    val isVipSender: Boolean = false,
    val isCalendarInvite: Boolean = false,
    val deliveryType: DeliveryType = DeliveryType.TO,
    val threadCount: Int = 1,
    val bodyLoaded: Boolean = true,
)

/**
 * 独立附件中心分类 Tab（对应参考图 5）。
 */
enum class AttachmentCategory {
    ALL,
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    ARCHIVE,
}

/**
 * 附件本地缓存状态。
 */
enum class DownloadState {
    CLOUD,
    DOWNLOADING,
    LOCAL,
}

/**
 * 邮件附件领域模型。
 */
data class MailAttachment(
    val id: Long,
    val messageId: Long,
    val accountId: Long,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val senderName: String,
    val receivedAtMillis: Long,
    val category: AttachmentCategory,
    val downloadState: DownloadState = DownloadState.CLOUD,
    val localUri: String? = null,
)

/**
 * 收件箱多维筛选条件（覆盖参考图 2 与图 3）。
 */
data class MailFilter(
    val onlyUnread: Boolean = false,
    val onlyStarred: Boolean = false,
    val onlyHasAttachment: Boolean = false,
    val deliveryTypes: Set<DeliveryType> = emptySet(),
    val onlyVipSenders: Boolean = false,
    val onlyCalendarInvites: Boolean = false,
    val selectedAccountIds: Set<Long> = emptySet(),
) {
    /** 是否存在任意已激活的筛选条件 */
    fun hasActiveFilters(): Boolean =
        onlyUnread ||
            onlyStarred ||
            onlyHasAttachment ||
            deliveryTypes.isNotEmpty() ||
            onlyVipSenders ||
            onlyCalendarInvites ||
            selectedAccountIds.isNotEmpty()

    /** 清空全部筛选条件 */
    fun reset(): MailFilter = MailFilter()
}
