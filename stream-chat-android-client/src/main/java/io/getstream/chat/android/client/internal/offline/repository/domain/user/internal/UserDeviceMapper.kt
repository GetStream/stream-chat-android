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

package io.getstream.chat.android.client.internal.offline.repository.domain.user.internal

import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DeviceIdType
import io.getstream.chat.android.models.PushProvider

internal fun Device.toEntity() = UserDeviceEntity(
    token = token,
    pushProvider = pushProvider.key,
    providerName = providerName,
    idType = idType?.value,
)

internal fun UserDeviceEntity.toModel() = Device(
    token = token,
    pushProvider = PushProvider.fromKey(pushProvider),
    providerName = providerName,
    idType = idType?.let(::DeviceIdType),
)
