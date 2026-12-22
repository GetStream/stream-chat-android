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
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.followCurrentUserState
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.noop.NoOpRepositoryFactory
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.User
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
    private val reported = mutableListOf<CurrentUserState>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob() + CoroutineExceptionHandler { _, _ -> })
    private val user = MutableStateFlow<User?>(User(ME))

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
        factory = newFactory()
        sut = DatabaseCurrentUserStateRepository(factory.store, dao, ME)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `every value is stored in the row of the user`(): Unit = runBlocking {
        sut.update { state }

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

        sut.update { state.copy(channelMutes = state.channelMutes + withoutChannel) }

        dao.select(ME)?.channelMutes shouldBeEqualTo
            listOf(ChannelMuteEntity("messaging:a", Date(4_000), Date(5_000), null))
    }

    @Test
    fun `a change is applied to the state stored before`(): Unit = runBlocking {
        sut.update { state }

        sut.update { it.copy(totalUnreadCount = it.totalUnreadCount + 1) }

        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 8
        dao.select(ME)?.blockedUserIds shouldBeEqualTo listOf("john")
        database.countRows() shouldBeEqualTo 1
    }

    @Test
    fun `a change that leaves the state as it is writes nothing`(): Unit = runBlocking {
        sut.update { state }
        sut.update { it.copy() }

        verify(dao, times(1)).insert(any())
    }

    @Test
    fun `a second change in one write is applied to the first`(): Unit = runBlocking {
        sut.update { state }

        factory.store.write {
            sut.update { it.copy(totalUnreadCount = it.totalUnreadCount + 1) }
            sut.update { it.copy(totalUnreadCount = it.totalUnreadCount + 1) }
        }

        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 9
    }

    @Test
    fun `a change is reported when its write commits, not before`(): Unit = runBlocking {
        sut.onChanged { reported += it }

        factory.store.write {
            sut.update { state }
            reported shouldBeEqualTo emptyList()
        }

        reported shouldBeEqualTo listOf(state)
    }

    @Test
    fun `a change lost with a failed write is not reported, and the next one applies to what is stored`(): Unit =
        runBlocking {
            sut.update { state }
            sut.onChanged { reported += it }
            reported.clear()

            runCatching {
                factory.store.write {
                    sut.update { it.copy(totalUnreadCount = 100) }
                    error("the write fails")
                }
            }
            sut.update { it.copy(totalUnreadCount = it.totalUnreadCount + 1) }

            reported shouldBeEqualTo listOf(state.copy(totalUnreadCount = 8))
            dao.select(ME)?.totalUnreadCount shouldBeEqualTo 8
        }

    @Test
    fun `a change that leaves the state as it is is not reported`(): Unit = runBlocking {
        sut.update { state }
        sut.onChanged { reported += it }
        reported.clear()

        sut.update { it.copy() }

        reported shouldBeEqualTo emptyList()
    }

    @Test
    fun `the stored state is reported when it is first read`(): Unit = runBlocking {
        sut.update { state }
        val reopened = DatabaseCurrentUserStateRepository(factory.store, dao, ME)
        reopened.onChanged { reported += it }

        reopened.update { it }

        reported.single().totalUnreadCount shouldBeEqualTo 7
        reported.single().blockedUserIds shouldBeEqualTo listOf("john")
        verify(dao, times(1)).insert(any())
    }

    @Test
    fun `a user with no row is reported with no values`(): Unit = runBlocking {
        sut.onChanged { reported += it }

        sut.update { it }

        reported shouldBeEqualTo listOf(CurrentUserState())
        dao.select(ME) shouldBeEqualTo null
    }

    @Test
    fun `a listener set after the state is known gets it at once`(): Unit = runBlocking {
        sut.update { state }

        sut.onChanged { reported += it }

        reported shouldBeEqualTo listOf(state)
    }

    @Test
    fun `a state read back holds the ids of the muted users and channels`(): Unit = runBlocking {
        sut.update { state }
        val reopened = DatabaseCurrentUserStateRepository(factory.store, dao, ME)
        reopened.onChanged { reported += it }

        reopened.update { it }

        val read = reported.single()
        read.mutes shouldBeEqualTo listOf(Mute(User("me"), User("jane"), Date(1_000), Date(2_000), Date(3_000)))
        read.channelMutes.map { it.channel?.cid } shouldBeEqualTo listOf("messaging:a")
        read.channelMutes.map { it.createdAt } shouldBeEqualTo listOf(Date(4_000))
        read.pushPreference shouldBeEqualTo PushPreference(PushPreferenceLevel.mentions, Date(6_000))
    }

    @Test
    fun `clearing removes the row and reports no values`(): Unit = runBlocking {
        sut.update { state }
        sut.onChanged { reported += it }
        reported.clear()

        sut.clear()

        dao.select(ME) shouldBeEqualTo null
        reported shouldBeEqualTo listOf(CurrentUserState())
    }

    @Test
    fun `the same state is stored again after clearing`(): Unit = runBlocking {
        sut.update { state }
        sut.clear()

        sut.update { state }

        dao.select(ME)?.totalUnreadCount shouldBeEqualTo 7
    }

    @Test
    fun `the repositories of a database fill in the stored users of a state read back`(): Unit = runBlocking {
        val jane = User(id = "jane", name = "Jane")
        RepositoryFacade.create(factory).run {
            write { insertUsers(listOf(jane)) }
            updateCurrentUserState { state }
        }
        val reopened = newFactory()
        val repos = RepositoryFacade.create(reopened)
        repos.onCurrentUserStateChanged { reported += it }

        repos.updateCurrentUserState()

        val read = reported.single()
        read.mutes.single().target?.name shouldBeEqualTo "Jane"
        read.mutes.single().user shouldBeEqualTo User("me")
        read.channelMutes.single().channel shouldBeEqualTo Channel(type = "messaging", id = "a")
    }

    @Test
    fun `the repositories of a database clear the state with the rest`(): Unit = runBlocking {
        val repos = RepositoryFacade.create(factory)
        repos.updateCurrentUserState { state }

        repos.clear()

        database.currentUserStateDao().select(ME) shouldBeEqualTo null
    }

    @Test
    fun `the global state shows what is stored and follows the changes made through it`(): Unit = runBlocking {
        RepositoryFacade.create(factory).updateCurrentUserState { state }
        val globalState = MutableGlobalState(ME)

        globalState.followCurrentUserState(RepositoryFacade.create(newFactory()), scope, user)
        await { globalState.totalUnreadCount.value == 7 }

        globalState.updateCurrentUserState { it.copy(blockedUserIds = it.blockedUserIds + "paul") }

        await { globalState.blockedUserIds.value == listOf("john", "paul") }
        database.currentUserStateDao().select(ME)?.blockedUserIds shouldBeEqualTo listOf("john", "paul")
    }

    @Test
    fun `changes made through the global state are stored in the order they were made`(): Unit = runBlocking {
        val globalState = MutableGlobalState(ME)
        globalState.followCurrentUserState(RepositoryFacade.create(NoOpRepositoryFactory), scope, user)

        repeat(200) { index ->
            globalState.updateCurrentUserState { it.copy(blockedUserIds = it.blockedUserIds + "$index") }
        }

        await { globalState.blockedUserIds.value.size == 200 }
        globalState.blockedUserIds.value shouldBeEqualTo List(200) { "$it" }
    }

    @Test
    fun `a block run in the order of the changes sees the ones before it and holds back the ones after`(): Unit =
        runBlocking {
            val globalState = MutableGlobalState(ME)
            globalState.followCurrentUserState(RepositoryFacade.create(factory), scope, user)
            repeat(50) { i -> globalState.updateCurrentUserState { it.copy(totalUnreadCount = i + 1) } }
            var seen = -1
            var seenAtEnd = -1

            globalState.inCurrentUserStateOrder {
                seen = globalState.totalUnreadCount.value
                globalState.updateCurrentUserState { it.copy(totalUnreadCount = 99) }
                delay(50)
                seenAtEnd = globalState.totalUnreadCount.value
            }

            seen shouldBeEqualTo 50
            seenAtEnd shouldBeEqualTo 50
            await { globalState.totalUnreadCount.value == 99 }
        }

    @Test
    fun `a block that fails in the order of the changes does not stop the ones made after it`(): Unit = runBlocking {
        val globalState = MutableGlobalState(ME)
        globalState.followCurrentUserState(RepositoryFacade.create(factory), scope, user)

        runCatching { globalState.inCurrentUserStateOrder { error("The block failed") } }
        globalState.updateCurrentUserState { it.copy(totalUnreadCount = 5) }

        await { globalState.totalUnreadCount.value == 5 }
    }

    @Test
    fun `a change that fails does not stop the ones made after it`(): Unit = runBlocking {
        val globalState = MutableGlobalState(ME)
        globalState.followCurrentUserState(RepositoryFacade.create(NoOpRepositoryFactory), scope, user)

        globalState.updateCurrentUserState { error("the change fails") }
        globalState.updateCurrentUserState { it.copy(totalUnreadCount = 7) }

        await { globalState.totalUnreadCount.value == 7 }
    }

    @Test
    fun `a push preference of the user that changes is stored, with the other values kept`(): Unit = runBlocking {
        RepositoryFacade.create(factory).updateCurrentUserState { state.copy(pushPreference = null) }
        val globalState = MutableGlobalState(ME)
        globalState.followCurrentUserState(RepositoryFacade.create(newFactory()), scope, user)

        user.value = User(ME).copy(pushPreference = state.pushPreference)

        await { database.currentUserStateDao().select(ME)?.pushPreference != null }
        val row = database.currentUserStateDao().select(ME)
        row?.pushPreference shouldBeEqualTo PushPreferenceEntity("mentions", Date(6_000))
        row?.blockedUserIds shouldBeEqualTo listOf("john")
    }

    @Test
    fun `a ban of the user that changes is stored, with the other values kept`(): Unit = runBlocking {
        RepositoryFacade.create(factory).updateCurrentUserState { state.copy(banned = false) }
        val globalState = MutableGlobalState(ME)
        globalState.followCurrentUserState(RepositoryFacade.create(newFactory()), scope, user)
        await { globalState.totalUnreadCount.value == 7 }

        user.value = User(ME, banned = true)

        await { globalState.banned.value }
        val row = database.currentUserStateDao().select(ME)
        row?.banned shouldBeEqualTo true
        row?.blockedUserIds shouldBeEqualTo listOf("john")
    }

    @Test
    fun `a user with the same push preference, no user or another user changes nothing`(): Unit = runBlocking {
        val unconfined = CoroutineScope(Dispatchers.Unconfined + Job())
        val globalState = spy(MutableGlobalState(ME))
        user.value = User(ME).copy(pushPreference = state.pushPreference)
        globalState.followCurrentUserState(RepositoryFacade.create(NoOpRepositoryFactory), unconfined, user)

        user.value = User(ME, name = "New").copy(pushPreference = state.pushPreference)
        user.value = null
        user.value = User("other", banned = true).copy(pushPreference = PushPreference(PushPreferenceLevel.none, null))

        verify(globalState, never()).updateCurrentUserState(any())
        unconfined.cancel()
    }

    private suspend fun await(condition: suspend () -> Boolean) {
        withTimeout(5_000) { while (!condition()) delay(10) }
    }

    @Test
    fun `repositories without a database keep the state in memory and report its changes`(): Unit = runBlocking {
        val repos = RepositoryFacade.create(NoOpRepositoryFactory)
        repos.onCurrentUserStateChanged { reported += it }

        repos.updateCurrentUserState()
        repos.updateCurrentUserState { it.copy(totalUnreadCount = 7) }
        repos.updateCurrentUserState { it.copy(totalUnreadCount = 7) }
        repos.clear()

        reported shouldBeEqualTo listOf(CurrentUserState(), CurrentUserState(totalUnreadCount = 7), CurrentUserState())
    }

    private suspend fun CurrentUserStateRepository.update(change: suspend (CurrentUserState) -> CurrentUserState) {
        update(complete = { it }, change = change)
    }

    private fun newFactory() =
        DatabaseRepositoryFactory(database, User(ME), CoroutineScope(Dispatchers.Unconfined), emptySet())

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
