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

package io.getstream.chat.android.compose.viewmodel.search

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.ui.common.feature.search.UnifiedSearchController
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class UnifiedSearchViewModelTest {

    @Test
    fun `a second person tap while the first one is looking up is ignored`() = runTest {
        val chatClient: ChatClient = mock()
        val response = CompletableDeferred<Result<List<Channel>>>()
        whenever(chatClient.getCurrentUser()) doReturn randomUser()
        whenever(chatClient.queryChannels(any())) doReturn DeferredCall(response)
        val sut = UnifiedSearchViewModel(
            controller = UnifiedSearchController(chatClient = chatClient, scope = testCoroutines.scope),
            previewItemCount = 3,
            user = MutableStateFlow(null),
        )
        val results = mutableListOf<Result<List<Channel>>>()
        val user = randomUser()

        val firstStarted = sut.findDirectChannel(user, results::add)
        val secondStarted = sut.findDirectChannel(user, results::add)
        val channel = randomChannel()
        response.complete(Result.Success(listOf(channel)))

        verify(chatClient, times(1)).queryChannels(any())
        assertEquals(listOf(Result.Success(listOf(channel))), results)
        assertTrue(firstStarted)
        assertFalse(secondStarted)
    }

    @Test
    fun `a cancelled person lookup drops its result and lets a new lookup start`() = runTest {
        val chatClient: ChatClient = mock()
        val response = CompletableDeferred<Result<List<Channel>>>()
        whenever(chatClient.getCurrentUser()) doReturn randomUser()
        whenever(chatClient.queryChannels(any())) doReturn DeferredCall(response)
        val sut = UnifiedSearchViewModel(
            controller = UnifiedSearchController(chatClient = chatClient, scope = testCoroutines.scope),
            previewItemCount = 3,
            user = MutableStateFlow(null),
        )
        val results = mutableListOf<Result<List<Channel>>>()
        val user = randomUser()

        sut.findDirectChannel(user, results::add)
        sut.cancelDirectChannelLookup()
        response.complete(Result.Success(listOf(randomChannel())))
        val restarted = sut.findDirectChannel(user) {}

        assertEquals(emptyList<Result<List<Channel>>>(), results)
        assertTrue(restarted)
    }

    /**
     * A call whose result comes from [result], when the test completes it. Like a request that keeps running, it still
     * returns its result when the coroutine that waits for it is cancelled.
     */
    private class DeferredCall<T : Any>(private val result: CompletableDeferred<Result<T>>) : Call<T> {
        override fun execute(): Result<T> = error("Not used")
        override fun enqueue(callback: Call.Callback<T>) = error("Not used")
        override fun cancel() = Unit
        override suspend fun await(): Result<T> = withContext(NonCancellable) { result.await() }
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
