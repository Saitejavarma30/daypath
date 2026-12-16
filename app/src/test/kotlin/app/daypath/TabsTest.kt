package app.daypath

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.daypath.data.Area
import app.daypath.data.KeySlot
import app.daypath.ui.DaypathTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Moves between every screen the way taps do, with work running and without. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class TabsTest {
    @get:Rule val rule = createComposeRule()
    private val app: App get() = ApplicationProvider.getApplicationContext()

    @Test
    fun switchingTabsNeverCrashes() {
        app.store.update { it.copy(keys = listOf(KeySlot("k", "Personal"))) }
        val nav = Nav()
        rule.setContent { DaypathTheme { DaypathApp(app, nav) } }
        rule.waitForIdle()
        listOf(Tasks.READING, Tasks.WORKOUT, Tasks.JOBS).forEach { Tasks.run(it, "Working") { awaitCancellation() } }
        repeat(3) {
            for (i in listOf(1, 0, 2, 0, 3, 4, 0, 4, 3, 2, 1, 0)) {
                rule.runOnUiThread { nav.tab(i) }
                rule.waitForIdle()
            }
            rule.runOnUiThread { nav.go(Route.Thread(Area.MAIN)); nav.go(Route.Settings) }
            rule.waitForIdle()
            rule.runOnUiThread { nav.back(); nav.back(); nav.go(Route.Library); nav.go(Route.History); nav.go(Route.SetIntro("missing")) }
            rule.waitForIdle()
            listOf(Tasks.READING, Tasks.WORKOUT, Tasks.JOBS).forEach { Tasks.stop(it) }
        }
    }
}
