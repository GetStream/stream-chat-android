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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.ui.common.feature.search.UnifiedSearchController

/**
 * A ViewModel factory for creating a [UnifiedSearchViewModel].
 *
 * @param sections The sections to search, in the order they are shown. The supported sections are
 * [SearchAllEntity.USERS] ("People"), [SearchAllEntity.CHANNELS] and [SearchAllEntity.MESSAGES]. Other entities and
 * repeated sections are ignored, and the default sections are searched when none is left. By default, channels then
 * messages. People are searched only when the list has [SearchAllEntity.USERS], for example
 * `listOf(SearchAllEntity.USERS, SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES)`. A user search can be slow in
 * apps with many users, and the whole search waits for it.
 * @param previewItemCount The number of results each section shows before "See all", at least 1. The first results
 * of a section are at most 10, the default page size of the server, so a higher count shows 10.
 * @param pageSize The number of results requested each time "See all" loads more results of a section, kept between
 * 1 and 30.
 * @param channelsMatchMemberNames Whether channels also match the query as a prefix of a member's name, so a channel
 * without a name, such as a one-to-one conversation, can be found by who is in it. Any member's name counts, the
 * current user's included, so typing their own name finds all of their channels.
 * @param messagesIncludeMembers Whether each message result includes up to 4 members of its channel. Off by default.
 * A system message, such as "Ann joined the channel", shows its channel instead of its sender. When on, a channel
 * without a name shows the names and avatars of its members, as in the channel list. When off, it shows the sender.
 * @param chatClient The [ChatClient] that runs the search.
 *
 * @see UnifiedSearchViewModel
 */
public class UnifiedSearchViewModelFactory(
    private val sections: List<SearchAllEntity> = listOf(SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES),
    private val previewItemCount: Int = DEFAULT_PREVIEW_ITEM_COUNT,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val channelsMatchMemberNames: Boolean = false,
    private val messagesIncludeMembers: Boolean = false,
    private val chatClient: ChatClient = ChatClient.instance(),
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == UnifiedSearchViewModel::class.java) {
            "UnifiedSearchViewModelFactory can only create instances of UnifiedSearchViewModel"
        }
        @Suppress("UNCHECKED_CAST")
        return UnifiedSearchViewModel(
            controller = UnifiedSearchController(
                sections = sections,
                pageSize = pageSize,
                channelsMatchMemberNames = channelsMatchMemberNames,
                messagesIncludeMembers = messagesIncludeMembers,
                chatClient = chatClient,
            ),
            previewItemCount = previewItemCount.coerceAtLeast(1),
            user = chatClient.clientState.user,
        ) as T
    }

    private companion object {
        private const val DEFAULT_PREVIEW_ITEM_COUNT = 3
        private const val DEFAULT_PAGE_SIZE = 30
    }
}
