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

package io.getstream.chat.android.compose.sample.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.compose.sample.ChatHelper
import io.getstream.chat.android.compose.sample.data.PredefinedUserCredentials
import kotlinx.coroutines.launch

class StartupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            if (intent.getBooleanExtra("IS_RELAUNCH", false)) {
                // The process survives a relaunch within a test, so disconnect the previous client before building a
                // new one. The local storage stays, as after a real relaunch.
                ChatClient.instance().disconnect(flushPersistence = false).await()
            }
            ChatHelper.initializeSdk(
                context = applicationContext,
                apiKey = PredefinedUserCredentials.API_KEY,
                baseUrl = intent.getStringExtra("BASE_URL"),
            )
            val initTestActivity = intent.getSerializableExtra("InitTestActivity") as InitTestActivity
            startActivity(initTestActivity.createIntent(this@StartupActivity))
            finish()
        }
    }

    companion object {

        fun createIntent(
            context: Context,
            channelId: String,
            messageId: String?,
            parentMessageId: String?,
        ): Intent {
            return Intent(context, StartupActivity::class.java)
        }
    }
}
