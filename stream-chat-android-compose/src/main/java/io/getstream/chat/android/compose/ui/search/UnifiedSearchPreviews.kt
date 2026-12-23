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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.util.StreamSnackbar
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVariant
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVisuals
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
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
    PreviewSearch(
        query = PreviewQuery,
        state = PreviewResults.copy(users = null),
        sections = PreviewSections - SearchAllEntity.USERS,
    )
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchHighlightedMatchesPreview() {
    ChatTheme { UnifiedSearchHighlightedMatches() }
}

/** Message rows with a match in each text, cut by the end of the line, and in a right-to-left text. */
@Composable
internal fun UnifiedSearchHighlightedMatches() {
    Column {
        listOf(
            Triple("Mateo", "Mateo Ruiz", "Ask Mateo Alvarez about the launch"),
            Triple("Montgomery", "Maximiliana Hill", "The numbers from last quarter are in Montgomery's deck"),
            Triple("محمد", "محمد علي", "هل يمكنك سؤال محمد عن موعد الإطلاق؟"),
        ).forEach { (query, sender, text) ->
            DefaultUnifiedSearchMessageItem(
                message = Message(
                    text = text,
                    user = User(id = "sender", name = sender),
                    createdAt = Date(PreviewMessageTime),
                    channelInfo = ChannelInfo(name = "Team $query", memberCount = 5),
                ),
                query = query,
                currentUser = PreviewCurrentUser,
                onClick = {},
            )
        }
    }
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
    Box {
        PreviewSeeAll(PreviewResults.messages!!.copy(next = "next", isLoadMoreFailed = true))
        val message = stringResource(R.string.stream_compose_unified_search_load_more_failed)
        StreamSnackbar(
            snackbarData = PreviewSnackbarData(
                StreamSnackbarVisuals(
                    message = message,
                    actionLabel = stringResource(R.string.stream_compose_unified_search_try_again),
                    variant = StreamSnackbarVariant.Error,
                ),
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(StreamTokens.spacingMd),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchOpeningPreview() {
    ChatTheme { UnifiedSearchOpening() }
}

/** The results while the one-to-one conversation with a selected person is looked up. */
@Composable
internal fun UnifiedSearchOpening() {
    PreviewSearchWithSnackbar(
        StreamSnackbarVisuals(
            message = stringResource(R.string.stream_compose_unified_search_opening),
            variant = StreamSnackbarVariant.Loading,
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun UnifiedSearchOpenFailedPreview() {
    ChatTheme { UnifiedSearchOpenFailed() }
}

/** The results after the one-to-one conversation with a selected person could not be looked up. */
@Composable
internal fun UnifiedSearchOpenFailed() {
    PreviewSearchWithSnackbar(
        StreamSnackbarVisuals(
            message = stringResource(R.string.stream_compose_unified_search_open_failed),
            actionLabel = stringResource(R.string.stream_compose_unified_search_try_again),
            variant = StreamSnackbarVariant.Error,
        ),
    )
}

@Composable
private fun PreviewSearchWithSnackbar(visuals: StreamSnackbarVisuals) {
    Box {
        PreviewSearch(query = PreviewQuery, state = PreviewResults)
        StreamSnackbar(
            snackbarData = PreviewSnackbarData(visuals),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(StreamTokens.spacingMd),
        )
    }
}

private class PreviewSnackbarData(override val visuals: SnackbarVisuals) : SnackbarData {
    override fun dismiss() = Unit
    override fun performAction() = Unit
}

@Composable
private fun PreviewSearch(query: String, state: UnifiedSearchState, sections: List<SearchAllEntity> = PreviewSections) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatTheme.colors.backgroundCoreApp),
    ) {
        // The search bar takes the focus in an effect, which can run before or after a snapshot is taken.
        Box(modifier = Modifier.focusProperties { canFocus = false }) {
            UnifiedSearchBar(query = query, onQueryChange = {}, onBackPressed = {})
        }
        UnifiedSearchContent(
            state = state,
            query = query,
            sections = sections,
            previewItemCount = LoadingItemCount,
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
        DefaultUnifiedSearchSeeAllHeader(entity = SearchAllEntity.MESSAGES, query = PreviewQuery, onBackPressed = {})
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

private val PreviewSections = listOf(SearchAllEntity.USERS, SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES)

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
        id = "!members-mateo",
        members = listOf(Member(user = PreviewCurrentUser), Member(user = PreviewPeople.first())),
        memberCount = 2,
    ),
)

private val DayMillis = TimeUnit.DAYS.toMillis(1)

private val PreviewDesignChannel = ChannelInfo(cid = "messaging:design", name = "SDK Design", memberCount = 8)
private val PreviewTeamChannel = ChannelInfo(cid = "messaging:team", name = "Team Mateo", memberCount = 5)
private val PreviewDirectChannel = ChannelInfo(cid = "messaging:direct", memberCount = 2)
private val PreviewFarewellChannel = ChannelInfo(
    cid = "messaging:farewell",
    name = "Mateo's Farewell",
    memberCount = 12,
    members = PreviewPeople.map { Member(user = it) },
)

private val PreviewTextMessages = listOf(
    Triple("Mateo shared the Q4 numbers in the deck", User(id = "elena", name = "Elena Barros"), PreviewDirectChannel),
    Triple("Can you ask Mateo about the launch date?", User(id = "maya", name = "Maya Ross"), PreviewTeamChannel),
    Triple("Pairing with Mateo on the crash fix today", User(id = "wesley", name = "Wesley Lau"), PreviewDirectChannel),
    Triple("The specs from Mateo are in the Figma file", User(id = "lina", name = "Lina Park"), PreviewDesignChannel),
).mapIndexed { index, (text, user, channel) ->
    Message(
        id = "message-$index",
        cid = channel.cid.orEmpty(),
        text = text,
        user = user,
        createdAt = Date(PreviewMessageTime - index * DayMillis),
        channelInfo = channel,
    )
}

private val PreviewMessages = PreviewTextMessages + Message(
    id = "message-system",
    cid = PreviewFarewellChannel.cid.orEmpty(),
    text = "Mateo Costa joined the channel",
    type = MessageType.SYSTEM,
    user = PreviewPeople.last(),
    createdAt = Date(PreviewMessageTime - PreviewTextMessages.size * DayMillis),
    channelInfo = PreviewFarewellChannel,
)

private val PreviewResults = UnifiedSearchState(
    query = PreviewQuery,
    users = UnifiedSearchSection(items = PreviewPeople),
    channels = UnifiedSearchSection(items = PreviewChannels),
    messages = UnifiedSearchSection(items = PreviewMessages, next = "next"),
)

/** 2025-11-12 14:20 UTC. */
private const val PreviewMessageTime = 1_762_957_200_000L
