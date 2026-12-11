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

package io.getstream.chat.android.client.internal.state.plugin.logic.channel.thread.internal

import io.getstream.chat.android.client.events.AnswerCastedEvent
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.HasMessage
import io.getstream.chat.android.client.events.HasPoll
import io.getstream.chat.android.client.events.HasReminder
import io.getstream.chat.android.client.events.MessageDeletedEvent
import io.getstream.chat.android.client.events.MessageMarkAddedEvent
import io.getstream.chat.android.client.events.MessageUpdatedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.events.NotificationMessageNewEvent
import io.getstream.chat.android.client.events.NotificationThreadMessageNewEvent
import io.getstream.chat.android.client.events.PollClosedEvent
import io.getstream.chat.android.client.events.PollDeletedEvent
import io.getstream.chat.android.client.events.PollUpdatedEvent
import io.getstream.chat.android.client.events.ReminderCreatedEvent
import io.getstream.chat.android.client.events.ReminderDeletedEvent
import io.getstream.chat.android.client.events.ReminderUpdatedEvent
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.client.events.VoteCastedEvent
import io.getstream.chat.android.client.events.VoteChangedEvent
import io.getstream.chat.android.client.events.VoteRemovedEvent
import io.getstream.chat.android.client.extensions.internal.addMark
import io.getstream.chat.android.client.extensions.internal.processPoll
import io.getstream.chat.android.client.extensions.internal.toMessageReminderInfo
import io.getstream.chat.android.client.extensions.internal.withMarksFrom
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.TypingEventPruner
import io.getstream.chat.android.client.internal.state.plugin.state.channel.thread.internal.ThreadMutableState
import io.getstream.chat.android.client.plugin.listeners.ThreadQueryListener
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Poll
import kotlinx.coroutines.CoroutineScope

