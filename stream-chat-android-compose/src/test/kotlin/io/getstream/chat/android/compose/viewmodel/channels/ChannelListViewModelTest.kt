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

package io.getstream.chat.android.compose.viewmodel.channels

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.compose.state.channels.list.ItemState
import io.getstream.chat.android.compose.state.channels.list.SearchQuery
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.AndFilterObject
import io.getstream.chat.android.models.AutocompleteFilterObject
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroup
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.InFilterObject
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.OrFilterObject
import io.getstream.chat.android.models.SearchMessagesResult
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.state.event.handler.chat.factory.ChatEventHandlerFactory
import io.getstream.chat.android.state.plugin.internal.StatePlugin
import io.getstream.chat.android.state.plugin.state.StateRegistry
import io.getstream.chat.android.state.plugin.state.global.GlobalState
import io.getstream.chat.android.state.plugin.state.querychannels.ChannelsStateData
import io.getstream.chat.android.state.plugin.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.state.plugin.state.querychannels.QueryChannelsState
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.ui.common.state.channels.actions.DeleteConversation
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

@Suppress("LargeClass")
@OptIn(InternalStreamChatApi::class)
@ExperimentalCoroutinesApi
@ExtendWith(TestCoroutineExtension::class)
internal class ChannelListViewModelTest {

    @Test
    fun `Given channel list in loading state When showing the channel list Should show loading state`() = runTest {
        val channelsStateData = ChannelsStateData.Loading
        val viewModel = Fixture()
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = channelsStateData, loading = true)
            .givenChannelMutes()
            .get(this)

