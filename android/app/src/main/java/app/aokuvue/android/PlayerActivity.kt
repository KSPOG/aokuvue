package app.aokuvue.android

import android.app.Activity
import android.app.AlertDialog
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView
    private var lastPlaybackError: String? = null
    private lateinit var settings: MediaPreferences
    private val exactTracks by lazy { TrackPreferences(this) }
    private var restoringTracks = false
    private lateinit var media: MediaTitle
    private var episode = 1
    private var urls = emptyList<String>()
    private var current = 0
    private lateinit var toolbar: HorizontalScrollView
    private val externalSubtitles = mutableMapOf<Int, String>()
    private val metadata = mutableMapOf<Int, PlaybackMetadata>()
    private var fullscreen = false
    private lateinit var fullscreenButton: Button
    private var playbackSpeed = 1f
    private var resumeOnStart = true
    private var resumePosition: Long? = null
    private var finishedEpisode: Int? = null
    private var sourceAudio = ""
    private var playbackSource = ""
    private val resolver = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var resolutionGeneration = 0
    private var resolving = false
    private val recoveryAttempts = RecoveryBudget()
    private var recoveryInFlight: Int? = null
    private data class Alignment(val index: Int, val url: String, val position: Long, val duration: Long, val play: Boolean)
    private var pendingAlignment: Alignment? = null
    private val attemptedStreams = mutableMapOf<Int, MutableSet<String>>()
    private val markedEpisodes = mutableSetOf<Int>()
    private val advancedEpisodes = mutableSetOf<Int>()
    private val skippedMarkers = mutableSetOf<Pair<Int, Boolean>>()
    private val skipTask = object : Runnable {
        override fun run() {
            player?.let { p ->
                if (p.isPlaying && !resolving && pendingAlignment == null) {
                    if (settings.autoMarkWatched() && WatchPolicy.reached(p.currentPosition, p.duration, settings.watchPercentage())) markWatched(current)
                    val entry = metadata[current]
                    val number = episode + current
                    for (intro in listOf(true, false)) {
                        val key = number to intro
                        val enabled = if (intro) settings.autoSkipIntro(media.id) else settings.autoSkipOutro(media.id)
                        val marker = if (intro) entry?.intro else entry?.outro
                        val target = marker?.target(p.currentPosition, p.duration)
                        if (enabled && target != null && skippedMarkers.add(key)) { p.seekTo(target); break }
                    }
                }
            }
            if (player != null) checkpoint.postDelayed(this, 250)
        }
    }
    private val checkpoint = android.os.Handler(android.os.Looper.getMainLooper())
    private val saveTask = object : Runnable {
        override fun run() {
            player?.let { savePosition(it) }
            if (player != null) checkpoint.postDelayed(this, 15000)
        }
    }
    private fun savePosition(p: Player) {
        if (pendingAlignment != null || finishedEpisode == current || p.playbackState != Player.STATE_READY || p.currentPosition <= 0L) return
        val number = episode + current
        settings.remember(media.id, number, urls[current], p.currentPosition, metadata[current] ?: PlaybackMetadata())
        History(this).record(media, number, number.toString(), "", p.currentPosition, p.duration, false)
    }
    private val fallbackMetadata = mutableMapOf<Int, Map<String, PlaybackMetadata>>()
    private val fallbackUrls = mutableMapOf<Int, ArrayDeque<String>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("media") ?: return finish()
        media = runCatching { MediaTitle.fromSaved(org.json.JSONObject(raw)) }.getOrElse { return finish() }
        episode = intent.getIntExtra("episode", 1).coerceAtLeast(1)
        urls = (savedInstanceState?.getStringArrayList("resolvedUrls") ?: intent.getStringArrayListExtra("urls"))?.filter { valid(it) }.orEmpty()
        if (urls.isEmpty()) return finish()
        val plan = runCatching { org.json.JSONArray(savedInstanceState?.getString("remainingFallbacks") ?: intent.getStringExtra("fallbackPlan") ?: "[]") }.getOrElse { org.json.JSONArray() }
        for (i in 0 until minOf(plan.length(), urls.size)) {
            val row = plan.optJSONArray(i) ?: continue
            fallbackUrls[i] = ArrayDeque((0 until row.length()).map { row.optString(it) }.filter { valid(it) }.distinct().filter { it != urls[i] })
        }
        if (savedInstanceState == null && !fallbackUrls.containsKey(0)) fallbackUrls[0] = ArrayDeque(intent.getStringArrayListExtra("fallbackUrls")?.filter { valid(it) }.orEmpty())
        val alternateMetadata = runCatching { org.json.JSONArray(savedInstanceState?.getString("fallbackMetadata") ?: intent.getStringExtra("fallbackMetadata") ?: "[]") }.getOrElse { org.json.JSONArray() }
        for (i in 0 until minOf(alternateMetadata.length(), urls.size)) {
            val row = alternateMetadata.optJSONObject(i) ?: continue
            fallbackMetadata[i] = fallbackUrls[i].orEmpty().mapNotNull { url ->
                row.optJSONObject(url)?.let { url to PlaybackMetadata.parse(it) }
            }.toMap()
        }
        savedInstanceState?.getBundle("attemptedStreams")?.let { bundle ->
            bundle.keySet().forEach { key -> key.toIntOrNull()?.let { index -> attemptedStreams[index] = bundle.getStringArrayList(key).orEmpty().toMutableSet() } }
        }
        savedInstanceState?.getBundle("recoveryBudget")?.let { budget ->
            recoveryAttempts.restore(budget.keySet().mapNotNull { key -> key.toIntOrNull()?.let { it to budget.getInt(key) } }.toMap())
        }
        current = savedInstanceState?.getInt("current")?.coerceIn(0, urls.lastIndex) ?: 0
        val metadataArray = runCatching { org.json.JSONArray(savedInstanceState?.getString("playbackMetadata") ?: intent.getStringExtra("playbackMetadata") ?: "[]") }.getOrElse { org.json.JSONArray() }
        for (i in 0 until minOf(metadataArray.length(), urls.size)) metadataArray.optJSONObject(i)?.let { metadata[i] = PlaybackMetadata.parse(it) }
        settings = MediaPreferences(this)
        sourceAudio = savedInstanceState?.getString("sourceAudio") ?: intent.getStringExtra("sourceAudio").orEmpty()
        playbackSource = savedInstanceState?.getString("playbackSource") ?: when {
            intent.getBooleanExtra("anikoto", false) -> "anikoto"
            intent.getBooleanExtra("catalogPlayback", false) -> "episode_catalog"
            else -> ""
        }
        if (sourceAudio.isBlank() && playbackSource == "anikoto") sourceAudio = ProviderPlayback(this).match(media.id)?.language.orEmpty()
        playbackSpeed = savedInstanceState?.getFloat("speed") ?: settings.speed(media.id)
        resumeOnStart = savedInstanceState?.getBoolean("playing") ?: (intent.getBooleanExtra("resumeNow", false) || settings.autoplay(media.id))
        resumePosition = savedInstanceState?.getLong("position")
        finishedEpisode = savedInstanceState?.getInt("finishedEpisode", -1)?.takeIf { it >= 0 }
        fullscreen = savedInstanceState?.getBoolean("fullscreen") ?: false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        toolbar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(this@PlayerActivity).apply {
            addView(Button(this@PlayerActivity).apply { text = "Back"; setOnClickListener { onBackPressed() } })
            fullscreenButton = Button(this@PlayerActivity).apply { text = "Fullscreen"; setOnClickListener { toggleFullscreen() } }
            addView(fullscreenButton)
            addView(Button(this@PlayerActivity).apply { text = "Retry"; setOnClickListener { player?.let { p -> if (resolving) return@let; recoveryAttempts.reset(episode + current); attemptedStreams.remove(current); advancedEpisodes.remove(episode + current); p.prepare(); p.play() } } })
            if (packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) addView(Button(this@PlayerActivity).apply { text = "PiP"; setOnClickListener { enterMiniPlayer() } })
            addView(Button(this@PlayerActivity).apply { text = "Options"; setOnClickListener { showOptions() } })
            /* Advanced actions are grouped in the options dialog. */
            })
        }
        root.addView(toolbar)
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            val inset = (8 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(status)
        playerView = PlayerView(this).apply { useController = true; subtitleView?.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, settings.subtitleSize().toFloat()) }
        root.addView(playerView, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        applyFullscreen()
        savedInstanceState?.getBundle("externalSubtitles")?.let { bundle ->
            bundle.keySet().forEach { key -> key.toIntOrNull()?.let { index -> bundle.getString(key)?.let { url -> if (subtitleMime(url) != null) externalSubtitles[index] = url } } }
        }
        updateStatus()
    }

    private fun chooseSubtitleSize() {
        val picker = NumberPicker(this).apply { minValue = 12; maxValue = 40; value = settings.subtitleSize(); wrapSelectorWheel = false }
        AlertDialog.Builder(this).setTitle("Subtitle size (sp)").setView(picker)
            .setPositiveButton("Save") { _, _ ->
                picker.clearFocus()
                settings.setSubtitleSize(picker.value)
                playerView.subtitleView?.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, settings.subtitleSize().toFloat())
            }.setNegativeButton("Cancel", null).show()
    }

    private fun advanceManually() {
        val p = player ?: return
        if (resolving) return
        if (current + 1 < urls.size) {
            finishedEpisode = null
            p.seekTo(current + 1, 0L)
            p.play()
        } else if ((media.count <= 0 || episode + current < media.count) && resolveProvider(p, true)) {
            // Provider resolves the explicitly requested episode.
        } else {
            Toast.makeText(this, "No next episode available.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showOptions() {
        val actions = mutableListOf<Pair<String, () -> Unit>>(
            "Audio tracks" to { chooseTrack(C.TRACK_TYPE_AUDIO) },
            "Subtitles" to { chooseTrack(C.TRACK_TYPE_TEXT) },
            "Subtitle size" to { chooseSubtitleSize() },
            "Quality" to { chooseQuality() },
            "Video tracks" to { chooseTrack(C.TRACK_TYPE_VIDEO) },
            "Playback speed" to { chooseSpeed() },
            "Automatic skipping" to { configureAutoSkip() },
            "Skip intro" to { skipMarker(true) },
            "Skip outro" to { skipMarker(false) },
            "Add external subtitle" to { addSubtitle(); Unit },
            "Next episode" to { advanceManually() },
            "Playback diagnostics" to { showDiagnostics() }
        )
        if (playbackSource == "anikoto") actions.add(0, "Provider Sub/Dub" to { chooseProviderLanguage() })
        AlertDialog.Builder(this).setTitle("Playback options")
            .setItems(actions.map { it.first }.toTypedArray()) { _, index -> actions[index].second() }
            .setNegativeButton("Close", null).show()
    }

    internal fun diagnostics(): PlaybackDiagnostics {
        val p = player
        val state = when {
            resolving -> "Resolving source"
            p == null -> "Stopped"
            p.playerError != null -> "Failed"
            p.playbackState == Player.STATE_BUFFERING -> "Buffering"
            p.playbackState == Player.STATE_ENDED -> "Ended"
            p.isPlaying -> "Playing"
            p.playbackState == Player.STATE_READY -> "Ready / paused"
            else -> "Idle"
        }
        return PlaybackDiagnostics(state, p?.videoSize?.width ?: 0, p?.videoSize?.height ?: 0,
            playbackSpeed, p?.currentPosition ?: -1L, p?.duration ?: -1L,
            recoveryAttempts.snapshot()[episode + current] ?: 0,
            fallbackUrls[current]?.size ?: 0, lastPlaybackError)
    }

    private fun showDiagnostics() {
        val report = diagnostics().summary()
        AlertDialog.Builder(this).setTitle("Playback diagnostics").setMessage(report)
            .setPositiveButton("Copy") { _, _ ->
                val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Aokuvue diagnostics", report))
            }.setNegativeButton("Close", null).show()
    }

    private fun valid(value: String): Boolean {
        if (EpisodeCatalog.validHttps(value)) return true
        // Local synthetic fixtures are permitted only in debuggable builds and only within the app cache.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return false
        val uri = Uri.parse(value)
        if (uri.scheme != "file" || !uri.authority.isNullOrEmpty()) return false
        return runCatching {
            val file = java.io.File(checkNotNull(uri.path)).canonicalFile
            val directory = java.io.File(cacheDir, "player-runtime").canonicalFile
            file.path.startsWith(directory.path + java.io.File.separator) && file.isFile
        }.getOrDefault(false)
    }

    private fun subtitleMime(url: String): String? {
        SubtitleSource.mime(url)?.let { return it }
        // Same debug-only canonical cache restriction used for synthetic video fixtures.
        if (!url.startsWith("file:") || !valid(url)) return null
        return SubtitleSource.mimeForPath(Uri.parse(url).path.orEmpty())
    }

    private fun updateStatus() {
        status.text = media.title + " • Episode " + (episode + current)
    }

    override fun onStart() {
        super.onStart()
        if (!::playerView.isInitialized) return
        val p = ExoPlayer.Builder(this).setSeekBackIncrementMs(WatchPolicy.seekInterval(settings.seekSeconds()))
            .setSeekForwardIncrementMs(WatchPolicy.seekInterval(settings.seekSeconds())).build()
        player = p
        p.setPauseAtEndOfMediaItems(!settings.autoNext(media.id))
        playerView.player = p
        val height = settings.height(media.id)
        val params = p.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(settings.language(media.id))
        if (height > 0) params.setMaxVideoSize(Int.MAX_VALUE, height)
        p.trackSelectionParameters = params.build()
        val items = urls.mapIndexed { index, url -> buildItem(index, url) }
        p.setMediaItems(items, current, resumePosition ?: settings.position(media.id, episode + current, urls[current]))
        resumePosition = null
        p.setPlaybackSpeed(playbackSpeed)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !settings.subtitles(media.id)).setPreferredTextLanguage(settings.subtitleLanguage(media.id)).build()
        p.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                restoreExactTracks(p, tracks)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previous = current
                current = p.currentMediaItemIndex.coerceIn(0, urls.lastIndex)
                if (current != previous) finishedEpisode = null
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && current != previous) {
                    completed(previous)
                    if (!settings.autoNext(media.id)) p.pause()
                }
                updateStatus()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && !settings.autoNext(media.id)) {
                    completed(current)
                    finishedEpisode = current
                }
                if (playWhenReady && finishedEpisode == current) finishedEpisode = null
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && !resolving) {
                    val alignment = pendingAlignment
                    pendingAlignment = null
                    if (alignment != null && alignment.index == current && alignment.url == urls[current]) {
                        val target = RecoveryTimeline.resume(alignment.position, alignment.duration, p.duration)
                        p.seekTo(current, target)
                        settings.remember(media.id, episode + current, urls[current], target, metadata[current] ?: PlaybackMetadata())
                        p.playWhenReady = alignment.play
                        updateStatus()
                        if (target == 0L && alignment.position > 0L) status.text = "Stream timeline changed; restart or seek manually."
                    } else updateStatus()
                }
                if (state == Player.STATE_ENDED) {
                    completed(current)
                    finishedEpisode = current
                    val number = episode + current
                    if (settings.autoNext(media.id) && (media.count <= 0 || number < media.count) && advancedEpisodes.add(number)) resolveProvider(p, true)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                pendingAlignment?.let { p.playWhenReady = it.play }
                pendingAlignment = null
                lastPlaybackError = error.errorCodeName
                val failed = attemptedStreams.getOrPut(current) { mutableSetOf() }
                failed.add(urls[current])
                val alternates = fallbackUrls[current]
                while (alternates?.firstOrNull()?.let { it in failed } == true) alternates.removeFirst()
                if (alternates != null && alternates.isNotEmpty()) {
                    val alternate = alternates.removeFirst()
                    failed.add(alternate)
                    val resume = p.currentPosition.coerceAtLeast(0L)
                    pendingAlignment = Alignment(current, alternate, resume, p.duration, p.playWhenReady)
                    p.pause()
                    urls = urls.toMutableList().apply { set(current, alternate) }
                    metadata.remove(current)
                    fallbackMetadata[current]?.get(alternate)?.let { metadata[current] = it }
                    externalSubtitles.remove(current)
                    val item = buildItem(current, alternate)
                    p.replaceMediaItem(current, item)
                    p.seekTo(current, 0L)
                    p.prepare()
                    status.text = "Trying alternate server…"
                } else if (!resolving && resolveProvider(p, false)) {
                    // A fresh direct stream is being requested.
                } else {
                    status.text = "Playback failed: " + error.errorCodeName + ". Check the source or retry."
                }
            }
        })
        p.prepare()
        p.playWhenReady = resumeOnStart && finishedEpisode != current
        checkpoint.postDelayed(saveTask, 15000)
        checkpoint.postDelayed(skipTask, 250)
    }

    private fun buildItem(index: Int, url: String): MediaItem = MediaItem.Builder().setUri(url).apply {
        StreamFormat.resolve(url, metadata[index]?.mimeType)?.let { setMimeType(it) }
        val tracks = metadata[index]?.subtitles.orEmpty().mapNotNull { track ->
            SubtitleSource.mime(track.url)?.let { mime ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url)).setMimeType(mime)
                    .setLabel(track.label).setLanguage(track.language)
                    .setSelectionFlags(if (track.defaultTrack) C.SELECTION_FLAG_DEFAULT else 0).build()
            }
        }.toMutableList()
        externalSubtitles[index]?.let { subtitle ->
            subtitleMime(subtitle)?.let { mime ->
                tracks.add(MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle))
                    .setMimeType(mime).setLabel("External subtitle").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build())
            }
        }
        setSubtitleConfigurations(tracks)
    }.build()

    private fun configureAutoSkip() {
        val values = booleanArrayOf(settings.autoSkipIntro(media.id), settings.autoSkipOutro(media.id))
        AlertDialog.Builder(this).setTitle("Automatic skipping for this series")
            .setMultiChoiceItems(arrayOf("Skip intro", "Skip outro"), values) { _, index, checked -> values[index] = checked }
            .setPositiveButton("Save") { _, _ -> settings.setAutoSkip(media.id, values[0], values[1]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun skipMarker(intro: Boolean) {
        val p = player ?: return
        val marker = if (intro) metadata[current]?.intro else metadata[current]?.outro
        val target = marker?.target(p.currentPosition, p.duration)
        if (target != null) p.seekTo(target)
        else Toast.makeText(this, "No active skip interval for this stream.", Toast.LENGTH_SHORT).show()
    }

    private fun chooseProviderLanguage() {
        val p = player ?: return
        if (resolving) return
        AlertDialog.Builder(this).setTitle("Provider audio")
            .setItems(arrayOf("Sub", "Dub")) { _, choice ->
                val provider = ProviderPlayback(this)
                val match = provider.match(media.id) ?: return@setItems
                val language = if (choice == 0) "sub" else "dub"
                val index = current
                val number = episode + index
                val token = ++resolutionGeneration
                resolving = true
                status.text = "Finding " + language + " stream…"
                resolver.execute {
                    val result = runCatching { provider.resolve(match.copy(language = language), number) }
                    runOnUiThread {
                        if (player !== p || token != resolutionGeneration) return@runOnUiThread
                        resolving = false
                        if (index != current) return@runOnUiThread
                        result.onSuccess { resolved ->
                            val url = resolved.url
                            val position = p.currentPosition.coerceAtLeast(0L)
                            val playing = p.playWhenReady
                            provider.remember(media.id, match.series, match.server, language)
                            sourceAudio = language
                            provider.rememberStream(media.id, number, url, resolved.metadata)
                            val audio = if (language == "dub") "en" else "ja"
                            settings.set(media.id, settings.autoplay(media.id), audio, settings.height(media.id))
                            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO).setPreferredAudioLanguage(audio).build()
                            metadata[index] = resolved.metadata
                            externalSubtitles.remove(index)
                            fallbackUrls.remove(index)
                            fallbackMetadata.remove(index)
                            if (index + 1 < urls.size) {
                                p.removeMediaItems(index + 1, urls.size)
                                urls = urls.take(index + 1)
                                metadata.keys.retainAll(0..index)
                                externalSubtitles.keys.retainAll(0..index)
                                fallbackUrls.keys.retainAll(0..index)
                                fallbackMetadata.keys.retainAll(0..index)
                            }
                            urls = urls.toMutableList().apply { set(index, url) }
                            p.setMediaItems(urls.mapIndexed { itemIndex, video -> buildItem(itemIndex, video) }, index, position)
                            settings.remember(media.id, number, url, position, resolved.metadata)
                            recoveryAttempts.reset(number)
                            attemptedStreams.remove(index)
                            p.prepare()
                            p.playWhenReady = playing
                            updateStatus()
                        }.onFailure { status.text = it.message ?: "Language unavailable" }
                    }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    internal fun addSubtitle(): android.app.AlertDialog? {
        val p = player ?: return null
        val index = current
        val field = EditText(this).apply {
            setSingleLine()
            hint = "HTTPS .vtt, .srt or .ttml URL"
            setText(externalSubtitles[index].orEmpty())
        }
        fun applySubtitle(url: String?) {
            if (player !== p || current != index) return
            val position = p.currentPosition.coerceAtLeast(0L)
            val playing = p.playWhenReady
            if (url == null) externalSubtitles.remove(index) else externalSubtitles[index] = url
            // Recreate media sources: replacing an item with the same video URI can retain its existing source.
            p.setMediaItems(urls.mapIndexed { itemIndex, video -> buildItem(itemIndex, video) }, index, position)
            if (url != null) {
                settings.setSubtitles(media.id, true, null)
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setPreferredTextLanguage(null).build()
            }
            p.prepare()
            p.playWhenReady = playing
        }
        return AlertDialog.Builder(this).setTitle("External subtitle for this episode").setView(field)
            .setPositiveButton("Attach") { _, _ ->
                val url = field.text.toString().trim()
                if (subtitleMime(url) == null) Toast.makeText(this, "Use a valid HTTPS subtitle URL.", Toast.LENGTH_LONG).show()
                else applySubtitle(url)
            }.setNeutralButton("Remove") { _, _ -> applySubtitle(null) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun enterMiniPlayer() {
        if (player == null || !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        if (isInPictureInPictureMode) return
        val size = player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            val aspect = size.width.toDouble() * size.pixelWidthHeightRatio / size.height
            if (aspect.isFinite() && aspect in (1.0 / 2.39)..2.39)
                android.util.Rational((aspect * 10000).toInt(), 10000)
            else android.util.Rational(16, 9)
        } else android.util.Rational(16, 9)
        val bounds = android.graphics.Rect()
        val builder = android.app.PictureInPictureParams.Builder().setAspectRatio(ratio)
        if (playerView.getGlobalVisibleRect(bounds) && !bounds.isEmpty) builder.setSourceRectHint(bounds)
        val entered = runCatching { enterPictureInPictureMode(builder.build()) }.getOrDefault(false)
        if (!entered) Toast.makeText(this, "Picture-in-Picture unavailable", Toast.LENGTH_SHORT).show()
    }

    override fun onPictureInPictureModeChanged(inPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig)
        if (!::toolbar.isInitialized) return
        toolbar.visibility = if (inPictureInPictureMode) android.view.View.GONE else android.view.View.VISIBLE
        status.visibility = toolbar.visibility
        playerView.useController = !inPictureInPictureMode
        if (inPictureInPictureMode) playerView.hideController()
        else applyFullscreen()
    }

    private fun trackScope(): String = playbackSource + "|" + urls.getOrNull(current).orEmpty()

    private fun trackChoices(tracks: androidx.media3.common.Tracks, type: Int): List<Pair<androidx.media3.common.Tracks.Group, Int>> =
        tracks.groups.filter { it.type == type }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
        }

    private fun trackSignature(group: androidx.media3.common.Tracks.Group, index: Int): String {
        val format = group.getTrackFormat(index)
        return org.json.JSONArray(listOf(format.id, format.label, format.language, format.sampleMimeType,
            format.codecs, format.width, format.height, format.channelCount, format.sampleRate,
            format.bitrate, format.roleFlags)).toString()
    }

    private fun restoreExactTracks(p: Player, tracks: androidx.media3.common.Tracks) {
        if (restoringTracks || player !== p || urls.isEmpty()) return
        val builder = p.trackSelectionParameters.buildUpon()
        var changed = false
        for (type in listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT)) {
            if (type == C.TRACK_TYPE_TEXT && !settings.subtitles(media.id)) continue
            val saved = exactTracks.load(media.id, type, trackScope()) ?: continue
            val choices = trackChoices(tracks, type)
            val index = TrackPreferences.resolve(saved, choices.map { trackSignature(it.first, it.second) }) ?: continue
            val (group, track) = choices[index]
            val override = TrackSelectionOverride(group.mediaTrackGroup, track)
            if (p.trackSelectionParameters.overrides[group.mediaTrackGroup] == override) continue
            builder.clearOverridesOfType(type).setOverrideForType(override)
            changed = true
        }
        if (changed) {
            restoringTracks = true
            try { p.trackSelectionParameters = builder.build() } finally { restoringTracks = false }
        }
    }

    private fun chooseTrack(type: Int) {
        val p = player ?: return
        val choices = trackChoices(p.currentTracks, type)
        val scope = trackScope()
        val text = type == C.TRACK_TYPE_TEXT
        val labels = mutableListOf(if (text) "Off" else "Automatic")
        choices.forEach { (group, index) ->
            val format = group.getTrackFormat(index)
            labels.add(if (type == C.TRACK_TYPE_VIDEO && format.height > 0) format.height.toString() + "p • " + (format.bitrate.takeIf { it > 0 }?.let { (it / 1000).toString() + " kbps" } ?: "Video track " + labels.size) else listOfNotNull(format.label, format.language).distinct().joinToString(" • ").ifBlank { "Track " + labels.size })
        }
        if (choices.isEmpty() && !text) {
            Toast.makeText(this, "No selectable tracks exposed by this stream.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this).setTitle(when (type) { C.TRACK_TYPE_TEXT -> "Subtitles"; C.TRACK_TYPE_VIDEO -> "Video tracks"; else -> "Audio tracks" })
            .setItems(labels.toTypedArray()) { _, selected ->
                if (player !== p || trackScope() != scope) return@setItems
                val builder = p.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
                    .setTrackTypeDisabled(type, text && selected == 0)
                if (selected > 0) {
                    val (group, index) = choices[selected - 1]
                    builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                    val language = group.getTrackFormat(index).language
                    if (text) {
                        settings.setSubtitles(media.id, true, language)
                        builder.setPreferredTextLanguage(language)
                    }
                    else if (type == C.TRACK_TYPE_AUDIO && !language.isNullOrBlank()) {
                        settings.set(media.id, settings.autoplay(media.id), language, settings.height(media.id))
                        builder.setPreferredAudioLanguage(language)
                    }
                } else if (text) {
                    settings.setSubtitles(media.id, false, null)
                    builder.setPreferredTextLanguage(null)
                }
                if (selected > 0) {
                    val (group, index) = choices[selected - 1]
                    exactTracks.save(media.id, type, scope, TrackPreferences.Choice(selected - 1, trackSignature(group, index)))
                } else exactTracks.clear(media.id, type)
                p.trackSelectionParameters = builder.build()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun chooseQuality() {
        val p = player ?: return
        val heights = intArrayOf(0, 360, 480, 720, 1080, 1440, 2160)
        val labels = heights.map { if (it == 0) "Automatic" else it.toString() + "p maximum" }
        AlertDialog.Builder(this).setTitle("Video quality")
            .setSingleChoiceItems(labels.toTypedArray(), heights.indexOf(settings.height(media.id))) { dialog, index ->
                val height = heights[index]
                exactTracks.clear(media.id, C.TRACK_TYPE_VIDEO)
                settings.set(media.id, settings.autoplay(media.id), settings.language(media.id), height)
                if (player === p) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setMaxVideoSize(Int.MAX_VALUE, if (height == 0) Int.MAX_VALUE else height).build()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun chooseSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(speeds.map { it.toString() + "×" }.toTypedArray(), speeds.indexOfFirst { it == playbackSpeed }) { dialog, index ->
                playbackSpeed = speeds[index]
                settings.setSpeed(media.id, playbackSpeed)
                player?.setPlaybackSpeed(playbackSpeed)
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun resolveProvider(p: ExoPlayer, next: Boolean): Boolean {
        if (playbackSource.isBlank() || resolving) return false
        val provider = ProviderPlayback(this)
        val match = provider.match(media.id)
        val endpoint = getSharedPreferences("episode_catalogs", MODE_PRIVATE).getString("endpoint_" + media.id, "").orEmpty()
        val cross = SourcePreferences(this).crossProviderFallback(media.id)
        val audio = CompatibleFallback.audio(sourceAudio)
        val canAnime = match != null && (playbackSource == "anikoto" || (cross && audio != null))
        val canCatalog = EpisodeCatalog.validHttps(endpoint) && audio != null &&
            (playbackSource == "episode_catalog" || cross)
        if (!canAnime && !canCatalog) return false
        val originalSource = playbackSource
        val height = settings.height(media.id)
        val preferredServer = getSharedPreferences("episode_catalogs", MODE_PRIVATE).getString("server_" + media.id, "").orEmpty()
        val index = current
        val number = episode + index + (if (next) 1 else 0)
        val resume = if (next) 0L else p.currentPosition.coerceAtLeast(0L)
        val priorDuration = p.duration
        val priorPlay = p.playWhenReady
        if (!next && !recoveryAttempts.claim(number)) return false
        if (!next) recoveryInFlight = number
        val excluded = if (next) emptySet() else attemptedStreams[index].orEmpty() + urls[index]
        val token = ++resolutionGeneration
        resolving = true
        status.text = if (next) "Loading next episode…" else "Refreshing stream…"
        resolver.execute {
            val result = runCatching {
                val order = listOf(originalSource, if (originalSource == "anikoto") "episode_catalog" else "anikoto")
                var selected: CompatibleFallback.Stream? = null
                for (candidate in order) {
                    if (candidate == "anikoto" && canAnime) {
                        val confirmed = checkNotNull(match)
                        val language = audio ?: confirmed.language
                        if (language.isBlank()) continue
                        val resolved = runCatching { provider.resolve(confirmed.copy(language = language), number, excluded) }.getOrNull()
                        if (resolved != null) selected = CompatibleFallback.Stream(resolved.url, resolved.metadata, candidate)
                    } else if (candidate == "episode_catalog" && canCatalog) {
                        val variant = runCatching {
                            CompatibleFallback.selectCatalog(ProviderExecution.observed(applicationContext).catalog.load(endpoint, media), number,
                                sourceAudio, height, preferredServer, excluded)
                        }.getOrNull()
                        if (variant != null) selected = CompatibleFallback.Stream(variant.url, variant.metadata, candidate)
                    }
                    if (selected != null) break
                }
                selected ?: error("No compatible stream available. Check the configured sources.")
            }
            runOnUiThread {
                if (token != resolutionGeneration || player !== p) return@runOnUiThread
                resolving = false
                recoveryInFlight = null
                if (current != index) return@runOnUiThread
                result.onSuccess { resolved ->
                    val url = resolved.url
                    if (resolved.source == "anikoto") provider.rememberStream(media.id, number, url, resolved.metadata)
                    if (resolved.source != playbackSource) {
                        playbackSource = resolved.source
                        // Future playlist entries belong to the previous provider.
                        if (index + 1 < urls.size) {
                            p.removeMediaItems(index + 1, urls.size)
                            urls = urls.take(index + 1)
                            metadata.keys.retainAll(0..index)
                            fallbackUrls.keys.retainAll(0..index)
                            fallbackMetadata.keys.retainAll(0..index)
                            externalSubtitles.keys.retainAll(0..index)
                        }
                        fallbackUrls.remove(index)
                        fallbackMetadata.remove(index)
                    }
                    if (!next) {
                        metadata.remove(index)
                        externalSubtitles.remove(index)
                        attemptedStreams.getOrPut(index) { mutableSetOf() }.add(url)
                    }
                    metadata[if (next) urls.size else index] = resolved.metadata
                    val item = buildItem(if (next) urls.size else index, url)
                    if (next) {
                        urls = urls + url
                        p.addMediaItem(item)
                        p.seekTo(urls.lastIndex, 0L)
                    } else {
                        urls = urls.toMutableList().apply { set(index, url) }
                        pendingAlignment = Alignment(index, url, resume, priorDuration, priorPlay)
                        p.pause()
                        p.replaceMediaItem(index, item)
                        p.seekTo(index, 0L)
                    }
                    p.prepare()
                    if (next) { finishedEpisode = null; p.play() }
                }.onFailure { status.text = it.message ?: "Provider unavailable" }
            }
        }
        return true
    }

    override fun onDestroy() {
        resolver.shutdownNow()
        super.onDestroy()
    }

    private fun completed(index: Int) {
        val number = episode + index
        settings.remember(media.id, number, urls[index], 0L, metadata[index] ?: PlaybackMetadata())
        History(this).record(media, number, number.toString(), "", 0L, 0L, true)
        if (settings.autoMarkWatched()) markWatched(index)
    }

    private fun markWatched(index: Int) {
        val number = episode + index
        if (!markedEpisodes.add(number)) return
        val library = Library(this)
        val prior = library.get(media.id)?.progress ?: 0
        if (prior < number) library.save(media, number)
        ProgressSync.completed(this, media, number)
    }

    private fun toggleFullscreen() {
        fullscreen = !fullscreen
        applyFullscreen()
    }

    private fun applyFullscreen() {
        if (!::fullscreenButton.isInitialized || isInPictureInPictureMode) return
        fullscreenButton.text = if (fullscreen) "Exit fullscreen" else "Fullscreen"
        val orientation = if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (requestedOrientation != orientation) requestedOrientation = orientation
        applySystemBars()
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars() {
        if (isInPictureInPictureMode) return
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let { controller ->
                val bars = android.view.WindowInsets.Type.systemBars()
                if (fullscreen) {
                    controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(bars)
                } else {
                    controller.show(bars)
                }
            }
        } else {
            window.decorView.systemUiVisibility = if (fullscreen)
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            else 0
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::fullscreenButton.isInitialized) applySystemBars()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (fullscreen && !isInPictureInPictureMode) {
            fullscreen = false
            applyFullscreen()
        } else super.onBackPressed()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBundle("externalSubtitles", Bundle().apply { externalSubtitles.forEach { (index, url) -> putString(index.toString(), url) } })
        outState.putString("playbackMetadata", org.json.JSONArray().apply { urls.indices.forEach { put(metadata[it]?.json() ?: org.json.JSONObject()) } }.toString())
        outState.putBoolean("fullscreen", fullscreen)
        outState.putFloat("speed", playbackSpeed)
        outState.putBoolean("playing", pendingAlignment?.play ?: player?.playWhenReady ?: resumeOnStart)
        outState.putLong("position", player?.currentPosition ?: resumePosition ?: 0L)
        outState.putInt("current", current)
        outState.putInt("finishedEpisode", finishedEpisode ?: -1)
        outState.putString("sourceAudio", sourceAudio)
        outState.putString("playbackSource", playbackSource)
        outState.putStringArrayList("resolvedUrls", ArrayList(urls))
        outState.putString("fallbackMetadata", org.json.JSONArray().apply {
            urls.indices.forEach { index ->
                put(org.json.JSONObject().apply {
                    fallbackUrls[index].orEmpty().forEach { url -> fallbackMetadata[index]?.get(url)?.let { put(url, it.json()) } }
                })
            }
        }.toString())
        outState.putString("remainingFallbacks", org.json.JSONArray().apply { urls.indices.forEach { index -> put(org.json.JSONArray(fallbackUrls[index]?.toList().orEmpty())) } }.toString())
        outState.putBundle("recoveryBudget", Bundle().apply { recoveryAttempts.snapshot().forEach { (number, count) -> putInt(number.toString(), if (number == recoveryInFlight) count - 1 else count) } })
        outState.putBundle("attemptedStreams", Bundle().apply { attemptedStreams.forEach { (index, values) -> putStringArrayList(index.toString(), ArrayList(values)) } })
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        resolutionGeneration++
        checkpoint.removeCallbacks(saveTask)
        checkpoint.removeCallbacks(skipTask)
        recoveryInFlight?.let { recoveryAttempts.refund(it) }
        recoveryInFlight = null
        if (resolving) advancedEpisodes.remove(episode + current)
        resolving = false
        player?.let {
            resumeOnStart = (pendingAlignment?.play ?: it.playWhenReady) && finishedEpisode != current
            resumePosition = if (finishedEpisode == current || it.playbackState == Player.STATE_ENDED) 0L else it.currentPosition.coerceAtLeast(0L)
            savePosition(it)
            playerView.player = null
            it.release()
        }
        pendingAlignment = null
        player = null
        super.onStop()
    }
}
