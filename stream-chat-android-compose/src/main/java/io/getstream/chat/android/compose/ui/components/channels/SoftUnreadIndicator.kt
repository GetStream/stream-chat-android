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

package io.getstream.chat.android.compose.ui.components.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChatTheme

/**
 * Shows a dot on a channel item that the user marked as unread as a whole, without picking a message. Such a channel
 * has no unread count, so the dot takes the place of [UnreadCountIndicator].
 *
 * @param modifier Modifier for styling.
 * @param color The color of the dot.
 */
@Composable
public fun SoftUnreadIndicator(
    modifier: Modifier = Modifier,
    color: Color = ChatTheme.colors.accentPrimary,
) {
    val description = stringResource(R.string.stream_compose_channel_item_marked_unread)
    Box(
        modifier = modifier
            .testTag("Stream_SoftUnreadIndicator")
            .size(20.dp)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(shape = CircleShape, color = color),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SoftUnreadIndicatorPreview() {
    ChatTheme {
        SoftUnreadIndicator()
    }
}
