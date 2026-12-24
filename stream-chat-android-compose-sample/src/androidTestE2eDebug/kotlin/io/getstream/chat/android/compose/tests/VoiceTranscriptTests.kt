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

package io.getstream.chat.android.compose.tests

import io.getstream.chat.android.compose.robots.assertVoiceTranscript
import io.getstream.chat.android.compose.robots.assertVoiceTranscriptCanBeRequested
import io.getstream.chat.android.compose.robots.assertVoiceTranscriptIsPending
import io.getstream.chat.android.compose.sample.ui.InitTestActivity
import io.getstream.chat.android.e2e.test.mockserver.AttachmentType
import io.qameta.allure.kotlin.Allure.step
import io.qameta.allure.kotlin.AllureId
import org.junit.Test

class VoiceTranscriptTests : StreamTestCase() {

    override fun initTestActivity() = InitTestActivity.UserLogin

    @AllureId("14013")
    @Test
    fun test_userRequestsVoiceTranscript() {
        val transcript = "The meeting moved to three"

        step("GIVEN user opens the channel") {
            userRobot.login().openChannel()
        }
        step("AND participant sends a voice recording") {
            participantRobot.uploadAttachment(type = AttachmentType.VOICE_RECORDING)
        }
        step("WHEN user requests its transcript") {
            userRobot.requestVoiceTranscript()
        }
        step("THEN the recording shows as transcribing") {
            userRobot.assertVoiceTranscriptIsPending()
        }
        step("WHEN the transcript is ready") {
            backendRobot.finishTranscription(transcript)
        }
        step("THEN user can see the transcript") {
            userRobot.assertVoiceTranscript(transcript)
        }
    }

    @AllureId("14014")
    @Test
    fun test_userCanRequestVoiceTranscriptAgain_whenRequestFails() {
        val transcript = "The meeting moved to three"

        step("GIVEN transcription requests fail") {
            backendRobot.failTranscriptions(delaySeconds = 5)
        }
        step("AND user opens the channel") {
            userRobot.login().openChannel()
        }
        step("AND participant sends a voice recording") {
            participantRobot.uploadAttachment(type = AttachmentType.VOICE_RECORDING)
        }
        step("WHEN user requests its transcript") {
            userRobot.requestVoiceTranscript()
        }
        step("THEN the recording shows as transcribing") {
            userRobot.assertVoiceTranscriptIsPending()
        }
        step("AND user can request the transcript again after the request fails") {
            userRobot.assertVoiceTranscriptCanBeRequested()
        }
        step("WHEN transcription requests no longer fail") {
            backendRobot.failTranscriptions(enabled = false)
        }
        step("AND user requests the transcript again") {
            userRobot.requestVoiceTranscript()
        }
        step("AND the transcript is ready") {
            backendRobot.finishTranscription(transcript)
        }
        step("THEN user can see the transcript") {
            userRobot.assertVoiceTranscript(transcript)
        }
    }
}
