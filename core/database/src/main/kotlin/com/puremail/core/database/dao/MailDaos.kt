package com.puremail.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.puremail.core.database.entity.AccountAliasEntity
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.database.entity.AttachmentEntity
import com.puremail.core.database.entity.CalendarEventEntity
import com.puremail.core.database.entity.ContactEntity
import com.puremail.core.database.entity.FolderEntity
import com.puremail.core.database.entity.MessageEntity
import com.puremail.core.database.entity.OperationEntity
import com.puremail.core.database.entity.SyncProfileEntity
import kotlinx.coroutines.flow.Flow

/**
 * 列表专用轻量投影（参照 Thunderbird RetrieveMessageListOperations）：
 * 不查询 bodyText 与 bodyHtml 大字段，根除收件箱列表加载时的 CursorWindow 2MB 溢出与内存膨胀。
 */
data class MessageSummaryRow(
    val id: Long,
    val accountId: Long,
    val folderId: Long,
    val serverUid: Long,
    val senderName: String,
    val senderEmail: String,
    val subject: String,
    val preview: String,
    val timestampMillis: Long,
    val isRead: Boolean,
    val isStarred: Boolean,
    val hasAttachments: Boolean,
    val isVipSender: Boolean,
    val isCalendarInvite: Boolean,
    val deliveryType: String,
    val threadCount: Int,
    val bodyLoaded: Boolean = true,
)

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE LOWER(emailAddress) = LOWER(:email) LIMIT 1")
    suspend fun getByEmail(email: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteById(accountId: Long)

    @Query("SELECT * FROM account_aliases ORDER BY isDefault DESC, id ASC")
    fun observeAllAliases(): Flow<List<AccountAliasEntity>>

    @Query("SELECT * FROM account_aliases WHERE accountId = :accountId ORDER BY isDefault DESC, id ASC")
    fun observeAliasesByAccount(accountId: Long): Flow<List<AccountAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlias(alias: AccountAliasEntity): Long

    @Query("UPDATE account_aliases SET isDefault = 0 WHERE accountId = :accountId")
    suspend fun clearDefaultAlias(accountId: Long)

    @Query("UPDATE account_aliases SET isDefault = 1 WHERE id = :aliasId")
    suspend fun markDefaultAlias(aliasId: Long)

    @Transaction
    suspend fun setDefaultAlias(accountId: Long, aliasId: Long) {
        clearDefaultAlias(accountId)
        markDefaultAlias(aliasId)
    }

    @Query("DELETE FROM account_aliases WHERE id = :aliasId")
    suspend fun deleteAliasById(aliasId: Long)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY id ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FolderEntity?

    @Query("SELECT * FROM folders WHERE accountId = :accountId ORDER BY id ASC")
    suspend fun getByAccount(accountId: Long): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE accountId = :accountId AND type = :type LIMIT 1")
    suspend fun getByAccountAndType(accountId: Long, type: String): FolderEntity?

    @Query("SELECT COUNT(*) FROM folders")
    suspend fun count(): Int

    @Query("SELECT * FROM folders WHERE accountId = :accountId AND serverPath = :serverPath LIMIT 1")
    suspend fun getByAccountAndPath(accountId: Long, serverPath: String): FolderEntity?

    @Query("UPDATE folders SET uidValidity = :uidValidity, lastSyncedUid = :lastUid WHERE id = :folderId")
    suspend fun updateSyncCursor(folderId: Long, uidValidity: Long, lastUid: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(folders: List<FolderEntity>)

    @Query("DELETE FROM folders WHERE accountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)
}

@Dao
interface MessageDao {
    @Query(
        """
        SELECT id, accountId, folderId, serverUid, senderName, senderEmail, subject, preview,
               timestampMillis, isRead, isStarred, hasAttachments, isVipSender, isCalendarInvite,
               deliveryType, threadCount, bodyLoaded
        FROM messages
        ORDER BY timestampMillis DESC
        """,
    )
    fun observeSummaries(): Flow<List<MessageSummaryRow>>

    @Query("SELECT * FROM messages ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE accountId = :accountId AND folderId = :folderId AND serverUid = :serverUid LIMIT 1")
    suspend fun getByAccountFolderAndUid(accountId: Long, folderId: Long, serverUid: Long): MessageEntity?

    @Query(
        """
        SELECT * FROM messages
        WHERE accountId = :accountId AND folderId = :folderId
          AND LOWER(senderEmail) = LOWER(:senderEmail)
          AND subject = :subject
          AND timestampMillis = :timestampMillis
        LIMIT 1
        """,
    )
    suspend fun findDuplicateBySignature(
        accountId: Long,
        folderId: Long,
        senderEmail: String,
        subject: String,
        timestampMillis: Long,
    ): MessageEntity?

    @Query(
        """
        DELETE FROM messages
        WHERE serverUid > 0 AND id NOT IN (
            SELECT MIN(id) FROM messages WHERE serverUid > 0 GROUP BY accountId, folderId, serverUid
        )
        """,
    )
    suspend fun deduplicateByUid()

    @Query(
        """
        DELETE FROM messages
        WHERE id NOT IN (
            SELECT MIN(id) FROM messages GROUP BY accountId, folderId, LOWER(senderEmail), subject, timestampMillis
        )
        """,
    )
    suspend fun deduplicateBySignature()

    @Query("SELECT serverUid FROM messages WHERE accountId = :accountId AND folderId = :folderId AND serverUid > 0")
    suspend fun getUidsByAccountAndFolder(accountId: Long, folderId: Long): List<Long>

    @Query("SELECT MIN(timestampMillis) FROM messages WHERE accountId = :accountId AND folderId = :folderId AND serverUid > 0")
    suspend fun getOldestTimestamp(accountId: Long, folderId: Long): Long?

    @Query("SELECT * FROM messages WHERE accountId = :accountId AND serverUid = :serverUid LIMIT 1")
    suspend fun getByAccountAndUid(accountId: Long, serverUid: Long): MessageEntity?

    @Query("UPDATE messages SET isRead = :isRead, isStarred = :isStarred WHERE id = :id")
    suspend fun updateRemoteFlags(id: Long, isRead: Boolean, isStarred: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<MessageEntity>)

    @Query("UPDATE messages SET isRead = :isRead WHERE id IN (:ids)")
    suspend fun updateRead(ids: Collection<Long>, isRead: Boolean)

    @Query("UPDATE messages SET isStarred = :starred WHERE id IN (:ids)")
    suspend fun updateStarred(ids: Collection<Long>, starred: Boolean)

    @Query("UPDATE messages SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: Collection<Long>, folderId: Long)

    @Query("UPDATE messages SET isVipSender = :isVip WHERE LOWER(senderEmail) = LOWER(:email)")
    suspend fun updateVipBySenderEmail(email: String, isVip: Boolean)

    @Query("DELETE FROM messages WHERE accountId = :accountId AND folderId = :folderId")
    suspend fun deleteByAccountAndFolder(accountId: Long, folderId: Long)

    @Query("DELETE FROM messages WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: Collection<Long>)

    @Query("DELETE FROM messages WHERE accountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)

    @Query(
        """
        SELECT * FROM messages
        WHERE bodyLoaded = 0 AND serverUid > 0 AND (:accountId IS NULL OR accountId = :accountId)
        ORDER BY timestampMillis DESC
        LIMIT :limit
        """,
    )
    suspend fun getUnloadedBodyMessages(accountId: Long?, limit: Int): List<MessageEntity>

    @Query(
        """
        UPDATE messages
        SET preview = :preview,
            bodyText = :bodyText,
            bodyHtml = :bodyHtml,
            hasBlockedRemoteImages = :hasBlockedRemoteImages,
            hasAttachments = :hasAttachments,
            bodyLoaded = 1
        WHERE id = :id
        """,
    )
    suspend fun updateLoadedBody(
        id: Long,
        preview: String,
        bodyText: String,
        bodyHtml: String?,
        hasBlockedRemoteImages: Boolean,
        hasAttachments: Boolean,
    )
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments ORDER BY receivedAtMillis DESC")
    fun observeAll(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AttachmentEntity?

    @Query("SELECT * FROM attachments WHERE messageId = :messageId ORDER BY id ASC")
    suspend fun getByMessageId(messageId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE messageId = :messageId AND LOWER(contentId) = LOWER(:contentId) LIMIT 1")
    suspend fun findByMessageAndContentId(messageId: Long, contentId: String): AttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attachments: List<AttachmentEntity>)

    @Query("UPDATE attachments SET downloadState = :state, localUri = :localUri WHERE id = :id")
    suspend fun updateDownloadState(id: Long, state: String, localUri: String?)

    @Query("DELETE FROM attachments WHERE accountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)

    @Query("DELETE FROM attachments WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: Collection<Long>)
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY isVip DESC, messageCount DESC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ContactEntity?

    @Query("SELECT * FROM contacts WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getByEmail(email: String): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(contact: ContactEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(contacts: List<ContactEntity>)

    @Query("UPDATE contacts SET isVip = :isVip WHERE id = :id")
    suspend fun updateVip(id: Long, isVip: Boolean)

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        """
        DELETE FROM contacts
        WHERE isVip = 0 AND note = '' AND messageCount <= 1
        """,
    )
    suspend fun purgeAutoCollectedNoise()
}

@Dao
interface OperationDao {
    @Query("SELECT * FROM operations ORDER BY createdAtMillis ASC")
    fun observePending(): Flow<List<OperationEntity>>

    @Query("SELECT * FROM operations WHERE accountId = :accountId ORDER BY createdAtMillis ASC")
    suspend fun getPendingByAccount(accountId: Long): List<OperationEntity>

    @Query("SELECT COUNT(*) FROM operations WHERE messageId = :messageId")
    suspend fun countPendingForMessage(messageId: Long): Int

    @Query("UPDATE operations SET retryCount = retryCount + 1, lastError = :error WHERE id = :id")
    suspend fun recordFailure(id: Long, error: String)

    @Query("DELETE FROM operations WHERE retryCount >= :maxRetries")
    suspend fun purgeExceededRetries(maxRetries: Int)

    @Query("SELECT COUNT(*) FROM operations")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(operation: OperationEntity): Long

    @Query("DELETE FROM operations WHERE id = :id")
    suspend fun remove(id: Long)
}

@Dao
interface CalendarEventDao {
    @Query("SELECT * FROM calendar_events ORDER BY startMillis ASC")
    fun observeAll(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events ORDER BY startMillis ASC")
    suspend fun getAll(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE systemEventId = :systemEventId LIMIT 1")
    suspend fun findBySystemEventId(systemEventId: Long): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE remoteUid = :remoteUid AND sourceType = :sourceType LIMIT 1")
    suspend fun findByRemoteUid(remoteUid: String, sourceType: String): CalendarEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: CalendarEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<CalendarEventEntity>)

    @Query("UPDATE calendar_events SET isCompleted = :completed, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateCompleted(id: Long, completed: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE calendar_events SET systemEventId = :systemEventId, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateSystemEventId(id: Long, systemEventId: Long?, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM calendar_events WHERE sourceType = :sourceType")
    suspend fun deleteBySource(sourceType: String)
}

@Dao
interface SyncProfileDao {
    @Query("SELECT * FROM sync_profiles ORDER BY id ASC")
    fun observeAll(): Flow<List<SyncProfileEntity>>

    @Query("SELECT * FROM sync_profiles ORDER BY id ASC")
    suspend fun getAll(): List<SyncProfileEntity>

    @Query("SELECT * FROM sync_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SyncProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: SyncProfileEntity): Long

    @Query("UPDATE sync_profiles SET lastSyncedMillis = :lastSyncedMillis, lastError = :lastError WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, lastSyncedMillis: Long, lastError: String?)

    @Query("DELETE FROM sync_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}
