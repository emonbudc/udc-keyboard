package xyz.repdoc.udckeyboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto update check (owner order 2026-12-28). Asks the public GitHub
 * Releases API for the latest release of emonbudc/udc-keyboard and
 * compares its tag with the installed version. No typed text or
 * personal data is sent — it is a plain version-check request.
 * Automatic checks run at most once per 24 hours (app open or first
 * keyboard open of the day) and can be turned off in Advanced
 * settings. Failures (offline etc.) are silent. Updates are never
 * installed silently: the user taps through to the APK download and
 * Android asks for confirmation as usual.
 */
object UpdateChecker {

    private const val LATEST_URL =
        "https://api.github.com/repos/emonbudc/udc-keyboard/releases/latest"
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    enum class Result { UPDATE_AVAILABLE, UP_TO_DATE, FAILED, SKIPPED }

    fun currentVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0)
            .versionName ?: "0.0.0"
    } catch (e: Exception) {
        "0.0.0"
    }

    fun latestKnown(context: Context): String =
        Prefs.prefs(context).getString(Prefs.KEY_UPDATE_LATEST, "") ?: ""

    fun updateAvailable(context: Context): Boolean {
        val latest = latestKnown(context)
        return latest.isNotEmpty() &&
            compareVersions(latest, currentVersion(context)) > 0
    }

    /** Numeric dotted-version compare: >0 when [a] is newer than [b]. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").split(".")
            .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pb = b.trim().removePrefix("v").split(".")
            .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /**
     * Check now. Automatic calls ([force] = false) respect the
     * Advanced toggle and the 24h throttle; "Check now" forces.
     * Callback runs on the main thread.
     */
    fun check(
        context: Context,
        force: Boolean,
        callback: ((Result) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val prefs = Prefs.prefs(appContext)
        if (!force) {
            if (!prefs.getBoolean(Prefs.KEY_UPDATE_CHECK, true)) {
                callback?.invoke(Result.SKIPPED)
                return
            }
            val last = prefs.getLong(Prefs.KEY_UPDATE_LAST_CHECK, 0L)
            if (System.currentTimeMillis() - last < DAY_MS) {
                callback?.invoke(
                    if (updateAvailable(appContext)) Result.UPDATE_AVAILABLE
                    else Result.SKIPPED
                )
                return
            }
        }
        Thread {
            var result = Result.FAILED
            try {
                val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "UDC-Keyboard-update-check")
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name")
                        .removePrefix("v").trim()
                    val pageUrl = json.optString("html_url")
                    var apkUrl = ""
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name")
                            if (name.endsWith(".apk") &&
                                (name.contains("arm64") || apkUrl.isEmpty())
                            ) {
                                apkUrl = asset.optString("browser_download_url")
                                if (name.contains("arm64")) break
                            }
                        }
                    }
                    if (tag.isNotEmpty()) {
                        prefs.edit()
                            .putString(Prefs.KEY_UPDATE_LATEST, tag)
                            .putString(Prefs.KEY_UPDATE_PAGE_URL, pageUrl)
                            .putString(Prefs.KEY_UPDATE_APK_URL, apkUrl)
                            .putLong(
                                Prefs.KEY_UPDATE_LAST_CHECK,
                                System.currentTimeMillis()
                            )
                            .apply()
                        result = if (compareVersions(
                                tag, currentVersion(appContext)
                            ) > 0
                        ) Result.UPDATE_AVAILABLE else Result.UP_TO_DATE
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                result = Result.FAILED // silent: offline is not an error to spam
            }
            if (callback != null) {
                Handler(Looper.getMainLooper()).post { callback(result) }
            }
        }.start()
    }

    /** Open the APK download (or release page) in the browser. */
    fun openDownload(context: Context) {
        val prefs = Prefs.prefs(context)
        val url = prefs.getString(Prefs.KEY_UPDATE_APK_URL, "")
            ?.takeIf { it.isNotEmpty() }
            ?: prefs.getString(Prefs.KEY_UPDATE_PAGE_URL, "")
                ?.takeIf { it.isNotEmpty() }
            ?: "https://github.com/emonbudc/udc-keyboard/releases/latest"
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // No browser available: nothing sensible to do.
        }
    }
}
