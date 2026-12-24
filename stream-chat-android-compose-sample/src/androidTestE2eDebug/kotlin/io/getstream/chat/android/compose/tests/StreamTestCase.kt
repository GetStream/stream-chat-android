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

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.annotation.SuppressLint
import android.content.Intent
import io.getstream.chat.android.compose.robots.UserRobot
import io.getstream.chat.android.compose.sample.ui.InitTestActivity
import io.getstream.chat.android.e2e.test.mockserver.MockServer
import io.getstream.chat.android.e2e.test.robots.BackendRobot
import io.getstream.chat.android.e2e.test.robots.ParticipantRobot
import io.getstream.chat.android.e2e.test.rules.RetryRule
import io.getstream.chat.android.e2e.test.uiautomator.device
import io.getstream.chat.android.e2e.test.uiautomator.grantPermission
import io.getstream.chat.android.e2e.test.uiautomator.packageName
import io.getstream.chat.android.e2e.test.uiautomator.testContext
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestName

abstract class StreamTestCase {

    lateinit var mockServer: MockServer
    open var useMockServer = true

    /** Makes the channel list header search for channels instead of messages. */
    open var useChannelSearch = false

    /** Makes the channel search also match channels by the name of a member. */
    open var useMemberNameSearch = false

    /** Makes the channel list header open the unified search of people, channels and messages. */
    open var useUnifiedSearch = false

    /** Turns on the sample's scheduled messages: a long press on send schedules a message. */
    open var useScheduledMessages = false

    /** Turns on the sample's adaptive layout: the user lands in the chats screen after logging in. */
    open var useAdaptiveLayout = false
    val userRobot = UserRobot()
    lateinit var backendRobot: BackendRobot
    lateinit var participantRobot: ParticipantRobot

    @get:Rule
    var testName: TestName = TestName()

    @get:Rule
    val retryRule = RetryRule(3)

    @Before
    fun setUp() {
        if (useMockServer) {
            mockServer = MockServer(testName.methodName)
            backendRobot = BackendRobot(mockServer)
            participantRobot = ParticipantRobot(mockServer)
        }
        // Start from a clean device state: a prior test may have left the notification
        // shade open, which would cover the app and break this test's first interaction.
        device.pressHome()
        startApp()
        grantAppPermissions()
    }

    @After
    fun tearDown() {
        if (useMockServer) {
            mockServer.stop()
        }
    }

    @SuppressLint("InlinedApi")
    private fun grantAppPermissions() {
        val permissions = arrayOf(
            POST_NOTIFICATIONS,
            READ_MEDIA_VIDEO,
            READ_MEDIA_IMAGES,
            READ_EXTERNAL_STORAGE,
            WRITE_EXTERNAL_STORAGE,
        )
        for (permission in permissions) {
            device.grantPermission(permission)
        }
    }

    abstract fun initTestActivity(): InitTestActivity

    /**
     * Starts the app again on the login screen, with a new client that keeps the local storage. The process stays
     * alive, because the test runs in it.
     */
    protected fun relaunchApp() {
        startApp(keepLocalStorage = true)
    }

    private fun startApp(keepLocalStorage: Boolean = false) {
        testContext.packageManager.getLaunchIntentForPackage(packageName)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            it.putExtra("InitTestActivity", initTestActivity())
            it.putExtra("KEEP_LOCAL_STORAGE", keepLocalStorage)
            it.putExtra("CHANNEL_SEARCH", useChannelSearch)
            it.putExtra("MEMBER_NAME_SEARCH", useMemberNameSearch)
            it.putExtra("UNIFIED_SEARCH", useUnifiedSearch)
            it.putExtra("SCHEDULED_MESSAGES", useScheduledMessages)
            it.putExtra("ADAPTIVE_LAYOUT", useAdaptiveLayout)
            if (useMockServer) {
                it.putExtra("BASE_URL", mockServer.url)
            }
            testContext.startActivity(it)
        } ?: throw IllegalStateException("No launch intent found for package: $packageName")
    }
}
