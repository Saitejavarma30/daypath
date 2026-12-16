package app.daypath.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One accent on black and white. See .claude/skills/ai-tells-check for why. */
object Ink {
    val accentLight = Color(0xFF0F5C4D)
    val accentDark = Color(0xFF6BC7B0)
    val shape = RoundedCornerShape(2.dp)
}

private val light = lightColorScheme(
    primary = Ink.accentLight,
    onPrimary = Color.White,
    background = Color.White,
    onBackground = Color(0xFF141615),
    surface = Color.White,
    onSurface = Color(0xFF141615),
    onSurfaceVariant = Color(0xFF5F6663),
    outline = Color(0xFF8A908D),
    outlineVariant = Color(0xFFD9DCDA),
    error = Color(0xFFB3261E),
)

private val dark = darkColorScheme(
    primary = Ink.accentDark,
    onPrimary = Color(0xFF06231D),
    background = Color(0xFF111312),
    onBackground = Color(0xFFECEDEA),
    surface = Color(0xFF111312),
    onSurface = Color(0xFFECEDEA),
    onSurfaceVariant = Color(0xFF9AA19E),
    outline = Color(0xFF6E7572),
    outlineVariant = Color(0xFF2C302E),
    error = Color(0xFFF2B8B5),
)

private val type = Typography().let { base ->
    base.copy(
        headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
        labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    )
}

@Composable
fun DaypathTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = type, content = content)
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = modifier)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
fun Rule(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun Gap(height: Int) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = Ink.shape,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    ) { Text(text) }
}

@Composable
fun LineButton(text: String, modifier: Modifier = Modifier, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = Ink.shape,
        modifier = modifier,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) colors.primary else Color.Transparent,
            contentColor = if (selected) colors.onPrimary else colors.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) { Text(text) }
}

@Composable
fun PlainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier, shape = Ink.shape, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Text(text)
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    help: String = "",
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = if (help.isEmpty()) null else ({ Text(help) }),
        modifier = modifier.fillMaxWidth(),
        shape = Ink.shape,
        singleLine = lines == 1,
        minLines = lines,
        keyboardOptions = keyboard,
    )
}

@Composable
fun ErrorLine(text: String?) {
    if (text.isNullOrBlank()) return
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
}

/** A row of text choices with an underline on the selected one. */
@Composable
fun Choices(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        options.forEachIndexed { i, option ->
            val on = i == selected
            TextButton(onClick = { onSelect(i) }, shape = Ink.shape, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Text(
                    option,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
            if (i < options.lastIndex) Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
fun Working(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { Muted(text) }
}
