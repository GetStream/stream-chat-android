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

package io.getstream.chat.android.client.scope

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch

internal class SerialDispatcherTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `coroutines on a multi-threaded dispatcher run in launch order`() = runBlocking<Unit> {
        val dispatcher = scope.serialDispatcher()
        val started = mutableListOf<Int>()

        val jobs = List(COUNT) { index -> scope.launch(dispatcher) { started += index } }
        withTimeout(TIMEOUT) { jobs.joinAll() }

        started shouldBeEqualTo List(COUNT) { it }
    }

    @Test
    fun `a blocked view does not hold up another view`() = runBlocking<Unit> {
        val release = CountDownLatch(1)
        val blocked = scope.launch(scope.serialDispatcher()) { release.await() }

        try {
            val other = scope.launch(scope.serialDispatcher()) { }
            withTimeout(TIMEOUT) { other.join() }
        } finally {
            release.countDown()
        }
        blocked.join()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a dispatcher that runs coroutines in place is used as it is`() {
        val unconfined = UnconfinedTestDispatcher()
        val testScope = TestScope(unconfined)
        val started = mutableListOf<Int>()

        val dispatcher = testScope.serialDispatcher()
        repeat(3) { index -> testScope.launch(dispatcher) { started += index } }

        dispatcher shouldBeEqualTo unconfined
        started shouldBeEqualTo listOf(0, 1, 2)
    }

    private companion object {
        private const val COUNT = 5_000
        private const val TIMEOUT = 10_000L
    }
}
