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

import app.cash.turbine.test
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.event.ChatEventHandlerFactory
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.state.ChannelsStateData
import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.api.state.QueryChannelsState
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.api.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.internal.state.plugin.internal.StatePlugin
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.compose.state.channels.list.ChannelListAction
import io.getstream.chat.android.compose.state.channels.list.ChannelListEvent
import io.getstream.chat.android.compose.state.channels.list.ChannelsState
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
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.SearchMessagesResult
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.ui.common.state.channels.actions.DeleteConversation
import io.getstream.chat.android.ui.common.utils.SearchDebounce
import io.getstream.chat.android.ui.common.utils.extensions.defaultChannelListFilter
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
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
    fun `Given channel list in content state When another user connects Should clear the channels`() = runTest {
        val fixture = connectedFixture(channels = listOf(channel1, channel2))
        val viewModel = fixture.get(this)
        viewModel.selectChannel(channel1)

        fixture.disconnectUser()
        fixture.startConnectingUser(otherUser)
        advanceUntilIdle()

        assertEquals(ChannelsState(), viewModel.channelsState)
        assertNull(viewModel.selectedChannel.value)
    }

    @Test
    fun `Given channel list in content state When another user connects mid-disconnect Should clear the channels`() =
        runTest {
            val fixture = connectedFixture(channels = listOf(channel1, channel2))
            val viewModel = fixture.get(this)
            viewModel.selectChannel(channel1)

            fixture.startConnectingUser(otherUser)
            advanceUntilIdle()

            assertEquals(ChannelsState(), viewModel.channelsState)
            assertNull(viewModel.selectedChannel.value)
        }

    @Test
    fun `Given channel list in content state When the user disconnects Should clear the channels`() = runTest {
        val fixture = connectedFixture(channels = listOf(channel1, channel2))
        val viewModel = fixture.get(this)
        viewModel.selectChannel(channel1)

        fixture.disconnectUser()
        advanceUntilIdle()

        assertEquals(ChannelsState(), viewModel.channelsState)
        assertNull(viewModel.selectedChannel.value)
    }

    @Test
    fun `Given channel list in content state When the same user logs in again Should reload the channels`() = runTest {
        val fixture = connectedFixture(channels = listOf(channel1, channel2))
        val viewModel = fixture.get(this)
        viewModel.selectChannel(channel1)

        fixture.disconnectUser()
        fixture.connectUser(User(id = currentUserId))
        advanceUntilIdle()

        assertEquals(2, viewModel.channelsState.channelItems.size)
        assertNull(viewModel.selectedChannel.value)
    }

    @Test
    fun `Given channel list in content state When the same user connects again Should keep the channels`() = runTest {
        val fixture = connectedFixture(channels = listOf(channel1, channel2))
        val viewModel = fixture.get(this)
        viewModel.selectChannel(channel1)

        fixture.reconnectSameUser()
        advanceUntilIdle()

        assertEquals(2, viewModel.channelsState.channelItems.size)
        assertEquals(channel1, viewModel.selectedChannel.value)
    }

    @Test
    fun `Given channel list in content state When refreshing Should keep the channels while loading`() = runTest {
        val fixture = connectedFixture(channels = listOf(channel1, channel2))
        val viewModel = fixture.get(this)

        fixture.givenChannelsState(channelsStateData = ChannelsStateData.Loading, loading = true)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, viewModel.channelsState.channelItems.size)
        assertTrue(viewModel.channelsState.isLoading)
    }

    @Test
    fun `Given no initial filter When another user connects Should query with their default filter instead of the previous user's`() =
        runTest {
            val fixture = connectedFixture(initialFilters = null)
            fixture.get(this)

            fixture.disconnectUser()
            fixture.connectUser(otherUser)
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
            val previousUserFilter = Filters.defaultChannelListFilter(User(id = currentUserId))
            assertEquals(1, captor.allValues.count { it.filter == previousUserFilter })
            assertEquals(Filters.defaultChannelListFilter(otherUser), captor.lastValue.filter)
        }

    @Test
    fun `Given filters set by the app When another user connects Should keep querying with them`() = runTest {
        val fixture = connectedFixture(initialFilters = null)
        val viewModel = fixture.get(this)
        val appFilter = Filters.eq("type", "livestream")
        viewModel.setFilters(appFilter)
        advanceUntilIdle()

        fixture.disconnectUser()
        fixture.connectUser(otherUser)
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
        assertEquals(appFilter, captor.lastValue.filter)
    }

    @Test
    fun `Given message search results When another user connects Should clear the results`() = runTest {
        val fixture = connectedFixture()
            .givenSearchMessagesResult(SearchMessagesResult(messages = listOf(randomMessage(cid = channel1.cid))))
            .givenRepositorySelectChannels(listOf(channel1))
        val viewModel = fixture.get(this)
        viewModel.setSearchQuery(SearchQuery.Messages("hello"))
        advanceUntilIdle()

        fixture.disconnectUser()
        fixture.startConnectingUser(otherUser)
        advanceUntilIdle()

        assertEquals(ChannelsState(searchQuery = SearchQuery.Messages("hello")), viewModel.channelsState)
    }

    @Test
    fun `Given message search results When another user connects Should search again`() = runTest {
        val fixture = connectedFixture()
            .givenSearchMessagesResult(SearchMessagesResult(messages = listOf(randomMessage(cid = channel1.cid))))
            .givenRepositorySelectChannels(listOf(channel1))
        val viewModel = fixture.get(this)
        viewModel.setSearchQuery(SearchQuery.Messages("hello"))
        advanceUntilIdle()

        fixture.disconnectUser()
        fixture.connectUser(otherUser)
        advanceUntilIdle()

        verify(fixture.chatClient, times(2))
            .searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        assertEquals(1, viewModel.channelsState.channelItems.size)
        assertFalse(viewModel.channelsState.isLoading)
    }

    @Test
    fun `Given no initial filter and message search results When another user connects Should search once as them`() =
        runTest {
            val fixture = connectedFixture(initialFilters = null)
                .givenSearchMessagesResult(SearchMessagesResult(messages = listOf(randomMessage(cid = channel1.cid))))
                .givenRepositorySelectChannels(listOf(channel1))
            val viewModel = fixture.get(this)
            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            fixture.disconnectUser()
            fixture.startConnectingUser(otherUser)
            // Longer than the search debounce, so a second search would not be merged into the first.
            advanceTimeBy(10_000)
            verify(fixture.chatClient, times(1))
                .searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
            fixture.connectUser(otherUser)
            advanceUntilIdle()

            val captor = argumentCaptor<FilterObject>()
            verify(fixture.chatClient, times(2)).searchMessages(
                captor.capture(),
                any(),
                anyOrNull(),
                anyOrNull(),
                anyOrNull(),
                anyOrNull(),
            )
            assertEquals(Filters.defaultChannelListFilter(otherUser), captor.lastValue)
        }

    @Test
    fun `Given predefined filter and a channel search When another user connects Should search as them`() = runTest {
        val fixture = connectedFixture()
            .givenPredefined(name = "vip_filter")
        val viewModel = fixture.get(this)
        viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
        advanceUntilIdle()

        fixture.disconnectUser()
        fixture.connectUser(otherUser)
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
        val membersIn = (captor.lastValue.filter as AndFilterObject).filterObjects.last() as InFilterObject
        assertEquals(setOf(otherUser.id), membersIn.values)
    }

    @Test
    fun `Given filters set before the first user connects When they connect Should query with those filters`() =
        runTest {
            val fixture = Fixture(initialFilters = null)
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
            val viewModel = fixture.get(this)
            val appFilter = Filters.eq("type", "livestream")
            viewModel.setFilters(appFilter)

            fixture.connectUser(User(id = currentUserId))
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
            assertEquals(appFilter, captor.lastValue.filter)
        }

    @Test
    fun `Given a replaced filter When the same user connects again Should not re-send the replaced query`() = runTest {
        val fixture = connectedFixture()
        val viewModel = fixture.get(this)
        viewModel.setFilters(Filters.eq("type", "livestream"))
        advanceUntilIdle()

        fixture.reconnectSameUser()
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
        assertEquals(1, captor.allValues.count { it.filter == queryFilter })
    }

    @Test
    fun `Given a next page loading When another user connects Should drop its result`() = runTest {
        val nextPageRequest = QueryChannelsRequest(filter = queryFilter, querySort = querySort, offset = 30, limit = 30)
        val nextPage = CompletableDeferred<Result<List<Channel>>>()
        val nextPageCall = object : Call<List<Channel>> {
            override fun execute(): Result<List<Channel>> = error("not used")
            override fun enqueue(callback: Call.Callback<List<Channel>>) = error("not used")
            override suspend fun await(): Result<List<Channel>> = nextPage.await()
            override fun cancel() = Unit
        }
        val fixture = Fixture()
            .givenCurrentUser()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                nextPageRequest = nextPageRequest,
            )
            .givenChannelMutes()
            .givenIsOffline()
        whenever(fixture.chatClient.queryChannels(any())).doReturn(listOf(channel1, channel2).asCall(), nextPageCall)
        val viewModel = fixture.get(this)
        viewModel.loadMore()
        advanceUntilIdle()

        fixture.startConnectingUser(otherUser)
        advanceUntilIdle()
        nextPage.complete(Result.Failure(Error.GenericError("network error")))
        advanceUntilIdle()

        assertEquals(ChannelsState(), viewModel.channelsState)
    }

    @Test
    fun `Given no initial filter When the sort changes while another user connects Should not query with the previous user's filter`() =
        runTest {
            val fixture = connectedFixture(initialFilters = null)
            val viewModel = fixture.get(this)

            fixture.disconnectUser()
            fixture.startConnectingUser(otherUser)
            viewModel.setQuerySort(QuerySortByField.descByName("created_at"))
            advanceUntilIdle()
            fixture.connectUser(otherUser)
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
            val previousUserFilter = Filters.defaultChannelListFilter(User(id = currentUserId))
            assertEquals(1, captor.allValues.count { it.filter == previousUserFilter })
            assertEquals(Filters.defaultChannelListFilter(otherUser), captor.lastValue.filter)
        }

    @Test
    fun `Given no initial filter When the same user logs in again Should query with their default filter`() = runTest {
        val fixture = connectedFixture(initialFilters = null)
        fixture.get(this)

        fixture.disconnectUser()
        fixture.connectUser(User(id = currentUserId))
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(fixture.chatClient, times(2)).queryChannels(captor.capture())
        assertTrue(captor.allValues.all { it.filter == Filters.defaultChannelListFilter(User(id = currentUserId)) })
    }

    @Test
    fun `Given no initial filter When the app sets filters before another user connects Should query with the app's filters`() =
        runTest {
            val fixture = connectedFixture(initialFilters = null)
            val viewModel = fixture.get(this)
            val appFilter = Filters.eq("type", "livestream")

            fixture.disconnectUser()
            viewModel.setFilters(appFilter)
            fixture.startConnectingUser(otherUser)
            advanceUntilIdle()
            fixture.connectUser(otherUser)
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(fixture.chatClient, atLeastOnce()).queryChannels(captor.capture())
            assertEquals(appFilter, captor.lastValue.filter)
            assertEquals(0, captor.allValues.count { it.filter == Filters.defaultChannelListFilter(otherUser) })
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
        viewModel.executeOrConfirm(
            DeleteConversation(
                channel = channel1,
                label = "Delete",
                onAction = { viewModel.deleteConversation(channel1) },
            ),
        )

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
    fun `Given a DM with a muted user Should mark the channel item as user-muted`() = runTest {
        val viewModel = Fixture()
            .givenCurrentUser(currentUser)
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(directChannel)),
                loading = false,
            )
            .givenChannelMutes()
            .givenUserMutes(listOf(otherUserMute))
            .givenTypingChannels()
            .get(this)

        val channelItem = viewModel.channelsState.channelItems.first() as ItemState.ChannelItemState
        assertFalse(channelItem.isMuted)
        assertTrue(channelItem.isUserMuted)
    }

    @Test
    fun `Given a DM without a muted user Should not mark the channel item as muted`() = runTest {
        val viewModel = Fixture()
            .givenCurrentUser(currentUser)
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(directChannel)),
                loading = false,
            )
            .givenChannelMutes()
            .givenTypingChannels()
            .get(this)

        val channelItem = viewModel.channelsState.channelItems.first() as ItemState.ChannelItemState
        assertFalse(channelItem.isMuted)
        assertFalse(channelItem.isUserMuted)
    }

    @Test
    fun `Given a DM whose other member is not muted Should not mark the channel item as muted`() = runTest {
        val unrelatedUserMute = Mute(
            user = currentUser,
            target = User(id = "unrelatedUser"),
            createdAt = Date(),
            updatedAt = Date(),
            expires = null,
        )
        val viewModel = Fixture()
            .givenCurrentUser(currentUser)
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(directChannel)),
                loading = false,
            )
            .givenChannelMutes()
            .givenUserMutes(listOf(unrelatedUserMute))
            .givenTypingChannels()
            .get(this)

        val channelItem = viewModel.channelsState.channelItems.first() as ItemState.ChannelItemState
        assertFalse(channelItem.isMuted)
        assertFalse(channelItem.isUserMuted)
    }

    @Test
    fun `Given a group channel with a muted user Should not mark the channel item as muted`() = runTest {
        val groupChannel = Channel(
            type = "messaging",
            id = "groupChannel",
            members = listOf(
                Member(user = currentUser),
                Member(user = otherUser),
                Member(user = User(id = "thirdUser")),
            ),
        )
        val viewModel = Fixture()
            .givenCurrentUser(currentUser)
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(groupChannel)),
                loading = false,
            )
            .givenChannelMutes()
            .givenUserMutes(listOf(otherUserMute))
            .givenTypingChannels()
            .get(this)

        val channelItem = viewModel.channelsState.channelItems.first() as ItemState.ChannelItemState
        assertFalse(channelItem.isMuted)
        assertFalse(channelItem.isUserMuted)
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
    fun `Given loading more channels fails When loading more Should expose a loading error`() = runTest {
        val nextPageRequest = QueryChannelsRequest(
            filter = queryFilter,
            querySort = querySort,
            offset = 30,
            limit = 30,
        )
        val chatClient: ChatClient = mock()
        whenever(chatClient.queryChannels(any())).doReturn(
            listOf(channel1, channel2).asCall(),
            Error.GenericError("network error").asCall(),
        )
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                nextPageRequest = nextPageRequest,
                loading = false,
            )
            .givenChannelMutes()
            .givenIsOffline(false)
            .get(this)

        viewModel.loadMore()
        advanceUntilIdle()

        assertTrue(viewModel.channelsState.loadingError)
        assertFalse(viewModel.channelsState.isLoadingMore)
    }

    @Test
    fun `Given a loading error When the search query changes Should clear the loading error`() = runTest {
        val nextPageRequest = QueryChannelsRequest(
            filter = queryFilter,
            querySort = querySort,
            offset = 30,
            limit = 30,
        )
        val chatClient: ChatClient = mock()
        whenever(chatClient.queryChannels(any())).doReturn(
            listOf(channel1, channel2).asCall(),
            Error.GenericError("network error").asCall(),
        )
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                nextPageRequest = nextPageRequest,
                loading = false,
            )
            .givenChannelMutes()
            .givenIsOffline(false)
            .get(this)

        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.channelsState.loadingError)

        viewModel.setSearchQuery(SearchQuery.Channels("query"))

        assertFalse(viewModel.channelsState.loadingError)
    }

    @Test
    fun `Given a loading error When retrying successfully Should clear the loading error`() = runTest {
        val nextPageRequest = QueryChannelsRequest(
            filter = queryFilter,
            querySort = querySort,
            offset = 30,
            limit = 30,
        )
        val chatClient: ChatClient = mock()
        whenever(chatClient.queryChannels(any())).doReturn(
            listOf(channel1, channel2).asCall(),
            Error.GenericError("network error").asCall(),
            listOf(channel1, channel2).asCall(),
        )
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                nextPageRequest = nextPageRequest,
                loading = false,
            )
            .givenChannelMutes()
            .givenIsOffline(false)
            .get(this)

        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.channelsState.loadingError)

        // Tapping the banner retries the same page; the failed query is no longer rejected as a duplicate.
        viewModel.loadMore()
        advanceUntilIdle()

        assertFalse(viewModel.channelsState.loadingError)
        verify(chatClient, times(3)).queryChannels(any())
    }

    @Test
    fun `Given a loading error When retrying unsuccessfully Should keep the loading error`() = runTest {
        val nextPageRequest = QueryChannelsRequest(
            filter = queryFilter,
            querySort = querySort,
            offset = 30,
            limit = 30,
        )
        val chatClient: ChatClient = mock()
        whenever(chatClient.queryChannels(any())).doReturn(
            listOf(channel1, channel2).asCall(),
            Error.GenericError("network error").asCall(),
            Error.GenericError("network error").asCall(),
        )
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                nextPageRequest = nextPageRequest,
                loading = false,
            )
            .givenChannelMutes()
            .givenIsOffline(false)
            .get(this)

        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.channelsState.loadingError)

        // A failing retry keeps the banner up (no flicker); the error is only cleared on success.
        viewModel.loadMore()
        advanceUntilIdle()

        assertTrue(viewModel.channelsState.loadingError)
        verify(chatClient, times(3)).queryChannels(any())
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
    fun `Given channel list When setting search query Should query channels by name and membership within the base filter`() =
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
            assertEquals(searchFilter("Search query"), captor.secondValue.filter)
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
            assertEquals(searchFilter("Search query"), captor.secondValue.filter)
        }

    @Test
    fun `Given channel list in content state and the current user is online When loading more channels Should filter out duplicate calls`() =
        runTest {
            val nextPageRequest = QueryChannelsRequest(
                filter = queryFilter,
                querySort = querySort,
                offset = 30,
                limit = 60,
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
            viewModel.loadMore()
            viewModel.loadMore()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(2)).queryChannels(captor.capture())
            assertEquals(2, captor.allValues.size)
            assertEquals(0, captor.firstValue.offset)
            assertEquals(30, captor.secondValue.offset)
        }

    @Test
    fun `Given channel list When setting a short message search query Should debounce it for longer`() =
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
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("ab"))
            advanceTimeBy(SearchDebounce.SHORT_QUERY_DEBOUNCE_MS)

            verify(chatClient, never()).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())

            runCurrent()

            verify(chatClient).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        }

    @Test
    fun `Given channel list When setting a padded short message search query Should debounce it for longer`() =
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
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            // Whitespace makes this three characters long, while the term searched for is one.
            viewModel.setSearchQuery(SearchQuery.Messages("a  "))
            advanceTimeBy(SearchDebounce.SHORT_QUERY_DEBOUNCE_MS)

            verify(chatClient, never()).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())

            runCurrent()

            verify(chatClient).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        }

    @Test
    fun `Given channel list When setting a regular message search query Should debounce it with the default debounce`() =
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
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("abc"))
            advanceTimeBy(ChannelListViewModel.SEARCH_DEBOUNCE_MS)

            verify(chatClient, never()).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())

            runCurrent()

            verify(chatClient).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        }

    @Test
    fun `Given a debounce longer than the short query one When setting a short search query Should keep it`() =
        runTest {
            val searchDebounceMs = SearchDebounce.SHORT_QUERY_DEBOUNCE_MS + 300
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
                .givenSearchDebounceMs(searchDebounceMs)
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("ab"))
            advanceTimeBy(searchDebounceMs)

            verify(chatClient, never()).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())

            runCurrent()

            verify(chatClient).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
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
    fun `Given the deprecated messageSearchSort is set When searching messages Should pass the sort to searchMessages`() =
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
        assertTrue(viewModel.channelsState.loadingError)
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

    @Test
    fun `Given search options When searching channels Should query with their filter and sort`() = runTest {
        val chatClient: ChatClient = mock()
        val searchOptions = RecordingSearchOptions()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
            .givenChannelMutes()
            .givenSearchOptions(searchOptions)
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient, times(2)).queryChannels(captor.capture())
        assertEquals(RecordingSearchOptions.channelFilter, captor.secondValue.filter)
        assertEquals(RecordingSearchOptions.channelSort, captor.secondValue.querySort)
        val expectedParams = ChannelListSearchOptions.ChannelSearchParams(
            query = "Search query",
            currentUser = User(id = currentUserId),
            listFilter = queryFilter,
            listSort = querySort,
        )
        assertEquals(expectedParams, searchOptions.channelParams.last())
    }

    @Test
    fun `Given search options When the channel search query is too short Should not use them`() = runTest {
        val chatClient: ChatClient = mock()
        val searchOptions = RecordingSearchOptions()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
            .givenChannelMutes()
            .givenSearchOptions(searchOptions)
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Channels("Se"))
        advanceUntilIdle()

        val captor = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient, times(2)).queryChannels(captor.capture())
        assertEquals(queryFilter, captor.secondValue.filter)
        assertEquals(querySort, captor.secondValue.querySort)
        assertTrue(searchOptions.channelParams.isEmpty())
    }

    @Test
    fun `Given search options and an active channel search When loading more Should query with their filter and sort`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(
                    channelsStateData = ChannelsStateData.Result(listOf(channel1)),
                    nextPageRequest = QueryChannelsRequest(filter = queryFilter, offset = 30, limit = 30),
                )
                .givenChannelMutes()
                .givenIsOffline(false)
                .givenSearchOptions(searchOptions)
                .get(this)
            viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(3)).queryChannels(captor.capture())
            assertEquals(RecordingSearchOptions.channelFilter, captor.thirdValue.filter)
            assertEquals(RecordingSearchOptions.channelSort, captor.thirdValue.querySort)
            assertEquals(30, captor.thirdValue.offset)
        }

    @Test
    fun `Given predefined filter and search options When searching channels Should pass no list filter or sort`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .givenSearchOptions(searchOptions)
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient, times(2)).queryChannels(captor.capture())
            assertNull(captor.secondValue.predefinedFilter)
            assertEquals(RecordingSearchOptions.channelFilter, captor.secondValue.filter)
            assertEquals(RecordingSearchOptions.channelSort, captor.secondValue.querySort)
            val params = searchOptions.channelParams.last()
            assertNull(params.listFilter)
            assertNull(params.listSort)
        }

    @Test
    fun `Given grouped view model and search options When searching channels Should pass no list filter or sort`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenSearchOptions(searchOptions)
                .get(this, groupKey = "team-a")

            viewModel.setSearchQuery(SearchQuery.Channels("Search query"))
            advanceUntilIdle()

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient).queryChannels(captor.capture())
            assertEquals(RecordingSearchOptions.channelFilter, captor.firstValue.filter)
            assertEquals(RecordingSearchOptions.channelSort, captor.firstValue.querySort)
            val params = searchOptions.channelParams.last()
            assertNull(params.listFilter)
            assertNull(params.listSort)
        }

    @Test
    fun `Given search options When searching messages Should search with their filters`() = runTest {
        val chatClient: ChatClient = mock()
        val searchOptions = RecordingSearchOptions()
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
            .givenChannelMutes()
            .givenSearchMessagesResult(SearchMessagesResult())
            .givenRepositorySelectChannels()
            .givenSearchOptions(searchOptions)
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Messages("hello"))
        advanceUntilIdle()

        verify(chatClient).searchMessages(
            channelFilter = eq(RecordingSearchOptions.messageChannelFilter),
            messageFilter = eq(RecordingSearchOptions.messageFilter),
            offset = anyOrNull(),
            limit = anyOrNull(),
            next = anyOrNull(),
            sort = eq(RecordingSearchOptions.messageSort),
        )
        val expectedParams = ChannelListSearchOptions.MessageSearchParams(
            query = "hello",
            currentUser = User(id = currentUserId),
            listFilter = queryFilter,
        )
        assertEquals(listOf(expectedParams), searchOptions.messageParams.distinct())
    }

    @Test
    fun `Given search options and no initial filter When searching messages Should pass the default filter`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val viewModel = Fixture(chatClient, initialFilters = null)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .givenSearchOptions(searchOptions)
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            val expectedFilter = Filters.defaultChannelListFilter(User(id = currentUserId))
            assertEquals(expectedFilter, searchOptions.messageParams.last().listFilter)
        }

    @Test
    fun `Given predefined filter and search options When searching messages Should pass no list filter`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .givenSearchOptions(searchOptions)
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            verify(chatClient).searchMessages(
                channelFilter = eq(RecordingSearchOptions.messageChannelFilter),
                messageFilter = eq(RecordingSearchOptions.messageFilter),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = anyOrNull(),
            )
            assertNull(searchOptions.messageParams.last().listFilter)
        }

    @Test
    fun `Given search options that skip the message search When searching messages Should not search`() = runTest {
        val chatClient: ChatClient = mock()
        val searchOptions = RecordingSearchOptions(skipMessageSearch = true)
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
            .givenChannelMutes()
            .givenSearchOptions(searchOptions)
            .get(this)

        viewModel.setSearchQuery(SearchQuery.Messages("hello"))
        advanceUntilIdle()

        verify(chatClient, never()).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `Given search options and message search results When loading more Should search with their filters`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val firstPage = SearchMessagesResult(
                messages = listOf(randomMessage(cid = "messaging:channel1")),
                next = "cursor_page2",
            )
            whenever(
                chatClient.searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()),
            ).doReturn(firstPage.asCall(), SearchMessagesResult().asCall())
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenRepositorySelectChannels(listOf(channel1))
                .givenSearchOptions(searchOptions)
                .get(this)
            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()

            verify(chatClient, times(2)).searchMessages(
                channelFilter = eq(RecordingSearchOptions.messageChannelFilter),
                messageFilter = eq(RecordingSearchOptions.messageFilter),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = anyOrNull(),
            )
            assertTrue(searchOptions.messageParams.all { it.query == "hello" })
        }

    @Test
    fun `Given predefined filter and the deprecated messageSearchSort When searching messages Should pass the sort`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messageSearchSort = QuerySortByField.descByName<Message>("created_at")
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenPredefined(name = "vip_filter")
                .givenMessageSearchSort(messageSearchSort)
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this)

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            verify(chatClient).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = eq(messageSearchSort),
            )
        }

    @Test
    fun `Given grouped view model and the deprecated messageSearchSort When searching messages Should pass the sort`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messageSearchSort = QuerySortByField.descByName<Message>("created_at")
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenMessageSearchSort(messageSearchSort)
                .givenSearchMessagesResult(SearchMessagesResult())
                .givenRepositorySelectChannels()
                .get(this, groupKey = "team-a")

            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()

            verify(chatClient).searchMessages(
                channelFilter = any(),
                messageFilter = any(),
                offset = anyOrNull(),
                limit = anyOrNull(),
                next = anyOrNull(),
                sort = eq(messageSearchSort),
            )
        }

    @Test
    fun `Given search options that skip the next message page When loading more Should not search again`() =
        runTest {
            val chatClient: ChatClient = mock()
            val searchOptions = RecordingSearchOptions()
            val firstPage = SearchMessagesResult(
                messages = listOf(randomMessage(cid = "messaging:channel1")),
                next = "cursor_page2",
            )
            val viewModel = Fixture(chatClient)
                .givenCurrentUser()
                .givenChannelsQuery()
                .givenChannelsState(channelsStateData = ChannelsStateData.Result(listOf(channel1)))
                .givenChannelMutes()
                .givenSearchMessagesResult(firstPage)
                .givenRepositorySelectChannels(listOf(channel1))
                .givenSearchOptions(searchOptions)
                .get(this)
            viewModel.setSearchQuery(SearchQuery.Messages("hello"))
            advanceUntilIdle()
            searchOptions.skipMessageSearch = true

            viewModel.loadMore()
            advanceUntilIdle()

            verify(chatClient, times(1)).searchMessages(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        }

    /** Returns fixed filters and sort, and records the params it is called with. */
    private class RecordingSearchOptions(
        var skipMessageSearch: Boolean = false,
    ) : ChannelListSearchOptions() {
        val channelParams = mutableListOf<ChannelSearchParams>()
        val messageParams = mutableListOf<MessageSearchParams>()

        override fun channelFilter(params: ChannelSearchParams): FilterObject {
            channelParams += params
            return channelFilter
        }

        override fun channelSort(params: ChannelSearchParams): QuerySorter<Channel> {
            channelParams += params
            return channelSort
        }

        override fun messageChannelFilter(params: MessageSearchParams): FilterObject? {
            messageParams += params
            return messageChannelFilter.takeUnless { skipMessageSearch }
        }

        override fun messageFilter(params: MessageSearchParams): FilterObject {
            messageParams += params
            return messageFilter
        }

        override fun messageSort(params: MessageSearchParams): QuerySorter<Message> {
            messageParams += params
            return messageSort
        }

        companion object {
            val channelFilter = Filters.autocomplete("member.user.name", "custom")
            val channelSort = QuerySortByField.ascByName<Channel>("name")
            val messageChannelFilter = Filters.eq("type", "team")
            val messageFilter = Filters.eq("pinned", true)
            val messageSort = QuerySortByField.descByName<Message>("created_at")
        }
    }

    @Test
    fun `Given a channel action fails When muting Should emit an action error event`() = runTest {
        val chatClient: ChatClient = mock()
        whenever(chatClient.muteChannel(any(), any(), eq(null)))
            .doReturn(Error.GenericError("network error").asCall())
        val viewModel = Fixture(chatClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .get(this)

        viewModel.events.test {
            viewModel.muteChannel(channel1)
            val event = awaitItem()
            assertInstanceOf(ChannelListEvent.ActionError::class.java, event)
            assertEquals(ChannelListAction.MuteChannel, (event as ChannelListEvent.ActionError).action)
        }
    }

    @Test
    fun `Given delete succeeds When deleting a channel Should emit a channel deleted event`() = runTest {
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

        viewModel.events.test {
            viewModel.deleteConversation(channel1)
            assertEquals(ChannelListEvent.ChannelDeleted, awaitItem())
        }
    }

    @Test
    fun `Given delete fails When deleting a channel Should emit an action error event`() = runTest {
        val chatClient: ChatClient = mock()
        val channelClient: ChannelClient = mock()
        whenever(channelClient.delete()).doReturn(Error.GenericError("network error").asCall())
        val viewModel = Fixture(chatClient, channelClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .get(this)

        viewModel.events.test {
            viewModel.deleteConversation(channel1)
            val event = awaitItem()
            assertInstanceOf(ChannelListEvent.ActionError::class.java, event)
            assertEquals(ChannelListAction.DeleteChannel, (event as ChannelListEvent.ActionError).action)
        }
    }

    @Test
    fun `Given pinning a channel fails Should emit a pin action error`() = runActionErrorTest(
        expected = ChannelListAction.PinChannel,
        stub = { chatClient, _ -> whenever(chatClient.pinChannel(any(), any())).doReturn(failedCall()) },
        action = { it.pinChannel(channel1) },
    )

    @Test
    fun `Given unpinning a channel fails Should emit an unpin action error`() = runActionErrorTest(
        expected = ChannelListAction.UnpinChannel,
        stub = { chatClient, _ -> whenever(chatClient.unpinChannel(any(), any())).doReturn(failedCall()) },
        action = { it.unpinChannel(channel1) },
    )

    @Test
    fun `Given marking a channel unread fails Should emit a mark unread action error`() = runActionErrorTest(
        expected = ChannelListAction.MarkChannelUnread,
        stub = { chatClient, _ ->
            whenever(chatClient.markUnread(channel1.type, channel1.id)).doReturn(failedCall())
        },
        action = { it.markChannelUnread(channel1) },
    )

    @Test
    fun `Given marking a channel read fails Should emit a mark read action error`() = runActionErrorTest(
        expected = ChannelListAction.MarkChannelRead,
        stub = { chatClient, _ ->
            whenever(chatClient.markRead(channel1.type, channel1.id)).doReturn(failedCall())
        },
        action = { it.markChannelRead(channel1) },
    )

    @Test
    fun `Given archiving a channel fails Should emit an archive action error`() = runActionErrorTest(
        expected = ChannelListAction.ArchiveChannel,
        stub = { chatClient, _ -> whenever(chatClient.archiveChannel(any(), any())).doReturn(failedCall()) },
        action = { it.archiveChannel(channel1) },
    )

    @Test
    fun `Given unarchiving a channel fails Should emit an unarchive action error`() = runActionErrorTest(
        expected = ChannelListAction.UnarchiveChannel,
        stub = { chatClient, _ -> whenever(chatClient.unarchiveChannel(any(), any())).doReturn(failedCall()) },
        action = { it.unarchiveChannel(channel1) },
    )

    @Test
    fun `Given unmuting a channel fails Should emit an unmute action error`() = runActionErrorTest(
        expected = ChannelListAction.UnmuteChannel,
        stub = { chatClient, _ -> whenever(chatClient.unmuteChannel(any(), any())).doReturn(failedCall()) },
        action = { it.unmuteChannel(channel1) },
    )

    @Test
    fun `Given leaving a group fails Should emit a leave action error`() = runActionErrorTest(
        expected = ChannelListAction.LeaveGroup,
        stub = { _, channelClient ->
            whenever(channelClient.removeMembers(any(), anyOrNull(), anyOrNull())).doReturn(failedCall())
        },
        action = { it.leaveGroup(channel1) },
    )

    @Test
    fun `Given muting a user fails Should emit a mute user action error`() = runActionErrorTest(
        expected = ChannelListAction.MuteUser,
        stub = { chatClient, _ -> whenever(chatClient.muteUser(any(), anyOrNull())).doReturn(failedCall()) },
        action = { it.muteUser("userId") },
    )

    @Test
    fun `Given unmuting a user fails Should emit an unmute user action error`() = runActionErrorTest(
        expected = ChannelListAction.UnmuteUser,
        stub = { chatClient, _ -> whenever(chatClient.unmuteUser(any())).doReturn(failedCall()) },
        action = { it.unmuteUser("userId") },
    )

    @Test
    fun `Given blocking a user fails Should emit a block action error`() = runActionErrorTest(
        expected = ChannelListAction.BlockUser,
        stub = { chatClient, _ -> whenever(chatClient.blockUser(any())).doReturn(failedCall()) },
        action = { it.blockUser("userId") },
    )

    @Test
    fun `Given unblocking a user fails Should emit an unblock action error`() = runActionErrorTest(
        expected = ChannelListAction.UnblockUser,
        stub = { chatClient, _ -> whenever(chatClient.unblockUser(any())).doReturn(failedCall()) },
        action = { it.unblockUser("userId") },
    )

    private fun <T : Any> failedCall(): io.getstream.result.call.Call<T> = Error.GenericError("network error").asCall()

    private fun runActionErrorTest(
        expected: ChannelListAction,
        stub: (ChatClient, ChannelClient) -> Unit,
        action: (ChannelListViewModel) -> Unit,
    ) = runTest {
        val chatClient: ChatClient = mock()
        val channelClient: ChannelClient = mock()
        stub(chatClient, channelClient)
        val viewModel = Fixture(chatClient, channelClient)
            .givenCurrentUser()
            .givenChannelsQuery()
            .givenChannelsState(
                channelsStateData = ChannelsStateData.Result(listOf(channel1, channel2)),
                loading = false,
            )
            .givenChannelMutes()
            .givenIsOffline(false)
            .get(this)

        viewModel.events.test {
            action(viewModel)
            val event = awaitItem()
            assertInstanceOf(ChannelListEvent.ActionError::class.java, event)
            assertEquals(expected, (event as ChannelListEvent.ActionError).action)
        }
    }

    private fun connectedFixture(
        channels: List<Channel> = listOf(channel1),
        initialFilters: FilterObject? = queryFilter,
    ) = Fixture(initialFilters = initialFilters)
        .givenCurrentUser()
        .givenChannelsQuery()
        .givenChannelsState(channelsStateData = ChannelsStateData.Result(channels))
        .givenChannelMutes()

    private class Fixture(
        val chatClient: ChatClient = mock(),
        private val channelClient: ChannelClient = mock(),
        private val initialSort: QuerySorter<Channel> = querySort,
        private val initialFilters: FilterObject? = queryFilter,
    ) {
        private val clientState: ClientState = mock()
        private val user = MutableStateFlow<User?>(null)
        private val initializationState = MutableStateFlow(InitializationState.NOT_INITIALIZED)
        private val stateRegistry: StateRegistry = mock()
        private val globalState: GlobalState = mock()
        private val repositoryFacade: RepositoryFacade = mock()
        private var messageSearchSort: QuerySorter<Message>? = null
        private var predefinedFilterName: String? = null
        private var predefinedFilterValues: Map<String, Any>? = null
        private var predefinedSortValues: Map<String, Any>? = null
        private var searchDebounceMs: Long = ChannelListViewModel.SEARCH_DEBOUNCE_MS
        private var searchOptions: ChannelListSearchOptions = ChannelListSearchOptions()

        init {
            val statePlugin: StatePlugin = mock()
            whenever(globalState.typingChannels) doReturn MutableStateFlow(emptyMap())
            whenever(globalState.muted) doReturn MutableStateFlow(emptyList())
            whenever(globalState.blockedUserIds) doReturn MutableStateFlow(emptyList())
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
            whenever(clientState.user) doReturn user
            whenever(clientState.initializationState) doReturn initializationState
            whenever(chatClient.awaitInitializationState(any())) doReturn InitializationState.COMPLETE
            whenever(chatClient.repositoryFacade) doReturn repositoryFacade
            whenever(globalState.channelDraftMessages) doReturn MutableStateFlow(emptyMap())
        }

        fun givenCurrentUser(currentUser: User = User(id = currentUserId)) = apply {
            connectUser(currentUser)
        }

        fun reconnectSameUser() {
            initializationState.value = InitializationState.INITIALIZING
            initializationState.value = InitializationState.COMPLETE
        }

        fun startConnectingUser(newUser: User) {
            // connectUser sets the user before the client is ready.
            initializationState.value = InitializationState.INITIALIZING
            user.value = newUser
        }

        fun disconnectUser() {
            // Same order as ChatClient.disconnect.
            initializationState.value = InitializationState.NOT_INITIALIZED
            user.value = null
        }

        fun connectUser(newUser: User) {
            user.value = newUser
            initializationState.value = InitializationState.COMPLETE
        }

        fun givenChannelMutes(channelMutes: List<ChannelMute> = emptyList()) = apply {
            whenever(globalState.channelMutes) doReturn MutableStateFlow(channelMutes)
        }

        fun givenUserMutes(userMutes: List<Mute> = emptyList()) = apply {
            whenever(globalState.muted) doReturn MutableStateFlow(userMutes)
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

        fun givenSearchDebounceMs(searchDebounceMs: Long) = apply {
            this.searchDebounceMs = searchDebounceMs
        }

        fun givenSearchOptions(searchOptions: ChannelListSearchOptions) = apply {
            this.searchOptions = searchOptions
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
            givenChannelsState(queryChannelsState)
        }

        fun givenChannelsState(queryChannelsState: QueryChannelsState) = apply {
            whenever(stateRegistry.queryChannels(any())) doReturn queryChannelsState
        }

        fun get(testScope: TestScope, groupKey: String? = null): ChannelListViewModel {
            val name = predefinedFilterName
            val channelListViewModel = when {
                groupKey != null -> groupedViewModel(groupKey)
                name != null -> predefinedViewModel(name)
                else -> standardViewModel()
            }
            testScope.advanceUntilIdle()
            return channelListViewModel
        }

        private fun groupedViewModel(groupKey: String): ChannelListViewModel = if (messageSearchSort != null) {
            @Suppress("DEPRECATION")
            ChannelListViewModel(
                chatClient = chatClient,
                groupKey = groupKey,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                messageSearchSort = messageSearchSort,
                globalState = MutableStateFlow(globalState),
            )
        } else {
            ChannelListViewModel(
                chatClient = chatClient,
                groupKey = groupKey,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                globalState = MutableStateFlow(globalState),
                searchOptions = searchOptions,
            )
        }

        private fun predefinedViewModel(name: String): ChannelListViewModel = if (messageSearchSort != null) {
            @Suppress("DEPRECATION")
            ChannelListViewModel(
                chatClient = chatClient,
                predefinedFilterName = name,
                filterValues = predefinedFilterValues,
                sortValues = predefinedSortValues,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                messageSearchSort = messageSearchSort,
                globalState = MutableStateFlow(globalState),
            )
        } else {
            ChannelListViewModel(
                chatClient = chatClient,
                predefinedFilterName = name,
                filterValues = predefinedFilterValues,
                sortValues = predefinedSortValues,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                globalState = MutableStateFlow(globalState),
                searchOptions = searchOptions,
            )
        }

        private fun standardViewModel(): ChannelListViewModel = if (messageSearchSort != null) {
            @Suppress("DEPRECATION")
            ChannelListViewModel(
                chatClient = chatClient,
                initialSort = initialSort,
                initialFilters = initialFilters,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                messageSearchSort = messageSearchSort,
                globalState = MutableStateFlow(globalState),
            )
        } else {
            ChannelListViewModel(
                chatClient = chatClient,
                initialSort = initialSort,
                initialFilters = initialFilters,
                searchDebounceMs = searchDebounceMs,
                draftMessagesEnabled = false,
                chatEventHandlerFactory = ChatEventHandlerFactory(clientState),
                globalState = MutableStateFlow(globalState),
                searchOptions = searchOptions,
            )
        }
    }

    companion object {

        private const val currentUserId = "user-id"

        private val queryFilter = Filters.and(
            Filters.eq("type", "messaging"),
            Filters.`in`("members", currentUserId),
        )
        private val querySort = QuerySortByField.descByName<Channel>("lastUpdated")

        private fun searchFilter(query: String) = Filters.and(
            Filters.eq("type", "messaging"),
            Filters.`in`("members", currentUserId),
            Filters.and(
                Filters.autocomplete("name", query),
                Filters.`in`("members", currentUserId),
            ),
        )

        private val currentUser = User(id = "currentUser")
        private val otherUser = User(id = "otherUser")

        private val channel1: Channel = Channel(
            type = "messaging",
            id = "channel1",
        )
        private val channel2: Channel = Channel(
            type = "messaging",
            id = "channel2",
        )
        private val directChannel = Channel(
            type = "messaging",
            id = "!members-currentUser-otherUser",
            members = listOf(
                Member(user = currentUser),
                Member(user = otherUser),
            ),
        )
        private val otherUserMute = Mute(
            user = currentUser,
            target = otherUser,
            createdAt = Date(),
            updatedAt = Date(),
            expires = null,
        )
    }
}
