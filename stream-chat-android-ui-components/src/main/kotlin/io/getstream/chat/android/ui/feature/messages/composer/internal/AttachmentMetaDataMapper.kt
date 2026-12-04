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

package io.getstream.chat.android.ui.feature.messages.composer.internal

import android.content.Context
import io.getstream.chat.android.client.extensions.EXTRA_DURATION
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.ui.common.helper.internal.AttachmentStorageHelper.Companion.EXTRA_SOURCE_URI
import io.getstream.chat.android.ui.common.helper.internal.StorageHelper
import io.getstream.chat.android.ui.common.state.messages.composer.AttachmentMetaData

/**
 * Converts this metadata into an [Attachment] ready for upload.
 *
 * @param context Used to access the content resolver for caching the file.
 * @return The attachment, or `null` when the content URI cannot be resolved
 * (e.g. a cloud-backed file that is not locally available).
 */
internal fun AttachmentMetaData.toAttachment(context: Context): Attachment? {
    val fileFromUri = StorageHelper().getCachedFileFromUri(context, this)
    if (fileFromUri == null && uri != null) {
        return null
    }
    val extra = buildMap {
        putAll(extraData)
        uri?.let { put(EXTRA_SOURCE_URI, it.toString()) }
        if (videoLength > 0) put(EXTRA_DURATION, videoLength.toFloat())
    }
    return Attachment(
        upload = fileFromUri,
        type = type,
        name = title ?: fileFromUri?.name ?: "",
        fileSize = size.toInt(),
        mimeType = mimeType,
        title = title,
        extraData = extra,
    )
}

/**
 * Removes the device content URI that [toAttachment] stores for the composer, so it is not sent as custom data.
 */
internal fun List<Attachment>.withoutSourceUri(): List<Attachment> = map { attachment ->
    if (EXTRA_SOURCE_URI in attachment.extraData) {
        attachment.copy(extraData = attachment.extraData - EXTRA_SOURCE_URI)
    } else {
        attachment
    }
}
