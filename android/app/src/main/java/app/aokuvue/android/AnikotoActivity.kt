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
    private val source by lazy { ProviderExecution.observed(applicationContext).anime }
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
            val inset = (16 * resources.displayMetrics.density + 0.5f).toInt()
            setPadding(inset, inset, inset, inset)
        }
        root.addView(label("Anikoto • " + media.title))
        root.addView(button("Back") { finish() })
        status = label("")
        root.addView(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        ScreenInsets.attach(root)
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
        minimumHeight = (48 * resources.displayMetrics.density + 0.5f).toInt()
        setOnClickListener { action() }
    }
    private fun <T> load(message: String, work: () -> T, retry: () -> Unit, done: (T) -> Unit) {
        val token = ++generation
        list.removeAllViews()
        status.text = "● Anikoto • " + message
        status.setTextColor(Color.rgb(255, 170, 55))
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (destroyed || generation != token) return@runOnUiThread
                SourceHealth(this).record(SourceHealth.Source.ANIKOTO, result.isSuccess)
                result.onSuccess {
                    status.text = "● Anikoto • Catalog request succeeded"
                    status.setTextColor(Color.rgb(104, 220, 150))
                    done(it)
                }.onFailure {
                    status.text = "● Anikoto • " + (it.message ?: "Provider unavailable")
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
        ProviderTitleMatcher.rank(listOf(media.title, query) + media.aliases, titles).forEach { series ->
            list.addView(button(series.title) { ProviderPlayback(this).remember(media.id, series); episodes(series) })
        }
    }
    private fun searchAgain(query: String) { search(query) }
    private fun episodes(series: AnikotoSource.Series) {
        load("Loading episodes…", { source.episodes(series) }, { episodes(series) }) { items ->
            list.addView(button("Change series") { ProviderPlayback(this).clear(media.id); search(media.title) })
            val filtered = ProviderSelection.episodes(items, media.count)
            list.addView(label(series.title + " • " + filtered.size + " episodes"))
            val progress = Library(this).get(media.id)?.progress ?: 0
            EpisodeCoordinator.nextEpisode(filtered, media.count, progress)?.let { next ->
                list.addView(button("Continue • Episode " + next.number) { servers(series, next) })
            }
            if (filtered.isEmpty()) list.addView(label("No matching numbered episodes."))
            filtered.forEach { episode -> list.addView(button("Episode " + episode.number + if (episode.number <= progress) " • Watched" else "") { servers(series, episode) }) }
        }
    }
    private fun servers(series: AnikotoSource.Series, episode: AnikotoSource.Episode) {
        load("Loading servers…", { source.servers(series, episode) }, { servers(series, episode) }) { items ->
            list.addView(button("Back to episodes") { episodes(series) })
            if (items.isEmpty()) list.addView(label("No servers listed."))
            val preferred = CompatibleFallback.audio(MediaPreferences(this).language(media.id)) ?: "sub"
            val saved = ProviderPlayback(this).match(media.id)
            val preferredServer = saved?.server.orEmpty()
            val sorted = ProviderSelection.servers(items, preferred, preferredServer)
            list.addView(label("Episode " + episode.number + " • " + sorted.size + " servers"))
            list.addView(label("Preferred audio: " + ProviderSelection.audioLabel(preferred)))
            if (items.any { ProviderSelection.matchesAudio(it.language, preferred) }) {
                list.addView(button("Find compatible " + ProviderSelection.audioLabel(preferred) + " stream") {
                    autoResolve(series, episode, preferred, preferredServer)
                })
            }
            sorted.groupBy { ProviderSelection.audioLabel(it.language) }.forEach { (audio, group) ->
                list.addView(label(audio))
                group.forEach { server ->
                    val remembered = server.name.equals(preferredServer, true) && server.language.equals(saved?.language, true)
                    list.addView(button(server.name + if (remembered) " • Last used" else "") { resolve(series, episode, server) })
                }
            }
        }
    }
    private fun autoResolve(series: AnikotoSource.Series, episode: AnikotoSource.Episode, language: String, preferredServer: String) {
        load("Finding compatible stream…", {
            EpisodeCoordinator.resolve(source.servers(series, episode), language, preferredServer) {
                source.resolve(series, it)
            }
        }, { autoResolve(series, episode, language, preferredServer) }) { selected ->
            list.addView(button("Back to servers") { servers(series, episode) })
            status.text = "● Anikoto • Compatible direct stream resolved"
            list.addView(button("Play native stream • " + selected.server.name) {
                launchStream(series, episode, selected.server, selected.resolved)
            })
        }
    }

    private fun launchStream(series: AnikotoSource.Series, episode: AnikotoSource.Episode, server: AnikotoSource.Server, resolved: AnikotoSource.Resolved) {
        val url = resolved.url
        ProviderPlayback(this).apply {
            remember(media.id, series, server.name, server.language)
            rememberStream(media.id, episode.number, url, resolved.metadata)
        }
        startActivity(Intent(this, PlayerActivity::class.java).putExtra("media", media.json().toString())
            .putExtra("episode", episode.number).putExtra("sourceAudio", server.language).putExtra("anikoto", true).putExtra("resumeNow", true)
            .putExtra("playbackMetadata", org.json.JSONArray().put(resolved.metadata.json()).toString())
            .putStringArrayListExtra("urls", arrayListOf(url)))
    }

    private fun resolve(series: AnikotoSource.Series, episode: AnikotoSource.Episode, server: AnikotoSource.Server) {
        load("Resolving selected server…", { source.resolve(series, server) }, { resolve(series, episode, server) }) { resolved ->
            val url = resolved.url
            list.addView(button("Back to servers") { servers(series, episode) })
            if (ProviderPlayback.isDirect(url, resolved.metadata.mimeType)) {
                status.text = "● Anikoto • Direct media URL resolved (playback not yet tested)"
                list.addView(button("Play native stream") {
                    launchStream(series, episode, server, resolved)
                })
            } else {
                status.text = "● Anikoto • Provider player page available"
                status.setTextColor(Color.rgb(255, 170, 55))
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
