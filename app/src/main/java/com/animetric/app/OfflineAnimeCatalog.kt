package com.animetric.app

import android.content.Context
import org.json.JSONArray
import java.util.Locale

/**
 * Offline searchable anime index bundled with the app.
 * Source: https://github.com/subhajeetch-fl/anime-mapper (MIT License).
 */
object OfflineAnimeCatalog {
    private data class Entry(
        val anime: CatalogAnime,
        val terms: List<String>,
        val position: Int
    )

    @Volatile private var cachedEntries: List<Entry>? = null

    fun search(context: Context, query: String, limit: Int = 40): List<CatalogAnime> {
        val needle = normalize(query)
        if (needle.length < 2) return emptyList()
        val entries = cachedEntries ?: synchronized(this) {
            cachedEntries ?: load(context).also { cachedEntries = it }
        }
        return entries.asSequence()
            .mapNotNull { entry ->
                val rank = when {
                    entry.terms.any { normalize(it) == needle } -> 0
                    entry.terms.any { normalize(it).startsWith(needle) } -> 1
                    entry.terms.any { normalize(it).contains(needle) } -> 2
                    else -> return@mapNotNull null
                }
                rank to entry
            }
            .sortedWith(compareBy<Pair<Int, Entry>> { it.first }.thenBy { it.second.position })
            .take(limit)
            .map { it.second.anime }
            .toList()
    }

    private fun load(context: Context): List<Entry> {
        val raw = context.assets.open("anime-index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(raw)
        val result = ArrayList<Entry>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optInt("id", 0)
            val title = item.optString("title", "").takeUnless { it.isBlank() || it == "null" } ?: continue
            val type = item.optString("type", "").takeUnless { it == "null" }.orEmpty()
            if (type.equals("Hentai", ignoreCase = true)) continue
            val romaji = item.optString("romajiTitle", "").takeUnless { it == "null" }.orEmpty()
            val native = item.optString("nativeTitle", "").takeUnless { it == "null" }.orEmpty()
            val image = item.optString("image", "").takeUnless { it == "null" }.orEmpty()
            val score = item.optDouble("score", 0.0)
            val anime = CatalogAnime(
                title = title,
                japaneseTitle = native,
                episodes = item.optInt("episodeCount", 0),
                imageUrl = image,
                malId = id,
                year = item.optInt("year", 0),
                format = type,
                score = score
            )
            result += Entry(anime, listOf(title, romaji, native).filter { it.isNotBlank() }, i)
        }
        return result
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
