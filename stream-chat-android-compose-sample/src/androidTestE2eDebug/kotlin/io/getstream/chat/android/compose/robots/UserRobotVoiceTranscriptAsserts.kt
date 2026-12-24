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

package io.getstream.chat.android.compose.robots

import io.getstream.chat.android.compose.pages.MessageListPage.MessageList.Message.VoiceTranscript
import io.getstream.chat.android.e2e.test.uiautomator.isDisplayed
import io.getstream.chat.android.e2e.test.uiautomator.seconds
import io.getstream.chat.android.e2e.test.uiautomator.waitDisplayed
import io.getstream.chat.android.e2e.test.uiautomator.waitToDisappear
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

fun UserRobot.assertVoiceTranscriptCanBeRequested(): UserRobot {
    assertTrue(VoiceTranscript.transcribeButton.waitDisplayed(timeOutMillis = 15.seconds))
    assertFalse(VoiceTranscript.transcribingLabel.isDisplayed())
    return this
}

fun UserRobot.assertVoiceTranscriptIsPending(): UserRobot {
    assertTrue(VoiceTranscript.transcribingLabel.waitDisplayed())
    assertFalse(VoiceTranscript.transcribeButton.isDisplayed())
    return this
}

fun UserRobot.assertVoiceTranscript(text: String): UserRobot {
    assertTrue(VoiceTranscript.text(text).waitDisplayed())
    assertFalse(VoiceTranscript.transcribingLabel.waitToDisappear().isDisplayed())
    assertFalse(VoiceTranscript.transcribeButton.isDisplayed())
    return this
}
