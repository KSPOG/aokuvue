package app.aokuvue.android

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.*
import java.util.concurrent.Executors

class AnikotoActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val source = AnikotoSource()
    private lateinit var media: MediaTitle
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private var generation = 0
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(intent.getStringExtra("media") ?: error("No title"))) }
            .getOrElse { return finish() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            setPadding(16, 16, 16, 16)
        }
        root.addView(label("Anikoto • " + media.title))
        root.addView(button("Back") { finish() })
        status = label("")
        root.addView(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        val match = ProviderPlayback(this).match(media.id)
        if (match != null) episodes(match.series) else search(media.title)
    }
    private fun label(value: String) = TextView(this).apply {
        text = value
        setTextColor(Color.WHITE)
        textSize = 16f
        setPadding(8, 12, 8, 12)
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
    }
    private fun <T> load(message: String, work: () -> T, retry: () -> Unit, done: (T) -> Unit) {
        val token = ++generation
        list.removeAllViews()
        status.text = message
        status.setTextColor(Color.rgb(255, 170, 55))
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (destroyed || generation != token) return@runOnUiThread
                result.onSuccess {
                    status.text = "Anikoto • Request succeeded"
                    status.setTextColor(Color.rgb(104, 220, 150))
                    done(it)
                }.onFailure {
                    status.text = it.message ?: "Provider unavailable"
                    status.setTextColor(Color.rgb(255, 105, 105))
                    list.addView(button("Retry", retry))
                    list.addView(button("Search again") { search(media.title) })
                }
            }
        }
    }
    private fun search(query: String) = load("Searching titles…", { source.search(query) }, { searchAgain(query) }) { titles ->
        val field = EditText(this).apply { setSingleLine(); setText(query) }
        list.addView(field)
        list.addView(button("Search") { searchAgain(field.text.toString().trim().ifBlank { media.title }) })
        list.addView(label("Confirm the correct series and season."))
        if (titles.isEmpty()) list.addView(label("No matching titles."))
        titles.sortedByDescending { it.title.equals(media.title, true) }.forEach { series ->
            list.addView(button(series.title) { ProviderPlayback(this).remember(media.id, series); episodes(series) })
        }
    }
    private fun searchAgain(query: String) { search(query) }
    private fun episodes(series: AnikotoSource.Series) {
        load("Loading episodes…", { source.episodes(series) }, { episodes(series) }) { items ->
            list.addView(button("Change series") { ProviderPlayback(this).clear(media.id); search(media.title) })
            val filtered = items.filter { media.count <= 0 || it.number <= media.count }
            if (filtered.isEmpty()) list.addView(label("No matching numbered episodes."))
            filtered.forEach { episode -> list.addView(button("Episode " + episode.number) { servers(series, episode) }) }
        }
    }
    private fun servers(series: AnikotoSource.Series, episode: AnikotoSource.Episode) {
        load("Loading servers…", { source.servers(series, episode) }, { servers(series, episode) }) { items ->
            list.addView(button("Back to episodes") { episodes(series) })
            if (items.isEmpty()) list.addView(label("No servers listed."))
            val preferred = if (MediaPreferences(this).language(media.id) == "en") "dub" else "sub"
            items.sortedByDescending { it.language.equals(preferred, true) }.forEach { server ->
                list.addView(button(server.name + " • " + server.language) { resolve(series, episode, server) })
            }
        }
    }
    private fun resolve(series: AnikotoSource.Series, episode: AnikotoSource.Episode, server: AnikotoSource.Server) {
        load("Resolving selected server…", { source.resolve(series, server) }, { resolve(series, episode, server) }) { url ->
            list.addView(button("Back to servers") { servers(series, episode) })
            if (ProviderPlayback.isDirect(url)) {
                list.addView(button("Play native stream") {
                    ProviderPlayback(this).apply {
                        remember(media.id, series, server.name, server.language)
                        rememberStream(media.id, episode.number, url)
                    }
                    startActivity(Intent(this, PlayerActivity::class.java).putExtra("media", media.json().toString())
                        .putExtra("episode", episode.number).putExtra("anikoto", true).putExtra("resumeNow", true)
                        .putStringArrayListExtra("urls", arrayListOf(url)))
                })
            } else {
                list.addView(label("This server returned a player page, not a direct media stream. Native playback is unavailable for this response."))
                list.addView(button("Open provider player") {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure { status.text = "No app can open the provider player." }
                })
            }
        }
    }
    override fun onDestroy() {
        destroyed = true
        generation++
        worker.shutdownNow()
        super.onDestroy()
    }
}
