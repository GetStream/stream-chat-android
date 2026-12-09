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

package io.getstream.chat.android.compose.ui.components.messageactions

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.state.messageoptions.MessageOptionItemState
import io.getstream.chat.android.compose.state.messages.MessageAlignment
import io.getstream.chat.android.compose.ui.components.messageoptions.defaultMessageOptionsState
import io.getstream.chat.android.compose.ui.messages.list.LocalSelectedMessageSnapshot
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageActionsHeaderParams
import io.getstream.chat.android.compose.ui.theme.MessageActionsOptionsParams
import io.getstream.chat.android.compose.ui.theme.MessageContainerParams
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewMessageData
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.state.messages.MessageAction
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessagePosition
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Represents the options user can take after selecting a message.
 *
 * The selected message is shown in a centered pop-out overlay with a dark background,
 * reactions above it and a flat options list below.
 *
 * @param message The selected message.
 * @param messageOptions The available message options within the menu.
 * @param ownCapabilities Set of capabilities the user is given for the current channel.
 * For a full list @see [ChannelCapabilities].
 * @param onMessageAction Handler that propagates click events on each item.
 * @param onShowMoreReactionsSelected Handler that propagates clicks on the show more reactions button.
 * @param modifier Modifier for styling.
 * @param currentUser The currently logged-in user, used to build the message preview.
 * @param onDismiss Handler invoked asynchronously once after the exit animation completes.
 */
@Suppress("LongMethod")
@Composable
public fun MessageActions(
    message: Message,
    messageOptions: List<MessageOptionItemState>,
    ownCapabilities: Set<String>,
    onMessageAction: (MessageAction) -> Unit,
    onShowMoreReactionsSelected: () -> Unit,
    modifier: Modifier = Modifier,
    currentUser: User? = null,
    onDismiss: () -> Unit = {},
) {
    val selectedMessageSnapshot by LocalSelectedMessageSnapshot.current
    val messageItemState = MessageItemState(
        message = message,
        isMine = message.user.id == currentUser?.id,
        currentUser = currentUser,
        ownCapabilities = ownCapabilities,
        showMessageFooter = false,
        isPreviewMode = true,
        groupPosition = selectedMessageSnapshot?.groupPosition ?: MessagePosition.NONE,
        playedMarksEnabled = selectedMessageSnapshot?.playedMarksEnabled ?: false,
        channelMemberCount = selectedMessageSnapshot?.channelMemberCount ?: 0,
    )
    val messageAlignment = ChatTheme.messageAlignmentProvider.provideMessageAlignment(messageItemState)
    val bubbleAlignmentPadding = when (messageAlignment) {
        MessageAlignment.Start -> Modifier.padding(start = 56.dp)
        MessageAlignment.End -> Modifier.padding(end = StreamTokens.spacingMd)
    }

    val isInspection = LocalInspectionMode.current
    val scrollState = remember(::UnclippedScrollState)
    val animation = rememberMenuAnimation(
        sourceBounds = selectedMessageSnapshot?.bounds,
        messageAlignment = messageAlignment,
        scrollState = scrollState,
    )
    val scope = rememberCoroutineScope()
    val animatedDismiss: () -> Unit = remember(animation, onDismiss, scope) {
        var dismissed = false

        block@{
            if (!dismissed) {
                dismissed = true
                scope.launch {
                    withContext(NonCancellable) {
                        animation.animateOut()
                        onDismiss()
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = animatedDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { window ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = BackgroundBlur
                }
            }
            window.setDimAmount(DimAmount)
            window.setWindowAnimations(0)
        }

        LaunchedEffect(Unit) {
            if (isInspection) animation.snapIn() else animation.animateIn()
        }

        val menuPaneTitle = stringResource(R.string.stream_compose_message_actions_menu_title)
        Column(
            modifier = modifier
                .semantics {
                    testTagsAsResourceId = true
                    paneTitle = menuPaneTitle
                }
                .fillMaxSize()
                .clickable(onClick = animatedDismiss, indication = null, interactionSource = null)
                .systemBarsPadding()
                .padding(StreamTokens.spacingXs),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = messageAlignment.contentAlignment,
        ) {
            val canLeaveReaction = ChannelCapabilities.SEND_REACTION in ownCapabilities
            if (canLeaveReaction && ChatTheme.config.messageActions.reactionsEnabled) {
                ChatTheme.componentFactory.MessageActionsHeader(
                    params = MessageActionsHeaderParams(
                        modifier = bubbleAlignmentPadding.then(animation.peripheralModifier(slideY = (-24).dp)),
                        message = message,
                        messageOptions = messageOptions,
                        onMessageAction = onMessageAction,
                        ownCapabilities = ownCapabilities,
                        onShowMore = onShowMoreReactionsSelected,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .zIndex(-1f)
                    .weight(1f, fill = false)
                    .padding(top = StreamTokens.spacingXs)
                    .then(animation.messageModifier())
                    .unclippedVerticalScroll(scrollState),
            ) {
                ChatTheme.componentFactory.MessageContainer(
                    params = MessageContainerParams(messageItem = messageItemState),
                )
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(onClick = animatedDismiss, indication = null, interactionSource = null),
                )
            }

            ChatTheme.componentFactory.MessageActionsOptions(
                params = MessageActionsOptionsParams(
                    modifier = bubbleAlignmentPadding.then(animation.peripheralModifier(slideY = 24.dp)),
                    message = message,
                    options = messageOptions,
                    onMessageOptionSelected = { option: MessageOptionItemState -> onMessageAction(option.action) },
                ),
            )
        }
    }
}

@Stable
private class UnclippedScrollState {
    var offset by mutableFloatStateOf(0f)
        private set
    private var maxScroll = 0f

    fun consumeDelta(delta: Float): Float {
        val old = offset
        offset = (old - delta).coerceIn(0f, maxScroll)
        return old - offset
    }

    fun updateMaxScroll(contentHeight: Int, containerHeight: Int) {
        maxScroll = (contentHeight - containerHeight).toFloat().coerceAtLeast(0f)
    }
}

/** Scrollable modifier that does not clip overflowing content. */
@Composable
private fun Modifier.unclippedVerticalScroll(state: UnclippedScrollState): Modifier {
    return scrollable(
        state = rememberScrollableState(state::consumeDelta),
        orientation = Orientation.Vertical,
    ).layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        val height = placeable.height.coerceAtMost(constraints.maxHeight)
        state.updateMaxScroll(placeable.height, height)
        layout(placeable.width, height) {
            placeable.place(0, -state.offset.roundToInt())
        }
    }
}

private const val BackgroundBlur = 50
private const val DimAmount = 0.7f

/**
 * Holds the animation state for the [MessageActions] pop-out effect.
 *
 * Two parallel animations drive the menu entrance:
 * - **message**: slides the message from its list position to the dialog center
 * - **peripheral**: fades + slides in reactions header and options list
 *
 * @param sourceBounds Window-space bounds of the message in the list.
 * @param messageAlignment The alignment of the message in the list.
 */
@Stable
private class MenuAnimationState(
    private val sourceBounds: Rect?,
    private val messageAlignment: MessageAlignment,
    private val scrollState: UnclippedScrollState,
) {
    private val message = Animatable(0f)
    private val peripheral = Animatable(0f)

    private var targetBounds: Rect? by mutableStateOf(null)

    fun messageModifier(): Modifier =
        Modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val position = coords.positionInWindow()
                    val size = coords.size
                    targetBounds = Rect(
                        left = position.x,
                        top = position.y,
                        right = position.x + size.width,
                        bottom = position.y + size.height,
                    )
                }
            }
            .graphicsLayer {
                val source = sourceBounds
                val target = targetBounds
                if (source != null && target != null) {
                    val progress = message.value
                    translationX = when (messageAlignment) {
                        MessageAlignment.Start -> lerp(source.left - target.left, 0f, progress)
                        MessageAlignment.End -> lerp(source.right - target.right, 0f, progress)
                    }
                    translationY = lerp(source.top - target.top + scrollState.offset, 0f, progress)
                }
            }

    fun peripheralModifier(slideY: Dp): Modifier =
        Modifier.graphicsLayer {
            alpha = peripheral.value
            translationY = (1f - peripheral.value) * slideY.toPx()
        }

    suspend fun animateIn() {
        coroutineScope {
            launch { message.animateTo(1f, tween(durationMillis = 250, easing = FastOutSlowInEasing)) }
            launch { peripheral.animateTo(1f, tween(durationMillis = 150, delayMillis = 120)) }
        }
    }

    suspend fun animateOut() {
        coroutineScope {
            launch { peripheral.animateTo(0f, tween(durationMillis = 100)) }
            launch {
                message.animateTo(0f, tween(durationMillis = 250, delayMillis = 60, easing = FastOutSlowInEasing))
            }
        }
    }

    suspend fun snapIn() {
        coroutineScope {
            launch { message.snapTo(1f) }
            launch { peripheral.snapTo(1f) }
        }
    }
}

