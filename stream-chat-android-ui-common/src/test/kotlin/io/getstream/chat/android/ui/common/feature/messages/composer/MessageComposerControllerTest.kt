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

package io.getstream.chat.android.ui.common.feature.messages.composer

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.api.state.ThreadState
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.App
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.FileUploadConfig
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageModerationAction
import io.getstream.chat.android.models.MessageModerationDetails
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.Role
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageStatus
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomCommand
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomScheduledMessage
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.MockRetrofitCall
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.ui.common.feature.messages.ChannelStateSource
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.Mention
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.MentionType
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.UserLookupHandler
import io.getstream.chat.android.ui.common.helper.internal.AttachmentStorageHelper.Companion.EXTRA_SOURCE_URI
import io.getstream.chat.android.ui.common.state.messages.Edit
import io.getstream.chat.android.ui.common.state.messages.MessageInput
import io.getstream.chat.android.ui.common.state.messages.MessageMode
import io.getstream.chat.android.ui.common.state.messages.Reply
import io.getstream.chat.android.ui.common.state.messages.ThreadReply
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerViewEvent
import io.getstream.chat.android.ui.common.state.messages.composer.ScheduleMessageState
import io.getstream.chat.android.ui.common.state.messages.composer.ScheduledMessagesBannerState
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.sdk.chat.audio.recording.StreamMediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import java.io.File
import java.util.Date
import java.util.concurrent.TimeUnit

@Suppress("LargeClass")
@OptIn(ExperimentalCoroutinesApi::class)
internal class MessageComposerControllerTest {

    @Test
    fun `test valid URLs with LinkPattern`() {
        val pattern = MessageComposerController.LinkPattern
        val validUrls = listOf(
            "https://www.example.com",
            "http://www.example.com",
            "www.example.com",
            "example.com",
            "https://subdomain.example.com",
            "http://example.com/path/to/page?name=parameter&another=value",
            "example.co.uk",
        )
        validUrls.forEach { url ->
            assertTrue(pattern.matches(url), "Expected $url to be a valid URL")
        }
    }

    @Test
    fun `test invalid URLs with LinkPattern`() {
        val pattern = MessageComposerController.LinkPattern
        val invalidUrls = listOf(
            "http//www.example.com",
            "htp://example.com",
            "://example.com",
            "example",
            "http://example..com",
            "http://-example.com",
            "http://example",
        )
        invalidUrls.forEach { url ->
            assertFalse(pattern.matches(url), "Expected $url to be an invalid URL")
        }
    }

    @Test
    fun `test hasCommands is read from channelConfig`() = runTest {
        // given
        val commands = listOf(Command("giphy", "Add GIF", "giphy", set = "giphy"))
        val config = Config(commands = commands)
        val configFlow = MutableStateFlow(config)
        // when
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState(configState = configFlow)
            .get()
        // then
        assertTrue(controller.state.value.hasCommands)
    }

    @Test
    fun `test pollsEnabled is read from channelConfig`() = runTest {
        // given
        val config = Config(pollsEnabled = true)
        val configFlow = MutableStateFlow(config)
        // when
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState(configState = configFlow)
            .get()
        // then
        assertTrue(controller.state.value.pollsEnabled)
    }

    @Test
    fun `slow mode cooldown activates without the slow-mode capability`() = runTest {
        // given a channel with a cooldown but without the slow-mode own-capability
        val channelData = MutableStateFlow(
            ChannelData(id = CHANNEL_ID, type = CHANNEL_TYPE, cooldown = 10, ownCapabilities = emptySet()),
        )
        // when the current user has just sent a message
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenInheritedScope(testCoroutines.scope)
            .givenChannelState(
                channelDataState = channelData,
                lastSentMessageDateState = MutableStateFlow(Date()),
            )
            .get()
        // then slow mode is active even though the slow-mode capability is absent
        assertTrue(controller.state.value.coolDownTime > 0)
    }

    @Test
    fun `slow mode cooldown stays off when the user can skip slow mode`() = runTest {
        // given a channel with a cooldown and the skip-slow-mode capability
        val channelData = MutableStateFlow(
            ChannelData(
                id = CHANNEL_ID,
                type = CHANNEL_TYPE,
                cooldown = 10,
                ownCapabilities = setOf(ChannelCapabilities.SKIP_SLOW_MODE),
            ),
        )
        // when the current user has just sent a message
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenInheritedScope(testCoroutines.scope)
            .givenChannelState(
                channelDataState = channelData,
                lastSentMessageDateState = MutableStateFlow(Date()),
            )
            .get()
        // then slow mode is not active
        assertEquals(0, controller.state.value.coolDownTime)
    }

