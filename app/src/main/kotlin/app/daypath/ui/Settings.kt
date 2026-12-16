package app.daypath.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.daypath.Actions
import app.daypath.ai.Pricing
import app.daypath.data.AppState
import app.daypath.data.KeySlot
import app.daypath.data.Profile
import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.json.Json

private val numberKeys = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val ProfileSaver = Saver<Profile, String>(
    save = { Json.encodeToString(Profile.serializer(), it) },
    restore = { Json.decodeFromString(Profile.serializer(), it) },
)
private val plainKeys = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)

@Composable
fun SettingsScreen(state: AppState, actions: Actions, onClose: () -> Unit) {
    var profile by rememberSaveable(stateSaver = ProfileSaver) { mutableStateOf(state.profile) }
    fun save() = actions.saveProfile(profile)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            PlainButton("Done") {
                save()
                onClose()
            }
        }
        Rule()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding)) {
            Section("Claude API keys")
            Muted("Keys are tried from the top. When one reaches its monthly limit or the API turns it down, the next one takes over. They are stored encrypted on this phone only and shown here in full.")
            Gap(10)
            state.keys.forEachIndexed { i, key -> KeyRow(key, first = i == 0, actions) }
            AddKey(actions, suggestedLimit = 200.0)
            Gap(10)
            var total by rememberSaveable { mutableStateOf(state.totalLimitUsd.toInt().toString()) }
            Field(
                total,
                {
                    total = it
                    it.toDoubleOrNull()?.let(actions::setTotalLimit)
                },
                "Total limit per month, USD",
                help = "Spent so far, estimated: ${usd(Actions.spentThisMonth(state))}. Requests stop when this is reached.",
                keyboard = numberKeys,
            )

            Section("Model")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Pricing.models.take(2).forEach { (id, _) -> ModelButton(id, profile.model) { profile = profile.copy(model = id); save() } }
            }
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Pricing.models.drop(2).forEach { (id, _) -> ModelButton(id, profile.model) { profile = profile.copy(model = id); save() } }
            }
            Gap(6)
            val rate = Pricing.models.first { it.first == profile.model }.second
            Muted("${usd(rate.input)} per million tokens in, ${usd(rate.output)} out. A reading set or gym session is a few cents on Opus; a job search with web results costs more.")

            Section("About you")
            Field(profile.about, { profile = profile.copy(about = it) }, "Background", lines = 3, help = "Who you are, what you do, anything the planner should keep in mind.")

            Section("Reading")
            Field(profile.readingTopics, { profile = profile.copy(readingTopics = it) }, "Subjects", lines = 3, help = "One per line. Courses, books, exam syllabus, anything you want to learn.")
            Gap(8)
            Field(profile.readingLevel, { profile = profile.copy(readingLevel = it) }, "Level", help = "For example: second year undergraduate, or new to the subject.")

            Section("Gym")
            Field(profile.gymGoal, { profile = profile.copy(gymGoal = it) }, "Goal", lines = 2, help = "For example: build muscle, three sessions a week, 60 minutes each.")
            Gap(8)
            Field(profile.gymEquipment, { profile = profile.copy(gymEquipment = it) }, "Equipment", lines = 2, help = "Full gym, dumbbells at home, bodyweight only.")
            Gap(8)
            Field(profile.gymNotes, { profile = profile.copy(gymNotes = it) }, "Injuries and limits", lines = 2, help = "Also current working weights, if you know them.")

            Section("Jobs")
            Field(profile.jobTitles, { profile = profile.copy(jobTitles = it) }, "Roles", lines = 2, help = "For example: backend engineer, data analyst.")
            Gap(8)
            Field(profile.jobLocations, { profile = profile.copy(jobLocations = it) }, "Locations", help = "Cities, countries or remote.")
            Gap(8)
            Field(profile.jobNotes, { profile = profile.copy(jobNotes = it) }, "Requirements", lines = 2, help = "Years of experience, salary floor, visa, company size, what to avoid.")
            Gap(8)
            Field(profile.jobSites, { profile = profile.copy(jobSites = it) }, "Portals to check", lines = 4, help = "One site per line.", keyboard = KeyboardOptions.Default)

            Section("Background")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Refresh twice a day", style = MaterialTheme.typography.bodyLarge)
                    Muted("Searches for jobs and prepares the next set and session when the phone is online. The home screen widget shows the result.")
                }
                Switch(checked = state.backgroundRefresh, onCheckedChange = actions::setBackgroundRefresh)
            }

            if (state.spendLog.isNotEmpty()) {
                Section("Recent requests")
                state.spendLog.takeLast(12).reversed().forEach { spend ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text("${spend.task}, ${spend.keyLabel}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Muted("${usd(spend.usd)}  ${ago(spend.at)}")
                    }
                }
                Gap(4)
                Muted("Costs are estimates from list prices. The Claude Console has the bill.")
            }
            Gap(24)
            MainButton("Save") {
                save()
                onClose()
            }
            Gap(32)
        }
    }
}

