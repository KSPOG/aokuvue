package app.aokuvue.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.widget.*
import java.util.concurrent.Executors

class ProviderDirectoryActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val directory = ProviderDirectory()
    private lateinit var kind: SourceKind
    private var media: MediaTitle? = null
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private lateinit var refreshButton: Button
    private var snapshot = ProviderDirectory.Snapshot(emptyList(), false)
    private var destroyed = false
    private var refreshing = false
    private var nativeOnly = false
    private var licensedOnly = false
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = runCatching { SourceKind.valueOf(intent.getStringExtra("kind").orEmpty()) }.getOrElse { return finish() }
        media = intent.getStringExtra("media")?.let { runCatching { MediaTitle.fromSaved(org.json.JSONObject(it)) }.getOrNull() }
        if (media?.type != kind.name) media = null
        val file = if (kind == SourceKind.ANIME) "provider-directory-anime.json" else "provider-directory-manga.json"
        snapshot = ProviderDirectory.Snapshot(runCatching {
            assets.open(file).bufferedReader().use { ProviderDirectory.parseJson(it.readText()) }
        }.getOrDefault(emptyList()), false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            val padding = (12 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        root.addView(label(if (kind == SourceKind.ANIME) "Anime provider directory" else "Manga provider directory", 22f))
        root.addView(button("Back") { finish() })
        status = label("")
        root.addView(status)
        refreshButton = button("Refresh directory") { refresh() }
        root.addView(refreshButton)
        nativeOnly = savedInstanceState?.getBoolean("nativeOnly") ?: false
        licensedOnly = savedInstanceState?.getBoolean("licensedOnly") ?: false
        query = savedInstanceState?.getString("query").orEmpty()
        root.addView(EditText(this).apply {
            hint = "Search providers"
            setSingleLine()
            setText(query)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { query = s.toString(); if (::results.isInitialized) render() }
                override fun afterTextChanged(s: android.text.Editable?) = Unit
            })
        })
        root.addView(Switch(this).apply {
            text = "Native integrations only"
            isChecked = nativeOnly
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, checked -> nativeOnly = checked; render() }
        })
        root.addView(Switch(this).apply {
            text = "Licensed services only"
            setTextColor(Color.WHITE)
            isChecked = licensedOnly
            setOnCheckedChangeListener { _, checked -> licensedOnly = checked; render() }
        })
        root.addView(label("Directory ranks are recommendations, not verified playback or reading availability.", 13f))
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(results, LinearLayout.LayoutParams(-1, -2))
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root); ScreenInsets.attach(this) })
        render()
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

    private fun render() {
        results.removeAllViews()
        status.text = (if (snapshot.live) "Live directory" else "Bundled directory snapshot") + " • " + snapshot.entries.size + " entries"
        val rows = ProviderDirectory.filter(directory.rank(kind, snapshot.entries), query, nativeOnly, licensedOnly)
        if (rows.isEmpty()) results.addView(label("No matching directory entries"))
        rows.forEach { row ->
            val access = if (row.native != null) "Native integration" else if (row.entry.licensed) "Licensed external service" else "Catalog only"
            val suffix = if (row.entry.multiSource) " • Multi-source" else ""
            val title = "#" + row.rank + " " + row.entry.name + " • " + access + suffix
            val selectedMedia = media
            val route = row.native?.route
            if (selectedMedia != null && route in setOf(SourceRoute.ANIKOTO, SourceRoute.MANGADEX)) {
                results.addView(button(title) {
                    val activity = if (route == SourceRoute.ANIKOTO) AnikotoActivity::class.java else MangaSourcesActivity::class.java
                    startActivity(Intent(this, activity).putExtra("media", selectedMedia.json().toString()))
                })
            } else results.addView(label(title))
        }
    }

    private fun refresh() {
        if (refreshing) return
        refreshing = true
        refreshButton.isEnabled = false
        status.text = "Refreshing directory…"
        val previous = snapshot
        worker.execute {
            val updated = runCatching { directory.refresh(kind, previous) }.getOrDefault(previous)
            runOnUiThread {
                if (destroyed) return@runOnUiThread
                snapshot = updated
                refreshing = false
                refreshButton.isEnabled = true
                render()
                if (updated === previous) Toast.makeText(this, "Refresh unavailable; retained previous snapshot.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("nativeOnly", nativeOnly)
        outState.putBoolean("licensedOnly", licensedOnly)
        outState.putString("query", query)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        destroyed = true
        worker.shutdownNow()
        super.onDestroy()
    }
}
