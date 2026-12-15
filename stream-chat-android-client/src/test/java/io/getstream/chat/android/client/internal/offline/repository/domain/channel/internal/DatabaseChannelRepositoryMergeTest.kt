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
import io.getstream.chat.android.client.internal.offline.repository.database.internal.SQLITE_MAX_VARIABLE_NUMBER
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date
import io.getstream.chat.android.models.Config as ChatConfig

internal class DatabaseChannelRepositoryMergeTest {

    init {
        // Reading a stored channel syncs its unread count against the current user.
        MockChatClientBuilder().build()
    }

    private val channelDao = FakeChannelDao()
    private val storedMessages = mutableMapOf<String, Message>()
    private val messageReads = mutableListOf<List<String>>()
    private val singleMessageReads = mutableListOf<String>()
    private val sut = DatabaseChannelRepository(
        testChatStore(),
        channelDao,
        { randomUser(id = it) },
        { id ->
            singleMessageReads += id
            storedMessages[id]
        },
        { null },
        "current-user",
        getMessages = { ids ->
            messageReads += ids
            ids.mapNotNull(storedMessages::get)
        },
    )

    @Test
    fun `a channel that is not stored is written without the messages its truncation removed`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("old", createdAt = 1_000)), truncatedAt = Date(2_000)))

        assertNull(stored().lastMessageId)
        assertEquals(emptyList<List<String>>(), messageReads)
    }

    @Test
    fun `a truncation drops the stored last message created before it`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("old", createdAt = 1_000))))

        sut.insertChannel(channel(truncatedAt = Date(2_000)))

        assertNull(stored().lastMessageId)
        assertEquals(Date(2_000), stored().truncatedAt)
    }

    @Test
    fun `a channel without a truncation keeps the stored one and its filter`() = runTest {
        sut.insertChannel(channel(truncatedAt = Date(2_000)))

        sut.insertChannel(channel(messages = listOf(message("old", createdAt = 1_000))))

        assertEquals(Date(2_000), stored().truncatedAt)
        assertNull(stored().lastMessageId)
    }

    @Test
    fun `an earlier truncation does not replace the stored one or its user`() = runTest {
        sut.insertChannel(channel(truncatedAt = Date(2_000)).copy(truncatedBy = randomUser(id = "later")))

        sut.insertChannel(channel(truncatedAt = Date(1_000)).copy(truncatedBy = randomUser(id = "earlier")))

        assertEquals(Date(2_000), stored().truncatedAt)
        assertEquals("later", stored().truncatedByUserId)
    }

    @Test
    fun `the stored truncation user is kept when the same truncation carries none`() = runTest {
        sut.insertChannel(channel(truncatedAt = Date(2_000)).copy(truncatedBy = randomUser(id = "truncator")))

        sut.insertChannel(channel(truncatedAt = Date(2_000)))

        assertEquals("truncator", stored().truncatedByUserId)
    }

    @Test
    fun `a later truncation takes its user, also when it has none`() = runTest {
        sut.insertChannel(channel(truncatedAt = Date(2_000)).copy(truncatedBy = randomUser(id = "first")))

        sut.insertChannel(channel(truncatedAt = Date(3_000)).copy(truncatedBy = randomUser(id = "second")))
        assertEquals("second", stored().truncatedByUserId)

        sut.insertChannel(channel(truncatedAt = Date(4_000)))
        assertNull(stored().truncatedByUserId)
    }

    @Test
    fun `the earlier of the stored and the new date messages are hidden before is kept`() = runTest {
        sut.insertChannel(channel(hiddenMessagesBefore = Date(2_000)))

        sut.insertChannel(channel(hiddenMessagesBefore = Date(3_000)))
        assertEquals(Date(2_000), stored().hideMessagesBefore)

        sut.insertChannel(channel(hiddenMessagesBefore = Date(1_000)))
        assertEquals(Date(1_000), stored().hideMessagesBefore)
    }

    @Test
    fun `a channel with no date messages are hidden before clears the stored one`() = runTest {
        sut.insertChannel(channel(hiddenMessagesBefore = Date(2_000)))

        sut.insertChannel(channel())

        assertNull(stored().hideMessagesBefore)
    }

    @Test
    fun `a message from before the stored date messages are hidden before is not the last message`() = runTest {
        sut.insertChannel(channel(hiddenMessagesBefore = Date(2_000)))

        sut.insertChannel(
            channel(messages = listOf(message("hidden", createdAt = 1_000)), hiddenMessagesBefore = Date(3_000)),
        )

        assertNull(stored().lastMessageId)
    }

    @Test
    fun `a channel without an active member count keeps the stored one`() = runTest {
        sut.insertChannel(channel().copy(activeMemberCount = 7))

        sut.insertChannel(channel().copy(activeMemberCount = null))
        assertEquals(7, stored().activeMemberCount)

        sut.insertChannel(channel().copy(activeMemberCount = 9))
        assertEquals(9, stored().activeMemberCount)
    }

    @Test
    fun `a channel without a config of its own keeps the stored one`() = runTest {
        val own = randomConfig(typingEventsEnabled = false, name = "own")
        sut.insertChannel(channel().copy(config = own))

        sut.insertChannel(channel().copy(config = ChatConfig()))
        assertEquals(own, sut.selectChannel(CID)?.config)

        val replaced = randomConfig(typingEventsEnabled = true, name = "replaced")
        sut.insertChannel(channel().copy(config = replaced))
        assertEquals(replaced, sut.selectChannel(CID)?.config)
    }

    @Test
    fun `the stored reads of users the channel has no read for are kept`() = runTest {
        val first = randomChannelUserRead(user = randomUser(id = "first"), unreadMessages = 1)
        val second = randomChannelUserRead(user = randomUser(id = "second"), unreadMessages = 2)
        sut.insertChannel(channel().copy(read = listOf(first, second)))

        sut.insertChannel(channel().copy(read = listOf(first.copy(unreadMessages = 5))))

        assertEquals(5, stored().reads["first"]?.unreadMessages)
        assertEquals(2, stored().reads["second"]?.unreadMessages)
    }

    @Test
    fun `a newer last message replaces the stored one without reading it`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("first", createdAt = 1_000))))

        sut.insertChannel(channel(messages = listOf(message("second", createdAt = 2_000))))

        assertEquals("second", stored().lastMessageId)
        assertEquals(Date(2_000), stored().lastMessageAt)
        assertEquals(emptyList<List<String>>(), messageReads)
    }

    @Test
    fun `the stored last message is not read when the channel carries the same one`() = runTest {
        // The channel's own date is later than its last message, so only the id tells they are the same.
        val channel = channel(messages = listOf(message("first", createdAt = 1_000))).copy(lastMessageAt = Date(5_000))
        sut.insertChannel(channel.copy(name = "before"))

        sut.insertChannel(channel.copy(name = "after"))

        assertEquals("first", stored().lastMessageId)
        assertEquals("after", stored().name)
        assertEquals(emptyList<List<String>>(), messageReads)
    }

    @Test
    fun `an older last message does not replace the stored one`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("newer", createdAt = 2_000))))

        sut.insertChannel(channel(messages = listOf(message("older", createdAt = 1_000))))

        assertEquals("newer", stored().lastMessageId)
        assertEquals(listOf(listOf("newer")), messageReads)
    }

    @Test
    fun `a channel without messages keeps the stored last message`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("last", createdAt = 1_000))))

        sut.insertChannel(channel().copy(name = "renamed"))

        assertEquals("last", stored().lastMessageId)
        assertEquals("renamed", stored().name)
    }

    @Test
    fun `a stored last message that was deleted since gives way to an older one`() = runTest {
        sut.insertChannel(channel(messages = listOf(message("deleted", createdAt = 2_000))))
        storedMessages["deleted"] = message("deleted", createdAt = 2_000).copy(deletedAt = Date(2_500))

        sut.insertChannel(channel(messages = listOf(message("older", createdAt = 1_000))))

        assertEquals("older", stored().lastMessageId)
    }

    @Test
    fun `the stored last messages of several channels are read at once`() = runTest {
        val other = "messaging:other"
        sut.insertChannels(
            listOf(
                channel(messages = listOf(message("one", createdAt = 2_000))),
                channel(messages = listOf(message("two", createdAt = 2_000))).copy(id = "other"),
            ),
        )

        sut.insertChannels(listOf(channel(), channel().copy(id = "other")))

        assertEquals(listOf(listOf("one", "two")), messageReads)
        assertEquals("two", stored(other).lastMessageId)
    }

    @Test
    fun `a channel equal to its stored row is not written again`() = runTest {
        val channel = channel(messages = listOf(message("last", createdAt = 1_000)))
        sut.insertChannel(channel)

        sut.insertChannel(channel)
        sut.insertChannel(channel.copy(activeLiveLocations = listOf(randomLocation(cid = CID))))

        assertEquals(1, channelDao.writtenRows)
    }

    @Test
    fun `only the changed channels of a write are written`() = runTest {
        val unchanged = channel()
        val changed = channel().copy(id = "other")
        sut.insertChannels(listOf(unchanged, changed))

        sut.insertChannels(listOf(unchanged, changed.copy(name = "renamed")))

        assertEquals(3, channelDao.writtenRows)
        assertEquals("renamed", stored("messaging:other").name)
    }

    @Test
    fun `the last messages of several channels are read at once`() = runTest {
        sut.insertChannels(
            listOf(
                channel(messages = listOf(message("one", createdAt = 1_000))),
                channel(messages = listOf(message("two", createdAt = 2_000))).copy(id = "other"),
                channel().copy(id = "empty"),
            ),
        )

        val channels = sut.selectChannels(listOf(CID, "messaging:other", "messaging:empty"))

        assertEquals(listOf(listOf("one", "two")), messageReads)
        assertEquals(emptyList<String>(), singleMessageReads)
        assertEquals(listOf(listOf("one"), listOf("two"), emptyList()), channels.map { it.messages.map(Message::id) })
    }

    @Test
    fun `more channels than one statement can bind are read in chunks`() = runTest {
        val cids = List(SQLITE_MAX_VARIABLE_NUMBER + 1) { "messaging:$it" }

        sut.selectChannels(cids)

        assertEquals(listOf(SQLITE_MAX_VARIABLE_NUMBER, 1), channelDao.selectedChunkSizes)
    }

    @Test
    fun `a stored channel is read without live locations`() = runTest {
        sut.insertChannel(channel().copy(activeLiveLocations = listOf(randomLocation(cid = CID))))

        assertEquals(emptyList<Any>(), sut.selectChannel(CID)?.activeLiveLocations)
        assertEquals(emptyList<Any>(), sut.selectChannels(listOf(CID)).single().activeLiveLocations)
    }

    private suspend fun stored(cid: String = CID): ChannelEntity = requireNotNull(channelDao.select(cid = cid))

    private fun message(id: String, createdAt: Long): Message =
        randomMessage(
            id = id,
            cid = CID,
            createdAt = Date(createdAt),
            createdLocallyAt = null,
            deletedAt = null,
            parentId = null,
        ).copy(deletedForMe = false).also { storedMessages[id] = it }

    private fun channel(
        messages: List<Message> = emptyList(),
        truncatedAt: Date? = null,
        hiddenMessagesBefore: Date? = null,
    ): Channel = BASE.copy(messages = messages, truncatedAt = truncatedAt, hiddenMessagesBefore = hiddenMessagesBefore)

    private companion object {
        private const val CID = "messaging:channel"
        private val BASE = randomChannel(
            id = "channel",
            type = "messaging",
            messages = emptyList(),
            truncatedAt = null,
            hiddenMessagesBefore = null,
            lastMessageAt = null,
            read = emptyList(),
            config = ChatConfig(),
        ).copy(
            truncatedBy = null,
            activeMemberCount = null,
            activeLiveLocations = emptyList(),
            pinnedMessages = emptyList(),
        )
    }
}
