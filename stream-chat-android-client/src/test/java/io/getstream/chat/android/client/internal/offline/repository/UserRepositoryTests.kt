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

package io.getstream.chat.android.client.internal.offline.repository

import app.cash.turbine.test
import io.getstream.chat.android.DeliveryReceipts
import io.getstream.chat.android.PrivacySettings
import io.getstream.chat.android.ReadReceipts
import io.getstream.chat.android.TypingIndicators
import io.getstream.chat.android.client.internal.offline.randomPrivacySettingsEntity
import io.getstream.chat.android.client.internal.offline.randomUserEntity
import io.getstream.chat.android.client.internal.offline.randomUserMuteEntity
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.WriteRecorder
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.DatabaseUserRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.DeliveryReceiptsEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.PrivacySettingsEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.ReadReceiptsEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.TypingIndicatorsEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserDao
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserDeviceEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserMuteEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.toEntity
import io.getstream.chat.android.client.persistance.repository.UserRepository
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMute
import io.getstream.chat.android.randomPrivacySettings
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class UserRepositoryTests {
    private companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }

    private lateinit var sut: UserRepository

    private lateinit var userDao: UserDao
    private lateinit var store: ChatStore

    @BeforeEach
    fun setup() {
        userDao = mock()
        store = testChatStore()
        sut = DatabaseUserRepository(testCoroutines.scope, store, userDao)
    }

    @Test
    fun `When insert users Should insert to dao`() = runTest {
        val users = listOf(
            randomUser(
                privacySettings = randomPrivacySettings(),
                mutes = List(10) { randomMute() },
            ),
        )

        sut.insertUsers(users)

        val expected = users.map { user ->
            UserEntity(
                id = user.id,
                originalId = user.id,
                name = user.name,
                image = user.image,
                role = user.role,
                createdAt = user.createdAt,
                updatedAt = user.updatedAt,
                lastActive = user.lastActive,
                invisible = user.invisible,
                online = user.online,
                language = user.language,
                devices = user.devices.map { UserDeviceEntity(it.token, it.pushProvider.key, it.providerName) },
                deactivatedAt = user.deactivatedAt,
                privacySettings = PrivacySettingsEntity(
                    typingIndicators = TypingIndicatorsEntity(
                        enabled = user.privacySettings?.typingIndicators?.enabled ?: false,
                    ),
                    readReceipts = ReadReceiptsEntity(
                        enabled = user.privacySettings?.readReceipts?.enabled ?: false,
                    ),
                    deliveryReceipts = DeliveryReceiptsEntity(
                        enabled = user.privacySettings?.deliveryReceipts?.enabled ?: false,
                    ),
                ),
                banned = user.banned,
                mutes = user.mutes.map { mute ->
                    UserMuteEntity(
                        userId = mute.user?.id,
                        targetId = mute.target?.id,
                        createdAt = mute.createdAt,
                        updatedAt = mute.updatedAt,
                        expires = mute.expires,
                    )
                },
                teams = user.teams,
                teamsRole = user.teamsRole,
                extraData = user.extraData,
                avgResponseTime = user.avgResponseTime,
                pushPreference = user.pushPreference?.toEntity(),
            )
        }
        verify(userDao).insertMany(expected)
    }

    @Test
    fun `When insert users If users list is empty Should never insert to dao`() = runTest {
        sut.insertUsers(emptyList())

        verify(userDao, never()).insertMany(any())
    }

    @Test
    fun `When insert users with duplicate ids Should insert each user only once keeping the last`() = runTest {
        val id = randomString()
        val firstCopy = randomUser(id = id, name = "first")
        val lastCopy = firstCopy.copy(name = "last")
        val other = randomUser()

        sut.insertUsers(listOf(firstCopy, other, lastCopy))

        val captor = argumentCaptor<List<UserEntity>>()
        verify(userDao).insertMany(captor.capture())
        captor.firstValue.map(UserEntity::id) shouldBeEqualTo listOf(id, other.id)
        captor.firstValue.first { it.id == id }.name shouldBeEqualTo "last"
    }

    @Test
    fun `When insert current user Should insert entity with me id to dao`() = runTest {
        val user = randomUser(
            privacySettings = randomPrivacySettings(),
            mutes = List(10) { randomMute() },
        )

        sut.insertCurrentUser(user)

        val expected = UserEntity(
            id = "me",
            originalId = user.id,
            name = user.name,
            image = user.image,
            role = user.role,
            createdAt = user.createdAt,
            updatedAt = user.updatedAt,
            lastActive = user.lastActive,
            invisible = user.invisible,
            online = user.online,
            language = user.language,
            devices = user.devices.map { UserDeviceEntity(it.token, it.pushProvider.key, it.providerName) },
            deactivatedAt = user.deactivatedAt,
            privacySettings = PrivacySettingsEntity(
                typingIndicators = TypingIndicatorsEntity(
                    enabled = user.privacySettings?.typingIndicators?.enabled ?: false,
                ),
                readReceipts = ReadReceiptsEntity(
                    enabled = user.privacySettings?.readReceipts?.enabled ?: false,
                ),
                deliveryReceipts = DeliveryReceiptsEntity(
                    enabled = user.privacySettings?.deliveryReceipts?.enabled ?: false,
                ),
            ),
            banned = user.banned,
            mutes = user.mutes.map(Mute::toEntity),
            teams = user.teams,
            teamsRole = user.teamsRole,
            extraData = user.extraData,
            avgResponseTime = user.avgResponseTime,
            pushPreference = user.pushPreference?.toEntity(),
        )
        verify(userDao).insert(expected)
    }

    @Test
    fun `When insert user Should propagate updates to flow`() = runTest {
        val newUser = randomUser()
        val flow = sut.observeLatestUsers()

        sut.insertUser(newUser)

        val userMapFlow = flow.value
        userMapFlow.size shouldBeEqualTo 1
        userMapFlow[newUser.id] shouldBeEqualTo newUser
    }

    @Test
    fun `When insert users Should propagate updates to flow`() = runTest {
        val newUser1 = randomUser()
        val newUser2 = randomUser()
        val flow = sut.observeLatestUsers()

        sut.insertUsers(listOf(newUser1, newUser2))

        val userMapFlow = flow.value
        userMapFlow.size shouldBeEqualTo 2
        userMapFlow[newUser1.id] shouldBeEqualTo newUser1
        userMapFlow[newUser2.id] shouldBeEqualTo newUser2
    }

    @Test
    fun `Given users were inserted When insert a new user Should propagated new value to flow`() =
        runTest {
            val newUser1 = randomUser()
            val newUser2 = randomUser()
            val newUser3 = randomUser()
            var observedTimes = 0

            sut.observeLatestUsers()
                .drop(1) // empty initial value
                .onEach { observedTimes += 1 }
                .test {
                    sut.insertUsers(listOf(newUser1, newUser2))

                    sut.insertUser(newUser3)

                    observedTimes shouldBeEqualTo 2
                    cancelAndConsumeRemainingEvents()
                }
        }

    @Test
    fun `Given users were inserted already When insert a user Shouldn't be propagated value to flow again`() =
        runTest {
            val newUser1 = randomUser()
            val newUser2 = randomUser()
            var observedTimes = 0

            sut.observeLatestUsers()
                .drop(1) // empty initial value
                .onEach { observedTimes += 1 }
                .test {
                    sut.insertUsers(listOf(newUser1, newUser2))

                    sut.insertUser(newUser1)

                    observedTimes shouldBeEqualTo 1
                    cancelAndConsumeRemainingEvents()
                }
        }

    @Test
    fun `Given users were inserted already When insert an updated user Should propagate value to flow`() =
        runTest {
            val newUser1 = randomUser()
            val newUser2 = randomUser()
            val updatedUser1 = newUser1.copy(
                extraData = mutableMapOf(),
                name = "newUserName",
            )
            var observedTimes = 0

            sut.observeLatestUsers()
                .drop(1) // empty initial value
                .onEach { observedTimes += 1 }
                .test {
                    sut.insertUsers(listOf(newUser1, newUser2))

                    sut.insertUser(updatedUser1)

                    observedTimes shouldBeEqualTo 2
                    cancelAndConsumeRemainingEvents()
                }
        }

    @Test
    fun `When selectUser If user in cache Should return from cache without querying dao`() = runTest {
        val user = randomUser(
            privacySettings = randomPrivacySettings(),
            mutes = List(10) { randomMute() },
        )
        sut.insertUser(user)

        val result = sut.selectUser(user.id)

        assertEquals(user, result)
        verify(userDao, never()).select(any<String>())
    }

    @Test
    fun `When selectUser If user not in cache but in dao Should query dao and cache result`() = runTest {
        val userId = randomString()
        val userEntity = randomUserEntity(
            id = userId,
            originalId = userId,
            privacySettings = randomPrivacySettingsEntity(),
            mutes = List(10) { randomUserMuteEntity() },
        )
        whenever(userDao.select(userId)).thenReturn(userEntity)

        val result = sut.selectUser(userId)

        val expected = User(
            id = userEntity.id,
            name = userEntity.name,
            image = userEntity.image,
            role = userEntity.role,
            createdAt = userEntity.createdAt,
            updatedAt = userEntity.updatedAt,
            lastActive = userEntity.lastActive,
            invisible = userEntity.invisible,
            privacySettings = PrivacySettings(
                typingIndicators = TypingIndicators(
                    enabled = userEntity.privacySettings?.typingIndicators?.enabled ?: false,
                ),
                readReceipts = ReadReceipts(
                    enabled = userEntity.privacySettings?.readReceipts?.enabled ?: false,
                ),
                deliveryReceipts = DeliveryReceipts(
                    enabled = userEntity.privacySettings?.deliveryReceipts?.enabled ?: false,
                ),
            ),
            banned = userEntity.banned,
            mutes = userEntity.mutes.map { mute ->
                Mute(
                    user = mute.userId?.let(::User),
                    target = mute.targetId?.let(::User),
                    createdAt = mute.createdAt,
                    updatedAt = mute.updatedAt,
                    expires = mute.expires,
                )
            },
            teams = userEntity.teams,
            teamsRole = userEntity.teamsRole,
            avgResponseTime = userEntity.avgResponseTime,
            pushPreference = null,
            extraData = userEntity.extraData,
        )
        assertEquals(expected, result)
        // Verify it's now in cache - second call should not query dao
        val cachedResult = sut.selectUser(userId)
        assertEquals(expected, cachedResult)
        // Should only query dao once (first call), second call uses cache
        verify(userDao, times(1)).select(userId)
    }

    @Test
    fun `When a write that inserts a user is rolled back Should not cache or publish the user`() = runTest {
        val user = randomUser()

        runCatching {
            store.write {
                sut.insertUser(user)
                error("failed")
            }
        }

        sut.observeLatestUsers().value shouldBeEqualTo emptyMap()
        sut.selectUser(user.id).shouldBeNull()
        verify(userDao).select(user.id)
    }

    @Test
    fun `When a write inserts a user Should publish the user only after the write`() = runTest {
        val user = randomUser()

        store.write {
            sut.insertUser(user)
            sut.observeLatestUsers().value shouldBeEqualTo emptyMap()
        }

        sut.observeLatestUsers().value shouldBeEqualTo mapOf(user.id to user)
    }

    @Test
    fun `When a write inserts the same user twice Should insert to dao once`() = runTest {
        val user = randomUser()

        store.write {
            sut.insertUser(user)
            sut.insertUser(user)
        }

        verify(userDao, times(1)).insertMany(any())
    }

    @Test
    fun `When a write changes a cached user Should select the changed user inside the write`() = runTest {
        val user = randomUser()
        val changed = user.copy(name = "changed")
        sut.insertUser(user)

        store.write {
            sut.insertUser(changed)

            sut.selectUser(user.id) shouldBeEqualTo changed
            sut.selectUsers(listOf(user.id)) shouldBeEqualTo listOf(changed)
        }

        sut.selectUser(user.id) shouldBeEqualTo changed
        verify(userDao, never()).select(any<String>())
    }

    @Test
    fun `When a write that reads a user is rolled back Should not cache the user`() = runTest {
        val id = randomString()
        whenever(userDao.select(id)).thenReturn(randomUserEntity(id = id, originalId = id))

        runCatching {
            store.write {
                sut.selectUser(id)
                error("failed")
            }
        }
        sut.selectUser(id)

        verify(userDao, times(2)).select(id)
    }

    @Test
    fun `When a write reads a user Should cache the user after the write`() = runTest {
        val id = randomString()
        whenever(userDao.select(listOf(id))).thenReturn(listOf(randomUserEntity(id = id, originalId = id)))

        store.write {
            sut.selectUsers(listOf(id))
            sut.selectUsers(listOf(id))
        }
        sut.selectUsers(listOf(id)).map(User::id) shouldBeEqualTo listOf(id)

        verify(userDao, times(1)).select(listOf(id))
    }

    @Test
    fun `When clear Should empty the cache and the published users`() = runTest {
        val user = randomUser()
        sut.insertUser(user)

        sut.clear()

        verify(userDao).deleteAll()
        sut.observeLatestUsers().value shouldBeEqualTo emptyMap()
        sut.selectUser(user.id).shouldBeNull()
    }

    @Test
    fun `When a write clears and then inserts a user Should cache only that user`() = runTest {
        val cleared = randomUser()
        val inserted = randomUser()
        sut.insertUser(cleared)

        store.write {
            sut.clear()
            sut.selectUser(cleared.id).shouldBeNull()
            sut.insertUser(inserted)
        }

        sut.observeLatestUsers().value shouldBeEqualTo mapOf(inserted.id to inserted)
    }

    @Test
    fun `When a write that clears is rolled back Should keep the cache`() = runTest {
        val user = randomUser()
        sut.insertUser(user)

        runCatching {
            store.write {
                sut.clear()
                error("failed")
            }
        }

        sut.selectUser(user.id) shouldBeEqualTo user
        store.write { sut.selectUser(user.id) shouldBeEqualTo user }
    }

    @Test
    fun `When a user changes while it is read Should not cache the user that was read`() = runTest {
        val id = randomString()
        val changed = randomUser(id = id)
        whenever(userDao.select(id)).doSuspendableAnswer {
            sut.insertUser(changed)
            randomUserEntity(id = id, originalId = id)
        }

        sut.selectUser(id)

        sut.selectUser(id) shouldBeEqualTo changed
    }

    @Test
    fun `When a write inserts a user and then clears Should cache nothing`() = runTest {
        val user = randomUser()

        store.write {
            sut.insertUser(user)
            sut.clear()
        }

        sut.observeLatestUsers().value shouldBeEqualTo emptyMap()
    }

    @Test
    fun `When insert a cached user Should not start a write`() = runTest {
        val recorder = WriteRecorder()
        val repository = DatabaseUserRepository(testCoroutines.scope, recorder.store, userDao)
        val user = randomUser()
        repository.insertUser(user)

        repository.insertUser(user)

        recorder.writes shouldBeEqualTo 1
    }

    @Test
    fun `When a write changes a cached user and changes it back Should store the user as it was`() = runTest {
        val user = randomUser()
        sut.insertUser(user)

        store.write {
            sut.insertUser(user.copy(name = "changed"))
            sut.insertUser(user)
        }

        verify(userDao, times(3)).insertMany(any())
        sut.selectUser(user.id) shouldBeEqualTo user
    }

    @Test
    fun `When a write changes a user while it reads the user Should cache the changed user`() = runTest {
        val id = randomString()
        val changed = randomUser(id = id)
        whenever(userDao.select(id)).doSuspendableAnswer {
            sut.insertUser(changed)
            randomUserEntity(id = id, originalId = id)
        }

        store.write { sut.selectUser(id) }

        sut.selectUser(id) shouldBeEqualTo changed
    }

    @Test
    fun `When a user of an earlier write left the cache Should read the user from dao in a later write`() = runTest {
        val repository = DatabaseUserRepository(testCoroutines.scope, store, userDao, cacheSize = 1)
        val first = randomUser()
        repository.insertUser(first)
        repository.insertUser(randomUser())

        store.write { repository.selectUser(first.id) }

        verify(userDao).select(first.id)
    }

    @Test
    fun `When selectUser reads a user from dao Should publish the user`() = runTest {
        val id = randomString()
        whenever(userDao.select(id)).thenReturn(randomUserEntity(id = id, originalId = id))

        val user = sut.selectUser(id)

        sut.observeLatestUsers().value shouldBeEqualTo mapOf(id to user)
    }

    @Test
    fun `When selectUser reads the current user row Should not cache it as the user of its id`() = runTest {
        val id = randomString()
        whenever(userDao.select("me")).thenReturn(randomUserEntity(id = "me", originalId = id))

        sut.selectUser("me")?.id shouldBeEqualTo id
        store.write { sut.selectUser("me") }

        sut.selectUser(id).shouldBeNull()
        verify(userDao).select(id)
    }
}
