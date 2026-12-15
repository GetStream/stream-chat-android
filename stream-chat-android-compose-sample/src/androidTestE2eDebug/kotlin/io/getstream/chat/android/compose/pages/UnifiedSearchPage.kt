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

package io.getstream.chat.android.compose.pages

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import io.getstream.chat.android.e2e.test.uiautomator.appContext
import io.getstream.chat.android.compose.R as ComposeR

/**
 * The unified search, which searches people, channels and messages at once. It opens from the search entry of the
 * channel list header when the sample's unified search setting is on.
 */
class UnifiedSearchPage {

    companion object {
        /** The search entry of the channel list header. It has no test tag, so it is matched by its hint. */
        val entry get() = By.text(appContext.getString(ComposeR.string.stream_compose_search_input_hint))
        val searchField get() = By.res("Stream_UnifiedSearchInput")
        val seeAll get() = By.res("Stream_UnifiedSearchSeeAll")
        val sectionList get() = By.res("Stream_UnifiedSearchSectionList")
        val sectionError get() = By.res("Stream_UnifiedSearchSectionError")
        val sectionRetry get() = By.res("Stream_UnifiedSearchSectionRetry")

        fun sectionHeader(title: String): BySelector =
            By.res("Stream_UnifiedSearchSectionHeader").hasDescendant(By.text(title))

        fun user(name: String): BySelector = By.res("Stream_UnifiedSearchUserItem").hasDescendant(By.text(name))

        fun channel(name: String): BySelector = By.res("Stream_UnifiedSearchChannelItem").hasDescendant(By.text(name))

        /** The row of the one-to-one conversation with the user named [name]. */
        fun directMessage(name: String): BySelector = channel(name).hasDescendant(
            By.text(appContext.getString(ComposeR.string.stream_compose_unified_search_direct_message)),
        )

        fun message(text: String): BySelector = By.res("Stream_UnifiedSearchMessageItem").hasDescendant(By.text(text))

        val peopleTitle get() = appContext.getString(ComposeR.string.stream_compose_unified_search_people)
        val channelsTitle get() = appContext.getString(ComposeR.string.stream_compose_unified_search_channels)
        val messagesTitle get() = appContext.getString(ComposeR.string.stream_compose_unified_search_messages)
    }
}
