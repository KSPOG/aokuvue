package app.aokuvue.android

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.*
import java.util.concurrent.Executors

class AccountActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var vault: AccountToken
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private var destroyed = false
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vault = AccountToken(this)
        render()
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
        setOnClickListener { if (!busy) action() }
    }

    private fun render() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.aokuvue_background))
            val inset = (16 * resources.displayMetrics.density + 0.5f).toInt()
            setPadding(inset, inset, inset, inset)
        }
        root.addView(label("AniList account"))
        root.addView(button("Back") { finish() })
        status = label("")
        root.addView(status)
        val token = vault.read()
        if (token == null) {
            if (vault.userId() > 0) root.addView(button("Forget unavailable account credentials") {
                val account = vault.userId()
                android.app.AlertDialog.Builder(this).setTitle("Forget account?")
                    .setMessage("The saved token is unavailable. This discards pending changes for that account, but keeps your local library.")
                    .setPositiveButton("Forget") { _, _ -> vault.clear(); SyncQueue(this).clear(account); render() }
                    .setNegativeButton("Cancel", null).show()
            })
            root.addView(label("Sign in using AniList's website, then paste the access token provided by AniList. Your password is never entered in Aokuvue."))
            root.addView(button("Open AniList authorization") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://anilist.co/api/v2/oauth/authorize?client_id=48788&response_type=token"))) }
                    .onFailure { status.text = "Unable to open browser." }
            })
            val field = EditText(this).apply {
                isSaveEnabled = false
                hint = "AniList access token"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                setSingleLine()
                setTextColor(Color.WHITE)
                setHintTextColor(Color.LTGRAY)
            }
            root.addView(field)
            root.addView(button("Connect account") {
                val value = field.text.toString().trim()
                if (value.isBlank() || value.any { it.isWhitespace() } || value.length > 8192) {
                    status.text = "Enter a valid access token."
                } else task("Verifying account…", {
                    val viewer = AniListAccount(value).viewer()
                    viewer
                }) { viewer ->
                    if (vault.userId() > 0 && vault.userId() != viewer.id) {
                        field.text.clear()
                        status.text = "This token belongs to a different account. Disconnect the previous account before switching."
                        return@task
                    }
                    runCatching { vault.save(value, viewer.id) }.onFailure {
                        status.text = "Unable to securely save account."
                        return@task
                    }
                    field.text.clear()
                    render()
                    status.text = "Connected as " + viewer.name
                }
            })
        } else {
            root.addView(label("Connected account ID: " + vault.userId()))
            root.addView(button("Reauthorize connected account") {
                val field = EditText(this).apply {
                    hint = "New AniList access token"
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    setSingleLine()
                    isSaveEnabled = false
                }
                android.app.AlertDialog.Builder(this).setTitle("Renew AniList authorization")
                    .setMessage("Open AniList authorization, approve access and paste the new token. Your queue and settings are retained for the same account.")
                    .setNeutralButton("Open AniList") { _, _ ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://anilist.co/api/v2/oauth/authorize?client_id=48788&response_type=token"))) }
                            .onFailure { status.text = "Unable to open browser." }
                    }
                    .setView(field)
                    .setPositiveButton("Verify and save") { _, _ ->
                        val value = field.text.toString().trim()
                        field.text.clear()
                        val session = vault.session()
                        if (session == null || value.isBlank() || value.length > 8192 || value.any { it.isWhitespace() }) {
                            status.text = "Enter a valid access token."
                        } else task("Verifying renewed authorization…", {
                            val viewer = AniListAccount(value).viewer()
                            check(viewer.id == session.account) { "Token belongs to a different account." }
                            viewer
                        }) { viewer ->
                            runCatching { vault.whileCurrent(session) { vault.save(value, viewer.id) } }
                                .onSuccess { render(); status.text = "Authorization renewed. Pending changes retained."; ProgressSync.retry(this) }
                                .onFailure { status.text = "Account changed or token could not be saved." }
                        }
                    }.setNegativeButton("Cancel", null).show()
            })
            root.addView(label("Library synchronisation"))
            root.addView(button("Synchronise now") {
                busy = true
                status.text = "Sending pending changes and refreshing library…"
                ProgressSync.syncNow(this) { result ->
                    if (!destroyed) {
                        busy = false
                        render()
                        status.text = result.fold({ "Library refreshed • " + it + " queued changes remaining" }, { it.message ?: "Synchronisation failed" })
                    }
                }
            })
            root.addView(button("Refresh account profile") {
                task("Loading profile…", { AniListAccount(token).viewer() }) { viewer ->
                    status.text = "Connected as " + viewer.name
                }
            })
            root.addView(button("Refresh AniList library") {
                busy = true
                status.text = "Refreshing anime and manga…"
                ProgressSync.refreshLibrary(this) { result ->
                    if (!destroyed) {
                        busy = false
                        status.text = result.fold(
                            { "Refreshed " + it + " titles. Higher local progress preserved." },
                            { it.message ?: "AniList refresh failed." })
                    }
                }
            })
            root.addView(CheckBox(this).apply {
                text = "Automatically refresh AniList library on app resume"
                setTextColor(Color.WHITE)
                isChecked = vault.autoImport()
                setOnCheckedChangeListener { _, checked ->
                    vault.setAutoImport(checked)
                    if (checked) ProgressSync.retry(this@AccountActivity)
                }
            })
            root.addView(CheckBox(this).apply {
                text = "Send completed episode and chapter progress to AniList"
                setTextColor(Color.WHITE)
                isChecked = vault.autoSync()
                setOnCheckedChangeListener { _, checked -> vault.setAutoSync(checked); if (checked) ProgressSync.retry(this@AccountActivity) }
            })
            root.addView(label("Pending changes"))
            root.addView(button("Retry pending progress (" + SyncQueue(this).entries(vault.userId()).size + ")") {
                ProgressSync.retry(this)
                status.text = if (vault.autoSync()) "Retry requested. Reopen account settings to refresh pending count." else "Enable progress sync first."
            })
            root.addView(label("Pending explicit progress corrections: " + SyncQueue(this).manualEntries(vault.userId()).size))
            root.addView(button("Retry explicit progress corrections") {
                ProgressSync.retry(this)
                status.text = "Retry requested for explicitly queued corrections."
            })
            root.addView(label("Pending list status updates: " + SyncQueue(this).statuses(vault.userId()).size))
            root.addView(button("Retry list status updates") {
                ProgressSync.retry(this)
                status.text = "Retry requested for explicitly queued status changes."
            })
            root.addView(label("Pending remote deletions: " + SyncQueue(this).deletions(vault.userId()).size))
            root.addView(button("Retry remote deletions") {
                ProgressSync.retry(this)
                status.text = "Retry requested for explicitly confirmed deletions."
            })
            root.addView(button("Refresh pending counts") { render() })
            root.addView(button("Disconnect account") {
                val queue = SyncQueue(this)
                val id = vault.userId()
                val pending = queue.entries(id).size + queue.manualEntries(id).size + queue.statuses(id).size + queue.deletions(id).size
                android.app.AlertDialog.Builder(this).setTitle("Disconnect AniList?")
                    .setMessage("Your local library will be retained. Disconnecting removes the saved token and discards " + pending + " queued changes on this device. Already synced changes are not undone.")
                    .setPositiveButton("Disconnect") { _, _ ->
                        vault.clear()
                        queue.clear(id)
                        render()
                        status.text = "Disconnected. Local library retained."
                    }.setNegativeButton("Cancel", null).show()
            })
        }
        setContentView(ScrollView(this).apply { addView(root); ScreenInsets.attach(this) })
    }

    private fun <T> task(message: String, work: () -> T, success: (T) -> Unit) {
        if (busy) return
        busy = true
        status.text = message
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (destroyed) return@runOnUiThread
                busy = false
                result.onSuccess(success).onFailure { status.text = it.message ?: "AniList request failed." }
            }
        }
    }

    override fun onDestroy() {
        destroyed = true
        worker.shutdownNow()
        super.onDestroy()
    }
}
