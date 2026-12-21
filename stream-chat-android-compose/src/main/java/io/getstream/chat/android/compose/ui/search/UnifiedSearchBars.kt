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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.BackButton
import io.getstream.chat.android.compose.ui.components.HeaderScaffold
import io.getstream.chat.android.compose.ui.components.SearchInput
import io.getstream.chat.android.compose.ui.components.avatar.AvatarSize
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.SearchInputLabelParams
import io.getstream.chat.android.compose.ui.theme.SearchInputLeadingIconParams
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.SearchAllEntity

/**
 * The default search bar of the unified search: a back button and the search input, which takes the focus when it
 * shows.
 *
 * @param query The query in the input.
 * @param onValueChange Called with the new text when the user changes it.
 * @param onBackPressed Called when the user presses the back button.
 */
@Composable
internal fun DefaultUnifiedSearchInput(query: String, onValueChange: (String) -> Unit, onBackPressed: () -> Unit) {
    val focusRequester = remember(::FocusRequester)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(StreamTokens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(
            painter = painterResource(R.drawable.stream_design_ic_arrow_left),
            onBackPressed = onBackPressed,
        )
        SearchInput(
            modifier = Modifier
                .testTag("Stream_UnifiedSearchInput")
                .weight(1f)
                .focusRequester(focusRequester),
            query = query,
            onValueChange = onValueChange,
        )
    }
}

/**
 * The default field that opens the unified search from the channel list. It looks like the search input of the
 * channel list, with its leading icon and label.
 *
 * @param onClick Called when the field is clicked.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun DefaultChannelListUnifiedSearchInput(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(StreamTokens.radius3xl)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = ChannelListSearchInputMinHeight)
            .border(BorderStroke(1.dp, ChatTheme.colors.borderCoreDefault), shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = StreamTokens.spacingMd, vertical = StreamTokens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        with(ChatTheme.componentFactory) {
            SearchInputLeadingIcon(params = SearchInputLeadingIconParams())
            SearchInputLabel(params = SearchInputLabelParams())
        }
    }
}

/**
 * The default header of the full list of a section: a back button, the title of the section and the query.
 *
 * @param entity The section.
 * @param query The query of the results, or empty while it is not known yet.
 * @param onBackPressed Called when the user presses the back button.
 */
@Composable
internal fun DefaultUnifiedSearchSeeAllHeader(entity: SearchAllEntity, query: String, onBackPressed: () -> Unit) {
    HeaderScaffold(
        leadingContent = {
            BackButton(
                painter = painterResource(R.drawable.stream_design_ic_arrow_left),
                onBackPressed = onBackPressed,
            )
        },
        centerContent = {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = sectionTitle(entity),
                    style = ChatTheme.typography.headingSmall,
                    color = ChatTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The query is empty for a moment after the process is restored, until the search runs again.
                if (query.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.stream_compose_unified_search_see_all_subtitle, query),
                        style = ChatTheme.typography.captionDefault,
                        color = ChatTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingContent = { Spacer(modifier = Modifier.size(AvatarSize.ExtraLarge)) },
    )
}

private val ChannelListSearchInputMinHeight = 48.dp
