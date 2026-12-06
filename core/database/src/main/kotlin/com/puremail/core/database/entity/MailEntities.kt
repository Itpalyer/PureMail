package com.puremail.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 1. 邮箱账号主表（含 IMAP/POP3/SMTP 服务器配置与认证信息）。
 */
@Entity(
    tableName = "accounts",
    indices = [Index(value = ["emailAddress"], unique = true)],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val emailAddress: String,
    val displayName: String,
    val accountName: String,
    val providerTag: String,
    val incomingProtocol: String = "IMAP",
    val incomingHost: String = "",
    val incomingPort: Int = 993,
    val incomingSecurity: String = "TLS",
    val incomingAuthType: String = "PASSWORD_CLEARTEXT",
    val incomingUsername: String = emailAddress,
    val incomingPassword: String? = null,
    val outgoingHost: String = "",
    val outgoingPort: Int = 465,
    val outgoingSecurity: String = "TLS",
    val outgoingAuthType: String = "PASSWORD_CLEARTEXT",
    val outgoingUsername: String = emailAddress,
    val outgoingPassword: String? = null,
    val isActive: Boolean = true,
    val isPendingAuth: Boolean = false,
)

/**
 * 2. 邮箱多账户/子别名表（默认账号、数字账号、字母账号等，由用户自主管理）。
 */
@Entity(
    tableName = "account_aliases",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["accountId"])],
)
data class AccountAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val label: String,
    val emailAddress: String,
    val isDefault: Boolean = false,
)

/**
 * 3. 邮箱文件夹表（标准文件夹 + 各账号自建文件夹）。
 */
@Entity(
    tableName = "folders",
    indices = [Index(value = ["accountId"])],
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long?,
    val name: String,
    val serverPath: String,
    val type: String,
    val unreadCount: Int = 0,
    val uidValidity: Long = 0L,
    val lastSyncedUid: Long = 0L,
)

/**
 * 4. 邮件表（SSOT 核心数据，支撑列表展示、多维筛选、会话聚合与详情阅读）。
 */
@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["folderId"]),
        Index(value = ["timestampMillis"]),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val folderId: Long,
    val serverUid: Long = 0L,
    val senderName: String,
    val senderEmail: String,
    val toAddresses: String = "",
    val ccAddresses: String = "",
    val subject: String,
    val preview: String,
    val bodyText: String = "",
    val bodyHtml: String? = null,
    val aiSummary: String? = null,
    val hasBlockedRemoteImages: Boolean = false,
    val bodyLoaded: Boolean = true,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val isStarred: Boolean = false,
    val hasAttachments: Boolean = false,
    val isVipSender: Boolean = false,
    val isCalendarInvite: Boolean = false,
    val deliveryType: String = "TO",
    val threadCount: Int = 1,
)

/**
 * 5. 邮件附件索引表（支撑独立附件中心跨账号分类与按需下载）。
 */
@Entity(
    tableName = "attachments",
    indices = [
        Index(value = ["messageId"]),
        Index(value = ["accountId"]),
        Index(value = ["category"]),
    ],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val messageId: Long,
    val accountId: Long,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val senderName: String,
    val receivedAtMillis: Long,
    val category: String,
    val downloadState: String = "CLOUD",
    val localUri: String? = null,
    val partId: String? = null,
    val contentId: String? = null,
)

/**
 * 6. 联系人与 VIP 状态表。
 */
@Entity(
    tableName = "contacts",
    indices = [Index(value = ["email"], unique = true)],
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val email: String,
    val isVip: Boolean = false,
    val messageCount: Int = 1,
    val note: String = "",
)

/**
 * 7. FairEmail 式离线操作队列（所有写操作先乐观改本地 Room，再入队异步回写邮件服务器）。
 */
@Entity(
    tableName = "operations",
    indices = [Index(value = ["accountId", "createdAtMillis"])],
)
data class OperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val folderId: Long?,
    val messageId: Long?,
    val action: String, // MARK_READ / MARK_UNREAD / STAR / UNSTAR / ARCHIVE / DELETE / EXPUNGE / RESTORE / SEND
    val payloadJson: String = "",
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

/**
 * 8. 日历日程与任务表（支持本地创建、手机系统日历双向同步、Exchange EWS 与 CalDAV 同步）。
 */
@Entity(
    tableName = "calendar_events",
    indices = [
        Index(value = ["startMillis"]),
        Index(value = ["systemEventId"]),
        Index(value = ["remoteUid"]),
    ],
)
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val description: String = "",
    val location: String = "",
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean = false,
    val isTask: Boolean = false,
    val isCompleted: Boolean = false,
    val reminderMinutes: Int = 15,
    val colorHex: String = "#1677FF",
    val sourceType: String = "LOCAL", // LOCAL / PHONE / EXCHANGE / CALDAV
    val remoteUid: String? = null,
    val systemEventId: Long? = null,
    val calendarAccountName: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * 9. Exchange EWS / CalDAV / CardDAV 外部日历与联系人同步配置表。
 */
@Entity(tableName = "sync_profiles")
data class SyncProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String, // EXCHANGE_EWS / CALDAV / CARDDAV
    val serverUrl: String,
    val username: String,
    val encryptedPassword: String? = null,
    val syncContacts: Boolean = true,
    val syncCalendar: Boolean = true,
    val lastSyncedMillis: Long = 0L,
    val lastError: String? = null,
)
