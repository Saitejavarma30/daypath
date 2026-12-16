package app.daypath.ui

import android.content.Intent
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

/** A white block with a hairline edge: the list card of the design. */
@Composable
fun Block(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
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
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(height).clip(shape).background(if (enabled) fill else colors.surface3).border(1.dp, edge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (wide) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (enabled) ink else colors.ink3
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint)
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
    ButtonBase(text, colors.surface, colors.ink, onClick, modifier, icon, true, edge = colors.outline, height = height)

@Composable
fun Plain(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) =
    ButtonBase(text, Color.Transparent, color, onClick, modifier, icon, true, wide = false)

@Composable
fun Spinner(color: Color = colors.ink2, size: Dp = 14.dp) =
    CircularProgressIndicator(Modifier.size(size), color = color, strokeWidth = 2.dp, trackColor = colors.outline, strokeCap = StrokeCap.Round)

@Composable
fun Bar(fraction: Float?, color: Color, modifier: Modifier = Modifier) {
    val m = modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
    if (fraction == null) LinearProgressIndicator(m, color = color, trackColor = colors.surface3, strokeCap = StrokeCap.Round)
    else LinearProgressIndicator({ fraction.coerceIn(0f, 1f) }, m, color = color, trackColor = colors.surface3, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
}

enum class Status { READY, WORKING, FAILED, NOTHING }

@Composable
fun StatusChip(status: Status, tone: Tone, text: String? = null) {
    val (fill, ink) = when (status) {
        Status.READY -> tone.soft to tone.onSoft
        Status.FAILED -> colors.errorSoft to colors.onErrorSoft
        else -> colors.surface2 to colors.ink2
    }
    Row(Modifier.height(24.dp).clip(RoundedCornerShape(8.dp)).background(fill).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        when (status) {
            Status.READY -> Box(Modifier.size(6.dp).clip(CircleShape).background(tone.main))
            Status.WORKING -> Spinner(colors.ink2, 10.dp)
            Status.FAILED -> Icon(Icons.alert, null, Modifier.size(14.dp), ink)
            Status.NOTHING -> Box(Modifier.size(7.dp).border(1.5.dp, colors.ink3, CircleShape))
        }
        Gap(6.dp)
        T(text ?: when (status) { Status.READY -> "Ready"; Status.WORKING -> "Working"; Status.FAILED -> "Failed"; Status.NOTHING -> "Nothing yet" }, Type.eyebrow.copy(letterSpacing = TextStyle.Default.letterSpacing), ink)
    }
}

/** Small coloured label naming an area, as on chat rows. */
@Composable
fun AreaTag(area: Area) {
    val tone = colors.tone(area)
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(tone.soft).padding(horizontal = 7.dp, vertical = 3.dp)) {
        T(area.title, Type.eyebrow.copy(letterSpacing = TextStyle.Default.letterSpacing), tone.onSoft)
    }
}

/** The 32 dp tile with an area's icon. */
@Composable
fun AreaTile(area: Area, size: Dp = 32.dp) {
    val tone = colors.tone(area)
    Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(tone.soft), Alignment.Center) {
        Icon(areaIcon(area), null, Modifier.size(size * 0.58f), tone.main)
    }
}

/** Work in progress, in plain words: what is finished, what is under way, and a way to stop it. */
@Composable
fun StepsCard(title: String, run: Run, tone: Tone, footer: String? = null, onStop: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Block(modifier, radius = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spinner(tone.main, 16.dp)
            Gap(10.dp)
            T(title, Type.label, modifier = Modifier.weight(1f))
            if (onStop != null) Plain("Stop", colors.ink, onStop, icon = Icons.stop)
        }
        run.steps.forEachIndexed { i, step ->
            val current = i == run.steps.lastIndex
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (current) Spinner(tone.main, 16.dp) else Icon(Icons.check, null, Modifier.size(16.dp), tone.main)
                Gap(12.dp)
                T(step, if (current) Type.label else Type.body, if (current) colors.ink else colors.ink2)
            }
        }
        if (footer != null) {
            Gap(12.dp)
            T(footer, Type.small, colors.ink3)
        }
    }
}

/** A failure said plainly, with the way out next to it. */
@Composable
fun FailCard(title: String, reason: String, onRetry: () -> Unit, onKeys: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Block(modifier, radius = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.alert, null, Modifier.size(20.dp), colors.error)
            Gap(10.dp)
            T(title, Type.title)
        }
        Gap(6.dp)
        T(reason, Type.body, colors.ink2)
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tonal("Retry", Tone(colors.error, colors.errorSoft, colors.onErrorSoft), onRetry, icon = Icons.retry)
            if (onKeys != null) {
                Gap(8.dp)
                Plain("Check keys", colors.error, onKeys)
            }
        }
    }
}

/** A picture from the network on a quiet placeholder. Nothing is drawn when there is no address. */
@Composable
fun Photo(url: String, description: String, modifier: Modifier = Modifier, ratio: Float = 16f / 9f, radius: Dp = 14.dp) {
    if (url.isBlank()) return
    AsyncImage(
        model = url, contentDescription = description, contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(radius)).background(colors.surface2),
    )
}

