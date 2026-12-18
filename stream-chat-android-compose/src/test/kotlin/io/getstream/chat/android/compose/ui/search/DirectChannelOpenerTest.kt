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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.util.StreamSnackbarHost
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVisuals
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.User
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class DirectChannelOpenerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val openedChannels = mutableListOf<Channel>()
    private val startedChats = mutableListOf<User>()
    private var lookups = 0
    private var pendingLookup: ((Result<List<Channel>>) -> Unit)? = null
    private lateinit var open: (User) -> Unit
    private lateinit var snackbarHostState: SnackbarHostState
    private lateinit var snackbarScope: CoroutineScope

    @Before
    fun setUp() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            ChatTheme {
                snackbarHostState = remember(::SnackbarHostState)
                snackbarScope = rememberCoroutineScope()
                Box {
                    open = rememberDirectChannelOpener(
                        findDirectChannel = { _, onResult ->
                            if (pendingLookup != null) {
                                false
                            } else {
                                lookups++
                                pendingLookup = onResult
                                true
                            }
                        },
                        onChannelClick = openedChannels::add,
                        onStartChatClick = startedChats::add,
                        snackbarHostState = snackbarHostState,
                    )
                    StreamSnackbarHost(hostState = snackbarHostState)
                }
            }
        }
    }

    @Test
    fun `a fast lookup opens the conversation without a snackbar`() {
        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs / 2)
        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        completeLookup(Result.Success(listOf(DirectChannel)))
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs * 2)

        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(listOf(DirectChannel), openedChannels) }
    }

    @Test
    fun `a slow lookup shows a loading snackbar until the conversation opens`() {
        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + FrameMs)
        composeTestRule.onNodeWithText(Opening).assertExists()

        completeLookup(Result.Success(emptyList()))
        composeTestRule.mainClock.advanceTimeBy(AnimationMs)

        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(listOf(Person), startedChats) }
    }

    @Test
    fun `a failed lookup shows an error that can look up again`() {
        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + FrameMs)
        completeLookup(Result.Failure(Error.GenericError("Offline")))
        composeTestRule.mainClock.advanceTimeBy(AnimationMs)

        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        composeTestRule.onNodeWithText("Couldn't open").assertExists()
        composeTestRule.onNodeWithText("Try again").performClick()
        composeTestRule.mainClock.advanceTimeBy(FrameMs)

        composeTestRule.runOnIdle { assertEquals(2, lookups) }
        assertEquals(emptyList<Channel>(), openedChannels)
    }

    @Test
    fun `a second tap while a lookup runs leaves no loading snackbar behind`() {
        composeTestRule.runOnUiThread {
            open(Person)
            open(Person)
        }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + FrameMs)
        completeLookup(Result.Success(listOf(DirectChannel)))
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + AnimationMs)

        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        composeTestRule.runOnIdle {
            assertEquals(1, lookups)
            assertEquals(listOf(DirectChannel), openedChannels)
        }
    }

    @Test
    fun `a slow lookup keeps another snackbar, and its failure replaces it`() {
        composeTestRule.runOnUiThread {
            snackbarScope.launch {
                snackbarHostState.showSnackbar(
                    StreamSnackbarVisuals(message = LoadMoreFailed, duration = SnackbarDuration.Indefinite),
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(FrameMs)
        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + AnimationMs)

        composeTestRule.onNodeWithText(Opening).assertDoesNotExist()
        composeTestRule.onNodeWithText(LoadMoreFailed).assertExists()

        completeLookup(Result.Failure(Error.GenericError("Offline")))
        composeTestRule.mainClock.advanceTimeBy(AnimationMs)

        composeTestRule.onNodeWithText("Couldn't open").assertExists()
        composeTestRule.onNodeWithText(LoadMoreFailed).assertDoesNotExist()
    }

    @Test
    fun `a slow lookup replaces the error of an earlier one`() {
        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + FrameMs)
        completeLookup(Result.Failure(Error.GenericError("Offline")))
        composeTestRule.mainClock.advanceTimeBy(AnimationMs)
        composeTestRule.onNodeWithText("Couldn't open").assertExists()

        composeTestRule.runOnUiThread { open(Person) }
        composeTestRule.mainClock.advanceTimeBy(OpeningSnackbarDelayMs + AnimationMs)

        composeTestRule.onNodeWithText(Opening).assertExists()
        composeTestRule.onNodeWithText("Couldn't open").assertDoesNotExist()
    }

    private fun completeLookup(result: Result<List<Channel>>) {
        composeTestRule.runOnUiThread {
            val onResult = requireNotNull(pendingLookup)
            pendingLookup = null
            onResult(result)
        }
    }

    private companion object {
        private const val Opening = "Opening…"
        private const val LoadMoreFailed = "Error loading more"
        private const val FrameMs = 16L
        private const val AnimationMs = 1_000L
        private val Person = User(id = "mateo", name = "Mateo Alvarez")
        private val DirectChannel = Channel(type = "messaging", id = "!members-mateo")
    }
}
