package app.daypath.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import app.daypath.ai.Provider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.daypath.Actions
import app.daypath.Route
import app.daypath.View
import app.daypath.ai.KeyPool
import app.daypath.data.Area
import app.daypath.data.KeySlot
import java.util.Locale

private fun usd(value: Double) = String.format(Locale.US, "$%.2f", value)
private val moneyKeys = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val keyKeys = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password)

/** First run: the only thing the app needs from its owner is a key. */
@Composable
fun SetupKeyScreen(v: View) {
    var key by rememberSaveable { mutableStateOf("") }
    var limit by rememberSaveable { mutableStateOf("200") }
    val clipboard = LocalClipboardManager.current
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val provider = Provider.of(picked ?: Provider.ofKey(key)?.id ?: Provider.CLAUDE.id)
    val valid = key.trim().length > 20
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Gap(56.dp)
            Icon(Icons.mark(colors.ink, colors.train.main), null, Modifier.size(48.dp), Color.Unspecified)
            Gap(20.dp)
            T("Add your first key", Type.display)
            Gap(16.dp)
            T("Daypath writes your reading sets, plans your sessions and searches for jobs with your own API key from Claude, Gemini or ChatGPT. It stays on this phone.", Type.bodyL, colors.ink2)
            Gap(28.dp)
            T("API key", Type.label, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            Field(key, { key = it }, "Paste the key", Modifier.fillMaxWidth(), style = Type.mono, keyboard = keyKeys) {
                IconBtn(Icons.paste, "Paste") { clipboard.getText()?.text?.let { key = it.trim() } }
            }
            Gap(10.dp)
            ProviderChoice(provider) { picked = it.id }
            T("Keys are made at ${provider.keysPage}.", Type.small, colors.ink3, Modifier.padding(start = 4.dp, top = 8.dp))
            Gap(20.dp)
            T("Monthly limit for this key", Type.label, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            Field(limit, { limit = it }, "200", Modifier.fillMaxWidth(), prefix = "$", keyboard = moneyKeys)
            T("Daypath stops using this key once it has spent this much in a month, and moves to the next one.", Type.small, colors.ink3, Modifier.padding(start = 4.dp, top = 8.dp))
            Gap(20.dp)
            T("After this there is nothing to set up. Reading starts on AI and photography, training on a machine-based plan for VO2 max, and a first job search runs. Change any of it by telling the chat.", Type.body, colors.ink2)
        }
        Filled("Continue", colors.ink, { v.act.addKey("", key, limit.toDoubleOrNull() ?: 200.0, provider) }, Modifier.fillMaxWidth(), ink = colors.onInk, enabled = valid, height = 56.dp)
        T("You can add more keys later.", Type.small, colors.ink3, Modifier.fillMaxWidth().padding(vertical = 14.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun SettingsScreen(v: View) {
    val now = System.currentTimeMillis()
    val month = KeyPool.monthOf(now)
    val keys = KeyPool.rollMonth(v.s.keys, month)
    val inUse = KeyPool.usable(v.s, now).firstOrNull()?.id
    var adding by remember { mutableStateOf(false) }
    var editingCap by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = { v.nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("API keys", Type.title)
                    T("Tried in order, top first.", Type.small, colors.ink3)
                }
                Plain("Add key", colors.jobs.main, { adding = true }, icon = Icons.plus)
            }
            keys.forEachIndexed { i, key ->
                KeyCard(v, i, key, now, inUse == key.id)
                Gap(10.dp)
            }
            Gap(6.dp)
            val spent = Actions.spentThisMonth(v.s)
            Block(radius = 18.dp, onClick = { editingCap = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Total monthly cap", Type.title, modifier = Modifier.weight(1f))
                    T(usd(v.s.totalLimitUsd), Type.title)
                }
                Gap(10.dp)
                Bar((spent / v.s.totalLimitUsd.coerceAtLeast(0.01)).toFloat(), if (spent >= v.s.totalLimitUsd) colors.error else colors.jobs.main)
                Gap(10.dp)
                T("${usd(spent)} spent across all keys this month. Everything pauses at the cap. Tap to change it. Figures are estimates from list prices.", Type.small, colors.ink2)
            }
            Gap(16.dp)
            Block(radius = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T("Background refresh", Type.title)
                        T("Twice a day while the phone is idle: search for jobs, plan the next session if none is waiting, and refill the reading shelf once 4 sets are finished.", Type.small, colors.ink2)
                    }
                    Gap(12.dp)
                    Switch(
                        v.s.backgroundRefresh, { v.act.setBackgroundRefresh(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.ink, checkedThumbColor = colors.onInk, uncheckedTrackColor = colors.surface3, uncheckedThumbColor = colors.ink3, uncheckedBorderColor = colors.outline2),
                    )
                }
            }
            Gap(16.dp)
            Block(radius = 18.dp) {
                T("Appearance", Type.title)
                Gap(10.dp)
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Same as phone", "light" to "Light", "dark" to "Dark").forEach { (id, label) ->
                        if (v.s.theme == id) Filled(label, colors.ink, {}, Modifier.weight(1f), ink = colors.onInk)
                        else Outlined(label, { v.act.setTheme(id) }, Modifier.weight(1f))
                    }
                }
            }
            Gap(24.dp)
            T("What Daypath works from", Type.title, modifier = Modifier.padding(start = 4.dp))
            T("Nothing to fill in here. Tell the chat and it rewrites these.", Type.small, colors.ink3, Modifier.padding(start = 4.dp, bottom = 8.dp))
            val p = v.s.profile
            Known(v, Area.READ, listOf(p.readingTopics, p.readingLevel))
            Gap(10.dp)
            Known(v, Area.TRAIN, listOf(p.gymGoal, p.gymEquipment, p.gymNotes))
            Gap(10.dp)
            Known(v, Area.JOBS, listOf(p.jobTitles, p.jobLocations, p.jobNotes))
            Gap(24.dp)
        }
    }
    if (adding) KeyDialog("Add a key", "Add key", showLabel = true, onClose = { adding = false }) { label, key, limit, provider ->
        v.act.addKey(label, key, limit, provider)
        adding = false
    }
    if (editingCap) AmountDialog("Total monthly cap", v.s.totalLimitUsd, { editingCap = false }) {
        v.act.setTotalLimit(it)
        editingCap = false
    }
}

