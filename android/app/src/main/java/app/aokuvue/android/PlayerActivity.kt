package app.aokuvue.android

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView
    private lateinit var settings: MediaPreferences
    private lateinit var media: MediaTitle
    private var episode = 1
    private var urls = emptyList<String>()
    private var current = 0
    private var fullscreen = false
    private val checkpoint = android.os.Handler(android.os.Looper.getMainLooper())
    private val saveTask = object : Runnable {
        override fun run() {
            player?.let { savePosition(it) }
            if (player != null) checkpoint.postDelayed(this, 15000)
        }
    }
    private fun savePosition(p: Player) {
        if (p.playbackState != Player.STATE_READY || p.currentPosition <= 0L) return
        val number = episode + current
        settings.remember(media.id, number, urls[current], p.currentPosition)
        History(this).record(media, number, number.toString(), "", p.currentPosition, p.duration, false)
    }
    private val fallbackUrls = mutableMapOf<Int, ArrayDeque<String>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        episode = intent.getIntExtra("episode", 1).coerceAtLeast(1)
        urls = intent.getStringArrayListExtra("urls")?.filter { valid(it) }.orEmpty()
        if (urls.isEmpty()) return finish()
        val plan = runCatching { org.json.JSONArray(intent.getStringExtra("fallbackPlan") ?: "[]") }.getOrElse { org.json.JSONArray() }
        for (i in 0 until minOf(plan.length(), urls.size)) {
            val row = plan.optJSONArray(i) ?: continue
            fallbackUrls[i] = ArrayDeque((0 until row.length()).map { row.optString(it) }.filter { valid(it) }.distinct().filter { it != urls[i] })
        }
        if (!fallbackUrls.containsKey(0)) fallbackUrls[0] = ArrayDeque(intent.getStringArrayListExtra("fallbackUrls")?.filter { valid(it) }.orEmpty())
        current = savedInstanceState?.getInt("current")?.coerceIn(0, urls.lastIndex) ?: 0
        settings = MediaPreferences(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        root.addView(LinearLayout(this).apply {
            addView(Button(this@PlayerActivity).apply { text = "Back"; setOnClickListener { finish() } })
            addView(Button(this@PlayerActivity).apply { text = "Fullscreen"; setOnClickListener { toggleFullscreen() } })
            addView(Button(this@PlayerActivity).apply { text = "Retry"; setOnClickListener { player?.prepare(); player?.play() } })
        })
        status = TextView(this).apply { setTextColor(Color.WHITE) }
        root.addView(status)
        playerView = PlayerView(this).apply { useController = true }
        root.addView(playerView, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        updateStatus()
    }

    private fun valid(value: String): Boolean {
        val uri = Uri.parse(value)
        return uri.scheme == "https" && !uri.host.isNullOrBlank()
    }

    private fun updateStatus() {
        status.text = media.title + " • Episode " + (episode + current)
    }

    override fun onStart() {
        super.onStart()
        if (!::playerView.isInitialized) return
        val p = ExoPlayer.Builder(this).build()
        player = p
        playerView.player = p
        val height = settings.height(media.id)
        val params = p.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(settings.language(media.id))
        if (height > 0) params.setMaxVideoSize(Int.MAX_VALUE, height)
        p.trackSelectionParameters = params.build()
        val items = urls.map { url ->
            MediaItem.Builder().setUri(url).apply {
                if (Uri.parse(url).path?.endsWith(".m3u8", true) == true) setMimeType(MimeTypes.APPLICATION_M3U8)
                if (Uri.parse(url).path?.endsWith(".mpd", true) == true) setMimeType(MimeTypes.APPLICATION_MPD)
            }.build()
        }
        p.setMediaItems(items, current, settings.position(media.id, episode + current, urls[current]))
        p.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previous = current
                current = p.currentMediaItemIndex.coerceIn(0, urls.lastIndex)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && current != previous) {
                    completed(previous)
                    if (!settings.autoplay(media.id)) p.pause()
                }
                updateStatus()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) completed(current)
            }
            override fun onPlayerError(error: PlaybackException) {
                val alternates = fallbackUrls[current]
                if (alternates != null && alternates.isNotEmpty()) {
                    val alternate = alternates.removeFirst()
                    val resume = p.currentPosition.coerceAtLeast(0L)
                    urls = urls.toMutableList().apply { set(current, alternate) }
                    val item = MediaItem.Builder().setUri(alternate).apply {
                        if (Uri.parse(alternate).path?.endsWith(".m3u8", true) == true) setMimeType(MimeTypes.APPLICATION_M3U8)
                        if (Uri.parse(alternate).path?.endsWith(".mpd", true) == true) setMimeType(MimeTypes.APPLICATION_MPD)
                    }.build()
                    p.replaceMediaItem(current, item)
                    p.seekTo(current, resume)
                    p.prepare()
                    status.text = "Trying alternate server…"
                } else {
                    status.text = "Playback failed: " + error.errorCodeName + ". Check the source or retry."
                }
            }
        })
        p.prepare()
        p.playWhenReady = intent.getBooleanExtra("resumeNow", false) || settings.autoplay(media.id)
        checkpoint.postDelayed(saveTask, 15000)
    }

    private fun completed(index: Int) {
        val number = episode + index
        settings.remember(media.id, number, urls[index], 0L)
        History(this).record(media, number, number.toString(), "", 0L, 0L, true)
        val library = Library(this)
        val prior = library.get(media.id)?.progress ?: 0
        library.save(media, maxOf(prior, number))
        ProgressSync.completed(this, media, number)
    }

    private fun toggleFullscreen() {
        fullscreen = !fullscreen
        requestedOrientation = if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (fullscreen) 5894 else 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("current", current)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        checkpoint.removeCallbacks(saveTask)
        player?.let {
            savePosition(it)
            playerView.player = null
            it.release()
        }
        player = null
        super.onStop()
    }
}
