package com.omaroid.tasky.feature.detail

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.omaroid.tasky.core.data.agenda.FakeAttendeeRepository
import com.omaroid.tasky.core.data.agenda.FakeEventRepository
import com.omaroid.tasky.core.data.agenda.FakeReminderRepository
import com.omaroid.tasky.core.data.agenda.FakeTaskRepository
import com.omaroid.tasky.core.data.photo.FakeLocalPhotoStorage
import com.omaroid.tasky.core.data.session.FakeSessionLocalDataSource
import com.omaroid.tasky.core.domain.util.PatternValidator
import com.omaroid.tasky.core.domain.validation.EmailValidator
import com.omaroid.tasky.core.util.FakeClock
import com.omaroid.tasky.core.util.FakeConnectivityMonitor
import com.omaroid.tasky.core.util.FakeReminderScheduler
import com.omaroid.tasky.core.util.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.hours

/** The agenda hands the shown day to the detail screen. A new event has to end on that day too. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NewEventOnAnotherDayTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private lateinit var applicationScope: CoroutineScope

    @Before
    fun setUp() {
        applicationScope = CoroutineScope(SupervisorJob() + mainDispatcherRule.testDispatcher)
    }

    @After
    fun tearDown() {
        applicationScope.cancel()
    }

    @Test
    fun `a new event opened for another day starts and ends on that day`() =
        runTest(mainDispatcherRule.testDispatcher.scheduler) {
            val zone = TimeZone.currentSystemDefault()
            val shownDay = LocalDate(2026, 5, 9)
            val viewModel = AgendaDetailViewModel(
                savedStateHandle = SavedStateHandle(
                    mapOf(
                        "type" to AgendaDetailType.EVENT,
                        "isEditing" to true,
                        "initialDateEpochDay" to shownDay.toEpochDays().toLong(),
                    ),
                ),
                taskRepository = FakeTaskRepository(),
                reminderRepository = FakeReminderRepository(),
                eventRepository = FakeEventRepository(),
                sessionLocalDataSource = FakeSessionLocalDataSource(),
                attendeeRepository = FakeAttendeeRepository(),
                localPhotoStorage = FakeLocalPhotoStorage(),
                emailValidator = EmailValidator(object : PatternValidator {
                    override fun matches(value: String) = true
                }),
                connectivityMonitor = FakeConnectivityMonitor(online = true),
                reminderScheduler = FakeReminderScheduler(),
                applicationScope = applicationScope,
                clock = FakeClock(LocalDate(2026, 5, 6).atStartOfDayIn(zone) + 9.hours),
            )
            viewModel.state.test {
                val state = awaitItem()
                val event = state.details as AgendaItemDetails.Event
                println("Shown day $shownDay. New event from ${state.dateTime} to ${event.toTime}")
                assertThat(state.dateTime.date).isEqualTo(shownDay)
                assertThat(state.dateTime.time.hour).isEqualTo(9)
                assertThat(event.toTime.time.hour).isEqualTo(10)
                assertThat(event.toTime.date).isEqualTo(shownDay)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
