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

package io.getstream.chat.android.compose.ui.messages.attachments.poll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.BackButton
import io.getstream.chat.android.compose.ui.components.button.StreamButton
import io.getstream.chat.android.compose.ui.components.button.StreamButtonStyleDefaults
import io.getstream.chat.android.compose.ui.theme.ChatTheme

/**
 * Poll's creation header (toolbar) Composable that consist of several components.
 *
 * @param modifier The [Modifier] for styling.
 * @param onBackPressed A lambda that will be executed if users click the back button on the default [leadingContent].
 * @param enabledCreation Represents if user can click the creation button or not.
 * @param onPollCreateClicked A lambda that will be executed if users click the poll creation button.
 * @param onPollCreateClickedLabel Semantic / accessibility label for [onPollCreateClicked].
 * @param leadingContent Customizable composable function that represents the leading content of a poll creation item, usually
 * holding a back action button.
 * @param centerContent Customizable composable function that represents the center content of a poll creation item, usually
 * holding information about the title.
 * @param trailingContent Customizable composable function that represents the trailing content of a poll creation item,
 * usually holding the creation action button.
 */
@Composable
public fun PollCreationHeader(
    modifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
    enabledCreation: Boolean,
    onPollCreateClicked: () -> Unit,
    onPollCreateClickedLabel: String? = null,
    leadingContent: @Composable (RowScope.() -> Unit)? = null,
    centerContent: @Composable (RowScope.() -> Unit)? = null,
    trailingContent: @Composable (RowScope.() -> Unit)? = null,
) {
    Surface(
        contentColor = ChatTheme.colors.textPrimary,
        modifier = modifier.fillMaxWidth(),
        color = ChatTheme.colors.backgroundCoreApp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingContent?.invoke(this) ?: DefaultPollOptionsHeaderLeadingContent(onBackPressed = onBackPressed)

            centerContent?.invoke(this) ?: DefaultPollOptionsHeaderCenterContent(
                modifier = Modifier.weight(1f),
                title = stringResource(id = R.string.stream_compose_poll_title),
            )

            trailingContent?.invoke(this) ?: DefaultPollOptionsHeaderTrailingContent(
                enabled = enabledCreation,
                onPollCreateClick = onPollCreateClicked,
                onPollCreateClickLabel = onPollCreateClickedLabel,
            )
        }
    }
}

@Composable
internal fun DefaultPollOptionsHeaderLeadingContent(onBackPressed: () -> Unit) {
    BackButton(
        painter = painterResource(id = R.drawable.stream_design_ic_arrow_left),
        onBackPressed = onBackPressed,
    )
}

@Composable
internal fun DefaultPollOptionsHeaderCenterContent(modifier: Modifier, title: String) {
    Column(
        modifier = modifier.height(IntrinsicSize.Max),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = ChatTheme.typography.headingMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = ChatTheme.colors.textPrimary,
        )
    }
}

@Composable
private fun DefaultPollOptionsHeaderTrailingContent(
    enabled: Boolean,
    onPollCreateClick: () -> Unit,
    onPollCreateClickLabel: String? = null,
) {
    val onClickLabel = onPollCreateClickLabel ?: stringResource(R.string.stream_compose_poll_create_action)
    StreamButton(
        modifier = Modifier.testTag("Stream_PollCreateButton"),
        onClick = onPollCreateClick,
        enabled = enabled,
        onClickLabel = onClickLabel,
        style = StreamButtonStyleDefaults.primarySolid,
    ) {
        Icon(
            painter = painterResource(R.drawable.stream_design_ic_checkmark),
            contentDescription = onClickLabel,
        )
    }
}

@Preview
@Composable
private fun PollCreationHeaderEnabledPreview() {
    ChatTheme {
        PollCreationHeaderEnabled()
    }
}

@Composable
internal fun PollCreationHeaderEnabled() {
    PollCreationHeader(enabledCreation = true, onPollCreateClicked = {})
}

@Preview
@Composable
private fun PollCreationHeaderDisabledPreview() {
    ChatTheme {
        PollCreationHeaderDisabled()
    }
}

@Composable
internal fun PollCreationHeaderDisabled() {
    PollCreationHeader(enabledCreation = false, onPollCreateClicked = {})
}
