package app.daypath.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's own icon set: 24 dp grid, 1.75 dp stroke, round caps and joins. */
object Icons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    /** [stroked] paths are outlines; [filled] paths are solid shapes such as dots. */
    private fun icon(name: String, stroked: List<String> = emptyList(), filled: List<String> = emptyList()): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        stroked.forEach {
            builder.addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        filled.forEach { builder.addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
        return builder.build()
    }

    private const val BOOKMARK = "M7 4h10a1 1 0 0 1 1 1v15l-6-4-6 4V5a1 1 0 0 1 1-1z"

    val home = icon("home", listOf("M4 10.5 12 4l8 6.5V19a1 1 0 0 1-1 1h-4.5v-5.5h-5V20H5a1 1 0 0 1-1-1z"))
    val read = icon("read", listOf("M8.5 3.5H18a1.5 1.5 0 0 1 1.5 1.5v12", rect(4.5f, 7f, 11.5f, 13.5f, 1.5f), "M7.5 11.5h5.5M7.5 15h4"))
    val train = icon("train", listOf("M6.5 7v10M3.5 9.5v5M17.5 7v10M20.5 9.5v5M6.5 12h11"))
    val jobs = icon("jobs", listOf(rect(3.5f, 7f, 17f, 13f, 2f), "M9 7V5.5A1.5 1.5 0 0 1 10.5 4h3A1.5 1.5 0 0 1 15 5.5V7M3.5 12.5h17"))
    val chat = icon("chat", listOf("M5 4.5h14a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-8.5L6 20v-3.5H5a1 1 0 0 1-1-1v-10a1 1 0 0 1 1-1z"))
    val settings = icon("settings", listOf("M4 7h8.5M17.5 7H20M4 17h2.5M11.5 17H20", circle(15f, 7f, 2.25f), circle(9f, 17f, 2.25f)))
    val keep = icon("keep", listOf(BOOKMARK))
    val kept = icon("kept", listOf(BOOKMARK), listOf(BOOKMARK))
    val unclear = icon("unclear", listOf(circle(12f, 12f, 8.5f), "M9.75 9.6a2.3 2.3 0 1 1 3.25 2.1c-.6.3-1 .85-1 1.5v.4"), listOf(circle(12f, 16.6f, 0.9f)))
    val check = icon("check", listOf("M5 12.5l4.5 4.5L19 7.5"))
    val applied = icon("applied", listOf(circle(12f, 12f, 8.5f), "M8.5 12.3l2.4 2.4 4.6-4.7"))
    val close = icon("close", listOf("M6 6l12 12M18 6 6 18"))
    val hide = icon("hide", listOf("M3.5 3.5l17 17", "M10.5 6.1A9.5 9.5 0 0 1 12 6c5 0 8.3 4.3 9.3 6a15 15 0 0 1-2.8 3.4M6.6 7.7C4.7 9 3.4 10.7 2.7 12c1 1.7 4.3 6 9.3 6a9.4 9.4 0 0 0 4.2-1", "M9.9 9.9a3 3 0 0 0 4.2 4.2"))
    val open = icon("open", listOf("M14 4h6v6M20 4l-8.5 8.5M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"))
    val retry = icon("retry", listOf("M4.5 12a7.5 7.5 0 1 0 2.2-5.3", "M4.5 4.5v4h4"))
    val search = icon("search", listOf(circle(11f, 11f, 6.5f), "M16 16l4.5 4.5"))
    val send = icon("send", listOf("M12 19V5M6 11l6-6 6 6"))
    val plus = icon("plus", listOf("M12 5v14M5 12h14"))
    val back = icon("back", listOf("M19 12H5M11 6l-6 6 6 6"))
    val next = icon("next", listOf("M5 12h14M13 6l6 6-6 6"))
    val more = icon("more", filled = listOf(circle(12f, 5.5f, 1.5f), circle(12f, 12f, 1.5f), circle(12f, 18.5f, 1.5f)))
    val rest = icon("rest", listOf(circle(12f, 13.5f, 7f), "M12 10v3.5l2.2 1.6M9.5 3.5h5"))
    val note = icon("note", listOf("M5 19l1-4L16 5l3 3L9 18z", "M14 7l3 3"))
    val history = icon("history", listOf("M4 12a8 8 0 1 0 2.4-5.7", "M4 4.5v4h4M12 8v4.5l3 2"))
    val chevron = icon("chevron", listOf("M9.5 6l6 6-6 6"))
    val library = icon("library", listOf("M12 4l8 4-8 4-8-4z", "M4 12l8 4 8-4M4 16l8 4 8-4"))
    val stop = icon("stop", listOf(rect(7f, 7f, 10f, 10f, 1.5f)))
    val alert = icon("alert", listOf(circle(12f, 12f, 8.5f), "M12 7.8v5"), listOf(circle(12f, 16.2f, 0.9f)))
    val location = icon("location", listOf("M12 20.5s-6.5-5.8-6.5-10.7a6.5 6.5 0 0 1 13 0c0 4.9-6.5 10.7-6.5 10.7z", circle(12f, 9.8f, 2.3f)))
    val copy = icon("copy", listOf(rect(8.5f, 8.5f, 11.5f, 11.5f, 1.5f), "M15.5 8.5V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v9.5a1 1 0 0 0 1 1h3.5"))
    val todo = icon("todo", listOf("M9.5 7h10M9.5 12h10M9.5 17h10"), listOf(circle(5f, 7f, 1.4f), circle(5f, 12f, 1.4f), circle(5f, 17f, 1.4f)))
    val tracker = icon("tracker", listOf("M3.5 13h3.5l2.5-6 4 11 2.5-5h4.5"))
    val expand = icon("expand", listOf("M14 4h6v6M10 20H4v-6M20 4l-6.5 6.5M4 20l6.5-6.5"))
    val quote = icon("quote", listOf("M5 17c0-4 1.3-7.2 4.5-9M13 17c0-4 1.3-7.2 4.5-9"), listOf(circle(7f, 16f, 2f), circle(15f, 16f, 2f)))
    val down = icon("down", listOf("M6 9.5l6 6 6-6"))
    val offline = icon("offline", listOf("M3.5 3.5l17 17", "M8.5 8.8A8.6 8.6 0 0 0 4.5 11M2 8.3a13 13 0 0 1 3.4-2.3M10.7 5.1A13 13 0 0 1 22 8.3M15.6 11.2a8.6 8.6 0 0 1 3.9 2.3M7.4 14.4a5 5 0 0 1 4.3-1.4"), listOf(circle(12f, 18.3f, 0.9f)))
    val mic = icon("mic", listOf("M12 4a3 3 0 0 1 3 3v4a3 3 0 0 1-6 0V7a3 3 0 0 1 3-3z", "M6 11a6 6 0 0 0 12 0M12 17v3.5"))
    val trash = icon("trash", listOf("M5 7h14M10 7V5h4v2M7 7l1 13h8l1-13"))
    val paste = icon("paste", listOf(rect(5f, 5f, 14f, 16f, 1.5f), "M9 5V3.5h6V5M9 11h6M9 15h4"))

    /** The Daypath mark: a D drawn as one open stroke, with a dot where the line goes next. */
    fun mark(ink: Color, dot: Color): ImageVector = ImageVector.Builder("mark", 24.dp, 24.dp, 48f, 48f).apply {
        addPath(addPathNodes("M10 44V10h12a16 16 0 0 1 16 16"), stroke = SolidColor(ink), strokeLineWidth = 8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        addPath(addPathNodes(circle(30f, 39.9f, 5.4f)), fill = SolidColor(dot))
    }.build()
}
