package app.aokuvue.android

import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class AniListAccount(private val token: String) {
    data class Viewer(val id: Int, val name: String)
    data class RemoteEntry(val media: MediaTitle, val progress: Int, val status: String)
    private fun execute(template: String, variables: JSONObject = JSONObject()): JSONObject {
        val connection = URL("https://graphql.anilist.co").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer " + token)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            val body = JSONObject().put("query", template.replace('@', 36.toChar())).put("variables", variables)
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("AniList HTTP " + code)
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (root.has("errors")) throw IllegalStateException("AniList rejected the request.")
            return root.getJSONObject("data")
        } finally { connection.disconnect() }
    }
    fun viewer(): Viewer {
        val value = execute("query { Viewer { id name } }").getJSONObject("Viewer")
        return Viewer(value.getInt("id"), value.getString("name"))
    }
    fun collection(userId: Int, type: String): List<RemoteEntry> {
        require(type == "ANIME" || type == "MANGA")
        val query = """
            query Collection(@user: Int!, @type: MediaType!, @chunk: Int!) {
                MediaListCollection(userId: @user, type: @type, chunk: @chunk, perChunk: 100) {
                    hasNextChunk
                    lists { entries { progress status media {
                        id type isAdult title { english romaji native } synonyms coverImage { large }
                        description(asHtml: false) format status episodes chapters averageScore
                    } } }
                }
            }
        """.trimIndent()
        val result = linkedMapOf<Int, RemoteEntry>()
        for (chunk in 1..100) {
            val collection = execute(query, JSONObject().put("user", userId).put("type", type).put("chunk", chunk))
                .getJSONObject("MediaListCollection")
            val lists = collection.getJSONArray("lists")
            for (i in 0 until lists.length()) {
                val entries = lists.getJSONObject(i).getJSONArray("entries")
                for (j in 0 until entries.length()) {
                    val entry = entries.getJSONObject(j)
                    val media = entry.getJSONObject("media")
                    if (media.optBoolean("isAdult", true)) continue
                    val title = MediaTitle.fromApi(media)
                    result[title.id] = RemoteEntry(title, entry.optInt("progress").coerceAtLeast(0), entry.optString("status"))
                }
            }
            if (!collection.optBoolean("hasNextChunk")) return result.values.toList()
        }
        throw IllegalStateException("Collection exceeds import limit.")
    }
    fun deleteEntry(userId: Int, mediaId: Int) {
        require(userId > 0 && mediaId > 0)
        val current = execute("""
            query Existing(@user: Int!, @media: Int!) {
                Page(perPage: 1) { mediaList(userId: @user, mediaId: @media) { id } }
            }
        """.trimIndent(), JSONObject().put("user", userId).put("media", mediaId))
            .getJSONObject("Page").getJSONArray("mediaList").optJSONObject(0) ?: return
        val id = current.getInt("id")
        val response = execute("""
            mutation Remove(@id: Int!) { DeleteMediaListEntry(id: @id) { deleted } }
        """.trimIndent(), JSONObject().put("id", id))
        check(response.getJSONObject("DeleteMediaListEntry").optBoolean("deleted")) { "AniList did not confirm deletion" }
    }
    fun pushExactProgress(userId: Int, mediaId: Int, progress: Int): Int {
        require(mediaId > 0 && progress >= 0)
        val current = execute("""
            query Existing(@user: Int!, @media: Int!) {
                Page(perPage: 1) { mediaList(userId: @user, mediaId: @media) { id progress } }
            }
        """.trimIndent(), JSONObject().put("user", userId).put("media", mediaId))
            .getJSONObject("Page").getJSONArray("mediaList").optJSONObject(0)
        if (current != null && current.optInt("progress", -1) == progress) return progress
        val mutation = if (current != null) """
            mutation Exact(@media: Int!, @progress: Int!) {
                SaveMediaListEntry(mediaId: @media, progress: @progress) { id progress }
            }
        """ else """
            mutation Exact(@media: Int!, @progress: Int!) {
                SaveMediaListEntry(mediaId: @media, progress: @progress, status: CURRENT) { id progress }
            }
        """
        val result = execute(mutation.trimIndent(), JSONObject().put("media", mediaId).put("progress", progress))
            .getJSONObject("SaveMediaListEntry").getInt("progress")
        check(result == progress) { "AniList did not confirm exact progress" }
        return result
    }
    fun pushStatus(mediaId: Int, status: ListStatus) {
        require(mediaId > 0)
        val data = execute("""
            mutation Status(@media: Int!, @status: MediaListStatus!) {
                SaveMediaListEntry(mediaId: @media, status: @status) { id status }
            }
        """.trimIndent(), JSONObject().put("media", mediaId).put("status", status.name))
        check(data.getJSONObject("SaveMediaListEntry").optString("status") == status.name) { "AniList did not confirm status" }
    }
    fun pushProgress(userId: Int, media: MediaTitle, progress: Int) {
        pushProgress(userId, media.id, progress)
    }
    fun pushProgress(userId: Int, mediaId: Int, progress: Int) {
        require(progress > 0 && mediaId > 0)
        val current = execute("""
            query Progress(@user: Int!, @media: Int!) {
                Page(perPage: 1) { mediaList(userId: @user, mediaId: @media) { id progress } }
            }
        """.trimIndent(), JSONObject().put("user", userId).put("media", mediaId))
            .getJSONObject("Page").getJSONArray("mediaList").optJSONObject(0)
        if (current != null && current.optInt("progress") >= progress) return
        val vars = JSONObject().put("media", mediaId).put("progress", progress)
        val mutation = if (current != null) """
            mutation Progress(@media: Int!, @progress: Int!) {
                SaveMediaListEntry(mediaId: @media, progress: @progress) { id progress }
            }
        """ else """
            mutation Progress(@media: Int!, @progress: Int!) {
                SaveMediaListEntry(mediaId: @media, progress: @progress, status: CURRENT) { id progress }
            }
        """
        val confirmed = execute(mutation.trimIndent(), vars).getJSONObject("SaveMediaListEntry").getInt("progress")
        check(confirmed >= progress) { "AniList did not confirm progress" }
    }
}
