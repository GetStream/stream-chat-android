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

package io.getstream.chat.android.client.internal.offline.repository.database.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.randomThreadEntity
import io.getstream.chat.android.client.internal.offline.randomUserEntity
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class InChunksTest {

    private lateinit var database: ChatDatabase

    @Before
    fun setUp() {
        database = createRoomDB()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `selectInChunks selects at most 999 values at a time and returns the rows of every chunk`() {
        val chunkSizes = mutableListOf<Int>()

        val rows = (1..MANY).toList().selectInChunks { chunk ->
            chunkSizes += chunk.size
            chunk.map { it * 2 }
        }

        chunkSizes shouldBeEqualTo listOf(999, 999, 2)
        rows shouldBeEqualTo (1..MANY).map { it * 2 }
    }

    @Test
    fun `selectInChunks of no values selects nothing`() {
        var selects = 0

        val rows = emptyList<Int>().selectInChunks { chunk ->
            selects++
            chunk
        }

        rows shouldBeEqualTo emptyList()
        selects shouldBeEqualTo 0
    }

    @Test
    fun `users are selected by more ids than one statement can bind`() = runTest {
        val users = (1..3).map { randomUserEntity(id = "user-$it") }
        database.userDao().insertMany(users)

        val selected = database.userDao().select(unknownIds() + users.map { it.id })

        selected.map { it.id }.toSet() shouldBeEqualTo users.map { it.id }.toSet()
    }

    @Test
    fun `threads are selected by more ids than one statement can bind`() = runTest {
        val threads = (1..3).map { randomThreadEntity(parentMessageId = "thread-$it") }
        database.threadDao().insertThreads(threads)

        val selected = database.threadDao().selectThreads(unknownIds() + threads.map { it.parentMessageId })

        selected.map { it.parentMessageId }.toSet() shouldBeEqualTo threads.map { it.parentMessageId }.toSet()
    }

    // More ids than the SQLite of the tests binds in one statement, which is more than the oldest devices do.
    private fun unknownIds() = (1..MORE_THAN_THE_TEST_SQLITE_BINDS).map { "unknown-$it" }

    private companion object {
        private const val MANY = 2000
        private const val MORE_THAN_THE_TEST_SQLITE_BINDS = 40_000
    }
}
