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

package io.getstream.chat.android.client.notifications

import io.getstream.android.push.PushDevice
import io.getstream.android.push.PushDeviceIdType
import io.getstream.android.push.PushProvider
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DeviceIdType
import io.getstream.chat.android.randomString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class PushDeviceToDeviceTest {

    @Test
    fun `a token push device maps to a device without an id type`() {
        val pushDevice = PushDevice(token = randomString(), pushProvider = PushProvider.FIREBASE, providerName = "fcm")

        assertEquals(
            Device(
                token = pushDevice.token,
                pushProvider = io.getstream.chat.android.models.PushProvider.FIREBASE,
                providerName = "fcm",
            ),
            pushDevice.toDevice(),
        )
    }

    @Test
    fun `an FID push device maps to a device with the FID id type`() {
        val pushDevice = PushDevice(
            token = randomString(),
            pushProvider = PushProvider.FIREBASE,
            providerName = "fcm",
            idType = PushDeviceIdType.FID,
        )

        assertEquals(
            Device(
                token = pushDevice.token,
                pushProvider = io.getstream.chat.android.models.PushProvider.FIREBASE,
                providerName = "fcm",
                idType = DeviceIdType.FID,
            ),
            pushDevice.toDevice(),
        )
    }
}
