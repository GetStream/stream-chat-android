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

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.MockChatClientBuilder
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.randomChannelEntity
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toModel
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class ChannelConfigDatabaseTest {

    private lateinit var database: ChatDatabase
    private lateinit var channelDao: ChannelDao

    @Before
    fun setUp() {
        // Selecting a channel syncs unread counts against the current user.
        MockChatClientBuilder().build()
        database = createRoomDB()
        channelDao = database.channelStateDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `channels of the same type keep their own config`() = runTest {
        val command = Command(name = "giphy", description = "Post a gif", args = "[text]", set = "fun_set")
        val on = randomConfig(voiceTranscription = true, commands = listOf(command))
        val off = randomConfig(voiceTranscription = false)
        val first = randomChannelEntity(type = "messaging", config = ChannelConfig("messaging", on).toEntity())
        val second = randomChannelEntity(type = "messaging", config = ChannelConfig("messaging", off).toEntity())

        channelDao.insertMany(listOf(first, second))

        channelDao.select(first.cid)?.config?.toModel()?.config shouldBeEqualTo on
        channelDao.select(second.cid)?.config?.toModel()?.config shouldBeEqualTo off
    }

    @Test
    fun `a write without a config keeps the config cached for the channel`() = runTest {
        val repository = repository()
        val channel = randomChannel(config = randomConfig(voiceTranscription = true))
        repository.insertChannel(channel)

        repository.insertChannel(channel.copy(config = Config()))

        repository.selectChannel(channel.cid)?.config shouldBeEqualTo channel.config
        channelDao.select(channel.cid)?.config?.toModel()?.config shouldBeEqualTo channel.config
    }

    @Test
    fun `a write without a config keeps the config stored for the channel`() = runTest {
        val channel = randomChannel(config = randomConfig(voiceTranscription = true))
        repository().insertChannel(channel)

        repository().insertChannel(channel.copy(config = Config()))

        channelDao.select(channel.cid)?.config?.toModel()?.config shouldBeEqualTo channel.config
    }

    @Test
    fun `a channel stored without a config reads back without one`() = runTest {
        val channel = randomChannelEntity(config = null)

        channelDao.insert(channel)

        channelDao.select(channel.cid)?.config.shouldBeNull()
    }

    private fun repository() = DatabaseChannelRepository(
        testChatStore(),
        channelDao,
        { randomUser(id = it) },
        { null },
        { null },
        "current-user",
    )
}
