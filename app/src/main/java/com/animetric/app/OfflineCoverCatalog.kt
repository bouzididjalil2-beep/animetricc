package com.animetric.app

import android.content.Context

/** Resolves catalogue covers to bundled image files; remote URLs are fallback only. */
object OfflineCoverCatalog {
    @Volatile private var cachedIds: Set<Int>? = null

    private fun ids(context: Context): Set<Int> {
        cachedIds?.let { return it }
        return synchronized(this) {
            cachedIds ?: run {
                val loaded = try {
                    context.assets.open("anime-covers-index.txt")
                        .bufferedReader(Charsets.UTF_8).useLines { lines ->
                            lines.mapNotNull { it.trim().toIntOrNull() }.toSet()
                        }
                } catch (_: Exception) {
                    emptySet()
                }
                cachedIds = loaded
                loaded
            }
        }
    }

    fun imageModel(context: Context, malId: Int, fallbackUrl: String): String {
        return if (malId > 0 && malId in ids(context)) {
            "file:///android_asset/anime-covers/$malId.webp"
        } else {
            fallbackUrl
        }
    }
}
