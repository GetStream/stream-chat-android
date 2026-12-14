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

package io.getstream.chat.android.client.scheduled

import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.randomString
import io.getstream.result.Result
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.whenever
import java.util.Date

/**
 * The config the checks of a scheduled message read: the channel's own, from memory or as saved on this device, else
 * the one saved for its type. Only the commands can differ between two channels of one type.
 */
internal class ScheduledMessageChannelConfigTest {

    private val fixture = ScheduledMessageManagerFixture()
    private val manager = fixture.manager
    private val repositoryFacade: RepositoryFacade = fixture.repositoryFacade
    private val later = Date(fixture.now.time + 3_600_000)
    private val withCommands = Config(commands = listOf(Command("giphy", "", "", "")))
    private val withoutCommands = Config(name = "messaging")

    @Test
    fun `the slash command check reads the commands of each channel, not the ones saved for its type`() = runTest {
        // The config saved for the type is the one of whichever channel of the type was saved last.
        givenTypeConfig(withCommands)
        givenSavedChannel("messaging:with", withCommands)
        givenSavedChannel("messaging:without", withoutCommands)

        manager.schedule("messaging:with", command(), later).shouldBeInstanceOf<Result.Failure>()
        manager.schedule("messaging:without", command(), later)
            .shouldBeInstanceOf<Result.Success<ScheduledMessage>>()
    }

    @Test
    fun `a channel saved without a config of its own uses the one saved for its type`() = runTest {
        givenTypeConfig(withCommands)
        givenSavedChannel("messaging:one", Config())

        manager.schedule("messaging:one", command(), later).shouldBeInstanceOf<Result.Failure>()
    }

    @Test
    fun `the config of a channel held in memory comes before the saved one`() = runTest {
        givenSavedChannel("messaging:one", withoutCommands)
        fixture.activeChannels["messaging:one"] = Channel(type = "messaging", id = "one", config = withCommands)

        manager.schedule("messaging:one", command(), later).shouldBeInstanceOf<Result.Failure>()
    }

    @Test
    fun `a channel held in memory before its config is known uses the saved one`() = runTest {
        givenSavedChannel("messaging:one", withCommands)
        fixture.activeChannels["messaging:one"] = Channel(type = "messaging", id = "one")

        manager.schedule("messaging:one", command(), later).shouldBeInstanceOf<Result.Failure>()
    }

    private fun command() = Message(id = randomString(), text = "/giphy hello")

    private suspend fun givenTypeConfig(config: Config) {
        whenever(repositoryFacade.selectChannelConfig("messaging")).thenReturn(ChannelConfig("messaging", config))
    }

    private suspend fun givenSavedChannel(cid: String, config: Config) {
        val (type, id) = cid.split(":")
        whenever(repositoryFacade.selectChannel(cid)).thenReturn(Channel(type = type, id = id, config = config))
    }
}
