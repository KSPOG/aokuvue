package app.aokuvue.android

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.net.Uri
import android.content.Intent
import android.widget.*
import java.util.concurrent.Executors

class SourcesActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val registry = SourceRegistry()
    private lateinit var media: MediaTitle
    private lateinit var list: LinearLayout
    private var generation = 0
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        root.addView(text("Sources • " + media.title, 22f))
        root.addView(button("Back") { finish() })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        ScreenInsets.attach(root)
        setContentView(root)
        refresh()
    }

    private fun text(value: String, size: Float = 16f, color: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(4, 12, 4, 12)
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        minimumHeight = (48 * resources.displayMetrics.density + 0.5f).toInt()
        setOnClickListener { action() }
    }

    private fun refresh() {
        val token = ++generation
        list.removeAllViews()
        list.addView(text("Checking catalog sources…", color = Color.rgb(255, 170, 55)))
        worker.execute {
            val result = registry.discover(media)
            runOnUiThread {
                if (destroyed || token != generation) return@runOnUiThread
                list.removeAllViews()
                result.forEach { discovery ->
                    val data = discovery.result
                    if (discovery.source == "AniList") SourceHealth(this).record(SourceHealth.Source.ANILIST, data != null)
                    if (data == null) {
                        list.addView(text(discovery.source + " • Discovery unavailable", color = Color.rgb(255, 105, 105)))
                        list.addView(text(discovery.error ?: "Unknown error"))
                    } else {
                        list.addView(text(discovery.source + " • Catalog reachable", color = Color.rgb(104, 220, 150)))
                        if (data.links.isEmpty() && data.episodes.isEmpty()) list.addView(text("No linked providers found for this title."))
                        if (data.links.isNotEmpty()) list.addView(text("Provider websites", 20f))
                        data.links.forEach { link -> addLink(link) }
                        if (data.episodes.isNotEmpty()) list.addView(text("Listed episodes", 20f))
                        data.episodes.forEach { link -> addLink(link) }
                    }
                }
                list.addView(text("Catalog availability does not verify provider availability or playable streams. Provider pages open in their own app or browser."))
                list.addView(button("Refresh sources") { refresh() })
            }
        }
    }

    private fun addLink(link: ProviderLink) {
        val title = listOf(link.name, link.label).filter { it.isNotBlank() }.joinToString(" • ")
        list.addView(button(title) {
            val uri = Uri.parse(link.url)
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) return@button
            val opened = runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isSuccess
            if (!opened) Toast.makeText(this, "No app can open this provider link.", Toast.LENGTH_LONG).show()
        })
    }

    override fun onDestroy() {
        destroyed = true
        generation++
        worker.shutdownNow()
        super.onDestroy()
    }
}
