package app.aokuvue.android

import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class MediaTitle(val id: Int, val title: String, val type: String, val cover: String,
    val description: String, val format: String, val status: String, val count: Int, val score: Int) {
    fun json() = JSONObject().put("id", id).put("title", title).put("type", type)
        .put("cover", cover).put("description", description).put("format", format)
        .put("status", status).put("count", count).put("score", score)
    companion object {
        fun fromSaved(o: JSONObject) = MediaTitle(o.getInt("id"), o.getString("title"),
            o.getString("type"), o.optString("cover"), o.optString("description"),
            o.optString("format"), o.optString("status"), o.optInt("count"), o.optInt("score"))
        fun fromApi(o: JSONObject): MediaTitle {
            val t = o.getJSONObject("title")
            val title = listOf("english", "romaji", "native").map { t.optString(it, "") }
                .firstOrNull { it.isNotBlank() && it != "null" } ?: "Untitled"
            val type = o.getString("type")
            return MediaTitle(o.getInt("id"), title, type,
                o.optJSONObject("coverImage")?.optString("large", "") ?: "",
                o.optString("description", "").let { if (it == "null") "" else it },
                o.optString("format", "").replace('_', ' '), o.optString("status", "").replace('_', ' '),
                o.optInt(if (type == "ANIME") "episodes" else "chapters"), o.optInt("averageScore"))
        }
    }
}

data class CatalogPage(val titles: List<MediaTitle>, val hasNext: Boolean)

class Catalog {
    fun load(type: String, search: String, page: Int): CatalogPage {
        require(type == "ANIME" || type == "MANGA")
        val query = """
            query Catalog(${'$'}type: MediaType!, ${'$'}search: String, ${'$'}page: Int!, ${': [MediaSort]) {
              Page(page: ${'$'}page, perPage: 20) {
                pageInfo { hasNextPage }
                media(type: ${'$'}type, search: ${'$'}search, sort: ${'$'}sort, isAdult: false) {
                  id type title { english romaji native } coverImage { large }
                  description(asHtml: false) format status episodes chapters averageScore
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject().put("type", type).put("page", page)
            .put("sort", JSONArray().put(if (search.isBlank()) "TRENDING_DESC" else "SEARCH_MATCH"))
        if (search.isNotBlank()) variables.put("search", search)
        val connection = URL("https://graphql.anilist.co").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(JSONObject().put("query", query).put("variables", variables).toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException(if (status == 429) "AniList rate limit reached. Try again later." else "AniList returned HTTP $status.")
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (response.has("errors")) throw IllegalStateException("AniList could not complete this request.")
            val result = response.getJSONObject("data").getJSONObject("Page")
            val media = result.getJSONArray("media")
            return CatalogPage((0 until media.length()).map { MediaTitle.fromApi(media.getJSONObject(it)) },
                result.getJSONObject("pageInfo").getBoolean("hasNextPage"))
        } finally { connection.disconnect() }
    }
}
}sort: [MediaSort]) {
              Page(page: $page, perPage: 20) {
                pageInfo { hasNextPage }
                media(type: $type, search: $search, sort: ${', isAdult: false) {
                  id type title { english romaji native } coverImage { large }
                  description(asHtml: false) format status episodes chapters averageScore
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject().put("type", type).put("page", page)
            .put("sort", JSONArray().put(if (search.isBlank()) "TRENDING_DESC" else "SEARCH_MATCH"))
        if (search.isNotBlank()) variables.put("search", search)
        val connection = URL("https://graphql.anilist.co").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(JSONObject().put("query", query).put("variables", variables).toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException(if (status == 429) "AniList rate limit reached. Try again later." else "AniList returned HTTP $status.")
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (response.has("errors")) throw IllegalStateException("AniList could not complete this request.")
            val result = response.getJSONObject("data").getJSONObject("Page")
            val media = result.getJSONArray("media")
            return CatalogPage((0 until media.length()).map { MediaTitle.fromApi(media.getJSONObject(it)) },
                result.getJSONObject("pageInfo").getBoolean("hasNextPage"))
        } finally { connection.disconnect() }
    }
}
}sort, isAdult: false) {
                  id type title { english romaji native } coverImage { large }
                  description(asHtml: false) format status episodes chapters averageScore
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject().put("type", type).put("page", page)
            .put("sort", JSONArray().put(if (search.isBlank()) "TRENDING_DESC" else "SEARCH_MATCH"))
        if (search.isNotBlank()) variables.put("search", search)
        val connection = URL("https://graphql.anilist.co").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(JSONObject().put("query", query).put("variables", variables).toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException(if (status == 429) "AniList rate limit reached. Try again later." else "AniList returned HTTP $status.")
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (response.has("errors")) throw IllegalStateException("AniList could not complete this request.")
            val result = response.getJSONObject("data").getJSONObject("Page")
            val media = result.getJSONArray("media")
            return CatalogPage((0 until media.length()).map { MediaTitle.fromApi(media.getJSONObject(it)) },
                result.getJSONObject("pageInfo").getBoolean("hasNextPage"))
        } finally { connection.disconnect() }
    }
}
