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

package io.getstream.chat.android.compose.ui.attachments.preview

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.state.mediagallerypreview.ownPlayedMarks
import io.getstream.chat.android.compose.ui.attachments.preview.internal.StreamMediaPlayerContent
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.R as UiCommonR
/**
 * An Activity that is capable of playing video/audio stream.
 */
public class MediaPreviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        setupEdgeToEdge()
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(KEY_URL)
        val title = intent.getStringExtra(KEY_TITLE) ?: ""
        val message = intent.toPreviewMessage()

        if (url.isNullOrEmpty() || ChatClient.isInitialized.not()) {
            finish()
            return
        }

        setContent {
            ChatTheme {
                MediaPreviewScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .windowInsetsPadding(WindowInsets.systemBars),
                    url = url,
                    title = title,
                    message = message,
                    onPlaybackError = {
                        Toast.makeText(
                            this,
                            UiCommonR.string.stream_ui_message_list_attachment_display_error,
                            Toast.LENGTH_SHORT,
                        ).show()
                        finish()
                    },
                    onBackPressed = { finish() },
                )
            }
        }
    }

    /**
     * Represents a screen with a media player.
     *
     * @param url The URL of the stream for playback.
     * @param title The name of the file for playback.
     * @param message The message that holds the media, marked as played once the playback advances. Null marks
     * nothing.
     * @param onPlaybackError Handler for playback errors.
     * @param onBackPressed Handler for back press action.
     */
    @Composable
    private fun MediaPreviewScreen(
        modifier: Modifier = Modifier,
        url: String,
        title: String,
        message: Message?,
        onPlaybackError: (error: Throwable) -> Unit,
        onBackPressed: () -> Unit,
    ) {
        BackHandler(enabled = true, onBack = onBackPressed)

        Scaffold(
            contentColor = Color.White,
            modifier = modifier,
            containerColor = Color.Black,
            topBar = { MediaPreviewToolbar(title, onBackPressed) },
            content = { padding ->
                StreamMediaPlayerContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    assetUrl = url,
                    playWhenReady = true,
                    onPlaybackError = onPlaybackError,
                    message = message,
                )
            },
        )
    }

    private fun setupEdgeToEdge() {
        val barsColor = Color.Black.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(barsColor),
            navigationBarStyle = SystemBarStyle.dark(barsColor),
        )
    }

    /**
     * Represents a toolbar with a back button and a file name.
     *
     * @param title The name of the file for playback.
     * @param onBackPressed Handler for back press action.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MediaPreviewToolbar(
        title: String,
        onBackPressed: () -> Unit = {},
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black),
            navigationIcon = {
                IconButton(
                    onClick = { onBackPressed() },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.stream_design_ic_arrow_left),
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
            },
            title = {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                    style = ChatTheme.typography.bodyDefault,
                    maxLines = 1,
                    color = Color.White,
                )
            },
        )
    }

    public companion object {
        private const val KEY_URL: String = "url"
        private const val KEY_TITLE: String = "title"
        private const val KEY_MESSAGE_ID: String = "message_id"
        private const val KEY_CID: String = "cid"
        private const val KEY_AUTHOR_ID: String = "author_id"
        private const val KEY_PLAYED_BY_ME: String = "played_by_me"

        /**
         * Used to build an [Intent] to start the [MediaPreviewActivity] with the required data.
         *
         * @param context The context to start the activity with.
         * @param url The URL of the media file.
         * @param title The name of the media file.
         */
        public fun getIntent(context: Context, url: String, title: String? = null): Intent {
            return Intent(context, MediaPreviewActivity::class.java).apply {
                putExtra(KEY_URL, url)
                putExtra(KEY_TITLE, title)
            }
        }

        /**
         * Used to build an [Intent] to start the [MediaPreviewActivity] for a media file of [message]. Once the
         * playback advances, another user's message is marked as played for the current user, when the channel
         * supports played marks.
         *
         * @param context The context to start the activity with.
         * @param url The URL of the media file.
         * @param title The name of the media file.
         * @param message The message that holds the media file.
         */
        public fun getIntent(context: Context, url: String, title: String?, message: Message): Intent {
            return getIntent(context, url, title).apply {
                putExtra(KEY_MESSAGE_ID, message.id)
                putExtra(KEY_CID, message.cid)
                putExtra(KEY_AUTHOR_ID, message.user.id)
                putExtra(KEY_PLAYED_BY_ME, message.ownMarks.any { it.type == MessageMark.TYPE_PLAYED })
            }
        }

        /**
         * The message an [Intent] from [getIntent] was built for, or null when it was built without one.
         */
        internal fun Intent.toPreviewMessage(): Message? {
            val messageId = getStringExtra(KEY_MESSAGE_ID) ?: return null
            return Message(
                id = messageId,
                cid = getStringExtra(KEY_CID).orEmpty(),
                user = User(id = getStringExtra(KEY_AUTHOR_ID).orEmpty()),
                ownMarks = ownPlayedMarks(messageId = messageId, played = getBooleanExtra(KEY_PLAYED_BY_ME, false)),
            )
        }
    }
}
