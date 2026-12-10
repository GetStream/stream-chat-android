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
import io.getstream.chat.android.client.extensions.syncUnreadCountWithReads
import io.getstream.chat.android.client.internal.offline.randomChannelEntity
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toEntity
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date
import io.getstream.chat.android.models.Config as ChatConfig

// Robolectric provides a working android.util.LruCache, which backs the channel cache.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
internal class DatabaseChannelRepositoryCacheTest {

    private val testScope = TestScope()

    init {
        // Merging with a cached channel syncs unread counts against the current user.
        MockChatClientBuilder().build()
    }
    private val channelDao: ChannelDao = mock {
        onBlocking { select(any<List<String>>()) } doReturn emptyList()
    }
    private val sut = DatabaseChannelRepository(
        testChatStore(),
        channelDao,
        { randomUser(id = it) },
        { randomMessage(id = it) },
        { null },
        "current-user",
    )

    @Test
    fun `inserting a truncated channel drops the cached messages created before the truncation`() = testScope.runTest {
        val old = randomMessage(createdAt = Date(1_000))
        val kept = randomMessage(createdAt = Date(3_000))
        val cached = randomChannel(messages = listOf(old, kept), truncatedAt = null, hiddenMessagesBefore = null)
            .copy(pinnedMessages = listOf(old, kept))
        sut.insertChannel(cached)

        sut.insertChannel(cached.copy(messages = emptyList(), truncatedAt = Date(2_000)))

        val selected = sut.selectChannel(cached.cid)
        assertEquals(listOf(kept.id), selected?.messages?.map { it.id })
        assertEquals(listOf(kept.id), selected?.pinnedMessages?.map { it.id })
    }

    @Test
    fun `inserting a channel without truncatedAt keeps the cached truncation and its filter`() = testScope.runTest {
        val truncatedAt = Date(2_000)
        val cached = randomChannel(messages = emptyList(), truncatedAt = truncatedAt, hiddenMessagesBefore = null)
        sut.insertChannel(cached)

        val old = randomMessage(createdAt = Date(1_000))
        sut.insertChannel(cached.copy(messages = listOf(old), truncatedAt = null))

        val selected = sut.selectChannel(cached.cid)
        assertEquals(truncatedAt, selected?.truncatedAt)
        assertEquals(emptyList<String>(), selected?.messages?.map { it.id })
    }

    @Test
    fun `inserting a channel keeps the cached truncator when the truncation carries none`() = testScope.runTest {
        val truncator = randomUser()
        val cached = randomChannel(messages = emptyList(), truncatedAt = Date(2_000), hiddenMessagesBefore = null)
            .copy(truncatedBy = truncator)
        sut.insertChannel(cached)

        sut.insertChannel(cached.copy(truncatedBy = null))

        assertEquals(truncator, sut.selectChannel(cached.cid)?.truncatedBy)
    }

    @Test
    fun `inserting a channel with a later truncation takes its truncator`() = testScope.runTest {
        val newTruncator = randomUser()
        val cached = randomChannel(messages = emptyList(), truncatedAt = Date(2_000), hiddenMessagesBefore = null)
            .copy(truncatedBy = randomUser())
        sut.insertChannel(cached)

        sut.insertChannel(cached.copy(truncatedAt = Date(3_000), truncatedBy = newTruncator))

        assertEquals(newTruncator, sut.selectChannel(cached.cid)?.truncatedBy)
    }

    @Test
    fun `inserting a channel without activeMemberCount keeps the stored count`() = testScope.runTest {
        val cached = randomChannel(activeMemberCount = 7)
        sut.insertChannel(cached)

        sut.insertChannel(cached.copy(activeMemberCount = null, name = "renamed"))
        advanceUntilIdle()

        assertEquals(7, sut.selectChannel(cached.cid)?.activeMemberCount)
        val written = argumentCaptor<List<ChannelEntity>>()
        verify(channelDao, times(2)).insertMany(written.capture())
        assertEquals(7, written.lastValue.single().activeMemberCount)
    }

