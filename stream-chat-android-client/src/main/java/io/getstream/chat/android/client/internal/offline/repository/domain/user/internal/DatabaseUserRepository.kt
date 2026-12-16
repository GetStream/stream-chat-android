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

import androidx.collection.LruCache
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.toModel
import io.getstream.chat.android.client.persistance.repository.UserRepository
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PushProvider
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

internal class DatabaseUserRepository(
    private val scope: CoroutineScope,
    private val store: ChatStore,
    private val userDao: UserDao,
    cacheSize: Int = 1000,
) : UserRepository {
    private val logger by taggedLogger("Chat:UserRepository")

    // The last users read from or stored in the database, at most cacheSize of them.
    private val userCache = LruCache<String, User>(cacheSize)
    private val latestUsersFlow: MutableStateFlow<Map<String, User>> = MutableStateFlow(emptyMap())

    // What the running write stored or read. It moves to the cache when the write commits.
    private val writeUsers = ConcurrentHashMap<String, User>()

    @Volatile
    private var writeCleared = false

    // Counts the commits that changed the cache, so a read that started before one does not cache what it read.
    @Volatile
    private var cacheVersion = 0

    init {
        store.onCommit(::cacheWrite)
        store.onRollback(::dropWrite)
    }

    override fun observeLatestUsers(): StateFlow<Map<String, User>> = latestUsersFlow

    override suspend fun clear() {
        store.write {
            userDao.deleteAll()
            writeUsers.clear()
            writeCleared = true
        }
    }

    /**
     * Insert many users.
     *
     * @param users collection of [User]
     */
    override suspend fun insertUsers(users: Collection<User>) {
        if (users.isEmpty()) return
        // Use associateBy instead of distinctBy to keep the *last* occurrence of each user
        val uniqueUsers = users.associateBy(User::id).values
        if (!store.isInWrite() && uniqueUsers.all { it == userCache[it.id] }) return
        store.write {
            val usersToInsert = uniqueUsers.filter { it != knownUser(it.id, inWrite = true) }
            logger.v { "[insertUsers] inserting ${usersToInsert.size} of ${uniqueUsers.size} users in DB" }
            if (usersToInsert.isEmpty()) return@write
            userDao.insertMany(usersToInsert.map { it.toEntity() })
            usersToInsert.associateByTo(writeUsers, User::id)
        }
    }

    /**
     * Inserts a users.
     *
     * @param user [User]
     */
    override suspend fun insertUser(user: User) {
        insertUsers(listOf(user))
    }

    /**
     * Inserts the current user of the SDK.
     *
     * @param user [User]
     */
    override suspend fun insertCurrentUser(user: User) {
        insertUser(user)
        store.write {
            val userEntity = user.toEntity().copy(id = ME_ID)
            userDao.insert(userEntity)
        }
    }

    /**
     * Selects a user by id.
     *
     * @param userId String.
     */
    override suspend fun selectUser(userId: String): User? {
        val inWrite = store.isInWrite()
        knownUser(userId, inWrite)?.let { return it }
        val version = cacheVersion
        val user = userDao.select(userId)?.let(::toModel) ?: return null
        // The current user's row is stored under another id than the user's, and can differ from the row of that id.
        if (user.id == userId) remember(listOf(user), inWrite, version)
        return user
    }

    override suspend fun selectUsers(ids: List<String>): List<User> {
        val inWrite = store.isInWrite()
        val knownUsers = ids.mapNotNull { knownUser(it, inWrite) }
        val missingUserIds = ids.minus(knownUsers.map(User::id).toSet())
        if (missingUserIds.isEmpty()) return knownUsers
        val version = cacheVersion
        return knownUsers + userDao.select(missingUserIds).map(::toModel).also { remember(it, inWrite, version) }
    }

    /** The user as the caller's reads see it: with the changes of the running write only inside that write. */
    private fun knownUser(id: String, inWrite: Boolean): User? = when {
        !inWrite -> userCache[id]
        writeCleared -> writeUsers[id]
        else -> writeUsers[id] ?: userCache[id]
    }

    private fun remember(users: Collection<User>, inWrite: Boolean, version: Int) {
        if (users.isEmpty()) return
        if (inWrite) {
            users.forEach { writeUsers.putIfAbsent(it.id, it) }
            return
        }
        synchronized(userCache) {
            if (version != cacheVersion) return
            users.forEach { userCache.put(it.id, it) }
        }
        publishCache()
    }

    private fun cacheWrite() {
        if (!writeCleared && writeUsers.isEmpty()) return
        synchronized(userCache) {
            cacheVersion++
            if (writeCleared) userCache.evictAll()
            writeUsers.values.forEach { userCache.put(it.id, it) }
        }
        dropWrite()
        publishCache()
    }

    private fun dropWrite() {
        writeUsers.clear()
        writeCleared = false
    }

    private fun publishCache() {
        scope.launch { latestUsersFlow.value = userCache.snapshot() }
    }

    private fun User.toEntity(): UserEntity =
        UserEntity(
            id = id,
            name = name,
            image = image,
            originalId = id,
            role = role,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastActive = lastActive,
            invisible = invisible,
            privacySettings = privacySettings?.toEntity(),
            banned = banned,
            mutes = mutes.map(Mute::toEntity),
            teams = teams,
            teamsRole = teamsRole,
            avgResponseTime = avgResponseTime,
            pushPreference = pushPreference?.toEntity(),
            extraData = extraData,
            online = online,
            language = language,
            devices = devices.map { UserDeviceEntity(it.token, it.pushProvider.key, it.providerName) },
            deactivatedAt = deactivatedAt,
        )

    private fun toModel(userEntity: UserEntity): User = with(userEntity) {
        User(
            id = this.originalId,
            name = name,
            image = image,
            role = role,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastActive = lastActive,
            invisible = invisible,
            privacySettings = privacySettings?.toModel(),
            banned = banned,
            mutes = mutes.map(UserMuteEntity::toModel),
            teams = teams,
            teamsRole = teamsRole,
            avgResponseTime = avgResponseTime,
            pushPreference = pushPreference?.toModel(),
            extraData = extraData.toMutableMap(),
            online = online,
            language = language,
            devices = devices.map { Device(it.token, PushProvider.fromKey(it.pushProvider), it.providerName) },
            deactivatedAt = deactivatedAt,
        )
    }

    companion object {
        private const val ME_ID = "me"
    }
}
