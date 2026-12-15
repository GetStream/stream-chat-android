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

package io.getstream.chat.android.ui.widgets.avatar

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.ImageView.ScaleType
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class AvatarScaleTypeTest {

    private lateinit var context: Context
    private val currentUser = User(id = "me")
    private val otherUser = User(id = "other")

    @Before
    fun setUp() {
        ChatUI.appContext = ApplicationProvider.getApplicationContext()
        context = ContextThemeWrapper(ChatUI.appContext, R.style.StreamUiTheme)
    }

    @Test
    fun `user avatar defaults to center crop when scale type is absent`() {
        val emptyAttrs = Robolectric.buildAttributeSet().build()
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context).scaleType)
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context, emptyAttrs).scaleType)
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context, AvatarStyle(context, null)).scaleType)
    }

    @Test
    fun `user avatar preserves explicit xml scale type`() {
        assertEquals(ScaleType.FIT_CENTER, UserAvatarView(context, attrs("fitCenter")).scaleType)
        assertEquals(ScaleType.CENTER_INSIDE, UserAvatarView(context, attrs("centerInside")).scaleType)
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context, attrs("centerCrop")).scaleType)
    }

    @Test
    fun `channel avatar dm uses center crop`() {
        val view = ChannelAvatarView(context)
        val dmChannel = Channel(
            members = listOf(
                Member(user = currentUser),
                Member(user = otherUser),
            ),
        )

        view.setChannel(dmChannel, currentUser)

        assertEquals(1, view.childCount)
        assertEquals(ScaleType.CENTER_CROP, (view.getChildAt(0) as UserAvatarView).scaleType)
    }

    private fun attrs(scaleType: String) = Robolectric.buildAttributeSet()
        .addAttribute(android.R.attr.scaleType, scaleType)
        .build()
}
