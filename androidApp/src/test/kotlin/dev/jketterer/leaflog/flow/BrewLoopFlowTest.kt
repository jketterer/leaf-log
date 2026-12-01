package dev.jketterer.leaflog.flow

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import dev.jketterer.leaflog.domain.models.WaterType
import dev.jketterer.leaflog.domain.repositories.TeaSessionRepository
import dev.jketterer.leaflog.domain.usecases.CreateTeaUseCase
import dev.jketterer.leaflog.domain.usecases.InitializeDefaultsUseCase
import dev.jketterer.leaflog.domain.usecases.vessel.CreateBrewingVesselUseCase
import kotlinx.coroutines.runBlocking
import leaf_log.shared.generated.resources.Res
import leaf_log.shared.generated.resources.all_vessels
import leaf_log.shared.generated.resources.cancel
import leaf_log.shared.generated.resources.discard
import leaf_log.shared.generated.resources.discard_changes_title
import leaf_log.shared.generated.resources.edit_parameters
import leaf_log.shared.generated.resources.field_seconds
import leaf_log.shared.generated.resources.field_water_quantity
import leaf_log.shared.generated.resources.navigate_up
import leaf_log.shared.generated.resources.pause
import leaf_log.shared.generated.resources.rating_out_of_five
import leaf_log.shared.generated.resources.review_done
import leaf_log.shared.generated.resources.review_finish_session
import leaf_log.shared.generated.resources.review_how_was_steep_n
import leaf_log.shared.generated.resources.save
import leaf_log.shared.generated.resources.session_finished
import leaf_log.shared.generated.resources.settings_title
import leaf_log.shared.generated.resources.start_brewing
import leaf_log.shared.generated.resources.start_steep_n
import leaf_log.shared.generated.resources.steep_count
import leaf_log.shared.generated.resources.tab_history
import leaf_log.shared.generated.resources.undo
import leaf_log.shared.generated.resources.water_type_spring
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.seconds
import dev.jketterer.leaflog.domain.repositories.TeaRepository
import leaf_log.shared.generated.resources.log_session
import leaf_log.shared.generated.resources.open_menu
import leaf_log.shared.generated.resources.field_tea_name_required
import leaf_log.shared.generated.resources.close_menu
import leaf_log.shared.generated.resources.quick_timer

class BrewLoopFlowTest : FlowTest() {

    @Before
    fun seed() = runBlocking {
        koin.get<InitializeDefaultsUseCase>()()
        koin.get<CreateTeaUseCase>()(name = "Dragon Well", teaTypeId = "green").getOrThrow()
        Unit
    }

    @Test
    fun `a session brewed through two rated steeps reaches History`() {
        launch()
        brewTwoSteepsAndFinish()

        click(text(Res.string.review_done))
        click(text(Res.string.tab_history))
        waitFor(
            hasText("Dragon Well") and
                hasText(text(Res.plurals.steep_count, 2, 2)) and
                hasContentDescription(text(Res.string.rating_out_of_five, "4.5"), substring = true),
        )
    }

    @Test
    fun `finishing offers Undo once and Undo reopens the last steep`() {
        launch()
        brewTwoSteepsAndFinish()
        click(text(Res.string.review_done))

        click(text(Res.string.undo))
        waitFor(text(Res.string.review_how_was_steep_n, 2))

        click(text(Res.string.review_finish_session))
        click(text(Res.string.review_done))
        waitFor(text(Res.string.session_finished))
        // Past the snackbar's long duration: one cut short by leaving would rightly come back
        compose.mainClock.advanceTimeBy(11_000)
        assertAbsent(text(Res.string.undo))

        click(text(Res.string.settings_title))
        click(text(Res.string.navigate_up))
        waitFor(text(Res.string.tab_history))
        assertAbsent(text(Res.string.undo))

        recreate()
        waitFor(text(Res.string.tab_history))
        assertAbsent(text(Res.string.undo))
    }

    @Test
    fun `Undo steps aside while the menu is open and comes back when it closes unused`() {
        launch()
        brewTwoSteepsAndFinish()
        click(text(Res.string.review_done))
        waitFor(text(Res.string.undo))

        click(text(Res.string.open_menu))
        waitFor(text(Res.string.quick_timer))
        waitUntilGone(text(Res.string.undo))

        click(text(Res.string.close_menu))
        click(text(Res.string.undo))
        waitFor(text(Res.string.review_how_was_steep_n, 2))
    }

    @Test
    fun `with no teas yet Log session opens on adding one`() {
        runBlocking {
            val teas = koin.get<TeaRepository>()
            teas.getAll().forEach { teas.delete(it.id) }
        }
        launch()
        click(text(Res.string.open_menu))
        click(text(Res.string.log_session))

        waitFor(hasSetTextAction() and hasText(text(Res.string.field_tea_name_required)))
    }

    @Test
    fun `parameters changed mid steep ask before a dismiss and stay as they were once discarded`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        val before = session().currentSteep.waterQuantityMl
        click(text(Res.string.edit_parameters))
        val water = hasSetTextAction() and hasText(text(Res.string.field_water_quantity))
        waitFor(water)
        compose.onNode(water).performTextReplacement("150")

