package app.aokuvue.android

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import java.util.concurrent.Executors

class MangaSourcesActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val api by lazy { ProviderExecution.observed(applicationContext).manga }
    private lateinit var media: MediaTitle
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var generation = 0
    private var destroyed = false
    private var selected: MangaDex.Series? = null
    private val chapters = mutableListOf<MangaDex.Chapter>()
    private var offset: Int? = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            val inset = (16 * resources.displayMetrics.density + 0.5f).toInt()
            setPadding(inset, inset, inset, inset)
        }
        root.addView(label("MangaDex • " + media.title, 22f))
        root.addView(button("Back") { if (selected == null) finish() else search(media.title) })
        status = label("")
        root.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        ScreenInsets.attach(root)
        setContentView(root)
        val resumeId = intent.getStringExtra("resumeChapterId").orEmpty()
        if (resumeId.isNotBlank()) {
            open(MangaDex.Chapter(resumeId, intent.getStringExtra("resumeChapterLabel").orEmpty(), "", 0))
        } else search(media.title)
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
    private fun <T> request(message: String, work: () -> T, success: (T) -> Unit, retry: () -> Unit) {
        val token = ++generation
        status.text = message
        status.setTextColor(Color.rgb(255, 170, 55))
        content.removeAllViews()
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (destroyed || token != generation) return@runOnUiThread
                SourceHealth(this).record(SourceHealth.Source.MANGADEX, result.isSuccess)
                result.onSuccess {
                    status.text = "MangaDex • API reachable"
                    status.setTextColor(Color.rgb(104, 220, 150))
                    success(it)
                }.onFailure {
                    status.text = "MangaDex • " + (it.message ?: "Request failed")
                    status.setTextColor(Color.rgb(255, 105, 105))
                    content.addView(button("Retry", retry))
                    content.addView(button("Search again") { search(media.title) })
                }
            }
        }
    }
    private fun search(query: String) {
        selected = null
        request("Searching MangaDex…", { api.search(query) }, { results ->
            val field = EditText(this).apply { setSingleLine(); setText(query); hint = "Search title" }
            content.addView(field)
            content.addView(button("Search") { search(field.text.toString().trim().ifBlank { media.title }) })
            content.addView(label("Confirm the correct edition before opening chapters."))
            if (results.isEmpty()) content.addView(label("No matching titles found. Try an alternate title."))
            results.sortedByDescending { it.title.equals(media.title, true) }.forEach { series ->
                content.addView(button(series.title + if (series.year.isBlank()) "" else " (" + series.year + ")") {
                    selected = series
                    chapters.clear()
                    offset = 0
                    loadChapters()
                })
            }
        }, { search(query) })
    }
    private fun loadChapters() {
        val series = selected ?: return
        val start = offset ?: return
        request("Loading English chapters…", { api.chapters(series.id, start) }, { page ->
            chapters.addAll(page.chapters.filterNot { chapter -> chapters.any { it.id == chapter.id } })
            offset = page.nextOffset
            renderChapters()
        }, { loadChapters() })
    }
    private fun renderChapters() {
        content.removeAllViews()
        content.addView(label(selected?.title.orEmpty(), 22f))
        if (chapters.isEmpty()) content.addView(label("No readable English chapters in this batch."))
        chapters.forEach { chapter ->
            content.addView(button(listOf("Chapter " + chapter.number.ifBlank { "unnumbered" }, chapter.title, chapter.pages.toString() + " pages").filter { it.isNotBlank() }.joinToString(" • ")) { open(chapter) })
        }
        if (offset != null) content.addView(button("Load more chapters") { loadChapters() })
        content.addView(button("Change manga") { search(media.title) })
    }
    private fun open(chapter: MangaDex.Chapter) {
        request("Resolving chapter pages…", { api.pages(chapter) }, { pages ->
            if (selected == null) {
                content.addView(button("Browse chapters") { search(media.title) })
            } else renderChapters()
            val numeric = chapter.number.toIntOrNull()?.takeIf { it > 0 } ?: 0
            startActivity(Intent(this, ReaderActivity::class.java)
                .putExtra("media", media.json().toString())
                .putExtra("chapter", numeric)
                .putExtra("chapterLabel", chapter.number.ifBlank { "Unnumbered" })
                .putExtra("chapterId", chapter.id)
                .putStringArrayListExtra("urls", ArrayList(pages)))
        }, { open(chapter) })
    }
    override fun onDestroy() {
        destroyed = true
        generation++
        worker.shutdownNow()
        super.onDestroy()
    }
}
