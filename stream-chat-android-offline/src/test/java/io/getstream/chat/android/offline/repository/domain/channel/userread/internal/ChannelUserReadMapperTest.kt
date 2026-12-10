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

package io.getstream.chat.android.offline.repository.domain.channel.userread.internal

import io.getstream.chat.android.randomChannelUserRead
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test

internal class ChannelUserReadMapperTest {

    @Test
    fun `A read with the whole-channel unread mark keeps it through the stored entity`() = runTest {
        val read = randomChannelUserRead(softUnread = true)

        val restored = read.toEntity().toModel { read.user }

        restored shouldBeEqualTo read
    }
}
