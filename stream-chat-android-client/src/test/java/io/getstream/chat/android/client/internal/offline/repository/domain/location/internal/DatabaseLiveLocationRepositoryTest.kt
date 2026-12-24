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

package io.getstream.chat.android.client.internal.offline.repository.domain.location.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.followLiveLocations
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.noop.NoOpRepositoryFactory
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.User
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class DatabaseLiveLocationRepositoryTest {

    private lateinit var database: ChatDatabase
    private lateinit var dao: LiveLocationDao
    private lateinit var factory: DatabaseRepositoryFactory
    private lateinit var sut: DatabaseLiveLocationRepository
    private val reported = mutableListOf<List<Location>>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob() + CoroutineExceptionHandler { _, _ -> })

    private val location1 = Location(
        cid = "messaging:a",
        messageId = "m1",
        userId = ME,
        endAt = Date(NOW + 1_000),
        latitude = 1.5,
        longitude = 2.5,
        deviceId = "device",
        createdAt = Date(100),
        updatedAt = Date(200),
    )
    private val location2 = location1.copy(messageId = "m2", userId = "jane", endAt = Date(NOW + 2_000))

    @Before
    fun setUp() {
        database = createRoomDB(checkWrites = true)
        dao = spy(database.liveLocationDao())
        factory = newFactory()
        sut = DatabaseLiveLocationRepository(factory.store, dao)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `every value of a live location is stored in its row`(): Unit = runBlocking {
        sut.update { listOf(location1) }

        dao.selectAll() shouldBeEqualTo listOf(
            LiveLocationEntity(
                messageId = "m1",
                cid = "messaging:a",
                userId = ME,
                endAt = Date(NOW + 1_000),
                latitude = 1.5,
                longitude = 2.5,
                deviceId = "device",
                createdAt = Date(100),
                updatedAt = Date(200),
            ),
        )
    }

    @Test
    fun `a change is applied to the stored live locations, read in the order of their message ids`(): Unit =
        runBlocking {
            sut.update { listOf(location2, location1) }
            val restarted = DatabaseLiveLocationRepository(newFactory().store, database.liveLocationDao())
            restarted.onChanged { reported += it }

            restarted.update { it + location1.copy(messageId = "m0") }

            reported shouldBeEqualTo listOf(listOf(location1, location2, location1.copy(messageId = "m0")))
        }

    @Test
    fun `a live location left out by a change is removed from the table`(): Unit = runBlocking {
        sut.update { listOf(location1, location2) }

        sut.update { it - location1 }

        dao.selectAll().map(LiveLocationEntity::messageId) shouldBeEqualTo listOf("m2")
    }

    @Test
    fun `the live locations are reported once they are read and after every change of them`(): Unit = runBlocking {
        sut.onChanged { reported += it }

        sut.update { it }
        sut.update { listOf(location1) }
        sut.update { listOf(location1.copy(latitude = 9.0)) }

        reported shouldBeEqualTo listOf(emptyList(), listOf(location1), listOf(location1.copy(latitude = 9.0)))
    }

    @Test
    fun `a change that leaves the live locations as they are is not reported or written`(): Unit = runBlocking {
        sut.update { listOf(location1) }
        sut.onChanged { reported += it }
        reported.clear()
        clearInvocations(dao)

        sut.update { it.toList() }

        reported shouldBeEqualTo emptyList()
        verify(dao, never()).deleteAll()
        verify(dao, never()).insert(any())
    }

    @Test
    fun `a listener set after the live locations were read is called with them at once`(): Unit = runBlocking {
        sut.update { listOf(location1) }

        sut.onChanged { reported += it }

        reported shouldBeEqualTo listOf(listOf(location1))
    }

    @Test
    fun `the changes of one write are reported once, when it is stored`(): Unit = runBlocking {
        sut.onChanged { reported += it }

        factory.store.write {
            sut.update { listOf(location1) }
            sut.update { it + location2 }
            reported shouldBeEqualTo emptyList()
        }

        reported shouldBeEqualTo listOf(listOf(location1, location2))
    }

    @Test
    fun `the changes of a write that fails are not reported and the next change starts from what is stored`(): Unit =
        runBlocking {
            sut.update { listOf(location1) }
            sut.onChanged { reported += it }
            reported.clear()

            runCatching {
                factory.store.write {
                    sut.update { it + location2 }
                    error("the write fails")
                }
            }
            sut.update { it + location1.copy(messageId = "m3") }

            reported shouldBeEqualTo listOf(listOf(location1, location1.copy(messageId = "m3")))
            dao.selectAll().map(LiveLocationEntity::messageId) shouldBeEqualTo listOf("m1", "m3")
        }

    @Test
    fun `clearing the repositories removes the live locations and reports none`(): Unit = runBlocking {
        val repos = RepositoryFacade.create(factory)
        repos.updateLiveLocations { listOf(location1) }
        repos.onLiveLocationsChanged { reported += it }
        reported.clear()

        repos.write { repos.clear() }

        reported shouldBeEqualTo listOf(emptyList())
        database.liveLocationDao().selectAll() shouldBeEqualTo emptyList()
    }

    @Test
    fun `the global state shows the stored live locations that have not ended and removes the others`(): Unit =
        runBlocking {
            val ended = location2.copy(endAt = Date(NOW))
            RepositoryFacade.create(factory).updateLiveLocations { listOf(location1, ended) }
            val globalState = MutableGlobalState(ME, now = { NOW })

            globalState.followLiveLocations(RepositoryFacade.create(newFactory()), scope)

            await { globalState.activeLiveLocations.value == listOf(location1) }
            await { database.liveLocationDao().selectAll().map(LiveLocationEntity::messageId) == listOf("m1") }
            globalState.currentUserActiveLiveLocations.value shouldBeEqualTo listOf(location1)
        }

    @Test
    fun `a live location added to the global state is stored and shown`(): Unit = runBlocking {
        val globalState = MutableGlobalState(ME, now = { NOW })
        globalState.followLiveLocations(RepositoryFacade.create(factory), scope)

        globalState.addLiveLocations(listOf(location2, location1))

        await { globalState.activeLiveLocations.value == listOf(location1, location2) }
        database.liveLocationDao().selectAll().map(LiveLocationEntity::messageId) shouldBeEqualTo listOf("m1", "m2")
    }

    @Test
    fun `a live location ended in the global state is removed from the table by the call that ends it`(): Unit =
        runBlocking {
            val globalState = MutableGlobalState(ME, now = { NOW })
            globalState.followLiveLocations(RepositoryFacade.create(factory), scope)
            globalState.addLiveLocations(listOf(location1, location2))

            val ended = globalState.endLiveLocation(location1)
            val endedAgain = globalState.endLiveLocation(location1)

            ended shouldBeEqualTo true
            endedAgain shouldBeEqualTo false
            database.liveLocationDao().selectAll().map(LiveLocationEntity::messageId) shouldBeEqualTo listOf("m2")
            globalState.activeLiveLocations.value shouldBeEqualTo listOf(location2)
        }

    @Test
    fun `changes made through the global state are stored in the order they were made`(): Unit = runBlocking {
        val globalState = MutableGlobalState(ME, now = { NOW })
        globalState.followLiveLocations(RepositoryFacade.create(NoOpRepositoryFactory), scope)

        repeat(200) { index -> globalState.addLiveLocation(location1.copy(latitude = index.toDouble())) }

        await { globalState.activeLiveLocations.value == listOf(location1.copy(latitude = 199.0)) }
    }

    @Test
    fun `repositories without a database keep the live locations in memory and report their changes`(): Unit =
        runBlocking {
            val repos = RepositoryFacade.create(NoOpRepositoryFactory)
            repos.onLiveLocationsChanged { reported += it }

            repos.updateLiveLocations { it }
            repos.updateLiveLocations { it + location1 }
            repos.updateLiveLocations { it.toList() }
            repos.clear()

            reported shouldBeEqualTo listOf(emptyList(), listOf(location1), emptyList())
        }

    private suspend fun await(condition: suspend () -> Boolean) {
        withTimeout(5_000) { while (!condition()) delay(10) }
    }

    private fun newFactory() =
        DatabaseRepositoryFactory(database, User(ME), CoroutineScope(Dispatchers.Unconfined), emptySet())

    private companion object {
        private const val ME = "me"
        private const val NOW = 10_000L
    }
}
