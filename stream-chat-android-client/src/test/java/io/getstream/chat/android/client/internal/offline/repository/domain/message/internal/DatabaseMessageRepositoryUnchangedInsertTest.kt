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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.internal

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.toEntity
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.runBlocking
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
internal class DatabaseMessageRepositoryUnchangedInsertTest {

    private val currentUser = randomUser()
    private lateinit var database: ChatDatabase
    private lateinit var messageDao: MessageDao
    private lateinit var replyMessageDao: ReplyMessageDao
    private lateinit var sut: DatabaseMessageRepository

    @Before
    fun setUp() {
        database = createRoomDB()
        messageDao = spy(database.messageDao())
        replyMessageDao = spy(database.replyMessageDao())
        sut = DatabaseMessageRepository(
            store = ChatStore { block -> database.withTransaction { block() } },
            messageDao = messageDao,
            replyMessageDao = replyMessageDao,
            pollDao = database.pollDao(),
            getUser = { randomUser(id = it) },
            currentUser = currentUser,
            ignoredChannelTypes = setOf("livestream"),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a message stored as it is is not written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)

        sut.insertMessage(message)

        verifyMessageWrites(1)
        verify(replyMessageDao, times(1)).insert(any())
    }

    @Test
    fun `a message read from the database is not written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)

        sut.insertMessage(checkNotNull(sut.selectMessage(message.id)))

        verifyMessageWrites(1)
    }

    @Test
    fun `a message whose text changed is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)

        sut.insertMessage(message.copy(text = "edited"))

        sut.selectMessage(message.id)?.text shouldBeEqualTo "edited"
    }

    @Test
    fun `a message whose attachment has a new url is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        val signedAgain = message.attachments.map { it.copy(imageUrl = "https://example.com/signed-again") }

        sut.insertMessage(message.copy(attachments = signedAgain))

        sut.selectMessage(message.id)?.attachments?.map { it.imageUrl }
            .shouldBeEqualTo(listOf("https://example.com/signed-again", "https://example.com/signed-again"))
    }

    @Test
    fun `a message that lost an attachment is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)

        sut.insertMessage(message.copy(attachments = message.attachments.take(1)))

        sut.selectMessage(message.id)?.attachments?.size shouldBeEqualTo 1
    }

    @Test
    fun `a message with a new reaction is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        val reaction = reaction(message.id, type = "wow")

        sut.insertMessage(message.copy(latestReactions = message.latestReactions + reaction))

        sut.selectMessage(message.id)?.latestReactions?.map { it.type }?.sorted() shouldBeEqualTo listOf("like", "wow")
    }

    @Test
    fun `a message with a new reaction of the user is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        val reaction = reaction(message.id, type = "wow")

        sut.insertMessage(message.copy(ownReactions = message.ownReactions + reaction))

        sut.selectMessage(message.id)?.ownReactions?.map { it.type }?.sorted() shouldBeEqualTo listOf("like", "wow")
    }

    @Test
    fun `a message stored with more reactions than its copy carries is not written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        messageDao.insertReactions(listOf(reaction(message.id, type = "wow").toEntity()))

        sut.insertMessage(message)

        verifyMessageWrites(1)
    }

    @Test
    fun `a message of an ignored channel type is not written`(): Unit = runBlocking {
        sut.insertMessage(message().copy(cid = "livestream:general"))

        verifyMessageWrites(0)
    }

    @Test
    fun `a message whose stored row changed since its insert is written again`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        sut.updateMessageSyncStatus(message.id, SyncStatus.SYNC_NEEDED)

        sut.insertMessage(message)

        sut.selectMessage(message.id)?.syncStatus shouldBeEqualTo SyncStatus.COMPLETED
    }

    @Test
    fun `a message stored as it is whose quoted message changed stores the quoted message`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        val editedQuote = checkNotNull(message.replyTo).copy(text = "edited")

        sut.insertMessage(message.copy(replyTo = editedQuote))

        sut.selectMessage(message.id)?.replyTo?.text shouldBeEqualTo "edited"
    }

    @Test
    fun `a message stored as it is whose quoted message has a new attachment stores it`(): Unit = runBlocking {
        val message = message()
        sut.insertMessage(message)
        val quoteWithAttachment = checkNotNull(message.replyTo).copy(attachments = listOf(attachment()))

        sut.insertMessage(message.copy(replyTo = quoteWithAttachment))

        sut.selectMessage(message.id)?.replyTo?.attachments?.size shouldBeEqualTo 1
    }

    @Test
    fun `the changed messages of an insert are written and the others are not`(): Unit = runBlocking {
        val unchanged = message()
        val changed = message()
        sut.insertMessages(listOf(unchanged, changed))

        sut.insertMessages(listOf(unchanged, changed.copy(text = "edited")))

        verify(messageDao).insert(argThat<List<MessageEntity>> { size == 2 })
        verify(messageDao).insert(
            argThat<List<MessageEntity>> { singleOrNull()?.messageInnerEntity?.id == changed.id },
        )
    }

    private suspend fun verifyMessageWrites(times: Int) {
        verify(messageDao, times(times)).insert(any<List<MessageEntity>>())
    }

    private fun reaction(messageId: String, type: String) = randomReaction(
        messageId = messageId,
        type = type,
        user = currentUser,
        userId = currentUser.id,
        deletedAt = null,
        syncStatus = SyncStatus.COMPLETED,
    )

    // Extra data as it is parsed from JSON, which is how it is stored.
    private fun attachment() = randomAttachment(extraData = mapOf("duration" to 3.5))

    /** A message as the server sends it: its reactions and attachments belong to it, and it quotes another one. */
    private fun message(): Message {
        val id = randomMessage().id
        val like = reaction(id, type = "like")
        return randomMessage(
            id = id,
            cid = "messaging:general",
            syncStatus = SyncStatus.COMPLETED,
            deletedAt = null,
            deletedForMe = false,
            attachments = listOf(attachment(), attachment()),
            latestReactions = listOf(like),
            ownReactions = listOf(like),
            extraData = mapOf("count" to 3.0, "nested" to mapOf("flag" to true)),
            replyTo = randomMessage(
                cid = "messaging:general",
                deletedAt = null,
                deletedForMe = false,
                attachments = emptyList(),
                replyTo = null,
                poll = null,
            ),
            poll = null,
        )
    }
}