/** Logic class for thread state management. Implements [ThreadQueryListener] as listener for LLC requests. */
@Suppress("TooManyFunctions")
internal class ThreadLogic(
    private val threadStateLogic: ThreadStateLogic,
    private val coroutineScope: CoroutineScope,
) {

    private val mutableState: ThreadMutableState = threadStateLogic.writeThreadState()

    // Created with the first typing start, which carries the channel id the typing state reports.
    private var typingEventPruner: TypingEventPruner? = null

    fun isLoadingMessages(): Boolean = mutableState.loading.value

    internal fun setLoading(isLoading: Boolean) {
        mutableState.setLoading(isLoading)
    }

    /**
     * Returns message stored in [ThreadMutableState] if exists
     *
     * @param messageId The id of the message.
     *
     * @return [Message] if exists, null otherwise.
     */
    internal fun getMessage(messageId: String): Message? {
        return mutableState.rawMessage.value[messageId]?.copy()
    }

    internal fun stateLogic(): ThreadStateLogic {
        return threadStateLogic
    }

    internal fun deleteMessage(message: Message) {
        threadStateLogic.deleteMessage(message)
    }

    internal fun upsertMessage(message: Message) = upsertMessages(listOf(message))

    /**
     * Puts back the server copy of a [message] whose local delete the server refused, replacing the deleted copy.
     */
    internal fun restoreMessage(message: Message) = threadStateLogic.writeThreadState().restoreMessage(message)

    internal fun upsertMessages(messages: List<Message>) = threadStateLogic.upsertMessages(messages)

    /**
     * Replaces the loaded replies with a newly loaded page.
     *
     * @param messages The replies of the page.
     * @param isJumpPage Whether the page was loaded around a jumped-to reply.
     */
    internal fun setReplies(messages: List<Message>, isJumpPage: Boolean) =
        threadStateLogic.setReplies(messages, isJumpPage)

    internal val isJumpPage: Boolean
        get() = mutableState.isJumpPage

    internal val replaceCount: Int
        get() = mutableState.replaceCount

    internal fun updateMessagesMemberInfo(cid: String, userId: String, memberInfo: MemberInfo) =
        threadStateLogic.updateMessagesMemberInfo(cid, userId, memberInfo)

    internal fun removeLocalMessage(message: Message) {
        threadStateLogic.deleteMessage(message)
    }

    internal fun setEndOfOlderMessages(isEnd: Boolean) {
        mutableState.setEndOfOlderMessages(isEnd)
    }

    internal fun updateOldestMessageInThread(messages: List<Message>) {
        mutableState.setOldestInThread(
            messages.sortedBy { it.createdAt }
                .firstOrNull()
                ?: mutableState.oldestInThread.value,
        )
    }

    internal fun setEndOfNewerMessages(isEnd: Boolean) {
        mutableState.setEndOfNewerMessages(isEnd)
        // A jumped-to page that reaches the newest replies shows the replies held back until then.
        if (isEnd && mutableState.isJumpPage) threadStateLogic.releaseHeldReplies()
    }

    internal fun updateNewestMessageInThread(messages: List<Message>) {
        mutableState.setNewestInThread(
            messages.sortedBy { it.createdAt }
                .lastOrNull()
                ?: mutableState.newestInThread.value,
        )
    }

    internal fun handleMessageEvents(events: List<HasMessage>) {
        val messages = events
            .map { event ->
                val originalMessage = getMessage(event.message.id)
                val ownReactions = originalMessage?.ownReactions ?: event.message.ownReactions
                // Enrich the poll as might not be present in the event
                val poll = event.message.poll ?: originalMessage?.poll
                if (event is MessageUpdatedEvent) {
                    event.message.copy(
                        // The thread only holds the parent and its replies, so a parent's quote is usually not here
                        replyTo = mutableState.messages.value.firstOrNull { it.id == event.message.replyMessageId }
                            ?: event.message.replyTo,
                        ownReactions = ownReactions,
                        poll = poll,
                    ).withMarksFrom(originalMessage)
                } else {
                    event.message.copy(
                        ownReactions = ownReactions,
                    ).withMarksFrom(originalMessage)
                }
            }
        val shownIds = mutableSetOf<String>()
        val shownMessages = events.zip(messages).mapNotNull { (event, message) ->
            if (message.id in shownIds || isShownInThread(event)) {
                shownIds += message.id
                message
            } else {
                holdIfNewReply(event, message)
                null
            }
        }
        upsertMessages(shownMessages)
        // Quoting replies are loaded even when the quoted one is not, so every update reaches them.
        events.zip(messages).forEach { (event, message) ->
            when (event) {
                is MessageUpdatedEvent -> threadStateLogic.updateQuotedMessageReferences(message)
                is MessageDeletedEvent -> if (event.hardDelete) {
                    threadStateLogic.deleteQuotedMessageReferences(message.id)
                } else {
                    threadStateLogic.updateQuotedMessageReferences(message)
                }
                else -> Unit
            }
        }
    }

    /**
     * While a jumped-to page is shown, keeps the loaded replies one contiguous page: events for replies that are
     * not loaded are ignored, except new replies once the newest replies are loaded. Outside a jumped-to page,
     * every event applies.
     */
    private fun isShownInThread(event: HasMessage): Boolean {
        if (!mutableState.isJumpPage) return true
        val messageId = event.message.id
        if (messageId == mutableState.parentId || mutableState.rawMessage.value.containsKey(messageId)) return true
        return event.isNewReply() && mutableState.endOfNewerMessages.value
    }

    /** Keeps new replies left out of a jumped-to page, and their updates, for when the newest page is loaded. */
    private fun holdIfNewReply(event: HasMessage, message: Message) {
        when {
            event is MessageDeletedEvent && event.hardDelete -> mutableState.removeHeldReply(message.id)
            event.isNewReply() || message.id in mutableState.heldReplies -> {
                mutableState.holdReply(message)
                // The newest replies can be reached while this event is handled, after the held ones were released.
                if (!mutableState.isJumpPage || mutableState.endOfNewerMessages.value) {
                    threadStateLogic.releaseHeldReplies()
                }
            }
        }
    }

    /**
     * Applies typing starts sent from this thread, and every typing stop. The caller leaves out the current user's own
     * events.
     */
    internal fun handleTypingEvents(events: List<ChatEvent>) {
        events.forEach { event ->
            when (event) {
                is TypingStartEvent -> if (event.parentId == mutableState.parentId) {
                    typingEventPruner(event.channelId).processEvent(event.user.id, event)
                }
                // A user types in one place at a time, so a stop clears them whichever thread it names
                is TypingStopEvent -> typingEventPruner?.processEvent(event.user.id, null)
                else -> Unit
            }
        }
    }

    private fun typingEventPruner(channelId: String): TypingEventPruner = typingEventPruner
        ?: TypingEventPruner(channelId, coroutineScope) { _, typingEvent ->
            mutableState.setTyping(typingEvent)
        }.also { typingEventPruner = it }

    internal fun handleMarkEvents(currentUserId: String?, events: List<MessageMarkAddedEvent>) {
        // Several marks on one message can arrive in a batch, so each one builds on the previous result.
        val messages = mutableMapOf<String, Message>()
        events.forEach { event ->
            val messageId = event.mark.messageId
            val message = messages[messageId] ?: getMessage(messageId) ?: return@forEach
            messages[messageId] = message.addMark(event.mark, currentUserId)
        }
        if (messages.isNotEmpty()) {
            upsertMessages(messages.values.toList())
        }
    }

    internal fun handleReminderEvents(events: List<HasReminder>) {
        val messages = events.mapNotNull { event ->
            val message = getMessage(event.reminder.messageId)
            when (event) {
                is ReminderCreatedEvent,
                is ReminderUpdatedEvent,
                -> {
                    message?.copy(reminder = event.reminder.toMessageReminderInfo())
                }
                is ReminderDeletedEvent -> {
                    message?.copy(reminder = null)
                }
                else -> return@mapNotNull null
            }
        }
        if (messages.isNotEmpty()) {
            upsertMessages(messages)
        }
    }

    internal fun handlePollEvents(currentUserId: String?, events: List<HasPoll>) {
        // Don't handle poll events if there is no poll in the parent message (should never happen)
        val parentMessage = mutableState.parentMessage ?: return
        val poll = parentMessage.poll ?: return
        // The processed poll after applying each event sequentially
        var processedPoll: Poll? = poll
        // Don't handle poll events if the poll in the parent message is different (should never happen)
        events
            .filter { it.poll.id == poll.id }
            .forEach { event ->
                processedPoll = when (event) {
                    is AnswerCastedEvent -> event.processPoll { processedPoll }
                    is PollClosedEvent -> event.processPoll { processedPoll }
                    is PollUpdatedEvent -> event.processPoll { processedPoll }
                    is VoteRemovedEvent -> event.processPoll { processedPoll }
                    is VoteCastedEvent -> event.processPoll(currentUserId) { processedPoll }
                    is VoteChangedEvent -> event.processPoll(currentUserId) { processedPoll }
                    is PollDeletedEvent -> null // poll is deleted, remove from state
                }
            }
        if (processedPoll != poll) {
            mutableState.updateParentMessagePoll(processedPoll)
        }
    }
}

private fun HasMessage.isNewReply(): Boolean = when (this) {
    is NewMessageEvent, is NotificationMessageNewEvent, is NotificationThreadMessageNewEvent -> true
    else -> false
}
