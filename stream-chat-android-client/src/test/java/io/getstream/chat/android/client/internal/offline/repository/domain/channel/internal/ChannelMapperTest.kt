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

package io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal

import io.getstream.chat.android.client.MockChatClientBuilder
import io.getstream.chat.android.client.internal.offline.randomChannelEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.member.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.toModel
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Date

internal class ChannelMapperTest {

    @Test
    @Suppress("LongMethod")
    fun `Should map Channel to ChannelEntity correctly`() = runTest {
        val createdByUser = randomUser()
        val watchers = listOf(randomUser(), randomUser())
        val members = listOf(randomMember(), randomMember())
        val reads = listOf(randomChannelUserRead(), randomChannelUserRead())
        val lastMessage = Message(
            id = randomString(),
            text = randomString(),
            createdAt = randomDate(),
        )
        val membership = randomMember()
        val truncatedByUser = randomUser()

        val channel = randomChannel(
            createdBy = createdByUser,
            watchers = watchers,
            members = members,
            read = reads,
            messages = listOf(lastMessage),
            membership = membership,
            config = randomConfig(),
        ).copy(truncatedBy = truncatedByUser, autoTranslationEnabled = true, autoTranslationLanguages = setOf("fr", "de"))

        val expectedChannelEntity = ChannelEntity(
            type = channel.type,
            channelId = channel.id,
            name = channel.name,
            image = channel.image,
            cooldown = channel.cooldown,
            filterTags = channel.filterTags,
            frozen = channel.frozen,
            disabled = channel.disabled,
            blocked = channel.blocked,
            createdAt = channel.createdAt,
            updatedAt = channel.updatedAt,
            deletedAt = channel.deletedAt,
            extraData = channel.extraData,
            syncStatus = channel.syncStatus,
            hidden = channel.hidden,
            hideMessagesBefore = channel.hiddenMessagesBefore,
            truncatedAt = channel.truncatedAt,
            members = members.map { it.toEntity() }.associateBy { it.userId }.toMutableMap(),
            memberCount = channel.memberCount,
            reads = reads.map { it.toEntity() }.associateBy { it.userId }.toMutableMap(),
            lastMessageId = lastMessage.id,
            lastMessageAt = listOfNotNull(channel.lastMessageAt, lastMessage.createdAt).maxOrNull(),
            createdByUserId = createdByUser.id,
            watcherIds = watchers.map { it.id },
            watcherCount = channel.watcherCount,
            team = channel.team,
            ownCapabilities = channel.ownCapabilities,
            membership = membership.toEntity(),
            messageCount = channel.messageCount,
            truncatedByUserId = truncatedByUser.id,
            autoTranslationEnabled = true,
            autoTranslationLanguages = listOf("fr", "de"),
            activeMemberCount = channel.activeMemberCount,
            config = ChannelConfig(channel.type, channel.config).toEntity(),
        )

        val result = channel.toEntity()

        assertEquals(expectedChannelEntity, result)
    }

    @Test
    fun `toEntity should not store a config the channel does not have`() = runTest {
        assertNull(randomChannel(config = Config()).toEntity().config)
    }

    @Test
    fun `toEntity should advance lastMessageAt to the newest message when the stored value is stale`() = runTest {
        val newest = randomMessage(
            createdAt = Date(2000),
            createdLocallyAt = null,
            parentId = null,
            deletedAt = null,
            deletedForMe = false,
        )
        val channel = randomChannel(messages = listOf(newest), lastMessageAt = Date(1000))

        val entity = channel.toEntity()

        assertEquals(Date(2000), entity.lastMessageAt)
        assertEquals(newest.id, entity.lastMessageId)
    }

    @Test
    fun `toEntity should keep lastMessageAt when it is newer than the last message`() = runTest {
        val older = randomMessage(
            createdAt = Date(1000),
            createdLocallyAt = null,
            parentId = null,
            deletedAt = null,
            deletedForMe = false,
        )
        val channel = randomChannel(messages = listOf(older), lastMessageAt = Date(3000))

        val entity = channel.toEntity()

        assertEquals(Date(3000), entity.lastMessageAt)
    }

    @Test
    fun `toEntity should keep lastMessageAt when there is no last message`() = runTest {
        val channel = randomChannel(messages = emptyList(), lastMessageAt = Date(1000))

        val entity = channel.toEntity()

        assertEquals(Date(1000), entity.lastMessageAt)
    }

