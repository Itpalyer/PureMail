package com.puremail.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.puremail.core.database.dao.AccountDao
import com.puremail.core.database.dao.AttachmentDao
import com.puremail.core.database.dao.ContactDao
import com.puremail.core.database.dao.FolderDao
import com.puremail.core.database.dao.MessageDao
import com.puremail.core.database.dao.OperationDao
import com.puremail.core.database.entity.AccountAliasEntity
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.database.entity.AttachmentEntity
import com.puremail.core.database.entity.ContactEntity
import com.puremail.core.database.entity.FolderEntity
import com.puremail.core.database.entity.MessageEntity
import com.puremail.core.database.entity.OperationEntity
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
    ],
    version = 2,
    exportSchema = false,
)
abstract class PureMailDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun folderDao(): FolderDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun contactDao(): ContactDao
    abstract fun operationDao(): OperationDao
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
        ).fallbackToDestructiveMigration(dropAllTables = true)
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
}
