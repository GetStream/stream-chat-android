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

package io.getstream.chat.android.ui.utils

import android.Manifest.permission.CAMERA
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.RECORD_AUDIO
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test

internal class DeniedPermissionsPromptTest {

    @Test
    fun `all granted shows nothing`() {
        val result = mapOf(CAMERA to true, RECORD_AUDIO to true)

        deniedPermissionsPrompt(result) { true } shouldBeEqualTo DeniedPermissionsPrompt.None
    }

    @Test
    fun `an empty result shows nothing`() {
        deniedPermissionsPrompt(emptyMap()) { true } shouldBeEqualTo DeniedPermissionsPrompt.None
    }

    @Test
    fun `a denial the system would still prompt for shows the rationale`() {
        val result = mapOf(CAMERA to false)

        deniedPermissionsPrompt(result) { true } shouldBeEqualTo DeniedPermissionsPrompt.Rationale
    }

    @Test
    fun `a permanent denial shows the settings prompt`() {
        val result = mapOf(CAMERA to false)

        deniedPermissionsPrompt(result) { false } shouldBeEqualTo DeniedPermissionsPrompt.Settings
    }

    @Test
    fun `a mix of denials shows the rationale`() {
        val result = mapOf(CAMERA to false, RECORD_AUDIO to false)

        deniedPermissionsPrompt(result) { it == RECORD_AUDIO } shouldBeEqualTo DeniedPermissionsPrompt.Rationale
    }

    @Test
    fun `partial media access shows nothing`() {
        val result = mapOf(
            READ_MEDIA_IMAGES to false,
            READ_MEDIA_VIDEO to false,
            READ_MEDIA_VISUAL_USER_SELECTED to true,
        )

        deniedPermissionsPrompt(result) { true } shouldBeEqualTo DeniedPermissionsPrompt.None
    }

    @Test
    fun `partial media access still prompts for a denied audio permission`() {
        val result = mapOf(
            READ_MEDIA_IMAGES to false,
            READ_MEDIA_VIDEO to false,
            READ_MEDIA_VISUAL_USER_SELECTED to true,
            READ_MEDIA_AUDIO to false,
        )

        deniedPermissionsPrompt(result) { false } shouldBeEqualTo DeniedPermissionsPrompt.Settings
    }

    @Test
    fun `media denied without partial access shows the rationale`() {
        val result = mapOf(
            READ_MEDIA_IMAGES to false,
            READ_MEDIA_VIDEO to false,
            READ_MEDIA_VISUAL_USER_SELECTED to false,
        )

        deniedPermissionsPrompt(result) { true } shouldBeEqualTo DeniedPermissionsPrompt.Rationale
    }
}
