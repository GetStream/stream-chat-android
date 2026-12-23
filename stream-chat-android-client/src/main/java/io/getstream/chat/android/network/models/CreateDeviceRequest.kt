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

@file:Suppress(
    "ArrayInDataClass",
    "EnumEntryName",
    "RemoveRedundantQualifierName",
    "UnusedImport",
)

package io.getstream.chat.android.network.models

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

/**
 * Create device request
 */
@com.squareup.moshi.JsonClass(generateAdapter = true)
internal data class CreateDeviceRequest(
    @Json(name = "id")
    internal val id: String,

    @Json(name = "push_provider")
    internal val pushProvider: io.getstream.chat.android.network.models.PushProviderName,

    @Json(name = "hardware_id")
    internal val hardwareId: String? = null,

    @Json(name = "id_type")
    internal val idType: IdType? = null,

    @Json(name = "push_provider_name")
    internal val pushProviderName: String? = null,

    @Json(name = "voip_token")
    internal val voipToken: Boolean? = null,
) {

    /**
     * IdType Enum
     */
    internal sealed class IdType(internal val value: String) {
        override fun toString(): String = value

        internal companion object {
            internal fun fromString(s: String): IdType = when (s) {
                "fid" -> Fid
                "token" -> Token
                else -> Unknown(s)
            }
        }
        internal object Fid : IdType("fid")
        internal object Token : IdType("token")
        internal data class Unknown(val unknownValue: String) : IdType(unknownValue)

        internal class IdTypeAdapter : JsonAdapter<IdType>() {
            @FromJson
            override fun fromJson(reader: JsonReader): IdType? {
                val s = reader.nextString() ?: return null
                return IdType.fromString(s)
            }

            @ToJson
            override fun toJson(writer: JsonWriter, value: IdType?) {
                writer.value(value?.value)
            }
        }
    }
}
