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

package io.getstream.chat.android.client.internal.offline.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.integration.BaseDomainTest2
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomPoll
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.amshove.kluent.shouldContainSame
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class DraftMessageRepositoryIntegrationTest : BaseDomainTest2() {

    @Test
    fun `inserting a channel draft and reading it back by cid should be equal`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)

        repos.insertDraftMessage(draft)

        repos.selectDraftMessagesByCid(draft.cid) shouldBeEqualTo draft
    }

    @Test
    fun `inserting a draft with attachments and reading it back should keep the attachments`(): Unit = runTest {
        val attachments = listOf(
            Attachment(type = "image", name = randomString(), imageUrl = randomString()),
            Attachment(type = "file", name = randomString(), assetUrl = randomString(), extraData = mapOf("key" to "value")),
        )
        val draft = randomDraftMessage(parentId = null, replyMessage = null, attachments = attachments)

        repos.insertDraftMessage(draft)

        repos.selectDraftMessagesByCid(draft.cid) shouldBeEqualTo draft
    }

    @Test
    fun `inserting a draft with mentioned users and reading it back should keep the users`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null, mentionedUsers = listOf(randomUser()))

        repos.insertDraftMessage(draft)

        repos.selectDraftMessagesByCid(draft.cid) shouldBeEqualTo draft
    }

    @Test
    fun `inserting a channel draft with a new id should keep the thread drafts of the channel`(): Unit = runTest {
        val threadDraft = randomDraftMessage(parentId = randomString(), replyMessage = null)
        val older = randomDraftMessage(cid = threadDraft.cid, parentId = null, replyMessage = null)
        val newer = randomDraftMessage(cid = threadDraft.cid, parentId = null, replyMessage = null)
        repos.insertDraftMessage(threadDraft)
        repos.insertDraftMessage(older)

        repos.insertDraftMessage(newer)

        repos.selectDraftMessages() shouldContainSame listOf(threadDraft, newer)
    }

    @Test
    fun `inserting a channel draft with a new id should replace the older draft of the channel`(): Unit = runTest {
        val older = randomDraftMessage(parentId = null, replyMessage = null)
        val newer = randomDraftMessage(cid = older.cid, parentId = null, replyMessage = null)
        repos.insertDraftMessage(older)

        repos.insertDraftMessage(newer)

        repos.selectDraftMessages() shouldContainSame listOf(newer)
    }

    @Test
    fun `inserting a thread draft with a new id should replace only the older draft of the thread`(): Unit = runTest {
        val channelDraft = randomDraftMessage(parentId = null, replyMessage = null)
        val older = randomDraftMessage(cid = channelDraft.cid, parentId = randomString(), replyMessage = null)
        val newer = randomDraftMessage(cid = channelDraft.cid, parentId = older.parentId, replyMessage = null)
        repos.insertDraftMessage(channelDraft)
        repos.insertDraftMessage(older)

        repos.insertDraftMessage(newer)

        repos.selectDraftMessages() shouldContainSame listOf(channelDraft, newer)
    }

    @Test
    fun `inserting a thread draft and reading it back by parent id should be equal`(): Unit = runTest {
        val parentId = randomString()
        val draft = randomDraftMessage(parentId = parentId, replyMessage = null)

        repos.insertDraftMessage(draft)

        repos.selectDraftMessageByParentId(parentId) shouldBeEqualTo draft
    }

    @Test
    fun `deleting a draft by cid should remove it`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertDraftMessage(draft)

        repos.deleteDraftMessage(cid = draft.cid, parentId = null)

        repos.selectDraftMessagesByCid(draft.cid).shouldBeNull()
    }

    @Test
    fun `deleting a draft by parent id should remove it`(): Unit = runTest {
        val parentId = randomString()
        val draft = randomDraftMessage(parentId = parentId, replyMessage = null)
        repos.insertDraftMessage(draft)

        repos.deleteDraftMessage(cid = draft.cid, parentId = parentId)

        repos.selectDraftMessageByParentId(parentId).shouldBeNull()
    }

    @Test
    fun `deleting a channel draft by cid should leave thread drafts of the same channel untouched`(): Unit = runTest {
        val cid = randomCID()
        val parentId = randomString()
        val channelDraft = randomDraftMessage(cid = cid, parentId = null, replyMessage = null)
        val threadDraft = randomDraftMessage(cid = cid, parentId = parentId, replyMessage = null)
        repos.insertDraftMessage(channelDraft)
        repos.insertDraftMessage(threadDraft)

        repos.deleteDraftMessage(cid = cid, parentId = null)

        repos.selectDraftMessagesByCid(cid).shouldBeNull()
        repos.selectDraftMessageByParentId(parentId) shouldBeEqualTo threadDraft
    }

    @Test
    fun `deleting a thread draft should leave the channel draft of the same channel untouched`(): Unit = runTest {
        val cid = randomCID()
        val parentId = randomString()
        val channelDraft = randomDraftMessage(cid = cid, parentId = null, replyMessage = null)
        val threadDraft = randomDraftMessage(cid = cid, parentId = parentId, replyMessage = null)
        repos.insertDraftMessage(channelDraft)
        repos.insertDraftMessage(threadDraft)

        repos.deleteDraftMessage(cid = cid, parentId = parentId)

        repos.selectDraftMessageByParentId(parentId).shouldBeNull()
        repos.selectDraftMessagesByCid(cid) shouldBeEqualTo channelDraft
    }

    @Test
    fun `selecting all drafts should return every stored draft`(): Unit = runTest {
        val channelDraft = randomDraftMessage(parentId = null, replyMessage = null)
        val threadDraft = randomDraftMessage(parentId = randomString(), replyMessage = null)
        repos.insertDraftMessage(channelDraft)
        repos.insertDraftMessage(threadDraft)

        repos.selectDraftMessages() shouldContainSame listOf(channelDraft, threadDraft)
    }

    @Test
    fun `deleting a draft by its id should remove it`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertDraftMessage(draft)

        repos.deleteDraftMessage(draft)

        repos.selectDraftMessagesByCid(draft.cid).shouldBeNull()
    }

    @Test
    fun `a draft the server has now is stored when the channel has no draft`(): Unit = runTest {
        val serverDraft = randomDraftMessage(parentId = null, replyMessage = null)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessagesByCid(serverDraft.cid) shouldBeEqualTo serverDraft
        repos.selectPendingDraftMessages() shouldBeEqualTo emptyList()
    }

    @Test
    fun `a draft the server has now replaces a synced draft`(): Unit = runTest {
        val synced = randomDraftMessage(parentId = null, replyMessage = null)
        val serverDraft = randomDraftMessage(cid = synced.cid, parentId = null, replyMessage = null)
        repos.insertDraftMessage(synced)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessages() shouldContainSame listOf(serverDraft)
    }

    @Test
    fun `a draft the server has now does not replace a draft saved locally`(): Unit = runTest {
        val localDraft = randomDraftMessage(parentId = null, replyMessage = null)
        val serverDraft = randomDraftMessage(cid = localDraft.cid, parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(localDraft)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessagesByCid(localDraft.cid) shouldBeEqualTo localDraft
        repos.selectPendingDraftMessages() shouldContainSame listOf(localDraft)
    }

    @Test
    fun `a draft the server has now does not bring back a draft deleted locally`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertDraftMessage(draft)
        repos.markDraftMessageDeleted(draft)

        repos.insertDraftMessageUnlessPending(draft)

        repos.selectDraftMessagesByCid(draft.cid).shouldBeNull()
        repos.selectDeletedDraftMessages() shouldContainSame listOf(draft)
    }

    @Test
    fun `a thread draft the server has now does not replace a thread draft saved locally`(): Unit = runTest {
        val parentId = randomString()
        val localDraft = randomDraftMessage(parentId = parentId, replyMessage = null)
        val serverDraft = randomDraftMessage(cid = localDraft.cid, parentId = parentId, replyMessage = null)
        repos.insertPendingDraftMessage(localDraft)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessageByParentId(parentId) shouldBeEqualTo localDraft
        repos.selectPendingDraftMessages() shouldContainSame listOf(localDraft)
    }

    @Test
    fun `a thread draft the server has now replaces a synced thread draft`(): Unit = runTest {
        val parentId = randomString()
        val synced = randomDraftMessage(parentId = parentId, replyMessage = null)
        val serverDraft = randomDraftMessage(cid = synced.cid, parentId = parentId, replyMessage = null)
        repos.insertDraftMessage(synced)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessages() shouldContainSame listOf(serverDraft)
    }

    @Test
    fun `a thread draft saved locally does not hold back the channel draft the server has now`(): Unit = runTest {
        val localThreadDraft = randomDraftMessage(parentId = randomString(), replyMessage = null)
        val serverDraft = randomDraftMessage(cid = localThreadDraft.cid, parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(localThreadDraft)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessagesByCid(serverDraft.cid) shouldBeEqualTo serverDraft
    }

    @Test
    fun `a channel draft saved locally does not hold back a thread draft the server has now`(): Unit = runTest {
        val localDraft = randomDraftMessage(parentId = null, replyMessage = null)
        val parentId = randomString()
        val serverDraft = randomDraftMessage(cid = localDraft.cid, parentId = parentId, replyMessage = null)
        repos.insertPendingDraftMessage(localDraft)

        repos.insertDraftMessageUnlessPending(serverDraft)

        repos.selectDraftMessageByParentId(parentId) shouldBeEqualTo serverDraft
    }

    @Test
    fun `a channel loaded from the server does not replace a draft saved locally`(): Unit = runTest {
        val localDraft = randomDraftMessage(cid = "messaging:drafts", parentId = null, replyMessage = null)
        val serverDraft = randomDraftMessage(cid = localDraft.cid, parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(localDraft)

        repos.insertChannel(Channel(type = "messaging", id = "drafts", draftMessage = serverDraft))
        repos.insertChannels(listOf(Channel(type = "messaging", id = "drafts", draftMessage = serverDraft)))

        repos.selectDraftMessagesByCid(localDraft.cid) shouldBeEqualTo localDraft
        repos.selectPendingDraftMessages() shouldContainSame listOf(localDraft)
    }

    @Test
    fun `a draft saved locally should stay visible and pending until stored as synced`(): Unit = runTest {
        val localDraft = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(localDraft)

        repos.selectDraftMessagesByCid(localDraft.cid) shouldBeEqualTo localDraft
        repos.selectPendingDraftMessages() shouldContainSame listOf(localDraft)

        repos.insertDraftMessage(localDraft)

        repos.selectPendingDraftMessages() shouldBeEqualTo emptyList()
    }

    @Test
    fun `a draft deleted locally should be hidden until its deletion reaches the server`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertDraftMessage(draft)

        repos.markDraftMessageDeleted(draft)

        repos.selectDraftMessagesByCid(draft.cid).shouldBeNull()
        repos.selectDraftMessages() shouldBeEqualTo emptyList()
        repos.selectDeletedDraftMessages() shouldContainSame listOf(draft)
        repos.selectPendingDraftMessages() shouldBeEqualTo emptyList()

        repos.deleteDraftMessage(draft)

        repos.selectDeletedDraftMessages() shouldBeEqualTo emptyList()
    }

    @Test
    fun `a thread draft deleted locally should be hidden from its thread`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = randomString(), replyMessage = null)
        repos.insertDraftMessage(draft)

        repos.markDraftMessageDeleted(draft)

        repos.selectDraftMessageByParentId(draft.parentId!!).shouldBeNull()
    }

    @Test
    fun `replacing a placeholder channel should keep its pending draft pending under the server cid`(): Unit = runTest {
        val placeholderCid = "messaging:!members-a, b"
        val serverCid = randomCID()
        val draft = randomDraftMessage(cid = placeholderCid, parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(draft)

        repos.replacePlaceholderChannel(placeholderCid, serverCid)

        repos.selectPendingDraftMessages() shouldContainSame listOf(draft.copy(cid = serverCid))
        repos.selectDraftMessagesByCid(placeholderCid).shouldBeNull()
    }

    @Test
    fun `a draft read back should keep the message it quotes when that message is not stored`(): Unit = runTest {
        // A message without a cid is not stored.
        val quoted = randomMessage(cid = "", poll = randomPoll())
        val draft = randomDraftMessage(parentId = null, replyMessage = quoted)
        val pending = randomDraftMessage(parentId = randomString(), replyMessage = quoted)

        repos.insertDraftMessage(draft)
        repos.insertPendingDraftMessage(pending)

        repos.selectMessage(quoted.id).shouldBeNull()
        repos.selectDraftMessagesByCid(draft.cid)?.replyMessage?.user shouldBeEqualTo quoted.user
        repos.selectDraftMessages().withQuotes() shouldContainSame listOf(draft, pending).withQuotes()
    }

    @Test
    fun `a draft read back should not quote a message that was removed`(): Unit = runTest {
        val cid = randomCID()
        val quoted = randomMessage(cid = cid)
        val draft = randomDraftMessage(cid = cid, parentId = null, replyMessage = quoted)
        repos.insertDraftMessage(draft)

        repos.deleteChannelMessage(quoted)

        repos.selectDraftMessages() shouldBeEqualTo listOf(draft.copy(replyMessage = null))
    }

    @Test
    fun `a draft read back should not quote a message removed with the older messages of its channel`(): Unit =
        runTest {
            val cid = randomCID()
            // Messages without a cid are not stored: these quotes have no message row.
            val removed = randomMessage(cid = "", createdAt = Date(1000))
            val kept = randomMessage(cid = "", createdAt = Date(3000))
            val otherChannel = randomMessage(cid = "", createdAt = Date(1000))
            val drafts = listOf(
                randomDraftMessage(cid = cid, parentId = randomString(), replyMessage = removed),
                randomDraftMessage(cid = cid, parentId = randomString(), replyMessage = kept),
                randomDraftMessage(cid = randomCID(), parentId = randomString(), replyMessage = otherChannel),
            )
            drafts.forEach { repos.insertDraftMessage(it) }

            repos.deleteChannelMessagesBefore(cid, Date(2000))

            repos.selectDraftMessages().withQuotes() shouldContainSame
                listOf(drafts[0].copy(replyMessage = null), drafts[1], drafts[2]).withQuotes()
        }

    @Test
    fun `a stored message should keep its quote when the older messages of its channel are removed`(): Unit = runTest {
        val cid = randomCID()
        val quoted = randomMessage(cid = cid, createdAt = Date(1000), replyTo = null, poll = null)
        val message = randomMessage(cid = cid, createdAt = Date(3000), replyTo = quoted, poll = null)
        repos.insertMessage(message)
        repos.insertDraftMessage(randomDraftMessage(cid = cid, parentId = null, replyMessage = quoted))

        repos.deleteChannelMessagesBefore(cid, Date(2000))

        repos.selectMessage(message.id)?.replyTo?.id shouldBeEqualTo quoted.id
    }

    @Test
    fun `a stored message should not quote a message that was removed`(): Unit = runTest {
        val cid = randomCID()
        val quoted = List(2) { randomMessage(cid = cid, replyTo = null, poll = null) }
        val messages = quoted.map { randomMessage(cid = cid, replyTo = it, poll = null) }
        repos.insertMessages(messages)

        repos.deleteChannelMessage(quoted[0])
        repos.deleteMessages(listOf(quoted[1]))

        messages.map { repos.selectMessage(it.id)?.replyTo } shouldBeEqualTo listOf(null, null)
    }

    @Test
    fun `a draft stored after the message it quotes was removed should not bring the quote back`(): Unit = runTest {
        val cid = randomCID()
        val quoted = List(2) { randomMessage(cid = cid, replyTo = null, poll = null) }
        val messages = quoted.map { randomMessage(cid = cid, replyTo = it, poll = null) }
        repos.insertMessages(messages)
        repos.deleteChannelMessage(quoted[0])
        repos.deleteMessages(listOf(quoted[1]))

        repos.insertDraftMessage(randomDraftMessage(cid = cid, parentId = null, replyMessage = quoted[0]))
        repos.insertPendingDraftMessage(randomDraftMessage(cid = cid, parentId = "thread", replyMessage = quoted[1]))

        messages.map { repos.selectMessage(it.id)?.replyTo } shouldBeEqualTo listOf(null, null)
        db.replyMessageDao().selectByIds(quoted.map(Message::id)) shouldBeEqualTo emptyList()
        repos.selectDraftMessages().map(DraftMessage::replyMessage) shouldBeEqualTo listOf(null, null)
    }

    @Test
    fun `a draft quoting an older copy of a deleted message should not replace its stored quote`(): Unit = runTest {
        val cid = randomCID()
        val quoted = randomMessage(
            cid = cid,
            replyTo = null,
            poll = null,
            updatedAt = Date(1000),
            deletedAt = null,
            deletedForMe = false,
        )
        val deleted = quoted.copy(text = "", deletedAt = Date(2000))
        val message = randomMessage(cid = cid, replyTo = deleted, poll = null)
        repos.insertMessages(listOf(deleted, message))

        repos.insertDraftMessage(randomDraftMessage(cid = cid, parentId = null, replyMessage = quoted))

        repos.selectMessage(message.id)?.replyTo?.deletedAt shouldBeEqualTo Date(2000)
        repos.selectDraftMessages().map { it.replyMessage?.deletedAt } shouldBeEqualTo listOf(Date(2000))
    }

    @Test
    fun `a draft read back should not quote a message removed with every message of its channel`(): Unit = runTest {
        val cid = randomCID()
        val drafts = listOf(
            randomDraftMessage(cid = cid, parentId = randomString(), replyMessage = randomMessage(cid = "")),
            randomDraftMessage(cid = randomCID(), parentId = randomString(), replyMessage = randomMessage(cid = "")),
        )
        drafts.forEach { repos.insertDraftMessage(it) }

        repos.deleteChannelMessages(cid)

        repos.selectDraftMessages().withQuotes() shouldContainSame
            listOf(drafts[0].copy(replyMessage = null), drafts[1]).withQuotes()
    }

    @Test
    fun `a draft read back should keep its quote when the write that removed the quoted message failed`(): Unit =
        runTest {
            val cid = randomCID()
            val movedCid = randomCID()
            val quoted = randomMessage(cid = "", createdAt = Date(1000))
            val draft = randomDraftMessage(cid = cid, parentId = null, replyMessage = quoted)
            repos.insertDraftMessage(draft)
            val writes = listOf<suspend () -> Unit>(
                { repos.deleteChannelMessagesBefore(cid, Date(2000)) },
                { repos.deleteChannelMessages(cid) },
                { repos.clear() },
                { repos.deleteDraftMessage(draft) },
                { repos.insertDraftMessage(draft.copy(replyMessage = quoted.copy(text = randomString()))) },
                {
                    repos.moveChannelDraftMessage(cid, movedCid)
                    repos.deleteChannelMessages(movedCid)
                },
            )

            val draftsAfterEachFailedWrite = writes.map { write ->
                runCatching {
                    repos.write {
                        write()
                        error("failed")
                    }
                }
                repos.selectDraftMessages().withQuotes()
            }

            draftsAfterEachFailedWrite shouldBeEqualTo writes.map { listOf(draft).withQuotes() }
        }

    @Test
    fun `a draft read back should not quote a message that only a failed write kept for it`(): Unit = runTest {
        val quoted = randomMessage(cid = "")
        val draft = randomDraftMessage(parentId = null, replyMessage = quoted)
        repos.insertDraftMessage(draft)
        repos.deleteChannelMessages(draft.cid)

        runCatching {
            repos.write {
                val other = randomDraftMessage(parentId = null, replyMessage = quoted)
                repos.insertDraftMessage(other)
                repos.moveChannelDraftMessage(other.cid, randomCID())
                error("failed")
            }
        }

        repos.selectDraftMessages() shouldBeEqualTo listOf(draft.copy(replyMessage = null))
    }

    @Test
    fun `a failed write should not bring back a quote that an earlier write removed`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = randomMessage(cid = ""))
        repos.insertDraftMessage(draft)
        repos.deleteChannelMessages(draft.cid)

        runCatching { repos.write { error("failed") } }

        repos.selectDraftMessages() shouldBeEqualTo listOf(draft.copy(replyMessage = null))
    }

    @Test
    fun `a draft moved to another channel should not quote a message removed with the messages of that channel`(): Unit =
        runTest {
            val cid = randomCID()
            val movedCid = randomCID()
            val draft = randomDraftMessage(cid = cid, parentId = null, replyMessage = randomMessage(cid = ""))
            repos.insertDraftMessage(draft)
            repos.moveChannelDraftMessage(cid, movedCid)

            repos.deleteChannelMessages(cid)
            val draftsAfterOldChannel = repos.selectDraftMessages().withQuotes()
            repos.deleteChannelMessages(movedCid)

            draftsAfterOldChannel shouldBeEqualTo listOf(draft.copy(cid = movedCid)).withQuotes()
            repos.selectDraftMessages() shouldBeEqualTo listOf(draft.copy(cid = movedCid, replyMessage = null))
        }

    @Test
    fun `every write that removes messages should report one change of the drafts`(): Unit = runTest {
        val message = randomMessage(cid = randomCID())
        val writes = listOf<suspend () -> Unit>(
            { repos.deleteChannelMessagesBefore(message.cid, Date()) },
            { repos.deleteChannelMessages(message.cid) },
            { repos.deleteChannelMessage(message) },
            { repos.deleteMessages(listOf(message)) },
        )
        var changes = 0
        repos.onDraftMessagesChanged { changes++ }

        val changesAfterEachWrite = writes.map { write ->
            write()
            changes
        }

        changesAfterEachWrite shouldBeEqualTo (1..writes.size).toList()
    }

    @Test
    fun `every write that changes a draft should report one change of the drafts`(): Unit = runTest {
        val draft = randomDraftMessage(parentId = null, replyMessage = null)
        val threadDraft = randomDraftMessage(parentId = randomString(), replyMessage = null)
        val writes = listOf<suspend () -> Unit>(
            { repos.insertDraftMessage(draft) },
            { repos.insertPendingDraftMessage(draft) },
            { repos.markDraftMessageDeleted(draft) },
            { repos.deleteDraftMessage(draft) },
            { repos.insertDraftMessageUnlessPending(draft) },
            { repos.moveChannelDraftMessage(draft.cid, randomCID()) },
            { repos.deleteDraftMessage(threadDraft.cid, threadDraft.parentId) },
            { repos.deleteDraftMessage(draft.cid, parentId = null) },
            { repos.clear() },
        )
        var changes = 0
        repos.onDraftMessagesChanged { changes++ }

        val changesAfterEachWrite = writes.map { write ->
            write()
            changes
        }

        changesAfterEachWrite shouldBeEqualTo (1..writes.size).toList()
    }

    @Test
    fun `a write that changes several drafts should report one change of the drafts`(): Unit = runTest {
        var changes = 0
        repos.onDraftMessagesChanged { changes++ }

        repos.write {
            repos.insertDraftMessage(randomDraftMessage(parentId = null, replyMessage = null))
            repos.insertDraftMessage(randomDraftMessage(parentId = null, replyMessage = null))
            changes shouldBeEqualTo 0
        }

        changes shouldBeEqualTo 1
    }

    @Test
    fun `a write that changes no draft should report no change of the drafts`(): Unit = runTest {
        val pending = randomDraftMessage(parentId = null, replyMessage = null)
        repos.insertPendingDraftMessage(pending)
        var changes = 0
        repos.onDraftMessagesChanged { changes++ }

        repos.insertUsers(listOf(randomUser()))
        repos.insertDraftMessageUnlessPending(pending.copy(text = randomString()))
        repos.selectDraftMessages()

        changes shouldBeEqualTo 0
    }

    @Test
    fun `a failed write should report no change of the drafts, and neither should the next write`(): Unit = runTest {
        var changes = 0
        repos.onDraftMessagesChanged { changes++ }

        runCatching {
            repos.write {
                repos.insertDraftMessage(randomDraftMessage(parentId = null, replyMessage = null))
                error("failed")
            }
        }
        repos.insertUsers(listOf(randomUser()))

        changes shouldBeEqualTo 0
        repos.selectDraftMessages() shouldBeEqualTo emptyList()
    }

    // A quote read back without a message row has only the fields of a quoted message.
    private fun List<DraftMessage>.withQuotes(): List<Pair<DraftMessage, Pair<String, String?>?>> =
        map { it.copy(replyMessage = null) to it.replyMessage?.let { quoted -> quoted.text to quoted.poll?.id } }
}
