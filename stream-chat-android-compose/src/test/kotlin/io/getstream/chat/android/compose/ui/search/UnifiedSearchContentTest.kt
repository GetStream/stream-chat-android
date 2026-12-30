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

package io.getstream.chat.android.compose.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.util.StreamSnackbarHost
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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class UnifiedSearchContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val seeAllClicks = mutableListOf<SearchAllEntity>()
    private val sectionRetries = mutableListOf<SearchAllEntity>()
    private val loadMores = mutableListOf<SearchAllEntity>()
    private val userClicks = mutableListOf<User>()
    private var searchRetries = 0
    private val actions = UnifiedSearchActions(
        onUserClick = userClicks::add,
        onChannelClick = {},
        onMessageClick = {},
        onSeeAllClick = seeAllClicks::add,
        onSectionRetryClick = sectionRetries::add,
        onLoadMore = loadMores::add,
        onRetryClick = { searchRetries++ },
    )

    @Test
    fun `the search input takes the focus when it shows`() {
        composeTestRule.setContent {
            ChatTheme { UnifiedSearchBar(query = "", onQueryChange = {}, onBackPressed = {}) }
        }

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchInput").assertIsFocused()
    }

    @Test
    fun `see all shows only for a section with more results than it shows`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                channels = UnifiedSearchSection(items = channels(3)),
                messages = UnifiedSearchSection(items = messages(1), next = "next"),
            ),
        )

        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchSeeAll").assertCountEquals(1)
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSeeAll").performClick()
        assertEquals(listOf(SearchAllEntity.MESSAGES), seeAllClicks)
    }

    @Test
    fun `a section shows its first 3 results`() {
        setContent(UnifiedSearchState(query = Query, channels = UnifiedSearchSection(items = channels(5))))

        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchChannelItem").assertCountEquals(3)
        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchSeeAll").assertCountEquals(1)
    }

    @Test
    fun `a section shows the configured number of first results`() {
        setContent(
            UnifiedSearchState(query = Query, channels = UnifiedSearchSection(items = channels(5))),
            previewItemCount = 5,
        )

        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchChannelItem").assertCountEquals(5)
        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchSeeAll").assertCountEquals(0)
    }

    @Test
    fun `the sections show in the configured order, and only the searched ones`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                users = UnifiedSearchSection(items = listOf(User(id = "mateo", name = "Mateo"))),
                channels = UnifiedSearchSection(items = channels(1)),
                messages = UnifiedSearchSection(items = messages(1)),
            ),
            sections = listOf(SearchAllEntity.MESSAGES, SearchAllEntity.USERS),
        )

        val headers = composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchSectionHeader")
        headers.assertCountEquals(2)
        headers[0].assert(hasAnyDescendant(hasText("Messages")))
        headers[1].assert(hasAnyDescendant(hasText("People")))
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchChannelItem").assertDoesNotExist()
    }

    @Test
    fun `a failed section can be requested again`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                channels = UnifiedSearchSection(items = channels(1)),
                messages = UnifiedSearchSection(error = error(SearchAllSectionError.Code.BACKEND_TIMEOUT)),
            ),
        )

        composeTestRule.onNodeWithText("Couldn't load messages").assertExists()
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionRetry").performClick()
        assertEquals(listOf(SearchAllEntity.MESSAGES), sectionRetries)
    }

    @Test
    fun `a section that failed with an unexpected error can't be requested again`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                channels = UnifiedSearchSection(items = channels(1)),
                messages = UnifiedSearchSection(error = error(SearchAllSectionError.Code.INTERNAL_ERROR)),
            ),
        )

        composeTestRule.onNodeWithText("Couldn't load messages").assertExists()
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionRetry").assertDoesNotExist()
    }

    @Test
    fun `an unsupported section is hidden`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                channels = UnifiedSearchSection(items = channels(1)),
                messages = UnifiedSearchSection(error = error(SearchAllSectionError.Code.UNSUPPORTED)),
            ),
        )

        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchSectionHeader").assertCountEquals(1)
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionError").assertDoesNotExist()
    }

    @Test
    fun `no visible section shows no results`() {
        setContent(
            UnifiedSearchState(
                query = Query,
                channels = UnifiedSearchSection(),
                messages = UnifiedSearchSection(error = error(SearchAllSectionError.Code.UNSUPPORTED)),
            ),
        )

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchNoResults").assertExists()
    }

    @Test
    fun `a typed query that is not searched yet shows loading`() {
        setContent(
            state = UnifiedSearchState(query = "mat", channels = UnifiedSearchSection(items = channels(1))),
            query = "mateo",
        )

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchLoading").assertExists()
    }

    @Test
    fun `an empty field shows the hint`() {
        setContent(state = UnifiedSearchState(), query = " ")

        composeTestRule.onNodeWithText("Start typing to search").assertExists()
    }

    @Test
    fun `the current user can't be selected`() {
        val currentUser = User(id = "me", name = "Me")
        val other = User(id = "other", name = "Other")
        setContent(
            UnifiedSearchState(query = Query, users = UnifiedSearchSection(items = listOf(currentUser, other))),
            currentUser = currentUser,
        )

        composeTestRule.onNodeWithText("Me").assertExists()
        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchUserItem")[0].assertHasNoClickAction()
        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchUserItem")[1].assertHasClickAction().performClick()
        assertEquals(listOf(other), userClicks)
    }

    @Test
    fun `a person shows the username, or the ID when there is none`() {
        val withUsername = User(id = "u-1", name = "Mateo Alvarez", extraData = mapOf("username" to "mateo"))
        val withoutUsername = User(id = "u-2", name = "Mateo Ruiz")
        setContent(UnifiedSearchState(query = Query, users = UnifiedSearchSection(items = listOf(withUsername, withoutUsername))))

        composeTestRule.onNodeWithText("@mateo").assertExists()
        composeTestRule.onNodeWithText("@u-2").assertExists()
        composeTestRule.onNodeWithText("@u-1").assertDoesNotExist()
    }

    @Test
    fun `the full list loads its next page when its end shows`() {
        setSectionList(UnifiedSearchSection(items = messages(2), next = "next"))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchLoadingMore").assertExists()
        composeTestRule.runOnIdle { assertEquals(listOf(SearchAllEntity.MESSAGES), loadMores) }
    }

    @Test
    fun `the row that loads more results has a label for TalkBack`() {
        setSectionList(UnifiedSearchSection(items = messages(2), next = "next"))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchLoadingMore")
            .assert(hasContentDescription("Loading more results"))
    }

    @Test
    fun `see all names its section for TalkBack`() {
        setContent(UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = messages(1), next = "next")))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSeeAll").assert(hasContentDescription("See all, Messages"))
    }

    @Test
    fun `the live region of the query limit warning is there before the warning shows`() {
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchBar(query = "mateo", onQueryChange = {}, onBackPressed = {})
            }
        }

        composeTestRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assertExists()
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchQueryLimit").assertDoesNotExist()
    }

    @Test
    fun `the query limit warning is read by TalkBack when it shows`() {
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchBar(query = "a".repeat(MaxQueryLength), onQueryChange = {}, onBackPressed = {})
            }
        }

        composeTestRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(hasText("Searches can be up to 80 characters"))
    }

    @Test
    fun `a failed next page keeps the results and is not requested again while its row stays shown`() {
        var state by mutableStateOf(
            UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = messages(2), next = "next")),
        )
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchSectionList(entity = SearchAllEntity.MESSAGES, state = state, currentUser = null, actions = actions)
            }
        }
        composeTestRule.runOnIdle { assertEquals(1, loadMores.size) }

        state = UnifiedSearchState(
            query = Query,
            messages = UnifiedSearchSection(items = messages(2), next = "next", isLoadMoreFailed = true),
        )

        composeTestRule.onAllNodesWithTag("Stream_UnifiedSearchMessageItem").assertCountEquals(2)
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchLoadingMore").assertExists()
        composeTestRule.runOnIdle { assertEquals(1, loadMores.size) }
    }

    @Test
    fun `a failed next page tells it with a snackbar that stays and can load it again`() {
        composeTestRule.setContent {
            ChatTheme {
                val snackbarHostState = remember(::SnackbarHostState)
                Box {
                    LoadMoreFailedSnackbar(
                        entity = SearchAllEntity.MESSAGES,
                        state = UnifiedSearchState(
                            query = Query,
                            messages = UnifiedSearchSection(items = messages(1), next = "next", isLoadMoreFailed = true),
                        ),
                        snackbarHostState = snackbarHostState,
                        onRetryClick = loadMores::add,
                    )
                    StreamSnackbarHost(hostState = snackbarHostState)
                }
            }
        }

        composeTestRule.onNodeWithText("Error loading more").assertExists()
        // It stays until the user acts, so a list too short to scroll can still load the page again.
        composeTestRule.mainClock.advanceTimeBy(SnackbarLongDurationMs * 2)
        composeTestRule.onNodeWithText("Error loading more").assertExists()
        composeTestRule.onNodeWithText("Try again").performClick()
        composeTestRule.runOnIdle { assertEquals(listOf(SearchAllEntity.MESSAGES), loadMores) }
    }

    @Test
    fun `the load more snackbar goes away when the user leaves the list`() {
        var isListShown by mutableStateOf(true)
        composeTestRule.setContent {
            ChatTheme {
                val snackbarHostState = remember(::SnackbarHostState)
                Box {
                    if (isListShown) {
                        LoadMoreFailedSnackbar(
                            entity = SearchAllEntity.MESSAGES,
                            state = UnifiedSearchState(
                                query = Query,
                                messages = UnifiedSearchSection(next = "next", isLoadMoreFailed = true),
                            ),
                            snackbarHostState = snackbarHostState,
                            onRetryClick = loadMores::add,
                        )
                    }
                    StreamSnackbarHost(hostState = snackbarHostState)
                }
            }
        }
        composeTestRule.onNodeWithText("Error loading more").assertExists()

        isListShown = false

        composeTestRule.onNodeWithText("Error loading more").assertDoesNotExist()
    }

    @Test
    fun `the full list header names the query once it is known`() {
        var query by mutableStateOf("")
        composeTestRule.setContent {
            ChatTheme {
                DefaultUnifiedSearchSeeAllHeader(entity = SearchAllEntity.MESSAGES, query = query, onBackPressed = {})
            }
        }
        composeTestRule.onNodeWithText("Results for", substring = true).assertDoesNotExist()

        query = Query

        composeTestRule.onNodeWithText("Results for \"mateo\"").assertExists()
    }

    @Test
    fun `a message of a group channel shows the channel after the sender`() {
        val message = message(channelInfo = ChannelInfo(cid = "messaging:team", name = "Team Mateo", memberCount = 5))
        setContent(UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = listOf(message))))

        composeTestRule.onNodeWithText("Maya Ross · Team Mateo").assertExists()
    }

    @Test
    fun `a message of a direct conversation shows the sender only`() {
        val message = message(channelInfo = ChannelInfo(cid = "messaging:direct", name = "Maya", memberCount = 2))
        setContent(UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = listOf(message))))

        composeTestRule.onNodeWithText("Maya Ross").assertExists()
        composeTestRule.onNodeWithText("Maya Ross · Maya").assertDoesNotExist()
    }

    @Test
    fun `a direct conversation under channels shows the other member and direct message`() {
        val channel = Channel(
            type = "messaging",
            id = "!members-direct",
            members = listOf(Member(user = CurrentUser), Member(user = User(id = "mateo", name = "Mateo Alvarez"))),
            memberCount = 2,
        )
        setContent(
            UnifiedSearchState(query = Query, channels = UnifiedSearchSection(items = listOf(channel))),
            currentUser = CurrentUser,
        )

        composeTestRule.onNodeWithText("Mateo Alvarez").assertExists()
        composeTestRule.onNodeWithText("Direct message").assertExists()
        composeTestRule.onNodeWithText("2 Members").assertDoesNotExist()
    }

    @Test
    fun `a group channel under channels shows its member count`() {
        val channel = Channel(
            type = "messaging",
            id = "farewell",
            name = "Mateo's Farewell",
            members = listOf(Member(user = CurrentUser), Member(user = User(id = "mateo", name = "Mateo Alvarez"))),
            memberCount = 12,
        )
        setContent(
            UnifiedSearchState(query = Query, channels = UnifiedSearchSection(items = listOf(channel))),
            currentUser = CurrentUser,
        )

        composeTestRule.onNodeWithText("12 Members").assertExists()
        composeTestRule.onNodeWithText("Direct message").assertDoesNotExist()
    }

    @Test
    fun `a system message shows its channel instead of the sender`() {
        val message = systemMessage(ChannelInfo(cid = "messaging:growth", name = "Growth Squad", memberCount = 5))
        setContent(UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = listOf(message))))

        composeTestRule.onNodeWithText("Growth Squad").assertExists()
        composeTestRule.onNodeWithText("Mateo Alvarez joined the channel").assertExists()
        composeTestRule.onNodeWithText("Mateo Alvarez").assertDoesNotExist()
        composeTestRule.onNodeWithText("Mateo Alvarez · Growth Squad").assertDoesNotExist()
    }

    @Test
    fun `a system message of a channel without a name shows its members`() {
        val members = listOf(
            Member(user = CurrentUser),
            Member(user = User(id = "bob", name = "Bob Smith")),
            Member(user = User(id = "carla", name = "Carla Diaz")),
        )
        val message = systemMessage(ChannelInfo(cid = "messaging:abc", memberCount = 3, members = members))
        setContent(
            UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = listOf(message))),
            currentUser = CurrentUser,
        )

        composeTestRule.onNodeWithText("Bob Smith", substring = true).assertExists()
        composeTestRule.onNodeWithText("Mateo Alvarez").assertDoesNotExist()
    }

    @Test
    fun `a system message of a channel without a name or members shows the sender`() {
        val message = systemMessage(ChannelInfo(cid = "messaging:abc", memberCount = 3))
        setContent(UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = listOf(message))))

        composeTestRule.onNodeWithText("Mateo Alvarez").assertExists()
    }

    @Test
    fun `a person highlights the match in the name and in the username`() {
        val user = User(id = "1", name = "Mateo Ruiz", extraData = mapOf("username" to "mateo.ruiz"))
        setContent(UnifiedSearchState(query = Query, users = UnifiedSearchSection(items = listOf(user))))

        assertEquals(listOf("Mateo"), highlightsOf("Mateo Ruiz"))
        assertEquals(listOf("mateo"), highlightsOf("@mateo.ruiz"))
    }

    @Test
    fun `the at sign before a username is not searched`() {
        val user = User(id = "1", name = "Mateo Ruiz", extraData = mapOf("username" to "mateo.ruiz"))
        setContent(UnifiedSearchState(query = "@mateo", users = UnifiedSearchSection(items = listOf(user))))

        assertEquals(emptyList<String>(), highlightsOf("@mateo.ruiz"))
    }

    @Test
    fun `a channel highlights the match in its name, or in the name of the person of a direct chat`() {
        val group = Channel(type = "messaging", id = "farewell", name = "Mateo's Farewell", memberCount = 12)
        val direct = Channel(
            type = "messaging",
            id = "direct",
            members = listOf(Member(user = CurrentUser), Member(user = User(id = "mateo", name = "Mateo Alvarez"))),
            memberCount = 2,
        )
        setContent(
            state = UnifiedSearchState(query = Query, channels = UnifiedSearchSection(items = listOf(group, direct))),
            currentUser = CurrentUser,
        )

        assertEquals(listOf("Mateo"), highlightsOf("Mateo's Farewell"))
        assertEquals(listOf("Mateo"), highlightsOf("Mateo Alvarez"))
    }

    @Test
    fun `a message highlights the match in the sender, the channel name and the text, with only the text in bold`() {
        val message = message(ChannelInfo(cid = "messaging:team", name = "Team Mateo", memberCount = 5))
            .copy(user = User(id = "mateo", name = "Mateo Ross"))
        setSectionList(UnifiedSearchSection(items = listOf(message)))

        val title = "Mateo Ross · Team Mateo"
        assertEquals(listOf("Mateo", "Mateo"), highlightsOf(title))
        assertEquals(listOf("Mateo"), highlightsOf(message.text))
        assertEquals(listOf(null, null), matchWeightsOf(title))
        assertEquals(listOf(FontWeight.SemiBold), matchWeightsOf(message.text))
    }

    @Test
    fun `a message highlights the matched terms in the text, and the query in the sender and the channel name`() {
        val message = message(ChannelInfo(cid = "messaging:team", name = "Testing Team", memberCount = 5))
            .copy(user = User(id = "test", name = "Test User"), text = "This is a test", matchedTerms = listOf("test"))
        setSectionList(
            UnifiedSearchState(query = "Testing", messages = UnifiedSearchSection(items = listOf(message))),
        )

        assertEquals(listOf("Testing"), highlightsOf("Test User · Testing Team"))
        assertEquals(listOf("test"), highlightsOf("This is a test"))
        assertEquals(listOf(FontWeight.SemiBold), matchWeightsOf("This is a test"))
    }

    @Test
    fun `a system message highlights the match in the name of its channel`() {
        val message = systemMessage(ChannelInfo(cid = "messaging:team", name = "Team Mateo", memberCount = 5))
        setSectionList(UnifiedSearchSection(items = listOf(message)))

        assertEquals(listOf("Mateo"), highlightsOf("Team Mateo"))
    }

    @Test
    fun `the You of an own message is not highlighted`() {
        val message = message(ChannelInfo(cid = "messaging:direct", memberCount = 2)).copy(user = CurrentUser)
        setContent(
            state = UnifiedSearchState(query = "you", messages = UnifiedSearchSection(items = listOf(message))),
            currentUser = CurrentUser,
        )

        assertEquals(emptyList<String>(), highlightsOf("You"))
        assertEquals(listOf("you"), highlightsOf(message.text))
    }

    @Test
    fun `the full list asks again after a page that only had results already loaded`() {
        var state by mutableStateOf(
            UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = messages(2), next = "first")),
        )
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchSectionList(entity = SearchAllEntity.MESSAGES, state = state, currentUser = null, actions = actions)
            }
        }
        composeTestRule.runOnIdle { assertEquals(1, loadMores.size) }

        state = UnifiedSearchState(query = Query, messages = UnifiedSearchSection(items = messages(2), next = "second"))

        composeTestRule.runOnIdle { assertEquals(2, loadMores.size) }
    }

    @Test
    fun `the full list of a failed search can search again`() {
        setSectionList(UnifiedSearchState(query = Query, isFailed = true))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchRetry").performClick()
        assertEquals(1, searchRetries)
    }

    @Test
    fun `the full list of a failed section can request it again`() {
        setSectionList(
            UnifiedSearchState(
                query = Query,
                messages = UnifiedSearchSection(error = error(SearchAllSectionError.Code.BACKEND_TIMEOUT)),
            ),
        )

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionRetry").performClick()
        assertEquals(listOf(SearchAllEntity.MESSAGES), sectionRetries)
    }

    @Test
    fun `the full list shows placeholder rows while a failed section is requested again`() {
        setSectionList(
            UnifiedSearchState(
                query = Query,
                messages = UnifiedSearchSection(
                    error = error(SearchAllSectionError.Code.BACKEND_TIMEOUT),
                    isReloading = true,
                ),
            ),
        )

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionLoading").assertExists()
        composeTestRule.onNodeWithTag("Stream_UnifiedSearchSectionError").assertDoesNotExist()
    }

    @Test
    fun `the full list of a section with nothing to show shows no results`() {
        setSectionList(UnifiedSearchState(query = Query, messages = UnifiedSearchSection()))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchNoResults").assertExists()
    }

    @Test
    fun `the full list without a next page loads nothing more`() {
        setSectionList(UnifiedSearchSection(items = messages(2)))

        composeTestRule.onNodeWithTag("Stream_UnifiedSearchLoadingMore").assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(emptyList<SearchAllEntity>(), loadMores) }
    }

    /** The highlighted parts of the text that reads [text], in their order. */
    private fun highlightsOf(text: String): List<String> =
        matchesOf(text).map { text.substring(it.start, it.end) }

    /** The font weight that each highlighted part of the text that reads [text] sets. */
    private fun matchWeightsOf(text: String): List<FontWeight?> = matchesOf(text).map { match ->
        shownText(text).spanStyles.last { it.start == match.start && it.end == match.end }.item.fontWeight
    }

    private fun matchesOf(text: String) =
        shownText(text).getStringAnnotations(start = 0, end = text.length).sortedBy { it.start }

    private fun shownText(text: String): AnnotatedString =
        composeTestRule.onNodeWithText(text, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()

    private fun setContent(
        state: UnifiedSearchState,
        query: String = state.query,
        currentUser: User? = null,
        sections: List<SearchAllEntity> = AllSections,
        previewItemCount: Int = 3,
    ) {
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchContent(
                    state = state,
                    query = query,
                    sections = sections,
                    previewItemCount = previewItemCount,
                    currentUser = currentUser,
                    actions = actions,
                )
            }
        }
    }

    private fun setSectionList(messages: UnifiedSearchSection<Message>) {
        setSectionList(UnifiedSearchState(query = Query, messages = messages))
    }

    private fun setSectionList(state: UnifiedSearchState) {
        composeTestRule.setContent {
            ChatTheme {
                UnifiedSearchSectionList(
                    entity = SearchAllEntity.MESSAGES,
                    state = state,
                    currentUser = null,
                    actions = actions,
                )
            }
        }
    }

    private fun channels(count: Int) = List(count) {
        Channel(type = "messaging", id = "channel-$it", name = "Channel $it")
    }

    private fun messages(count: Int) = List(count) {
        Message(id = "message-$it", cid = "messaging:general", text = "Message $it", user = User(id = "user-$it"))
    }

    private fun message(channelInfo: ChannelInfo) = Message(
        id = "message",
        cid = channelInfo.cid.orEmpty(),
        text = "Can you ask Mateo about the launch date?",
        user = User(id = "maya", name = "Maya Ross"),
        channelInfo = channelInfo,
    )

    private fun systemMessage(channelInfo: ChannelInfo) = Message(
        id = "system",
        cid = channelInfo.cid.orEmpty(),
        text = "Mateo Alvarez joined the channel",
        type = MessageType.SYSTEM,
        user = User(id = "mateo", name = "Mateo Alvarez"),
        channelInfo = channelInfo,
    )

    private fun error(code: SearchAllSectionError.Code) = SearchAllSectionError(code, "Failed")

    private companion object {
        private const val Query = "mateo"
        private val CurrentUser = User(id = "me", name = "Me")
        private val AllSections = listOf(SearchAllEntity.USERS, SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES)
        private const val SnackbarLongDurationMs = 10_000L
    }
}
