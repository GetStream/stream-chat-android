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
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
internal class DatabaseChannelRepositoryWithoutMessagesTest {

    init {
        // Reading a stored channel syncs its unread count against the current user.
        MockChatClientBuilder().build()
    }

    private val lastMessageReads = mutableListOf<List<String>>()
    private val draftReads = mutableListOf<String>()
    private val channelDao: ChannelDao = mock {
        onBlocking { select(any<List<String>>()) } doReturn emptyList()
    }
    private val sut = DatabaseChannelRepository(
        testChatStore(),
        channelDao,
        { randomUser(id = it) },
        { channelId ->
            draftReads += channelId
            storedDraft()
        },
        "current-user",
        getLastMessages = { cids ->
            lastMessageReads += cids
            cids.map(::storedLastMessage)
        },
    )

    private val stored = randomChannelEntity(
        truncatedAt = null,
        ownCapabilities = setOf(ChannelCapabilities.READ_EVENTS),
    )

    @Test
    fun `a stored channel is read without its last message and draft`() = runTest {
        whenever(channelDao.select(stored.cid)) doReturn stored

        val channel = sut.selectChannelWithoutMessages(stored.cid)

        assertEquals(stored.cid, channel?.cid)
        assertEquals(stored.ownCapabilities, channel?.ownCapabilities)
        assertEquals(emptyList<Message>(), channel?.messages)
        assertNull(channel?.draftMessage)
        assertEquals(emptyList<List<String>>(), lastMessageReads)
        assertEquals(emptyList<String>(), draftReads)
    }

    @Test
    fun `a channel read without its messages is read with them afterwards`() = runTest {
        whenever(channelDao.select(stored.cid)) doReturn stored
        sut.selectChannelWithoutMessages(stored.cid)

        val channel = sut.selectChannel(stored.cid)

        assertEquals(listOf(storedLastMessage(stored.cid)), channel?.messages)
        assertEquals(storedDraft(), channel?.draftMessage)
    }

    @Test
    fun `several stored channels are read without their last messages and drafts`() = runTest {
        val other = randomChannelEntity(truncatedAt = null)
        whenever(channelDao.select(listOf(stored.cid, other.cid, "messaging:missing"))) doReturn listOf(stored, other)

        val channels = sut.selectChannelsWithoutMessages(listOf(stored.cid, other.cid, "messaging:missing"))

        assertEquals(listOf(stored.cid, other.cid), channels.map { it.cid })
        assertEquals(listOf(emptyList<Message>(), emptyList()), channels.map { it.messages })
        assertEquals(emptyList<List<String>>(), lastMessageReads)
        assertEquals(emptyList<String>(), draftReads)
    }

    @Test
    fun `a channel that is not stored is not found`() = runTest {
        assertNull(sut.selectChannelWithoutMessages("messaging:missing"))
    }

    private fun storedLastMessage(cid: String): Message = LAST_MESSAGES.getOrPut(cid) { randomMessage(cid = cid) }

    private fun storedDraft(): DraftMessage = DRAFT

    private companion object {
        private val DRAFT = randomDraftMessage()
        private val LAST_MESSAGES = mutableMapOf<String, Message>()
    }
}
