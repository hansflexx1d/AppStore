package id.rak.store

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class StoreApp(val name: String, val repo: String, val category: String, val desc: String) {
    val owner get() = repo.substringBefore('/')
}

fun loadApps(context: Context): List<StoreApp> {
    val array = JSONArray(context.assets.open("apps.json").bufferedReader().use { it.readText() })
    return (0 until array.length()).map {
        val o = array.getJSONObject(it)
        StoreApp(o.getString("name"), o.getString("repo"), o.getString("category"), o.getString("desc"))
    }
}

object Downloader {
    // repo -> persen unduhan; -1 artinya masih mencari file
    val progress = mutableStateMapOf<String, Int>()

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "Rak-Store")
        c.connectTimeout = 15000
        c.readTimeout = 30000
        if (c.responseCode !in 200..299) {
            val code = c.responseCode
            error(if (code == 403 || code == 429) "Batas akses GitHub tercapai, coba lagi nanti" else "Gagal ($code)")
        }
        return c
    }

    private fun findApk(repo: String): String {
        val json = open("https://api.github.com/repos/$repo/releases/latest")
            .inputStream.bufferedReader().use { it.readText() }
        val assets = JSONObject(json).getJSONArray("assets")
        val apks = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk") }
        fun has(o: JSONObject, s: String) = o.getString("name").lowercase().contains(s)
        val best = apks.firstOrNull { has(it, "arm64") }
            ?: apks.firstOrNull { has(it, "universal") }
            ?: apks.firstOrNull { !has(it, "x86") && !has(it, "armeabi") }
            ?: error("Rilis terbaru tidak punya APK yang cocok")
        return best.getString("browser_download_url")
    }

    suspend fun install(context: Context, app: StoreApp) {
        if (app.repo in progress) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "Izinkan Rak memasang aplikasi, lalu tekan lagi", Toast.LENGTH_LONG).show()
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            )
            return
        }
        progress[app.repo] = -1
        try {
            withContext(Dispatchers.IO) {
                val c = open(findApk(app.repo))
                val total = c.contentLengthLong
                val file = File(context.cacheDir, "${app.repo.replace('/', '_')}.apk")
                c.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) progress[app.repo] = (done * 100 / total).toInt()
                        }
                    }
                }
                commit(context, file)
                file.delete()
            }
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: "Gagal mengunduh", Toast.LENGTH_LONG).show()
        } finally {
            progress.remove(app.repo)
        }
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val id = installer.createSession(
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        )
        installer.openSession(id).use { session ->
            session.openWrite("app.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, MainActivity::class.java).setAction("id.rak.store.INSTALL")
            val pending = PendingIntent.getActivity(
                context, id, intent,
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            session.commit(pending.intentSender)
        }
    }
}
