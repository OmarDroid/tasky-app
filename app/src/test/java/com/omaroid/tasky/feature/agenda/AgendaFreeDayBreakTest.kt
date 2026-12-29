package com.omaroid.tasky.feature.agenda

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import assertk.assertThat
import assertk.assertions.doesNotContain
import assertk.assertions.isGreaterThanOrEqualTo
import com.omaroid.tasky.R
import com.omaroid.tasky.app.startup.StartupViewModelTest
import com.omaroid.tasky.core.data.agenda.FakeAgendaSyncRepository
import com.omaroid.tasky.core.data.agenda.FakeEventRepository
import com.omaroid.tasky.core.data.agenda.FakeReminderRepository
import com.omaroid.tasky.core.data.agenda.FakeTaskRepository
import com.omaroid.tasky.core.data.auth.FakeAuthRepository
import com.omaroid.tasky.core.domain.agenda.repository.TaskRepository
import com.omaroid.tasky.core.domain.session.UserSession
import com.omaroid.tasky.core.presentation.designsystem.theme.TaskyTheme
import com.omaroid.tasky.core.util.FakeClock
import com.omaroid.tasky.core.util.FakeConnectivityMonitor
import com.omaroid.tasky.core.util.FakeReminderScheduler
import com.omaroid.tasky.core.util.FakeThemePreferenceStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import java.io.File
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private data class Seen(val type: String, val id: String?, val isEditing: Boolean, val date: LocalDate)

/** What Testing tried in order to break the free day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h720dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgendaFreeDayBreakTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val zone = TimeZone.currentSystemDefault()
    private val today = LocalDate(2026, 5, 6)
    private val otherDay = LocalDate(2026, 5, 9)
    private val taskRepository = FakeTaskRepository()
    private val syncRepository = FakeAgendaSyncRepository()
    private val opened = mutableListOf<Seen>()
    private lateinit var applicationScope: CoroutineScope

    @Before
    fun setUp() {
        applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }

    @After
    fun tearDown() {
        applicationScope.cancel()
    }

    @Test
    fun `the line about a failed sync is easy to read in the light theme`() {
        syncRepository.error = RuntimeException("network error")
        showAgenda()

        takePicture("today-light-not-synced")
        val contrast = contrastOf(string(R.string.agenda_free_day_not_synced))
        println("Contrast in the light theme, not synced line: $contrast to 1")
        assertThat(contrast).isGreaterThanOrEqualTo(4.5f)
    }

    @Test
    fun `nobody reads that a day is free while a slow sync is still loading`() {
        val serverAnswers = CompletableDeferred<Unit>()
        syncRepository.onSync = { serverAnswers.await() }
        showAgenda()
        println("At once: ${textsOnScreen()}")

        ShadowLooper.idleMainLooper(11, TimeUnit.SECONDS)
        val afterElevenSeconds = textsOnScreen()
        println("After 11 seconds, the server has still not answered: $afterElevenSeconds")
        takePicture("slow-sync-after-11-seconds")

        assertThat(afterElevenSeconds).doesNotContain(string(R.string.agenda_free_day_title))
    }

    private fun showAgenda(
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        taskRepository: TaskRepository = this.taskRepository,
    ) {
        val viewModel = AgendaViewModel(
            taskRepository = taskRepository,
            reminderRepository = FakeReminderRepository(),
            eventRepository = FakeEventRepository(),
            agendaSyncRepository = syncRepository,
            authRepository = FakeAuthRepository(),
            sessionLocalDataSource = StartupViewModelTest.FakeSessionLocalDataSource(
                UserSession(
                    userId = "user1",
                    username = "Alice Bob",
                    accessToken = "token",
                    refreshToken = "refresh",
                    expiresAt = Instant.parse("2099-01-01T00:00:00Z"),
                ),
            ),
            connectivityMonitor = FakeConnectivityMonitor(online = true),
            reminderScheduler = FakeReminderScheduler(),
            themePreferenceStorage = FakeThemePreferenceStorage(),
            applicationScope = applicationScope,
            clock = FakeClock(today.atStartOfDayIn(zone) + 9.hours),
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                TaskyTheme(darkTheme = darkTheme) {
                    AgendaRoot(
                        onNavigateToLogin = {},
                        onNavigateToTask = { id, editing, date ->
                            opened += Seen("Task", id, editing, date)
                        },
                        onNavigateToReminder = { id, editing, date ->
                            opened += Seen("Reminder", id, editing, date)
                        },
                        onNavigateToEvent = { id, editing, date ->
                            opened += Seen("Event", id, editing, date)
                        },
                        onNavigateToCalendar = {},
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    private fun string(id: Int): String = composeRule.activity.getString(id)

    private fun text(id: Int): SemanticsNodeInteraction =
        composeRule.onNodeWithText(string(id), useUnmergedTree = true)

    private fun textsOnScreen(): List<String> {
        composeRule.waitForIdle()
        val root = composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        return generateSequence(listOf(root)) { nodes ->
            nodes.flatMap { it.children }.ifEmpty { null }
        }.flatten()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
            .toList()
    }

    private fun takePicture(name: String) {
        val file = File("build/reports/free-day/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use {
            drawScreen().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("Picture: ${file.absolutePath}")
    }

    private fun drawScreen(): Bitmap = composeRule.runOnIdle {
        val view = composeRule.activity.window.decorView
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            .also { view.draw(Canvas(it)) }
    }

    /** The most frequent colour behind the text against the colour that differs most from it. */
    private fun contrastOf(text: String): Float {
        val bounds = composeRule.onNodeWithText(text, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        val screen = drawScreen()
        val colors = (bounds.top.toInt() until bounds.bottom.toInt()).flatMap { y ->
            (bounds.left.toInt() until bounds.right.toInt()).map { x -> Color(screen.getPixel(x, y)) }
        }
        val behind = colors.groupingBy { it }.eachCount().maxBy { it.value }.key
        return colors.distinct().maxOf { contrast(it, behind) }
    }

    private fun contrast(a: Color, b: Color): Float {
        val lighter = maxOf(a.luminance(), b.luminance())
        val darker = minOf(a.luminance(), b.luminance())
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
