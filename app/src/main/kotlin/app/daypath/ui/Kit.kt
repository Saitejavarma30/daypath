package app.daypath.ui

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.DisposableEffect
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import app.daypath.data.AppState
import app.daypath.ai.Provider
import app.daypath.ai.KeyPool
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daypath.Run
import app.daypath.data.Area
import coil3.compose.AsyncImage

@Composable
fun T(
    text: String,
    style: TextStyle = Type.body,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) = Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
fun Gap(size: Dp) = Spacer(Modifier.size(size))

@Composable
fun RowScope.Fill() = Spacer(Modifier.weight(1f))

fun areaIcon(area: Area): ImageVector = when (area) {
    Area.READ -> Icons.read
    Area.TRAIN -> Icons.train
    Area.JOBS -> Icons.jobs
    Area.MAIN -> Icons.chat
}

/** One level of glass: a translucent fill with a light edge. Never put one inside another. */
@Composable
fun Modifier.glass(shape: Shape, strong: Boolean = false): Modifier =
    clip(shape).background(if (strong) colors.paper else colors.surface).border(1.dp, colors.outline, shape)

/** A glass panel: the card of the design. */
@Composable
fun Block(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    fill: Color = colors.surface,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, colors.outline, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** The small dot that stands for an area wherever its name appears. */
@Composable
fun AreaDot(area: Area, size: Dp = 7.dp) = Box(Modifier.size(size).clip(CircleShape).background(colors.tone(area).let { if (area == Area.MAIN) it.main else it.main }))

@Composable
fun IconBtn(icon: ImageVector, label: String, tint: Color = colors.ink, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(24.dp), tint)
    }
}

@Composable
private fun ButtonBase(
    text: String, fill: Color, ink: Color, onClick: () -> Unit, modifier: Modifier, icon: ImageVector?, enabled: Boolean,
    edge: Color = Color.Transparent, height: Dp = 48.dp, wide: Boolean = true,
) {
    val shape = CircleShape
    Row(
        modifier.height(height).clip(shape).background(if (enabled) fill else colors.surface3).border(1.dp, edge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (wide) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (enabled) ink else colors.ink3
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint)
            Gap(8.dp)
        }
        T(text, Type.label, tint, maxLines = 1)
    }
}

/** The one main action of a screen, in the area's own colour. */
@Composable
fun Filled(text: String, fill: Color, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, ink: Color = colors.onArea, enabled: Boolean = true, height: Dp = 48.dp) =
    ButtonBase(text, fill, ink, onClick, modifier, icon, enabled, height = height)

