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

package io.getstream.chat.android.e2e.test.robots

import io.getstream.chat.android.e2e.test.mockserver.MockServer
import io.getstream.chat.android.e2e.test.mockserver.SearchAllSection
import junit.framework.TestCase.fail
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

public class BackendRobot(
    private val mockServer: MockServer,
) {

    public fun generateChannels(
        channelsCount: Int,
        messagesCount: Int = 0,
        repliesCount: Int = 0,
        messagesText: String? = null,
        repliesText: String? = null,
        channelNames: List<String> = emptyList(),
        channelGroups: List<String> = emptyList(),
        channelDaysAgo: List<Int> = emptyList(),
        withDirectMessageChannel: Boolean = false,
    ): BackendRobot {
        waitForMockServerToStart()
        val messagesTextQueryParam = if (messagesText != null) "messages_text=$messagesText&" else ""
        val repliesTextQueryParam = if (repliesText != null) "replies_text=$repliesText&" else ""
        val channelNamesQueryParam = if (channelNames.isNotEmpty()) {
            "channel_names=${URLEncoder.encode(channelNames.joinToString(","), "UTF-8")}&"
        } else {
            ""
        }
        val channelGroupsQueryParam = if (channelGroups.isNotEmpty()) {
            "channel_groups=${URLEncoder.encode(channelGroups.joinToString(","), "UTF-8")}&"
        } else {
            ""
        }
        val channelDaysAgoQueryParam = if (channelDaysAgo.isNotEmpty()) {
            "channel_days_ago=${URLEncoder.encode(channelDaysAgo.joinToString(","), "UTF-8")}&"
        } else {
            ""
        }
        val dmQueryParam = if (withDirectMessageChannel) "dm=true&" else ""
        mockServer.postRequest(
            "mock?" +
                messagesTextQueryParam +
                repliesTextQueryParam +
                channelNamesQueryParam +
                channelGroupsQueryParam +
                channelDaysAgoQueryParam +
                dmQueryParam +
                "channels=$channelsCount&" +
                "messages=$messagesCount&" +
                "replies=$repliesCount",
        )
        return this
    }

    public fun failNewMessages(): BackendRobot {
        mockServer.postRequest("fail_messages")
        return this
    }

    /** Answers each new message send with a request timeout (HTTP 408), a temporary error. */
    public fun timeOutNewMessages(): BackendRobot {
        mockServer.postRequest("freeze_messages")
        return this
    }

    /**
     * Holds each new message send for [seconds] before answering, keeping it in flight. Stays under the client's 30s
     * read timeout, after which the send would fail instead.
     */
    public fun delayNewMessages(seconds: Int = 25): BackendRobot {
        mockServer.postRequest("delay_messages?delay=$seconds")
        return this
    }

    public fun setCooldown(enabled: Boolean, duration: Int): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("config/cooldown?enabled=$enabled&duration=$duration")
        return this
    }

    /**
     * Truncates the first seeded channel on the server side, whether it is open or not. The app
     * under test receives the `channel.truncated` websocket event.
     *
     * @param withMessage When `true`, the truncation also delivers a "Channel truncated" system message.
     */
    public fun truncateChannel(withMessage: Boolean): BackendRobot {
        mockServer.postRequest("truncate_channel?with_message=$withMessage")
        return this
    }

    /**
     * Enables or disables read events on every channel. Call before the channel is opened.
     *
     * @param enabled Whether the channel config reports `read_events`.
     */
    public fun setReadEvents(enabled: Boolean): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("config/read_events?value=$enabled")
        return this
    }

    /**
     * Holds each channel list query for [seconds] before answering, so the app shows its stored channels meanwhile.
     * Grouped channel queries are not held. Stays under the client's 30s read timeout, after which the query would fail
     * instead.
     */
    public fun delayChannelList(seconds: Int = 25): BackendRobot {
        mockServer.postRequest("delay_channel_list?delay=$seconds")
        return this
    }

    /** Marks the channel named [channelName] unread without a message, as the app user does on another device. */
    public fun markChannelUnreadOnOtherDevice(channelName: String): BackendRobot {
        mockServer.postRequest("user/soft_unread?channel_name=${channelName.urlEncoded()}")
        return this
    }

    /** Marks the channel named [channelName] read, as the app user does on another device. */
    public fun markChannelReadOnOtherDevice(channelName: String): BackendRobot {
        mockServer.postRequest("user/read?channel_name=${channelName.urlEncoded()}")
        return this
    }

    /** Sends [text] to the channel named [channelName], as the app user does on another device. */
    public fun sendMessageOnOtherDevice(text: String, channelName: String): BackendRobot {
        mockServer.postRequest(
            "user/message?channel_name=${channelName.urlEncoded()}",
            text.toRequestBody("text".toMediaTypeOrNull()),
        )
        return this
    }

    /** Reacts to the last message of the channel named [channelName], as the app user does on another device. */
    public fun addReactionOnOtherDevice(channelName: String): BackendRobot {
        mockServer.postRequest("user/reaction?channel_name=${channelName.urlEncoded()}")
        return this
    }

    /**
     * Adds a member to the currently open channel on the server side. The app under test
     * receives the `member.added` and `channel.updated` websocket events.
     *
     * @param userId The id of the user to add.
     */
    public fun addMember(userId: String): BackendRobot {
        mockServer.postRequest("add_member?user_id=$userId")
        return this
    }

    /**
     * Removes a member from the currently open channel on the server side. The app under test
     * receives the `member.removed` and `channel.updated` websocket events.
     *
     * @param userId The id of the user to remove.
     */
    public fun removeMember(userId: String): BackendRobot {
        mockServer.postRequest("remove_member?user_id=$userId")
        return this
    }

    /**
     * Creates a reminder for the last message of the currently open channel on the server side.
     * The app under test has no way to create a reminder, so tests seed it here.
     *
     * @param remindAtSeconds How far in the future the reminder is due, in seconds. Pass `null`
     * for a reminder that is saved for later, which has no due date.
     */
    public fun createReminder(remindAtSeconds: Int? = null): BackendRobot {
        val endpoint = if (remindAtSeconds == null) {
            "create_reminder"
        } else {
            "create_reminder?remind_at=$remindAtSeconds"
        }
        mockServer.postRequest(endpoint)
        return this
    }

    /**
     * Makes every image and file upload fail, until it is called again with `false`.
     *
     * @param enabled Whether the uploads fail.
     */
    public fun failUploads(enabled: Boolean = true): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("fail_uploads?fail=$enabled")
        return this
    }

    /**
     * Makes every request to transcribe a voice recording fail, until it is called again with `false`.
     *
     * @param enabled Whether the requests fail.
     * @param delaySeconds How long each request is held before it fails, so a test can check the state in between.
     */
    public fun failTranscriptions(enabled: Boolean = true, delaySeconds: Int = 0): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("fail_transcriptions?fail=$enabled&delay=$delaySeconds")
        return this
    }

    /**
     * Delivers the transcript of the voice recordings being transcribed. The app shows a recording as transcribing
     * before its request reaches the server, so this waits until the server has one to finish.
     *
     * @param text The text of the transcript.
     * @param timeoutMillis How long to wait before failing the test.
     */
    public fun finishTranscription(text: String, timeoutMillis: Long = 10_000): BackendRobot {
        val startTime = System.currentTimeMillis()
        var error: String? = null
        while (System.currentTimeMillis() - startTime < timeoutMillis) {
            error = mockServer
                .postRequest("finish_transcription", text.toRequestBody("text".toMediaTypeOrNull()))
                ?.string()
            if (error.isNullOrEmpty()) return this
            Thread.sleep(500)
        }
        fail("The server finished no transcription within $timeoutMillis ms, last error: $error")
        return this
    }

    /**
     * Makes the [sections] of the unified search fail with their own error, while the other sections load. Each call
     * replaces the previous one, so a call without sections turns the failures off.
     *
     * @param sections The sections that fail.
     */
    public fun failSearchAll(vararg sections: SearchAllSection): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("fail_search_all?entities=${sections.joinToString(",") { it.entity }}")
        return this
    }

    /**
     * Sends every pending scheduled message of the app user, as when its time arrives. The app
     * under test receives `message.new` and `scheduled_message.sent` for each one.
     */
    public fun sendScheduledMessages(): BackendRobot {
        mockServer.postRequest("send_scheduled_messages")
        return this
    }

    /**
     * Fails the last pending scheduled message, as the server does when it cannot send it. The app
     * under test receives `scheduled_message.failed`.
     *
     * @param failureReason Why it failed, for example `banned` or `no_permission`.
     */
    public fun failScheduledMessage(failureReason: String): BackendRobot {
        mockServer.postRequest("fail_scheduled_message?failure_reason=$failureReason")
        return this
    }

    /**
     * Sets how many pending scheduled messages the app user can have in one channel. One more is
     * rejected with `scheduled_limit_channel`.
     *
     * @param limit The limit per channel.
     * @param inConfig Whether the channel config tells the new limit, so the app knows it from the
     * channels it queries afterwards. When false, the config keeps the default limit.
     */
    public fun setScheduledMessagesLimit(limit: Int, inConfig: Boolean = false): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("scheduled_messages_limit?limit=$limit&in_config=$inConfig")
        return this
    }

    /**
     * Turns scheduled messages off for the app: every channel loses the `schedule-message`
     * capability. Call before the channels are loaded.
     */
    public fun disableScheduledMessages(): BackendRobot {
        waitForMockServerToStart()
        mockServer.postRequest("disable_scheduled_messages")
        return this
    }

    /**
     * Schedules a message in the currently open channel on the server side, as the app user does
     * on another device. The app under test receives `scheduled_message.created`.
     *
     * @param text The text of the message.
     * @param inDirectMessageChannel Whether to schedule it in the direct message channel of
     * [generateChannels] with `withDirectMessageChannel`, instead of the current channel.
     */
    public fun createScheduledMessage(text: String, inDirectMessageChannel: Boolean = false): BackendRobot {
        val dm = if (inDirectMessageChannel) "&dm=true" else ""
        mockServer.postRequest("create_scheduled_message?text=${URLEncoder.encode(text, "UTF-8")}$dm")
        return this
    }

    public fun revokeToken(duration: Int = 5) {
        waitForMockServerToStart()
        mockServer.postRequest("jwt/revoke_token?duration=$duration")
    }

    public fun invalidateToken(duration: Int = 5) {
        waitForMockServerToStart()
        mockServer.postRequest("jwt/invalidate_token?duration=$duration")
    }

    public fun invalidateTokenDate(duration: Int = 5) {
        waitForMockServerToStart()
        mockServer.postRequest("jwt/invalidate_token_date?duration=$duration")
    }

    public fun invalidateTokenSignature(duration: Int = 5) {
        waitForMockServerToStart()
        mockServer.postRequest("jwt/invalidate_token_signature?duration=$duration")
    }

    public fun breakTokenGeneration(duration: Int = 5) {
        waitForMockServerToStart()
        mockServer.postRequest("jwt/break_token_generation?duration=$duration")
    }

    /**
     * Waits until the app under test closes its WebSocket connection to the mock server.
     * The SDK keeps the socket open for a short period after the app goes to background,
     * so call this before triggering server-side events that must not be delivered live.
     *
     * @param timeoutMillis How long to wait for the disconnect before failing the test.
     */
    public fun waitForWebSocketDisconnection(timeoutMillis: Long = 10_000) {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMillis) {
            val status = mockServer.getRequest("ws/status")?.string()
            if (status != null && !JSONObject(status).getBoolean("connected")) {
                return
            }
            Thread.sleep(500)
        }
        fail("WebSocket was not disconnected within $timeoutMillis ms")
    }

    /**
     * Waits until the server has a pending scheduled message whose text is [text]. An app saves a
     * scheduled message locally first, and sends it to the server afterwards.
     *
     * @param text The text of the scheduled message.
     * @param timeoutMillis How long to wait before failing the test.
     */
    public fun waitForScheduledMessage(text: String, timeoutMillis: Long = 10_000): BackendRobot {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMillis) {
            val body = mockServer.postRequest("scheduled_messages/query")?.string()
            val scheduledMessages = body?.let { JSONObject(it).getJSONArray("scheduled_messages") }
            val isScheduled = scheduledMessages != null && (0 until scheduledMessages.length())
                .map(scheduledMessages::getJSONObject)
                .any { it.optString("status") == "scheduled" && it.optJSONObject("message")?.optString("text") == text }
            if (isScheduled) return this
            Thread.sleep(500)
        }
        fail("The server had no scheduled message \"$text\" within $timeoutMillis ms")
        return this
    }

    private fun String.urlEncoded(): String = URLEncoder.encode(this, "UTF-8")

    private fun waitForMockServerToStart() {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < 5000) {
            try {
                val connection = URL("${mockServer.url}/ping").openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 1000
                connection.readTimeout = 1000

                if (connection.responseCode == 200) {
                    return
                }
            } catch (_: Exception) {
                Thread.sleep(500)
            }
        }
        fail("MockServer did not start within 5 seconds")
    }
}
