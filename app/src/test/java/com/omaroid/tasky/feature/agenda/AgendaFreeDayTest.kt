package com.omaroid.tasky.feature.agenda

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import assertk.all
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isCloseTo
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThanOrEqualTo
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
import com.omaroid.tasky.core.presentation.designsystem.theme.Typography
import com.omaroid.tasky.core.util.FakeClock
import com.omaroid.tasky.core.util.FakeConnectivityMonitor
import com.omaroid.tasky.core.util.FakeReminderScheduler
import com.omaroid.tasky.core.util.FakeThemePreferenceStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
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
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private data class Opened(val type: String, val id: String?, val isEditing: Boolean, val date: LocalDate)

/** The pictures land in `app/build/reports/free-day`, the measured numbers in the test's output. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h720dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgendaFreeDayTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val zone = TimeZone.currentSystemDefault()
    private val today = LocalDate(2026, 5, 6)
    private val otherDay = LocalDate(2026, 5, 9)
    private val taskRepository = FakeTaskRepository()
    private val syncRepository = FakeAgendaSyncRepository()
    private val opened = mutableListOf<Opened>()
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
    fun `a free today says so`() {
        showAgenda()

        text(R.string.agenda_free_day_title).assertIsDisplayed()
        text(R.string.agenda_free_day_message).assertIsDisplayed()
        text(R.string.agenda_free_day_add).assertIsDisplayed()
        takePicture("today-light")
        assertReadable("light")
    }

    @Test
    fun `another free day says so`() {
        showAgenda()
        goToOtherDay()

        text(R.string.agenda_free_day_title).assertIsDisplayed()
        text(R.string.agenda_free_day_message).assertIsDisplayed()
        text(R.string.agenda_free_day_add).assertIsDisplayed()
        takePicture("other-day-light")
    }

    @Test
    fun `a free day is easy to read in the dark theme`() {
        showAgenda(darkTheme = true)

        takePicture("today-dark")
        assertReadable("dark")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `a free day fits a small phone with text at 200 percent`() {
        showAgenda(fontScale = 2f)
        goToOtherDay()

        takePicture("small-phone-200-percent")
        assertNothingCutOff(R.string.agenda_free_day_title, R.string.agenda_free_day_message)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `a free day after a failed sync fits a small phone with text at 200 percent`() {
        syncRepository.error = RuntimeException("network error")
        showAgenda(fontScale = 2f)

        takePicture("small-phone-200-percent-not-synced")
        assertNothingCutOff(R.string.agenda_free_day_title, R.string.agenda_free_day_not_synced)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `a slow sync fits a small phone with text at 200 percent`() {
        syncRepository.onSync = { awaitCancellation() }
        showAgenda(fontScale = 2f)
        waitTenSeconds()

        takePicture("small-phone-200-percent-slow-sync")
        assertNothingCutOff(R.string.agenda_slow_sync_title, R.string.agenda_slow_sync_message)
    }

    @Test
    fun `a slow sync says that it is still loading and lets you add something`() {
        syncRepository.onSync = { awaitCancellation() }
        showAgenda()
        waitTenSeconds()

        takePicture("slow-sync-light")
        assertReadable("light", R.string.agenda_slow_sync_title, R.string.agenda_slow_sync_message)
        assertThat(textsOnScreen()).doesNotContain(string(R.string.agenda_free_day_title))
        text(R.string.agenda_free_day_add).performClick()
        pick("Task")
        assertThat(opened).isEqualTo(
            listOf(Opened("Task", id = null, isEditing = true, date = today)),
        )
    }

    @Test
    fun `an open menu stays open when the slow sync ends`() {
        val serverAnswers = CompletableDeferred<Unit>()
        syncRepository.onSync = { serverAnswers.await() }
        showAgenda()
        waitTenSeconds()
        text(R.string.agenda_free_day_add).performClick()

        serverAnswers.complete(Unit)

        text(R.string.agenda_free_day_title).assertExists()
        composeRule.onNodeWithText("Task").assertIsDisplayed()
    }

    @Test
    fun `a slow sync is easy to read in the dark theme`() {
        syncRepository.onSync = { awaitCancellation() }
        showAgenda(darkTheme = true)
        waitTenSeconds()

        takePicture("slow-sync-dark")
        assertReadable("dark", R.string.agenda_slow_sync_title, R.string.agenda_slow_sync_message)
    }

    @Test
    fun `a free day after a failed sync is easy to read in the light theme`() {
        syncRepository.error = RuntimeException("network error")
        showAgenda(isOnline = false)

        takePicture("not-synced-light")
        assertReadable("light", R.string.agenda_free_day_title, R.string.agenda_free_day_not_synced)
    }

    @Test
    fun `a free day after a failed sync is easy to read in the dark theme`() {
        syncRepository.error = RuntimeException("network error")
        showAgenda(darkTheme = true, isOnline = false)

        takePicture("not-synced-dark")
        assertReadable("dark", R.string.agenda_free_day_title, R.string.agenda_free_day_not_synced)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the longest month and wide initials are whole offline on a small phone at 200 percent`() {
        syncRepository.error = RuntimeException("network error")
        showAgenda(
            fontScale = 2f,
            isOnline = false,
            username = "Will Moss",
            today = LocalDate(2026, 9, 23),
        )

        takePicture("small-phone-200-percent-offline")
        assertToolbarIsWhole(month = "September", initials = "WM")
        println("September is drawn at ${shareOfFullSize("September", Typography.titleSmall)} of 200%")
        println("WM is drawn at ${shareOfFullSize("WM", Typography.labelSmall)} of 200%")
    }

    @Test
    fun `the month and the initials keep their size when there is room`() {
        showAgenda(isOnline = false)

        assertToolbarIsWhole(month = "May", initials = "AB")
        assertThat(shareOfFullSize("May", Typography.titleSmall)).isCloseTo(1f, 0.02f)
        assertThat(shareOfFullSize("AB", Typography.labelSmall)).isCloseTo(1f, 0.02f)
    }

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun `the button can be reached in landscape`() {
        showAgenda(fontScale = 2f)

        text(R.string.agenda_free_day_add).performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Event").assertExists()
    }

    @Test
    fun `nobody reads that a day is free before the first data is there`() {
        val databaseAnswers = CompletableDeferred<Unit>()
        val serverAnswers = CompletableDeferred<Unit>()
        syncRepository.onSync = { serverAnswers.await() }
        showAgenda(
            taskRepository = object : TaskRepository by taskRepository {
                override fun observeTasksForDay(startOfDayMs: Long, endOfDayMs: Long) = flow {
                    databaseAnswers.await()
                    emitAll(taskRepository.observeTasksForDay(startOfDayMs, endOfDayMs))
                }
            },
        )
        val title = string(R.string.agenda_free_day_title)
        val loading = string(R.string.loading)

        val beforeDatabase = textsOnScreen()
        println("Before the database has answered: $beforeDatabase")
        assertThat(beforeDatabase).all {
            contains("Today")
            doesNotContain(title)
            doesNotContain(loading)
        }

        databaseAnswers.complete(Unit)
        val beforeServer = textsOnScreen()
        println("Before the first sync has answered: $beforeServer")
        assertThat(beforeServer).all {
            contains(loading)
            doesNotContain(title)
        }
        assertThat(contrastOf(loading)).isGreaterThanOrEqualTo(4.5f)

        serverAnswers.complete(Unit)
        val afterServer = textsOnScreen()
        println("After both have answered: $afterServer")
        assertThat(afterServer).all {
            contains(title)
            doesNotContain(loading)
        }
    }

    @Test
    fun `the button offers event, task and reminder and each opens for the day that is shown`() {
        showAgenda()
        goToOtherDay()

        listOf("Event", "Task", "Reminder").forEach { type ->
            text(R.string.agenda_free_day_add).performClick()
            pick(type)
        }

        println("Opened from the free day: $opened")
        assertThat(opened).isEqualTo(
            listOf(
                Opened("Event", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
                Opened("Task", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
                Opened("Reminder", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
            ),
        )
    }

    @Test
    fun `the plus button offers event, task and reminder and each opens for the day that is shown`() {
        showAgenda()
        goToOtherDay()

        listOf("Event", "Task", "Reminder").forEach { type ->
            composeRule.onNodeWithContentDescription("New item").performClick()
            pick(type)
        }

        assertThat(opened).isEqualTo(
            listOf(
                Opened("Event", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
                Opened("Task", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
                Opened("Reminder", id = null, isEditing = true, date = LocalDate(2026, 5, 9)),
            ),
        )
    }

    @Test
    fun `a double tap in the menu of the free day opens one screen`() {
        showAgenda()

        text(R.string.agenda_free_day_add).performClick()
        doubleTap("Task")

        assertThat(opened).isEqualTo(
            listOf(Opened("Task", id = null, isEditing = true, date = today)),
        )
    }

    @Test
    fun `a double tap in the menu of the plus button opens one screen`() {
        showAgenda()

        composeRule.onNodeWithContentDescription("New item").performClick()
        doubleTap("Task")

        assertThat(opened).isEqualTo(
            listOf(Opened("Task", id = null, isEditing = true, date = today)),
        )
    }

    @Test
    fun `a screen reader says both lines as one when they appear`() {
        showAgenda()

        composeRule.onNode(
            hasText(string(R.string.agenda_free_day_title))
                .and(hasText(string(R.string.agenda_free_day_message)))
                .and(
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.LiveRegion,
                        LiveRegionMode.Polite,
                    ),
                ),
        ).assertExists()
    }

    private fun showAgenda(
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        isOnline: Boolean = true,
        username: String = "Alice Bob",
        today: LocalDate = this.today,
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
                    username = username,
                    accessToken = "token",
                    refreshToken = "refresh",
                    expiresAt = Instant.parse("2099-01-01T00:00:00Z"),
                ),
            ),
            connectivityMonitor = FakeConnectivityMonitor(online = isOnline),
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
                            opened += Opened("Task", id, editing, date)
                        },
                        onNavigateToReminder = { id, editing, date ->
                            opened += Opened("Reminder", id, editing, date)
                        },
                        onNavigateToEvent = { id, editing, date ->
                            opened += Opened("Event", id, editing, date)
                        },
                        onNavigateToCalendar = {},
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    private fun goToOtherDay() {
        composeRule.onNodeWithText(otherDay.day.toString()).performScrollTo().performClick()
        composeRule.onNodeWithText("9 May").assertIsDisplayed()
    }

    private fun pick(type: String) {
        val alreadyOpened = opened.size
        composeRule.onNodeWithText(type).performClick()
        composeRule.waitUntil { opened.size > alreadyOpened }
        composeRule.onNodeWithText(type).assertDoesNotExist()
    }

    private fun doubleTap(type: String) {
        composeRule.onNodeWithText(type).performTouchInput { doubleClick(delayMillis = 50L) }
        composeRule.waitUntil { opened.isNotEmpty() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    private fun waitTenSeconds() {
        composeRule.waitForIdle()
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS)
        composeRule.waitForIdle()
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

    private fun assertReadable(
        theme: String,
        title: Int = R.string.agenda_free_day_title,
        secondLine: Int = R.string.agenda_free_day_message,
    ) {
        listOf(title, secondLine, R.string.agenda_free_day_add).forEach { id ->
            val contrast = contrastOf(string(id))
            println("Contrast in the $theme theme, \"${string(id)}\": $contrast to 1")
            assertThat(contrast, name = string(id)).isGreaterThanOrEqualTo(4.5f)
        }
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

    private fun assertNothingCutOff(title: Int, secondLine: Int) {
        val plusButton = composeRule.onNodeWithContentDescription("New item")
            .fetchSemanticsNode().boundsInRoot
        listOf(title, secondLine, R.string.agenda_free_day_add).forEach { id ->
            val node = text(id).assertIsDisplayed()
            assertThat(node.getBoundsInRoot(), name = string(id))
                .isEqualTo(node.getUnclippedBoundsInRoot())
            node.assertEveryLetterFits(string(id))
            val bounds: Rect = node.fetchSemanticsNode().boundsInRoot
            assertThat(bounds.overlaps(plusButton), name = string(id)).isFalse()
        }
    }

    private fun assertToolbarIsWhole(month: String, initials: String) {
        listOf(month, initials).forEach { text ->
            val node = composeRule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            assertThat(node.getBoundsInRoot(), name = text).isEqualTo(node.getUnclippedBoundsInRoot())
            node.assertEveryLetterFits(text)
        }
        val circle = composeRule.onNodeWithText(initials).getBoundsInRoot()
        assertThat(circle.width.value, name = "circle").isCloseTo(34f, 0.5f)
        assertThat(circle.height.value, name = "circle").isCloseTo(34f, 0.5f)
        listOf("Offline", "Open calendar", "Toggle theme").forEach { icon ->
            val bounds = composeRule.onNodeWithContentDescription(icon, useUnmergedTree = true)
                .getBoundsInRoot()
            assertThat(bounds.width.value, name = icon).isCloseTo(24f, 0.5f)
        }
    }

    /** The layout names the size of the style and not the drawn one, so the widths are compared. */
    private fun shareOfFullSize(text: String, style: TextStyle): Float {
        val drawn = composeRule.onNodeWithText(text, useUnmergedTree = true).textLayout()
        val full = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(composeRule.activity),
            defaultDensity = drawn.layoutInput.density,
            defaultLayoutDirection = LayoutDirection.Ltr,
        ).measure(text, style.copy(fontWeight = FontWeight.Bold))
        return drawn.getLineRight(0) / full.getLineRight(0)
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    private fun SemanticsNodeInteraction.assertEveryLetterFits(text: String) {
        val layout = textLayout()
        val lines = 0 until layout.lineCount
        assertThat(layout.getLineEnd(lines.last, visibleEnd = true), name = text)
            .isEqualTo(text.length)
        assertThat(lines.maxOf(layout::getLineRight), name = text)
            .isLessThanOrEqualTo(layout.size.width.toFloat())
        assertThat(layout.didOverflowHeight, name = text).isFalse()
    }
}
