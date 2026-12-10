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

package io.getstream.chat.android.ai.compose

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import io.getstream.chat.android.ai.compose.util.internal.MarkdownParseContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * A compose rule that parses a growing reply on the test thread, in [parseContext]: in place by
 * default, or later on the main looper with `Dispatchers.Main`.
 *
 * Use it for every compose test in this module. The stock rule resumes effects on whichever thread
 * wakes them, so a parse finished on a background thread goes on to recompose there, racing the
 * test thread.
 */
@OptIn(ExperimentalTestApi::class)
internal fun createComposeRuleOnTestThread(
    parseContext: CoroutineContext = EmptyCoroutineContext,
): ComposeContentTestRule = createComposeRule(effectContext = MarkdownParseContext(parseContext))
