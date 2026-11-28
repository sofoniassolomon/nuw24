package et.digihealth.app

import android.content.Context
import java.net.URI

/** Small settings kept on the phone. Nothing here is secret: the sign-in cookie lives in the WebView, never in these preferences. */
object Prefs {
    private const val FILE = "digihealth"
    private const val SERVER = "server"
    private const val INTRO_SEEN = "intro_seen"
    private const val ROLE_SEEN = "role_seen"
    private const val LAST_ALERT = "last_alert"

    /** Phones and emulators may use plain http only for these development addresses (see network_security_config.xml). */
    private val DEV_HOSTS = setOf("10.0.2.2", "localhost", "127.0.0.1")

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun server(ctx: Context): String = sp(ctx).getString(SERVER, null) ?: BuildConfig.SERVER_URL

    fun setServer(ctx: Context, value: String) {
        sp(ctx).edit().putString(SERVER, value).apply()
    }

    fun resetServer(ctx: Context) {
        sp(ctx).edit().remove(SERVER).apply()
    }

    fun introSeen(ctx: Context): Boolean = sp(ctx).getBoolean(INTRO_SEEN, false)

    fun setIntroSeen(ctx: Context) {
        sp(ctx).edit().putBoolean(INTRO_SEEN, true).apply()
    }

    fun roleSeen(ctx: Context, profileKey: String): Boolean =
        sp(ctx).getStringSet(ROLE_SEEN, emptySet())?.contains(profileKey) == true

    fun setRoleSeen(ctx: Context, profileKey: String) {
        val now = HashSet(sp(ctx).getStringSet(ROLE_SEEN, emptySet()) ?: emptySet())
        now.add(profileKey)
        sp(ctx).edit().putStringSet(ROLE_SEEN, now).apply()
    }

    /** Id of the newest notification the app has already dealt with. -1 means "never asked yet". */
    fun lastAlert(ctx: Context): Long = sp(ctx).getLong(LAST_ALERT, -1L)

    fun setLastAlert(ctx: Context, id: Long) {
        sp(ctx).edit().putLong(LAST_ALERT, id).apply()
    }

    /**
     * Turns what a person typed into "scheme://host[:port]", or null when it is not acceptable.
     * https is required; http is accepted only for the development hosts.
     */
    fun normalizeServer(raw: String): String? {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return null
        if (!s.contains("://")) s = "https://$s"
        val uri = try {
            URI(s)
        } catch (e: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (scheme != "https" && !(scheme == "http" && host in DEV_HOSTS)) return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }
}
