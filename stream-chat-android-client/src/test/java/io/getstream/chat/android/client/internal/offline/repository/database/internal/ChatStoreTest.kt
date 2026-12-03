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

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.domain.syncState.internal.SyncStateEntity
import io.getstream.chat.android.randomString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldNotBeNull
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A [ChatStore] with no database behind it: its writes run one at a time, but in no transaction. */
internal fun testChatStore(): ChatStore = ChatStore { block -> block() }

/** A [store] with no database behind it that counts its writes and tells whether one is running. */
internal class WriteRecorder {

    var writes = 0
        private set

    var isWriting = false
        private set

    val store = ChatStore { block ->
        writes++
        isWriting = true
        try {
            block()
        } finally {
            isWriting = false
        }
    }
}

@RunWith(AndroidJUnit4::class)
internal class ChatStoreTest {

    private lateinit var database: ChatDatabase
    private lateinit var store: ChatStore
    private val firstId = randomString()
    private val secondId = randomString()

    @Before
    fun setUp() {
        database = createRoomDB()
        store = ChatStore { block -> database.withTransaction { block() } }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a write stores its rows and returns its result`() = runStoreTest {
        val result = store.write {
            insert(firstId)
            firstId
        }

        result shouldBeEqualTo firstId
        select(firstId).shouldNotBeNull()
    }

    @Test
    fun `a write that throws stores nothing`() = runStoreTest {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                store.write {
                    insert(firstId)
                    error("failed")
                }
            }
        }

        select(firstId) shouldBeEqualTo null
    }

    @Test
    fun `a write inside another one is stored with it`() = runStoreTest {
        store.write {
            insert(firstId)
            store.write { insert(secondId) }
        }

        select(firstId).shouldNotBeNull()
        select(secondId).shouldNotBeNull()
    }

    @Test
    fun `a write inside another one runs once when it returns null`() = runStoreTest {
        var runs = 0

        val result = store.write {
            store.write<String?> {
                runs++
                null
            }
        }

        result shouldBeEqualTo null
        runs shouldBeEqualTo 1
    }

    @Test
    fun `a write called from a child coroutine of another one joins it`() = runStoreTest {
        store.write {
            coroutineScope { async { store.write { insert(firstId) } }.await() }
        }

        select(firstId).shouldNotBeNull()
    }

    @Test
    fun `a caught failure of a write inside another one fails the whole write`() = runStoreTest {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                store.write {
                    insert(firstId)
                    runCatching {
                        store.write {
                            insert(secondId)
                            error("failed")
                        }
                    }
                }
            }
        }

        select(firstId) shouldBeEqualTo null
        select(secondId) shouldBeEqualTo null
    }

    @Test
    fun `a write after a failed one is stored`() = runStoreTest {
        runCatching { store.write { error("failed") } }

        store.write { insert(firstId) }

        select(firstId).shouldNotBeNull()
    }

    @Test
    fun `a write that throws calls the rollback listeners`() = runStoreTest {
        var rollbacks = 0
        store.onRollback { rollbacks++ }
        store.write { insert(firstId) }
        rollbacks shouldBeEqualTo 0

        runCatching { store.write { error("failed") } }

        rollbacks shouldBeEqualTo 1
    }

    @Test
    fun `a stored write calls the commit listeners and a write that throws does not`() = runStoreTest {
        var commits = 0
        store.onCommit { commits++ }

        store.write { insert(firstId) }
        commits shouldBeEqualTo 1

        runCatching { store.write { error("failed") } }

        commits shouldBeEqualTo 1
    }

    @Test
    fun `the commit listeners of a write run once, after the writes inside it and before the next write`() =
        runStoreTest {
            val store = testChatStore()
            val steps = mutableListOf<String>()
            store.onCommit { steps += "commit" }
            val firstStarted = CompletableDeferred<Unit>()
            val firstResumed = CompletableDeferred<Unit>()
            val first = launch {
                store.write {
                    firstStarted.complete(Unit)
                    firstResumed.await()
                    store.write { steps += "first inner" }
                    steps += "first"
                }
            }
            firstStarted.await()
            val second = launch { store.write { steps += "second" } }

            firstResumed.complete(Unit)
            first.join()
            second.join()

            steps shouldBeEqualTo listOf("first inner", "first", "commit", "second", "commit")
        }

    @Test
    fun `only the coroutines of a running write are inside it`() = runStoreTest {
        val other = testChatStore()
        store.isInWrite() shouldBeEqualTo false

        store.write {
            store.isInWrite() shouldBeEqualTo true
            other.isInWrite() shouldBeEqualTo false
            coroutineScope { launch { store.isInWrite() shouldBeEqualTo true } }
        }

        store.isInWrite() shouldBeEqualTo false
    }

    @Test
    fun `a coroutine that keeps the context of an ended write is not inside it`() = runStoreTest {
        val writeContext = store.write { currentCoroutineContext() }

        withContext(writeContext.minusKey(Job)) { store.isInWrite() } shouldBeEqualTo false
    }

    @Test
    fun `a write whose caller is cancelled is still stored`() = runStoreTest {
        val started = CompletableDeferred<Unit>()
        val resumed = CompletableDeferred<Unit>()
        val caller = launch {
            store.write {
                started.complete(Unit)
                resumed.await()
                insert(firstId)
            }
        }
        started.await()

        caller.cancel()
        resumed.complete(Unit)
        caller.join()

        select(firstId).shouldNotBeNull()
    }

    @Test
    fun `writes run one at a time`() = runStoreTest {
        // No database, whose transactions would run one at a time on their own.
        val store = testChatStore()
        val steps = mutableListOf<String>()
        val firstStarted = CompletableDeferred<Unit>()
        val firstResumed = CompletableDeferred<Unit>()
        val first = launch {
            store.write {
                steps += "first started"
                firstStarted.complete(Unit)
                firstResumed.await()
                steps += "first ended"
            }
        }
        firstStarted.await()
        val second = launch { store.write { steps += "second" } }

        firstResumed.complete(Unit)
        first.join()
        second.join()

        steps shouldBeEqualTo listOf("first started", "first ended", "second")
    }

    @Test
    fun `a write to a closed store is refused without running`() = runStoreTest {
        var runs = 0
        store.close()

        assertThrows(StoreClosedException::class.java) {
            runBlocking { store.write { runs++ } }
        }

        runs shouldBeEqualTo 0
    }

    @Test
    fun `close stores its last write after the running one and refuses the one waiting behind it`() = runStoreTest {
        val started = CompletableDeferred<Unit>()
        val resumed = CompletableDeferred<Unit>()
        val running = launch {
            store.write {
                started.complete(Unit)
                resumed.await()
                insert(firstId)
            }
        }
        started.await()
        val closing = launch(start = CoroutineStart.UNDISPATCHED) { store.close { deleteAll() } }
        val late = async(start = CoroutineStart.UNDISPATCHED) { runCatching { store.write { insert(secondId) } } }

        resumed.complete(Unit)
        running.join()
        closing.join()

        (late.await().exceptionOrNull() is StoreClosedException) shouldBeEqualTo true
        select(firstId) shouldBeEqualTo null
        select(secondId) shouldBeEqualTo null
    }

    @Test
    fun `a store whose last write fails is closed`() = runStoreTest {
        runCatching { store.close { error("failed") } }

        assertThrows(StoreClosedException::class.java) {
            runBlocking { store.write { insert(firstId) } }
        }
    }

    @Test
    fun `a closed store runs no second last write`() = runStoreTest {
        var runs = 0
        store.close { runs++ }

        store.close { runs++ }

        runs shouldBeEqualTo 1
    }

    @Test
    fun `close inside a write of the store fails instead of waiting for it`() = runStoreTest {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { store.write { store.close() } }
        }

        store.write { insert(firstId) }
        select(firstId).shouldNotBeNull()
    }

    @Test
    fun `a refused write ends its coroutine without failing its scope`() = runStoreTest {
        store.close()
        var failure: Throwable? = null
        val scope = CoroutineScope(Job() + CoroutineExceptionHandler { _, throwable -> failure = throwable })

        val late = scope.launch { store.write { insert(firstId) } }
        late.join()

        late.isCancelled shouldBeEqualTo true
        scope.isActive shouldBeEqualTo true
        failure shouldBeEqualTo null
    }

    @Test
    fun `a write that waits longer than the slow wait runs after the running one`() = runStoreTest {
        val store = ChatStore(slowWaitMillis = 1) { block -> block() }
        val steps = mutableListOf<String>()
        val firstStarted = CompletableDeferred<Unit>()
        val first = launch {
            store.write {
                steps += "first started"
                firstStarted.complete(Unit)
                delay(SLOW_WRITE_MILLIS)
                steps += "first ended"
            }
        }
        firstStarted.await()

        store.write { steps += "second" }
        first.join()

        steps shouldBeEqualTo listOf("first started", "first ended", "second")
        store.write { steps += "third" }
        steps.last() shouldBeEqualTo "third"
    }

    private fun runStoreTest(testBody: suspend CoroutineScope.() -> Unit) {
        // A deadlock fails the test instead of hanging it. A write cannot be cancelled, so the wait is outside it.
        val body = CoroutineScope(Dispatchers.Default.limitedParallelism(1)).async { testBody() }
        try {
            runBlocking { withTimeout(TIMEOUT_MILLIS) { body.await() } }
        } finally {
            body.cancel()
        }
    }

    private suspend fun insert(id: String) = database.syncStateDao().insert(SyncStateEntity(userId = id))

    private suspend fun select(id: String) = database.syncStateDao().select(id)

    private suspend fun deleteAll() = database.syncStateDao().deleteAll()

    private companion object {
        private const val TIMEOUT_MILLIS = 10_000L
        private const val SLOW_WRITE_MILLIS = 100L
    }
}
