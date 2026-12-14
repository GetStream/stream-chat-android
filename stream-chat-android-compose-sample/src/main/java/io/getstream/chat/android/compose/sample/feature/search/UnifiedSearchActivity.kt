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

package io.getstream.chat.android.compose.sample.feature.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import io.getstream.chat.android.compose.sample.data.customSettings
import io.getstream.chat.android.compose.sample.feature.channel.draft.DraftChannelActivity
import io.getstream.chat.android.compose.sample.ui.SampleChatTheme
import io.getstream.chat.android.compose.sample.ui.channel.ChannelActivity
import io.getstream.chat.android.compose.ui.search.UnifiedSearchScreen
import io.getstream.chat.android.compose.viewmodel.search.UnifiedSearchViewModelFactory

/**
 * Searches people, channels and messages at once, and opens the selected result. Selecting a person without a
 * one-to-one conversation yet opens a draft conversation with them.
 */
class UnifiedSearchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = customSettings()
        val viewModelFactory = UnifiedSearchViewModelFactory(
            isUserSearchEnabled = true,
            channelsMatchMemberNames = settings.isMemberNameSearchEnabled,
            messagesIncludeMembers = true,
        )
        setContent {
            SampleChatTheme {
                Box(modifier = Modifier.safeDrawingPadding()) {
                    UnifiedSearchScreen(
                        viewModelFactory = viewModelFactory,
                        onBackPressed = ::finish,
                        onChannelClick = { channel -> openChannel(channelId = channel.cid) },
                        onMessageClick = { message ->
                            openChannel(
                                channelId = message.cid,
                                messageId = message.id,
                                parentMessageId = message.parentId,
                            )
                        },
                        onStartChatClick = { user -> openDraftChannel(memberId = user.id) },
                    )
                }
            }
        }
    }

    private fun openDraftChannel(memberId: String) {
        startActivity(DraftChannelActivity.createIntent(this, memberIds = listOf(memberId)))
    }

    private fun openChannel(channelId: String, messageId: String? = null, parentMessageId: String? = null) {
        startActivity(ChannelActivity.createIntent(this, channelId, messageId, parentMessageId))
    }

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, UnifiedSearchActivity::class.java)
    }
}
