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
import org.junit.After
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

    @After
    fun tearDown() {
        ChatUI.userAvatarRenderer = null
    }

    @Test
    fun `user avatars default to center crop with either constructor`() {
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context).scaleType)
        val style = AvatarStyle(context, null)
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context, style).scaleType)
    }

    @Test
    fun `user avatars honor explicit scale types`() {
        assertEquals(ScaleType.FIT_CENTER, UserAvatarView(context, attrs("fitCenter")).scaleType)
        assertEquals(ScaleType.CENTER_CROP, UserAvatarView(context, attrs("centerCrop")).scaleType)
    }

    @Test
    fun `channel avatars propagate fit center across rebinds`() {
        assertRebinds(ChannelAvatarView(context, attrs("fitCenter")), ScaleType.FIT_CENTER)
    }

    @Test
    fun `channel avatars default to center crop across rebinds`() {
        assertRebinds(ChannelAvatarView(context), ScaleType.CENTER_CROP)
    }

    @Test
    fun `repeated binds preserve the caller's scale type`() {
        val view = UserAvatarView(context)
        view.scaleType = ScaleType.FIT_CENTER
        repeat(2) {
            view.setAvatar(null)
            assertEquals(ScaleType.FIT_CENTER, view.scaleType)
            view.setUser(otherUser)
            assertEquals(ScaleType.FIT_CENTER, view.scaleType)
        }
    }

    @Test
    fun `user renderer can override the initial scale type`() {
        ChatUI.userAvatarRenderer = UserAvatarRenderer { _, user, target ->
            assertEquals(ScaleType.FIT_CENTER, target.scaleType)
            target.scaleType = ScaleType.CENTER_CROP
            target.setAvatar(user.image)
        }
        val view = UserAvatarView(context, attrs("fitCenter"))
        view.setUser(otherUser)
        assertEquals(ScaleType.CENTER_CROP, view.scaleType)
    }

    @Test
    fun `channel renderer can override the provided image scale type`() {
        val view = ChannelAvatarView(context, attrs("fitCenter"))
        view.avatarRenderer = ChannelAvatarRenderer { _, channel, _, provider ->
            val target = provider.regular()
            assertEquals(ScaleType.FIT_CENTER, target.scaleType)
            target.scaleType = ScaleType.CENTER_INSIDE
            target.setAvatar(channel.image)
        }
        view.setChannel(Channel(), currentUser)
        assertEquals(ScaleType.CENTER_INSIDE, (view.getChildAt(0) as AvatarImageView).scaleType)
    }

    private fun assertRebinds(view: ChannelAvatarView, expected: ScaleType) {
        val me = Member(user = currentUser)
        val other = Member(user = otherUser)
        val third = Member(user = User(id = "third"))

        view.setChannel(Channel(image = "avatar.png"), currentUser)
        assertEquals(1, view.childCount)
        assertEquals(expected, (view.getChildAt(0) as AvatarImageView).scaleType)

        view.setChannel(Channel(members = listOf(other)), currentUser)
        assertEquals(expected, (view.getChildAt(0) as UserAvatarView).scaleType)

        view.setChannel(Channel(members = listOf(me, other)), currentUser)
        assertEquals(expected, (view.getChildAt(0) as UserAvatarView).scaleType)

        view.setChannel(Channel(members = listOf(me, other, third)), currentUser)
        assertEquals(2, view.childCount)
        repeat(view.childCount) {
            assertEquals(expected, (view.getChildAt(it) as AvatarImageView).scaleType)
        }
    }

    private fun attrs(scaleType: String) = Robolectric.buildAttributeSet()
        .addAttribute(android.R.attr.scaleType, scaleType)
        .build()
}
