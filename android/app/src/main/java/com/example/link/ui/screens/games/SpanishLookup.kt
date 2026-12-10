package com.example.link.ui.screens.games

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal enum class SpanishLookup { FOUND, MISSING, UNAVAILABLE }

internal suspend fun findSpanishWord(spelling: String): SpanishLookup = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(spelling.lowercase(), "UTF-8")
    val url = URI.create("https://es.wiktionary.org/w/api.php?action=parse&prop=sections&format=json&formatversion=2&redirects=1&page=$encoded").toURL()
    runCatching {
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 3000
            connection.readTimeout = 4000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "GUARDIAN/1.0 (https://github.com/I-gabx-I/Link)")
            val payload = connection.inputStream.bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonObject }
            val sections = payload["parse"]?.jsonObject?.get("sections")?.jsonArray
            when {
                sections != null -> if (sections.any { it.jsonObject["anchor"]?.jsonPrimitive?.content == "Español" }) {
                    SpanishLookup.FOUND
                } else SpanishLookup.MISSING
                payload["error"]?.jsonObject?.get("code")?.jsonPrimitive?.content == "missingtitle" -> SpanishLookup.MISSING
                else -> SpanishLookup.UNAVAILABLE
            }
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(SpanishLookup.UNAVAILABLE)
}
