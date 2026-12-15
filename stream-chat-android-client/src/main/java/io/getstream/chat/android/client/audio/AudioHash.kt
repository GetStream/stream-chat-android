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

package io.getstream.chat.android.client.audio

import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Attachment

/**
 * Creates a hash identifier for the audio attachment. It leaves out the transcript and the CDN signature of its URLs,
 * so a recording keeps its identity in the player while it is transcribed or its URLs are signed again.
 */
@InternalStreamChatApi
public val Attachment.audioHash: Int
    get() = copy(
        voiceTranscript = null,
        assetUrl = assetUrl?.withoutSigningParams(),
        imageUrl = imageUrl?.withoutSigningParams(),
        thumbUrl = thumbUrl?.withoutSigningParams(),
    ).hashCode()

// The query parameters CloudFront and Cloud CDN set when they sign a URL.
private val signingParams = setOf("policy", "expires", "signature", "key-pair-id", "keyname", "urlprefix")

private fun String.withoutSigningParams(): String {
    val queryStart = indexOf('?')
    if (queryStart < 0) return this
    val queryEnd = indexOf('#', queryStart).takeIf { it >= 0 } ?: length
    val kept = substring(queryStart + 1, queryEnd)
        .split('&')
        .filterNot { it.substringBefore('=').lowercase() in signingParams }
    val query = if (kept.isEmpty()) "" else kept.joinToString("&", prefix = "?")
    return substring(0, queryStart) + query + substring(queryEnd)
}
