package app.aokuvue.android

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.*
import android.text.InputType
import android.text.Html
import android.util.LruCache
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val catalog = Catalog()
    private lateinit var library: Library
    private val network = Executors.newSingleThreadExecutor()
    private val images = Executors.newFixedThreadPool(3)
    private val cache = LruCache<String, Bitmap>(24)
    private val bg = Color.rgb(13, 11, 22)
    private val panel = Color.rgb(31, 25, 45)
    private val fg = Color.rgb(244, 241, 252)
    private val muted = Color.rgb(184, 173, 202)
    private val violet = Color.rgb(166, 119, 255)
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var query: EditText
    private var screen = "ANIME"
    private var search = ""
    private var page = 1
    private var generation = 0
    private var loading = false
    private var destroyed = false
    private var detail: MediaTitle? = null
    private var scroll: ScrollView? = null
    private val loaded = mutableListOf<MediaTitle>()
    private var hasNext = false
    private var error: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = Library(this)
        screen = savedInstanceState?.getString("screen") ?: "ANIME"
        search = savedInstanceState?.getString("search") ?: ""
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showScreen(screen, search)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("screen", screen)
        outState.putString("search", search)
        super.onSaveInstanceState(outState)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun label(value: String, size: Float = 16f, color: Int = fg) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(dp(4), dp(6), dp(4), dp(6))
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setTextColor(fg)
        backgroundTintList = android.content.res.ColorStateList.valueOf(panel)
        setOnClickListener { action() }
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    private fun scaffold() {
        root = column().apply {
            setBackgroundColor(bg)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnApplyWindowInsetsListener { view, insets ->
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(dp(12) + bars.left, dp(8) + bars.top, dp(12) + bars.right, dp(8) + bars.bottom)
                }
                insets
            }
        }
        root.addView(label("AOKUVUE", 26f, violet))
        root.addView(row().apply {
            listOf("ANIME" to "Anime", "MANGA" to "Manga", "LIBRARY" to "Library", "SETTINGS" to "Settings").forEach { (key, title) ->
                addView(button(title) { showScreen(key, "") }.apply {
                    if (screen == key) setTextColor(violet)
                    minWidth = 0
                    setPadding(dp(2), 0, dp(2), 0)
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
        })
        body = column()
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun showScreen(target: String, term: String) {
        generation++
        screen = target
        search = term
        detail = null
        loading = false
        loaded.clear()
        error = null
        page = 1
        hasNext = false
        scaffold()
        when (screen) {
            "LIBRARY" -> renderLibrary()
            "SETTINGS" -> renderSettings()
            else -> {
                body.addView(row().apply {
                    query = EditText(this@MainActivity).apply {
                        setSingleLine()
                        hint = "Search ${if (screen == "ANIME") "anime" else "manga"}"
                        setText(search)
                        setTextColor(fg)
                        setHintTextColor(muted)
                        inputType = InputType.TYPE_CLASS_TEXT
                        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                        setOnEditorActionListener { _, action, _ ->
                            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) { submitSearch(); true } else false
                        }
                    }
                    addView(query, LinearLayout.LayoutParams(0, dp(52), 1f))
                    addView(button("Search") { submitSearch() })
                })
                renderCatalog()
                requestPage()
            }
        }
    }

    private fun submitSearch() {
        val term = query.text.toString().trim()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(query.windowToken, 0)
        showScreen(screen, term)
    }

    private fun contentScroll(): LinearLayout {
        scroll?.let { body.removeView(it) }
        val list = column()
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        body.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return list
    }

    private fun requestPage() {
        if (loading) return
        val token = generation
        val requestedScreen = screen
        val requestedSearch = search
        val requestedPage = page
        loading = true
        error = null
        renderCatalog()
        network.execute {
            val result = runCatching { catalog.load(requestedScreen, requestedSearch, requestedPage) }
            runOnUiThread {
                if (destroyed || generation != token) return@runOnUiThread
                loading = false
                result.onSuccess { data ->
                    loaded.addAll(data.titles.filterNot { title -> loaded.any { it.id == title.id } })
                    hasNext = data.hasNext
                    page = requestedPage + 1
                }.onFailure { error = it.message ?: "Network request failed." }
                renderCatalog()
            }
        }
    }

    private fun renderCatalog() {
        val previous = scroll?.takeIf { it.parent == body }?.scrollY ?: 0
        val list = contentScroll()
        list.addView(label(if (search.isBlank()) "Trending" else "Search results", 21f))
        loaded.chunked(2).forEach { group ->
            list.addView(row().apply {
                group.forEach { media ->
                    addView(tile(media), LinearLayout.LayoutParams(0, -2, 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
                }
                if (group.size == 1) addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            })
        }
        if (loading) list.addView(label("Loading…", color = muted))
        else if (error != null) {
            list.addView(label(error ?: "", color = muted))
            list.addView(button("Retry") { requestPage() })
        } else if (hasNext) list.addView(button("Load more") { requestPage() })
        else if (loaded.isEmpty()) list.addView(label("No titles found.", color = muted))
        scroll?.post { scroll?.scrollTo(0, previous) }
    }

    private fun tile(media: MediaTitle): LinearLayout = column().apply {
        setBackgroundColor(panel)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        addView(ImageView(this@MainActivity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Cover of ${media.title}"
            loadCover(media.cover, this)
        }, LinearLayout.LayoutParams(-1, dp(180)))
        addView(label(media.title, 15f).apply { maxLines = 2; minLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        addView(label(media.format, 12f, muted))
        setOnClickListener { showDetail(media) }
    }

    private fun loadCover(url: String, view: ImageView) {
        if (!url.startsWith("https://")) return
        cache.get(url)?.let { view.setImageBitmap(it); return }
        images.execute {
            val bitmap = runCatching {
                val connection = URL(url).openConnection() as HttpsURLConnection
                try {
                    connection.connectTimeout = 8000
                    connection.readTimeout = 12000
                    connection.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally { connection.disconnect() }
            }.getOrNull()
            if (bitmap != null) {
                cache.put(url, bitmap)
                runOnUiThread { if (!destroyed) view.setImageBitmap(bitmap) }
            }
        }
    }

    private fun showDetail(media: MediaTitle) {
        generation++
        loading = false
        detail = media
        body.removeAllViews()
        val list = contentScroll()
        list.addView(button("Back") { showScreen(screen, search) })
        list.addView(ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Cover of ${media.title}"
            loadCover(media.cover, this)
        }, LinearLayout.LayoutParams(-1, dp(250)))
        list.addView(label(media.title, 24f, violet))
        list.addView(label(listOf(media.format, media.status, if (media.score > 0) "${media.score}%" else "").filter { it.isNotBlank() }.joinToString(" • "), color = muted))
        val unit = if (media.type == "ANIME") "episodes" else "chapters"
        if (media.count > 0) list.addView(label("${media.count} $unit"))
        list.addView(label(Html.fromHtml(media.description, Html.FROM_HTML_MODE_LEGACY).toString()))
        val entry = library.get(media.id)
        list.addView(button(if (entry == null) "Add to library" else "Remove from library") {
            if (entry == null) library.save(media) else library.remove(media.id)
            showDetail(media)
        })
        if (entry != null) {
            list.addView(label("Progress: ${entry.progress} $unit"))
            list.addView(button("Update progress") {
                val field = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(entry.progress.toString()) }
                AlertDialog.Builder(this).setTitle("Completed $unit").setView(field)
                    .setPositiveButton("Save") { _, _ ->
                        val value = field.text.toString().toIntOrNull()
                        if (value != null && value >= 0) { library.save(media, value); showDetail(media) }
                        else Toast.makeText(this, "Enter a valid number.", Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("Cancel", null).show()
            })
        }
        list.addView(label(if (media.type == "ANIME") "Playback is not yet available in this Android preview." else "Chapter reading is not yet available in this Android preview.", color = muted))
    }

    private fun renderLibrary() {
        val list = contentScroll()
        list.addView(label("Your library", 22f))
        val entries = library.entries()
        if (entries.isEmpty()) list.addView(label("Add titles from Anime or Manga to get started.", color = muted))
        entries.forEach { entry ->
            list.addView(button("${entry.media.title} • ${entry.progress}/${if (entry.media.count > 0) entry.media.count.toString() else "?"}") { showDetail(entry.media) })
        }
    }

    private fun renderSettings() {
        val list = contentScroll()
        list.addView(label("Settings", 22f))
        list.addView(label("Aokuvue Android • Catalog preview", color = violet))
        list.addView(label("Catalog: AniList\nLibrary: local device storage\nAccount sync, streaming, reading and advanced preferences are pending.", color = muted))
    }

    override fun onBackPressed() {
        if (detail != null) showScreen(screen, search)
        else if (screen != "ANIME") showScreen("ANIME", "")
        else super.onBackPressed()
    }

    override fun onDestroy() {
        destroyed = true
        generation++
        network.shutdownNow()
        images.shutdownNow()
        super.onDestroy()
    }
}
