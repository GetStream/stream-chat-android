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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.ui.theme.ChannelListSearchInputParams
import io.getstream.chat.android.compose.ui.theme.ChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.R as ComposeR

/**
 * Replaces the search input of the channel list with a field that opens the unified search.
 *
 * @param onSearchClick Called when the field is clicked.
 */
class UnifiedSearchEntryComponentFactory(private val onSearchClick: () -> Unit) : ChatComponentFactory {

    @Composable
    override fun ChannelListSearchInput(params: ChannelListSearchInputParams) {
        Row(
            modifier = params.modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .border(BorderStroke(1.dp, ChatTheme.colors.borderCoreDefault), CircleShape)
                .clickable(role = Role.Button, onClick = onSearchClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(ComposeR.drawable.stream_design_ic_search),
                contentDescription = null,
                tint = ChatTheme.colors.textTertiary,
            )
            Text(
                text = stringResource(ComposeR.string.stream_compose_search_input_hint),
                style = ChatTheme.typography.bodyDefault,
                color = ChatTheme.colors.textTertiary,
            )
        }
    }
}

/**
 * The component factory of a screen with a channel list: one whose search input opens the unified search when it is
 * enabled in the settings, and the default one otherwise.
 */
internal fun channelListComponentFactory(
    isUnifiedSearchEnabled: Boolean,
    onSearchClick: () -> Unit,
): ChatComponentFactory =
    if (isUnifiedSearchEnabled) UnifiedSearchEntryComponentFactory(onSearchClick) else object : ChatComponentFactory {}
