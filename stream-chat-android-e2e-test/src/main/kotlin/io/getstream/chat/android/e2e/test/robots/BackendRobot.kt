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
    ): BackendRobot {
        waitForMockServerToStart()
        val messagesTextQueryParam = if (messagesText != null) "messages_text=$messagesText&" else ""
        val repliesTextQueryParam = if (repliesText != null) "replies_text=$repliesText&" else ""
        val channelNamesQueryParam = if (channelNames.isNotEmpty()) {
            "channel_names=${channelNames.joinToString(",").urlEncoded()}&"
        } else {
            ""
        }
        val channelGroupsQueryParam = if (channelGroups.isNotEmpty()) {
            "channel_groups=${channelGroups.joinToString(",").urlEncoded()}&"
        } else {
            ""
        }
        val channelDaysAgoQueryParam = if (channelDaysAgo.isNotEmpty()) {
            "channel_days_ago=${channelDaysAgo.joinToString(",").urlEncoded()}&"
        } else {
            ""
        }
        mockServer.postRequest(
            "mock?" +
                messagesTextQueryParam +
                repliesTextQueryParam +
                channelNamesQueryParam +
                channelGroupsQueryParam +
                channelDaysAgoQueryParam +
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

    public fun freezeNewMessages(): BackendRobot {
        mockServer.postRequest("freeze_messages")
        return this
    }

    /**
     * Truncates the first seeded channel on the server side, whether it is open or not. The app
     * under test receives the `channel.truncated` websocket event.
     */
    public fun truncateChannel(): BackendRobot {
        mockServer.postRequest("truncate_channel")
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
