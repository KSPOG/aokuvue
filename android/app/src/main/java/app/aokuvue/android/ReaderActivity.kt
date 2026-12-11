package app.aokuvue.android

import android.app.Activity
import android.graphics.Color
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.*
import android.net.Uri
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.Executors

class ReaderActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var image: ImageView
    private lateinit var status: TextView
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var settings: MediaPreferences
    private lateinit var media: MediaTitle
    private var chapter = 1
    private var chapterLabel = "1"
    private var chapterKey = ""
    private var pages = emptyList<String>()
    private var index = 0
    private var generation = 0
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        chapter = intent.getIntExtra("chapter", 1).coerceAtLeast(0)
        chapterLabel = intent.getStringExtra("chapterLabel") ?: chapter.toString()
        chapterKey = intent.getStringExtra("chapterId").orEmpty()
        pages = intent.getStringArrayListExtra("urls")?.filter { Uri.parse(it).scheme == "https" && !Uri.parse(it).host.isNullOrBlank() }.orEmpty()
        if (pages.isEmpty()) return finish()
        settings = MediaPreferences(this)
        index = (savedInstanceState?.getInt("index") ?: (if (chapterKey.isNotBlank()) settings.providerPage(media.id, chapterKey) else settings.readerPage(media.id, chapter, pages.first()))).coerceIn(0, pages.lastIndex)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        status = TextView(this).apply { setTextColor(Color.WHITE) }
        root.addView(status)
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Manga page" }
        root.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(LinearLayout(this).apply {
            previous = Button(this@ReaderActivity).apply { text = "Previous"; setOnClickListener { if (index > 0) { index--; render() } } }
            next = Button(this@ReaderActivity).apply { text = "Next"; setOnClickListener { if (index < pages.lastIndex) { index++; render() } } }
            addView(previous)
            addView(next)
            addView(Button(this@ReaderActivity).apply { text = "Retry"; setOnClickListener { render() } })
            addView(Button(this@ReaderActivity).apply { text = "Done"; setOnClickListener { finish() } })
        })
        ScreenInsets.attach(root)
        setContentView(root)
        render()
    }

    private fun render() {
        val token = ++generation
        val requested = index
        previous.isEnabled = index > 0
        next.isEnabled = index < pages.lastIndex
        status.text = "Chapter " + chapterLabel + " • Page " + (index + 1) + "/" + pages.size + " • Loading"
        image.setImageDrawable(null)
        worker.execute {
            val bitmap = runCatching {
                val connection = URL(pages[requested]).openConnection() as HttpsURLConnection
                try {
                    connection.connectTimeout = 10000
                    connection.readTimeout = 20000
                    val bytes = connection.inputStream.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= 20 * 1024 * 1024) { "Page too large" }
                            output.write(buffer, 0, n)
                        }
                        output.toByteArray()
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 4000) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                } finally { connection.disconnect() }
            }.getOrNull()
            runOnUiThread {
                if (destroyed || generation != token) return@runOnUiThread
                if (bitmap == null) { status.text = "Page failed to load. Tap Retry."; return@runOnUiThread }
                image.setImageBitmap(bitmap)
                status.text = media.title + " • Chapter " + chapterLabel + " • Page " + (index + 1) + "/" + pages.size
                if (chapterKey.isNotBlank()) settings.rememberProviderPage(media.id, chapterKey, index)
                else settings.rememberPage(media.id, chapter, pages.first(), index)
                History(this).record(media, chapter, chapterLabel, chapterKey, index.toLong(), pages.size.toLong(), index == pages.lastIndex)
                if (index == pages.lastIndex && chapter > 0) {
                    val library = Library(this)
                    library.save(media, maxOf(library.get(media.id)?.progress ?: 0, chapter))
                    ProgressSync.completed(this, media, chapter)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("index", index)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        destroyed = true
        generation++
        worker.shutdownNow()
        super.onDestroy()
    }
}
