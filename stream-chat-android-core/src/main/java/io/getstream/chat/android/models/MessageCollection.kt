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
import java.util.Date

/**
 * A collection a message references: a shared object, such as a movie or a stock, that the app's backend creates and
 * updates. The server looks up its current data when it returns a sent message.
 *
 * @param name The kind of the collection, for example `movies`.
 * @param id The ID of the collection, unique within its [name].
 * @param status Whether the server found the collection.
 * @param createdAt When the collection was created, or null when it was not found.
 * @param updatedAt When the collection was last updated, or null when it was not found.
 * @param extraData The custom data of the collection. Its keys are defined by the app. Empty when the collection was
 * not found.
 */
@Immutable
public data class MessageCollection(
    val name: String,
    val id: String,
    val status: Status,
    val createdAt: Date? = null,
    val updatedAt: Date? = null,
    override val extraData: Map<String, Any> = emptyMap(),
) : CustomObject {

    /**
     * Whether the server found a collection. The server can add more statuses.
     *
     * @param value The raw value of the status.
     */
    @Immutable
    public data class Status(val value: String) {
        public companion object {
            /**
             * The collection exists.
             */
            @JvmField
            public val OK: Status = Status("ok")

            /**
             * The collection does not exist, was deleted, or belongs to a user instead of the app.
             */
            @JvmField
            public val NOT_FOUND: Status = Status("notfound")
        }
    }
}
