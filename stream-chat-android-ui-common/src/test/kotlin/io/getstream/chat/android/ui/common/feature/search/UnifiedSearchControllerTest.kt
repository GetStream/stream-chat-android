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

package io.getstream.chat.android.ui.common.feature.search

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.DistinctFilterObject
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllResult
import io.getstream.chat.android.models.SearchAllSection
import io.getstream.chat.android.models.SearchAllSectionError
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomGenericError
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchSection
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchState
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
internal class UnifiedSearchControllerTest {

    @Test
    fun `initial state is empty`() = runTest {
        val sut = Fixture().get(backgroundScope)

        assertEquals(UnifiedSearchState(), sut.state.value)
    }

    @Test
    fun `a query of 3 or more characters is searched 300 ms after typing pauses`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        sut.setQuery("  mateo ")
        advanceTimeBy(299)
        runCurrent()
        assertTrue(fixture.requests.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(
            listOf(Request("mateo", setOf(SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES), null, null, false)),
            fixture.requests,
        )
        assertEquals(UnifiedSearchState(query = "mateo", isLoading = true), sut.state.value)
    }

    @Test
    fun `a query of 1 or 2 characters is searched 500 ms after typing pauses`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        sut.setQuery("ma")
        advanceTimeBy(499)
        runCurrent()
        assertTrue(fixture.requests.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, fixture.requests.size)
    }

    @Test
    fun `the results fill every requested section`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(
            backgroundScope,
            sections = listOf(SearchAllEntity.USERS, SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES),
            channelsMatchMemberNames = true,
        )
        val users = listOf(randomUser())
        val channels = listOf(randomChannel())
        val messages = listOf(randomMessage())

        search(sut, "mateo")
        fixture.calls.single().complete(
            SearchAllResult(
                users = SearchAllSection(items = users, next = "users-next"),
                channels = SearchAllSection(items = channels),
                messages = SearchAllSection(items = messages, next = "messages-next"),
            ),
        )
        runCurrent()

        assertEquals(
            setOf(SearchAllEntity.USERS, SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES),
            fixture.requests.single().entities,
        )
        assertTrue(fixture.requests.single().channelsMatchMemberNames)
        assertEquals(
            UnifiedSearchState(
                query = "mateo",
                users = UnifiedSearchSection(items = users, next = "users-next"),
                channels = UnifiedSearchSection(items = channels),
                messages = UnifiedSearchSection(items = messages, next = "messages-next"),
            ),
            sut.state.value,
        )
    }

    @Test
    fun `a new query cancels the request of the previous one and ignores its result`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        search(sut, "mateo bianchi")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()))))
        runCurrent()

        assertTrue(fixture.calls[0].isCancelled)
        assertFalse(fixture.calls[1].isCancelled)
        assertEquals(UnifiedSearchState(query = "mateo bianchi", isLoading = true), sut.state.value)
    }

    @Test
    fun `typing again before the pause cancels the pending search`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        sut.setQuery("mat")
        advanceTimeBy(200)
        sut.setQuery("mateo")
        advanceTimeBy(300)
        runCurrent()

        assertEquals(listOf("mateo"), fixture.requests.map(Request::query))
    }

    @Test
    fun `a query that only adds whitespace is not searched again`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        search(sut, "mateo ")

        assertEquals(1, fixture.requests.size)
        assertFalse(fixture.calls.single().isCancelled)
    }

    @Test
    fun `a blank query clears the results right away and cancels the request`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        sut.setQuery("  ")

        assertTrue(fixture.calls.single().isCancelled)
        assertEquals(UnifiedSearchState(), sut.state.value)
    }

    @Test
    fun `a failed request fails the whole search and retry searches again right away`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        fixture.calls[0].fail()
        runCurrent()
        assertEquals(UnifiedSearchState(query = "mateo", isFailed = true), sut.state.value)

        sut.retry()
        runCurrent()
        assertEquals(2, fixture.requests.size)
        assertEquals(UnifiedSearchState(query = "mateo", isLoading = true), sut.state.value)
    }

    @Test
    fun `a search waits until the user is connected`() = runTest {
        val fixture = Fixture()
        fixture.initializationState.value = InitializationState.INITIALIZING
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        assertEquals(0, fixture.requests.size)
        assertEquals(UnifiedSearchState(query = "mateo", isLoading = true), sut.state.value)

        fixture.initializationState.value = InitializationState.COMPLETE
        runCurrent()
        assertEquals(listOf("mateo"), fixture.requests.map(Request::query))
    }

    @Test
    fun `a search fails without a connected user`() = runTest {
        val fixture = Fixture()
        fixture.user.value = null
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")

        assertEquals(0, fixture.requests.size)
        assertEquals(UnifiedSearchState(query = "mateo", isFailed = true), sut.state.value)
    }

    @Test
    fun `a failed section is visible unless it is unsupported`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)

        search(sut, "mateo")
        fixture.calls.single().complete(
            SearchAllResult(
                channels = SearchAllSection(error = sectionError(SearchAllSectionError.Code.UNSUPPORTED)),
                messages = SearchAllSection(error = sectionError(SearchAllSectionError.Code.BACKEND_TIMEOUT)),
            ),
        )
        runCurrent()

        assertFalse(sut.state.value.channels!!.isVisible)
        assertTrue(sut.state.value.messages!!.isVisible)
    }

    @Test
    fun `retrying a section requests only that section and replaces it`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        val channels = listOf(randomChannel())
        val messages = listOf(randomMessage())
        search(sut, "mateo")
        fixture.calls[0].complete(
            SearchAllResult(
                channels = SearchAllSection(items = channels),
                messages = SearchAllSection(error = sectionError(SearchAllSectionError.Code.BACKEND_TIMEOUT)),
            ),
        )
        runCurrent()

        sut.retry(SearchAllEntity.MESSAGES)
        runCurrent()
        assertTrue(sut.state.value.messages!!.isReloading)
        assertEquals(Request("mateo", setOf(SearchAllEntity.MESSAGES), null, null, false), fixture.requests[1])

        fixture.calls[1].complete(SearchAllResult(messages = SearchAllSection(items = messages, next = "next")))
        runCurrent()
        assertEquals(
            UnifiedSearchState(
                query = "mateo",
                channels = UnifiedSearchSection(items = channels),
                messages = UnifiedSearchSection(items = messages, next = "next"),
            ),
            sut.state.value,
        )
    }

    @Test
    fun `a section that fails again keeps its error`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        val error = sectionError(SearchAllSectionError.Code.BACKEND_UNAVAILABLE)
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(channels = SearchAllSection(), messages = SearchAllSection(error = error)))
        runCurrent()

        sut.retry(SearchAllEntity.MESSAGES)
        runCurrent()
        fixture.calls[1].fail()
        runCurrent()

        assertEquals(UnifiedSearchSection<Any>(error = error), sut.state.value.messages)
    }

    @Test
    fun `a section without an error is not requested again`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(channels = SearchAllSection(), messages = SearchAllSection()))
        runCurrent()

        sut.retry(SearchAllEntity.MESSAGES)
        runCurrent()

        assertEquals(1, fixture.requests.size)
    }

    @Test
    fun `loading more requests the next page of the section and adds it without duplicates`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        val first = randomMessage()
        val second = randomMessage()
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(items = listOf(first), next = "cursor")))
        runCurrent()

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()
        assertTrue(sut.state.value.messages!!.isLoadingMore)
        assertEquals(
            Request("mateo", setOf(SearchAllEntity.MESSAGES), 30, mapOf(SearchAllEntity.MESSAGES to "cursor"), false),
            fixture.requests[1],
        )

        fixture.calls[1].complete(SearchAllResult(messages = SearchAllSection(items = listOf(first, second))))
        runCurrent()
        assertEquals(UnifiedSearchSection(items = listOf(first, second)), sut.state.value.messages)
    }

    @Test
    fun `the search and the section requests ask for the members of message channels when enabled`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope, messagesIncludeMembers = true)
        search(sut, "mateo")
        fixture.calls[0].complete(
            SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()), next = "cursor")),
        )
        runCurrent()

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()

        assertEquals(listOf(true, true), fixture.requests.map(Request::messagesIncludeMembers))
    }

    @Test
    fun `a section without a next page loads nothing more`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()))))
        runCurrent()

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()

        assertEquals(1, fixture.requests.size)
    }

    @Test
    fun `a failed next page keeps the results and can be loaded again`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        val messages = listOf(randomMessage())
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(items = messages, next = "cursor")))
        runCurrent()

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()
        fixture.calls[1].complete(
            SearchAllResult(messages = SearchAllSection(error = sectionError(SearchAllSectionError.Code.BACKEND_TIMEOUT))),
        )
        runCurrent()
        assertEquals(
            UnifiedSearchSection(items = messages, next = "cursor", isLoadMoreFailed = true),
            sut.state.value.messages,
        )

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()
        assertEquals(3, fixture.requests.size)
        assertEquals(
            UnifiedSearchSection(items = messages, next = "cursor", isLoadingMore = true),
            sut.state.value.messages,
        )
    }

    @Test
    fun `a next page whose request fails keeps the results and can be loaded again`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        val messages = listOf(randomMessage())
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(items = messages, next = "cursor")))
        runCurrent()

        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()
        fixture.calls[1].fail()
        runCurrent()

        assertEquals(
            UnifiedSearchSection(items = messages, next = "cursor", isLoadMoreFailed = true),
            sut.state.value.messages,
        )
    }

    @Test
    fun `a new query cancels the requests of the sections`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        search(sut, "mateo")
        fixture.calls[0].complete(
            SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()), next = "cursor")),
        )
        runCurrent()
        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()

        sut.setQuery("")

        assertTrue(fixture.calls[1].isCancelled)
    }

    @Test
    fun `the users section is not requested again when users are not searched`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        search(sut, "mateo")
        fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection()))
        runCurrent()

        sut.retry(SearchAllEntity.USERS)
        sut.loadMore(SearchAllEntity.USERS)
        runCurrent()

        assertEquals(1, fixture.requests.size)
    }

    @Test
    fun `the sections are searched in the given order, without repeats or unsupported entities`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(
            backgroundScope,
            sections = listOf(
                SearchAllEntity.MESSAGES,
                SearchAllEntity("polls"),
                SearchAllEntity.USERS,
                SearchAllEntity.MESSAGES,
            ),
        )

        search(sut, "mateo")

        assertEquals(listOf(SearchAllEntity.MESSAGES, SearchAllEntity.USERS), sut.entities)
        assertEquals(setOf(SearchAllEntity.MESSAGES, SearchAllEntity.USERS), fixture.requests.single().entities)
    }

    @Test
    fun `channels and messages are searched when no given section is supported`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope, sections = listOf(SearchAllEntity("polls")))

        assertEquals(listOf(SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES), sut.entities)
    }

    @Test
    fun `loading more requests the page size, kept between 1 and 30`() = runTest {
        listOf(10 to 10, 0 to 1, 50 to 30).forEach { (pageSize, expectedLimit) ->
            val fixture = Fixture()
            val sut = fixture.get(backgroundScope, pageSize = pageSize)
            search(sut, "mateo")
            fixture.calls[0].complete(SearchAllResult(messages = SearchAllSection(listOf(randomMessage()), "cursor")))
            runCurrent()

            sut.loadMore(SearchAllEntity.MESSAGES)
            runCurrent()

            assertEquals(expectedLimit, fixture.requests[1].limit)
        }
    }

    @Test
    fun `the direct channel is the distinct channel of the two users`() = runTest {
        val fixture = Fixture()
        val currentUser = randomUser()
        val userId = randomString()
        val channel = randomChannel()
        whenever(fixture.chatClient.getCurrentUser()) doReturn currentUser
        val captor = argumentCaptor<QueryChannelsRequest>()
        whenever(fixture.chatClient.queryChannels(captor.capture())) doReturn listOf(channel).asCall()
        val sut = fixture.get(backgroundScope)

        val result = sut.findDirectChannel(userId)

        assertEquals(Result.Success(listOf(channel)), result)
        assertEquals(setOf(userId, currentUser.id), (captor.firstValue.filter as DistinctFilterObject).memberIds)
    }

    @Test
    fun `there is no direct channel without a current user`() = runTest {
        val fixture = Fixture()
        whenever(fixture.chatClient.getCurrentUser()) doReturn null
        val sut = fixture.get(backgroundScope)

        assertTrue(sut.findDirectChannel(randomString()) is Result.Failure)
    }

    @Test
    fun `a direct channel lookup that fails is a failure`() = runTest {
        val fixture = Fixture()
        whenever(fixture.chatClient.getCurrentUser()) doReturn randomUser()
        whenever(fixture.chatClient.queryChannels(any())) doReturn randomGenericError().asCall()
        val sut = fixture.get(backgroundScope)

        assertTrue(sut.findDirectChannel(randomString()) is Result.Failure)
    }

    @Test
    fun `a section request started while typing pauses is cancelled when the new query is searched`() = runTest {
        val fixture = Fixture()
        val sut = fixture.get(backgroundScope)
        search(sut, "mat")
        fixture.calls[0].complete(
            SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()), next = "cursor")),
        )
        runCurrent()

        sut.setQuery("mate")
        sut.loadMore(SearchAllEntity.MESSAGES)
        runCurrent()
        assertEquals("mat", fixture.requests[1].query)
        advanceTimeBy(DEBOUNCE_MS)
        runCurrent()
        fixture.calls[1].complete(SearchAllResult(messages = SearchAllSection(items = listOf(randomMessage()))))
        runCurrent()

        assertTrue(fixture.calls[1].isCancelled)
        assertEquals(UnifiedSearchState(query = "mate", isLoading = true), sut.state.value)
    }

    private fun TestScope.search(sut: UnifiedSearchController, query: String) {
        sut.setQuery(query)
        advanceTimeBy(DEBOUNCE_MS)
        runCurrent()
    }

    private fun sectionError(code: SearchAllSectionError.Code) = SearchAllSectionError(code, randomString())

    private data class Request(
        val query: String,
        val entities: Set<SearchAllEntity>?,
        val limit: Int?,
        val next: Map<SearchAllEntity, String>?,
        val channelsMatchMemberNames: Boolean,
        val messagesIncludeMembers: Boolean = false,
    )

    /** A call that completes when the test says so, and records whether it was cancelled. */
    private class PendingCall : Call<SearchAllResult> {
        var isCancelled = false
        private var callback: Call.Callback<SearchAllResult>? = null

        override fun enqueue(callback: Call.Callback<SearchAllResult>) {
            this.callback = callback
        }

        override fun cancel() {
            isCancelled = true
        }

        override fun execute(): Result<SearchAllResult> = error("Not used")

        override suspend fun await(): Result<SearchAllResult> = error("Not used")

        fun complete(result: SearchAllResult) {
            requireNotNull(callback).onResult(Result.Success(result))
        }

        fun fail() {
            requireNotNull(callback).onResult(Result.Failure(randomGenericError()))
        }
    }

    private class Fixture {
        val chatClient: ChatClient = mock()
        val initializationState = MutableStateFlow(InitializationState.COMPLETE)
        val user = MutableStateFlow<User?>(randomUser())
        val requests = mutableListOf<Request>()
        val calls = mutableListOf<PendingCall>()

        init {
            val clientState: ClientState = mock()
            whenever(clientState.initializationState) doReturn initializationState
            whenever(clientState.user) doReturn user
            whenever(chatClient.clientState) doReturn clientState
            whenever(chatClient.searchAll(any(), anyOrNull(), anyOrNull(), anyOrNull(), any(), any())) doAnswer {
                requests += Request(
                    query = it.getArgument(0),
                    entities = it.getArgument(1),
                    limit = it.getArgument(2),
                    next = it.getArgument(3),
                    channelsMatchMemberNames = it.getArgument(4),
                    messagesIncludeMembers = it.getArgument(5),
                )
                PendingCall().also(calls::add)
            }
        }

        fun get(
            scope: CoroutineScope,
            sections: List<SearchAllEntity> = listOf(SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES),
            pageSize: Int = 30,
            channelsMatchMemberNames: Boolean = false,
            messagesIncludeMembers: Boolean = false,
        ) = UnifiedSearchController(
            sections = sections,
            pageSize = pageSize,
            channelsMatchMemberNames = channelsMatchMemberNames,
            messagesIncludeMembers = messagesIncludeMembers,
            chatClient = chatClient,
            scope = scope,
        )
    }

    private companion object {
        private const val DEBOUNCE_MS = 300L
    }
}
