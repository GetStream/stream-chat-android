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

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.randomUserEntity
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBe
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldNotBe
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class ChatDatabaseInMemoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `the in-memory database of a user is one database that has no file`() = runTest {
        val database = ChatDatabase.getInMemoryDatabase(context, "in-memory-user")

        ChatDatabase.getInMemoryDatabase(context, "in-memory-user") shouldBe database
        database.openHelper.databaseName shouldBeEqualTo null
        context.databaseList().toList() shouldBeEqualTo emptyList()
    }

    @Test
    fun `the in-memory databases of two users share no rows`() = runTest {
        val user = randomUserEntity()
        val first = ChatDatabase.getInMemoryDatabase(context, "in-memory-first")
        val second = ChatDatabase.getInMemoryDatabase(context, "in-memory-second")

        val insert = suspend { first.withTransaction { first.userDao().insertMany(listOf(user)) } }
        // As a store write, which the debug check on the database requires.
        first.writeCheck?.duringWrite { insert() } ?: insert()

        second shouldNotBe first
        first.userDao().select(user.id) shouldBeEqualTo user
        second.userDao().select(user.id) shouldBeEqualTo null
    }
}
