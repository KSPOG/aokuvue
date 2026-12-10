package app.aokuvue.android

import android.content.Context
import java.util.concurrent.Executors

object ProgressSync {
    private val worker = Executors.newSingleThreadExecutor()
    fun completed(context: Context, media: MediaTitle, progress: Int) {
        if (progress <= 0) return
        val app = context.applicationContext
        val vault = AccountToken(app)
        if (!vault.autoSync()) return
        val account = vault.userId()
        if (account <= 0) return
        worker.execute {
            if (!vault.autoSync() || vault.userId() != account) return@execute
            val token = vault.read() ?: return@execute
            val result = runCatching {
                val api = AniListAccount(token)
                check(api.viewer().id == account) { "Account changed" }
                if (vault.autoSync() && vault.userId() == account) api.pushProgress(account, media, progress)
            }
            if (result.isFailure) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(app, "AniList progress update failed. Local progress retained.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