@Composable
fun Eyebrow(text: String, color: Color = colors.ink3, modifier: Modifier = Modifier) = T(text.uppercase(), Type.eyebrow, color, modifier)

/** Text field in the design's shape: 52 dp, 16 dp corners, a firm edge. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    style: TextStyle = Type.bodyL, lines: Int = 1, prefix: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    onDone: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.heightIn(min = 52.dp).clip(shape).background(colors.surface).border(1.5.dp, colors.outline2, shape).padding(start = 16.dp, end = if (trailing == null) 16.dp else 4.dp),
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
fun AskBar(hint: String, modifier: Modifier = Modifier, above: (@Composable () -> Unit)? = null, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val listen = rememberVoice { heard -> text = if (text.isBlank()) heard else text.trimEnd() + " " + heard }
    fun send() {
        val message = text.trim()
        if (message.isNotEmpty()) {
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
        Field(text, { text = it }, hint, Modifier.weight(1f), onDone = ::send, trailing = if (listen == null) null else {
            { IconBtn(Icons.mic, "Speak", colors.ink2, listen) }
        })
        Gap(8.dp)
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(colors.ink).clickable(role = Role.Button, onClickLabel = "Send", onClick = ::send),
            Alignment.Center,
        ) { Icon(Icons.send, "Send", Modifier.size(24.dp), colors.onInk) }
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
            Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surface3)
                .clickable(role = Role.Button, onClickLabel = "Choose the model") { open = true; onOpen() }
                .padding(start = 12.dp, end = 8.dp).height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(inUse ?: "Loading models", Type.small, colors.ink2, maxLines = 1)
            Gap(4.dp)
            Icon(Icons.chevron, null, Modifier.size(14.dp).rotate(90f), colors.ink3)
        }
        DropdownMenu(open, { open = false }, containerColor = colors.surface) {
            choices.forEach { (provider, models) ->
                Eyebrow(provider.title, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp))
                if (models.isEmpty()) T("Loading the list. Open this again in a moment.", Type.small, colors.ink3, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                models.forEach { model ->
                    DropdownMenuItem(
                        text = { T(model, Type.bodyL, colors.ink) },
                        onClick = { open = false; onPick(model) },
                        trailingIcon = if (model == inUse) { { Icon(Icons.check, "In use", Modifier.size(18.dp), colors.ink) } } else null,
                    )
                }
            }
        }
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
    Column(Modifier.fillMaxWidth().background(colors.surface2)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            Tabs.forEachIndexed { i, tab ->
                val on = i == selected
                val tone = tab.area?.takeIf { it != Area.MAIN }?.let { colors.tone(it) }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab, onClick = { onSelect(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (on) tone?.soft ?: colors.surface3 else Color.Transparent), Alignment.Center) {
                        Icon(tab.icon, null, Modifier.size(24.dp), if (on) tone?.onSoft ?: colors.ink else colors.ink2)
                    }
                    Gap(4.dp)
                    T(tab.label, if (on) Type.eyebrow.copy(letterSpacing = TextStyle.Default.letterSpacing) else Type.small.copy(fontSize = Type.eyebrow.fontSize), if (on) colors.ink else colors.ink2)
                }
            }
        }
    }
}

/** Screen heading with an optional back arrow and one action on the right. */
@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(start = if (onBack != null) 8.dp else 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconBtn(Icons.back, "Back", onClick = onBack)
            Gap(4.dp)
        }
        Column(Modifier.weight(1f)) {
            T(title, Type.titleL, maxLines = 1)
            if (subtitle != null) T(subtitle, Type.small, colors.ink3, maxLines = 1)
        }
        action?.invoke()
    }
}

/** Text tabs with a count beside each and a rule under the chosen one. */
@Composable
fun CountTabs(labels: List<Pair<String, Int>>, selected: Int, tone: Tone, onSelect: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            labels.forEachIndexed { i, (label, count) ->
                val on = i == selected
                Column(Modifier.weight(1f).clickable(role = Role.Tab) { onSelect(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(label, if (on) Type.label else Type.body, if (on) colors.ink else colors.ink2)
                        Gap(6.dp)
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (on) tone.soft else colors.surface2).padding(horizontal = 6.dp, vertical = 1.dp)) {
                            T(count.toString(), Type.eyebrow.copy(letterSpacing = TextStyle.Default.letterSpacing), if (on) tone.onSoft else colors.ink3)
                        }
                    }
                    Box(Modifier.width(72.dp).height(3.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(if (on) tone.main else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
    }
}

/** What a screen shows when there is nothing in it: what that means and the one thing to do. */
@Composable
fun Empty(area: Area, icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val tone = colors.tone(area)
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(tone.soft), Alignment.Center) { Icon(icon, null, Modifier.size(32.dp), tone.main) }
        Gap(24.dp)
        T(title, Type.headline, align = TextAlign.Center)
        Gap(12.dp)
        T(text, Type.bodyL, colors.ink2, align = TextAlign.Center)
        if (action != null) {
            Gap(20.dp)
            action()
        }
    }
}
