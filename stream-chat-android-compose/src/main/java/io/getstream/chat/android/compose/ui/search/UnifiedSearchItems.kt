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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.client.utils.message.isSystem
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.channels.list.ChannelListLoadingItem
import io.getstream.chat.android.compose.ui.components.EmptyContent
import io.getstream.chat.android.compose.ui.components.ShimmerProgressIndicator
import io.getstream.chat.android.compose.ui.components.Timestamp
import io.getstream.chat.android.compose.ui.components.avatar.AvatarSize
import io.getstream.chat.android.compose.ui.components.button.StreamButtonSize
import io.getstream.chat.android.compose.ui.components.button.StreamButtonStyleDefaults
import io.getstream.chat.android.compose.ui.components.button.StreamTextButton
import io.getstream.chat.android.compose.ui.theme.ChannelAvatarParams
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchSectionHeaderParams
import io.getstream.chat.android.compose.ui.theme.UserAvatarParams
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.utils.extensions.isOneToOne

/**
 * The default row of a user found by the unified search.
 *
 * @param user The user.
 * @param onClick Called when the user is clicked, or null when the user can't be selected.
 */
@Composable
internal fun DefaultUnifiedSearchUserItem(user: User, onClick: ((User) -> Unit)?) {
    Row(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchUserItem")
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick(user) } else Modifier)
            .heightIn(min = UserItemMinHeight)
            .padding(horizontal = StreamTokens.spacingMd, vertical = StreamTokens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingSm),
    ) {
        ChatTheme.componentFactory.UserAvatar(
            params = UserAvatarParams(user = user, modifier = Modifier.size(AvatarSize.Medium)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.name.ifBlank { user.id },
                style = ChatTheme.typography.bodyDefault,
                color = ChatTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "@${user.handle}",
                style = ChatTheme.typography.metadataDefault,
                color = ChatTheme.colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The username the search matched, from the custom data of the user, or the ID when there is none.
 */
private val User.handle: String
    get() = (extraData[UsernameKey] as? String)?.takeIf(String::isNotBlank) ?: id

/**
 * The default row of a channel found by the unified search. A one-to-one conversation shows "Direct message" below its
 * name, and any other channel its member count.
 *
 * @param channel The channel.
 * @param currentUser The currently logged in user.
 * @param onClick Called when the channel is clicked.
 */
@Composable
internal fun DefaultUnifiedSearchChannelItem(channel: Channel, currentUser: User?, onClick: (Channel) -> Unit) {
    Row(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchChannelItem")
            .fillMaxWidth()
            .clickable { onClick(channel) }
            .padding(StreamTokens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingMd),
    ) {
        ChatTheme.componentFactory.ChannelAvatar(
            params = ChannelAvatarParams(
                channel = channel,
                currentUser = currentUser,
                modifier = Modifier.size(AvatarSize.ExtraLarge),
            ),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
        ) {
            Text(
                text = ChatTheme.channelNameFormatter.formatChannelName(channel, currentUser),
                style = ChatTheme.typography.headingSmall,
                color = ChatTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (channel.isOneToOne(currentUser)) {
                    stringResource(R.string.stream_compose_unified_search_direct_message)
                } else {
                    val count = channel.memberCount
                    pluralStringResource(R.plurals.stream_compose_member_count, count, count)
                },
                style = ChatTheme.typography.captionDefault,
                color = ChatTheme.colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * The default row of a message found by the unified search. A system message, such as "Ann joined the channel", shows
 * the avatar and the name of its channel instead of its sender, as the channel list does. When the channel has neither
 * a name nor members to name it by, it shows the sender.
 *
 * @param message The message.
 * @param query The text the message was found for.
 * @param currentUser The currently logged in user.
 * @param onClick Called when the message is clicked.
 */
@Composable
internal fun DefaultUnifiedSearchMessageItem(
    message: Message,
    query: String,
    currentUser: User?,
    onClick: (Message) -> Unit,
) {
    Row(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchMessageItem")
            .fillMaxWidth()
            .clickable { onClick(message) }
            .padding(StreamTokens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingMd),
    ) {
        val systemMessageChannel = remember(message) { message.systemMessageChannel() }
        if (systemMessageChannel != null) {
            ChatTheme.componentFactory.ChannelAvatar(
                params = ChannelAvatarParams(
                    channel = systemMessageChannel,
                    currentUser = currentUser,
                    modifier = Modifier.size(AvatarSize.ExtraLarge),
                ),
            )
        } else {
            ChatTheme.componentFactory.UserAvatar(
                params = UserAvatarParams(user = message.user, modifier = Modifier.size(AvatarSize.ExtraLarge)),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = systemMessageChannel
                        ?.let { AnnotatedString(ChatTheme.channelNameFormatter.formatChannelName(it, currentUser)) }
                        ?: messageTitle(message, currentUser),
                    style = ChatTheme.typography.headingSmall,
                    color = ChatTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Timestamp(date = message.createdAt ?: message.createdLocallyAt)
            }
            Text(
                text = highlightMatches(text = message.text, query = query),
                style = ChatTheme.typography.captionDefault,
                color = ChatTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The sender of [message], followed by the name of its channel when it is a group channel: one with a name and more
 * than two members. A direct conversation shows the sender only.
 */
@Composable
private fun messageTitle(message: Message, currentUser: User?): AnnotatedString {
    val sender = if (message.user.id == currentUser?.id) {
        stringResource(R.string.stream_compose_channel_list_you)
    } else {
        message.user.name.ifBlank { message.user.id }
    }
    val channelName = message.channelInfo
        ?.takeIf { it.memberCount > DirectChannelMemberCount }
        ?.name
        ?.takeIf(String::isNotBlank)
    val channelColor = ChatTheme.colors.textSecondary
    val channelStyle = ChatTheme.typography.bodyDefault
    return buildAnnotatedString {
        append(sender)
        if (channelName != null) {
            withStyle(channelStyle.toSpanStyle().copy(color = channelColor)) {
                append(" · ")
                append(channelName)
            }
        }
    }
}

/**
 * The channel of this system message, built from its [Message.channelInfo], or null when this is not a system message
 * or its channel has neither a name nor members to name it by.
 */
private fun Message.systemMessageChannel(): Channel? {
    val info = channelInfo?.takeIf { isSystem() } ?: return null
    if (info.name.isNullOrBlank() && info.members.isEmpty()) return null
    return info.toChannel()
}

private fun ChannelInfo.toChannel(): Channel {
    val cidParts = cid.orEmpty().split(CidSeparator, limit = 2)
    return Channel(
        id = id ?: cidParts.getOrNull(1).orEmpty(),
        type = type ?: cidParts.getOrNull(0).orEmpty(),
        name = name.orEmpty(),
        image = image.orEmpty(),
        memberCount = memberCount,
        members = members,
    )
}

/**
 * [text] on one line, with each word of [query] in bold where a word of the text starts with it, ignoring the case.
 */
internal fun highlightMatches(text: String, query: String): AnnotatedString {
    val line = text.replace(LineBreaks, " ")
    val terms = query.split(Whitespace).filter(String::isNotEmpty)
    val matches = terms.flatMap { term ->
        generateSequence(line.indexOf(term, ignoreCase = true).takeIf { it >= 0 }) { previous ->
            line.indexOf(term, startIndex = previous + 1, ignoreCase = true).takeIf { it >= 0 }
        }
            .filter { start -> start == 0 || !line[start - 1].isLetterOrDigit() }
            .map { start -> start until start + term.length }
            .toList()
    }
    return buildAnnotatedString {
        append(line)
        matches.forEach { range -> addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), range.first, range.last + 1) }
    }
}

/**
 * The default header of a section of the unified search.
 *
 * @param entity The section.
 * @param onSeeAllClick Called when "See all" is clicked, or null to hide "See all".
 */
@Composable
internal fun DefaultUnifiedSearchSectionHeader(entity: SearchAllEntity, onSeeAllClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchSectionHeader")
            .fillMaxWidth()
            .background(ChatTheme.colors.backgroundCoreSurfaceSubtle)
            .heightIn(min = SectionHeaderMinHeight)
            .padding(horizontal = StreamTokens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            text = sectionTitle(entity),
            style = ChatTheme.typography.captionEmphasis,
            color = ChatTheme.colors.textSecondary,
        )
        if (onSeeAllClick != null) {
            Text(
                modifier = Modifier
                    .testTag("Stream_UnifiedSearchSeeAll")
                    .clickable(role = Role.Button, onClick = onSeeAllClick)
                    .padding(vertical = StreamTokens.spacingXs),
                text = stringResource(R.string.stream_compose_unified_search_see_all),
                style = ChatTheme.typography.captionEmphasis,
                color = ChatTheme.colors.accentPrimary,
            )
        }
    }
}

/**
 * The default content of a section that failed: an error notice and a button to request the section again.
 *
 * @param entity The section that failed.
 * @param onRetryClick Called when the user wants to request the section again.
 */
@Composable
internal fun DefaultUnifiedSearchSectionErrorContent(entity: SearchAllEntity, onRetryClick: () -> Unit) {
    Column(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchSectionError")
            .fillMaxWidth()
            .padding(horizontal = StreamTokens.spacingMd, vertical = StreamTokens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(StreamTokens.spacingSm),
    ) {
        UnifiedSearchNotice(
            painterId = R.drawable.stream_design_ic_exclamation_circle,
            iconTint = ChatTheme.colors.accentError,
            backgroundColor = ChatTheme.colors.backgroundUtilityErrorSubtle,
            title = sectionErrorTitle(entity),
            text = stringResource(R.string.stream_compose_unified_search_section_failed_description),
        )
        StreamTextButton(
            modifier = Modifier.testTag("Stream_UnifiedSearchSectionRetry"),
            onClick = onRetryClick,
            text = stringResource(R.string.stream_compose_unified_search_try_again),
            style = StreamButtonStyleDefaults.secondaryOutline,
            size = StreamButtonSize.Medium,
        )
    }
}

/**
 * The default content before anything is typed.
 *
 * @param modifier Modifier for styling.
 */
@Composable
internal fun DefaultUnifiedSearchEmptyContent(modifier: Modifier = Modifier) {
    EmptyContent(
        modifier = modifier
            .testTag("Stream_UnifiedSearchEmpty")
            .padding(horizontal = StreamTokens.spacing2xl),
        painter = painterResource(R.drawable.stream_design_ic_message_bubble),
        text = stringResource(R.string.stream_compose_unified_search_empty),
    )
}

/**
 * The default content while the results load: the title of each section above placeholder rows.
 *
 * @param entities The searched sections, in the order they are shown.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun DefaultUnifiedSearchLoadingContent(entities: List<SearchAllEntity>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.testTag("Stream_UnifiedSearchLoading")) {
        entities.forEach { entity ->
            ChatTheme.componentFactory.UnifiedSearchSectionHeader(
                params = UnifiedSearchSectionHeaderParams(entity = entity, onSeeAllClick = null),
            )
            UnifiedSearchLoadingItems(entity = entity, count = PreviewItemCount)
        }
    }
}

/**
 * The default content when no section has results for [query].
 *
 * @param query The text no section has results for.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun DefaultUnifiedSearchNoResultsContent(query: String, modifier: Modifier = Modifier) {
    EmptyContent(
        modifier = modifier
            .testTag("Stream_UnifiedSearchNoResults")
            .padding(horizontal = StreamTokens.spacing2xl),
        painter = painterResource(R.drawable.stream_design_ic_message_bubble),
        title = stringResource(R.string.stream_compose_unified_search_no_results_title, query),
        text = stringResource(R.string.stream_compose_unified_search_no_results_description),
    )
}

/**
 * The default content when the whole search failed.
 *
 * @param onRetryClick Called when the user wants to search again.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun DefaultUnifiedSearchErrorContent(onRetryClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .testTag("Stream_UnifiedSearchError")
            .padding(horizontal = StreamTokens.spacing2xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyContent(
            painter = painterResource(R.drawable.stream_design_ic_message_bubble),
            title = stringResource(R.string.stream_compose_unified_search_failed_title),
            text = stringResource(R.string.stream_compose_unified_search_failed_description),
        )
        Spacer(modifier = Modifier.size(StreamTokens.spacingMd))
        StreamTextButton(
            modifier = Modifier.testTag("Stream_UnifiedSearchRetry"),
            onClick = onRetryClick,
            text = stringResource(R.string.stream_compose_unified_search_try_again),
            style = StreamButtonStyleDefaults.secondaryOutline,
            size = StreamButtonSize.Medium,
        )
    }
}

/**
 * The warning shown while the query is at the length limit, and typing more is blocked.
 */
@Composable
internal fun UnifiedSearchQueryLimitNotice(maxLength: Int) {
    UnifiedSearchNotice(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchQueryLimit")
            .padding(start = StreamTokens.spacingMd, end = StreamTokens.spacingMd, bottom = StreamTokens.spacingSm),
        painterId = R.drawable.stream_design_ic_exclamation_triangle_fill,
        iconTint = ChatTheme.colors.accentWarning,
        backgroundColor = ChatTheme.colors.backgroundUtilityWarningSubtle,
        title = stringResource(R.string.stream_compose_unified_search_query_limit, maxLength),
    )
}

/**
 * Placeholder rows of the section of [entity], shaped like its rows.
 */
@Composable
internal fun UnifiedSearchLoadingItems(entity: SearchAllEntity, count: Int) {
    repeat(count) {
        if (entity == SearchAllEntity.USERS) UserLoadingItem() else ChannelListLoadingItem()
    }
}

/**
 * The title of the section of [entity].
 */
@Composable
internal fun sectionTitle(entity: SearchAllEntity): String = stringResource(
    when (entity) {
        SearchAllEntity.USERS -> R.string.stream_compose_unified_search_people
        SearchAllEntity.CHANNELS -> R.string.stream_compose_unified_search_channels
        else -> R.string.stream_compose_unified_search_messages
    },
)

@Composable
private fun sectionErrorTitle(entity: SearchAllEntity): String = stringResource(
    when (entity) {
        SearchAllEntity.USERS -> R.string.stream_compose_unified_search_people_failed
        SearchAllEntity.CHANNELS -> R.string.stream_compose_unified_search_channels_failed
        else -> R.string.stream_compose_unified_search_messages_failed
    },
)

@Composable
private fun UnifiedSearchNotice(
    painterId: Int,
    iconTint: Color,
    backgroundColor: Color,
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(StreamTokens.radiusLg))
            .background(backgroundColor)
            .padding(StreamTokens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
    ) {
        Icon(
            modifier = Modifier.size(NoticeIconSize),
            painter = painterResource(painterId),
            contentDescription = null,
            tint = iconTint,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ChatTheme.typography.metadataEmphasis,
                color = ChatTheme.colors.textPrimary,
            )
            if (text != null) {
                Text(
                    text = text,
                    style = ChatTheme.typography.metadataDefault,
                    color = ChatTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun UserLoadingItem() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = UserItemMinHeight)
            .padding(horizontal = StreamTokens.spacingMd, vertical = StreamTokens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingSm),
    ) {
        ShimmerProgressIndicator(
            modifier = Modifier
                .size(AvatarSize.Medium)
                .clip(CircleShape),
        )
        Column(verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs)) {
            ShimmerProgressIndicator(
                modifier = Modifier
                    .width(200.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(StreamTokens.radiusXs)),
            )
            ShimmerProgressIndicator(
                modifier = Modifier
                    .width(80.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(StreamTokens.radiusXs)),
            )
        }
    }
}

/** The number of results each section shows before "See all". */
internal const val PreviewItemCount = 3

private const val UsernameKey = "username"
private const val DirectChannelMemberCount = 2
private const val CidSeparator = ':'
private val LineBreaks = Regex("[\\r\\n]+")
private val Whitespace = Regex("\\s+")
private val UserItemMinHeight = 52.dp
private val SectionHeaderMinHeight = 36.dp
private val NoticeIconSize = 20.dp
