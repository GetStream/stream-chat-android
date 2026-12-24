/*
 * Copyright (c) 2014-2026 Stream.io Inc. All rights reserved.
 *
 * Licensed under the Stream License;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://github.com/GetStream/stream-chat-android/blob/main/LICENSE
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.getstream.chat.android.client.internal.offline.repository.database.internal

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import io.getstream.chat.android.client.BuildConfig
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.AnswerConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ChannelConfigConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.DateConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ExtraDataConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.FilterObjectConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ListConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.LocationConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.MapConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.MemberConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.MemberInfoConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.MessageMarkConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ModerationConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ModerationDetailsConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.OptionConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.PrivacySettingsConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.PushPreferenceConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.QuerySortConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ReactionGroupConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.ReminderInfoConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.SetConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.SyncStatusConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.UserGroupConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.UserMuteConverter
import io.getstream.chat.android.client.internal.offline.repository.database.converter.internal.VoteConverter
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal.ChannelDao
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal.ChannelEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.ChannelConfigDao
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.ChannelConfigInnerEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.CommandInnerEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.location.internal.LiveLocationDao
import io.getstream.chat.android.client.internal.offline.repository.domain.location.internal.LiveLocationEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentDao
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.ReplyAttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.DraftMessageEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.MessageDao
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.MessageInnerEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.PollDao
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.PollEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.ReplyMessageDao
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.ReplyMessageInnerEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.queryChannels.internal.QueryChannelLinkEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.queryChannels.internal.QueryChannelsDao
import io.getstream.chat.android.client.internal.offline.repository.domain.queryChannels.internal.QueryChannelsEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.ReactionDao
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.ReactionEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.scheduled.internal.ScheduledMessageDao
import io.getstream.chat.android.client.internal.offline.repository.domain.scheduled.internal.ScheduledMessageEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.syncState.internal.SyncStateDao
import io.getstream.chat.android.client.internal.offline.repository.domain.syncState.internal.SyncStateEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.threads.internal.ThreadDao
import io.getstream.chat.android.client.internal.offline.repository.domain.threads.internal.ThreadEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.threads.internal.ThreadOrderDao
import io.getstream.chat.android.client.internal.offline.repository.domain.threads.internal.ThreadOrderEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserStateDao
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserStateEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.USER_ENTITY_TABLE_NAME
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserDao
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserEntity

@Database(
    entities = [
        QueryChannelsEntity::class,
        MessageInnerEntity::class,
        ReplyMessageInnerEntity::class,
        AttachmentEntity::class,
        ReplyAttachmentEntity::class,
        UserEntity::class,
        ReactionEntity::class,
        ChannelEntity::class,
        ChannelConfigInnerEntity::class,
        CommandInnerEntity::class,
        SyncStateEntity::class,
        PollEntity::class,
        ThreadEntity::class,
        ThreadOrderEntity::class,
        DraftMessageEntity::class,
        ScheduledMessageEntity::class,
        QueryChannelLinkEntity::class,
        LiveLocationEntity::class,
        CurrentUserStateEntity::class,
    ],
    version = 223,
    exportSchema = false,
)
@TypeConverters(
    AnswerConverter::class,
    FilterObjectConverter::class,
    ListConverter::class,
    MapConverter::class,
    QuerySortConverter::class,
    ExtraDataConverter::class,
    SetConverter::class,
    SyncStatusConverter::class,
    DateConverter::class,
    MemberConverter::class,
    MemberInfoConverter::class,
    ModerationDetailsConverter::class,
    ModerationConverter::class,
    ReactionGroupConverter::class,
    PrivacySettingsConverter::class,
    OptionConverter::class,
    VoteConverter::class,
    ReminderInfoConverter::class,
    LocationConverter::class,
    PushPreferenceConverter::class,
    UserMuteConverter::class,
    UserGroupConverter::class,
    MessageMarkConverter::class,
    ChannelConfigConverter::class,
)
internal abstract class ChatDatabase : RoomDatabase() {
    abstract fun queryChannelsDao(): QueryChannelsDao
    abstract fun userDao(): UserDao
    abstract fun currentUserStateDao(): CurrentUserStateDao
    abstract fun reactionDao(): ReactionDao
    abstract fun messageDao(): MessageDao
    abstract fun replyMessageDao(): ReplyMessageDao
    abstract fun channelStateDao(): ChannelDao
    abstract fun channelConfigDao(): ChannelConfigDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun pollDao(): PollDao
    abstract fun threadDao(): ThreadDao
    abstract fun threadOrderDao(): ThreadOrderDao
    abstract fun scheduledMessageDao(): ScheduledMessageDao
    abstract fun liveLocationDao(): LiveLocationDao

    /** Set in debug builds of the SDK. The writes of a store over this database run inside it. */
    var writeCheck: WriteOutsideStoreCheck? = null
        private set

    companion object {
        private val INSTANCES = mutableMapOf<String, ChatDatabase>()
        private val IN_MEMORY_INSTANCES = mutableMapOf<String, ChatDatabase>()

        fun getDatabase(context: Context, userId: String): ChatDatabase = synchronized(this) {
            INSTANCES.getOrPut(userId) {
                val writeCheck = if (BuildConfig.DEBUG) WriteOutsideStoreCheck() else null
                Room.databaseBuilder(
                    context.applicationContext,
                    ChatDatabase::class.java,
                    "stream_chat_database_$userId",
                ).fallbackToDestructiveMigration()
                    .let { build(it, writeCheck) }
            }
        }

        /**
         * The database of [userId] that is kept in memory only. It stays open like the one on disk, so its user
         * empties it when done.
         */
        fun getInMemoryDatabase(context: Context, userId: String): ChatDatabase = synchronized(this) {
            IN_MEMORY_INSTANCES.getOrPut(userId) {
                val writeCheck = if (BuildConfig.DEBUG) WriteOutsideStoreCheck() else null
                build(Room.inMemoryDatabaseBuilder(context.applicationContext, ChatDatabase::class.java), writeCheck)
            }
        }

        /** Builds the database with [writeCheck] over its statements, or with no check when it is null. */
        fun build(builder: Builder<ChatDatabase>, writeCheck: WriteOutsideStoreCheck?): ChatDatabase =
            builder
                .addCallback(
                    object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            db.execSQL("PRAGMA synchronous = 1")
                            // Nobody is known to be online before the first payload of this process.
                            db.execSQL("UPDATE $USER_ENTITY_TABLE_NAME SET online = 0 WHERE online != 0")
                        }
                    },
                )
                .apply { writeCheck?.let { openHelperFactory(it.wrap(FrameworkSQLiteOpenHelperFactory())) } }
                .build()
                .also { it.writeCheck = writeCheck }
    }
}
