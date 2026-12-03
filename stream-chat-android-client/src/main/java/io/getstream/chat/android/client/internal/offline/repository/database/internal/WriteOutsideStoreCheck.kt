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

package io.getstream.chat.android.client.internal.offline.repository.database.internal

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteStatement
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fails a statement that changes the stored data while no store write is running.
 *
 * It tells only whether some write is running, so a change made next to another coroutine's write passes.
 */
internal class WriteOutsideStoreCheck {

    private val runningWrites = AtomicInteger()

    suspend fun <T> duringWrite(block: suspend () -> T): T {
        runningWrites.incrementAndGet()
        try {
            return block()
        } finally {
            runningWrites.decrementAndGet()
        }
    }

    /** The databases opened by the returned factory run their statements through this check. */
    fun wrap(factory: SupportSQLiteOpenHelper.Factory) = SupportSQLiteOpenHelper.Factory { configuration ->
        CheckedOpenHelper(factory.create(configuration))
    }

    private fun check(sql: String) {
        check(runningWrites.get() > 0 || !changesStoredData(sql)) {
            "The database was changed outside a ChatStore write: $sql"
        }
    }

    private fun changesStoredData(sql: String): Boolean =
        CHANGING_STATEMENTS.any { sql.trimStart().startsWith(it, ignoreCase = true) } &&
            !sql.contains(ROOM_TABLE_PREFIX, ignoreCase = true)

    private inner class CheckedOpenHelper(
        private val delegate: SupportSQLiteOpenHelper,
    ) : SupportSQLiteOpenHelper by delegate {

        override val writableDatabase: SupportSQLiteDatabase
            get() = CheckedDatabase(delegate.writableDatabase)

        override val readableDatabase: SupportSQLiteDatabase
            get() = CheckedDatabase(delegate.readableDatabase)
    }

    private inner class CheckedDatabase(
        private val delegate: SupportSQLiteDatabase,
    ) : SupportSQLiteDatabase by delegate {

        override fun compileStatement(sql: String): SupportSQLiteStatement {
            check(sql)
            return delegate.compileStatement(sql)
        }

        override fun execSQL(sql: String) {
            check(sql)
            delegate.execSQL(sql)
        }

        override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
            check(sql)
            delegate.execSQL(sql, bindArgs)
        }
    }

    private companion object {
        private val CHANGING_STATEMENTS = listOf("INSERT", "UPDATE", "DELETE", "REPLACE")

        /** Room changes its own tables when it opens the database and when it tracks the changed tables. */
        private const val ROOM_TABLE_PREFIX = "room_"
    }
}
