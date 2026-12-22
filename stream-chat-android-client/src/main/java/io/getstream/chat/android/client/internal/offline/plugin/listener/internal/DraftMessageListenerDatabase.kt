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

package io.getstream.chat.android.client.internal.offline.plugin.listener.internal

import io.getstream.chat.android.client.errors.isPermanent
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.writeOrRun
import io.getstream.chat.android.client.persistance.repository.MessageRepository
import io.getstream.chat.android.client.plugin.listeners.DraftMessageListener
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.DraftsSort
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.QueryDraftsResult
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.result.Result
import io.getstream.result.onSuccessSuspend

/**
 * @param retriesFailedDrafts Whether a draft change that failed is sent again later. When it is not, no change is
 * kept pending.
 */
internal class DraftMessageListenerDatabase(
    private val store: ChatStore?,
    private val messageRepository: MessageRepository,
    private val retriesFailedDrafts: Boolean = true,
) : DraftMessageListener {

    // The changes of the draft of each channel or thread whose result has not arrived yet.
    private val requestedChanges = HashMap<Pair<String, String?>, RequestedChanges>()

    /**
     * Method called before the request to create a draft message in the API is launched. Persists the draft upfront so
     * it is not lost if the process dies while the request is in flight, and keeps it pending until the request
     * succeeds, so it is sent again when the connection comes back.
     *
     * @param channelType The type of the channel
     * @param channelId The id of the channel
     * @param message The draft message to be created
     */
    override suspend fun onCreateDraftMessageRequest(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ) {
        store.writeOrRun {
            message.requested(deletes = false)
            when {
                retriesFailedDrafts -> messageRepository.insertPendingDraftMessage(message)
                else -> messageRepository.insertDraftMessage(message)
            }
        }
    }

    /**
     * Method called when a request to create a draft message in the API happens. Replaces the draft persisted by
     * [onCreateDraftMessageRequest] with the server copy. On a failure the server will never accept, the local draft
     * stops being pending; on any other failure it stays pending. The result of a request is ignored when the
     * same draft was changed again after it.
     *
     * @param result The result of the create draft message request
     * @param channelType The type of the channel
     * @param channelId The id of the channel
     * @param message The draft message to be created
     */
    override suspend fun onCreateDraftMessageResult(
        result: Result<DraftMessage>,
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ) {
        store.writeOrRun {
            if (!message.returnedAsLastChange(deletes = false)) return@writeOrRun
            when (result) {
                is Result.Success -> messageRepository.insertDraftMessage(result.value)
                is Result.Failure -> if (result.value.isPermanent()) messageRepository.insertDraftMessage(message)
            }
        }
    }

    /**
     * Method called before the request to delete draft messages in the API is launched. Hides the draft upfront so it
     * stays deleted if the process dies while the request is in flight, and keeps the deletion pending until the
     * request succeeds, so it is sent again when the connection comes back.
     *
     * @param channelType The type of the channel
     * @param channelId The id of the channel
     * @param message The draft message to be deleted
     */
    override suspend fun onDeleteDraftMessagesRequest(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ) {
        store.writeOrRun {
            message.requested(deletes = true)
            when {
                retriesFailedDrafts -> messageRepository.markDraftMessageDeleted(message)
                else -> messageRepository.deleteDraftMessage(message.cid, message.parentId)
            }
        }
    }

    /**
     * Method called when a request to delete draft messages in the API happens. Removes the draft hidden by
     * [onDeleteDraftMessagesRequest] once the server has no draft any more, or on a failure the server will never
     * accept. On any other failure the deletion stays pending. The result of a request is ignored when the same
     * draft was changed again after it.
     *
     * @param result The result of the delete draft messages request
     * @param channelType The type of the channel
     * @param channelId The id of the channel
     * @param message The draft message to be deleted
     */
    override suspend fun onDeleteDraftMessagesResult(
        result: Result<Unit>,
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ) {
        store.writeOrRun {
            if (!message.returnedAsLastChange(deletes = true)) return@writeOrRun
            when (result) {
                is Result.Success -> messageRepository.deleteDraftMessage(message)
                // A missing draft is a permanent failure too, so a deletion that already landed is not sent forever.
                is Result.Failure -> if (result.value.isPermanent()) messageRepository.deleteDraftMessage(message)
            }
        }
    }

    /**
     * Method called when a request to query draft messages in the API happens
     *
     * @param result The result of the query draft messages request
     * @param filter The filter object used in the query
     * @param limit The limit of the query
     * @param next The next page token
     * @param sort The sorter used in the query
     */
    override suspend fun onQueryDraftMessagesResult(
        result: Result<QueryDraftsResult>,
        filter: FilterObject,
        limit: Int,
        next: String?,
        sort: QuerySorter<DraftsSort>,
    ) {
        result.onSuccessSuspend {
            store.writeOrRun {
                it.drafts.forEach { draftMessage ->
                    messageRepository.insertDraftMessageUnlessPending(draftMessage)
                }
            }
        }
    }

    private fun DraftMessage.draftKey(): Pair<String, String?> = cid to parentId

    /** Records the request of a change of this draft: its deletion when [deletes], else its save. */
    private fun DraftMessage.requested(deletes: Boolean) = synchronized(requestedChanges) {
        val count = requestedChanges[draftKey()]?.count ?: 0
        requestedChanges[draftKey()] = RequestedChanges(count + 1, last = this, lastDeletes = deletes)
    }

    /**
     * Records that the result of a change of this draft arrived. Returns whether no change of the draft of its channel
     * or thread was requested after it.
     */
    private fun DraftMessage.returnedAsLastChange(deletes: Boolean): Boolean = synchronized(requestedChanges) {
        val changes = requestedChanges[draftKey()] ?: return true
        when (changes.count) {
            1 -> requestedChanges.remove(draftKey())
            else -> requestedChanges[draftKey()] = changes.copy(count = changes.count - 1)
        }
        // A caller can pass one instance to a save and to a deletion, so the kind of change is compared too.
        changes.last === this && changes.lastDeletes == deletes
    }

    /** The [count] of changes of one draft whose result has not arrived, and the [last] of them. */
    private data class RequestedChanges(val count: Int, val last: DraftMessage, val lastDeletes: Boolean)
}