        val channelsState = viewModel.channelsState
        assertEquals(0, channelsState.channelItems.size)
        assertTrue(channelsState.isLoading)
    }

    @Test
    fun `Given channel list in content state When showing the channel list Should show the list of channels`() =
        runTest {
            val viewModel = Fixture()
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenTypingChannels()
                .get(this)

            val channelsState = viewModel.channelsState
            assertEquals(2, channelsState.channelItems.size)
            assertFalse(channelsState.isLoading)
        }

    @Test
    fun `Given channel list in content state When deleting a channel Should delete the channel`() = runTest {
        val chatClient: ChatClient = mock()
        val channelClient: ChannelClient = mock()
        val viewModel = Fixture(chatClient, channelClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .givenDeleteChannel()
            .get(this)

        viewModel.selectChannel(channel1)
        viewModel.performChannelAction(DeleteConversation(channel1))
        viewModel.deleteConversation(channel1)

        assertNull(viewModel.activeChannelAction)
        assertNull(viewModel.selectedChannel.value)
        verify(channelClient).delete()
    }

    @Test
    fun `Given channel list in content state When muting a channel Should mute the channel`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .givenMuteChannel()
            .get(this)

        viewModel.selectChannel(channel1)
        viewModel.muteChannel(channel1)

        assertNull(viewModel.activeChannelAction)
        assertNull(viewModel.selectedChannel.value)
        verify(chatClient).muteChannel("messaging", "channel1", null)
    }

    @Test
    fun `Given channel list in content state When marking a channel unread Should mark the channel unread`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .givenMarkUnread()
            .get(this)

        viewModel.selectChannel(channel1)
        viewModel.markChannelUnread(channel1)

        assertNull(viewModel.activeChannelAction)
        assertNull(viewModel.selectedChannel.value)
        verify(chatClient).markUnread("messaging", "channel1")
    }

    @Test
    fun `Given channel list in content state When marking a channel read Should mark the channel read`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .givenMarkRead()
            .get(this)

        viewModel.selectChannel(channel1)
        viewModel.markChannelRead(channel1)

        assertNull(viewModel.activeChannelAction)
        assertNull(viewModel.selectedChannel.value)
        verify(chatClient).markRead("messaging", "channel1")
    }

    @Test
    fun `Given channel list in content state with a muted channel When unmuting the channel Should unmute the channel`() =
        runTest {
            val channelMute = ChannelMute(
                user = User(id = currentUserId),
                channel = channel1,
                createdAt = Date(),
                updatedAt = Date(),
                expires = null,
            )
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes(listOf(channelMute))
                .givenUnmuteChannel()
                .givenTypingChannels()
                .get(this)

            viewModel.selectChannel(channel1)
            viewModel.unmuteChannel(channel1)

            assertTrue((viewModel.channelsState.channelItems.first() as ItemState.ChannelItemState).isMuted)
            assertNull(viewModel.activeChannelAction)
            assertNull(viewModel.selectedChannel.value)
            verify(chatClient).unmuteChannel("messaging", "channel1")
        }

    @Test
    fun `Given channel list in content state When selecting a channel and dismissing the menu Should hide the menu`() =
        runTest {
            val viewModel = Fixture()
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .get(this)

            viewModel.selectChannel(channel1)
            viewModel.dismissChannelAction()

            assertNull(viewModel.activeChannelAction)
            assertNull(viewModel.selectedChannel.value)
        }

    @Test
    fun `Given channel list in content state and the current user is online When loading more channels Should load more channels`() =
        runTest {
            val nextPageRequest = QueryChannelsRequest(
                filter = queryFilter,
                querySort = querySort,
                offset = 30,
                limit = 30,
            )
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    nextPageRequest = nextPageRequest,
                    loading = false,
                )
                .givenChannelMutes()
                .givenIsOffline(false)
                .get(this)

            viewModel.loadMore()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(2)).queryChannels(captor.capture())
            assertEquals(0, captor.firstValue.offset)
            assertEquals(30, captor.secondValue.offset)
        }

    @Test
    fun `Given channel list in content state and the current user is offline When loading more channels Should do nothing`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenIsOffline(true)
                .get(this)

            viewModel.loadMore()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(1)).queryChannels(captor.capture())
            assertEquals(0, captor.firstValue.offset)
        }

    @Test
    fun `Given channel list When setting search query Should query channels with the name matching the filter`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(2)).queryChannels(captor.capture())
            val andFilterObject = captor.secondValue.filter as AndFilterObject
            val orFilterObject = andFilterObject.filterObjects.last() as OrFilterObject
            val autoCompleteFilterObject = orFilterObject.filterObjects.last() as AutocompleteFilterObject
            assertEquals("name", autoCompleteFilterObject.fieldName)
            assertEquals("Search query", autoCompleteFilterObject.value)
        }

    @Test
    fun `Given channel list When setting multiple search query a short period of time Should only query channels once for the last value`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .get(this)

            "Search query".fold("") { previousSearch, newCharacter ->
                (previousSearch + newCharacter).also {
                    viewModel.setSearchQuery(SearchQuery.Channels(it))
                }
            }
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(2)).queryChannels(captor.capture())
            val andFilterObject = captor.secondValue.filter as AndFilterObject
            val orFilterObject = andFilterObject.filterObjects.last() as OrFilterObject
            val autoCompleteFilterObject = orFilterObject.filterObjects.last() as AutocompleteFilterObject
            assertEquals("name", autoCompleteFilterObject.fieldName)
            assertEquals("Search query", autoCompleteFilterObject.value)
        }

    @Test
    fun `Given channel list When setting message search query Should search messages without offset or cursor`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messages = listOf(randomMessage(cid = "messaging:channel1"))
            val searchResult = SearchMessagesResult(messages = messages, next = "cursor_page2")
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenSearchMessagesResult(searchResult)
                .givenRepositorySelectChannels(listOf(channel1))
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            verify(chatClient).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = eq(null),
                limit = any(),
                next = eq(null),
                sort = eq(null),
            )
            val items = viewModel.channelsState.channelItems
            assertEquals(1, items.size)
            assertInstanceOf(ItemState.SearchResultItemState::class.java, items.first())
        }

    @Test
    fun `Given message search results with next cursor When loading more Should pass the cursor`() =
        runTest {
            val chatClient: ChatClient = mock()
            val firstPageMessages = listOf(randomMessage(cid = "messaging:channel1"))
            val firstPageResult = SearchMessagesResult(messages = firstPageMessages, next = "cursor_page2")
            val secondPageMessages = listOf(randomMessage(cid = "messaging:channel1"))
            val secondPageResult = SearchMessagesResult(messages = secondPageMessages, next = null)

            whenever(
                chatClient.searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()),
            ).doReturn(
                firstPageResult.asCall(),
                secondPageResult.asCall(),
            )

            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenRepositorySelectChannels(listOf(channel1))
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()

            val captor = argumentCaptor<String>()
            verify(chatClient, times(2)).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = captor.capture(),
                sort = anyOrNull(),
            )
            assertNull(captor.firstValue)
            assertEquals("cursor_page2", captor.secondValue)
        }

    @Test
    fun `Given message search results without next cursor When loading more Should not load more`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messages = listOf(randomMessage(cid = "messaging:channel1"))
            val searchResult = SearchMessagesResult(messages = messages, next = null)
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenSearchMessagesResult(searchResult)
                .givenRepositorySelectChannels(listOf(channel1))
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            assertTrue(viewModel.channelsState.endOfChannels)

            viewModel.loadMore()
            advanceUntilIdle()

            verify(chatClient, times(1)).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = anyOrNull(),
            )
        }

    @Test
    fun `Given no messageSearchSort When searching messages Should pass null sort to searchMessages`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("test"))
            advanceUntilIdle()

            val sortCaptor = argumentCaptor<QuerySorter<Message>>()
            verify(chatClient).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = sortCaptor.capture(),
            )
            assertNull(sortCaptor.firstValue)
        }

    @Test
    fun `Given messageSearchSort is set When searching messages Should pass the sort to searchMessages`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messageSearchSort = QuerySortByField.descByName<Message>("created_at")
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenMessageSearchSort(messageSearchSort)
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("test"))
            advanceUntilIdle()

            val sortCaptor = argumentCaptor<QuerySorter<Message>>()
            verify(chatClient).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = sortCaptor.capture(),
            )
            assertEquals(messageSearchSort, sortCaptor.firstValue)
        }

    @Test
    fun `Given groupKey ViewModel When initializing Should not call queryChannels`() =
        runTest {
            val chatClient: ChatClient = mock()
            Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(channelsStateData = ChannelsStateData.Loading, loading = true)
                .givenChannelMutes()
                .get(this, groupKey = "team-a")

            verify(chatClient, times(0)).queryChannels(any())
        }

    @Test
    fun `Given grouped ViewModel with captured config When loading more Should reuse the captured request options`() =
        runTest {
            val chatClient: ChatClient = mock()
            val filter = Filters.greaterThanEquals("query_timestamp", "now-14d")
            val sort = QuerySortByField.descByName<Channel>("query_timestamp")
            val capturedConfig = GroupedQueryConfig(
                limit = 20,
                pageSize = 5,
                watch = true,
                presence = false,
                filter = filter,
                sort = sort,
            )
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    channels = listOf(channel1),
                    loading = false,
                    nextCursor = "cursor-1",
                    groupedQueryConfig = capturedConfig,
                )
                .givenChannelMutes()
                .givenGroupedChannelsQuery()
                .get(this, groupKey = "team-a")

            viewModel.loadMore()
            advanceUntilIdle()

            verify(chatClient).queryGroupedChannelsInternal(
                limit = 20,
                groups = mapOf(
                    "team-a" to GroupedChannelsGroupQuery(limit = 5, next = "cursor-1", filter = filter),
                ),
                watch = true,
                presence = false,
                sort = sort,
            )
        }

    @Test
    fun `Given grouped ViewModel When a page holds only loaded channels Should load the next page`() = runTest {
        val chatClient: ChatClient = mock()
        val nextCursor = MutableStateFlow<String?>("cursor-2")
        val queryChannelsState = groupedQueryChannelsState(nextCursor)
        // The first page after the cursor holds only a loaded channel, the next one a new channel.
        val pages = mapOf(
            "cursor-2" to (listOf(channel1) to "cursor-3"),
            "cursor-3" to (listOf(channel2) to "cursor-4"),
        )
        whenever(
            chatClient.queryGroupedChannelsInternal(
                limit = anyOrNull(),
                groups = anyOrNull(),
                watch = any(),
                presence = any(),
                sort = anyOrNull(),
            ),
        ) doAnswer { invocation ->
            val cursor = invocation.getArgument<Map<String, GroupedChannelsGroupQuery>>(1).getValue("team-a").next
            val (channels, next) = pages.getValue(cursor!!)
            nextCursor.value = next
            GroupedChannels(mapOf("team-a" to GroupedChannelsGroup("team-a", channels, next = next))).asCall()
        }
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(queryChannelsState)
            .givenChannelMutes()
            .get(this, groupKey = "team-a")

        viewModel.loadMore()
        advanceUntilIdle()

        val captor = argumentCaptor<Map<String, GroupedChannelsGroupQuery>>()
        verify(chatClient, times(2)).queryGroupedChannelsInternal(
            limit = anyOrNull(),
            groups = captor.capture(),
            watch = any(),
            presence = any(),
            sort = anyOrNull(),
        )
        assertEquals(listOf("cursor-2", "cursor-3"), captor.allValues.map { it.getValue("team-a").next })
    }

    @Test
    fun `Given grouped ViewModel When a page holds only loaded channels and no next cursor Should stop loading`() =
        runTest {
            val chatClient: ChatClient = mock()
            val nextCursor = MutableStateFlow<String?>("cursor-2")
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doAnswer {
                nextCursor.value = null
                GroupedChannels(mapOf("team-a" to GroupedChannelsGroup("team-a", listOf(channel1)))).asCall()
            }
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(groupedQueryChannelsState(nextCursor))
                .givenChannelMutes()
                .get(this, groupKey = "team-a")

            viewModel.loadMore()
            advanceUntilIdle()

            verifyGroupedQueryCount(chatClient, times = 1)
        }

    @Test
    fun `Given grouped ViewModel When a page is empty Should stop loading even with a next cursor`() = runTest {
        val chatClient: ChatClient = mock()
        val nextCursor = MutableStateFlow<String?>("cursor-2")
        whenever(
            chatClient.queryGroupedChannelsInternal(
                limit = anyOrNull(),
                groups = anyOrNull(),
                watch = any(),
                presence = any(),
                sort = anyOrNull(),
            ),
        ) doAnswer {
            nextCursor.value = "cursor-3"
            GroupedChannels(mapOf("team-a" to GroupedChannelsGroup("team-a", emptyList(), next = "cursor-3"))).asCall()
        }
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(groupedQueryChannelsState(nextCursor))
            .givenChannelMutes()
            .get(this, groupKey = "team-a")

        viewModel.loadMore()
        advanceUntilIdle()

        verifyGroupedQueryCount(chatClient, times = 1)
    }

    @Test
    fun `Given grouped ViewModel When a page of loaded channels keeps the same cursor Should stop loading`() =
        runTest {
            val chatClient: ChatClient = mock()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn GroupedChannels(
                mapOf("team-a" to GroupedChannelsGroup("team-a", listOf(channel1), next = "cursor-2")),
            ).asCall()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(groupedQueryChannelsState(MutableStateFlow("cursor-2")))
                .givenChannelMutes()
                .get(this, groupKey = "team-a")

            viewModel.loadMore()
            advanceUntilIdle()

            verifyGroupedQueryCount(chatClient, times = 1)
        }

    @Test
    fun `Given grouped ViewModel When loading more fails Should stop loading`() = runTest {
        val chatClient: ChatClient = mock()
        whenever(
            chatClient.queryGroupedChannelsInternal(
                limit = anyOrNull(),
                groups = anyOrNull(),
                watch = any(),
                presence = any(),
                sort = anyOrNull(),
            ),
        ) doReturn TestCall(Result.Failure(Error.GenericError("Network error")))
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(groupedQueryChannelsState(MutableStateFlow("cursor-2")))
            .givenChannelMutes()
            .get(this, groupKey = "team-a")

        viewModel.loadMore()
        advanceUntilIdle()

        verifyGroupedQueryCount(chatClient, times = 1)
    }

    private fun groupedQueryChannelsState(nextCursor: MutableStateFlow<String?>): QueryChannelsState = mock {
        whenever(it.channelsStateData) doReturn MutableStateFlow(ChannelsStateData.Result(listOf(channel1)))
        whenever(it.channels) doReturn MutableStateFlow(listOf(channel1))
        whenever(it.loading) doReturn MutableStateFlow(false)
        whenever(it.loadingMore) doReturn MutableStateFlow(false)
        whenever(it.endOfChannels) doReturn MutableStateFlow(false)
        whenever(it.nextPageRequest) doReturn MutableStateFlow(null)
        whenever(it.nextCursor) doReturn nextCursor
        whenever(it.groupedQueryConfig) doReturn MutableStateFlow(null)
    }

    private fun verifyGroupedQueryCount(chatClient: ChatClient, times: Int) {
        verify(chatClient, times(times)).queryGroupedChannelsInternal(
            limit = anyOrNull(),
            groups = anyOrNull(),
            watch = any(),
            presence = any(),
            sort = anyOrNull(),
        )
    }

    @Test
    fun `Given grouped ViewModel with no captured config When loading more Should fall back to method defaults`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    channels = listOf(channel1),
                    loading = false,
                    nextCursor = "cursor-2",
                    groupedQueryConfig = null,
                )
                .givenChannelMutes()
                .givenGroupedChannelsQuery()
                .get(this, groupKey = "team-a")

            viewModel.loadMore()
            advanceUntilIdle()

            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf(
                    "team-a" to GroupedChannelsGroupQuery(limit = null, next = "cursor-2"),
                ),
                watch = true,
                presence = false,
            )
        }

    @Test
    fun `Given predefined filter When initializing Should issue predefined-shaped query`() = runTest {
        val chatClient: ChatClient = mock()
        Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = ChannelsStateData.Loading, loading = true)
            .givenChannelMutes()
            .givenPredefined(
                name = "vip_filter",
                filterValues = mapOf("foo" to "bar"),
                sortValues = mapOf("baz" to 1),
            )
            .get(this)

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient).queryChannels(captor.capture())
        val request = captor.firstValue
        assertEquals("vip_filter", request.predefinedFilter)
        assertEquals(mapOf("foo" to "bar"), request.filterValues)
        assertEquals(mapOf("baz" to 1), request.sortValues)
        assertEquals(Filters.neutral(), request.filter)
    }

    @Test
    fun `Given predefined filter When typing channel search Should flip to search-only Standard request`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                loading = false,
            )
            .givenChannelMutes()
            .givenPredefined(name = "vip_filter")
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient, times(2)).queryChannels(captor.capture())
        val searchRequest = captor.secondValue
        assertNull(searchRequest.predefinedFilter)
        assertNull(searchRequest.filterValues)
        assertNull(searchRequest.sortValues)
        val andFilterObject = searchRequest.filter as AndFilterObject
        val autocompleteByName = andFilterObject.filterObjects.first() as AutocompleteFilterObject
        val membersIn = andFilterObject.filterObjects.last() as InFilterObject
        assertEquals("name", autocompleteByName.fieldName)
        assertEquals("Search query", autocompleteByName.value)
        assertEquals("members", membersIn.fieldName)
        assertTrue(currentUserId in membersIn.values)
    }

    @Test
    fun `Given predefined filter and active search When clearing the search Should revert to predefined request`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
            advanceUntilIdle()
            viewModel.setSearchQuery(SearchQuery.Empty)
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(3)).queryChannels(captor.capture())
            val revertedRequest = captor.thirdValue
            assertEquals("vip_filter", revertedRequest.predefinedFilter)
        }

    @Test
    fun `Given predefined filter When calling setFilters Should not re-issue the query`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                loading = false,
            )
            .givenChannelMutes()
            .givenPredefined(name = "vip_filter")
            .get(this)

        viewModel.setFilters(Filters.eq("type", "messaging"))
        advanceUntilIdle()

        verify(chatClient, times(1)).queryChannels(any())
    }

    @Test
    fun `Given predefined filter When calling setQuerySort Should not re-issue the query`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                loading = false,
            )
            .givenChannelMutes()
            .givenPredefined(name = "vip_filter")
            .get(this)

        viewModel.setQuerySort(QuerySortByField.descByName("created_at"))
        advanceUntilIdle()

        verify(chatClient, times(1)).queryChannels(any())
    }

    @Test
    fun `Given predefined filter When searching messages Should scope channelFilter to current user membership only`() =
        runTest {
            val chatClient: ChatClient = mock()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            val channelFilterCaptor = argumentCaptor<FilterObject>()
            verify(chatClient).searchMessages(
                channelFilter = channelFilterCaptor.capture(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = anyOrNull(),
            )
            val captured = channelFilterCaptor.firstValue as InFilterObject
            assertEquals("members", captured.fieldName)
            assertEquals(setOf(currentUserId), captured.values)
        }

    @Test
    fun `Given predefined filter and active message search When loading more Should reuse member-only channelFilter`() =
        runTest {
            val chatClient: ChatClient = mock()
            val firstPage = SearchMessagesResult(
                messages = listOf(randomMessage(cid = "messaging:channel1")),
                next = "cursor_page2",
            )
            val secondPage = SearchMessagesResult(
                messages = listOf(randomMessage(cid = "messaging:channel1")),
                next = null,
            )
            whenever(
                chatClient.searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()),
            ).doReturn(firstPage.asCall(), secondPage.asCall())

            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    loading = false,
                )
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .givenRepositorySelectChannels(listOf(channel1))
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()
            viewModel.loadMore()
            advanceUntilIdle()

            val channelFilterCaptor = argumentCaptor<FilterObject>()
            verify(chatClient, times(2)).searchMessages(
                channelFilter = channelFilterCaptor.capture(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = anyOrNull(),
            )
            channelFilterCaptor.allValues.forEach { filter ->
                val asIn = filter as InFilterObject
                assertEquals("members", asIn.fieldName)
                assertEquals(setOf(currentUserId), asIn.values)
            }
        }

    @Test
    fun `Given standard filter When searching messages Should pass the standard filter as channelFilter`() = runTest {
        val chatClient: ChatClient = mock()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                loading = false,
            )
            .givenChannelMutes()
            .givenSearchMessagesResult(SearchMessagesResult())
            .givenRepositorySelectChannels()
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Messages("hello"))
        advanceUntilIdle()

        val channelFilterCaptor = argumentCaptor<FilterObject>()
        verify(chatClient).searchMessages(
            channelFilter = channelFilterCaptor.capture(),
            messageFilter = any(),
            offset = anyOrNull(),
            limit = anyOrNull(),
            next = anyOrNull(),
            sort = anyOrNull(),
        )
        assertEquals(queryFilter, channelFilterCaptor.firstValue)
    }

    private class Fixture(
        private val chatClient: ChatClient = mock(),
        private val channelClient: ChannelClient = mock(),
        private val initialSort: QuerySorter<Channel> = querySort,
        private val initialFilters: FilterObject? = queryFilter,
    ) {
        private val clientState: ClientState = mock()
        private val stateRegistry: StateRegistry = mock()
        private val globalState: GlobalState = mock()
        private val repositoryFacade: RepositoryFacade = mock()
        private var messageSearchSort: QuerySorter<Message>? = null
        private var predefinedFilterName: String? = null
        private var predefinedFilterValues: Map<String, Any>? = null
        private var predefinedSortValues: Map<String, Any>? = null

        init {
            val statePlugin: StatePlugin = mock()
            whenever(globalState.typingChannels) doReturn MutableStateFlow(emptyMap())
            whenever(statePlugin.resolveDependency(any<kotlin.reflect.KClass<*>>())).thenAnswer { invocation ->
                when (val klass = invocation.getArgument<kotlin.reflect.KClass<*>>(0)) {
                    StateRegistry::class -> stateRegistry
                    GlobalState::class -> globalState
                    else -> org.mockito.Mockito.mock(klass.java, org.mockito.Mockito.RETURNS_DEEP_STUBS)
                }
            }
            whenever(chatClient.plugins) doReturn listOf(statePlugin)
            whenever(chatClient.channel(any())) doReturn channelClient
            whenever(chatClient.channel(any(), any())) doReturn channelClient
            whenever(chatClient.clientState) doReturn clientState
            whenever(chatClient.repositoryFacade) doReturn repositoryFacade
            whenever(globalState.channelDraftMessages) doReturn MutableStateFlow(emptyMap())
        }

        fun givenCurrentUser(currentUser: User = User(id = currentUserId)) = apply {
            whenever(clientState.user) doReturn MutableStateFlow(currentUser)
            whenever(clientState.initializationState) doReturn MutableStateFlow(InitializationState.COMPLETE)
            whenever(chatClient.awaitInitializationState(any())) doReturn InitializationState.COMPLETE
        }

        fun givenChannelMutes(channelMutes: List<ChannelMute> = emptyList()) = apply {
            whenever(globalState.channelMutes) doReturn MutableStateFlow(channelMutes)
        }

        fun givenTypingChannels(typingChannels: Map<String, TypingEvent> = emptyMap()) = apply {
            whenever(globalState.typingChannels) doReturn MutableStateFlow(typingChannels)
        }

        fun givenIsOffline(isOffline: Boolean = false) = apply {
            whenever(clientState.isOffline) doReturn isOffline
        }

        fun givenChannelsQuery(channels: List<Channel> = emptyList()) = apply {
            whenever(chatClient.queryChannels(any())) doReturn channels.asCall()
        }

        fun givenGroupedChannelsQuery(
            result: GroupedChannels = GroupedChannels(groups = emptyMap()),
        ) = apply {
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn result.asCall()
        }

        fun givenDeleteChannel() = apply {
            whenever(channelClient.delete()) doReturn Channel().asCall()
        }

        fun givenMuteChannel() = apply {
            whenever(chatClient.muteChannel(any(), any(), eq(null))) doReturn Unit.asCall()
        }

        fun givenUnmuteChannel() = apply {
            whenever(chatClient.unmuteChannel(any(), any())) doReturn Unit.asCall()
        }

        fun givenMarkUnread() = apply {
            whenever(chatClient.markUnread(any(), any<String>())) doReturn Unit.asCall()
        }

        fun givenMarkRead() = apply {
            whenever(chatClient.markRead(any(), any())) doReturn Unit.asCall()
        }

        fun givenMessageSearchSort(sort: QuerySorter<Message>?) = apply {
            messageSearchSort = sort
        }

        fun givenPredefined(
            name: String,
            filterValues: Map<String, Any>? = null,
            sortValues: Map<String, Any>? = null,
        ) = apply {
            predefinedFilterName = name
            predefinedFilterValues = filterValues
            predefinedSortValues = sortValues
        }

        fun givenSearchMessagesResult(result: SearchMessagesResult) = apply {
            whenever(
                chatClient.searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()),
            ) doReturn result.asCall()
        }

        suspend fun givenRepositorySelectChannels(channels: List<Channel> = emptyList()) = apply {
            whenever(repositoryFacade.selectChannels(any<List<String>>())) doReturn channels
        }

        fun givenChannelsState(
            channelsStateData: ChannelsStateData = ChannelsStateData.Loading,
            channels: List<Channel>? = null,
            loading: Boolean = false,
            loadingMore: Boolean = false,
            endOfChannels: Boolean = false,
            nextPageRequest: QueryChannelsRequest? = null,
            nextCursor: String? = null,
            groupedQueryConfig: GroupedQueryConfig? = null,
        ) = apply {
            val queryChannelsState: QueryChannelsState = mock {
                whenever(it.channelsStateData) doReturn MutableStateFlow(channelsStateData)
                whenever(it.channels) doReturn MutableStateFlow(channels)
                whenever(it.loading) doReturn MutableStateFlow(loading)
                whenever(it.loadingMore) doReturn MutableStateFlow(loadingMore)
                whenever(it.endOfChannels) doReturn MutableStateFlow(endOfChannels)
                whenever(it.nextPageRequest) doReturn MutableStateFlow(nextPageRequest)
                whenever(it.nextCursor) doReturn MutableStateFlow(nextCursor)
                whenever(it.groupedQueryConfig) doReturn MutableStateFlow(groupedQueryConfig)
            }
            whenever(stateRegistry.queryChannels(any(), any())) doReturn queryChannelsState
            whenever(stateRegistry.queryChannels(any<QueryChannelsIdentifier>())) doReturn queryChannelsState
        }

        fun givenChannelsState(queryChannelsState: QueryChannelsState) = apply {
            whenever(stateRegistry.queryChannels(any(), any())) doReturn queryChannelsState
            whenever(stateRegistry.queryChannels(any<QueryChannelsIdentifier>())) doReturn queryChannelsState
        }

        fun get(testScope: TestScope, groupKey: String? = null): ChannelListViewModel {
            val predefinedName = predefinedFilterName
            val channelListViewModel = when {
                groupKey != null -> ChannelListViewModel(
                    chatClient = chatClient,
                    groupKey = groupKey,
                    isDraftMessageEnabled = false,
                    messageSearchSort = messageSearchSort,
                    globalState = MutableStateFlow(globalState),
                )
                predefinedName != null -> ChannelListViewModel(
                    chatClient = chatClient,
                    predefinedFilterName = predefinedName,
                    filterValues = predefinedFilterValues,
                    sortValues = predefinedSortValues,
                    isDraftMessageEnabled = false,
                    chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                    messageSearchSort = messageSearchSort,
                    globalState = MutableStateFlow(globalState),
                )
                else -> ChannelListViewModel(
                    chatClient = chatClient,
                    initialSort = initialSort,
                    initialFilters = initialFilters,
                    isDraftMessageEnabled = false,
                    chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                    messageSearchSort = messageSearchSort,
                    globalState = MutableStateFlow(globalState),
                )
            }
            testScope.advanceUntilIdle()
            return channelListViewModel
        }
    }

    companion object {

        private const val currentUserId = "user-id"

        private val queryFilter = Filters.and(
            Filters.eq("type", "messaging"),
            Filters.`in`("members", currentUserId),
        )
        private val querySort = QuerySortByField.descByName<Channel>("lastUpdated")

        private val channel1: Channel = Channel(
            type = "messaging",
            id = "channel1",
        )
        private val channel2: Channel = Channel(
            type = "messaging",
            id = "channel2",
        )
    }
}
