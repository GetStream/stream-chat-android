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

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineRule
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class MessageLimitTrimIntegrationTest {

    @get:Rule
    val testCoroutines = TestCoroutineRule()

    private val user = randomUser()
    private lateinit var database: ChatDatabase
    private lateinit var repos: RepositoryFacade

    @Before
    fun setup() {
        database = createRoomDB(checkWrites = true)
        repos = RepositoryFacade.create(
            DatabaseRepositoryFactory(
                database = database,
                currentUser = user,
                scope = testCoroutines.scope,
                ignoredChannelTypes = emptySet(),
                messageLimits = mapOf("livestream" to LIMIT),
            ),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a limited channel keeps its latest messages once enough were stored`() = runTrimTest {
        val messages = (1..60).map { message(LIMITED_CID, it) }

        messages.forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo messages.takeLast(LIMIT).map(Message::id)
    }

    @Test
    fun `a limited channel is not trimmed before enough messages were stored`() = runTrimTest {
        val messages = (1..29).map { message(LIMITED_CID, it) }

        messages.forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo messages.map(Message::id)
    }

    @Test
    fun `a channel of a type with no limit keeps every message`() = runTrimTest {
        val messages = (1..60).map { message(UNLIMITED_CID, it) }

        messages.forEach { store(it) }

        storedIds(UNLIMITED_CID) shouldBeEqualTo messages.map(Message::id)
    }

    @Test
    fun `a channel is trimmed by its own count, and keeps its own latest messages`() = runTrimTest {
        val limited = (1..30).map { message(LIMITED_CID, it) }
        // Newer than every message of the other channel.
        val other = (101..120).map { message(OTHER_LIMITED_CID, it) }

        limited.take(15).forEach { store(it) }
        other.forEach { store(it) }
        limited.drop(15).forEach { store(it) }

        storedIds(OTHER_LIMITED_CID) shouldBeEqualTo other.map(Message::id)
        storedIds(LIMITED_CID) shouldBeEqualTo limited.takeLast(LIMIT).map(Message::id)
    }

    @Test
    fun `a message the server does not have yet is kept by a trim`() = runTrimTest {
        val pending = message(LIMITED_CID, 0).copy(syncStatus = SyncStatus.SYNC_NEEDED)
        store(pending)

        val messages = (1..29).map { message(LIMITED_CID, it) }
        messages.forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo listOf(pending.id) + messages.takeLast(LIMIT).map(Message::id)
    }

    @Test
    fun `a trimmed message is stored again when it comes back`() = runTrimTest {
        val messages = (1..30).map { message(LIMITED_CID, it) }
        messages.forEach { store(it) }

        store(messages.first())

        storedIds(LIMITED_CID) shouldBeEqualTo listOf(messages.first().id) + messages.takeLast(LIMIT).map(Message::id)
    }

    @Test
    fun `thread replies do not count against the limit of their channel`() = runTrimTest {
        val messages = (1..5).map { message(LIMITED_CID, it) }
        val replies = (6..35).map { message(LIMITED_CID, it).copy(parentId = messages.last().id) }

        (messages + replies).forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo (messages + replies).map(Message::id)
    }

    @Test
    fun `the thread replies to a trimmed message are trimmed with it`() = runTrimTest {
        val messages = (1..26).map { message(LIMITED_CID, it) }
        val trimmedReplies = (27..28).map { message(LIMITED_CID, it).copy(parentId = messages.first().id) }
        val keptReplies = (29..30).map { message(LIMITED_CID, it).copy(parentId = messages.last().id) }

        (messages + trimmedReplies + keptReplies).forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo (messages.takeLast(LIMIT) + keptReplies).map(Message::id)
    }

    @Test
    fun `a thread reply shown in the channel counts as one of its messages`() = runTrimTest {
        val messages = (1..29).map { message(LIMITED_CID, it) }
        val shownReply = message(LIMITED_CID, 30).copy(parentId = messages.first().id, showInChannel = true)

        (messages + shownReply).forEach { store(it) }

        storedIds(LIMITED_CID) shouldBeEqualTo (messages.takeLast(LIMIT - 1) + shownReply).map(Message::id)
    }

    private fun message(cid: String, index: Int): Message = randomMessage(
        id = "$cid-$index",
        cid = cid,
        user = user,
        createdAt = Date(BASE_TIME + index * 1_000L),
        createdLocallyAt = null,
        deletedAt = null,
        deletedForMe = false,
        parentId = null,
        showInChannel = false,
        replyTo = null,
        syncStatus = SyncStatus.COMPLETED,
    )

    private suspend fun store(message: Message) {
        repos.write {
            repos.insertUsers(listOf(user))
            repos.insertMessages(listOf(message))
        }
    }

    private fun storedIds(cid: String): List<String> = database.openHelper.readableDatabase
        .query("SELECT id FROM stream_chat_message WHERE cid = ? ORDER BY sortAt ASC", arrayOf(cid))
        .use { cursor -> generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList() }

    private fun runTrimTest(testBody: suspend () -> Unit) {
        runBlocking { withTimeout(TIMEOUT_MILLIS) { testBody() } }
    }

    private companion object {
        private const val LIMIT = 10
        private const val LIMITED_CID = "livestream:limited"
        private const val OTHER_LIMITED_CID = "livestream:other"
        private const val UNLIMITED_CID = "messaging:unlimited"
        private const val BASE_TIME = 1_700_000_000_000L
        private const val TIMEOUT_MILLIS = 20_000L
    }
}