    @Test
    fun `inserting an uncached channel without activeMemberCount keeps the count stored on DB`() = testScope.runTest {
        val channel = randomChannel(activeMemberCount = null)
        val stored = randomChannelEntity(type = channel.type, channelId = channel.id, activeMemberCount = 7)
        whenever(channelDao.select(listOf(channel.cid))) doReturn listOf(stored)

        sut.insertChannel(channel)
        advanceUntilIdle()

        assertEquals(7, sut.selectChannel(channel.cid)?.activeMemberCount)
        val written = argumentCaptor<List<ChannelEntity>>()
        verify(channelDao).insertMany(written.capture())
        assertEquals(7, written.firstValue.single().activeMemberCount)
    }

    @Test
    fun `a config cached while an uncached channel reads the stored one is kept`() = testScope.runTest {
        val channel = randomChannel(config = ChatConfig(), activeMemberCount = 3)
        val stored = randomConfig(voiceTranscription = false)
        val fresh = randomConfig(voiceTranscription = true)
        val readStarted = CompletableDeferred<Unit>()
        val releaseRead = CompletableDeferred<Unit>()
        whenever(channelDao.select(listOf(channel.cid))) doSuspendableAnswer {
            readStarted.complete(Unit)
            releaseRead.await()
            listOf(
                randomChannelEntity(
                    type = channel.type,
                    channelId = channel.id,
                    config = ChannelConfig(channel.type, stored).toEntity(),
                ),
            )
        }

        val withoutConfig = launch { sut.insertChannel(channel) }
        readStarted.await()
        sut.insertChannel(channel.copy(config = fresh))
        releaseRead.complete(Unit)
        withoutConfig.join()
        advanceUntilIdle()

        assertEquals(fresh, sut.selectChannel(channel.cid)?.config)
        val written = argumentCaptor<List<ChannelEntity>>()
        verify(channelDao, atLeastOnce()).insertMany(written.capture())
        assertEquals(fresh.voiceTranscription, written.lastValue.single().config?.channelConfigInnerEntity?.voiceTranscription)
    }

    @Test
    fun `inserting a channel with activeMemberCount replaces the stored count`() = testScope.runTest {
        val cached = randomChannel(activeMemberCount = 7)
        sut.insertChannel(cached)

        sut.insertChannel(cached.copy(activeMemberCount = 5))

        assertEquals(5, sut.selectChannel(cached.cid)?.activeMemberCount)
    }

    @Test
    fun `selectChannel does not return the live locations of an inserted channel`() = testScope.runTest {
        val channel = randomChannel(activeLiveLocations = listOf(randomLocation()))

        sut.insertChannel(channel)

        assertEquals(emptyList<Location>(), sut.selectChannel(channel.cid)?.activeLiveLocations)
    }

    @Test
    fun `inserting an unchanged channel with live locations again does not write it again`() = testScope.runTest {
        // Shaped like a server channel (no messages, unread count synced), so merging with the cached copy keeps it equal.
        val channel = randomChannel(
            messages = emptyList(),
            read = emptyList(),
            activeLiveLocations = listOf(randomLocation()),
        ).syncUnreadCountWithReads()

        sut.insertChannel(channel)
        advanceUntilIdle()
        sut.insertChannel(channel)
        advanceUntilIdle()

        verify(channelDao, times(1)).insertMany(any())
    }

    @Test
    fun `selectChannels does not return the live locations of inserted channels`() = testScope.runTest {
        val channels = listOf(
            randomChannel(activeLiveLocations = listOf(randomLocation())),
            randomChannel(activeLiveLocations = listOf(randomLocation())),
        )

        sut.insertChannels(channels)

        assertEquals(
            listOf(emptyList<Location>(), emptyList()),
            sut.selectChannels(channels.map { it.cid }).map { it.activeLiveLocations },
        )
    }
}
