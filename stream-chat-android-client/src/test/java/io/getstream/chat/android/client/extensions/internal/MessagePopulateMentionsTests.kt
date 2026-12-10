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

package io.getstream.chat.android.client.extensions.internal

import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import org.amshove.kluent.shouldBe
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

internal class MessagePopulateMentionsTests {

    @Test
    fun `populateMentions should add mentioned users from text`() {
        // given
        val user1 = randomUser(id = "user1", name = "John")
        val user2 = randomUser(id = "user2", name = "Jane")
        val channel = randomChannel(
            id = "channel1",
            members = listOf(
                randomMember(user = user1),
                randomMember(user = user2),
            ),
        )
        val message = randomMessage(
            id = "message1",
            text = "Hello @john and @jane",
            mentionedUsers = emptyList(),
        )

        // when
        val result = message.populateMentions(channel)

        // then
        result.mentionedUsersIds shouldBeEqualTo listOf("user1", "user2")
    }

    @Test
    fun `populateMentions should preserve existing mentions`() {
        // given
        val user1 = randomUser(id = "user1", name = "John")
        val user2 = randomUser(id = "user2", name = "Jane")
        val channel = randomChannel(
            id = "channel1",
            members = listOf(
                randomMember(user = user1),
                randomMember(user = user2),
            ),
        )
        val message = randomMessage(
            id = "message1",
            text = "Hello @john",
            mentionedUsers = listOf(user2),
        )

        // when
        val result = message.populateMentions(channel)

        // then
        result.mentionedUsersIds.toSet() shouldBeEqualTo listOf("user1", "user2").toSet()
    }

    @Test
    fun `populateMentions should return same message when no mentions in text`() {
        // given
        val channel = randomChannel(id = "channel1", members = emptyList())
        val message = randomMessage(
            id = "message1",
            text = "Hello there",
            mentionedUsers = emptyList(),
        )

        // when
        val result = message.populateMentions(channel)

        // then
        result shouldBe message
    }

    @ParameterizedTest
    @MethodSource("mentionedNameArguments")
    fun `populateMentions should add a member whose name ends the mention`(name: String, text: String) {
        populateMentions(text = text, member = randomUser(id = "member", name = name)) shouldBeEqualTo listOf("member")
    }

    @ParameterizedTest
    @MethodSource("longerWordArguments")
    fun `populateMentions should not add a member whose name is only the start of a longer word`(text: String) {
        populateMentions(text = text, member = randomUser(id = "member", name = "Sam")) shouldBeEqualTo emptyList()
    }

    @ParameterizedTest
    @MethodSource("longerNonAsciiWordArguments")
    fun `populateMentions should still add a member whose name is the start of a longer non-ASCII word`(
        name: String,
        text: String,
    ) {
        populateMentions(text = text, member = randomUser(id = "member", name = name)) shouldBeEqualTo listOf("member")
    }

    @ParameterizedTest
    @MethodSource("blankNameArguments")
    fun `populateMentions should not add a member with a blank name`(name: String) {
        populateMentions(text = "mail me at x@y.com, see you @  8", member = randomUser(id = "member", name = name))
            .shouldBeEqualTo(emptyList())
    }

    @Test
    fun `populateMentions should find the name after an earlier longer word`() {
        populateMentions(text = "@samantha and @sam", member = randomUser(id = "member", name = "Sam"))
            .shouldBeEqualTo(listOf("member"))
    }

    @Test
    fun `populateMentions should not add the author of the message`() {
        // given
        val author = randomUser(id = "author", name = "Sam")
        val channel = randomChannel(members = listOf(randomMember(user = author)))
        val message = randomMessage(text = "my handle is @sam", user = author, mentionedUsers = emptyList())

        // when
        val result = message.populateMentions(channel)

        // then
        result.mentionedUsersIds shouldBeEqualTo emptyList()
    }

    @Test
    fun `populateMentions should keep the author when the author is already mentioned`() {
        // given
        val author = randomUser(id = "author", name = "Sam")
        val channel = randomChannel(members = listOf(randomMember(user = author)))
        val message = randomMessage(text = "note to self @sam", user = author, mentionedUsers = listOf(author))

        // when
        val result = message.populateMentions(channel)

        // then
        result.mentionedUsersIds shouldBeEqualTo listOf("author")
    }

    private fun populateMentions(text: String, member: User): List<String> {
        val channel = randomChannel(members = listOf(randomMember(user = member)))
        val message = randomMessage(text = text, user = randomUser(id = "author"), mentionedUsers = emptyList())
        return message.populateMentions(channel).mentionedUsersIds
    }

    companion object {

        @JvmStatic
        fun mentionedNameArguments(): List<Arguments> = listOf(
            Arguments.of("Sam", "@sam"),
            Arguments.of("Sam", "hey @sam, how are you"),
            Arguments.of("Sam", "thanks @sam."),
            Arguments.of("Sam", "@Sam!"),
            Arguments.of("Sam", "@SAM\nsee you"),
            Arguments.of("Sam", "(@sam)"),
            Arguments.of("Sam", "@sam-fit"),
            Arguments.of("Alex Smith", "@alex smith is here"),
            Arguments.of("a.b", "@a.b"),
            Arguments.of("太郎", "@太郎さん"),
            Arguments.of("민수", "@민수님 안녕"),
            Arguments.of("Иван", "спасибо @ивану"),
        )

        @JvmStatic
        fun longerNonAsciiWordArguments(): List<Arguments> = listOf(
            Arguments.of("Jos", "@josé"),
            Arguments.of("Иван", "@иванов"),
        )

        @JvmStatic
        fun longerWordArguments(): List<Arguments> = listOf(
            Arguments.of("my insta is @sam_fit"),
            Arguments.of("@samantha"),
            Arguments.of("@sam2"),
            Arguments.of("@SAMANTHA"),
        )

        @JvmStatic
        fun blankNameArguments(): List<Arguments> = listOf(
            Arguments.of(""),
            Arguments.of("  "),
        )
    }
}