@Composable
fun Tonal(text: String, tone: Tone, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    ButtonBase(text, tone.soft, tone.onSoft, onClick, modifier, icon, enabled)

@Composable
fun Outlined(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = 48.dp) =
    ButtonBase(text, colors.field, colors.ink, onClick, modifier, icon, true, edge = colors.outline, height = height)

@Composable
fun Plain(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) =
    ButtonBase(text, Color.Transparent, color, onClick, modifier, icon, true, wide = false)

@Composable
fun Spinner(color: Color = colors.ink2, size: Dp = 14.dp) =
    CircularProgressIndicator(Modifier.size(size), color = color, strokeWidth = 2.dp, trackColor = colors.surface3, strokeCap = StrokeCap.Round)

@Composable
fun Bar(fraction: Float?, color: Color, modifier: Modifier = Modifier) {
    val m = modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
    if (fraction == null) LinearProgressIndicator(m, color = color, trackColor = colors.surface3, strokeCap = StrokeCap.Round)
    else LinearProgressIndicator({ fraction.coerceIn(0f, 1f) }, m, color = color, trackColor = colors.surface3, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
}

enum class Status { READY, WORKING, FAILED, NOTHING }

@Composable
fun StatusChip(status: Status, tone: Tone, text: String? = null, area: Area? = null) {
    val (fill, ink) = when (status) {
        Status.WORKING -> tone.soft to tone.onSoft
        Status.FAILED -> colors.errorSoft to colors.onErrorSoft
        else -> colors.surface2 to colors.ink
    }
    Row(Modifier.height(24.dp).clip(CircleShape).background(fill).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        when (status) {
            Status.READY -> Box(Modifier.size(6.dp).clip(CircleShape).background(colors.ink))
            Status.WORKING -> if (area != null) Presence(PresenceState.Thinking, area, 16.dp) else Spinner(ink, 10.dp)
            Status.FAILED -> Box(Modifier.size(6.dp).clip(CircleShape).background(colors.error))
            Status.NOTHING -> Box(Modifier.size(7.dp).border(1.5.dp, colors.ink3, CircleShape))
        }
        Gap(6.dp)
        T(text ?: when (status) { Status.READY -> "Ready"; Status.WORKING -> "Working"; Status.FAILED -> "Failed"; Status.NOTHING -> "Nothing yet" }, Type.chip, ink)
    }
}

/** Small coloured label naming an area, as on chat rows. */
@Composable
fun AreaTag(area: Area) {
    val tone = colors.tone(area)
    Box(Modifier.clip(CircleShape).background(tone.soft).padding(horizontal = 8.dp, vertical = 3.dp)) {
        T(area.title, Type.chip, tone.onSoft)
    }
}

/** The assistant standing in an area: its orb at rest. */
@Composable
fun AreaTile(area: Area, size: Dp = 32.dp) = Presence(PresenceState.Idle, area, size)

/** Work in progress, in plain words: what is finished, what is under way, and a way to stop it. */
@Composable
fun StepsCard(title: String, run: Run, tone: Tone, footer: String? = null, onStop: (() -> Unit)? = null, modifier: Modifier = Modifier, area: Area = Area.MAIN) {
    Block(modifier) { Steps(title, run, tone, area, footer, onStop) }
}

/** The steps alone, for use inside a panel that is already glass. */
@Composable
fun Steps(title: String?, run: Run, tone: Tone, area: Area, footer: String? = null, onStop: (() -> Unit)? = null) {
    if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
        T(title, Type.title, modifier = Modifier.weight(1f))
        if (onStop != null) Plain("Stop", colors.ink, onStop, icon = Icons.stop)
    }
    run.steps.forEachIndexed { i, step ->
        val current = i == run.steps.lastIndex
        Row(Modifier.padding(top = if (i == 0 && title == null) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp), Alignment.Center) {
                if (current) Presence(PresenceState.Thinking, area, 20.dp) else Icon(Icons.check, null, Modifier.size(16.dp), tone.main)
            }
            Gap(10.dp)
            T(step, if (current) Type.body.copy(fontWeight = Type.label.fontWeight) else Type.body, if (current) colors.ink else colors.ink2)
        }
    }
    if (footer != null) {
        Gap(10.dp)
        T(footer, Type.small, colors.ink3)
    }
}

/** A failure said plainly, with the way out next to it. */
@Composable
fun FailCard(title: String, reason: String, onRetry: () -> Unit, onKeys: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Block(modifier) { Fail(title, reason, onRetry, onKeys) }
}

/** The failure of one piece of work. When only a key from another company could do it,
 *  this asks before using that key. */
@Composable
fun FailCard(v: app.daypath.View, task: String, title: String, modifier: Modifier = Modifier) {
    Block(modifier) { Fail(v, task, title) }
}

@Composable
fun Fail(v: app.daypath.View, task: String, title: String) {
    val backup = v.backups[task]
    Fail(
        title, v.errors[task].orEmpty() + if (backup != null) " \"${backup.second}\" is from another company. It is used only if you say so." else "",
        { v.act.retry(task) }, { v.nav.go(app.daypath.Route.Settings) },
        backup?.let { (id, label) -> "Retry with $label" to { v.act.retryWith(task, id) } },
    )
}

/** The failure alone, for use inside a panel that is already glass. */
@Composable
fun Fail(title: String, reason: String, onRetry: () -> Unit, onKeys: (() -> Unit)? = null, other: Pair<String, () -> Unit>? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Presence(PresenceState.Failed, Area.MAIN, 20.dp)
            Gap(10.dp)
            T(title, Type.title)
        }
        Gap(6.dp)
        T(reason, Type.body, colors.ink2)
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (other != null) Filled(other.first, colors.ink, other.second, ink = colors.onInk, icon = Icons.retry)
            else Tonal("Retry", Tone(colors.error, colors.errorSoft, colors.onErrorSoft), onRetry, icon = Icons.retry)
            if (onKeys != null) {
                Gap(8.dp)
                Plain("Check keys", colors.error, onKeys)
            }
        }
    }
}

/** Whether the phone has a network right now. It follows the connection as it comes and goes. */
@Composable
fun rememberOnline(): Boolean {
    val context = LocalContext.current
    var online by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val watch = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = manager?.activeNetwork != null }
        }
        online = runCatching { manager?.activeNetwork != null }.getOrDefault(true)
        runCatching { manager?.registerDefaultNetworkCallback(watch) }
        onDispose { runCatching { manager?.unregisterNetworkCallback(watch) } }
    }
    return online
}

/** One quiet line saying the phone is offline and what that means here. */
@Composable
fun OfflineNote(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.offline, null, Modifier.size(20.dp), colors.ink2)
        Gap(12.dp)
        T(text, Type.body, colors.ink2)
    }
}

