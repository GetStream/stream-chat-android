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

package io.getstream.chat.android.compose.ui.messages.composer.schedule

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@RunWith(AndroidJUnit4::class)
// The default 320x470dp screen clips the first week of the month out of the date picker's touch area.
@Config(sdk = [33], qualifiers = "w411dp-h891dp")
internal class ScheduleMessagePickersTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `confirming the date picker keeps the date`() {
        val now = date(2026, Calendar.JUNE, 15, 9, 0)
        val date = date(2026, Calendar.JUNE, 16, 10, 15)
        var picked: Date? = null
        setDatePicker(now = now, date = date, maxDate = daysAfter(date, 30), onDatePicked = { picked = it })

        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(date, picked)
    }

    @Test
    fun `picking today mid-month moves the date to it and keeps the time`() {
        assertPickingDay(
            now = date(2026, Calendar.JUNE, 15, 9, 0),
            date = date(2026, Calendar.JUNE, 18, 10, 15),
            expected = date(2026, Calendar.JUNE, 15, 10, 15),
        )
    }

    @Test
    fun `picking today on the first of the month moves the date to it`() {
        assertPickingDay(
            now = date(2026, Calendar.DECEMBER, 1, 9, 0),
            date = date(2026, Calendar.DECEMBER, 2, 10, 15),
            expected = date(2026, Calendar.DECEMBER, 1, 10, 15),
        )
    }

    @Test
    fun `picking today in the month before the date moves the date to it`() {
        assertPickingDay(
            now = date(2026, Calendar.NOVEMBER, 30, 9, 0),
            date = date(2026, Calendar.DECEMBER, 1, 10, 15),
            expected = date(2026, Calendar.NOVEMBER, 30, 10, 15),
            previousMonth = true,
        )
    }

    @Test
    fun `picking today in the year before the date moves the date to it`() {
        assertPickingDay(
            now = date(2026, Calendar.DECEMBER, 31, 9, 0),
            date = date(2027, Calendar.JANUARY, 1, 10, 15),
            expected = date(2026, Calendar.DECEMBER, 31, 10, 15),
            previousMonth = true,
        )
    }

    @Test
    fun `picking a later day moves the date to it`() {
        assertPickingDay(
            now = date(2026, Calendar.JUNE, 15, 9, 0),
            date = date(2026, Calendar.JUNE, 16, 10, 15),
            expected = date(2026, Calendar.JUNE, 30, 10, 15),
        )
    }

    @Test
    fun `a day before today can't be picked`() {
        val now = date(2026, Calendar.JUNE, 15, 9, 0)
        val date = date(2026, Calendar.JUNE, 16, 10, 15)
        setDatePicker(now = now, date = date, maxDate = daysAfter(date, 30), onDatePicked = {})

        day(now).assertIsEnabled()
        day(daysAfter(now, -1)).assertIsNotEnabled()
    }

    @Test
    fun `a day after the last schedulable date can't be picked`() {
        val now = date(2026, Calendar.JUNE, 15, 9, 0)
        val date = date(2026, Calendar.JUNE, 16, 10, 15)
        setDatePicker(now = now, date = date, maxDate = date, onDatePicked = {})

        day(date).assertIsEnabled()
        day(daysAfter(date, 1)).assertIsNotEnabled()
    }

    @Test
    fun `cancelling the date picker dismisses it without a date`() {
        val now = date(2026, Calendar.JUNE, 15, 9, 0)
        val date = date(2026, Calendar.JUNE, 16, 10, 15)
        var picked: Date? = null
        var dismissed = false
        setDatePicker(
            now = now,
            date = date,
            maxDate = daysAfter(date, 30),
            onDatePicked = { picked = it },
            onDismiss = { dismissed = true },
        )

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertNull(picked)
        assertTrue(dismissed)
    }

    @Test
    fun `confirming the time picker keeps the time`() {
        var picked: Date? = null
        setTimePicker(onTimePicked = { picked = it })

        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(timePickerDate, picked)
    }

    @Test
    fun `typing a time moves the date to it on the same day`() {
        var picked: Date? = null
        setTimePicker(onTimePicked = { picked = it })

        val fields = composeTestRule.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("11")
        fields[1].performTextReplacement("45")
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(date(2026, Calendar.JUNE, 16, 11, 45), picked)
    }

    @Test
    fun `cancelling the time picker dismisses it without a time`() {
        var picked: Date? = null
        var dismissed = false
        setTimePicker(onTimePicked = { picked = it }, onDismiss = { dismissed = true })

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertNull(picked)
        assertTrue(dismissed)
    }

    private val timePickerDate = date(2026, Calendar.JUNE, 16, 10, 15)

    /** Opens the date picker on [date], picks the day of [expected], in the previous month if asked, and checks it. */
    private fun assertPickingDay(now: Date, date: Date, expected: Date, previousMonth: Boolean = false) {
        var picked: Date? = null
        setDatePicker(now = now, date = date, maxDate = daysAfter(date, 30), onDatePicked = { picked = it })

        if (previousMonth) {
            composeTestRule.onNodeWithContentDescription("Change to previous month").performClick()
        }
        day(expected).performClick()
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(expected, picked)
    }

    private fun setDatePicker(
        now: Date,
        date: Date,
        maxDate: Date,
        onDatePicked: (Date) -> Unit,
        onDismiss: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            ChatTheme {
                ScheduleMessageDatePicker(
                    date = date,
                    maxDate = maxDate,
                    onDatePicked = onDatePicked,
                    onDismiss = onDismiss,
                    now = now,
                )
            }
        }
    }

    private fun setTimePicker(onTimePicked: (Date) -> Unit, onDismiss: () -> Unit = {}) {
        composeTestRule.setContent {
            ChatTheme {
                ScheduleMessageTimePicker(date = timePickerDate, onTimePicked = onTimePicked, onDismiss = onDismiss)
            }
        }
    }

    /** The day cell of [date] in the month the date picker shows. */
    private fun day(date: Date) = composeTestRule.onNode(hasText(dayLabel(date), substring = true))

    private fun date(year: Int, month: Int, day: Int, hour: Int, minute: Int): Date =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute)
        }.time

    private fun daysAfter(date: Date, days: Int): Date =
        Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_YEAR, days)
        }.time

    /** The date as the Material date picker describes a day, like "November 13, 2026". */
    private fun dayLabel(date: Date): String = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(date)
}
