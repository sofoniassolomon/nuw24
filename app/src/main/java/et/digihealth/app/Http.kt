package et.digihealth.app

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/** The answer to a request the app makes by itself (not through a web page). */
sealed interface Reply {
    data class Ok(val body: String) : Reply

    /** HTTP 401, or a redirect to the sign-in page: nobody is signed in (any more). */
    data object SignedOut : Reply

    /** Redirected somewhere else: a step such as two-factor, a forced password change or consent is still pending. */
    data class Gate(val location: String) : Reply

    data class Failed(val message: String) : Reply
}

object Http {
    const val LOGIN_PATH = "/login/"

    val userAgent: String get() = "DigiHealthAndroid/${BuildConfig.VERSION_NAME} DigiHealthNative/${BuildConfig.VERSION_NAME}"

    suspend fun get(ctx: Context, path: String): Reply = withContext(Dispatchers.IO) { call(ctx, "GET", path, null) }

    /** POST with no body, signed with the CSRF token the server gave us (used to sign out). */
    suspend fun post(ctx: Context, path: String, csrf: String): Reply = withContext(Dispatchers.IO) { call(ctx, "POST", path, csrf) }

    private fun call(ctx: Context, method: String, path: String, csrf: String?): Reply {
        val base = Prefs.server(ctx)
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(base + path).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
            // The WebView and this client share one cookie jar, so being signed in on a page means being signed in here.
            cookieJar().getCookie(base)?.let { conn.setRequestProperty("Cookie", it) }
            if (method == "POST") {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(0)
                conn.setRequestProperty("X-CSRFToken", csrf.orEmpty())
                conn.setRequestProperty("Referer", "$base/")
            }
            val code = conn.responseCode
            storeCookies(base, conn)
            when {
                code == 401 -> Reply.SignedOut
                code in 300..399 -> {
                    val location = conn.getHeaderField("Location").orEmpty()
                    if (pathOf(location) == LOGIN_PATH) Reply.SignedOut else Reply.Gate(location)
                }
                code in 200..299 -> Reply.Ok(conn.inputStream.bufferedReader().use { it.readText() })
                else -> Reply.Failed("HTTP $code")
            }
        } catch (e: IOException) {
            Reply.Failed(e.message ?: "network")
        } catch (e: RuntimeException) {
            Reply.Failed(e.message ?: "error")
        } finally {
            conn?.disconnect()
        }
    }

    private fun cookieJar(): CookieManager = CookieManager.getInstance()

    private fun storeCookies(base: String, conn: HttpURLConnection) {
        val jar = cookieJar()
        for ((name, values) in conn.headerFields) {
            if (name != null && name.equals("Set-Cookie", ignoreCase = true)) {
                values.forEach { jar.setCookie(base, it) }
            }
        }
        jar.flush()
    }

    private fun pathOf(location: String): String = try {
        URI(location).path ?: ""
    } catch (e: Exception) {
        ""
    }
}
