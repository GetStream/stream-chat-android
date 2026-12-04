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

import io.getstream.chat.android.client.BuildConfig
import io.getstream.log.taggedLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Runs the writes to a user's database one at a time, each in one transaction.
 *
 * A [write] is not cancelled with its caller, so a cancelled request still stores what it started to store. A [write]
 * called inside another one joins it. If any of them throws, also one whose exception was caught, the outer [write]
 * throws at its end and nothing is stored.
 *
 * A [write] must not wait for work that writes from another coroutine: that write waits for this one to end.
 *
 * After [close] a [write] throws [StoreClosedException].
 *
 * @param slowWaitMillis How long a write waits for the running one before an error is logged, or null to never log.
 * @param runInTransaction Runs a block in one database transaction, committed unless the block throws.
 */
internal class ChatStore(
    private val slowWaitMillis: Long? = SLOW_WAIT_MILLIS.takeIf { BuildConfig.DEBUG },
    private val runInTransaction: suspend (block: suspend () -> Unit) -> Unit,
) {

    private val logger by taggedLogger("Chat:Store")
    private val mutex = Mutex()

    @Volatile
    private var isClosed = false
    private val commitListeners = CopyOnWriteArrayList<() -> Unit>()
    private val rollbackListeners = CopyOnWriteArrayList<() -> Unit>()

    /**
     * Calls [listener] after a write is stored and before the next one starts, so memory can follow the database.
     * A listener must not throw.
     */
    fun onCommit(listener: () -> Unit) {
        commitListeners += listener
    }

    /**
     * Calls [listener] when a write fails and nothing of it is stored, so memory that ran ahead of the database
     * can be dropped.
     */
    fun onRollback(listener: () -> Unit) {
        rollbackListeners += listener
    }

    /** Whether the caller runs inside a [write] of this store. */
    suspend fun isInWrite(): Boolean = openWrite() != null

    suspend fun <T> write(block: suspend () -> T): T {
        val openWrite = openWrite()
        if (openWrite != null) return openWrite.join(block)
        return withContext(NonCancellable) {
            withWriteLock {
                if (isClosed) throw StoreClosedException()
                writeInTransaction(block)
            }
        }
    }

    /**
     * Runs [lastWrite] as the last write of the store, also when it fails.
     */
    suspend fun close(lastWrite: suspend () -> Unit = {}) {
        check(openWrite() == null) { "A store cannot be closed from inside one of its writes" }
        withContext(NonCancellable) {
            withWriteLock {
                if (isClosed) return@withWriteLock
                try {
                    writeInTransaction(lastWrite)
                } finally {
                    isClosed = true
                }
            }
        }
    }

    private suspend fun openWrite(): OpenWrite? =
        currentCoroutineContext()[OpenWrite]?.takeIf { it.store === this && it.isOpen }

    private suspend fun <T> withWriteLock(block: suspend () -> T): T {
        lock()
        try {
            return block()
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun lock() {
        val slowWait = slowWaitMillis ?: return mutex.lock()
        if (mutex.tryLock()) return
        coroutineScope {
            val slowWaitLog = launch {
                delay(slowWait)
                logger.e { "[write] waited ${slowWait}ms for the running write, which may be waiting for this one" }
            }
            mutex.lock()
            slowWaitLog.cancel()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> writeInTransaction(block: suspend () -> T): T {
        val write = OpenWrite(this)
        var result: Result<T>? = null
        try {
            runInTransaction {
                result = Result.success(withContext(write) { block() })
                write.failure?.let { throw it }
            }
        } catch (e: Throwable) {
            rollbackListeners.forEach { it() }
            throw e
        } finally {
            write.isOpen = false
        }
        commitListeners.forEach { it() }
        return checkNotNull(result) { "The transaction ended without running the write" }.getOrThrow()
    }

    /** Marks the coroutines of a running [write], so the writes they call join it. */
    private class OpenWrite(val store: ChatStore) : AbstractCoroutineContextElement(Key) {

        @Volatile
        var isOpen = true

        /** The first failure of a joined write. It fails the whole write, as the transaction cannot commit a part. */
        @Volatile
        var failure: Throwable? = null

        @Suppress("TooGenericExceptionCaught")
        suspend fun <T> join(block: suspend () -> T): T =
            try {
                block()
            } catch (e: Throwable) {
                if (failure == null) failure = e
                throw e
            }

        companion object Key : CoroutineContext.Key<OpenWrite>
    }

    private companion object {
        private const val SLOW_WAIT_MILLIS = 10_000L
    }
}

/**
 * Thrown by a write to a closed [ChatStore]. As a cancellation, it ends the coroutine of a late write without failing
 * its scope.
 */
internal class StoreClosedException : CancellationException("The store is closed")

/**
 * Runs [block] as one write of the store, or directly when the repositories have no database and so no store.
 */
internal suspend fun <T> ChatStore?.writeOrRun(block: suspend () -> T): T =
    if (this != null) write(block) else block()
