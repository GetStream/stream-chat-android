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

package io.getstream.chat.android.client.attachment.worker

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.attachment.AttachmentUploader
import io.getstream.chat.android.client.attachment.AttachmentsUploadStates
import io.getstream.chat.android.client.channel.ChannelMessagesUpdateLogic
import io.getstream.chat.android.client.extensions.needsUpload
import io.getstream.chat.android.client.extensions.uploadId
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.client.utils.ProgressCallback
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.log.StreamLog
import io.getstream.log.taggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.recover
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val TAG = "Chat:UploadWorker"
private val PROGRESS_THROTTLE = 200.milliseconds

@InternalStreamChatApi
public class UploadAttachmentsWorker(
    private val channelType: String,
    private val channelId: String,
    private val channelStateLogic: ChannelMessagesUpdateLogic?,
    private val repositoryFacade: RepositoryFacade,
    private val chatClient: ChatClient,
    private val attachmentUploader: AttachmentUploader = AttachmentUploader(chatClient),
) {

    private val logger by taggedLogger(TAG)

    @Suppress("TooGenericExceptionCaught")
    @InternalStreamChatApi
    public suspend fun uploadAttachmentsForMessage(messageId: String): Result<Unit> {
        val message = channelStateLogic?.channelState()?.getMessageById(messageId)
            ?: repositoryFacade.selectMessage(messageId)

        return try {
            message?.let { sendAttachments(it) } ?: Result.Failure(
                Error.GenericError("The message with id $messageId could not be found."),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e { "[uploadAttachmentsForMessage] #uploader; couldn't upload attachments ${e.message}" }
            message?.let { updateMessages(it) }
            Result.Failure(
                Error.ThrowableError(
                    message = "Could not upload attachments for message $messageId",
                    cause = e,
                ),
            )
        }
    }

    private suspend fun sendAttachments(message: Message): Result<Unit> {
        if (chatClient.getCurrentUser() == null) {
            logger.d { "[sendAttachments] #uploader; current user is not set. Restoring credentials" }
            if (!chatClient.containsStoredCredentials()) {
                logger.e { "[sendAttachments] #uploader; user's credentials are not available" }
                return Result.Failure(Error.GenericError("Could not set user"))
            }

            chatClient.setUserWithoutConnectingIfNeeded()
        }

        val hasPendingAttachment = message.attachments.any { attachment ->
            attachment.needsUpload() && attachment.uploadState !is Attachment.UploadState.Failed
        }

        return if (!hasPendingAttachment) {
            logger.d { "[sendAttachments] #uploader; message ${message.id} doesn't have pending attachments" }
            AttachmentsUploadStates.updateMessageAttachments(message)
            Result.Success(Unit)
        } else {
            val attachments = uploadAttachments(message)
            updateMessages(message.copy(attachments = attachments))

            if (attachments.all { it.uploadState == Attachment.UploadState.Success }) {
                logger.d { "[sendAttachments] #uploader; all attachments for message ${message.id} uploaded" }
                Result.Success(Unit)
            } else {
                logger.e { "[sendAttachments] #uploader; unable to upload attachments for message ${message.id}" }
                Result.Failure(Error.GenericError("Unable to upload attachments for message ${message.id}"))
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun uploadAttachments(message: Message): List<Attachment> {
        // The message's attachments with each successful upload swapped in, shared by the parallel uploads.
        val uploaded = message.attachments.toMutableList()
        val uploadedLock = Mutex()
        return try {
            coroutineScope {
                message.attachments.mapIndexed { index, attachment ->
                    async {
                        if (!attachment.needsUpload()) {
                            logger.i {
                                "[uploadAttachments] #uploader; attachment ${attachment.uploadId}" +
                                    " for message ${message.id} already uploaded"
                            }
                            attachment
                        } else {
                            uploadAttachment(message, attachment).also { result ->
                                persistUploadedAttachment(message, uploaded, uploadedLock, index, result)
                            }
                        }
                    }
                }.awaitAll()
            }
        } catch (e: Exception) {
            // Also reached when the worker is stopped: the failed states release the sender waiting for them.
            logger.e { "[uploadAttachments] #uploader; unable to upload attachments: ${e.message}" }
            uploaded.map {
                it.copy(
                    uploadState = it.uploadState
                        .takeIf { it == Attachment.UploadState.Success }
                        ?: Attachment.UploadState.Failed(
                            Error.ThrowableError(message = "Could not upload attachments.", cause = e),
                        ),
                )
            }
        }
    }

    private suspend fun uploadAttachment(message: Message, attachment: Attachment): Attachment {
        logger.d {
            "[uploadAttachments] #uploader; uploading attachment ${attachment.uploadId} for message ${message.id}"
        }
        val progressCallback = channelStateLogic?.let { logic ->
            ProgressCallbackImpl(message.id, attachment.uploadId!!, logic)
        }
        // The upload keeps running if the worker is stopped; wait for its result so a success isn't lost.
        return withContext(NonCancellable) {
            attachmentUploader.uploadAttachment(channelType, channelId, attachment, message.id, progressCallback)
        }.recover { error -> attachment.copy(uploadState = Attachment.UploadState.Failed(error)) }.value
    }

    /**
     * Stores [result], if its upload succeeded, right away, so it isn't uploaded again if the worker is stopped
     * before it finishes. Doesn't publish the upload states: the sender must only be released by the final
     * [updateMessages].
     */
    @Suppress("LongParameterList")
    private suspend fun persistUploadedAttachment(
        message: Message,
        uploaded: MutableList<Attachment>,
        uploadedLock: Mutex,
        index: Int,
        result: Attachment,
    ) {
        if (result.uploadState != Attachment.UploadState.Success) return
        withContext(NonCancellable) {
            uploadedLock.withLock {
                uploaded[index] = result
                insertMessageIfStored(message.copy(attachments = uploaded.toList()))
                channelStateLogic?.channelState()?.getMessageById(message.id)?.let { current ->
                    // The upload removes the upload id from result, so match on the one it was uploaded with.
                    val uploadId = message.attachments[index].uploadId
                    val updated = current.attachments.map { if (it.uploadId == uploadId) result else it }
                    channelStateLogic.upsertMessage(current.copy(attachments = updated))
                }
            }
        }
    }

    // Runs even if the worker was stopped: the upload states it publishes release the sender waiting for them.
    private suspend fun updateMessages(message: Message) = withContext(NonCancellable) {
        val updatedMessage = message.copy(
            syncStatus = message.syncStatus
                .takeUnless {
                    message.attachments.any { attachment -> attachment.uploadState is Attachment.UploadState.Failed }
                } ?: SyncStatus.FAILED_PERMANENTLY,
        )
        val storedMessage = insertMessageIfStored(updatedMessage) ?: updatedMessage
        channelStateLogic?.upsertMessage(storedMessage)
        AttachmentsUploadStates.updateMessageAttachments(updatedMessage)
    }

    /**
     * Stores [message] unless it was removed meanwhile, and returns what was stored.
     */
    private suspend fun insertMessageIfStored(message: Message): Message? = repositoryFacade.write {
        // A logout that flushed the database also removed the message: don't bring it back.
        val stored = repositoryFacade.selectMessage(message.id) ?: return@write null
        // The sync marks a message failed when it is too old to send, possibly while its upload is running
        val updated = if (stored.syncStatus == SyncStatus.FAILED_PERMANENTLY) {
            message.copy(syncStatus = SyncStatus.FAILED_PERMANENTLY, updatedLocallyAt = stored.updatedLocallyAt)
        } else {
            message
        }
        repositoryFacade.insertMessage(updated)
        updated
    }

    private class ProgressCallbackImpl(
        private val messageId: String,
        private val uploadId: String,
        private val channelStateLogic: ChannelMessagesUpdateLogic,
    ) :
        ProgressCallback {

        private var lastProgressUpdate: TimeMark? = null

        override fun onSuccess(url: String?) {
            StreamLog.i(TAG) { "[Progress.onSuccess] #uploader; url: $url" }
            updateAttachmentUploadState(messageId, uploadId, Attachment.UploadState.Success)
        }

        override fun onError(error: Error) {
            StreamLog.e(TAG) { "[Progress.onError] #uploader; error: $error" }
            updateAttachmentUploadState(messageId, uploadId, Attachment.UploadState.Failed(error))
        }

        override fun onProgress(bytesUploaded: Long, totalBytes: Long) {
            val sinceLastUpdate = lastProgressUpdate?.elapsedNow()
            if (sinceLastUpdate != null && sinceLastUpdate < PROGRESS_THROTTLE && bytesUploaded < totalBytes) return
            lastProgressUpdate = TimeSource.Monotonic.markNow()

            updateAttachmentUploadState(
                messageId,
                uploadId,
                Attachment.UploadState.InProgress(bytesUploaded, totalBytes),
            )
        }

        private fun updateAttachmentUploadState(messageId: String, uploadId: String, newState: Attachment.UploadState) {
            val message = channelStateLogic.channelState().messages.value.firstOrNull { it.id == messageId }
            if (message != null) {
                val newAttachments = message.attachments.map { attachment ->
                    if (attachment.uploadId == uploadId) {
                        attachment.copy(uploadState = newState)
                    } else {
                        attachment
                    }
                }
                val updatedMessage = message.copy(attachments = newAttachments.toMutableList())
                channelStateLogic.upsertMessage(updatedMessage)
            }
        }
    }
}
