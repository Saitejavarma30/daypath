package app.daypath.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Where the app's photos come from. Reading cards use the lead picture of a Wikipedia
 *  article, which is freely licensed. Exercises use the public-domain Free Exercise DB. */
object Pictures {
    const val USER_AGENT = "Daypath/2 (personal Android app)"

    class Found(val url: String, val article: String)

    /** The lead picture of the best-matching Wikipedia article, or null. */
    suspend fun wikipedia(query: String): Found? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null
        runCatching {
            val address = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrlimit=1" +
                "&prop=pageimages&piprop=thumbnail&pithumbsize=900&format=json&gsrsearch=" +
                URLEncoder.encode(query.trim(), "UTF-8")
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            try {
                parse(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    fun parse(body: String): Found? {
        val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return null
        val page = pages.values.firstOrNull()?.jsonObject ?: return null
        val source = page["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content ?: return null
        // Flags, logos and icons are poor illustrations; photos and diagrams are what is wanted.
        if (source.contains(".svg", ignoreCase = true) && Regex("(?i)flag|logo|icon|symbol").containsMatchIn(source)) return null
        return Found(source, page["title"]?.jsonPrimitive?.content.orEmpty())
    }

    /** Two photos per exercise: the start and the end of the movement. */
    fun exercise(id: String, frame: Int): String =
        "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/$id/$frame.jpg"
}

/** The exercises the coach can pick from when it wants a photo: machines, cables, cardio
 *  machines and a few floor movements. One per line in assets/exercises.tsv. */
class Catalogue(context: Context) {
    class Entry(val id: String, val name: String, val equipment: String, val category: String, val muscle: String)

    val entries: List<Entry> = context.assets.open("exercises.tsv").bufferedReader().useLines { lines ->
        lines.map { it.split('\t') }.filter { it.size >= 5 }.map { Entry(it[0], it[1], it[2], it[3], it[4]) }.toList()
    }
    private val ids = entries.map { it.id }.toSet()

    fun has(id: String) = id in ids

    /** Grouped for the prompt, so the list stays short: "id = name" under each heading. */
    fun forPrompt(): String = entries
        .groupBy { if (it.category == "cardio") "cardio" else "${it.equipment}, ${it.muscle}" }
        .toSortedMap()
        .entries.joinToString("\n") { (group, list) -> "$group: " + list.joinToString("; ") { it.id } }
}
