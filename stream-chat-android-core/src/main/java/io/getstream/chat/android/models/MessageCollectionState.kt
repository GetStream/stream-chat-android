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

package io.getstream.chat.android.models

import androidx.compose.runtime.Immutable

/**
 * What is known about a collection a message references. See [Message.collectionStates]. More states can be added in a
 * minor version, so a `when` on it needs an `else` branch.
 */
@Immutable
public abstract class MessageCollectionState internal constructor() {

    /**
     * The reference as the message carries it, in the `name:id` format.
     */
    public abstract val ref: String

    /**
     * The server returned the collection.
     *
     * @param collection The collection, as it was when the message was loaded.
     */
    public data class Resolved(
        override val ref: String,
        val collection: MessageCollection,
    ) : MessageCollectionState()

    /**
     * The collection does not exist, was deleted, or belongs to a user instead of the app.
     */
    public data class NotFound(override val ref: String) : MessageCollectionState()

    /**
     * There is no data for the collection yet, and the message has a change the server has not answered, such as the
     * send or the edit that added the reference.
     */
    public data class Pending(override val ref: String) : MessageCollectionState()

    /**
     * There is no usable data for the collection. For example, the server could not look it up, or the request that
     * added the reference failed. A later load or a retry can resolve it. The server does not resolve the references of
     * a [ScheduledMessage] until it is sent, so they are unavailable too.
     */
    public data class Unavailable(override val ref: String) : MessageCollectionState()
}