/** A picture from the network on a quiet placeholder. Nothing is drawn when there is no address. */
@Composable
fun Photo(url: String, description: String, modifier: Modifier = Modifier, ratio: Float = 16f / 9f, radius: Dp = 14.dp, clear: Boolean = false) {
    if (url.isBlank()) return
    AsyncImage(
        model = url, contentDescription = description, contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(radius)).background(if (clear) Color.Transparent else colors.tone(Area.READ).soft),
    )
}

@Composable
fun Eyebrow(text: String, color: Color = colors.ink2, modifier: Modifier = Modifier) = T(text.lowercase().replaceFirstChar { it.uppercase() }, Type.eyebrow, color, modifier)

/** Text field in the design's shape: 52 dp high with a firm edge. Message fields are pills. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    style: TextStyle = Type.bodyL, lines: Int = 1, prefix: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    onDone: (() -> Unit)? = null, shape: Shape = RoundedCornerShape(18.dp), trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.heightIn(min = 52.dp).clip(shape).background(colors.field).border(1.dp, colors.outline2, shape).padding(start = 18.dp, end = if (trailing == null) 16.dp else 4.dp),
        verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (prefix != null) {
            T(prefix, style, colors.ink3)
            Gap(6.dp)
        }
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (value.isEmpty()) T(hint, style, colors.ink3, maxLines = lines)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(),
                textStyle = style.copy(color = colors.ink), cursorBrush = SolidColor(colors.ink),
                singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8,
                keyboardOptions = if (onDone != null) keyboard.copy(imeAction = ImeAction.Send) else keyboard,
                keyboardActions = KeyboardActions(onSend = { onDone?.invoke() }),
            )
        }
        trailing?.invoke()
    }
}

/** Opens the phone's own speech recognition and hands back what was said. Returns null
 *  where the phone has none, so the microphone is simply not shown. */
@Composable
fun rememberVoice(onHeard: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say it")
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!heard.isNullOrEmpty()) onHeard(heard)
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    if (!available) return null
    return { runCatching { launcher.launch(intent) } }
}

/** The message field with a microphone and a send button, used in every thread and on
 *  the list pages. What is spoken is written into the field to check before sending. */
@Composable
fun AskBar(
    hint: String, modifier: Modifier = Modifier, above: (@Composable () -> Unit)? = null,
    sendIcon: ImageVector = Icons.send, sendLabel: String = "Send", allowEmpty: Boolean = false, onSend: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val listen = rememberVoice { heard -> text = if (text.isBlank()) heard else text.trimEnd() + " " + heard }
    fun send() {
        val message = text.trim()
        if (message.isNotEmpty() || allowEmpty) {
            text = ""
            onSend(message)
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
      if (above != null) {
          above()
          Gap(8.dp)
      }
      Row(verticalAlignment = Alignment.Bottom) {
        Field(text, { text = it }, hint, Modifier.weight(1f), onDone = ::send, shape = CircleShape, trailing = if (listen == null) null else {
            { IconBtn(Icons.mic, "Speak", colors.ink, listen) }
        })
        Gap(8.dp)
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(colors.ink).clickable(role = Role.Button, onClickLabel = sendLabel, onClick = ::send),
            Alignment.Center,
        ) { Icon(sendIcon, sendLabel, Modifier.size(22.dp), colors.onInk) }
      }
    }
}

/** The model in use, shown above a message field. Tapping it lists every model the saved
 *  keys can reach, grouped by company. The choice applies to the whole app. */
