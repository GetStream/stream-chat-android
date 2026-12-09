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
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.runBlocking
import org.amshove.kluent.shouldBeEmpty
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.amshove.kluent.shouldNotBeNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class DatabaseMessageRepositoryQuotedMessageTest {

    private val cid = randomCID()
    private var writes = 0
    private lateinit var database: ChatDatabase
    private lateinit var store: ChatStore
    private lateinit var replyMessageDao: ReplyMessageDao
    private lateinit var sut: DatabaseMessageRepository

    @Before
    fun setUp() {
        database = createRoomDB()
        store = ChatStore { block ->
            writes++
            database.withTransaction { block() }
        }
        replyMessageDao = database.replyMessageDao()
        sut = DatabaseMessageRepository(
            store = store,
            messageDao = database.messageDao(),
            replyMessageDao = replyMessageDao,
            pollDao = database.pollDao(),
            getUser = { randomUser(id = it) },
            currentUser = randomUser(),
            ignoredChannelTypes = emptySet(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a quoted message is read as it is stored`(): Unit = runBlocking {
        // Reactions of a quoted message are not stored
        val quoted = quotedMessage().copy(latestReactions = listOf(randomReaction()))
        val message = quotingMessage(quoted)

        sut.insertMessage(message)

        val read = readFromDatabase(message).replyTo.shouldNotBeNull()
        read.id shouldBeEqualTo quoted.id
        read.text shouldBeEqualTo quoted.text
        read.latestReactions.shouldBeEmpty()
    }

    @Test
    fun `a message read by id has its quoted message`(): Unit = runBlocking {
        val quoted = quotedMessage()
        val message = quotingMessage(quoted)
        sut.insertMessage(message)
        sut.evictMessage(message.id)

        sut.selectMessage(message.id)?.replyTo?.id shouldBeEqualTo quoted.id
    }

    @Test
    fun `messages read by id have their quoted messages`(): Unit = runBlocking {
        val quoted = quotedMessage()
        val message = quotingMessage(quoted)
        sut.insertMessage(message)
        sut.evictMessage(message.id)

        sut.selectMessages(listOf(message.id)).single().replyTo?.id shouldBeEqualTo quoted.id
    }

    @Test
    fun `a quoted message that changed is stored again`(): Unit = runBlocking {
        val quoted = quotedMessage()
        val message = quotingMessage(quoted)
        sut.insertMessage(message)

        sut.insertMessage(message.copy(replyTo = quoted.copy(text = "edited")))

        readFromDatabase(message).replyTo?.text shouldBeEqualTo "edited"
    }

    @Test
    fun `an unchanged message with a quoted message is not written again`(): Unit = runBlocking {
        val message = quotingMessage(quotedMessage())
        sut.insertMessage(message)

        sut.insertMessage(message)

        writes shouldBeEqualTo 1
    }

    @Test
    fun `messages quoting the same message are stored in one insert`(): Unit = runBlocking {
        val quoted = quotedMessage()
        val first = quotingMessage(quoted)
        val second = quotingMessage(quoted)

        sut.insertMessages(listOf(first, second))

        readFromDatabase(first).replyTo?.id shouldBeEqualTo quoted.id
        readFromDatabase(second).replyTo?.id shouldBeEqualTo quoted.id
    }

    @Test
    fun `the quoted message of every message of an insert is stored`(): Unit = runBlocking {
        val firstQuoted = quotedMessage()
        val secondQuoted = quotedMessage()
        val first = quotingMessage(firstQuoted)
        val second = quotingMessage(secondQuoted)

        sut.insertMessages(listOf(first, second))

        readFromDatabase(first).replyTo?.id shouldBeEqualTo firstQuoted.id
        readFromDatabase(second).replyTo?.id shouldBeEqualTo secondQuoted.id
    }

    @Test
    fun `a quoted message whose write was rolled back is stored by the next insert`(): Unit = runBlocking {
        val quoted = quotedMessage()
        val message = quotingMessage(quoted)
        runCatching {
            store.write {
                sut.insertMessage(message)
                error("failed write")
            }
        }
        replyMessageDao.selectById(quoted.id).shouldBeNull()

        sut.insertMessage(message)

        readFromDatabase(message).replyTo?.id shouldBeEqualTo quoted.id
    }

    @Test
    fun `refreshing the member reaches a quoted message`(): Unit = runBlocking {
        val member = MemberInfo(channelRole = "channel_moderator")
        val quoted = quotedMessage()
        val message = quotingMessage(quoted)
        sut.insertMessage(message)

        sut.updateChannelUserMessagesMember(cid, quoted.user.id, member)

        readFromDatabase(message).replyTo?.member shouldBeEqualTo member
    }

    /** Reads the stored rows: reading by id would return the copy the repository cached on insert. */
    private suspend fun readFromDatabase(message: Message): Message =
        sut.selectMessagesForChannel(cid, pagination = null).single { it.id == message.id }

    private fun quotedMessage(): Message = storableMessage().copy(member = null)

    private fun quotingMessage(quoted: Message): Message =
        storableMessage().copy(replyTo = quoted, replyMessageId = quoted.id)

    // A deleted message is stored once, so it could not be inserted again
    private fun storableMessage(): Message =
        randomMessage(cid = cid, deletedAt = null, deletedForMe = false, replyTo = null, poll = null)
}