    @Test
    fun `Given user mention When selectMention called Then message input is autocompleted with user name`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "user1", name = "John Doe")
        controller.setMessageInput("Hello @")

        // When
        controller.selectMention(user)

        // Then
        assertEquals("Hello @John Doe ", controller.messageInput.value.text)
        assertEquals(1, controller.state.value.selectedMentions.size)
        assertTrue(controller.state.value.selectedMentions.contains(Mention.User(user)))
    }

    @Test
    fun `Given partial mention text When selectMention called Then partial text is replaced with full name`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "user1", name = "John Doe")
        controller.setMessageInput("Hello @jo")

        // When
        controller.selectMention(user)

        // Then
        assertEquals("Hello @John Doe ", controller.messageInput.value.text)
    }

    @Test
    fun `Given custom mention When selectMention called Then message input is autocompleted with display text`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val customMention = CustomTestMention("Channel Name")
        controller.setMessageInput("Notify @")

        // When
        controller.selectMention(customMention)

        // Then
        assertEquals("Notify @Channel Name ", controller.messageInput.value.text)
        assertEquals(1, controller.state.value.selectedMentions.size)
        assertTrue(controller.state.value.selectedMentions.contains(customMention))
    }

    @Test
    fun `Given multiple mentions When selectMention called multiple times Then all mentions are tracked`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user1 = User(id = "user1", name = "John Doe")
        val user2 = User(id = "user2", name = "Jane Smith")

        // When
        controller.setMessageInput("Hello @")
        controller.selectMention(user1)
        controller.setMessageInput("Hello @John Doe and @")
        controller.selectMention(user2)

        // Then
        assertEquals("Hello @John Doe and @Jane Smith ", controller.messageInput.value.text)
        assertEquals(2, controller.state.value.selectedMentions.size)
    }

    @Test
    fun `Given message input source is MentionSelected When selectMention called Then source is set to MentionSelected`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "user1", name = "John Doe")
        controller.setMessageInput("Hello @")

        // When
        controller.selectMention(user)

        // Then
        assertEquals(MessageInput.Source.MentionSelected, controller.messageInput.value.source)
    }

    @Test
    fun `Given idle state When startRecording is called Then delegates to media recorder`() = runTest {
        // Given
        val mockFile: File = mock()
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenMediaRecorderStartSuccess(mockFile)
        val controller = fixture.get()

        // When
        controller.startRecording()
        advanceUntilIdle()

        // Then
        verify(fixture.mediaRecorder).startAudioRecording(
            any<String>(),
            any<Long>(),
            any<Boolean>(),
        )
    }

    @Test
    fun `Given no attachments When addAttachments called Then attachments are set`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val attachments = listOf(
            randomAttachment(extraData = mapOf("io.getstream.sourceUri" to "uri:1")),
            randomAttachment(extraData = mapOf("io.getstream.sourceUri" to "uri:2")),
        )

        // When
        controller.addAttachments(attachments)

        // Then
        assertEquals(attachments.size, controller.state.value.attachments.size)
    }

    @Test
    fun `Given staged attachments When removeAttachment called Then the matching URI is removed`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        val a2 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:2"))
        controller.addAttachments(listOf(a1, a2))

        // When
        controller.removeAttachment(a1)

        // Then
        assertEquals(1, controller.state.value.attachments.size)
        assertEquals("uri:2", controller.state.value.attachments.first().extraData[EXTRA_SOURCE_URI])
    }

    @Test
    fun `Given staged attachments When removeAttachment called with unknown URI Then nothing changes`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        controller.addAttachments(listOf(a1))
        val unknown = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:unknown"))

        // When
        controller.removeAttachment(unknown)

        // Then
        assertEquals(1, controller.state.value.attachments.size)
    }

    @Test
    fun `Given staged attachments When removeAttachmentsByUris called Then matching URIs are removed`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        val a2 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:2"))
        val a3 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:3"))
        controller.addAttachments(listOf(a1, a2, a3))

        // When
        controller.removeAttachmentsByUris(setOf("uri:1", "uri:3"))

        // Then
        assertEquals(1, controller.state.value.attachments.size)
        assertEquals("uri:2", controller.state.value.attachments.first().extraData[EXTRA_SOURCE_URI])
    }

    @Test
    fun `Given staged attachments When removeAttachmentsByUris called with empty set Then nothing changes`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        controller.addAttachments(listOf(a1))

        // When
        controller.removeAttachmentsByUris(emptySet())

        // Then
        assertEquals(1, controller.state.value.attachments.size)
    }

    @Test
    fun `Given staged attachments When clearAttachments called Then attachments list is empty`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        controller.addAttachments(
            listOf(
                randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1")),
                randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:2")),
            ),
        )

        // When
        controller.clearAttachments()

        // Then
        assertTrue(controller.state.value.attachments.isEmpty())
    }

    @Test
    fun `Given a staged attachment When addAttachments called with same URI Then value is updated and count stays the same`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val original = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        val updated = original.copy(type = "updated_type", extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        controller.addAttachments(listOf(original))

        // When
        controller.addAttachments(listOf(updated))

        // Then
        assertEquals(1, controller.state.value.attachments.size)
        assertEquals("updated_type", controller.state.value.attachments.first().type)
    }

    @Test
    fun `Given attachments added and cleared When state is collected Then it reflects the updated attachments`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        val a2 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:2"))

        controller.state.test {
            awaitItem() // initial empty emission

            // When
            controller.addAttachments(listOf(a1, a2))
            assertEquals(2, awaitItem().attachments.size)

            controller.clearAttachments()
            assertTrue(awaitItem().attachments.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given picker attachments staged When entering and dismissing edit mode Then picker selections are preserved`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        controller.addAttachments(listOf(pickerAttachment))

        // When
        controller.performMessageAction(Edit(randomMessage(cid = CID)))
        controller.dismissMessageActions()

        // Then
        assertEquals(1, controller.state.value.attachments.size)
        assertEquals("uri:1", controller.state.value.attachments.first().extraData[EXTRA_SOURCE_URI])
    }

    @Test
    fun `Given an edit with picked attachments When cleared and another message is edited Then only that message is built`() =
        runTest {
            // Given
            val first = randomMessage(cid = CID, text = "First", attachments = listOf(randomAttachment()))
            val second = randomMessage(cid = CID, text = "Second", attachments = emptyList())
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .get()
            controller.performMessageAction(Edit(first))
            controller.addAttachments(listOf(randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:picked"))))

            // When
            controller.clearData()
            controller.performMessageAction(Edit(second))
            val state = controller.state.value
            val message = controller.buildNewMessage(controller.messageInput.value.text, state.attachments)

            // Then
            assertEquals(second.id, message.id)
            assertEquals("Second", message.text)
            assertTrue(message.attachments.isEmpty())
        }

    @Test
    fun `Given edit mode with remote attachment When add picker attachment Then both are staged`() = runTest {
        // Given
        val remoteAttachment = randomAttachment()
        val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:picker"))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        controller.performMessageAction(Edit(randomMessage(cid = CID, attachments = listOf(remoteAttachment))))

        // When
        controller.addAttachments(listOf(pickerAttachment))

        // Then
        assertEquals(2, controller.state.value.attachments.size)
    }

    @Test
    fun `Given edit mode with remote attachment When remove remote attachment Then it is removed`() = runTest {
        // Given
        val remoteAttachment = randomAttachment()
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        controller.performMessageAction(Edit(randomMessage(cid = CID, attachments = listOf(remoteAttachment))))

        // When
        controller.removeAttachment(remoteAttachment)

        // Then
        assertTrue(controller.state.value.attachments.isEmpty())
    }

    @Test
    fun `Given edit mode When dismiss Then edit attachments are cleared and picker selections are preserved`() = runTest {
        // Given
        val remoteAttachment = randomAttachment()
        val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:picker"))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        controller.addAttachments(listOf(pickerAttachment))
        controller.performMessageAction(Edit(randomMessage(cid = CID, attachments = listOf(remoteAttachment))))

        // When
        controller.dismissMessageActions()

        // Then
        assertEquals(1, controller.state.value.attachments.size)
        assertEquals("uri:picker", controller.state.value.attachments.first().extraData[EXTRA_SOURCE_URI])
    }

    @Test
    fun `Given a command When selectCommand called Then inputFocusEvents emits`() = runTest {
        // Given
        val command = Command("giphy", "Search GIFs", "[text]", "fun_set")
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()

        controller.inputFocusEvents.test {
            // When
            controller.selectCommand(command)

            // Then
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given activeCommand is disabled When selectCommand called Then activeCommand is set and inputValue is not empty`() = runTest {
        // Given
        val command = Command("giphy", "Search GIFs", "[text]", "fun_set")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()

        // When
        controller.selectCommand(command)
        advanceUntilIdle()

        // Then
        assertEquals(command, controller.state.value.activeCommand)
        assertEquals("/${command.name} ", controller.state.value.inputValue)
    }

    @Test
    fun `Given a command When selectCommand called Then activeCommand is set and inputValue is empty`() = runTest {
        // Given
        val command = Command("giphy", "Search GIFs", "[text]", "fun_set")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()

        // When
        controller.selectCommand(command)
        advanceUntilIdle()

        // Then
        assertEquals(command, controller.state.value.activeCommand)
        assertEquals("", controller.state.value.inputValue)
    }

    @Test
    fun `Given an active command When clearActiveCommand called Then activeCommand is null and inputValue is empty`() =
        runTest {
            // Given
            val command = Command("giphy", "Search GIFs", "[text]", "fun_set")
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.selectCommand(command)
            advanceUntilIdle()

            // When
            controller.clearActiveCommand()
            advanceUntilIdle()

            // Then
            assertEquals(null, controller.state.value.activeCommand)
            assertEquals("", controller.state.value.inputValue)
        }

    @Test
    fun `Given pre-command input and attachments When selectCommand called Then composer is cleared`() = runTest {
        // Given
        val command = randomCommand()
        val preCommandText = "draft message"
        val preCommandAttachment = randomAttachment()
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.setMessageInput(preCommandText)
        controller.addAttachments(listOf(preCommandAttachment))
        advanceUntilIdle()

        // When
        controller.selectCommand(command)
        advanceUntilIdle()

        // Then
        assertEquals("", controller.state.value.inputValue)
        assertEquals(emptyList<Any>(), controller.state.value.attachments)
        assertEquals(command, controller.state.value.activeCommand)
    }

    @Test
    fun `Given pre-command input and attachments When clearActiveCommand called Then pre-command state is restored`() =
        runTest {
            // Given
            val command = randomCommand()
            val preCommandText = "draft message"
            val preCommandAttachment = randomAttachment()
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.setMessageInput(preCommandText)
            controller.addAttachments(listOf(preCommandAttachment))
            advanceUntilIdle()
            controller.selectCommand(command)
            advanceUntilIdle()

            // When
            controller.clearActiveCommand()
            advanceUntilIdle()

            // Then
            assertNull(controller.state.value.activeCommand)
            assertEquals(preCommandText, controller.state.value.inputValue)
            assertEquals(listOf(preCommandAttachment), controller.state.value.attachments)
        }

    @Test
    fun `Given command trigger text When selectCommand then clearActiveCommand called Then trigger is not restored`() =
        runTest {
            // Given
            val command = randomCommand()
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.setMessageInput("/gi")
            advanceUntilIdle()

            // When
            controller.selectCommand(command)
            advanceUntilIdle()
            controller.clearActiveCommand()
            advanceUntilIdle()

            // Then: trigger characters are popup noise, not draft content — restore empty
            assertEquals("", controller.state.value.inputValue)
        }

    @Test
    fun `Given pre-command mention When clearActiveCommand called Then mention selection is restored`() = runTest {
        // Given
        val command = randomCommand()
        val mentionedUser = User(id = "user1", name = "John Doe")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.setMessageInput("Hello @")
        controller.selectMention(mentionedUser)
        advanceUntilIdle()
        controller.selectCommand(command)
        advanceUntilIdle()

        // When
        controller.clearActiveCommand()
        advanceUntilIdle()

        // Then
        assertEquals("Hello @John Doe ", controller.state.value.inputValue)
        assertTrue(controller.state.value.selectedMentions.contains(Mention.User(mentionedUser)))
    }

    @Test
    fun `Given in-command text When clearActiveCommand called Then in-command text is discarded`() = runTest {
        // Given
        val command = randomCommand()
        val preCommandText = "draft message"
        val inCommandText = "cat"
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.setMessageInput(preCommandText)
        advanceUntilIdle()
        controller.selectCommand(command)
        advanceUntilIdle()
        controller.setMessageInput(inCommandText)
        advanceUntilIdle()

        // When
        controller.clearActiveCommand()
        advanceUntilIdle()

        // Then
        assertEquals(preCommandText, controller.state.value.inputValue)
    }

    @Test
    fun `Given activeCommandEnabled disabled When selectCommand called Then pre-command input is not stashed`() =
        runTest {
            // Given
            val command = randomCommand()
            val preCommandText = "draft message"
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.setMessageInput(preCommandText)
            advanceUntilIdle()
            controller.selectCommand(command)
            advanceUntilIdle()

            // When
            controller.clearActiveCommand()
            advanceUntilIdle()

            // Then (legacy behaviour: no stash, input cleared to empty on dismiss)
            assertEquals("", controller.state.value.inputValue)
        }

    @Test
    fun `Given re-selecting command When selectCommand called again Then existing stash is preserved`() = runTest {
        // Given
        val command = randomCommand()
        val otherCommand = randomCommand()
        val preCommandText = "draft message"
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command, otherCommand))),
            )
            .get()
        controller.setMessageInput(preCommandText)
        advanceUntilIdle()
        controller.selectCommand(command)
        advanceUntilIdle()
        controller.setMessageInput("cat")
        advanceUntilIdle()

        // When: user re-selects a command without cancelling the first one
        controller.selectCommand(otherCommand)
        advanceUntilIdle()
        controller.clearActiveCommand()
        advanceUntilIdle()

        // Then: dismissal restores the original pre-command draft, not the in-command text
        assertEquals(preCommandText, controller.state.value.inputValue)
    }

    @Test
    fun `Given an active command with stash When clearData called Then stash is discarded and composer is empty`() =
        runTest {
            // Given
            val command = randomCommand()
            val preCommandText = "draft message"
            val preCommandAttachment = randomAttachment()
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.setMessageInput(preCommandText)
            controller.addAttachments(listOf(preCommandAttachment))
            advanceUntilIdle()
            controller.selectCommand(command)
            advanceUntilIdle()

            // When
            controller.clearData()
            advanceUntilIdle()

            // Then
            assertNull(controller.state.value.activeCommand)
            assertEquals("", controller.state.value.inputValue)
            assertEquals(emptyList<Any>(), controller.state.value.attachments)
        }

    @Test
    fun `Given edit mode When selectCommand called Then activeCommand is not set and event is emitted`() = runTest {
        // Given
        val command = randomCommand()
        val editedMessage = randomMessage(cid = CID)
        val editAction = Edit(editedMessage)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.performMessageAction(editAction)
        advanceUntilIdle()

        // When / Then
        controller.events.test {
            controller.selectCommand(command)
            advanceUntilIdle()

            assertEquals(MessageComposerViewEvent.CommandUnavailable(editAction), awaitItem())
            assertNull(controller.state.value.activeCommand)
            assertEquals(editedMessage.text, controller.state.value.inputValue)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given reply mode When selectCommand called with moderation command Then command is not set and event is emitted`() =
        runTest {
            // Given
            val muteCommand = randomCommand(set = MODERATION_SET)
            val repliedMessage = randomMessage(cid = CID)
            val replyAction = Reply(repliedMessage)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .get()
            controller.performMessageAction(replyAction)
            advanceUntilIdle()

            // When / Then
            controller.events.test {
                controller.selectCommand(muteCommand)
                advanceUntilIdle()

                assertEquals(MessageComposerViewEvent.CommandUnavailable(replyAction), awaitItem())
                assertNull(controller.state.value.activeCommand)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `Given reply mode When selectCommand then clearActiveCommand called Then reply action is preserved`() = runTest {
        // Given
        val funCommand = randomCommand()
        val repliedMessage = randomMessage(cid = CID)
        val replyAction = Reply(repliedMessage)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(funCommand))),
            )
            .get()
        controller.performMessageAction(replyAction)
        advanceUntilIdle()

        // When
        controller.selectCommand(funCommand)
        advanceUntilIdle()
        controller.clearActiveCommand()
        advanceUntilIdle()

        // Then
        assertEquals(replyAction, controller.state.value.action)
        assertNull(controller.state.value.activeCommand)
    }

    @Test
    fun `Given picker attachment When user types slash Then command suggestions include all commands`() = runTest {
        // Given
        val command = randomCommand()
        val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.addAttachments(listOf(pickerAttachment))
        advanceUntilIdle()

        // When
        controller.setMessageInput("/")
        advanceUntilIdle()

        // Then
        assertEquals(listOf(command), controller.state.value.commandSuggestions)
    }

    @Test
    fun `Given edit mode When user types slash Then suggestions stay empty and event is emitted`() = runTest {
        // Given
        val command = randomCommand()
        val editedMessage = randomMessage(cid = CID, text = "")
        val editAction = Edit(editedMessage)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.performMessageAction(editAction)
        advanceUntilIdle()

        // When / Then
        controller.events.test {
            controller.setMessageInput("/")
            advanceUntilIdle()

            assertEquals(MessageComposerViewEvent.CommandUnavailable(editAction), awaitItem())
            assertTrue(controller.state.value.commandSuggestions.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given edit mode When user types slash prefix that matches no command Then no event is emitted`() = runTest {
        // Given
        val command = randomCommand(name = "giphy")
        val editedMessage = randomMessage(cid = CID, text = "")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.performMessageAction(Edit(editedMessage))
        advanceUntilIdle()

        // When / Then
        controller.events.test {
            controller.setMessageInput("/xyz")
            advanceUntilIdle()

            // Plain slash text, not a blocked command attempt → no snackbar.
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given slash typed Then suggestions are universal-first preserving backend order regardless of action`() = runTest {
        // Given the backend hands out commands in an order where a moderation command precedes a
        // universal one — the SDK's sort must move universal commands to the front while
        // preserving the backend's relative order within each tier.
        val banCommand = randomCommand(name = "ban", set = MODERATION_SET)
        val giphyCommand = randomCommand(name = "giphy", set = "")
        val muteCommand = randomCommand(name = "mute", set = MODERATION_SET)
        val unbanCommand = randomCommand(name = "unban", set = MODERATION_SET)
        val unmuteCommand = randomCommand(name = "unmute", set = MODERATION_SET)
        val repliedMessage = randomMessage(cid = CID)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(
                    Config(
                        commands = listOf(banCommand, giphyCommand, muteCommand, unbanCommand, unmuteCommand),
                    ),
                ),
            )
            .get()
        val expectedOrder = listOf(giphyCommand, banCommand, muteCommand, unbanCommand, unmuteCommand)

        // When typing slash with the composer in its default state
        controller.setMessageInput("/")
        advanceUntilIdle()

        // Then suggestions surface universal commands first, with backend order preserved within each tier.
        assertEquals(expectedOrder, controller.state.value.commandSuggestions)

        // And switching to Reply mode preserves the same order — no re-shuffle.
        controller.performMessageAction(Reply(repliedMessage))
        advanceUntilIdle()
        assertEquals(expectedOrder, controller.state.value.commandSuggestions)
    }

    @Test
    fun `Given active moderation command When action becomes Reply Then event is emitted and action is not applied`() =
        runTest {
            // Given
            val muteCommand = randomCommand(set = MODERATION_SET)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .get()
            controller.selectCommand(muteCommand)
            advanceUntilIdle()
            val replyAction = Reply(randomMessage(cid = CID))

            // When / Then
            controller.events.test {
                controller.performMessageAction(replyAction)
                advanceUntilIdle()

                assertEquals(MessageComposerViewEvent.CancelCommandRequired(replyAction), awaitItem())
                assertEquals(muteCommand, controller.state.value.activeCommand)
                assertNull(controller.state.value.action)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `Given active fun command When action becomes Reply Then action applies and activeCommand preserved`() =
        runTest {
            // Given
            val funCommand = randomCommand()
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(funCommand))),
                )
                .get()
            controller.selectCommand(funCommand)
            advanceUntilIdle()
            val replyAction = Reply(randomMessage(cid = CID))

            // When
            controller.performMessageAction(replyAction)
            advanceUntilIdle()

            // Then
            assertEquals(replyAction, controller.state.value.action)
            assertEquals(funCommand, controller.state.value.activeCommand)
        }

    @Test
    fun `Given activeCommandEnabled true When user types slash name plus space Then command mode is entered`() = runTest {
        // Given
        val command = randomCommand(name = "giphy")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()

        // When
        controller.setMessageInput("/giphy ")
        advanceUntilIdle()

        // Then
        assertEquals(command, controller.state.value.activeCommand)
        assertEquals("", controller.state.value.inputValue)
    }

    @Test
    fun `Given auto-selected command via slash name space When clearActiveCommand Then chip is cleared and input is empty`() =
        runTest {
            // Given
            val command = randomCommand(name = "giphy")
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.setMessageInput("/giphy ")
            advanceUntilIdle()
            assertEquals(command, controller.state.value.activeCommand)

            // When
            controller.clearActiveCommand()
            advanceUntilIdle()

            // Then
            assertNull(controller.state.value.activeCommand)
            assertEquals("", controller.state.value.inputValue)
        }

    @Test
    fun `Given auto-selected command When action changes Then auto-select does not re-fire`() = runTest {
        // Given
        val command = randomCommand(name = "giphy")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.setMessageInput("/giphy ")
        advanceUntilIdle()
        assertEquals(command, controller.state.value.activeCommand)
        // Input is empty after auto-select, so action change should not re-trigger.

        // When
        controller.performMessageAction(Reply(randomMessage(cid = CID)))
        advanceUntilIdle()

        // Then
        assertEquals(command, controller.state.value.activeCommand)
        assertEquals("", controller.state.value.inputValue)
    }

    @Test
    fun `Given activeCommandEnabled false When user types slash name plus space Then command mode is not entered`() =
        runTest {
            // Given
            val command = randomCommand(name = "giphy")
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()

            // When
            controller.setMessageInput("/giphy ")
            advanceUntilIdle()

            // Then
            assertNull(controller.state.value.activeCommand)
            assertEquals("/giphy ", controller.state.value.inputValue)
        }

    @Test
    fun `Given activeCommandEnabled false and reply mode When selectCommand called with moderation command Then activeCommand is set`() =
        runTest {
            // Given
            val muteCommand = randomCommand(set = MODERATION_SET)
            val repliedMessage = randomMessage(cid = CID)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .get()
            controller.performMessageAction(Reply(repliedMessage))
            advanceUntilIdle()

            // When
            controller.selectCommand(muteCommand)
            advanceUntilIdle()

            // Then
            assertEquals(muteCommand, controller.state.value.activeCommand)
        }

    @Test
    fun `Given activeCommandEnabled false and edit mode When user types slash Then command suggestions are shown`() =
        runTest {
            // Given
            val command = randomCommand()
            val editedMessage = randomMessage(cid = CID)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.performMessageAction(Edit(editedMessage))
            advanceUntilIdle()

            // When
            controller.setMessageInput("/")
            advanceUntilIdle()

            // Then (legacy: popup not suppressed in edit mode)
            assertEquals(listOf(command), controller.state.value.commandSuggestions)
        }

    @Test
    fun `Given activeCommandEnabled false and reply mode When toggleCommandsVisibility called Then commands keep server order`() =
        runTest {
            // Given
            val funCommand = randomCommand()
            val muteCommand = randomCommand(set = MODERATION_SET)
            val repliedMessage = randomMessage(cid = CID)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand, funCommand))),
                )
                .get()
            controller.performMessageAction(Reply(repliedMessage))
            advanceUntilIdle()

            // When
            controller.toggleCommandsVisibility()
            advanceUntilIdle()

            // Then (legacy: server order preserved, moderation not pushed to the bottom)
            assertEquals(listOf(muteCommand, funCommand), controller.state.value.commandSuggestions)
        }

    @Test
    fun `Given slash moderation command typed in reply mode When sendMessage called Then event is emitted and message is not sent`() =
        runTest {
            // Given
            val muteCommand = randomCommand(name = "mute", set = MODERATION_SET)
            val replyAction = Reply(randomMessage(cid = CID))
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .get()
            controller.performMessageAction(replyAction)
            advanceUntilIdle()
            val message = Message(text = "/mute @alice")

            // When / Then
            controller.events.test {
                controller.sendMessage(message, callback = mock())
                advanceUntilIdle()

                assertEquals(MessageComposerViewEvent.CommandUnavailable(replyAction), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `Given active command When performMessageAction with ThreadReply Then no event is emitted and thread mode applies`() =
        runTest {
            // Given
            val muteCommand = randomCommand(set = MODERATION_SET)
            val parentMessage = randomMessage(cid = CID)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .givenDraftMessageStubs()
                .get()
            controller.selectCommand(muteCommand)
            advanceUntilIdle()

            // When / Then — ThreadReply is compatible with the active command, so the conflict
            // guard must not emit CancelCommandRequired and the thread mode must apply.
            controller.events.test {
                controller.performMessageAction(ThreadReply(parentMessage))
                advanceUntilIdle()

                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(MessageMode.MessageThread(parentMessage), controller.state.value.messageMode)
        }

    @Test
    fun `Given reply mode When selectCommand called with fun_set command Then activeCommand is set`() = runTest {
        // Given
        val funCommand = randomCommand()
        val muteCommand = randomCommand(set = MODERATION_SET)
        val repliedMessage = randomMessage(cid = CID)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(funCommand, muteCommand))),
            )
            .get()
        controller.performMessageAction(Reply(repliedMessage))
        advanceUntilIdle()

        // When
        controller.selectCommand(funCommand)
        advanceUntilIdle()

        // Then
        assertEquals(funCommand, controller.state.value.activeCommand)
    }

    @Test
    fun `Given reply mode When user types slash Then suggestions include all commands`() = runTest {
        // Given
        val funCommand = randomCommand()
        val muteCommand = randomCommand(set = MODERATION_SET)
        val repliedMessage = randomMessage(cid = CID)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(funCommand, muteCommand))),
            )
            .get()
        controller.performMessageAction(Reply(repliedMessage))
        advanceUntilIdle()

        // When
        controller.setMessageInput("/")
        advanceUntilIdle()

        // Then
        assertEquals(listOf(funCommand, muteCommand), controller.state.value.commandSuggestions)
    }

    @Test
    fun `Given reply mode When toggleCommandsVisibility called Then suggestions include all commands`() = runTest {
        // Given
        val funCommand = randomCommand()
        val muteCommand = randomCommand(set = MODERATION_SET)
        val repliedMessage = randomMessage(cid = CID)
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(funCommand, muteCommand))),
            )
            .get()
        controller.performMessageAction(Reply(repliedMessage))
        advanceUntilIdle()

        // When
        controller.toggleCommandsVisibility()
        advanceUntilIdle()

        // Then
        assertEquals(listOf(funCommand, muteCommand), controller.state.value.commandSuggestions)
    }

    @Test
    fun `Given edit mode When toggleCommandsVisibility called Then command suggestions include all commands`() =
        runTest {
            // Given
            val command = randomCommand()
            val editedMessage = randomMessage(cid = CID)
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(command))),
                )
                .get()
            controller.performMessageAction(Edit(editedMessage))
            advanceUntilIdle()

            // When
            controller.toggleCommandsVisibility()
            advanceUntilIdle()

            // Then
            assertEquals(listOf(command), controller.state.value.commandSuggestions)
        }

    @Test
    fun `Given an active command with args When buildNewMessage called Then full command text is used`() = runTest {
        // Given
        val command = randomCommand(name = "giphy")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.selectCommand(command)
        advanceUntilIdle()

        // When
        val message = controller.buildNewMessage("hello world")

        // Then
        assertEquals("/giphy hello world", message.text)
    }

    @Test
    fun `Given an active command with no args When buildNewMessage called Then command name only is used`() = runTest {
        // Given
        val command = randomCommand(name = "giphy")
        val controller = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.selectCommand(command)
        advanceUntilIdle()

        // When
        val message = controller.buildNewMessage("")

        // Then
        assertEquals("/giphy", message.text)
    }

    @Test
    fun `Given nameless mention When user id token present Then mention is kept`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "user1", name = "")
        controller.setMessageInput("Hello @")
        controller.selectMention(user)
        advanceUntilIdle()

        // When
        val message = controller.buildNewMessage(controller.messageInput.value.text)

        // Then
        assertEquals(listOf("user1"), message.mentionedUsersIds)
    }

    @Test
    fun `Given nameless mention When user id token removed Then mention is dropped`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "user1", name = "")
        controller.setMessageInput("Hello @")
        controller.selectMention(user)
        advanceUntilIdle()

        // When (user erases the mention text but a stray "@" remains)
        val message = controller.buildNewMessage("Hello @ world")

        // Then
        assertEquals(emptyList<String>(), message.mentionedUsersIds)
    }

    @Test
    fun `Given mentions of every type When buildNewMessage called Then message carries each mention field`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "u1", name = "Alice")
        val group = UserGroup(id = "g1", name = "platform")
        controller.selectMention(Mention.User(user))
        controller.selectMention(Mention.Channel)
        controller.selectMention(Mention.Here)
        controller.selectMention(Mention.Role("admin"))
        controller.selectMention(Mention.Group(group))

        // When
        val message = controller.buildNewMessage("@Alice @channel @here @admin @platform hi")

        // Then
        assertEquals(listOf("u1"), message.mentionedUsersIds)
        assertTrue(message.mentionedChannel)
        assertTrue(message.mentionedHere)
        assertEquals(listOf("admin"), message.mentionedRoles)
        assertEquals(listOf(group), message.mentionedGroups)
    }

    @Test
    fun `Given mention tokens removed from text When buildNewMessage called Then those mention fields are cleared`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        controller.selectMention(Mention.Channel)
        controller.selectMention(Mention.Here)
        controller.selectMention(Mention.Role("admin"))
        controller.selectMention(Mention.Group(UserGroup(id = "g1", name = "platform")))

        // When — only @here survives in the final text
        val message = controller.buildNewMessage("just @here")

        // Then
        assertFalse(message.mentionedChannel)
        assertTrue(message.mentionedHere)
        assertTrue(message.mentionedRoles.isEmpty())
        assertTrue(message.mentionedGroups.isEmpty())
    }

    @Test
    fun `Given edit mode for message with multiple mentions When one mention is removed Then the others are preserved`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val alice = User(id = "u1", name = "Alice")
        val bob = User(id = "u2", name = "Bob")
        val editedMessage = randomMessage(
            cid = CID,
            text = "Hey @Alice and @Bob",
            mentionedUsers = listOf(alice, bob),
            mentionedChannel = false,
            mentionedHere = false,
        )
        controller.performMessageAction(Edit(editedMessage))

        // When — only @Bob remains in the edited text
        val message = controller.buildNewMessage("Hey there and @Bob")

        // Then
        assertEquals(listOf("u2"), message.mentionedUsersIds)
    }

    @Test
    fun `Given edit mode for message with mentions of every type When text unchanged Then all mentions are preserved`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val user = User(id = "u1", name = "Alice")
        val group = UserGroup(id = "g1", name = "platform")
        val editedMessage = randomMessage(
            cid = CID,
            text = "@Alice @channel @here @admin @platform hi",
            mentionedUsers = listOf(user),
            mentionedChannel = true,
            mentionedHere = true,
            mentionedRoles = listOf("admin"),
            mentionedGroups = listOf(group),
        )
        controller.performMessageAction(Edit(editedMessage))

        // When
        val message = controller.buildNewMessage("@Alice @channel @here @admin @platform hi")

        // Then
        assertEquals(listOf("u1"), message.mentionedUsersIds)
        assertTrue(message.mentionedChannel)
        assertTrue(message.mentionedHere)
        assertEquals(listOf("admin"), message.mentionedRoles)
        assertEquals(listOf(group), message.mentionedGroups)
    }

    @Test
    fun `Given edit mode mentions When edit dismissed Then mentions do not leak into next message`() = runTest {
        // Given
        val controller = Fixture()
            .givenAppSettings(mock())
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val alice = User(id = "u1", name = "Alice")
        val editedMessage = randomMessage(
            cid = CID,
            text = "Hey @Alice",
            mentionedUsers = listOf(alice),
            mentionedChannel = false,
            mentionedHere = false,
        )
        controller.performMessageAction(Edit(editedMessage))

        // When
        controller.dismissMessageActions()
        val message = controller.buildNewMessage("Hey @Alice")

        // Then — the dismissed edit must not carry mentions into a fresh message
        assertTrue(message.mentionedUsersIds.isEmpty())
    }

    @Test
    fun `Given an active command When clearData called Then activeCommand is null`() = runTest {
        // Given
        val command = randomCommand()
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(command))),
            )
            .get()
        controller.selectCommand(command)
        advanceUntilIdle()

        // When
        controller.clearData()
        advanceUntilIdle()

        // Then
        assertNull(controller.state.value.activeCommand)
    }

    @Test
    fun `Given draft with command and args When controller initializes Then activeCommand is restored and args populate the input`() =
        runTest {
            // Given
            val giphyCommand = randomCommand(name = "giphy")
            val draft = DraftMessage(
                cid = CID,
                text = "",
                command = "giphy",
                args = "cat",
            )
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(giphyCommand))),
                )
                .givenDraftMessageStubs()
                .get()
            advanceUntilIdle()

            // Then
            assertEquals(giphyCommand, controller.state.value.activeCommand)
            assertEquals("cat", controller.state.value.inputValue)
        }

    @Test
    fun `Given draft with unknown command When controller initializes Then command is not restored and text is preserved`() =
        runTest {
            // Given
            val draft = DraftMessage(
                cid = CID,
                text = "fallback",
                command = "ban",
                args = null,
            )
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(randomCommand(name = "giphy")))),
                )
                .givenDraftMessageStubs()
                .get()
            advanceUntilIdle()

            // Then
            assertNull(controller.state.value.activeCommand)
            assertEquals("fallback", controller.state.value.inputValue)
        }

    @Test
    fun `Given draft with moderation command and reply When controller initializes Then command is silently skipped`() =
        runTest {
            // Given
            val muteCommand = randomCommand(name = "mute", set = MODERATION_SET)
            val repliedMessage = randomMessage(cid = CID)
            val draft = DraftMessage(
                cid = CID,
                text = "",
                command = "mute",
                args = "@alice",
                replyMessage = repliedMessage,
            )
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .givenDraftMessageStubs()
                .get()

            // When / Then — collect events, expect none for the draft restore
            controller.events.test {
                advanceUntilIdle()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(controller.state.value.activeCommand)
            assertEquals(Reply(repliedMessage), controller.state.value.action)
        }

    @Test
    fun `Given activeCommandEnabled false When controller initializes with command draft Then command is ignored`() =
        runTest {
            // Given
            val draft = DraftMessage(
                cid = CID,
                text = "fallback text",
                command = "giphy",
                args = "cat",
            )
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(randomCommand(name = "giphy")))),
                )
                .givenDraftMessageStubs()
                .get()
            advanceUntilIdle()

            // Then — legacy mode reads `text`, ignores command/args
            assertNull(controller.state.value.activeCommand)
            assertEquals("fallback text", controller.state.value.inputValue)
        }

    @Test
    fun `Given activeCommand and empty input When mode changes Then draft is saved with command and empty text`() =
        runTest {
            // Given
            val giphyCommand = randomCommand(name = "giphy")
            val parentMessage = randomMessage(cid = CID)
            val fixture = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(giphyCommand))),
                )
                .givenDraftMessageStubs()
            val controller = fixture.get()
            controller.selectCommand(giphyCommand)
            advanceUntilIdle()

            // When — mode change triggers saveDraftMessage on the previous (Normal) mode
            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            advanceUntilIdle()

            // Then — chatClient.createDraftMessage was called with command set and text empty
            val captor = argumentCaptor<DraftMessage>()
            verify(fixture.chatClient).createDraftMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), captor.capture())
            val saved = captor.firstValue
            assertEquals("giphy", saved.command)
            assertEquals("", saved.text)
            assertEquals("", saved.args)
        }

    @Test
    fun `Given active command in normal mode When switching to thread Then leftover command does not block reply restore`() =
        runTest {
            // Given — Normal mode has a moderation command active. Thread draft has a reply pending.
            val muteCommand = randomCommand(name = "mute", set = MODERATION_SET)
            val parentMessage = randomMessage(cid = CID)
            val repliedInThread = randomMessage(cid = CID)
            val threadDraft = DraftMessage(
                cid = CID,
                parentId = parentMessage.id,
                text = "thread draft",
                replyMessage = repliedInThread,
            )
            val controller = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(threadDrafts = mapOf(parentMessage.id to threadDraft))
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(muteCommand))),
                )
                .givenDraftMessageStubs()
                .get()
            controller.selectCommand(muteCommand)
            advanceUntilIdle()
            assertEquals(muteCommand, controller.state.value.activeCommand)

            // When
            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            advanceUntilIdle()

            // Then — the new mode's reply action applies; the leftover mute command is gone.
            assertNull(controller.state.value.activeCommand)
            assertEquals(Reply(repliedInThread), controller.state.value.action)
        }

    @Test
    fun `Given a parentMessageId When created Then it starts in that thread and loads the thread draft`() = runTest {
        // Opening directly for a thread must show the final thread state from the first frame (no
        // jump during the opening transition) and load the thread draft, not the channel one.
        val parentMessage = randomMessage(cid = CID)
        val threadDraft = DraftMessage(cid = CID, parentId = parentMessage.id, text = "thread draft")
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState(
                channelDrafts = mapOf(CID to DraftMessage(cid = CID, text = "channel draft")),
                threadDrafts = mapOf(parentMessage.id to threadDraft),
            )
            .givenChannelState()
            .givenDraftMessageStubs()
            .get(parentMessageId = parentMessage.id)
        advanceUntilIdle()

        val mode = controller.state.value.messageMode
        assertTrue(mode is MessageMode.MessageThread)
        assertEquals(parentMessage.id, (mode as MessageMode.MessageThread).parentMessage.id)
        assertEquals("thread draft", controller.state.value.inputValue)
    }

    @Test
    fun `Given the input is empty When a draft arrives Then the draft is shown`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .get()
        advanceUntilIdle()

        channelDrafts.value = mapOf(CID to DraftMessage(id = "draft", cid = CID, text = "draft text"))
        advanceUntilIdle()

        assertEquals("draft text", controller.state.value.inputValue)
    }

    @Test
    fun `Given the user is typing When a draft arrives Then the input is kept`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .get()
        advanceUntilIdle()
        controller.setMessageInput("typed text")

        channelDrafts.value = mapOf(CID to DraftMessage(id = "draft", cid = CID, text = "draft text"))
        advanceUntilIdle()

        assertEquals("typed text", controller.state.value.inputValue)
    }

    @Test
    fun `Given a shown draft was cleared When a new draft arrives Then the new draft is shown`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf(CID to DraftMessage(id = "first", cid = CID, text = "first draft")))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .givenDraftMessageStubs()
            .get()
        advanceUntilIdle()
        controller.clearData()
        channelDrafts.value = mapOf()
        advanceUntilIdle()

        channelDrafts.value = mapOf(CID to DraftMessage(id = "second", cid = CID, text = "second draft"))
        advanceUntilIdle()

        assertEquals("second draft", controller.state.value.inputValue)
    }

    @Test
    fun `Given a shown draft was cleared When another channel draft changes Then the typed input is kept`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf(CID to DraftMessage(id = "first", cid = CID, text = "first draft")))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .givenDraftMessageStubs()
            .get()
        advanceUntilIdle()
        controller.clearData()
        channelDrafts.value = mapOf()
        advanceUntilIdle()
        controller.setMessageInput("typed text")

        channelDrafts.value = mapOf("messaging:other" to DraftMessage(id = "other", cid = "messaging:other", text = "x"))
        advanceUntilIdle()

        assertEquals("typed text", controller.state.value.inputValue)
    }

    @Test
    fun `Given the user picked a reply When a draft arrives Then the reply and empty input are kept`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .get()
        advanceUntilIdle()
        val reply = Reply(randomMessage(cid = CID))
        controller.performMessageAction(reply)

        channelDrafts.value = mapOf(CID to DraftMessage(id = "draft", cid = CID, text = "draft text"))
        advanceUntilIdle()

        assertEquals("", controller.state.value.inputValue)
        assertEquals(setOf(reply), controller.messageActions.value)
    }

    @Test
    fun `Given a draft that never reached the input When the composer closes empty Then the draft is not deleted`() =
        runTest {
            val channelDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenDraftFlows(channelDrafts = channelDrafts)
                .givenChannelState()
                .givenDraftMessageStubs()
                .givenStopTyping()
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("typed text")
            channelDrafts.value = mapOf(CID to DraftMessage(id = "draft", cid = CID, text = "draft text"))
            advanceUntilIdle()
            controller.setMessageInput("")

            controller.onCleared()
            advanceUntilIdle()

            verify(fixture.chatClient, never()).deleteDraftMessages(any(), any(), any())
        }

    @Test
    fun `Given a shown draft When the user empties the input and the composer closes Then the draft is deleted`() =
        runTest {
            val draftMessage = DraftMessage(id = "draft", cid = CID, text = "draft text")
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenDraftFlows(channelDrafts = MutableStateFlow(mapOf(CID to draftMessage)))
                .givenChannelState()
                .givenDraftMessageStubs()
                .givenStopTyping()
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("")

            controller.onCleared()
            advanceUntilIdle()

            verify(fixture.chatClient).deleteDraftMessages(CHANNEL_TYPE, CHANNEL_ID, draftMessage)
        }

    @Test
    fun `Given a shown draft When it is deleted elsewhere Then the input is cleared`() = runTest {
        val channelDrafts = MutableStateFlow(mapOf(CID to DraftMessage(id = "draft", cid = CID, text = "draft text")))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(channelDrafts = channelDrafts)
            .givenChannelState()
            .givenDraftMessageStubs()
            .get()
        advanceUntilIdle()

        channelDrafts.value = mapOf()
        advanceUntilIdle()

        assertEquals("", controller.state.value.inputValue)
    }

    @Test
    fun `Given a thread with an empty input When a thread draft arrives Then the draft is shown`() = runTest {
        val parentMessage = randomMessage(cid = CID)
        val threadDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(threadDrafts = threadDrafts)
            .givenChannelState()
            .get(parentMessageId = parentMessage.id)
        advanceUntilIdle()

        threadDrafts.value = mapOf(
            parentMessage.id to DraftMessage(id = "draft", cid = CID, text = "thread draft", parentId = parentMessage.id),
        )
        advanceUntilIdle()

        assertEquals("thread draft", controller.state.value.inputValue)
    }

    @Test
    fun `Given a shown thread draft When it is deleted elsewhere Then the input is cleared`() = runTest {
        val parentMessage = randomMessage(cid = CID)
        val threadDraft = DraftMessage(id = "draft", cid = CID, text = "thread draft", parentId = parentMessage.id)
        val threadDrafts = MutableStateFlow(mapOf(parentMessage.id to threadDraft))
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenDraftFlows(threadDrafts = threadDrafts)
            .givenChannelState()
            .givenDraftMessageStubs()
            .get(parentMessageId = parentMessage.id)
        advanceUntilIdle()

        threadDrafts.value = mapOf()
        advanceUntilIdle()

        assertEquals("", controller.state.value.inputValue)
    }

    @Test
    fun `Given a stubbed thread When the loaded parent arrives Then the full message replaces the stub`() = runTest {
        // The composer starts with an id-only parent stub; when the list provides the fully loaded
        // parent it must replace the stub so state exposes the real message, not the placeholder.
        val parentMessage = randomMessage(cid = CID, text = "parent text")
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .givenDraftMessageStubs()
            .get(parentMessageId = parentMessage.id)
        advanceUntilIdle()

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        advanceUntilIdle()

        val mode = controller.state.value.messageMode
        assertTrue(mode is MessageMode.MessageThread)
        assertEquals(parentMessage, (mode as MessageMode.MessageThread).parentMessage)
    }

    @Test
    fun `Given activeCommandEnabled false When draft is saved Then command and args are not persisted`() = runTest {
        // Given — legacy mode with a command active in state (legacy keeps slash inside text).
        val giphyCommand = randomCommand(name = "giphy")
        val parentMessage = randomMessage(cid = CID)
        val fixture = Fixture()
            .givenConfig(MessageComposerController.Config(activeCommandEnabled = false))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState(
                configState = MutableStateFlow(Config(commands = listOf(giphyCommand))),
            )
            .givenDraftMessageStubs()
        val controller = fixture.get()
        controller.selectCommand(giphyCommand)
        controller.setMessageInput("/giphy cat")
        advanceUntilIdle()

        // When
        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        advanceUntilIdle()

        // Then — wire format stays clean: text holds the legacy form, command/args stay null.
        val captor = argumentCaptor<DraftMessage>()
        verify(fixture.chatClient).createDraftMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), captor.capture())
        val saved = captor.firstValue
        assertEquals("/giphy cat", saved.text)
        assertNull(saved.command)
        assertNull(saved.args)
    }

    @Test
    fun `Given activeCommand and typed args When mode changes Then draft is saved with text and args populated`() =
        runTest {
            // Given
            val giphyCommand = randomCommand(name = "giphy")
            val parentMessage = randomMessage(cid = CID)
            val fixture = Fixture()
                .givenConfig(MessageComposerController.Config(activeCommandEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState(
                    configState = MutableStateFlow(Config(commands = listOf(giphyCommand))),
                )
                .givenDraftMessageStubs()
            val controller = fixture.get()
            controller.selectCommand(giphyCommand)
            controller.setMessageInput("Test")
            advanceUntilIdle()

            // When
            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            advanceUntilIdle()

            // Then — text is populated (so channel-list previews render the user's input) and args
            // mirrors it for cross-SDK readers that distinguish them.
            val captor = argumentCaptor<DraftMessage>()
            verify(fixture.chatClient).createDraftMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), captor.capture())
            val saved = captor.firstValue
            assertEquals("giphy", saved.command)
            assertEquals("Test", saved.text)
            assertEquals("Test", saved.args)
        }

    @Test
    fun `Given normal mode When sendMessage called Then chatClient sendMessage is invoked with correct message`() = runTest {
        // Given
        val currentUser = User("uid1")
        val sentMessage = randomMessage(cid = CID, text = "Hello World")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        val message = Message(cid = CID, text = "Hello World")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        val capturedMessage = messageCaptor.firstValue
        assertEquals("Hello World", capturedMessage.text)
        assertEquals(CID, capturedMessage.cid)
        assertFalse(capturedMessage.showInChannel)
        assertTrue(capturedMessage.skipEnrichUrl)
    }

    @Test
    fun `Given markMessagesPending disabled When sent message is confirmed Then markMessageRead is invoked`() =
        runTest {
            val currentUser = User("uid1")
            val echo = randomMessage(cid = CID, type = MessageType.REGULAR, syncStatus = SyncStatus.COMPLETED)
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(currentUser)
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(echo)
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient).markMessageRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID), eq(echo.id))
        }

    @Test
    fun `Given markMessagesPending enabled When sent message is confirmed Then markMessageRead is not invoked`() =
        runTest {
            val currentUser = User("uid1")
            val echo = randomMessage(cid = CID, type = MessageType.REGULAR, syncStatus = SyncStatus.COMPLETED)
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(currentUser)
                .givenGlobalState()
                .givenChannelState(configState = MutableStateFlow(Config(markMessagesPending = true)))
                .givenSendMessage(echo)
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient, never()).markMessageRead(any(), any(), any())
        }

    @Test
    fun `Given markMessagesPending disabled When send returns a rejected error echo Then markMessageRead is not invoked`() =
        runTest {
            // A send into a frozen channel returns 201 with a type "error" echo the server never persists.
            val currentUser = User("uid1")
            val echo = randomMessage(cid = CID, type = MessageType.ERROR, syncStatus = SyncStatus.COMPLETED)
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(currentUser)
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(echo)
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient, never()).markMessageRead(any(), any(), any())
        }

    @Test
    fun `Given normal mode When sendMessage called Then data is cleared`() = runTest {
        // Given
        val currentUser = User("uid1")
        val sentMessage = randomMessage(cid = CID, text = "Hello World")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        controller.setMessageInput("Hello World")
        controller.addAttachments(listOf(randomAttachment()))

        val message = Message(cid = CID, text = "Hello World")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        assertEquals("", controller.messageInput.value.text)
        assertEquals(emptyList<Any>(), controller.state.value.attachments)
    }

    @Test
    fun `Given thread mode with alsoSendToChannel true When sendMessage called Then showInChannel is true`() = runTest {
        // Given
        val currentUser = User("uid1")
        val parentMessage = randomMessage(id = "parent-id", cid = CID)
        val sentMessage = randomMessage(cid = CID, text = "Thread reply")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        controller.setAlsoSendToChannel(true)

        val message = Message(cid = CID, text = "Thread reply", parentId = "parent-id")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        val capturedMessage = messageCaptor.firstValue
        assertTrue(capturedMessage.showInChannel)
        assertEquals("Thread reply", capturedMessage.text)
    }

    @Test
    fun `Given thread mode with alsoSendToChannel false When sendMessage called Then showInChannel is false`() = runTest {
        // Given
        val currentUser = User("uid1")
        val parentMessage = randomMessage(id = "parent-id", cid = CID)
        val sentMessage = randomMessage(cid = CID, text = "Thread reply")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        controller.setAlsoSendToChannel(false)

        val message = Message(cid = CID, text = "Thread reply", parentId = "parent-id")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        val capturedMessage = messageCaptor.firstValue
        assertFalse(capturedMessage.showInChannel)
        assertEquals("Thread reply", capturedMessage.text)
    }

    @Test
    fun `Given thread mode with alsoSendToChannel true When clearData called Then alsoSendToChannel remains true`() =
        runTest {
            // Given
            val parentMessage = randomMessage()
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
            val controller = fixture.get()

            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            controller.setAlsoSendToChannel(true)

            // When
            controller.clearData()
            advanceUntilIdle()

            // Then
            assertTrue(controller.state.value.alsoSendToChannel)
        }

    @Test
    fun `Given normal mode with alsoSendToChannel true When clearData called Then alsoSendToChannel is false`() =
        runTest {
            // Given
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
            val controller = fixture.get()
            controller.setAlsoSendToChannel(true)

            // When
            controller.clearData()
            advanceUntilIdle()

            // Then
            assertFalse(controller.state.value.alsoSendToChannel)
        }

    @Test
    fun `Given the edit window has passed When Edit is picked Then the event is emitted and edit mode is not entered`() =
        runTest {
            // Given
            val currentUser = User("uid1")
            val message = randomMessage(
                cid = CID,
                user = currentUser,
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.COMPLETED,
                createdAt = Date(System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)),
                moderation = null,
                moderationDetails = null,
            )
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(currentUser)
                .givenCurrentUser(currentUser)
                .givenGlobalState()
                .givenChannelState(
                    channelDataState = MutableStateFlow(
                        ChannelData(
                            id = CHANNEL_ID,
                            type = CHANNEL_TYPE,
                            ownCapabilities = setOf(ChannelCapabilities.UPDATE_OWN_MESSAGE),
                        ),
                    ),
                    configState = MutableStateFlow(Config(messageEditWindow = 60)),
                )
                .givenScheduledMessages(MutableStateFlow(emptyList()))
                .get()
            advanceUntilIdle()

            controller.events.test {
                // When
                controller.performMessageAction(Edit(message))

                // Then
                assertEquals(MessageComposerViewEvent.MessageEditWindowExpired(message), awaitItem())
                assertNull(controller.state.value.action)
                assertEquals("", controller.state.value.inputValue)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `Given a scheduled message past the edit window When Edit is picked Then edit mode is entered`() = runTest {
        // Given
        val currentUser = User("uid1")
        val scheduledAt = Date(System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1))
        val message = randomMessage(
            cid = CID,
            user = currentUser,
            type = MessageType.REGULAR,
            syncStatus = SyncStatus.COMPLETED,
            createdAt = scheduledAt,
            moderation = null,
            moderationDetails = null,
        )
        val scheduled = randomScheduledMessage(
            id = message.id,
            cid = CID,
            message = message,
            scheduledAt = scheduledAt,
            status = ScheduledMessageStatus.Failed,
        )
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenCurrentUser(currentUser)
            .givenGlobalState()
            .givenChannelState(
                channelDataState = MutableStateFlow(
                    ChannelData(
                        id = CHANNEL_ID,
                        type = CHANNEL_TYPE,
                        ownCapabilities = setOf(ChannelCapabilities.UPDATE_OWN_MESSAGE),
                    ),
                ),
                configState = MutableStateFlow(Config(messageEditWindow = 60)),
            )
            .givenScheduledMessages(MutableStateFlow(listOf(scheduled)))
            .get()
        advanceUntilIdle()

        // When
        controller.performMessageAction(Edit(message))

        // Then
        assertEquals(Edit(message), controller.state.value.action)
        assertEquals(message.text, controller.state.value.inputValue)
    }

    @Test
    fun `Given an edit the server refuses after the edit window When it is sent Then the event is emitted`() = runTest {
        // Given
        val currentUser = User("uid1")
        val originalMessage = randomMessage(id = "msg-id", cid = CID, text = "Original text", user = currentUser)
        val windowExpired = Error.NetworkError(message = "expired", serverErrorCode = 142, statusCode = 403)
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
        whenever(fixture.chatClient.editMessage(any(), any(), any())) doReturn windowExpired.asCall()
        val controller = fixture.get()
        controller.performMessageAction(Edit(originalMessage))
        val callback: Call.Callback<Message> = mock()

        controller.events.test {
            // When
            controller.sendMessage(originalMessage.copy(text = "Updated text"), callback)
            advanceUntilIdle()

            // Then
            val event = awaitItem()
            assertTrue(event is MessageComposerViewEvent.MessageEditWindowExpired)
            assertEquals(originalMessage.id, (event as MessageComposerViewEvent.MessageEditWindowExpired).message.id)
            verify(callback).onResult(Result.Failure(windowExpired))
            assertNull(controller.state.value.action)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given edit mode with text changes When sendMessage called Then editMessage is invoked`() = runTest {
        // Given
        val currentUser = User("uid1")
        val originalMessage = randomMessage(
            id = "msg-id",
            cid = CID,
            text = "Original text",
            user = currentUser,
        )
        val updatedMessage = originalMessage.copy(text = "Updated text")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenEditMessage(updatedMessage)
        val controller = fixture.get()

        // Enter edit mode
        controller.performMessageAction(Edit(originalMessage))

        val message = originalMessage.copy(text = "Updated text")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        verify(fixture.chatClient).editMessage(
            eq("messaging"),
            eq("123"),
            any(),
        )
        verify(fixture.chatClient, never()).sendMessage(any(), any(), any(), any())
    }

    @Test
    fun `Given edit mode with no text changes When sendMessage called Then no API call is made and data is cleared`() = runTest {
        // Given
        val currentUser = User("uid1")
        val originalMessage = randomMessage(
            id = "msg-id",
            cid = CID,
            text = "Same text",
            user = currentUser,
        )
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState()
        val controller = fixture.get()

        // Enter edit mode
        controller.performMessageAction(Edit(originalMessage))

        // Send message with same text
        val message = originalMessage.copy(text = "Same text")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then - no API calls should be made
        verify(fixture.chatClient, never()).editMessage(any(), any(), any())
        verify(fixture.chatClient, never()).sendMessage(any(), any(), any(), any())
        // And data should be cleared
        assertEquals("", controller.messageInput.value.text)
        assertEquals(emptyList<Any>(), controller.state.value.attachments)
    }

    @Test
    fun `Given moderation error message When sendMessage called Then old message is deleted and new one is sent`() = runTest {
        // Given
        val currentUser = User("uid1")
        val moderationErrorMessage = randomMessage(
            id = "moderated-msg-id",
            cid = CID,
            text = "Bad content",
            user = currentUser,
            type = MessageType.ERROR,
            syncStatus = SyncStatus.FAILED_PERMANENTLY,
        ).copy(
            moderationDetails = MessageModerationDetails(
                originalText = "Bad content",
                action = MessageModerationAction.bounce,
                errorMsg = "Content moderation error",
            ),
        )
        val newMessage = Message(cid = CID, text = "Fixed content")
        val sentMessage = randomMessage(cid = CID, text = "Fixed content")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenCurrentUser(currentUser)
            .givenGlobalState()
            .givenChannelState()
            .givenDeleteMessage(moderationErrorMessage)
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        // Enter edit mode with moderation error message
        controller.performMessageAction(Edit(moderationErrorMessage))

        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(newMessage, callback)
        advanceUntilIdle()

        // Then
        verify(fixture.chatClient).deleteMessage(eq("moderated-msg-id"), eq(true))
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        assertEquals("Fixed content", messageCaptor.firstValue.text)
    }

    @Test
    fun `Given endOfNewerMessages is true When sendMessage called Then loadNewestMessages is not called`() = runTest {
        // Given
        val currentUser = User("uid1")
        val sentMessage = randomMessage(cid = CID, text = "Hello")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState(endOfNewerMessagesState = MutableStateFlow(true))
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        val message = Message(cid = CID, text = "Hello")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        verify(fixture.chatClient, never()).inheritScope(any())
    }

    @Test
    fun `Given thread mode and endOfNewerMessages is false When sendMessage called Then loadNewestMessages is not called`() = runTest {
        // Given
        val currentUser = User("uid1")
        val parentMessage = randomMessage(id = "parent-id", cid = CID)
        val sentMessage = randomMessage(cid = CID, text = "Thread reply")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState(endOfNewerMessagesState = MutableStateFlow(false))
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))

        val message = Message(cid = CID, text = "Thread reply", parentId = "parent-id")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        verify(fixture.chatClient, never()).inheritScope(any())
    }

    @Test
    fun `Given a jump page without the newest replies When sendMessage called in the thread Then they are loaded`() =
        runTest {
            val fixture = givenThreadFixture()
            val controller = fixture.get()
            controller.setMessageMode(threadMode(isJumpPage = true, endOfNewerMessages = false))

            controller.sendMessage(Message(cid = CID, text = "Thread reply", parentId = "parent-id"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient).getReplies("parent-id", 30)
        }

    @Test
    fun `Given a jump page with the newest replies When sendMessage called in the thread Then no replies are loaded`() =
        runTest {
            val fixture = givenThreadFixture()
            val controller = fixture.get()
            controller.setMessageMode(threadMode(isJumpPage = true, endOfNewerMessages = true))

            controller.sendMessage(Message(cid = CID, text = "Thread reply", parentId = "parent-id"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient, never()).getReplies(any(), any())
        }

    @Test
    fun `Given no jump page and replies left to load When sendMessage called in the thread Then no replies are loaded`() =
        runTest {
            val fixture = givenThreadFixture()
            val controller = fixture.get()
            controller.setMessageMode(threadMode(isJumpPage = false, endOfNewerMessages = false))

            controller.sendMessage(Message(cid = CID, text = "Thread reply", parentId = "parent-id"), mock())
            advanceUntilIdle()

            verify(fixture.chatClient, never()).getReplies(any(), any())
        }

    @Test
    fun `Given a draft with attachments When the controller initializes Then they are shown in the composer`() =
        runTest {
            val attachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, text = "draft text", attachments = listOf(attachment))
            val controller = draftFixture(channelDrafts = mapOf(CID to draft)).get()
            advanceUntilIdle()

            assertEquals("draft text", controller.messageInput.value.text)
            assertEquals(listOf(attachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with two images without names When the controller initializes Then both are shown`() =
        runTest {
            val first = Attachment(type = "image", imageUrl = "https://cdn.getstream.io/first.jpg")
            val second = Attachment(type = "image", imageUrl = "https://cdn.getstream.io/second.jpg")
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(first, second))
            val controller = draftFixture(channelDrafts = mapOf(CID to draft)).get()
            advanceUntilIdle()

            assertEquals(listOf(first, second), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with the same image twice When the user removes one Then the draft keeps the other`() =
        runTest {
            val image = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(image, image))
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            assertEquals(listOf(image, image), controller.state.value.attachments)

            controller.removeAttachment(image)
            controller.onCleared()
            advanceUntilIdle()

            assertEquals(listOf(image), fixture.savedDraft().attachments)
        }

    @Test
    fun `Given an uploaded attachment restored from the session When the draft is saved Then it is not saved`() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val appAttachment = remoteAttachment()
            ComposerSessionRepository(savedStateHandle).save(selectedAttachments = listOf(appAttachment), editMode = null)
            val draft = DraftMessage(id = "draft", cid = CID, text = "draft text")
            val fixture = Fixture(savedStateHandle = savedStateHandle)
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState()
                .givenDraftMessageStubs()
                .givenStopTyping()
            val controller = fixture.get()
            advanceUntilIdle()
            assertEquals(listOf(appAttachment.imageUrl), controller.state.value.attachments.map(Attachment::imageUrl))

            controller.onCleared()
            advanceUntilIdle()

            assertTrue(fixture.savedDraft().attachments.isEmpty())
        }

    @Test
    fun `Given a draft with a link preview When the controller initializes Then the link preview is not shown`() =
        runTest {
            val attachment = remoteAttachment()
            val linkPreview = Attachment(ogUrl = "https://getstream.io", titleLink = "https://getstream.io")
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(attachment, linkPreview))
            val controller = draftFixture(channelDrafts = mapOf(CID to draft)).get()
            advanceUntilIdle()

            assertEquals(listOf(attachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with attachments When the user picks a file and the composer closes Then only uploaded ones are saved`() =
        runTest {
            val attachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, text = "draft text", attachments = listOf(attachment))
            val picked = Attachment(type = "image", name = "picked.jpg", extraData = mapOf(EXTRA_SOURCE_URI to "uri:picked"))
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("edited")
            controller.addAttachments(listOf(picked))

            controller.onCleared()
            advanceUntilIdle()

            val saved = fixture.savedDraft()
            assertEquals("edited", saved.text)
            assertEquals(listOf(attachment), saved.attachments)
        }

    @Test
    fun `Given a draft with only attachments When the composer closes Then the draft keeps them`() = runTest {
        val attachment = remoteAttachment()
        val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(attachment))
        val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
        val controller = fixture.get()
        advanceUntilIdle()

        controller.onCleared()
        advanceUntilIdle()

        assertEquals(listOf(attachment), fixture.savedDraft().attachments)
        verify(fixture.chatClient, never()).deleteDraftMessages(any(), any(), any())
    }

    @Test
    fun `Given a draft with attachments When the user removes one Then the draft is saved without it`() = runTest {
        val removed = remoteAttachment()
        val kept = remoteAttachment()
        val draft = DraftMessage(id = "draft", cid = CID, text = "draft text", attachments = listOf(removed, kept))
        val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
        val controller = fixture.get()
        advanceUntilIdle()

        controller.removeAttachment(removed)
        controller.onCleared()
        advanceUntilIdle()

        assertEquals(listOf(kept), fixture.savedDraft().attachments)
    }

    @Test
    fun `Given a draft with only attachments When the user removes them all Then the draft is deleted`() = runTest {
        val attachment = remoteAttachment()
        val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(attachment))
        val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
        val controller = fixture.get()
        advanceUntilIdle()

        controller.removeAttachment(attachment)
        controller.onCleared()
        advanceUntilIdle()

        verify(fixture.chatClient).deleteDraftMessages(CHANNEL_TYPE, CHANNEL_ID, draft)
        verify(fixture.chatClient, never()).createDraftMessage(any(), any(), any())
    }

    @Test
    fun `Given drafts with attachments When the mode changes Then the new draft's attachments replace them and picked files stay`() =
        runTest {
            val parentMessage = randomMessage(cid = CID)
            val channelAttachment = remoteAttachment()
            val threadAttachment = remoteAttachment()
            val picked = Attachment(type = "image", name = "picked.jpg", extraData = mapOf(EXTRA_SOURCE_URI to "uri:picked"))
            val channelDraft = DraftMessage(id = "channel", cid = CID, attachments = listOf(channelAttachment))
            val threadDraft = DraftMessage(
                id = "thread",
                cid = CID,
                parentId = parentMessage.id,
                attachments = listOf(threadAttachment),
            )
            val controller = draftFixture(
                channelDrafts = mapOf(CID to channelDraft),
                threadDrafts = mapOf(parentMessage.id to threadDraft),
            ).get()
            advanceUntilIdle()
            controller.addAttachments(listOf(picked))

            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            advanceUntilIdle()

            assertEquals(listOf(picked, threadAttachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with attachments When a command is selected and cancelled Then the attachments come back`() =
        runTest {
            val giphyCommand = randomCommand(name = "giphy")
            val attachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(attachment))
            val controller = draftFixture(
                channelDrafts = mapOf(CID to draft),
                config = MessageComposerController.Config(activeCommandEnabled = true),
                commands = listOf(giphyCommand),
            ).get()
            advanceUntilIdle()

            controller.selectCommand(giphyCommand)
            assertTrue(controller.state.value.attachments.isEmpty())
            controller.clearActiveCommand()

            assertEquals(listOf(attachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with attachments When a message is edited Then they are left out of the edit until it ends`() =
        runTest {
            val draftAttachment = remoteAttachment()
            val editAttachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(draftAttachment))
            val controller = draftFixture(channelDrafts = mapOf(CID to draft)).get()
            advanceUntilIdle()

            controller.performMessageAction(
                Edit(Message(id = "edited", cid = CID, text = "edited", attachments = mutableListOf(editAttachment))),
            )
            val edited = controller.buildNewMessage("edited again", controller.state.value.attachments)
            controller.dismissMessageActions()

            assertEquals(listOf(editAttachment), edited.attachments)
            assertEquals(listOf(draftAttachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with attachments When an app attachment is added during an edit Then the edit includes it`() =
        runTest {
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(remoteAttachment()))
            val appAttachment = remoteAttachment()
            val controller = draftFixture(channelDrafts = mapOf(CID to draft)).get()
            advanceUntilIdle()
            controller.performMessageAction(Edit(Message(id = "edited", cid = CID, text = "edited")))

            controller.addAttachments(listOf(appAttachment))

            assertEquals(listOf(appAttachment), controller.state.value.attachments)
        }

    @Test
    fun `Given a draft with attachments and an app attachment When the session is saved Then the app attachment is kept`() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val appAttachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(remoteAttachment()))
            val controller = Fixture(savedStateHandle = savedStateHandle)
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState()
                .get()
            advanceUntilIdle()

            controller.addAttachments(listOf(appAttachment))
            advanceUntilIdle()

            val restored = ComposerSessionRepository(savedStateHandle).restoreSelectedAttachments()
            assertEquals(listOf(appAttachment.imageUrl), restored.map(Attachment::imageUrl))
        }

    @Test
    fun `Given a draft with attachments and a picked file When the session is saved Then only the picked file is kept`() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val picked = Attachment(type = "image", name = "picked.jpg", extraData = mapOf(EXTRA_SOURCE_URI to "uri:picked"))
            val draft = DraftMessage(id = "draft", cid = CID, attachments = listOf(remoteAttachment()))
            val controller = Fixture(savedStateHandle = savedStateHandle)
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState(channelDrafts = mapOf(CID to draft))
                .givenChannelState()
                .get()
            advanceUntilIdle()

            controller.addAttachments(listOf(picked))
            advanceUntilIdle()

            val restored = ComposerSessionRepository(savedStateHandle).restoreSelectedAttachments()
            assertEquals(listOf("uri:picked"), restored.map { it.extraData[EXTRA_SOURCE_URI] })
        }

    @Test
    fun `Given a draft with mentioned users not loaded in the channel When the message is built Then they are mentioned`() =
        runTest {
            val user = randomUser(name = "Jane")
            val draft = DraftMessage(
                id = "draft",
                cid = CID,
                text = "hi @Jane",
                mentionedUsersIds = listOf(user.id),
                mentionedUsers = listOf(user),
            )
            val controller = draftFixture(channelDrafts = mapOf(CID to draft), members = listOf(Member(user = randomUser())))
                .get()
            advanceUntilIdle()

            assertEquals(setOf(Mention.User(user)), controller.state.value.selectedMentions)
            assertEquals(listOf(user.id), controller.buildNewMessage(controller.messageInput.value.text).mentionedUsersIds)
        }

    @Test
    fun `Given a selected mention When the composer closes Then the draft keeps the mentioned user`() = runTest {
        val user = randomUser(name = "Jane")
        val fixture = draftFixture()
        val controller = fixture.get()
        advanceUntilIdle()
        controller.setMessageInput("hi @")
        controller.selectMention(user)

        controller.onCleared()
        advanceUntilIdle()

        val saved = fixture.savedDraft()
        assertEquals(listOf(user.id), saved.mentionedUsersIds)
        assertEquals(listOf(user), saved.mentionedUsers)
    }

    @Test
    fun `Given a draft mention removed from the text When the composer closes Then the draft has no mentioned user`() =
        runTest {
            val user = randomUser(name = "Jane")
            val draft = DraftMessage(
                id = "draft",
                cid = CID,
                text = "hi @Jane",
                mentionedUsersIds = listOf(user.id),
                mentionedUsers = listOf(user),
            )
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("hi")

            controller.onCleared()
            advanceUntilIdle()

            val saved = fixture.savedDraft()
            assertTrue(saved.mentionedUsersIds.isEmpty())
            assertTrue(saved.mentionedUsers.isEmpty())
        }

    @Test
    fun `Given drafts in the channel and the thread When the mode changes Then the thread mentions are restored and the channel draft keeps its mentions`() = runTest {
        val parentMessage = randomMessage(cid = CID)
        val channelUser = randomUser(name = "Jane")
        val threadUser = randomUser(name = "John")
        val channelAttachment = remoteAttachment()
        val channelDraft = DraftMessage(
            id = "channel",
            cid = CID,
            text = "hi @Jane",
            attachments = listOf(channelAttachment),
            mentionedUsersIds = listOf(channelUser.id),
            mentionedUsers = listOf(channelUser),
        )
        val threadDraft = DraftMessage(
            id = "thread",
            cid = CID,
            parentId = parentMessage.id,
            text = "hi @John",
            mentionedUsersIds = listOf(threadUser.id),
            mentionedUsers = listOf(threadUser),
        )
        val fixture = draftFixture(
            channelDrafts = mapOf(CID to channelDraft),
            threadDrafts = mapOf(parentMessage.id to threadDraft),
        )
        val controller = fixture.get()
        advanceUntilIdle()

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        advanceUntilIdle()

        assertEquals(setOf(Mention.User(threadUser)), controller.state.value.selectedMentions)
        val saved = fixture.savedDraft()
        assertEquals(listOf(channelUser), saved.mentionedUsers)
        assertEquals(listOf(channelAttachment), saved.attachments)
    }

    @Test
    fun `Given a draft with text and attachments When the user empties the input and the composer closes Then only the text is removed`() =
        runTest {
            val attachment = remoteAttachment()
            val draft = DraftMessage(id = "draft", cid = CID, text = "draft text", attachments = listOf(attachment))
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("")

            controller.onCleared()
            advanceUntilIdle()

            val saved = fixture.savedDraft()
            assertEquals("", saved.text)
            assertEquals(listOf(attachment), saved.attachments)
            verify(fixture.chatClient, never()).deleteDraftMessages(any(), any(), any())
        }

    @Test
    fun `Given a draft with attachments that was not shown When the composer closes empty Then the draft is not overwritten`() =
        runTest {
            val picked = Attachment(type = "image", name = "picked.jpg", extraData = mapOf(EXTRA_SOURCE_URI to "uri:picked"))
            val channelDrafts = MutableStateFlow(mapOf<String, DraftMessage>())
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenDraftFlows(channelDrafts = channelDrafts)
                .givenChannelState()
                .givenDraftMessageStubs()
                .givenStopTyping()
            val controller = fixture.get()
            advanceUntilIdle()
            controller.addAttachments(listOf(picked))
            channelDrafts.value = mapOf(
                CID to DraftMessage(id = "draft", cid = CID, text = "other device", attachments = listOf(remoteAttachment())),
            )
            advanceUntilIdle()
            controller.removeAttachment(picked)

            controller.onCleared()
            advanceUntilIdle()

            verify(fixture.chatClient, never()).createDraftMessage(any(), any(), any())
            verify(fixture.chatClient, never()).deleteDraftMessages(any(), any(), any())
        }

    @Test
    fun `Given a restored mention picked again When the composer closes Then the draft has the mentioned user once`() =
        runTest {
            val user = randomUser(name = "Jane", online = false)
            val draft = DraftMessage(
                id = "draft",
                cid = CID,
                text = "hi @Jane ",
                mentionedUsersIds = listOf(user.id),
                mentionedUsers = listOf(user),
            )
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("hi @Jane and @")
            controller.selectMention(user.copy(online = true))

            controller.onCleared()
            advanceUntilIdle()

            val saved = fixture.savedDraft()
            assertEquals(listOf(user.id), saved.mentionedUsersIds)
            assertEquals(listOf(user.id), saved.mentionedUsers.map(User::id))
        }

    @Test
    fun `Given a selected here mention When the mode changes and back Then the mention is still selected`() = runTest {
        val parentMessage = randomMessage(cid = CID)
        val controller = draftFixture().get()
        advanceUntilIdle()
        controller.setMessageInput("@")
        controller.selectMention(Mention.Here)

        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        advanceUntilIdle()
        controller.setMessageMode(MessageMode.Normal)
        advanceUntilIdle()

        assertTrue(Mention.Here in controller.state.value.selectedMentions)
    }

    @Test
    fun `Given a draft with mentioned user ids only When the composer closes Then the ids are kept`() = runTest {
        val draft = DraftMessage(id = "draft", cid = CID, text = "hi @Jane", mentionedUsersIds = listOf("jane"))
        val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
        val controller = fixture.get()
        advanceUntilIdle()
        controller.setMessageInput("hi @Jane, again")

        controller.onCleared()
        advanceUntilIdle()

        assertEquals(listOf("jane"), fixture.savedDraft().mentionedUsersIds)
    }

    @Test
    fun `Given a draft with a mentioned user id only When the user is picked again Then the draft has the id once`() =
        runTest {
            val draft = DraftMessage(id = "draft", cid = CID, text = "hi @Jane ", mentionedUsersIds = listOf("jane"))
            val fixture = draftFixture(channelDrafts = mapOf(CID to draft))
            val controller = fixture.get()
            advanceUntilIdle()
            controller.setMessageInput("hi @Jane and @")
            controller.selectMention(User(id = "jane", name = "Jane"))

            controller.onCleared()
            advanceUntilIdle()

            assertEquals(listOf("jane"), fixture.savedDraft().mentionedUsersIds)
        }

    private fun remoteAttachment(name: String = randomString()) = Attachment(
        type = "image",
        name = name,
        imageUrl = "https://cdn.getstream.io/${randomString()}.jpg",
    )

    private fun draftFixture(
        channelDrafts: Map<String, DraftMessage> = mapOf(),
        threadDrafts: Map<String, DraftMessage> = mapOf(),
        members: List<Member> = emptyList(),
        config: MessageComposerController.Config = MessageComposerController.Config(),
        commands: List<Command> = emptyList(),
    ) = Fixture()
        .givenConfig(config)
        .givenAppSettings()
        .givenAudioPlayer(mock())
        .givenClientState(randomUser())
        .givenGlobalState(channelDrafts = channelDrafts, threadDrafts = threadDrafts)
        .givenChannelState(
            configState = MutableStateFlow(Config(commands = commands)),
            membersState = MutableStateFlow(members),
        )
        .givenDraftMessageStubs()
        .givenStopTyping()

    private fun givenThreadFixture() = Fixture()
        .givenAppSettings()
        .givenAudioPlayer(mock())
        .givenClientState(User("uid1"))
        .givenGlobalState()
        .givenChannelState()
        .givenGetReplies()
        .givenSendMessage(randomMessage(cid = CID, text = "Thread reply"))

    private fun threadMode(isJumpPage: Boolean, endOfNewerMessages: Boolean): MessageMode.MessageThread {
        val threadState: ThreadState = mock {
            on { it.isJumpPage } doReturn isJumpPage
            on { it.endOfNewerMessages } doReturn MutableStateFlow(endOfNewerMessages)
        }
        return MessageMode.MessageThread(randomMessage(id = "parent-id", cid = CID), threadState)
    }

    @Test
    fun `Given endOfNewerMessages is false When sendMessage called Then loadNewestMessages is called`() = runTest {
        // Given
        val currentUser = User("uid1")
        val sentMessage = randomMessage(cid = CID, text = "Hello")
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(currentUser)
            .givenGlobalState()
            .givenChannelState(endOfNewerMessagesState = MutableStateFlow(false))
            .givenSendMessage(sentMessage)
        val controller = fixture.get()

        val message = Message(cid = CID, text = "Hello")
        val callback: Call.Callback<Message> = mock()

        // When
        controller.sendMessage(message, callback)
        advanceUntilIdle()

        // Then
        verify(fixture.chatClient).inheritScope(any())
    }

    @Test
    fun `Given URI-less attachments When addAttachments called Then all attachments are staged`() = runTest {
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val a1 = randomAttachment(name = "location.pin", type = "location")
        val a2 = randomAttachment(name = "card.custom", type = "custom")

        controller.addAttachments(listOf(a1, a2))

        assertEquals(2, controller.state.value.attachments.size)
    }

    @Test
    fun `Given URI-less attachment staged When removeAttachment called Then it is removed by fallback key`() = runTest {
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .get()
        val attachment = randomAttachment(name = "location.pin", type = "location")
        controller.addAttachments(listOf(attachment))

        controller.removeAttachment(attachment)

        assertTrue(controller.state.value.attachments.isEmpty())
    }

    @Test
    fun `Given edit-mode attachment with URI When removeAttachment called Then edit-mode list is checked before picker`() =
        runTest {
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .get()
            val remoteAttachment = randomAttachment()
            controller.performMessageAction(Edit(randomMessage(cid = CID, attachments = listOf(remoteAttachment))))

            controller.removeAttachment(remoteAttachment)

            assertTrue(controller.state.value.attachments.isEmpty())
        }

    @Test
    fun `Given picker attachments When syncAttachments called after recording completes Then recording attachment is preserved`() =
        runTest {
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .get()
            val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
            controller.addAttachments(listOf(pickerAttachment))
            assertEquals(1, controller.state.value.attachments.size)

            // Simulate recording completion by adding another picker attachment
            // (which triggers syncAttachments) — the existing attachment should survive
            val pickerAttachment2 = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:2"))
            controller.addAttachments(listOf(pickerAttachment2))

            assertEquals(2, controller.state.value.attachments.size)
        }

    @Test
    fun `Given clearAttachments called When recording was completed Then recording attachment is also cleared`() =
        runTest {
            val controller = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .get()
            val pickerAttachment = randomAttachment(extraData = mapOf(EXTRA_SOURCE_URI to "uri:1"))
            controller.addAttachments(listOf(pickerAttachment))

            controller.clearAttachments()

            assertTrue(controller.state.value.attachments.isEmpty())
        }

    @Test
    fun `Given persisted edit session When controller restores Then edit action uses full message from channel state`() =
        runTest {
            val fullMessage = randomMessage(
                id = "msg-1",
                cid = CID,
                text = "original",
                createdAt = Date(),
            )
            val editedText = "edited text"
            val savedStateHandle = SavedStateHandle()
            ComposerSessionRepository(savedStateHandle).save(
                selectedAttachments = emptyList(),
                editMode = ComposerSessionRepository.EditMode(
                    message = fullMessage.copy(text = editedText),
                    attachments = emptyList(),
                ),
            )

            val controller = Fixture(savedStateHandle = savedStateHandle)
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .givenMessageById(fullMessage)
                .get()
            advanceUntilIdle()

            assertEquals(editedText, controller.messageInput.value.text)
            val action = controller.state.value.action
            assertTrue(action is Edit)
            assertEquals(fullMessage.id, (action as Edit).message.id)
            assertEquals(fullMessage.createdAt, action.message.createdAt)
        }

    @Test
    fun `Given persisted edit session When channel state has no message Then edit action falls back to stripped message`() =
        runTest {
            val messageId = "msg-2"
            val editedText = "edited text"
            val savedStateHandle = SavedStateHandle()
            ComposerSessionRepository(savedStateHandle).save(
                selectedAttachments = emptyList(),
                editMode = ComposerSessionRepository.EditMode(
                    message = Message(id = messageId, cid = CID, text = editedText),
                    attachments = emptyList(),
                ),
            )

            val controller = Fixture(savedStateHandle = savedStateHandle)
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .get()
            advanceUntilIdle()

            assertEquals(editedText, controller.messageInput.value.text)
            val action = controller.state.value.action
            assertTrue(action is Edit)
            assertEquals(messageId, (action as Edit).message.id)
            assertNull(action.message.createdAt)
        }

    @Test
    fun `Given in-flight link preview When clearData called Then late resolution does not leak into state`() = runTest {
        // Given
        val url = "https://example.com"
        val resolveSignal = CompletableDeferred<Unit>()
        val pendingCall = MockRetrofitCall(
            scope = this,
            result = Result.Success(randomAttachment()),
            doWork = { resolveSignal.await() },
        )
        val fixture = Fixture()
            .givenConfig(MessageComposerController.Config(linkPreviewEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .givenInheritedScope(this)
        whenever(fixture.chatClient.enrichUrl(any())) doReturn pendingCall
        val controller = fixture.get()
        controller.setMessageInput(url)
        advanceUntilIdle()
        // Resolution is in-flight, preview not yet in state.
        assertNull(controller.state.value.linkPreview)

        // When: user sends (via clearData) before resolution completes, then the
        // enrichment response arrives late.
        controller.clearData()
        resolveSignal.complete(Unit)
        // Flush the pending continuation of the in-flight resolve without advancing
        // virtual time past the next debounce tick (which would clear state anyway).
        runCurrent()

        // Then: the late response must not leak into the composer state.
        assertNull(controller.state.value.linkPreview)
        advanceUntilIdle()
    }

    @Test
    fun `Given URL typed When sendMessage called before link preview resolves Then skipEnrichUrl is false`() = runTest {
        // Given
        val url = "https://example.com"
        val sentMessage = randomMessage(cid = CID, text = url)
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
        val controller = fixture.get()
        controller.setMessageInput(url)
        // Do NOT advanceUntilIdle — debounce hasn't fired, no link preview resolved.

        // When
        controller.sendMessage(Message(cid = CID, text = url), mock())
        advanceUntilIdle()

        // Then: backend should enrich (skipEnrichUrl = false) because the user never
        // dismissed the preview — it just hadn't resolved yet.
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        assertFalse(messageCaptor.firstValue.skipEnrichUrl)
    }

    @Test
    fun `Given dismissed link preview When sendMessage called Then skipEnrichUrl is true`() = runTest {
        // Given
        val url = "https://example.com"
        val sentMessage = randomMessage(cid = CID, text = url)
        val fixture = Fixture()
            .givenConfig(MessageComposerController.Config(linkPreviewEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
            .givenInheritedScope(this)
        whenever(fixture.chatClient.enrichUrl(any())) doReturn randomAttachment().asCall()
        val controller = fixture.get()
        controller.setMessageInput(url)
        advanceUntilIdle()
        assertNotNull(controller.state.value.linkPreview)

        // When: user explicitly dismisses the preview, then sends.
        controller.cancelLinkPreview()
        controller.sendMessage(Message(cid = CID, text = url), mock())
        advanceUntilIdle()

        // Then: backend should skip enrichment because the user dismissed the preview.
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        assertTrue(messageCaptor.firstValue.skipEnrichUrl)
    }

    @Test
    fun `Given dismissed link preview When text changed and sendMessage called Then skipEnrichUrl is false`() = runTest {
        // Given
        val url = "https://example.com"
        val newUrl = "https://getstream.io"
        val sentMessage = randomMessage(cid = CID, text = newUrl)
        val fixture = Fixture()
            .givenConfig(MessageComposerController.Config(linkPreviewEnabled = true))
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(randomUser())
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(sentMessage)
            .givenInheritedScope(this)
        whenever(fixture.chatClient.enrichUrl(any())) doReturn randomAttachment().asCall()
        val controller = fixture.get()
        controller.setMessageInput(url)
        advanceUntilIdle()
        controller.cancelLinkPreview()

        // When: user types a new URL after dismissing, then sends.
        controller.setMessageInput(newUrl)
        controller.sendMessage(Message(cid = CID, text = newUrl), mock())
        advanceUntilIdle()

        // Then: the text change resets the dismissal — backend should enrich.
        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).sendMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(false),
        )
        assertFalse(messageCaptor.firstValue.skipEnrichUrl)
    }

    @Test
    fun `Given dismissed link preview When same URL text edited and sendMessage called Then skipEnrichUrl is true`() =
        runTest {
            // Given
            val url = "https://example.com"
            val sentMessage = randomMessage(cid = CID, text = "$url hello")
            val fixture = Fixture()
                .givenConfig(MessageComposerController.Config(linkPreviewEnabled = true))
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(randomUser())
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(sentMessage)
                .givenInheritedScope(this)
            whenever(fixture.chatClient.enrichUrl(any())) doReturn randomAttachment().asCall()
            val controller = fixture.get()
            controller.setMessageInput(url)
            advanceUntilIdle()
            controller.cancelLinkPreview()

            // When: user continues typing non-URL text after dismissing, then sends.
            controller.setMessageInput("$url hello")
            controller.sendMessage(Message(cid = CID, text = "$url hello"), mock())
            advanceUntilIdle()

            // Then: the dismissal is sticky — the URL didn't change, so backend should skip.
            val messageCaptor = argumentCaptor<Message>()
            verify(fixture.chatClient).sendMessage(
                eq(CHANNEL_TYPE),
                eq(CHANNEL_ID),
                messageCaptor.capture(),
                eq(false),
            )
            assertTrue(messageCaptor.firstValue.skipEnrichUrl)
        }

    /**
     * Custom test implementation of [Mention] for testing purposes.
     */
    private data class CustomTestMention(
        override val display: String,
    ) : Mention {
        override val type: MentionType = MentionType("channel")
    }

    @Test
    fun `When scheduleMessage succeeds Then the message is scheduled and the composer is emptied`() = runTest {
        val scheduledAt = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
        val scheduled = randomScheduledMessage(cid = CID, scheduledAt = scheduledAt)
        fixture.givenScheduleMessage(Result.Success(scheduled))
        val controller = fixture.get()
        controller.setMessageInput("Heads up")
        val results = mutableListOf<Result<ScheduledMessage>>()

        controller.scheduleMessage(Message(cid = CID, text = "Heads up"), scheduledAt, onResult = results::add)
        advanceUntilIdle()

        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).scheduleMessage(
            eq(CHANNEL_TYPE),
            eq(CHANNEL_ID),
            messageCaptor.capture(),
            eq(scheduledAt),
        )
        assertEquals("Heads up", messageCaptor.firstValue.text)
        assertFalse(messageCaptor.firstValue.showInChannel)
        assertEquals(listOf(Result.Success(scheduled)), results)
        assertEquals("", controller.messageInput.value.text)
    }

    @Test
    fun `When scheduleMessage is refused Then the composer keeps its content`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
        val error = Error.GenericError("The channel has the maximum of 10 scheduled messages.")
        fixture.givenScheduleMessage(Result.Failure(error))
        val controller = fixture.get()
        controller.setMessageInput("Heads up")
        val results = mutableListOf<Result<ScheduledMessage>>()

        controller.scheduleMessage(Message(cid = CID, text = "Heads up"), Date(), onResult = results::add)
        advanceUntilIdle()

        assertEquals(listOf(Result.Failure(error)), results)
        assertEquals("Heads up", controller.messageInput.value.text)
    }

    @Test
    fun `When resolving the attachments of a schedule is cancelled Then the next schedule still runs`() = runTest {
        val scheduledAt = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
        val scheduled = randomScheduledMessage(cid = CID, scheduledAt = scheduledAt)
        fixture.givenScheduleMessage(Result.Success(scheduled))
        val controller = fixture.get()

        controller.scheduleMessage(
            message = Message(cid = CID, text = "First"),
            scheduledAt = scheduledAt,
            resolveAttachments = { throw CancellationException("cancelled") },
        )
        advanceUntilIdle()
        val results = mutableListOf<Result<ScheduledMessage>>()
        controller.scheduleMessage(Message(cid = CID, text = "Second"), scheduledAt, onResult = results::add)
        advanceUntilIdle()

        assertEquals(listOf(Result.Success(scheduled)), results)
    }

    @Test
    fun `When scheduleMessage is refused Then the picked mentions are kept for the next try`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
        fixture.givenScheduleMessage(Result.Failure(Error.GenericError("The quoted message was deleted.")))
        val controller = fixture.get()
        val user = User(id = "bob", name = "Bob")
        controller.setMessageInput("Hi @")
        controller.selectMention(user)
        advanceUntilIdle()

        val text = controller.messageInput.value.text
        controller.scheduleMessage(controller.buildNewMessage(text), Date())
        advanceUntilIdle()

        assertEquals(setOf(Mention.User(user)), controller.state.value.selectedMentions)
        assertEquals(listOf("bob"), controller.buildNewMessage(text).mentionedUsersIds)
    }

    @Test
    fun `When scheduleMessage succeeds Then the picked mentions are cleared with the composer`() = runTest {
        val scheduledAt = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
        fixture.givenScheduleMessage(Result.Success(randomScheduledMessage(cid = CID, scheduledAt = scheduledAt)))
        val controller = fixture.get()
        controller.setMessageInput("Hi @")
        controller.selectMention(User(id = "bob", name = "Bob"))
        advanceUntilIdle()

        controller.scheduleMessage(controller.buildNewMessage(controller.messageInput.value.text), scheduledAt)
        advanceUntilIdle()

        assertEquals(emptySet<Mention>(), controller.state.value.selectedMentions)
    }

    @Test
    fun `When a message is sent Then the picked mentions are cleared with the composer`() = runTest {
        val controller = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(randomMessage(cid = CID))
            .get()
        controller.setMessageInput("Hi @")
        controller.selectMention(User(id = "bob", name = "Bob"))
        advanceUntilIdle()

        controller.sendMessage(controller.buildNewMessage(controller.messageInput.value.text), callback = mock())
        advanceUntilIdle()

        assertEquals(emptySet<Mention>(), controller.state.value.selectedMentions)
    }

    @Test
    fun `Given thread mode with alsoSendToChannel When scheduleMessage called Then showInChannel is true`() = runTest {
        val parentMessage = randomMessage(id = "parent-id", cid = CID)
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenGetReplies()
            .givenScheduleMessage(Result.Success(randomScheduledMessage(cid = CID)))
        val controller = fixture.get()
        controller.setMessageMode(MessageMode.MessageThread(parentMessage))
        controller.setAlsoSendToChannel(true)

        controller.scheduleMessage(Message(cid = CID, text = "Reply", parentId = "parent-id"), Date())
        advanceUntilIdle()

        val messageCaptor = argumentCaptor<Message>()
        verify(fixture.chatClient).scheduleMessage(any(), any(), messageCaptor.capture(), any())
        assertTrue(messageCaptor.firstValue.showInChannel)
        assertEquals("parent-id", messageCaptor.firstValue.parentId)
    }

    @Test
    fun `scheduleMessageState counts the pending scheduled messages and reads the channel config`() = runTest {
        val later = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val earlier = Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1))
        val scheduledMessages = MutableStateFlow(
            listOf(
                randomScheduledMessage(cid = CID, scheduledAt = later),
                randomScheduledMessage(cid = CID, scheduledAt = later, status = ScheduledMessageStatus.Sending),
                randomScheduledMessage(cid = CID, scheduledAt = later, status = ScheduledMessageStatus.Failed),
                randomScheduledMessage(cid = CID, scheduledAt = earlier),
                randomScheduledMessage(cid = "messaging:other", scheduledAt = later),
            ),
        )
        val config = Config(
            commands = listOf(randomCommand()),
            scheduledMessagesMaxPerChannel = 10,
            scheduledMessagesMaxPerUser = 100,
            scheduledMessagesMinLeadTimeSeconds = 120,
            scheduledMessagesMaxLeadTimeSeconds = 3600,
        )
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState(
                channelDataState = MutableStateFlow(
                    ChannelData(
                        CHANNEL_ID,
                        CHANNEL_TYPE,
                        ownCapabilities = setOf(ChannelCapabilities.SCHEDULE_MESSAGE),
                    ),
                ),
                configState = MutableStateFlow(config),
            )
            .givenScheduledMessages(scheduledMessages)
        val controller = fixture.get()

        controller.scheduleMessageState.test {
            assertEquals(
                ScheduleMessageState(
                    canSchedule = true,
                    pendingInChannel = 2,
                    maxPerChannel = 10,
                    pendingForUser = 3,
                    maxPerUser = 100,
                    minLeadTimeSeconds = 120,
                    maxLeadTimeSeconds = 3600,
                    hasCommands = true,
                ),
                expectMostRecentItem(),
            )
            scheduledMessages.value = emptyList()
            assertEquals(0, awaitItem().pendingInChannel)
        }
    }

    @Test
    fun `scheduleMessageState can't schedule without the capability and keeps the default lead times`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenScheduledMessages(MutableStateFlow(emptyList()))
        val controller = fixture.get()

        controller.scheduleMessageState.test {
            val state = expectMostRecentItem()
            assertFalse(state.canSchedule)
            assertEquals(ScheduleMessageState().minLeadTimeSeconds, state.minLeadTimeSeconds)
            assertEquals(ScheduleMessageState().maxLeadTimeSeconds, state.maxLeadTimeSeconds)
        }
    }

    @Test
    fun `scheduledMessagesBannerState shows the channel's messages with its thread replies, then the thread's`() = runTest {
        val later = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val parentMessage = randomMessage(cid = CID, parentId = null)
        val otherCid = "messaging:other"
        val scheduledMessages = MutableStateFlow(
            listOf(
                randomScheduledMessage(cid = CID, message = randomMessage(cid = CID, parentId = null), scheduledAt = later),
                randomScheduledMessage(
                    cid = CID,
                    message = randomMessage(cid = CID, parentId = parentMessage.id),
                    scheduledAt = later,
                ),
                randomScheduledMessage(
                    cid = CID,
                    message = randomMessage(cid = CID, parentId = randomString()),
                    scheduledAt = later,
                ),
                randomScheduledMessage(
                    cid = otherCid,
                    message = randomMessage(cid = otherCid, parentId = null),
                    scheduledAt = later,
                ),
            ),
        )
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState(
                channelDataState = MutableStateFlow(
                    ChannelData(
                        CHANNEL_ID,
                        CHANNEL_TYPE,
                        ownCapabilities = setOf(ChannelCapabilities.SCHEDULE_MESSAGE),
                    ),
                ),
            )
            .givenScheduledMessages(scheduledMessages)
        val controller = fixture.get()

        controller.scheduledMessagesBannerState.test {
            assertEquals(
                ScheduledMessagesBannerState.Scheduled(count = 3, nextScheduledAt = later),
                expectMostRecentItem(),
            )
            controller.setMessageMode(MessageMode.MessageThread(parentMessage))
            assertEquals(
                ScheduledMessagesBannerState.Scheduled(count = 1, nextScheduledAt = later, parentMessageId = parentMessage.id),
                expectMostRecentItem(),
            )
        }
    }

    @Test
    fun `scheduledMessagesBannerState shows a failed thread reply in the channel banner`() = runTest {
        val later = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        val scheduledMessages = MutableStateFlow(
            listOf(
                randomScheduledMessage(cid = CID, message = randomMessage(cid = CID, parentId = null), scheduledAt = later),
                randomScheduledMessage(
                    cid = CID,
                    message = randomMessage(cid = CID, parentId = randomString()),
                    scheduledAt = later,
                    status = ScheduledMessageStatus.Failed,
                ),
            ),
        )
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState(
                channelDataState = MutableStateFlow(
                    ChannelData(
                        CHANNEL_ID,
                        CHANNEL_TYPE,
                        ownCapabilities = setOf(ChannelCapabilities.SCHEDULE_MESSAGE),
                    ),
                ),
            )
            .givenScheduledMessages(scheduledMessages)
        val controller = fixture.get()

        controller.scheduledMessagesBannerState.test {
            assertEquals(ScheduledMessagesBannerState.Failed(count = 1), expectMostRecentItem())
        }
    }

    @Test
    fun `Given a channel not created yet When sendMessage called Then the channel is created before the message is sent`() =
        runTest {
            val sentMessage = randomMessage(cid = CID, text = "Hello")
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(User("uid1"))
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(sentMessage)
                .givenChannelStateSource(isChannelCreated = false, creation = Result.Success(Unit))
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            val inOrder = inOrder(fixture.channelStateSource!!, fixture.chatClient)
            inOrder.verifyBlocking(fixture.channelStateSource!!) { createChannelIfNeeded() }
            inOrder.verify(fixture.chatClient).sendMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), any(), eq(false))
        }

    @Test
    fun `Given a channel not created yet When creating it fails Then the message is not sent and the error is returned`() =
        runTest {
            val error = Error.GenericError("rejected")
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(User("uid1"))
                .givenGlobalState()
                .givenChannelState()
                .givenChannelStateSource(isChannelCreated = false, creation = Result.Failure(error))
            val controller = fixture.get()
            val callback: Call.Callback<Message> = mock()

            controller.sendMessage(Message(cid = CID, text = "Hello"), callback)
            advanceUntilIdle()

            verify(callback).onResult(Result.Failure(error))
            verify(fixture.chatClient, never()).sendMessage(any(), any(), any(), any())
        }

    @Test
    fun `Given a channel already created When sendMessage called Then the message is sent without creating the channel`() =
        runTest {
            val sentMessage = randomMessage(cid = CID, text = "Hello")
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(User("uid1"))
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(sentMessage)
                .givenChannelStateSource(isChannelCreated = true, creation = Result.Success(Unit))
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            verifyBlocking(fixture.channelStateSource!!, never()) { createChannelIfNeeded() }
            verify(fixture.chatClient).sendMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), any(), eq(false))
        }

    @Test
    fun `Given a channel not created yet Then the user can write and send the first message`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenChannelStateSource(isChannelCreated = false, creation = Result.Success(Unit))
        val controller = fixture.get()

        assertTrue(ChannelCapabilities.SEND_MESSAGE in controller.state.value.ownCapabilities)
        assertTrue(ChannelCapabilities.UPLOAD_FILE in controller.state.value.ownCapabilities)
    }

    @Test
    fun `Given a channel not created yet When creating it fails Then the message is put back in the composer`() =
        runTest {
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(User("uid1"))
                .givenGlobalState()
                .givenChannelState()
                .givenChannelStateSource(
                    isChannelCreated = false,
                    creation = Result.Failure(Error.GenericError("rejected")),
                )
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()

            assertEquals("Hello", controller.messageInput.value.text)
        }

    @Test
    fun `Given a channel being created When two messages are sent Then they are sent in order`() = runTest {
        val created = CompletableDeferred<Unit>()
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenSendMessage(randomMessage(cid = CID))
            .givenChannelStateSource(isChannelCreated = false, creation = Result.Success(Unit), awaitCreation = created)
        val controller = fixture.get()

        controller.sendMessage(Message(cid = CID, text = "first"), mock())
        controller.sendMessage(Message(cid = CID, text = "second"), mock())
        advanceUntilIdle()
        created.complete(Unit)
        advanceUntilIdle()

        val captor = argumentCaptor<Message>()
        verify(fixture.chatClient, times(2)).sendMessage(any(), any(), captor.capture(), any())
        assertEquals(listOf("first", "second"), captor.allValues.map { it.text })
    }

    @Test
    fun `Given a send waiting for the channel When the composer is cleared Then the message is still sent`() =
        runTest {
            val created = CompletableDeferred<Unit>()
            val fixture = Fixture()
                .givenAppSettings()
                .givenAudioPlayer(mock())
                .givenClientState(User("uid1"))
                .givenGlobalState()
                .givenChannelState()
                .givenSendMessage(randomMessage(cid = CID))
                .givenChannelStateSource(
                    isChannelCreated = false,
                    creation = Result.Success(Unit),
                    awaitCreation = created,
                )
            val controller = fixture.get()

            controller.sendMessage(Message(cid = CID, text = "Hello"), mock())
            advanceUntilIdle()
            controller.onCleared()
            created.complete(Unit)
            advanceUntilIdle()

            verify(fixture.chatClient).sendMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), any(), eq(false))
        }

    @Test
    fun `Given a channel not created yet When the user types Then no typing event is sent`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenKeystroke()
            .givenChannelStateSource(isChannelCreated = false, creation = Result.Success(Unit))
        val controller = fixture.get()

        controller.typingUpdatesBuffer.onKeystroke("Hello")
        advanceUntilIdle()

        verify(fixture.chatClient, never()).keystroke(any(), any(), anyOrNull())
    }

    @Test
    fun `Given a channel already created When the user types Then a typing event is sent`() = runTest {
        val fixture = Fixture()
            .givenAppSettings()
            .givenAudioPlayer(mock())
            .givenClientState(User("uid1"))
            .givenGlobalState()
            .givenChannelState()
            .givenKeystroke()
            .givenChannelStateSource(isChannelCreated = true, creation = Result.Success(Unit))
        val controller = fixture.get()

        controller.typingUpdatesBuffer.onKeystroke("Hello")
        advanceUntilIdle()

        verify(fixture.chatClient).keystroke(eq(CHANNEL_TYPE), eq(CHANNEL_ID), anyOrNull())
    }

    private class Fixture(
        val chatClient: ChatClient = mock(),
        private val cid: String = CID,
        private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) {

        private val clientState: ClientState = mock()
        private val channelState: ChannelState = mock()
        private val globalState: GlobalState = mock()
        private var inheritedScope: CoroutineScope = TestScope()
        val mediaRecorder: StreamMediaRecorder = mock()
        private var config = MessageComposerController.Config()
        var channelStateSource: ChannelStateSource? = null
            private set
        private var userLookupHandler: UserLookupHandler = mock {
            onBlocking { handleUserLookup(any()) } doReturn emptyList()
        }

        fun givenGetReplies() = apply {
            whenever(chatClient.getReplies(any(), any())) doReturn emptyList<Message>().asCall()
        }

        fun givenInheritedScope(scope: CoroutineScope) = apply {
            this.inheritedScope = scope
        }

        fun givenAppSettings(appSettings: AppSettings = defaultAppSettings()) = apply {
            whenever(chatClient.getAppSettings()) doReturn appSettings
        }

        fun givenConfig(config: MessageComposerController.Config) = apply {
            this.config = config
        }

        private fun defaultAppSettings(): AppSettings {
            val fileUploadConfig = FileUploadConfig(
                allowedFileExtensions = emptyList(),
                allowedMimeTypes = emptyList(),
                blockedFileExtensions = emptyList(),
                blockedMimeTypes = emptyList(),
                sizeLimitInBytes = AppSettings.DEFAULT_SIZE_LIMIT_IN_BYTES,
            )
            return AppSettings(
                app = App(
                    name = "test-app",
                    fileUploadConfig = fileUploadConfig,
                    imageUploadConfig = fileUploadConfig,
                ),
            )
        }

        fun givenAudioPlayer(audioPlayer: AudioPlayer) = apply {
            whenever(chatClient.audioPlayer) doReturn audioPlayer
        }

        fun givenMediaRecorderStartSuccess(file: File) = apply {
            whenever(
                mediaRecorder.startAudioRecording(any<String>(), any<Long>(), any<Boolean>()),
            ) doReturn Result.Success(file)
        }

        fun givenClientState(user: User) = apply {
            whenever(clientState.user) doReturn MutableStateFlow(user)
            whenever(chatClient.clientState) doReturn clientState
        }

        fun givenCurrentUser(user: User) = apply {
            whenever(chatClient.getCurrentUser()) doReturn user
        }

        fun givenChannelState(
            channelDataState: StateFlow<ChannelData> = MutableStateFlow(
                value = ChannelData(CHANNEL_ID, CHANNEL_TYPE),
            ),
            configState: StateFlow<Config> = MutableStateFlow(Config()),
            membersState: StateFlow<List<Member>> = MutableStateFlow(emptyList()),
            lastSentMessageDateState: StateFlow<Date?> = MutableStateFlow(null),
            endOfNewerMessagesState: StateFlow<Boolean> = MutableStateFlow(true),
        ) = apply {
            whenever(channelState.cid) doReturn cid
            whenever(channelState.channelData) doReturn channelDataState
            whenever(channelState.channelConfig) doReturn configState
            whenever(channelState.members) doReturn membersState
            whenever(channelState.lastSentMessageDate) doReturn lastSentMessageDateState
            whenever(channelState.endOfNewerMessages) doReturn endOfNewerMessagesState
        }

        fun givenSendMessage(message: Message) = apply {
            whenever(chatClient.sendMessage(any(), any(), any(), any())) doReturn message.asCall()
            whenever(chatClient.markMessageRead(any(), any(), any())) doReturn Unit.asCall()
        }

        fun givenScheduleMessage(result: Result<ScheduledMessage>) = apply {
            whenever(chatClient.scheduleMessage(any(), any(), any(), any())) doReturn when (result) {
                is Result.Success -> result.value.asCall()
                is Result.Failure -> result.value.asCall()
            }
        }

        fun givenScheduledMessages(scheduledMessages: StateFlow<List<ScheduledMessage>>) = apply {
            whenever(chatClient.scheduledMessages) doReturn scheduledMessages
            whenever(chatClient.scheduledMessages(any(), anyOrNull())) doAnswer { invocation ->
                val cid = invocation.getArgument<String>(0)
                val parentId = invocation.getArgument<String?>(1)
                scheduledMessages.map { list -> list.filter { it.cid == cid && it.message.parentId == parentId } }
            }
        }

        fun givenMessageById(message: Message) = apply {
            whenever(channelState.getMessageById(eq(message.id))) doReturn message
        }

        fun givenEditMessage(message: Message) = apply {
            whenever(chatClient.editMessage(any(), any(), any())) doReturn message.asCall()
        }

        fun givenDeleteMessage(message: Message) = apply {
            whenever(chatClient.deleteMessage(any(), any())) doReturn message.asCall()
        }

        fun givenDraftMessageStubs(): Fixture = apply {
            whenever(chatClient.createDraftMessage(any(), any(), any())) doAnswer { invocation ->
                (invocation.arguments[2] as DraftMessage).asCall()
            }
            whenever(chatClient.deleteDraftMessages(any(), any(), any())) doReturn Unit.asCall()
        }

        fun givenDraftFlows(
            channelDrafts: StateFlow<Map<String, DraftMessage>> = MutableStateFlow(mapOf()),
            threadDrafts: StateFlow<Map<String, DraftMessage>> = MutableStateFlow(mapOf()),
        ) = apply {
            whenever(globalState.channelDraftMessages) doReturn channelDrafts
            whenever(globalState.threadDraftMessages) doReturn threadDrafts
        }

        fun givenKeystroke() = apply {
            whenever(chatClient.keystroke(any(), any(), anyOrNull())) doReturn mock<ChatEvent>().asCall()
            whenever(chatClient.stopTyping(any(), any(), anyOrNull())) doReturn mock<ChatEvent>().asCall()
        }

        fun givenChannelStateSource(
            isChannelCreated: Boolean,
            creation: Result<Unit>,
            awaitCreation: CompletableDeferred<Unit>? = null,
        ) = apply {
            channelStateSource = mock {
                on { this.isChannelCreated } doReturn MutableStateFlow(isChannelCreated)
                on { ownCapabilities(any(), any()) } doAnswer { invocation ->
                    val created = invocation.getArgument<Boolean>(0)
                    val server = invocation.getArgument<Set<String>>(1)
                    if (created) server else ChannelStateSource.UNCREATED_CHANNEL_CAPABILITIES
                }
                onBlocking { createChannelIfNeeded() } doSuspendableAnswer {
                    awaitCreation?.await()
                    creation
                }
            }
        }

        fun givenStopTyping() = apply {
            whenever(chatClient.stopTyping(any(), any(), anyOrNull())) doReturn mock<ChatEvent>().asCall()
        }

        fun givenGlobalState(
            channelDrafts: Map<String, DraftMessage> = mapOf(),
            threadDrafts: Map<String, DraftMessage> = mapOf(),
        ) = apply {
            whenever(globalState.channelDraftMessages) doReturn MutableStateFlow(channelDrafts)
            whenever(globalState.threadDraftMessages) doReturn MutableStateFlow(threadDrafts)
        }

        fun savedDraft(): DraftMessage {
            val captor = argumentCaptor<DraftMessage>()
            verify(chatClient).createDraftMessage(eq(CHANNEL_TYPE), eq(CHANNEL_ID), captor.capture())
            return captor.firstValue
        }

        fun get(parentMessageId: String? = null): MessageComposerController {
            whenever(chatClient.inheritScope(any())) doReturn inheritedScope
            whenever(chatClient.searchUserGroups(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())) doReturn
                emptyList<UserGroup>().asCall()
            whenever(chatClient.searchRoles(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())) doReturn
                emptyList<Role>().asCall()

            return MessageComposerController(
                channelCid = cid,
                chatClient = chatClient,
                channelState = MutableStateFlow(channelState),
                mediaRecorder = mediaRecorder,
                userLookupHandler = userLookupHandler,
                fileToUri = mock(),
                config = config,
                globalState = MutableStateFlow(globalState),
                savedStateHandle = savedStateHandle,
                initialParentMessageId = parentMessageId,
                channelStateSource = channelStateSource,
            )
        }
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "messaging:123"
        private const val MODERATION_SET = "moderation_set"
    }
}
