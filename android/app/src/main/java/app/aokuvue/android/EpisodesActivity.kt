package app.aokuvue.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.widget.*
import java.util.concurrent.Executors

class EpisodesActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val api by lazy { ProviderExecution.observed(applicationContext).catalog }
    private lateinit var media: MediaTitle
    private lateinit var preferences: android.content.SharedPreferences
    private lateinit var endpoint: EditText
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private var generation = 0
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        preferences = getSharedPreferences("episode_catalogs", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            val inset = (16 * resources.displayMetrics.density + 0.5f).toInt()
            setPadding(inset, inset, inset, inset)
        }
        root.addView(label(media.title, 22f))
        root.addView(button("Back") { finish() })
        endpoint = EditText(this).apply {
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            hint = "Authorized episode catalog HTTPS endpoint"
            setText(preferences.getString("endpoint_" + media.id, ""))
        }
        root.addView(endpoint)
        root.addView(button("Load episodes") { refresh() })
        status = label("Configure a compatible catalog endpoint to discover episodes.")
        root.addView(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        ScreenInsets.attach(root)
        setContentView(root)
        if (endpoint.text.isNotBlank()) refresh()
    }

    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(8, 8, 8, 8)
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        minimumHeight = (48 * resources.displayMetrics.density + 0.5f).toInt()
        setOnClickListener { action() }
    }
    private fun refresh() {
        val token = ++generation
        val address = endpoint.text.toString().trim()
        list.removeAllViews()
        if (!EpisodeCatalog.validHttps(address)) {
            status.text = "Enter a valid HTTPS catalog endpoint."
            status.setTextColor(Color.rgb(255, 105, 105))
            return
        }
        status.text = "Loading episodes…"
        status.setTextColor(Color.rgb(255, 170, 55))
        worker.execute {
            val result = runCatching { api.load(address, media) }
            runOnUiThread {
                if (destroyed || token != generation) return@runOnUiThread
                result.onSuccess { episodes ->
                    preferences.edit().putString("endpoint_" + media.id, address).apply()
                    status.text = "Catalog reachable • " + episodes.size + " episodes"
                    status.setTextColor(Color.rgb(104, 220, 150))
                    if (episodes.isEmpty()) list.addView(label("No playable episodes returned."))
                    episodes.forEach { episode ->
                        list.addView(button("Episode " + episode.number + " • " + episode.variants.size + " variants") {
                            choose(episodes, episode)
                        })
                    }
                }.onFailure {
                    status.text = it.message ?: "Catalog request failed"
                    status.setTextColor(Color.rgb(255, 105, 105))
                }
            }
        }
    }
    private fun choose(episodes: List<EpisodeCatalog.Episode>, episode: EpisodeCatalog.Episode) {
        val settings = MediaPreferences(this)
        val preferred = preferences.getString("server_" + media.id, "").orEmpty()
        val variants = EpisodeCatalog.ordered(episode.variants.filter { ProviderPlayback.isDirect(it.url, it.metadata.mimeType) }, settings.language(media.id), settings.height(media.id), preferred)
        if (variants.isEmpty()) { status.text = "No supported direct media for this episode."; return }
        val labels = variants.map {
            it.server + " • " + it.language + " • " + if (it.height > 0) it.height.toString() + "p" else "Auto"
        }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Choose playback variant")
            .setItems(labels) { _, selected ->
                val first = variants[selected]
                preferences.edit().putString("server_" + media.id, first.server).apply()
                val sequence = mutableListOf(episode)
                if (settings.autoNext(media.id)) {
                    var next = episode.number + 1
                    while (sequence.size < 100) {
                        val found = episodes.firstOrNull { it.number == next } ?: break
                        if (found.variants.none { CompatibleFallback.sameAudio(it.language, first.language) && ProviderPlayback.isDirect(it.url, it.metadata.mimeType) }) break
                        sequence.add(found)
                        next++
                    }
                }
                val selectedVariants = sequence.mapIndexed { i, item ->
                    if (i == 0) first else EpisodeCatalog.ordered(item.variants.filter { it.language == first.language },
                        first.language, settings.height(media.id), first.server).first()
                }
                val links = selectedVariants.map { it.url }
                startActivity(Intent(this, PlayerActivity::class.java)
                    .putExtra("media", media.json().toString()).putExtra("episode", episode.number)
                    .putExtra("catalogPlayback", true).putExtra("sourceAudio", first.language)
                    .putStringArrayListExtra("urls", ArrayList(links))
                    .putExtra("playbackMetadata", org.json.JSONArray().apply { selectedVariants.forEach { put(it.metadata.json()) } }.toString())
                    .putExtra("fallbackMetadata", org.json.JSONArray().apply {
                        sequence.forEachIndexed { index, item ->
                            put(org.json.JSONObject().apply {
                                item.variants.filter { it.language == first.language && it.url != links[index] }
                                    .forEach { put(it.url, it.metadata.json()) }
                            })
                        }
                    }.toString())
                    .putExtra("fallbackPlan", org.json.JSONArray().apply {
                        sequence.forEachIndexed { index, item ->
                            put(org.json.JSONArray(EpisodeCatalog.ordered(item.variants.filter { it.language == first.language },
                                first.language, settings.height(media.id), first.server).filter { it.url != links[index] }.map { it.url }))
                        }
                    }.toString()))
            }.setNegativeButton("Cancel", null).show()
    }

    override fun onDestroy() {
        destroyed = true
        generation++
        worker.shutdownNow()
        super.onDestroy()
    }
}