@Composable
private fun rememberMenuAnimation(
    sourceBounds: Rect?,
    messageAlignment: MessageAlignment,
    scrollState: UnclippedScrollState,
): MenuAnimationState =
    remember { MenuAnimationState(sourceBounds, messageAlignment, scrollState) }

@Preview(showBackground = true)
@Composable
private fun MessageActionsForIncomingMessagePreview() {
    ChatTheme {
        MessageActionsForIncomingMessage()
    }
}

@Preview(showBackground = true)
@Composable
private fun MessageActionsForOutgoingMessagePreview() {
    ChatTheme {
        MessageActionsForOutgoingMessage()
    }
}

@Composable
internal fun MessageActionsForIncomingMessage() {
    MessageActionsPreview(
        selectedMessage = PreviewMessageData.message1,
    )
}

@Composable
internal fun MessageActionsForOutgoingMessage() {
    MessageActionsPreview(
        selectedMessage = PreviewMessageData.message1.copy(user = PreviewUserData.user1),
    )
}

@Preview(showBackground = true)
@Composable
private fun MessageActionsForFailedMessagePreview() {
    ChatTheme {
        MessageActionsForFailedMessage()
    }
}

@Composable
internal fun MessageActionsForFailedMessage() {
    MessageActionsPreview(
        selectedMessage = PreviewMessageData.message1.copy(
            user = PreviewUserData.user1,
            syncStatus = SyncStatus.FAILED_PERMANENTLY,
        ),
    )
}

@Composable
private fun MessageActionsPreview(selectedMessage: Message) {
    val messageOptions = defaultMessageOptionsState(
        selectedMessage = selectedMessage,
        currentUser = PreviewUserData.user1,
        isInThread = false,
        channel = Channel(ownCapabilities = ChannelCapabilities.toSet()),
    )

    MessageActions(
        message = selectedMessage,
        messageOptions = messageOptions,
        onMessageAction = {},
        onShowMoreReactionsSelected = {},
        ownCapabilities = ChannelCapabilities.toSet(),
        currentUser = PreviewUserData.user1,
    )
}
