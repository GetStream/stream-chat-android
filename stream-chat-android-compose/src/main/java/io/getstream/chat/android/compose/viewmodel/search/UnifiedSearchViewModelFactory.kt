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
import io.getstream.chat.android.ui.common.feature.search.UnifiedSearchController

/**
 * A ViewModel factory for creating a [UnifiedSearchViewModel].
 *
 * @param isUserSearchEnabled Whether users are searched and shown in a "People" section. Off by default: a user
 * search can be slow in apps with many users, and the whole search waits for it.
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
    private val isUserSearchEnabled: Boolean = false,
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
                isUserSearchEnabled = isUserSearchEnabled,
                channelsMatchMemberNames = channelsMatchMemberNames,
                messagesIncludeMembers = messagesIncludeMembers,
                chatClient = chatClient,
            ),
            isUserSearchEnabled = isUserSearchEnabled,
            user = chatClient.clientState.user,
        ) as T
    }
}