@Composable
fun ModelChip(state: AppState, onPick: (String) -> Unit, onOpen: () -> Unit = {}) {
    val choices = KeyPool.choices(state)
    if (choices.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val chosen = state.profile.model
    val inUse = chosen.takeIf { model -> choices.any { it.first == Provider.ofModel(model) } && Provider.entries.none { it.id == model } }
        ?: choices.firstNotNullOfOrNull { it.second.firstOrNull() }
    Box {
        Row(
            Modifier.height(32.dp).glass(CircleShape, strong = true)
                .clickable(role = Role.Button, onClickLabel = "Choose the model") { open = true; onOpen() }
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderMark(inUse?.let(Provider::ofModel) ?: choices.first().first)
            Gap(8.dp)
            T(inUse?.let(::modelName) ?: "Loading models", Type.chip, colors.ink, maxLines = 1)
            Gap(4.dp)
            Icon(Icons.down, null, Modifier.size(16.dp), colors.ink2)
        }
        DropdownMenu(open, { open = false }, containerColor = colors.paper, shape = RoundedCornerShape(20.dp)) {
            choices.forEach { (provider, models) ->
                Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProviderMark(provider)
                    Gap(8.dp)
                    T(provider.title, Type.small.copy(fontWeight = Type.label.fontWeight), colors.ink2)
                }
                if (models.isEmpty()) T("Loading the list...", Type.small, colors.ink3, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                models.forEach { model ->
                    DropdownMenuItem(
                        text = { T(modelName(model), Type.bodyL, colors.ink) },
                        onClick = { open = false; onPick(model) },
                        trailingIcon = if (model == inUse) { { Icon(Icons.check, "In use", Modifier.size(18.dp), colors.ink) } } else null,
                    )
                }
            }
        }
    }
}

/** A model's id as a name to read: "claude-opus-5-5" becomes "Claude Opus 5.5". Other
 *  companies' ids are shown as they are. */
fun modelName(id: String): String {
    if (!id.startsWith("claude-")) return id
    val parts = id.removePrefix("claude-").split('-')
    val words = parts.filter { it.toIntOrNull() == null }.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    val version = parts.filter { it.toIntOrNull() != null && it.length < 4 }.joinToString(".")
    return "Claude $words $version".trim()
}

/** A company's mark: a plain letter on its colour. These are placeholders of our own, not the companies' logos. */
@Composable
fun ProviderMark(provider: Provider, size: Dp = 18.dp) {
    val (fill, letter) = when (provider) {
        Provider.CLAUDE -> ProviderColors.claude to "A"
        Provider.GEMINI -> ProviderColors.gemini to "G"
        Provider.OPENAI -> colors.ink to "O"
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(fill), Alignment.Center) {
        T(letter, Type.tab.copy(fontWeight = Type.label.fontWeight, fontSize = Type.tab.fontSize * (size / 18.dp)), if (provider == Provider.OPENAI) colors.onInk else ProviderColors.onMark)
    }
}

class Tab(val area: Area?, val label: String, val icon: ImageVector)

val Tabs = listOf(
    Tab(null, "Home", Icons.home),
    Tab(Area.READ, "Read", Icons.read),
    Tab(Area.TRAIN, "Train", Icons.train),
    Tab(Area.JOBS, "Jobs", Icons.jobs),
    Tab(Area.MAIN, "Chat", Icons.chat),
)

@Composable
fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).height(72.dp).glass(RoundedCornerShape(28.dp), strong = true)) {
        Tabs.forEachIndexed { i, tab ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab, onClick = { onSelect(i) }),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(tab.icon, null, Modifier.size(22.dp), if (on) colors.ink else colors.ink2)
                Gap(4.dp)
                T(tab.label, if (on) Type.tab.copy(fontWeight = Type.label.fontWeight) else Type.tab, if (on) colors.ink else colors.ink2)
                Gap(3.dp)
                // The chosen tab carries its area's dot.
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) colors.tone(tab.area ?: Area.MAIN).main else Color.Transparent))
            }
        }
    }
}

/** Screen heading with an optional back arrow and one action on the right. A tab's own
 *  screen passes its [area], which puts the area's dot before the name. */
@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, area: Area? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp).padding(start = if (onBack != null) 8.dp else 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconBtn(Icons.back, "Back", onClick = onBack)
            Gap(4.dp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (area != null) {
                    AreaDot(area)
                    Gap(8.dp)
                }
                T(title, Type.titleL, maxLines = 1)
            }
            if (subtitle != null) T(subtitle, Type.small, colors.ink2, maxLines = 1)
        }
        action?.invoke()
    }
}

/** Tabs as one glass pill, the chosen one raised, each with its count. */
@Composable
fun CountTabs(labels: List<Pair<String, Int>>, selected: Int, tone: Tone, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp).glass(CircleShape).padding(4.dp)) {
        labels.forEachIndexed { i, (label, count) ->
            val on = i == selected
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (on) colors.paper else Color.Transparent).clickable(role = Role.Tab) { onSelect(i) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                T(label, if (on) Type.body.copy(fontWeight = Type.label.fontWeight) else Type.body, if (on) colors.ink else colors.ink2)
                Gap(6.dp)
                T(count.toString(), Type.tab, if (on) colors.ink2 else colors.ink3)
            }
        }
    }
}

/** What a screen shows when there is nothing in it: what that means and the one thing to do. */
@Composable
fun Empty(area: Area, icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Presence(PresenceState.Idle, area, 120.dp)
        Gap(24.dp)
        T(title, Type.headline, align = TextAlign.Center)
        Gap(10.dp)
        T(text, Type.bodyL, colors.ink2, align = TextAlign.Center)
        if (action != null) {
            Gap(20.dp)
            action()
        }
    }
}
