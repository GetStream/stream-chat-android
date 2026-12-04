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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.BuildConfig
import io.getstream.chat.android.client.internal.offline.repository.domain.syncState.internal.SyncStateEntity
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldNotBeNull
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class WriteOutsideStoreCheckTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Job())
    private val id = randomString()
    private lateinit var database: ChatDatabase
    private lateinit var store: ChatStore

    @Before
    fun setUp() {
        // The check is installed in debug builds of the SDK only.
        assumeTrue(BuildConfig.DEBUG)
        database = ChatDatabase.getDatabase(context, randomString())
        store = DatabaseRepositoryFactory(database, randomUser(), scope, emptySet()).store
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `a change inside a store write is stored`() = runCheckTest {
        store.write { insert(id) }

        select(id).shouldNotBeNull()
    }

    @Test
    fun `an insert outside a store write fails and stores nothing`() = runCheckTest {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { insert(id) }
        }

        select(id) shouldBeEqualTo null
    }

    @Test
    fun `a delete outside a store write fails and deletes nothing`() = runCheckTest {
        store.write { insert(id) }

        assertThrows(IllegalStateException::class.java) {
            runBlocking { database.syncStateDao().deleteAll() }
        }

        select(id).shouldNotBeNull()
    }

    @Test
    fun `a change after a store write ended fails`() = runCheckTest {
        store.write { insert(randomString()) }

        assertThrows(IllegalStateException::class.java) {
            runBlocking { insert(id) }
        }
    }

    private fun runCheckTest(testBody: suspend () -> Unit) {
        // A deadlock fails the test instead of hanging it.
        runBlocking { withTimeout(TIMEOUT_MILLIS) { testBody() } }
    }

    private suspend fun insert(id: String) = database.syncStateDao().insert(SyncStateEntity(userId = id))

    private suspend fun select(id: String) = database.syncStateDao().select(id)

    private companion object {
        private const val TIMEOUT_MILLIS = 10_000L
    }
}