@Composable
private fun Known(v: View, area: Area, lines: List<String>) {
    Block(radius = 18.dp, onClick = { v.nav.go(Route.Thread(area)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AreaTile(area, 28.dp)
            Gap(10.dp)
            T(area.title, Type.label, modifier = Modifier.weight(1f))
            T("Change in chat", Type.small, colors.tone(area).main)
        }
        lines.filter { it.isNotBlank() }.forEach {
            Gap(8.dp)
            T(it, Type.body, colors.ink2)
        }
    }
}

@Composable
private fun KeyCard(v: View, index: Int, key: KeySlot, now: Long, inUse: Boolean) {
    var menu by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    val blocked = key.blockedUntil > now
    val full = key.spentUsd >= key.limitUsd
    val clipboard = LocalClipboardManager.current
    val secret = remember(key.id, replacing) { v.act.keyText(key.id) }
    Block(radius = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("${index + 1}", Type.mono, colors.ink3, Modifier.width(24.dp))
            T(key.label, Type.title, maxLines = 1)
            Gap(6.dp)
            T(Provider.of(key.provider).title, Type.small, colors.ink3)
            Gap(8.dp)
            when {
                blocked -> StatusChip(Status.FAILED, colors.jobs, "Paused")
                full -> StatusChip(Status.FAILED, colors.jobs, "Limit reached")
                inUse -> StatusChip(Status.READY, colors.jobs, "In use")
                else -> StatusChip(Status.NOTHING, colors.jobs, "Standby")
            }
            Fill()
            Box {
                IconBtn(Icons.more, "Key options") { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = colors.surface) {
                    @Composable fun item(text: String, action: () -> Unit) =
                        DropdownMenuItem({ T(text, Type.bodyL, colors.ink) }, { menu = false; action() })
                    if (index > 0) item("Move up") { v.act.moveKeyUp(key.id) }
                    item("Copy key") { clipboard.setText(androidx.compose.ui.text.AnnotatedString(secret)) }
                    item("Replace key") { replacing = true }
                    item("Change limit") { limiting = true }
                    if (blocked) item("Try this key again") { v.act.unblockKey(key.id) }
                    item("Remove") { v.act.removeKey(key.id) }
                }
            }
        }
        SelectionContainer { T(secret.ifEmpty { "The saved key could not be read. Replace it." }, Type.mono, colors.ink2, Modifier.padding(start = 24.dp)) }
        Gap(10.dp)
        Bar((key.spentUsd / key.limitUsd.coerceAtLeast(0.01)).toFloat(), if (full || blocked) colors.error else colors.jobs.main, Modifier.padding(start = 24.dp))
        Gap(8.dp)
        Row(Modifier.padding(start = 24.dp)) {
            T("${usd(key.spentUsd)} of ${usd(key.limitUsd)} this month", Type.small, colors.ink2, Modifier.weight(1f))
            T("${(key.spentUsd / key.limitUsd.coerceAtLeast(0.01) * 100).toInt().coerceAtMost(100)}%", Type.small, colors.ink3)
        }
        if (blocked) T(key.blockedWhy.replaceFirstChar { it.uppercase() } + ".", Type.small, colors.error, Modifier.padding(start = 24.dp, top = 6.dp))
    }
    if (replacing) KeyDialog("Replace ${key.label}", "Save", showLabel = false, onClose = { replacing = false }) { _, text, _, _ ->
        v.act.replaceKey(key.id, text)
        replacing = false
    }
    if (limiting) AmountDialog("Monthly limit for ${key.label}", key.limitUsd, { limiting = false }) {
        v.act.setKeyLimit(key.id, it)
        limiting = false
    }
}

