package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Aggiornamento dell'app dall'ultima Release su GitHub */
object Updater {
    private const val BASE = "https://github.com/p67906265-spec/Ruota-della-Fortuna-TV/releases/latest/download/"
    private var busy = false

    /** manual = richiesto dal pulsante: avvisa anche se non c'è niente di nuovo */
    fun check(activity: Activity, manual: Boolean) {
        if (busy) return
        thread {
            val latest = try {
                open("version.txt").inputStream.bufferedReader().use { it.readText().trim() }
            } catch (e: Exception) { null }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "0"
                when {
                    latest != null && newer(latest, current) -> AlertDialog.Builder(activity)
                        .setTitle("Nuova versione $latest")
                        .setMessage("Versione installata: $current. Aggiorno il gioco?")
                        .setNegativeButton("PIÙ TARDI", null)
                        .setPositiveButton("AGGIORNA") { _, _ -> install(activity) }
                        .show()
                    manual -> toast(activity,
                        if (latest == null) "Controllo non riuscito" else "Hai già l'ultima versione ($current)")
                }
            }
        }
    }

    private fun open(file: String) = (URL(BASE + file).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 20000
        useCaches = false
    }

    private fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Scarica l'APK e lo passa all'installatore di Android, che chiede conferma */
    private fun install(activity: Activity) {
        busy = true
        toast(activity, "Scarico l'aggiornamento…")
        val app = activity.applicationContext
        thread {
            var session: PackageInstaller.Session? = null
            try {
                val installer = app.packageManager.packageInstaller
                val id = installer.createSession(
                    PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                val s = installer.openSession(id)
                session = s
                s.openWrite("ruota.apk", 0, -1).use { out ->
                    open("ruota.apk").inputStream.use { it.copyTo(out) }
                    s.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(app, id, Intent(app, UpdateReceiver::class.java), flags)
                s.commit(result.intentSender)
                s.close()
            } catch (e: Exception) {
                session?.abandon()
                activity.runOnUiThread { toast(app, "Aggiornamento non riuscito: ${e.message}") }
            } finally {
                busy = false
            }
        }
    }

    fun toast(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_LONG).show()
}

class UpdateReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let {
                    context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> Updater.toast(context,
                "Installazione non riuscita: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        }
    }
}
