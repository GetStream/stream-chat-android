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

@file:Suppress("TooManyFunctions")

package io.getstream.chat.android.compose.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllSectionError
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchSection
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchState
import java.util.Date
import java.util.concurrent.TimeUnit

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchEmptyPreview() {
    ChatTheme { UnifiedSearchEmpty() }
}

/** The search before anything is typed, with user search enabled. */
@Composable
internal fun UnifiedSearchEmpty() {
    PreviewSearch(query = "", state = UnifiedSearchState())
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchLoadingPreview() {
    ChatTheme { UnifiedSearchLoading() }
}

/** The search while the results load. */
@Composable
internal fun UnifiedSearchLoading() {
    PreviewSearch(query = PreviewQuery, state = UnifiedSearchState(query = PreviewQuery, isLoading = true))
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchResultsPreview() {
    ChatTheme { UnifiedSearchResults() }
}

/** The first results of each section. */
@Composable
internal fun UnifiedSearchResults() {
    PreviewSearch(query = PreviewQuery, state = PreviewResults)
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchResultsWithoutPeoplePreview() {
    ChatTheme { UnifiedSearchResultsWithoutPeople() }
}

/** The first results of each section, with user search disabled. */
@Composable
internal fun UnifiedSearchResultsWithoutPeople() {
    PreviewSearch(query = PreviewQuery, state = PreviewResults.copy(users = null), isUserSearchEnabled = false)
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchNoResultsPreview() {
    ChatTheme { UnifiedSearchNoResults() }
}

/** A search that no section has results for. */
@Composable
internal fun UnifiedSearchNoResults() {
    PreviewSearch(
        query = "Mateoo",
        state = UnifiedSearchState(
            query = "Mateoo",
            users = UnifiedSearchSection(),
            channels = UnifiedSearchSection(),
            messages = UnifiedSearchSection(),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchFailedPreview() {
    ChatTheme { UnifiedSearchFailed() }
}

/** A search whose whole request failed. */
@Composable
internal fun UnifiedSearchFailed() {
    PreviewSearch(query = PreviewQuery, state = UnifiedSearchState(query = PreviewQuery, isFailed = true))
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchSectionFailedPreview() {
    ChatTheme { UnifiedSearchSectionFailed() }
}

/** A search whose messages section failed, while the other sections have results. */
@Composable
internal fun UnifiedSearchSectionFailed() {
    PreviewSearch(
        query = PreviewQuery,
        state = PreviewResults.copy(
            messages = UnifiedSearchSection(
                error = SearchAllSectionError(SearchAllSectionError.Code.BACKEND_TIMEOUT, "Timed out"),
            ),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchQueryTooLongPreview() {
    ChatTheme { UnifiedSearchQueryTooLong() }
}

/** A query at the length limit, with the warning above the results. */
@Composable
internal fun UnifiedSearchQueryTooLong() {
    val query = "Mateo said the launch is planned on Monday with the growth team and the design t"
    PreviewSearch(query = query, state = PreviewResults.copy(query = query))
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchSeeAllMessagesPreview() {
    ChatTheme { UnifiedSearchSeeAllMessages() }
}

/** The full list of the messages section, loading its next page. */
@Composable
internal fun UnifiedSearchSeeAllMessages() {
    PreviewSeeAll(PreviewResults.messages!!.copy(next = "next"))
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchSeeAllLoadMoreFailedPreview() {
    ChatTheme { UnifiedSearchSeeAllLoadMoreFailed() }
}

/** The full list of the messages section, whose next page failed. */
@Composable
internal fun UnifiedSearchSeeAllLoadMoreFailed() {
    PreviewSeeAll(PreviewResults.messages!!.copy(next = "next", isLoadMoreFailed = true))
}

@Composable
private fun PreviewSearch(query: String, state: UnifiedSearchState, isUserSearchEnabled: Boolean = true) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatTheme.colors.backgroundCoreApp),
    ) {
        UnifiedSearchBar(query = query, onQueryChange = {}, onBackPressed = {})
        UnifiedSearchContent(
            state = state,
            query = query,
            isUserSearchEnabled = isUserSearchEnabled,
            currentUser = PreviewCurrentUser,
            actions = PreviewActions,
        )
    }
}

@Composable
private fun PreviewSeeAll(messages: UnifiedSearchSection<Message>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatTheme.colors.backgroundCoreApp),
    ) {
        UnifiedSearchSectionListHeader(entity = SearchAllEntity.MESSAGES, query = PreviewQuery, onBackPressed = {})
        UnifiedSearchSectionList(
            entity = SearchAllEntity.MESSAGES,
            state = PreviewResults.copy(messages = messages),
            currentUser = PreviewCurrentUser,
            actions = PreviewActions,
        )
    }
}

private const val PreviewQuery = "Mateo"

private val PreviewCurrentUser = User(id = "me", name = "Me")

private val PreviewActions = UnifiedSearchActions(
    onUserClick = {},
    onChannelClick = {},
    onMessageClick = {},
    onSeeAllClick = {},
    onSectionRetryClick = {},
    onLoadMore = {},
    onRetryClick = {},
)

private val PreviewPeople = listOf(
    User(id = "mateo", name = "Mateo Alvarez"),
    User(id = "mateo.ruiz", name = "Mateo Ruiz"),
    User(id = "mbianchi", name = "Mateo Bianchi"),
    User(id = "mateo.costa", name = "Mateo Costa"),
)

private val PreviewChannels = listOf(
    Channel(
        type = "messaging",
        id = "farewell",
        name = "Mateo's Farewell",
        members = PreviewPeople.map { Member(user = it) },
        memberCount = 12,
    ),
    Channel(
        type = "messaging",
        id = "team",
        name = "Team Mateo",
        members = PreviewPeople.dropLast(1).map { Member(user = it) },
        memberCount = 5,
    ),
)

private val DayMillis = TimeUnit.DAYS.toMillis(1)

private val PreviewDesignChannel = ChannelInfo(cid = "messaging:design", name = "Design", memberCount = 8)

private val PreviewMessages = listOf(
    "Mateo shared the Q4 numbers in the deck" to User(id = "elena", name = "Elena Barros"),
    "Can you ask Mateo about the launch date?" to User(id = "maya", name = "Maya Ross"),
    "Pairing with Mateo on the crash fix today" to User(id = "wesley", name = "Wesley Lau"),
    "The specs from Mateo are in the Figma file" to User(id = "lina", name = "Lina Park"),
).mapIndexed { index, (text, user) ->
    Message(
        id = "message-$index",
        cid = "messaging:design",
        text = text,
        user = user,
        createdAt = Date(PreviewMessageTime - index * DayMillis),
        channelInfo = PreviewDesignChannel,
    )
}

private val PreviewResults = UnifiedSearchState(
    query = PreviewQuery,
    users = UnifiedSearchSection(items = PreviewPeople),
    channels = UnifiedSearchSection(items = PreviewChannels),
    messages = UnifiedSearchSection(items = PreviewMessages, next = "next"),
)

/** 2025-11-12 14:20 UTC. */
private const val PreviewMessageTime = 1_762_957_200_000L