@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onClose) {
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(colors.surface).padding(20.dp)) {
            T(title, Type.headline, colors.ink)
            Gap(16.dp)
            content()
        }
    }
}

@Composable
private fun KeyDialog(title: String, confirm: String, showLabel: Boolean, onClose: () -> Unit, onSave: (String, String, Double, Provider) -> Unit) {
    var picked by remember { mutableStateOf<Provider?>(null) }
    var label by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("200") }
    val clipboard = LocalClipboardManager.current
    Sheet(title, onClose) {
        if (showLabel) {
            Field(label, { label = it }, "Name, for example Work", Modifier.fillMaxWidth())
            Gap(10.dp)
        }
        Field(key, { key = it }, "Paste the key", Modifier.fillMaxWidth(), style = Type.mono, keyboard = keyKeys) {
            IconBtn(Icons.paste, "Paste") { clipboard.getText()?.text?.let { key = it.trim() } }
        }
        val provider = picked ?: Provider.ofKey(key) ?: Provider.CLAUDE
        if (showLabel) {
            Gap(10.dp)
            ProviderChoice(provider) { picked = it }
            Gap(10.dp)
            Field(limit, { limit = it }, "Monthly limit", Modifier.fillMaxWidth(), prefix = "$", keyboard = moneyKeys)
        }
        Gap(16.dp)
        Row {
            Fill()
            Plain("Cancel", colors.ink2, onClose)
            Gap(8.dp)
            Filled(confirm, colors.ink, { onSave(label, key, limit.toDoubleOrNull() ?: 200.0, provider) }, ink = colors.onInk, enabled = key.trim().length > 20)
        }
    }
}

/** Whose key it is. The app reads this off the key where it can; this is for when it cannot. */
@Composable
private fun ProviderChoice(selected: Provider, onSelect: (Provider) -> Unit) {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Provider.entries.forEach { provider ->
            if (provider == selected) Filled(provider.title, colors.ink, {}, Modifier.weight(1f), ink = colors.onInk, height = 40.dp)
            else Outlined(provider.title, { onSelect(provider) }, Modifier.weight(1f), height = 40.dp)
        }
    }
}

@Composable
private fun AmountDialog(title: String, current: Double, onClose: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember { mutableStateOf(if (current % 1.0 == 0.0) current.toInt().toString() else current.toString()) }
    Sheet(title, onClose) {
        Field(text, { text = it }, "Amount", Modifier.fillMaxWidth(), prefix = "$", keyboard = moneyKeys)
        Gap(16.dp)
        Row {
            Fill()
            Plain("Cancel", colors.ink2, onClose)
            Gap(8.dp)
            Filled("Save", colors.ink, { text.toDoubleOrNull()?.let(onSave) }, ink = colors.onInk, enabled = (text.toDoubleOrNull() ?: 0.0) > 0)
        }
    }
}