@Composable
private fun Section(title: String) {
    Gap(26)
    Rule()
    Gap(14)
    Label(title)
    Gap(10)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ModelButton(id: String, selected: String, onPick: () -> Unit) {
    val name = id.removePrefix("claude-").replace('-', ' ').replaceFirstChar { it.uppercase() }
    LineButton(name, Modifier.weight(1f), selected = id == selected, onClick = onPick)
}

@Composable
private fun KeyRow(key: KeySlot, first: Boolean, actions: Actions) {
    val now = System.currentTimeMillis()
    val blocked = key.blockedUntil > now
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        var editing by rememberSaveable(key.id) { mutableStateOf(false) }
        var stored by remember(key.id) { mutableStateOf(actions.keyText(key.id)) }
        var draft by rememberSaveable(key.id) { mutableStateOf("") }
        Text(key.label, style = MaterialTheme.typography.titleMedium)
        Gap(2)
        SelectionContainer {
            Text(
                stored.ifEmpty { "Key could not be read. Enter it again." },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
        Gap(2)
        Muted(
            buildString {
                append("${usd(key.spentUsd)} of ${usd(key.limitUsd)} this month")
                if (blocked) append(". Not in use: ${key.blockedWhy}")
                else if (key.spentUsd >= key.limitUsd) append(". Limit reached")
            },
        )
        if (editing) {
            Gap(6)
            Field(draft, { draft = it }, "Replacement key", keyboard = plainKeys)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PlainButton("Save key", enabled = draft.trim().length > 20) {
                    actions.replaceKey(key.id, draft)
                    stored = draft.trim()
                    draft = ""
                    editing = false
                }
                PlainButton("Cancel") { editing = false }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!editing) PlainButton("Change key") { editing = true }
            if (!first) PlainButton("Move up") { actions.moveKeyUp(key.id) }
            if (blocked) PlainButton("Try again") { actions.unblockKey(key.id) }
            PlainButton("Raise limit by 50") { actions.setKeyLimit(key.id, key.limitUsd + 50) }
            PlainButton("Remove") { actions.removeKey(key.id) }
        }
        Rule()
    }
}

@Composable
private fun AddKey(actions: Actions, suggestedLimit: Double) {
    var label by rememberSaveable { mutableStateOf("") }
    var secret by rememberSaveable { mutableStateOf("") }
    var limit by rememberSaveable { mutableStateOf(suggestedLimit.toInt().toString()) }
    Field(secret, { secret = it }, "New API key", help = "Starts with sk-ant. Create one in the Claude Console.", keyboard = plainKeys)
    Gap(8)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Field(label, { label = it }, "Name", Modifier.weight(1f))
        Field(limit, { limit = it }, "Monthly limit, USD", Modifier.weight(1f), keyboard = numberKeys)
    }
    Gap(8)
    LineButton("Add key", enabled = secret.trim().length > 20) {
        actions.addKey(label, secret, limit.toDoubleOrNull() ?: suggestedLimit)
        label = ""
        secret = ""
    }
}
