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

package io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.legacy

import io.getstream.chat.android.client.events.AnswerCastedEvent
import io.getstream.chat.android.client.events.ChannelDeletedEvent
import io.getstream.chat.android.client.events.ChannelHiddenEvent
import io.getstream.chat.android.client.events.ChannelTruncatedEvent
import io.getstream.chat.android.client.events.ChannelUpdatedByUserEvent
import io.getstream.chat.android.client.events.ChannelUpdatedEvent
import io.getstream.chat.android.client.events.ChannelUserBannedEvent
import io.getstream.chat.android.client.events.ChannelUserUnbannedEvent
import io.getstream.chat.android.client.events.ChannelVisibleEvent
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.CidEvent
import io.getstream.chat.android.client.events.MarkAllReadEvent
import io.getstream.chat.android.client.events.MemberAddedEvent
import io.getstream.chat.android.client.events.MemberRemovedEvent
import io.getstream.chat.android.client.events.MemberUpdatedEvent
import io.getstream.chat.android.client.events.MessageDeletedEvent
import io.getstream.chat.android.client.events.MessageDeliveredEvent
import io.getstream.chat.android.client.events.MessageMarkAddedEvent
import io.getstream.chat.android.client.events.MessageReadEvent
import io.getstream.chat.android.client.events.MessageUpdatedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.events.NotificationAddedToChannelEvent
import io.getstream.chat.android.client.events.NotificationChannelDeletedEvent
import io.getstream.chat.android.client.events.NotificationChannelMutesUpdatedEvent
import io.getstream.chat.android.client.events.NotificationChannelPartialUpdatedEvent
import io.getstream.chat.android.client.events.NotificationChannelTruncatedEvent
import io.getstream.chat.android.client.events.NotificationInviteAcceptedEvent
import io.getstream.chat.android.client.events.NotificationInviteRejectedEvent
import io.getstream.chat.android.client.events.NotificationMarkReadEvent
import io.getstream.chat.android.client.events.NotificationMarkUnreadEvent
import io.getstream.chat.android.client.events.NotificationMessageNewEvent
import io.getstream.chat.android.client.events.NotificationRemovedFromChannelEvent
import io.getstream.chat.android.client.events.NotificationSoftUnreadClearedEvent
import io.getstream.chat.android.client.events.NotificationThreadMessageNewEvent
import io.getstream.chat.android.client.events.PollClosedEvent
import io.getstream.chat.android.client.events.PollDeletedEvent
import io.getstream.chat.android.client.events.PollUpdatedEvent
import io.getstream.chat.android.client.events.ReactionDeletedEvent
import io.getstream.chat.android.client.events.ReactionNewEvent
import io.getstream.chat.android.client.events.ReactionUpdateEvent
import io.getstream.chat.android.client.events.ReminderCreatedEvent
import io.getstream.chat.android.client.events.ReminderDeletedEvent
import io.getstream.chat.android.client.events.ReminderUpdatedEvent
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.client.events.UserMessagesDeletedEvent
import io.getstream.chat.android.client.events.UserPresenceChangedEvent
import io.getstream.chat.android.client.events.UserStartWatchingEvent
import io.getstream.chat.android.client.events.UserStopWatchingEvent
import io.getstream.chat.android.client.events.UserUpdatedEvent
import io.getstream.chat.android.client.events.VoteCastedEvent
import io.getstream.chat.android.client.events.VoteChangedEvent
import io.getstream.chat.android.client.events.VoteRemovedEvent
import io.getstream.chat.android.client.extensions.internal.addMark
import io.getstream.chat.android.client.extensions.internal.processPoll
import io.getstream.chat.android.client.extensions.internal.toMessageReminderInfo
import io.getstream.chat.android.client.extensions.internal.truncatedBefore
import io.getstream.chat.android.client.extensions.internal.withMarksFrom
import io.getstream.chat.android.client.internal.state.event.handler.internal.utils.toChannelUserRead
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelEventHandler
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.ChannelStateLegacyImpl
import io.getstream.chat.android.client.internal.state.utils.internal.mergePartialUpdate
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminder

internal class ChannelEventHandlerLegacyImpl(
    private val cid: String,
    private val stateLogic: ChannelStateLogic,
    private val getCurrentUserId: () -> String?,
) : ChannelEventHandler {

    private val mutableState: ChannelStateLegacyImpl
        get() = stateLogic.writeChannelState()

    /**
     * Handles the given [event] and updates the channel state accordingly.
     *
     * @param event The [io.getstream.chat.android.client.events.ChatEvent] to handle.
     */
    override fun handle(event: ChatEvent) {
        when (event) {
            is CidEvent -> handleCidEvent(event)
            is UserPresenceChangedEvent -> stateLogic.upsertUserPresence(event.user)
            is UserUpdatedEvent -> stateLogic.upsertUserPresence(event.user)
            is MarkAllReadEvent -> stateLogic.updateRead(event.toChannelUserRead())
            is NotificationChannelMutesUpdatedEvent -> {
                val mutes = event.me.channelMutes
                val isMuted = mutes.any { it.channel?.cid == cid }
                stateLogic.updateMute(isMuted)
            }

            is UserMessagesDeletedEvent -> stateLogic.deleteMessagesFromUser(
                userId = event.user.id,
                hard = event.hardDelete,
                deletedAt = event.createdAt,
            )

            else -> Unit // Ignore other events
        }
    }

    @Suppress("LongMethod")
    private fun handleCidEvent(event: CidEvent) {
        when (event) {
            // Message events
            is NewMessageEvent -> {
                // Preserve createdLocallyAt only for messages created by current user, to ensure they are
                // sorted properly
                val preserveCreatedLocallyAt = event.message.user.id == getCurrentUserId()
                // Must run before the upsert: messages already in the state do not update the unread count.
                stateLogic.updateCurrentUserRead(event.createdAt, event.message)
                upsertMessage(event.message, preserveCreatedLocallyAt)
                stateLogic.unhideFor(event.message)
                // Update message count
                event.channelMessageCount?.let(stateLogic::updateMessageCount)
                // Update lastMessageAt
                stateLogic.updateLastMessageAt(event.message)
            }

            is NotificationMessageNewEvent -> {
                // Must run before the upsert: messages already in the state do not update the unread count.
                stateLogic.updateCurrentUserRead(event.createdAt, event.message)
                if (!mutableState.insideSearch.value) {
                    upsertMessage(event.message)
                }
                stateLogic.unhideFor(event.message)
                // Update lastMessageAt
                stateLogic.updateLastMessageAt(event.message)
            }

            is MessageUpdatedEvent -> {
                val originalMessage = mutableState.getMessageById(event.message.id)
                // Enrich the poll as it might not be present in the event
                val poll = event.message.poll ?: originalMessage?.poll
                // Enrich the reply message (if present)
                val replyTo = event.message.replyMessageId
                    ?.let { mutableState.getMessageById(it) }
                    ?: event.message.replyTo
                val enrichedMessage = event.message.copy(
                    poll = poll,
                    replyTo = replyTo,
                )
                upsertMessage(enrichedMessage)
            }

            is MessageDeletedEvent -> {
                if (event.hardDelete) {
                    stateLogic.deleteMessage(event.message)
                } else {
                    upsertMessage(event.message)
                }
                // Update message count
                event.channelMessageCount?.let(stateLogic::updateMessageCount)
            }

            is NotificationThreadMessageNewEvent -> upsertMessage(event.message)
            // Reaction events
            is ReactionNewEvent -> {
                if (event.user.id == getCurrentUserId()) stateLogic.clearSoftUnread()
                upsertMessage(event.message)
            }
            is ReactionUpdateEvent -> {
                if (event.user.id == getCurrentUserId()) stateLogic.clearSoftUnread()
                upsertMessage(event.message)
            }
            is ReactionDeletedEvent -> upsertMessage(event.message)
            is MessageMarkAddedEvent -> addMark(event.mark)
            // Member events
            is MemberAddedEvent -> {
                stateLogic.addMember(event.member)
                // Set the channel.membership if the current user is added to the channel
                if (event.member.getUserId() == getCurrentUserId()) {
                    stateLogic.addMembership(event.member)
                }
            }

            is MemberRemovedEvent -> {
                stateLogic.deleteMember(event.member)
                // A removed member no longer counts as a reader of the channel
                stateLogic.deleteRead(event.member.getUserId())
                // Remove the channel.membership if the current user is removed from the channel
                if (event.member.getUserId() == getCurrentUserId()) {
                    stateLogic.removeMembership()
                }
            }

            is MemberUpdatedEvent -> {
                stateLogic.upsertMember(event.member)
                stateLogic.updateMembership(event.member)
                // The backend does not emit message.updated for membership changes, so refresh the snapshot ourselves
                mutableState.updateMessagesMemberInfo(event.member)
            }

            is NotificationAddedToChannelEvent -> {
                stateLogic.upsertMembers(event.channel.members)
            }

            is NotificationRemovedFromChannelEvent -> {
                stateLogic.setMembers(event.channel.members, event.channel.memberCount)
                stateLogic.setWatchers(event.channel.watchers, event.channel.watcherCount)
            }
            // Watcher events
            is UserStartWatchingEvent -> stateLogic.upsertWatcher(event)
            is UserStopWatchingEvent -> stateLogic.deleteWatcher(event)
            // Channel update events
            is ChannelUpdatedEvent -> stateLogic.updateChannelData(event)
            is ChannelUpdatedByUserEvent -> stateLogic.updateChannelData(event)
            is NotificationChannelPartialUpdatedEvent -> stateLogic.updateChannelData { data ->
                data?.mergePartialUpdate(event.channel)
            }
            is ChannelHiddenEvent -> {
                stateLogic.setHidden(true)
                if (event.clearHistory) {
                    stateLogic.removeMessagesBefore(event.createdAt)
                }
            }

            is ChannelVisibleEvent -> stateLogic.setHidden(false)
            is ChannelDeletedEvent -> stateLogic.deleteChannel(event.createdAt)
            is NotificationChannelDeletedEvent -> stateLogic.deleteChannel(event.createdAt)
            is ChannelTruncatedEvent -> {
                stateLogic.removeTruncatedMessages(event.truncatedBefore, event.message)
                stateLogic.updateChannelData(event)
            }
            is NotificationChannelTruncatedEvent -> {
                stateLogic.removeTruncatedMessages(event.truncatedBefore)
                stateLogic.updateChannelData(event)
            }
            // Typing events. Typing in a thread only shows in that thread.
            is TypingStartEvent -> if (event.parentId == null) stateLogic.setTyping(event.user.id, event)
            // A user types in one place at a time, so a stop clears them whichever thread it names
            is TypingStopEvent -> stateLogic.setTyping(event.user.id, null)
            // Read/delivery receipt events
            is MessageReadEvent -> {
                if (event.thread == null) {
                    stateLogic.updateRead(event.toChannelUserRead())
                }
            }

            is NotificationMarkReadEvent -> {
                if (event.thread == null) {
                    stateLogic.updateRead(event.toChannelUserRead())
                }
            }
            is NotificationMarkUnreadEvent -> stateLogic.updateRead(event.toChannelUserRead())
            is NotificationSoftUnreadClearedEvent -> stateLogic.clearSoftUnread()
            is MessageDeliveredEvent -> stateLogic.updateDelivered(event.toChannelUserRead())
            // Invitation events
            is NotificationInviteAcceptedEvent -> {
                stateLogic.addMember(event.member)
                stateLogic.updateChannelData(event)
            }

            is NotificationInviteRejectedEvent -> {
                stateLogic.deleteMember(event.member)
                stateLogic.updateChannelData(event)
            }
            // Ban events
            is ChannelUserBannedEvent -> {
                stateLogic.updateMemberBanned(
                    memberUserId = event.user.id,
                    banned = true,
                    banExpires = event.expiration,
                    shadow = event.shadow,
                )
            }

            is ChannelUserUnbannedEvent -> {
                stateLogic.updateMemberBanned(
                    memberUserId = event.user.id,
                    banned = false,
                    banExpires = null,
                    shadow = false,
                )
            }
            // Poll events
            is PollClosedEvent -> stateLogic.upsertPoll(event.processPoll(stateLogic::getPoll))
            is PollUpdatedEvent -> stateLogic.upsertPoll(event.processPoll(stateLogic::getPoll))
            is PollDeletedEvent -> stateLogic.deletePoll(event.poll)
            is VoteCastedEvent -> stateLogic.upsertPoll(event.processPoll(getCurrentUserId(), stateLogic::getPoll))
            is VoteChangedEvent -> stateLogic.upsertPoll(event.processPoll(getCurrentUserId(), stateLogic::getPoll))
            is VoteRemovedEvent -> stateLogic.upsertPoll(event.processPoll(stateLogic::getPoll))
            is AnswerCastedEvent -> stateLogic.upsertPoll(event.processPoll(stateLogic::getPoll))
            // Reminder events
            is ReminderCreatedEvent -> updateReminder(event.messageId, event.reminder)
            is ReminderUpdatedEvent -> updateReminder(event.messageId, event.reminder)
            is ReminderDeletedEvent -> deleteReminder(event.messageId)
            else -> Unit // Ignore other events
        }
    }

    private fun upsertMessage(
        message: Message,
        preserveCreatedLocallyAt: Boolean = false,
    ) {
        val oldMessage = getMessage(message.id)
        val createdLocallyAt = if (preserveCreatedLocallyAt) {
            oldMessage?.createdLocallyAt
        } else {
            message.createdLocallyAt
        }
        val ownReactions = oldMessage?.ownReactions ?: message.ownReactions
        val updatedMessage = message.copy(createdLocallyAt = createdLocallyAt, ownReactions = ownReactions)
            .withMarksFrom(oldMessage)
        stateLogic.upsertMessage(updatedMessage)
        stateLogic.delsertPinnedMessage(updatedMessage)
    }

    private fun getMessage(id: String): Message? {
        return mutableState.visibleMessages.value[id]?.copy()
    }

    private fun addMark(mark: MessageMark) {
        val message = mutableState.getMessageById(mark.messageId) ?: return
        upsertMessage(message.addMark(mark, getCurrentUserId()))
    }

    private fun updateReminder(messageId: String, reminder: MessageReminder) {
        // Update reminder only if message exists
        val message = mutableState.getMessageById(messageId) ?: return
        upsertMessage(message.copy(reminder = reminder.toMessageReminderInfo()))
    }

    private fun deleteReminder(messageId: String) {
        val message = mutableState.getMessageById(messageId) ?: return
        upsertMessage(message.copy(reminder = null))
    }
}
