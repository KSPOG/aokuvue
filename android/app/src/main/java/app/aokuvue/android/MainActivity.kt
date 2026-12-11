package app.aokuvue.android

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.View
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
    private val updateWorker = Executors.newSingleThreadExecutor()
    private var checkingUpdates = false
    private val sourceWorker = Executors.newSingleThreadExecutor()
    private var checkingSources = false
    private lateinit var sourceHeader: LinearLayout
    private val sourceClock = android.os.Handler(android.os.Looper.getMainLooper())
    private val sourceTick = object : Runnable {
        override fun run() {
            if (!foreground || destroyed) return
            refreshSourceHeader()
            sourceClock.postDelayed(this, 30000L)
        }
    }
    private var foreground = false
    private val updatePreferences by lazy { UpdatePreferences(this) }
    private val images = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val bg by lazy { getColor(R.color.aokuvue_background) }
    private val panel by lazy { getColor(R.color.aokuvue_surface) }
    private val fg by lazy { getColor(R.color.aokuvue_text) }
    private val muted by lazy { getColor(R.color.aokuvue_muted) }
    private val violet by lazy { getColor(R.color.aokuvue_accent) }
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var query: EditText
    private var libraryFilter = "ALL"
    private var librarySort = "TITLE"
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
        screen = AppearancePreferences.validScreen(savedInstanceState?.getString("screen") ?: AppearancePreferences(this).startupScreen())
        search = savedInstanceState?.getString("search") ?: ""
        libraryFilter = savedInstanceState?.getString("libraryFilter") ?: "ALL"
        librarySort = savedInstanceState?.getString("librarySort") ?: "TITLE"
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showScreen(screen, search)
        savedInstanceState?.getString("detail")?.let { raw ->
            runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrNull()?.let { showDetail(it) }
        }
        val offset = savedInstanceState?.getInt("scrollOffset", 0) ?: 0
        scroll?.let { view -> view.post { view.scrollTo(0, offset) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("screen", screen)
        outState.putString("search", search)
        outState.putString("libraryFilter", libraryFilter)
        outState.putString("librarySort", librarySort)
        detail?.let { outState.putString("detail", it.json().toString()) }
        outState.putInt("scrollOffset", scroll?.scrollY ?: 0)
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
        minimumHeight = dp(48)
        backgroundTintList = android.content.res.ColorStateList.valueOf(panel)
        setOnClickListener { action() }
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    private fun scaffold() {
        root = column().apply {
            setBackgroundColor(bg)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            ScreenInsets.attach(this)
        }
        root.addView(row().apply {
            addView(label("AOKUVUE", 26f, violet).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label("ANIME • MANGA", 10f, muted))
        })
        sourceHeader = row()
        root.addView(sourceHeader)
        refreshSourceHeader()
        body = column()
        val rail = ResponsiveLayout.useRail(resources.configuration.screenWidthDp, resources.configuration.fontScale)
        val nav = if (rail) column() else row()
        nav.apply {
            listOf("ANIME" to "Anime", "MANGA" to "Manga", "LIBRARY" to "Library", "SETTINGS" to "Settings").forEach { (key, title) ->
                addView(button(title) { showScreen(key, "") }.apply {
                    backgroundTintList = null
                    setBackgroundResource(R.drawable.navigation_background)
                    setTextColor(getColorStateList(R.color.navigation_text))
                    isSelected = screen == key
                    contentDescription = title + if (isSelected) ", selected" else ""
                    minWidth = 0
                    setPadding(dp(2), 0, dp(2), 0)
                }, if (rail) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        if (rail) {
            root.addView(row().apply {
                gravity = Gravity.TOP
                addView(nav, LinearLayout.LayoutParams(dp(124), -1))
                addView(body, LinearLayout.LayoutParams(0, -1, 1f))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
            root.addView(nav)
        }
        setContentView(root)
    }

    private fun sourceColor(state: SourceHealth.Companion.State): Int = when (state) {
        SourceHealth.Companion.State.REACHABLE -> Color.rgb(104, 220, 150)
        SourceHealth.Companion.State.FAILED -> Color.rgb(255, 105, 105)
        else -> Color.rgb(255, 170, 55)
    }

    private fun refreshSourceHeader() {
        if (!::sourceHeader.isInitialized) return
        val health = SourceHealth(this)
        val now = System.currentTimeMillis()
        sourceHeader.removeAllViews()
        SourceHealth.Source.values().forEach { source ->
            val reading = health.reading(source)
            val state = SourceHealth.state(reading, now)
            val description = source.label + ": " + state.label
            sourceHeader.addView(label("● " + source.label, 12f, sourceColor(state)).apply {
                contentDescription = description
                tooltipText = description
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle(source.label)
                        .setMessage(description + "\n" + (reading?.let {
                            "Last checked: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.checkedAt))
                        } ?: "No recorded request") + "\nCatalog status does not guarantee playback.")
                        .setPositiveButton("Refresh sources") { _, _ -> refreshSources() }
                        .setNegativeButton("Close", null).show()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun refreshSources() {
        if (checkingSources) {
            Toast.makeText(this, "Source refresh already running", Toast.LENGTH_SHORT).show()
            return
        }
        checkingSources = true
        Toast.makeText(this, "Checking catalog sources…", Toast.LENGTH_SHORT).show()
        sourceWorker.execute {
            val health = SourceHealth(applicationContext)
            val checks = listOf<Pair<SourceHealth.Source, () -> Unit>>(
                SourceHealth.Source.ANILIST to { Catalog().load("ANIME", "", 1); Unit },
                SourceHealth.Source.ANIKOTO to { ProviderExecution.observed(applicationContext).anime.search("One Piece"); Unit },
                SourceHealth.Source.MANGADEX to { ProviderExecution.observed(applicationContext).manga.search("One Piece"); Unit }
            )
            for ((source, check) in checks) {
                if (Thread.currentThread().isInterrupted) break
                health.record(source, runCatching { check() }.isSuccess)
                runOnUiThread { if (!destroyed) refreshSourceHeader() }
            }
            runOnUiThread {
                checkingSources = false
                if (destroyed || !foreground) return@runOnUiThread
                if (screen == "SETTINGS" && detail == null) renderSettings()
                Toast.makeText(this, "Source refresh complete", Toast.LENGTH_SHORT).show()
            }
        }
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
                val stacked = ResponsiveLayout.stackedControls(resources.configuration.screenWidthDp, resources.configuration.fontScale)
                body.addView((if (stacked) column() else row()).apply {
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
                    addView(query, if (stacked) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f))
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
                SourceHealth(this).record(SourceHealth.Source.ANILIST, result.isSuccess)
                refreshSourceHeader()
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
        if (search.isBlank() && loaded.isNotEmpty()) list.addView(featured(loaded.first()))
        list.addView(label(if (search.isBlank()) "Trending" else "Search results", 21f).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD })
        val compact = AppearancePreferences(this).compactCards()
        val columns = ResponsiveLayout.catalogColumns(resources.configuration.screenWidthDp, compact, resources.configuration.fontScale)
        loaded.chunked(columns).forEach { group ->
            list.addView(row().apply {
                group.forEach { media ->
                    addView(tile(media, compact), LinearLayout.LayoutParams(0, -2, 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
                }
                repeat(columns - group.size) { addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f)) }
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

    private fun featured(media: MediaTitle): LinearLayout = column().apply {
        setBackgroundResource(R.drawable.catalog_card)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        addView(label("TRENDING NOW", 12f, violet).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD })
        addView(row().apply {
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Featured cover"
                loadCover(media.cover, this)
            }, LinearLayout.LayoutParams(dp(110), dp(160)))
            addView(column().apply {
                setPadding(dp(12), 0, 0, 0)
                addView(label(media.title, 20f).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; typeface = android.graphics.Typeface.DEFAULT_BOLD })
                addView(label(listOf(media.format, media.status, if (media.score > 0) media.score.toString() + "%" else "").filter { it.isNotBlank() }.joinToString(" • "), 12f, muted))
                addView(button("Explore title") { showDetail(media) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
        })
    }

    private fun tile(media: MediaTitle, compact: Boolean): LinearLayout = column().apply {
        setBackgroundResource(R.drawable.catalog_card)
        val padding = if (compact) dp(4) else resources.getDimensionPixelSize(R.dimen.card_padding)
        setPadding(padding, padding, padding, padding)
        addView(ImageView(this@MainActivity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Cover of ${media.title}"
            loadCover(media.cover, this)
        }, LinearLayout.LayoutParams(-1, dp(AppearancePreferences.coverHeight(compact))))
        addView(label(media.title, if (compact) 13f else 15f).apply { maxLines = 2; minLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        addView(label(listOf(media.format, if (media.score > 0) media.score.toString() + "%" else "").filter { it.isNotBlank() }.joinToString(" • "), 12f, muted))
        isFocusable = true
        contentDescription = media.title + ", open details"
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
                    connection.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            require(out.size() + n <= 8 * 1024 * 1024) { "Cover too large" }
                            out.write(buffer, 0, n)
                        }
                        val bytes = out.toByteArray()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        var sample = 1
                        while (bounds.outWidth / sample > 768 || bounds.outHeight / sample > 1024) sample *= 2
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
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
        val synopsis = Html.fromHtml(media.description, Html.FROM_HTML_MODE_LEGACY).toString().trim()
        if (synopsis.isNotBlank()) {
            list.addView(label("Synopsis", 20f, violet))
            val description = label(synopsis).apply { maxLines = 5; ellipsize = android.text.TextUtils.TruncateAt.END }
            list.addView(description)
            if (synopsis.length > 200) list.addView(button("Read more") { description.maxLines = if (description.maxLines == 5) Int.MAX_VALUE else 5 })
        }
        list.addView(label("Library & progress", 20f, violet))
        val entry = library.get(media.id)
        list.addView(button(if (entry == null) "Add to library" else "Remove from library") {
            if (entry == null) {
                runCatching { ProgressSync.restoreTitle(this, media) }
                    .onSuccess { showDetail(media) }
                    .onFailure { Toast.makeText(this, it.message ?: "Could not restore title", Toast.LENGTH_LONG).show() }
            } else {
                val account = AccountToken(this)
                val dialog = AlertDialog.Builder(this).setTitle("Remove title?")
                    .setMessage("Remove from your local library. Watch and read history will be retained.")
                    .setPositiveButton("Local only") { _, _ -> library.remove(media.id); showDetail(media) }
                    .setNegativeButton("Cancel", null)
                if (account.userId() > 0 && account.read() != null) dialog.setNeutralButton("Local & AniList") { _, _ ->
                    AlertDialog.Builder(this).setTitle("Confirm AniList deletion")
                        .setMessage("This removes the AniList list entry, including its recorded progress and list status. Pending updates for this title will be discarded.")
                        .setPositiveButton("Delete") { _, _ ->
                            runCatching { ProgressSync.deleteTitle(this, media.id) }
                                .onSuccess { showDetail(media) }
                                .onFailure { Toast.makeText(this, "Could not queue deletion", Toast.LENGTH_LONG).show() }
                        }.setNegativeButton("Cancel", null).show()
                }
                dialog.show()
            }
        })
        if (entry != null) {
            list.addView(label("List status: " + (entry.status?.label ?: "Not set"), color = muted))
            list.addView(button("Change list status") { chooseListStatus(media, entry) })
            if (media.count > 0) list.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = media.count; progress = entry.progress.coerceIn(0, media.count) })
            list.addView(label("Progress: ${entry.progress} $unit"))
            list.addView(button("Update progress") { chooseProgress(media, entry, unit) })
        }
        list.addView(label(if (media.type == "ANIME") "Watch options" else "Read options", 20f, violet))
        if (media.type == "ANIME") list.addView(button("Playback preferences") { playbackPreferences(media) })
        list.addView(label("Sources", 20f, violet))
        val kind = if (media.type == "ANIME") SourceKind.ANIME else SourceKind.MANGA
        val endpoint = getSharedPreferences("episode_catalogs", MODE_PRIVATE).getString("endpoint_" + media.id, null)
        val directory = SourceDirectory()
        val sourcePrefs = SourcePreferences(this, directory)
        val preferred = sourcePrefs.preferred(media.id, kind, endpoint)
        list.addView(button("Preferred source: " + (preferred?.name ?: "None")) {
            val choices = SourcePreferences.eligible(directory, kind, endpoint)
            val labels = listOf("None") + choices.map { it.name }
            AlertDialog.Builder(this).setTitle("Preferred native source")
                .setSingleChoiceItems(labels.toTypedArray(), choices.indexOfFirst { it.id == preferred?.id } + 1) { dialog, index ->
                    sourcePrefs.set(media.id, kind, endpoint, choices.getOrNull(index - 1)?.id)
                    dialog.dismiss()
                    showDetail(media)
                }.setNegativeButton("Cancel", null).show()
        })
        if (kind == SourceKind.ANIME) {
            list.addView(CheckBox(this).apply {
                text = "Allow compatible cross-provider recovery"
                setTextColor(fg)
                isChecked = sourcePrefs.crossProviderFallback(media.id)
                setOnCheckedChangeListener { _, enabled -> sourcePrefs.setCrossProviderFallback(media.id, enabled) }
            })
            list.addView(label("Uses only a confirmed series or configured catalog with matching audio.", 13f, muted))
        }
        preferred?.let { chosen ->
            list.addView(button("Open preferred source • " + chosen.name) { openSource(chosen, media) })
        }
        directory.forKind(kind).forEach { source ->
            val access = when {
                !source.configured(endpoint) -> "Setup required"
                source.access == SourceAccess.NATIVE -> "Native integration"
                source.access == SourceAccess.CATALOG_ONLY -> "External provider links"
                else -> "Manual HTTPS input"
            }
            list.addView(button(source.name + " • " + access + if (source.id == preferred?.id) " • Preferred" else "") { openSource(source, media) })
        }
        list.addView(button("Browse ranked provider directory") { openDirectory(kind, media) })
        list.addView(label("Native integrations require compatible media responses. Catalog links open externally.", color = muted))
    }

    private fun openDirectory(kind: SourceKind, media: MediaTitle? = null) {
        val intent = android.content.Intent(this, ProviderDirectoryActivity::class.java).putExtra("kind", kind.name)
        media?.let { intent.putExtra("media", it.json().toString()) }
        startActivity(intent)
    }

    private fun openSource(source: SourceDescriptor, media: MediaTitle) {
        val activity = when (source.route) {
            SourceRoute.ANIKOTO -> AnikotoActivity::class.java
            SourceRoute.MANGADEX -> MangaSourcesActivity::class.java
            SourceRoute.EPISODE_CATALOG -> EpisodesActivity::class.java
            SourceRoute.LINKS -> SourcesActivity::class.java
            SourceRoute.MANUAL -> { openMedia(media); return }
        }
        startActivity(android.content.Intent(this, activity).putExtra("media", media.json().toString()))
    }

    private fun chooseProgress(media: MediaTitle, entry: Library.Entry, unit: String) {
        val account = AccountToken(this)
        val connected = account.userId() > 0 && account.read() != null
        val field = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(entry.progress.toString()) }
        fun save(upload: Boolean, dialog: AlertDialog) {
            val value = field.text.toString().toIntOrNull()
            if (value == null || value < 0 || (media.count > 0 && value > media.count)) {
                field.error = "Enter a valid completed count"
                return
            }
            fun commit() {
                runCatching { ProgressSync.changeProgress(this, media, value, upload) }
                    .onSuccess { dialog.dismiss(); showDetail(media) }
                    .onFailure { Toast.makeText(this, "Could not save progress.", Toast.LENGTH_LONG).show() }
            }
            if (upload && value < entry.progress) {
                AlertDialog.Builder(this).setTitle("Confirm progress correction")
                    .setMessage("This will explicitly set AniList progress to " + value + ", even if the remote value is higher.")
                    .setPositiveButton("Confirm sync") { _, _ -> commit() }.setNegativeButton("Cancel", null).show()
            } else if (upload) {
                AlertDialog.Builder(this).setTitle("Confirm exact progress")
                    .setMessage("AniList progress will be set to " + value + ", replacing the remote count.")
                    .setPositiveButton("Confirm sync") { _, _ -> commit() }.setNegativeButton("Cancel", null).show()
            } else commit()
        }
        val builder = AlertDialog.Builder(this).setTitle("Completed " + unit).setView(field)
            .setPositiveButton(if (connected) "Save locally" else "Save", null).setNegativeButton("Cancel", null)
        if (connected) builder.setNeutralButton("Save & sync", null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { save(false, dialog) }
            if (connected) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { save(true, dialog) }
        }
        dialog.show()
    }

    private fun chooseListStatus(media: MediaTitle, entry: Library.Entry) {
        val statuses = ListStatus.values()
        val account = AccountToken(this)
        val connected = account.userId() > 0 && account.read() != null
        var selected = statuses.indexOf(entry.status).coerceAtLeast(0)
        val dialog = AlertDialog.Builder(this).setTitle("List status")
            .setSingleChoiceItems(statuses.map { it.label }.toTypedArray(), selected) { _, index -> selected = index }
            .setPositiveButton(if (connected) "Save locally" else "Save") { _, _ ->
                ProgressSync.changeStatus(this, media, statuses[selected], false)
                showDetail(media)
            }
            .setNegativeButton("Cancel", null)
        if (connected) dialog.setNeutralButton("Save & sync") { _, _ ->
            runCatching { ProgressSync.changeStatus(this, media, statuses[selected], true) }
                .onSuccess { showDetail(media) }
                .onFailure { Toast.makeText(this, "Could not queue status change.", Toast.LENGTH_LONG).show() }
        }
        dialog.show()
    }

    private fun resumeAnime(entry: History.Entry) {
        val prefs = MediaPreferences(this)
        val url = prefs.lastUri(entry.media.id, entry.number)
        if (!EpisodeCatalog.validHttps(url)) {
            openMedia(entry.media)
            return
        }
        val provider = ProviderPlayback(this)
        startActivity(android.content.Intent(this, PlayerActivity::class.java)
            .putExtra("playbackMetadata", org.json.JSONArray().put((if (provider.ownsStream(entry.media.id, entry.number, url)) provider.streamMetadata(entry.media.id, entry.number, url) else prefs.metadata(entry.media.id, entry.number, url)).json()).toString())
            .putExtra("media", entry.media.json().toString()).putExtra("episode", entry.number)
            .putStringArrayListExtra("urls", arrayListOf(url)).putExtra("resumeNow", true)
            .putExtra("anikoto", provider.ownsStream(entry.media.id, entry.number, url)))
    }

    private fun openMedia(media: MediaTitle) {
        val anime = media.type == "ANIME"
        val preferences = MediaPreferences(this)
        val fields = column()
        val number = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = if (anime) "First episode number" else "Chapter number"
            setText(if (anime) preferences.lastEpisode(media.id).toString() else "1")
        }
        val urls = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            hint = if (anime) "One authorized HTTPS video URL per consecutive episode" else "One authorized HTTPS image URL per page"
            minLines = 4
            if (anime) setText(preferences.lastUri(media.id, preferences.lastEpisode(media.id)))
        }
        fields.addView(number)
        fields.addView(urls)
        val dialog = AlertDialog.Builder(this).setTitle(if (anime) "Play videos" else "Open manga chapter")
            .setView(fields).setPositiveButton("Open", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val n = number.text.toString().toIntOrNull()
                val links = urls.text.toString().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                if (n == null || n < 1 || n > 100000 || links.isEmpty() || links.size > 200 ||
                    links.any { val uri = android.net.Uri.parse(it); uri.scheme != "https" || uri.host.isNullOrBlank() }) {
                    Toast.makeText(this, "Enter a valid number and 1–200 HTTPS URLs.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (anime && media.count > 0 && n + links.size - 1 > media.count) {
                    Toast.makeText(this, "Episode range exceeds the known episode count.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val target = if (anime) PlayerActivity::class.java else ReaderActivity::class.java
                startActivity(android.content.Intent(this, target).putExtra("media", media.json().toString())
                    .putExtra(if (anime) "episode" else "chapter", n)
                    .putStringArrayListExtra("urls", ArrayList(links)))
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun playbackPreferences(media: MediaTitle) = showPlaybackPreferences(media.id)

    private fun showPlaybackPreferences(id: Int) {
        val preferences = MediaPreferences(this)
        val fields = column()
        val global = id == 0
        fun toggle(name: String, checked: Boolean) = CheckBox(this).apply {
            text = name
            isChecked = checked
            setTextColor(fg)
            fields.addView(this)
        }
        fun choice(name: String, labels: List<String>, index: Int): Spinner {
            fields.addView(label(name))
            return Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
                setSelection(index.coerceAtLeast(0))
                fields.addView(this)
            }
        }
        if (!global) fields.addView(label(if (preferences.hasOverrides(id)) "Series-specific settings" else "Inheriting global defaults", 14f, muted))
        val auto = toggle("Autoplay", preferences.autoplay(id))
        val language = choice("Audio preference", listOf("Japanese audio (Sub)", "English audio (Dub)"), if (preferences.language(id) == "en") 1 else 0)
        val heights = listOf(0, 360, 480, 720, 1080, 1440, 2160)
        val quality = choice("Maximum resolution", heights.map { if (it == 0) "Auto" else it.toString() + "p" }, heights.indexOf(preferences.height(id)))
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val speed = choice("Playback speed", speeds.map { it.toString() + "x" }, speeds.indexOf(preferences.speed(id)).let { if (it < 0) 2 else it })
        val subtitles = toggle("Enable subtitles", preferences.subtitles(id))
        val subtitleLanguages = (listOf("", "en", "ja") + listOfNotNull(preferences.subtitleLanguage(id))).distinct()
        val subtitleLanguage = choice("Subtitle language", subtitleLanguages.map { when (it) { "" -> "Automatic"; "en" -> "English"; "ja" -> "Japanese"; else -> it } }, subtitleLanguages.indexOf(preferences.subtitleLanguage(id).orEmpty()))
        val intro = toggle("Automatically skip intro", preferences.autoSkipIntro(id))
        val outro = toggle("Automatically skip outro", preferences.autoSkipOutro(id))
        fields.addView(label("Skipping requires valid source markers. Audio and quality depend on available tracks.", 13f, muted))
        val builder = AlertDialog.Builder(this).setTitle(if (global) "Global playback preferences" else "Series playback preferences")
            .setView(ScrollView(this).apply { addView(fields) })
            .setPositiveButton("Save") { _, _ ->
                val audio = if (language.selectedItemPosition == 1) "en" else "ja"
                val selectedSubtitle = subtitleLanguages[subtitleLanguage.selectedItemPosition].ifBlank { null }
                if (global) {
                    preferences.setDefaults(auto.isChecked, audio, heights[quality.selectedItemPosition])
                    preferences.setAdvancedDefaults(intro.isChecked, outro.isChecked, speeds[speed.selectedItemPosition], subtitles.isChecked, selectedSubtitle)
                } else {
                    preferences.set(id, auto.isChecked, audio, heights[quality.selectedItemPosition])
                    preferences.setAutoSkip(id, intro.isChecked, outro.isChecked)
                    preferences.setSpeed(id, speeds[speed.selectedItemPosition])
                    preferences.setSubtitles(id, subtitles.isChecked, selectedSubtitle)
                }
            }.setNegativeButton("Cancel", null)
        if (!global) builder.setNeutralButton("Use defaults") { _, _ -> preferences.resetSeries(id) }
        builder.show()
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        sourceClock.removeCallbacks(sourceTick)
        sourceTick.run()
        ProgressSync.retry(this)
        if (detail != null) detail?.let { showDetail(it) }
        else if (screen == "LIBRARY") renderLibrary()
        else if (screen == "SETTINGS") renderSettings()
        if (updatePreferences.enabled() && updatePreferences.due(System.currentTimeMillis())) checkUpdates(manual = false)
    }

    override fun onPause() {
        foreground = false
        sourceClock.removeCallbacks(sourceTick)
        super.onPause()
    }

    private fun renderLibrary() {
        val list = contentScroll()
        list.addView(label("Your library", 22f))
        val history = History(this)
        listOf("ANIME" to "Continue Watching", "MANGA" to "Continue Reading").forEach { (type, heading) ->
            list.addView(label(heading, 20f, violet))
            val recent = history.recent(type)
            if (recent.isEmpty()) list.addView(label("No unfinished activity.", color = muted))
            recent.take(12).forEach { entry ->
                val progress = if (type == "ANIME") "Episode " + entry.number + " • " + (entry.position / 60000) + " min"
                    else "Chapter " + entry.label + " • Page " + (entry.position + 1)
                list.addView(button(entry.media.title + " • " + progress) {
                    if (type == "ANIME") resumeAnime(entry)
                    else if (entry.chapterId.isNotBlank()) startActivity(android.content.Intent(this, MangaSourcesActivity::class.java)
                        .putExtra("media", entry.media.json().toString()).putExtra("resumeChapterId", entry.chapterId)
                        .putExtra("resumeChapterLabel", entry.label))
                    else showDetail(entry.media)
                })
            }
        }
        list.addView(button("Activity history") { showHistory() })
        list.addView(label("Saved titles", 20f, violet))
        list.addView(row().apply {
            listOf("ALL" to "All", "ANIME" to "Anime", "MANGA" to "Manga", "DONE" to "Completed").forEach { (key, title) ->
                addView(button(title) { libraryFilter = key; renderLibrary() }.apply {
                    isSelected = libraryFilter == key
                    backgroundTintList = null
                    setBackgroundResource(R.drawable.navigation_background)
                    setTextColor(getColorStateList(R.color.navigation_text))
                    minWidth = 0
                    setPadding(0, 0, 0, 0)
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
        })
        list.addView(button(if (librarySort == "TITLE") "Sort: Title" else "Sort: Progress") { librarySort = if (librarySort == "TITLE") "PROGRESS" else "TITLE"; renderLibrary() })
        val entries = LibraryPresentation.select(library.entries(), libraryFilter, librarySort)
        if (entries.isEmpty()) list.addView(label("Add titles from Anime or Manga to get started.", color = muted))
        entries.forEach { entry ->
            list.addView(row().apply {
                setBackgroundResource(R.drawable.catalog_card)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                addView(ImageView(this@MainActivity).apply { scaleType = ImageView.ScaleType.CENTER_CROP; loadCover(entry.media.cover, this); contentDescription = "Cover" }, LinearLayout.LayoutParams(dp(56), dp(80)))
                addView(column().apply {
                    setPadding(dp(8), 0, 0, 0)
                    addView(label(entry.media.title, 16f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
                    addView(label(entry.media.type + " • " + (entry.status?.label?.plus(" • ") ?: "") + entry.progress + "/" + (if (entry.media.count > 0) entry.media.count.toString() else "?"), 12f, muted))
                    if (entry.media.count > 0) addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = entry.media.count; progress = entry.progress.coerceIn(0, max) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                isFocusable = true
                contentDescription = entry.media.title + ", progress " + entry.progress + ", open details"
                setOnClickListener { showDetail(entry.media) }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
    }

    private fun showHistory() {
        generation++
        detail = null
        body.removeAllViews()
        val list = contentScroll()
        val history = History(this)
        list.addView(button("Back to library") { showScreen("LIBRARY", "") })
        list.addView(label("Activity history", 22f))
        val entries = history.entries()
        if (entries.isEmpty()) list.addView(label("No activity recorded.", color = muted))
        entries.forEach { entry ->
            val kind = if (entry.media.type == "ANIME") "Episode " + entry.number else "Chapter " + entry.label
            list.addView(button(entry.media.title + " • " + kind + if (entry.completed) " • Completed" else " • In progress") { showDetail(entry.media) })
        }
        list.addView(button("Clear activity history") {
            AlertDialog.Builder(this).setTitle("Clear activity history?")
                .setMessage("Saved library titles and playback preferences will not be removed.")
                .setPositiveButton("Clear") { _, _ -> history.clear(); showHistory() }
                .setNegativeButton("Cancel", null).show()
        })
    }

    private fun renderSettings() {
        val list = contentScroll()
        list.addView(label("Settings", 22f))
        list.addView(button(if (AccountToken(this).userId() > 0) "Manage AniList account" else "Connect AniList account") {
            startActivity(android.content.Intent(this, AccountActivity::class.java))
        })
        list.addView(button("Appearance and startup") { appearanceSettings() })
        list.addView(button("Global playback preferences") { globalPlaybackPreferences() })
        list.addView(button("Watch completion and seek controls") { watchPolicySettings() })
        list.addView(label("Aokuvue Android • v" + installedVersion(), color = violet))
        list.addView(Switch(this).apply {
            text = "Automatically check for updates"
            setTextColor(fg)
            isChecked = updatePreferences.enabled()
            setOnCheckedChangeListener { _, enabled ->
                updatePreferences.setEnabled(enabled)
                if (enabled && updatePreferences.due(System.currentTimeMillis())) checkUpdates(manual = false)
            }
        })
        list.addView(label("Checks while the app is open, at most once every 24 hours after success.", 13f, muted))
        list.addView(button("Check for updates") { checkUpdates() })
        list.addView(button("Anime provider directory") { openDirectory(SourceKind.ANIME) })
        list.addView(button("Manga provider directory") { openDirectory(SourceKind.MANGA) })
        list.addView(label("Source connection status", 20f))
        list.addView(button("Refresh sources") { refreshSources() })
        val health = SourceHealth(this)
        val now = System.currentTimeMillis()
        SourceHealth.Source.values().forEach { source ->
            val reading = health.reading(source)
            val state = SourceHealth.state(reading, now)
            val color = when (state) {
                SourceHealth.Companion.State.REACHABLE -> Color.rgb(104, 220, 150)
                SourceHealth.Companion.State.FAILED -> Color.rgb(255, 105, 105)
                else -> Color.rgb(255, 170, 55)
            }
            list.addView(label("● " + source.label + " • " + state.label, 14f, color))
            reading?.let {
                val checked = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.checkedAt))
                list.addView(label("Last checked: " + checked, 12f, muted))
            }
        }
        list.addView(label("Status reflects actual source discovery requests, not video playback. Results expire after 15 minutes; browse a source or refresh manually to update its status.", 13f, muted))
        list.addView(label("Catalog: AniList\nLibrary: local device storage\nDirect video and image sources supported. Catalog-linked providers available. AniList account import and opt-in progress sync supported. Anikoto direct streams supported; embedded-player resolution remains limited.", color = muted))
    }

    private fun installedVersion(): String = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

    private fun checkUpdates(manual: Boolean = true) {
        if (checkingUpdates) {
            if (manual) Toast.makeText(this, "Update check already running", Toast.LENGTH_SHORT).show()
            return
        }
        val version = installedVersion()
        val token = generation
        checkingUpdates = true
        updatePreferences.recordAttempt(System.currentTimeMillis())
        if (manual) Toast.makeText(this, "Checking GitHub releases…", Toast.LENGTH_SHORT).show()
        updateWorker.execute {
            val result = runCatching { AndroidUpdates.check(version) }
            runOnUiThread {
                checkingUpdates = false
                if (destroyed || isFinishing) return@runOnUiThread
                if (result.isSuccess) updatePreferences.recordSuccess()
                if (!foreground || (manual && generation != token) || (!manual && !updatePreferences.enabled())) return@runOnUiThread
                result.onSuccess { release ->
                    if (release == null) {
                        if (!manual) return@onSuccess
                        AlertDialog.Builder(this).setTitle("No newer Android release found")
                            .setMessage("Installed version: " + version).setPositiveButton("OK", null).show()
                    } else {
                        if (!manual && !updatePreferences.shouldPrompt(release.version)) return@onSuccess
                        AlertDialog.Builder(this).setTitle("Aokuvue v" + release.version + " available")
                            .setMessage("Installed: " + version + "\nAvailable: " + release.version + "\nDownload the signed APK from GitHub and install it using Android's package installer.")
                            .setPositiveButton("Download APK") { _, _ -> openReleaseLink(release.apk) }
                            .setNeutralButton("Release details") { _, _ -> openReleaseLink(release.page) }
                            .setNegativeButton("Later", null)
                            .apply { if (!manual) setNeutralButton("Skip this version") { _, _ -> updatePreferences.dismiss(release.version) } }
                            .show()
                    }
                }.onFailure {
                    if (!manual) return@onFailure
                    AlertDialog.Builder(this).setTitle("Update check failed")
                        .setMessage("Could not check GitHub releases. Try again or open the release page.")
                        .setPositiveButton("Open releases") { _, _ -> openReleaseLink("https://github.com/KSPOG/aokuvue/releases") }
                        .setNegativeButton("Close", null).show()
                }
            }
        }
    }

    private fun openReleaseLink(url: String) {
        runCatching { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            .onFailure { Toast.makeText(this, "No browser available.", Toast.LENGTH_SHORT).show() }
    }

    private fun watchPolicySettings() {
        val preferences = MediaPreferences(this)
        val fields = column()
        val mark = CheckBox(this).apply { text = "Automatically mark watched"; setTextColor(fg); isChecked = preferences.autoMarkWatched() }
        val next = CheckBox(this).apply { text = "Automatically advance episodes"; setTextColor(fg); isChecked = preferences.autoNext(0) }
        val percent = NumberPicker(this).apply { minValue = 50; maxValue = 100; value = preferences.watchPercentage(); wrapSelectorWheel = false }
        val subtitleSize = NumberPicker(this).apply { minValue = 12; maxValue = 40; value = preferences.subtitleSize(); wrapSelectorWheel = false }
        val seek = NumberPicker(this).apply { minValue = 5; maxValue = 60; value = preferences.seekSeconds(); wrapSelectorWheel = false }
        fields.addView(mark)
        fields.addView(label("Mark watched at percentage (50–100%)"))
        fields.addView(percent)
        fields.addView(label("Threshold uses playback position, not cumulative viewing time.", 13f, muted))
        fields.addView(next)
        fields.addView(label("Seek backward / forward seconds"))
        fields.addView(seek)
        fields.addView(label("Subtitle size (sp)"))
        fields.addView(subtitleSize)
        AlertDialog.Builder(this).setTitle("Watch completion and seek controls")
            .setView(ScrollView(this).apply { addView(fields) })
            .setPositiveButton("Save") { _, _ ->
                percent.clearFocus()
                seek.clearFocus()
                subtitleSize.clearFocus()
                preferences.setSubtitleSize(subtitleSize.value)
                preferences.setWatchPolicy(mark.isChecked, percent.value, next.isChecked, seek.value)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun appearanceSettings() {
        val preferences = AppearancePreferences(this)
        val fields = column()
        val screens = AppearancePreferences.screens
        fields.addView(label("Startup screen"))
        val startup = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Anime", "Manga", "Library", "Settings"))
            setSelection(screens.indexOf(preferences.startupScreen()))
        }
        fields.addView(startup)
        val compact = CheckBox(this).apply {
            text = "Compact catalog cards"
            setTextColor(fg)
            isChecked = preferences.compactCards()
        }
        fields.addView(compact)
        fields.addView(label("Startup preference applies to a new launch. Compact cards apply when browsing the catalog.", 13f, muted))
        AlertDialog.Builder(this).setTitle("Appearance and startup").setView(fields)
            .setPositiveButton("Save") { _, _ ->
                preferences.save(screens[startup.selectedItemPosition], compact.isChecked)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun globalPlaybackPreferences() = showPlaybackPreferences(0)

    override fun onBackPressed() {
        if (detail != null) showScreen(screen, search)
        else if (screen != "ANIME") showScreen("ANIME", "")
        else super.onBackPressed()
    }

    override fun onDestroy() {
        destroyed = true
        generation++
        sourceClock.removeCallbacks(sourceTick)
        sourceWorker.shutdownNow()
        updateWorker.shutdownNow()
        network.shutdownNow()
        images.shutdownNow()
        super.onDestroy()
    }
}
