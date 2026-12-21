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

package io.getstream.chat.android.client.internal.offline.repository.domain.user.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.PushPreferenceEntity
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.storeCurrentUserStateIn
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class DatabaseCurrentUserStateRepositoryTest {

    private lateinit var database: ChatDatabase
    private lateinit var dao: CurrentUserStateDao
    private lateinit var factory: DatabaseRepositoryFactory
    private lateinit var sut: DatabaseCurrentUserStateRepository

    private val state = CurrentUserState(
        totalUnreadCount = 7,
        unreadChannels = 3,
        unreadThreads = 2,
        groupedUnreadChannels = mapOf("work" to 4),
        mutes = listOf(Mute(User("me"), User("jane"), Date(1_000), Date(2_000), Date(3_000))),
        channelMutes = listOf(ChannelMute(User("me"), channel("messaging:a"), Date(4_000), Date(5_000), null)),
        blockedUserIds = listOf("john"),
        banned = true,
        pushPreference = PushPreference(PushPreferenceLevel.mentions, Date(6_000)),
    )

    @Before
    fun setUp() {
        database = createRoomDB(checkWrites = true)
        dao = spy(database.currentUserStateDao())
        factory = DatabaseRepositoryFactory(database, User(ME), CoroutineScope(Dispatchers.Unconfined), emptySet())
        sut = DatabaseCurrentUserStateRepository(factory.store, dao, ME)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `every value is stored in the row of the user`(): Unit = runBlocking {
        sut.store { state }

        dao.select(ME) shouldBeEqualTo CurrentUserStateEntity(
            userId = ME,
            totalUnreadCount = 7,
            unreadChannels = 3,
            unreadThreads = 2,
            groupedUnreadChannels = mapOf("work" to 4),
            mutes = listOf(UserMuteEntity("me", "jane", Date(1_000), Date(2_000), Date(3_000))),
            channelMutes = listOf(ChannelMuteEntity("messaging:a", Date(4_000), Date(5_000), null)),
            blockedUserIds = listOf("john"),
            banned = true,
            pushPreference = PushPreferenceEntity("mentions", Date(6_000)),
        )
    }

    @Test
    fun `a channel mute without its channel is not stored`(): Unit = runBlocking {
        val withoutChannel = ChannelMute(User("me"), channel = null, Date(7_000), Date(8_000), null)

        sut.store { state.copy(channelMutes = state.channelMutes + withoutChannel) }

        dao.select(ME)?.channelMutes shouldBeEqualTo
            listOf(ChannelMuteEntity("messaging:a", Date(4_000), Date(5_000), null))
    }

    @Test
    fun `a state the row holds is not written again`(): Unit = runBlocking {
        sut.store { state }
        sut.store { state.copy() }

        verify(dao, times(1)).insert(any())
    }

    @Test
    fun `a changed state replaces the row`(): Unit = runBlocking {
        sut.store { state }
        sut.store { state.copy(totalUnreadCount = 8) }

        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 8
        database.countRows() shouldBeEqualTo 1
    }

    @Test
    fun `a state stored twice in one write is written once`(): Unit = runBlocking {
        factory.store.write {
            sut.store { state }
            sut.store { state }
        }

        verify(dao, times(1)).insert(any())
    }

    @Test
    fun `a state lost with a failed write is written by the next one`(): Unit = runBlocking {
        runCatching {
            factory.store.write {
                sut.store { state }
                error("the write fails")
            }
        }
        dao.select(ME) shouldBeEqualTo null

        sut.store { state }

        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 7
    }

    @Test
    fun `the state is read inside the write`(): Unit = runBlocking {
        var inTransaction: Boolean? = null

        sut.store {
            inTransaction = database.inTransaction()
            state
        }

        inTransaction shouldBeEqualTo true
    }

    @Test
    fun `clearing removes the row, and the same state is stored again after it`(): Unit = runBlocking {
        sut.store { state }

        sut.clear()
        dao.select(ME) shouldBeEqualTo null

        sut.store { state }
        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 7
    }

    @Test
    fun `the repositories of a database store the state and clear it with the rest`(): Unit = runBlocking {
        val repos = RepositoryFacade.create(factory)

        repos.storeCurrentUserState { state }
        database.currentUserStateDao().select(ME)?.blockedUserIds shouldBeEqualTo listOf("john")

        repos.clear()
        database.currentUserStateDao().select(ME) shouldBeEqualTo null
    }

    @Test
    fun `a change of the global state outside a batch is stored in the row`(): Unit = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val globalState = MutableGlobalState(ME)
        val user = MutableStateFlow<User?>(User(ME).copy(pushPreference = state.pushPreference))
        globalState.storeCurrentUserStateIn(RepositoryFacade.create(factory), scope, user)
        globalState.setBlockedUserIds(listOf("john"))

        globalState.storeCurrentUserState()

        val row = awaitRow { it.blockedUserIds == listOf("john") }
        row.pushPreference shouldBeEqualTo PushPreferenceEntity("mentions", Date(6_000))
        scope.cancel()
    }

    @Test
    fun `a push preference of the user that changes is stored in the row`(): Unit = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val globalState = MutableGlobalState(ME)
        val user = MutableStateFlow<User?>(User(ME))
        globalState.storeCurrentUserStateIn(RepositoryFacade.create(factory), scope, user)
        globalState.setBlockedUserIds(listOf("john"))

        user.value = User(ME).copy(pushPreference = state.pushPreference)

        val row = awaitRow { it.pushPreference != null }
        row.pushPreference shouldBeEqualTo PushPreferenceEntity("mentions", Date(6_000))
        row.blockedUserIds shouldBeEqualTo listOf("john")
        scope.cancel()
    }

    @Test
    fun `a user with the same push preference, no user or another user stores nothing`(): Unit = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val globalState = spy(MutableGlobalState(ME))
        val user = MutableStateFlow<User?>(User(ME).copy(pushPreference = state.pushPreference))
        globalState.storeCurrentUserStateIn(RepositoryFacade.create(factory), scope, user)

        user.value = User(ME, name = "New").copy(pushPreference = state.pushPreference)
        user.value = null
        user.value = User("other").copy(pushPreference = PushPreference(PushPreferenceLevel.none, null))

        verify(globalState, never()).storeCurrentUserState()
        scope.cancel()
    }

    private suspend fun awaitRow(matches: (CurrentUserStateEntity) -> Boolean): CurrentUserStateEntity =
        withTimeout(5_000) {
            var row = database.currentUserStateDao().select(ME)
            while (row == null || !matches(row)) {
                delay(10)
                row = database.currentUserStateDao().select(ME)
            }
            row
        }

    private fun channel(cid: String): Channel =
        Channel(type = cid.substringBefore(":"), id = cid.substringAfter(":"))

    private fun ChatDatabase.countRows(): Int =
        query("SELECT COUNT(*) FROM $CURRENT_USER_STATE_ENTITY_TABLE_NAME", null).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private companion object {
        private const val ME = "me"
    }
}
