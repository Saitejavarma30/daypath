package app.daypath

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daypath.ui.AskScreen
import app.daypath.ui.DaypathTheme
import app.daypath.ui.JobsScreen
import app.daypath.ui.PlainButton
import app.daypath.ui.ReadScreen
import app.daypath.ui.Rule
import app.daypath.ui.SettingsScreen
import app.daypath.ui.TodayScreen
import app.daypath.ui.TrainScreen

class MainActivity : ComponentActivity() {
    private var tab by mutableIntStateOf(0)
    private var settingsOpen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt(EXTRA_TAB) ?: intent.getIntExtra(EXTRA_TAB, 0)
        val app = application as App
        setContent {
            DaypathTheme {
                val state by app.store.state.collectAsStateWithLifecycle()
                val busy by Tasks.busy.collectAsStateWithLifecycle()
                val errors by Tasks.errors.collectAsStateWithLifecycle()
                val actions = Actions(app)
                BackHandler(enabled = settingsOpen || tab != 0) {
                    if (settingsOpen) settingsOpen = false else tab = 0
                }
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding(),
                ) {
                    if (settingsOpen) {
                        SettingsScreen(state, actions, onClose = { settingsOpen = false })
                    } else {
                        Header(onSettings = { settingsOpen = true })
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (tab) {
                                1 -> ReadScreen(state, busy, errors, actions, openSettings = { settingsOpen = true })
                                2 -> TrainScreen(state, busy, errors, actions, openSettings = { settingsOpen = true })
                                3 -> JobsScreen(state, busy, errors, actions, openSettings = { settingsOpen = true })
                                4 -> AskScreen(state, busy, errors, actions)
                                else -> TodayScreen(state, busy, errors, actions, goTo = { tab = it }, openSettings = { settingsOpen = true })
                            }
                        }
                        Tabs(tab) { tab = it }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(EXTRA_TAB)) {
            tab = intent.getIntExtra(EXTRA_TAB, 0)
            settingsOpen = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_TAB, tab)
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Daypath", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        PlainButton("Settings", onClick = onSettings)
    }
}

@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    val names = listOf("Today", "Read", "Train", "Jobs", "Ask")
    Column {
        Rule()
        Row(Modifier.fillMaxWidth()) {
            names.forEachIndexed { i, name ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).clickable { onSelect(i) }.padding(top = 0.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(28.dp).height(2.dp)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