        dismissSheet()
        click(inDialog(text(Res.string.cancel)))
        waitFor(water and hasText("150"))

        dismissSheet()
        click(inDialog(text(Res.string.discard)))
        waitUntilGone(text(Res.string.discard_changes_title))
        assertAbsent("150 mL")
        assertEquals(before, session().currentSteep.waterQuantityMl, 0.0)
    }

    @Test
    fun `a steep skipped ahead finishes sooner and keeps its whole length`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))

        // Poured 10s before Start
        click("-10s")
        clock.advance(20.seconds)

        waitFor(text(Res.string.review_how_was_steep_n, 1))
        assertEquals(30.seconds, session().currentSteep.actualTime)
    }

    @Test
    fun `skipping past what a paused steep has left finishes it`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        clock.advance(25.seconds)
        click(text(Res.string.pause))

        click("-10s")

        waitFor(text(Res.string.review_how_was_steep_n, 1))
        assertEquals(30.seconds, session().currentSteep.actualTime)
    }

    @Test
    fun `a length changed mid steep becomes the plan and the timer's`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        click(text(Res.string.edit_parameters))

        val seconds = hasSetTextAction() and hasText(text(Res.string.field_seconds))
        waitFor(seconds)
        compose.onNode(seconds).performTextReplacement("40")
        click(text(Res.string.save))

        waitUntil("the steep plans 40s") { session().currentSteep.brewingTime == 40.seconds }
        clock.advance(30.seconds)
        assertAbsent(text(Res.string.review_how_was_steep_n, 1))
        clock.advance(10.seconds)
        waitFor(text(Res.string.review_how_was_steep_n, 1))
    }

    @Test
    fun `a vessel picked mid steep is saved with its water and named in the header`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        click(text(Res.string.edit_parameters))

        click("Teapot")
        click(text(Res.string.save))

        waitUntil("the session is brewed in the teapot with its 400 mL") {
            val session = session()
            session.session.vesselId == "teapot" && session.currentSteep.waterQuantityMl == 400.0
        }
        waitUntilGone(text(Res.string.save))
        waitFor(hasText("Teapot", substring = true))
    }

    @Test
    fun `a vessel past the first few is picked from All vessels and leads the chips`() {
        runBlocking {
            listOf("Shiboridashi", "Houhin", "Yixing").forEach {
                koin.get<CreateBrewingVesselUseCase>()(name = it).getOrThrow()
            }
        }
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        click(text(Res.string.edit_parameters))

        // The session's gaiwan, the new three and the teapot fill the row, the chip past its edge
        val row = hasScrollToKeyAction() and hasAnyChild(hasText("Gaiwan"))
        waitFor(row)
        compose.onNode(row).performScrollToKey("all_vessels")
        click(text(Res.string.all_vessels))
        click("Mug")
        waitFor(hasText("Mug") and isSelected())
        click(text(Res.string.save))

        waitUntil("the session is brewed in the mug") { session().session.vesselId == "mug" }
    }

    @Test
    fun `a water type picked mid steep is saved with the session`() {
        launch()
        beginSession("Dragon Well")
        click(text(Res.string.start_brewing))
        click(text(Res.string.edit_parameters))

        click(text(Res.string.water_type_spring))
        click(text(Res.string.save))

        waitUntil("the session holds spring water") { session().session.waterType == WaterType.SPRING }
    }

    @Test
    fun `a default water type chosen in Settings is the one a new session starts with`() {
        launch()
        click(text(Res.string.settings_title))
        val spring = hasClickAction() and hasText(text(Res.string.water_type_spring))
        waitFor(spring)
        compose.onNode(spring).performScrollTo().performClick()
        waitFor(spring and isSelected())
        click(text(Res.string.navigate_up))

        beginSession("Dragon Well")

        waitUntil("the session holds spring water") {
            val sessions = runBlocking { koin.get<TeaSessionRepository>().getAllSessions() }
            sessions.singleOrNull()?.session?.waterType == WaterType.SPRING
        }
    }

    /** From Home to Session Review: steep 1 rated 4 and steep 2 rated 5. */
    private fun brewTwoSteepsAndFinish() {
        beginSession("Dragon Well")

        click(text(Res.string.start_brewing))
        clock.advance(30.seconds)
        waitFor(text(Res.string.review_how_was_steep_n, 1))
        rate(4)
        click(text(Res.string.start_steep_n, 2))

        click(text(Res.string.start_brewing))
        clock.advance(30.seconds)
        waitFor(text(Res.string.review_how_was_steep_n, 2))
        rate(5)
        click(text(Res.string.review_finish_session))
    }

    private fun session() = runBlocking { koin.get<TeaSessionRepository>().getAllSessions().single() }

    private fun inDialog(text: String) = hasText(text) and hasAnyAncestor(isDialog())

    /** Closes the topmost sheet as TalkBack does; each sheet is its own window and takes back. */
    private fun dismissSheet() {
        val sheet = SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)
        waitFor(sheet)
        compose.onAllNodes(sheet).onLast().performSemanticsAction(SemanticsActions.Dismiss)
        compose.waitForIdle()
    }
}
