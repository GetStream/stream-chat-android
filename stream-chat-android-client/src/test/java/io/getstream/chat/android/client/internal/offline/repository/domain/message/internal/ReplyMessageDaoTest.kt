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
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomMessage
import kotlinx.coroutines.runBlocking
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class ReplyMessageDaoTest {

    private lateinit var database: ChatDatabase
    private lateinit var replyMessageDao: ReplyMessageDao

    @Before
    fun setUp() {
        database = createRoomDB()
        replyMessageDao = database.replyMessageDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a quoted message stored again keeps its attachments`(): Unit = runBlocking {
        val quoted = randomMessage(attachments = listOf(randomAttachment(), randomAttachment())).toReplyEntity()
        replyMessageDao.insert(listOf(quoted))

        replyMessageDao.insert(listOf(quoted))

        replyMessageDao.selectById(quoted.replyMessageInnerEntity.id)?.attachments?.size shouldBeEqualTo 2
    }

    @Test
    fun `a quoted message stored again without an attachment loses it`(): Unit = runBlocking {
        val message = randomMessage(attachments = listOf(randomAttachment(), randomAttachment()))
        replyMessageDao.insert(listOf(message.toReplyEntity()))

        replyMessageDao.insert(listOf(message.copy(attachments = message.attachments.take(1)).toReplyEntity()))

        replyMessageDao.selectById(message.id)?.attachments?.size shouldBeEqualTo 1
    }
}
