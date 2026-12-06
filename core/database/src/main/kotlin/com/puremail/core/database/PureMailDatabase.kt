package com.puremail.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        AccountEntity::class,
        AccountAliasEntity::class,
        FolderEntity::class,
        MessageEntity::class,
        AttachmentEntity::class,
        ContactEntity::class,
        OperationEntity::class,
        CalendarEventEntity::class,
        SyncProfileEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class PureMailDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun folderDao(): FolderDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun contactDao(): ContactDao
    abstract fun operationDao(): OperationDao
    abstract fun calendarEventDao(): CalendarEventDao
    abstract fun syncProfileDao(): SyncProfileDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN bodyLoaded INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calendar_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `startMillis` INTEGER NOT NULL,
                        `endMillis` INTEGER NOT NULL,
                        `isAllDay` INTEGER NOT NULL,
                        `isTask` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `reminderMinutes` INTEGER NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `remoteUid` TEXT,
                        `systemEventId` INTEGER,
                        `calendarAccountName` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calendar_events_startMillis` ON `calendar_events` (`startMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calendar_events_systemEventId` ON `calendar_events` (`systemEventId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calendar_events_remoteUid` ON `calendar_events` (`remoteUid`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `serverUrl` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `encryptedPassword` TEXT,
                        `syncContacts` INTEGER NOT NULL,
                        `syncCalendar` INTEGER NOT NULL,
                        `lastSyncedMillis` INTEGER NOT NULL,
                        `lastError` TEXT
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PureMailDatabase {
        return Room.databaseBuilder(
            context,
            PureMailDatabase::class.java,
            "puremail.db",
        ).addMigrations(PureMailDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideAccountDao(db: PureMailDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideFolderDao(db: PureMailDatabase): FolderDao = db.folderDao()

    @Provides
    fun provideMessageDao(db: PureMailDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideAttachmentDao(db: PureMailDatabase): AttachmentDao = db.attachmentDao()

    @Provides
    fun provideContactDao(db: PureMailDatabase): ContactDao = db.contactDao()

    @Provides
    fun provideOperationDao(db: PureMailDatabase): OperationDao = db.operationDao()

    @Provides
    fun provideCalendarEventDao(db: PureMailDatabase): CalendarEventDao = db.calendarEventDao()

    @Provides
    fun provideSyncProfileDao(db: PureMailDatabase): SyncProfileDao = db.syncProfileDao()
}
