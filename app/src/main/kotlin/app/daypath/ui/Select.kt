package app.daypath.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import app.daypath.data.Area

/** Text that can be picked out and asked about. Selecting some of it shows a small menu
 *  with "Ask about this" and "Copy"; the first hands the chosen words to [onAsk]. */
@Composable
fun Askable(area: Area, onAsk: (String) -> Unit, floating: Boolean = true, content: @Composable () -> Unit) {
    val ask by rememberUpdatedState(onAsk)
    var menu by remember { mutableStateOf<Rect?>(null) }
    var copy by remember { mutableStateOf<(() -> Unit)?>(null) }
    // The selection hands its text over only by "copying" it. While this is set, the copy
    // is caught here and never reaches the phone's clipboard.
    val catching = remember { booleanArrayOf(false) }
    fun caught(text: String) {
        catching[0] = false
        if (text.isNotBlank()) ask(text.trim())
    }

    val toolbar = remember {
        object : TextToolbar {
            override var status = TextToolbarStatus.Hidden
            override fun hide() {
                status = TextToolbarStatus.Hidden
                menu = null
            }
            override fun showMenu(rect: Rect, onCopyRequested: (() -> Unit)?, onPasteRequested: (() -> Unit)?, onCutRequested: (() -> Unit)?, onSelectAllRequested: (() -> Unit)?) {
                status = TextToolbarStatus.Shown
                copy = onCopyRequested
                menu = rect
            }
        }
    }
    val realManager = LocalClipboardManager.current
    val manager = remember(realManager) {
        object : ClipboardManager {
            override fun setText(annotatedString: AnnotatedString) {
                if (catching[0]) caught(annotatedString.text) else realManager.setText(annotatedString)
            }
            override fun getText(): AnnotatedString? = realManager.getText()
        }
    }
    val realClipboard = LocalClipboard.current
    val clipboard = remember(realClipboard) {
        object : Clipboard {
            override suspend fun getClipEntry(): ClipEntry? = realClipboard.getClipEntry()
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                if (catching[0]) caught(clipEntry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty())
                else realClipboard.setClipEntry(clipEntry)
            }
            override val nativeClipboard get() = realClipboard.nativeClipboard
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides toolbar, LocalClipboardManager provides manager, LocalClipboard provides clipboard) {
        SelectionContainer { content() }
    }
    val at = menu ?: return
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val shown = @Composable { SelectMenu(area, onAsk = { catching[0] = true; copy?.invoke() }, onCopy = { catching[0] = false; copy?.invoke() }) }
    // The menu floats over the selection. Tests draw it in place, having no window to float it in.
    if (floating) Popup(popupPositionProvider = remember(at, gap) { AboveSelection(at, gap) }) { shown() } else shown()
}

/** Puts the menu above the selected words, or below them when there is no room above. */
private class AboveSelection(val selection: Rect, val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (selection.center.x - popupContentSize.width / 2f).toInt().coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap))
        val above = selection.top.toInt() - popupContentSize.height - gap
        return IntOffset(x, if (above > gap * 4) above else selection.bottom.toInt() + gap * 3)
    }
}

@Composable
fun SelectMenu(area: Area, onAsk: () -> Unit, onCopy: () -> Unit) {
    Row(
        Modifier.padding(4.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(colors.snack).height(48.dp).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.height(40.dp).clip(CircleShape).background(colors.onSnack.copy(alpha = 0.14f)).clickable(role = Role.Button, onClick = onAsk).padding(start = 8.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Presence(PresenceState.Idle, area, 22.dp)
            Gap(8.dp)
            T("Ask about this", Type.label, colors.onSnack)
        }
        Box(Modifier.height(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onCopy).padding(horizontal = 14.dp), Alignment.Center) {
            T("Copy", Type.label, colors.onSnack)
        }
    }
}

/** The words a question is about, shown above the message box or above the question. */
@Composable
fun QuoteLine(quote: String, modifier: Modifier = Modifier, onClear: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(colors.read.soft).border(1.dp, colors.hair, shape).padding(start = 12.dp, end = if (onClear == null) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.quote, null, Modifier.size(16.dp), colors.ink2)
        Gap(8.dp)
        T("\u201c$quote\u201d", Type.cardBody.copy(fontStyle = FontStyle.Italic, fontSize = Type.body.fontSize, lineHeight = Type.body.lineHeight), colors.ink, Modifier.weight(1f).padding(vertical = 10.dp), maxLines = 2)
        if (onClear != null) IconBtn(Icons.close, "Remove the quote", colors.ink2, onClear)
    }
}

/** Splits a stored question into the words it quotes, if any, and the question itself. */
fun quoteOf(message: String): Pair<String, String> {
    val text = message.replace(Regex("^On \".*?\": "), "")
    Regex("^Explain this part: \u201c(.*)\u201d$", RegexOption.DOT_MATCHES_ALL).find(text)?.let { return it.groupValues[1] to "" }
    Regex("^\u201c(.*?)\u201d\n(.*)$", RegexOption.DOT_MATCHES_ALL).find(text)?.let { return it.groupValues[1] to it.groupValues[2] }
    return "" to text
}
