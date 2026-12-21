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

package io.getstream.chat.android.client.parser2

import io.getstream.chat.android.client.Mother
import io.getstream.chat.android.network.infrastructure.Serializer
import io.getstream.chat.android.network.models.ChannelConfigWithInfo
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test

internal class MessageWindowConfigParsingTest {

    private val adapter = Serializer.moshi.adapter(ChannelConfigWithInfo::class.java)

    @Test
    fun `a channel config from a server that does not send the windows parses with no limit`() {
        @Suppress("UNCHECKED_CAST")
        val json = adapter.toJsonValue(
            Mother.randomChannelConfigWithInfo().copy(messageEditWindow = 600, messageDeleteWindow = 3600),
        ) as Map<String, Any?>

        val config = adapter.fromJsonValue(json - "message_edit_window" - "message_delete_window")

        config?.messageEditWindow shouldBeEqualTo 0
        config?.messageDeleteWindow shouldBeEqualTo 0
    }

    @Test
    fun `a channel config with the windows parses them`() {
        val json = adapter.toJsonValue(
            Mother.randomChannelConfigWithInfo().copy(messageEditWindow = 600, messageDeleteWindow = 3600),
        )

        val config = adapter.fromJsonValue(json)

        config?.messageEditWindow shouldBeEqualTo 600
        config?.messageDeleteWindow shouldBeEqualTo 3600
    }
}