    @Test
    fun `toModel should drop a last message created before the channel truncation`() = runTest {
        MockChatClientBuilder().build()
        val lastMessage = randomMessage(createdAt = Date(1_000))
        val entity = randomChannelEntity(lastMessageId = lastMessage.id, truncatedAt = Date(2_000))

        val channel = entity.toModel(getUser = { randomUser(id = it) }, getMessage = { lastMessage }, getDraftMessage = { null })

        assertEquals(emptyList<Message>(), channel.messages)
    }

    @Test
    fun `toModel should keep a last message created at or after the channel truncation`() = runTest {
        MockChatClientBuilder().build()
        val lastMessage = randomMessage(createdAt = Date(2_000))
        val entity = randomChannelEntity(lastMessageId = lastMessage.id, truncatedAt = Date(2_000))

        val channel = entity.toModel(getUser = { randomUser(id = it) }, getMessage = { lastMessage }, getDraftMessage = { null })

        assertEquals(listOf(lastMessage.id), channel.messages.map { it.id })
    }

    @Test
    @Suppress("LongMethod")
    fun `Should map ChannelEntity to Channel correctly`() = runTest {
        // Instantiate ChatClient so that getCurrentUser() doesn't fail
        MockChatClientBuilder().build()

        val createdByUser = randomUser()
        val watchers = listOf(randomUser(), randomUser())
        val members = listOf(randomMember(), randomMember())
        val reads = listOf(randomChannelUserRead(), randomChannelUserRead())
        val lastMessage = randomMessage()
        val membership = randomMember()
        val draftMessage = randomDraftMessage()
        val truncatedByUser = randomUser()
        val channelConfig = randomConfig()

        val channelEntity = randomChannelEntity(
            // A random truncation date would randomly drop the last message, which this test is not about
            truncatedAt = null,
            createdByUserId = createdByUser.id,
            watcherIds = watchers.map { it.id },
            members = members.map { it.toEntity() }.associateBy { it.userId }.toMutableMap(),
            reads = reads.map { it.toEntity() }.associateBy { it.userId }.toMutableMap(),
            lastMessageId = lastMessage.id,
            membership = membership.toEntity(),
            truncatedByUserId = truncatedByUser.id,
            config = ChannelConfig(randomString(), channelConfig).toEntity(),
        )

        val expectedChannel = Channel(
            cooldown = channelEntity.cooldown,
            type = channelEntity.type,
            id = channelEntity.channelId,
            name = channelEntity.name,
            image = channelEntity.image,
            filterTags = channelEntity.filterTags,
            frozen = channelEntity.frozen,
            disabled = channelEntity.disabled,
            blocked = channelEntity.blocked,
            createdAt = channelEntity.createdAt,
            updatedAt = channelEntity.updatedAt,
            deletedAt = channelEntity.deletedAt,
            extraData = channelEntity.extraData.toMutableMap(),
            syncStatus = channelEntity.syncStatus,
            hidden = channelEntity.hidden,
            hiddenMessagesBefore = channelEntity.hideMessagesBefore,
            truncatedAt = channelEntity.truncatedAt,
            members = members,
            memberCount = channelEntity.memberCount,
            messages = listOf(lastMessage),
            read = reads,
            createdBy = createdByUser,
            watchers = watchers,
            watcherCount = channelEntity.watcherCount,
            team = channelEntity.team,
            lastMessageAt = channelEntity.lastMessageAt,
            ownCapabilities = channelEntity.ownCapabilities,
            membership = membership,
            draftMessage = draftMessage,
            messageCount = channelEntity.messageCount,
            truncatedBy = truncatedByUser,
            autoTranslationEnabled = channelEntity.autoTranslationEnabled,
            autoTranslationLanguages = channelEntity.autoTranslationLanguages.toSet(),
            activeMemberCount = channelEntity.activeMemberCount,
            config = channelConfig,
        )

        val result = channelEntity.toModel(
            getUser = { userId ->
                when (userId) {
                    createdByUser.id -> createdByUser
                    in watchers.map { it.id } -> watchers.first { it.id == userId }
                    in members.map { it.user.id } -> members.first { it.user.id == userId }.user
                    in reads.map { it.user.id } -> reads.first { it.user.id == userId }.user
                    lastMessage.user.id -> lastMessage.user
                    membership.user.id -> membership.user
                    truncatedByUser.id -> truncatedByUser
                    else -> throw IllegalArgumentException("Unknown user id: $userId")
                }
            },
            getMessage = { messageId ->
                if (messageId == lastMessage.id) lastMessage else null
            },
            getDraftMessage = { cid ->
                if (cid == channelEntity.channelId) draftMessage else null
            },
        )
        assertEquals(expectedChannel, result)
    }
}
