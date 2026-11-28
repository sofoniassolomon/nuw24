package et.digihealth.app

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/** What the server (GET /app/profile/) says about the signed-in person. The app builds its whole shell from this. */

data class MenuItem(val id: String, val label: String, val url: String, val icon: String)

data class WelcomePage(val title: String, val text: String, val icon: String)

data class PaletteSpec(val primary: Color, val dark: Color, val soft: Color, val ink: Color)

data class AppProfile(
    val key: String,
    val layout: String,
    val system: String,
    val systemName: String,
    val role: String,
    val name: String,
    val palette: PaletteSpec,
    val welcome: List<WelcomePage>,
    val menu: List<MenuItem>,
    val bottom: List<String>,
    val home: String,
    val sos: String,
    val logout: String,
    val csrf: String,
    val emergencyNumber: String,
    val alertsUrl: String,
) {
    val bottomItems: List<MenuItem> get() = bottom.mapNotNull { id -> menu.firstOrNull { it.id == id } }
    val moreItems: List<MenuItem> get() = menu.filter { it.id !in bottom }
    val notificationsItem: MenuItem? get() = menu.firstOrNull { it.id == "notifications" }
    val canScan: Boolean get() = key == "pharmacy" || key == "lab"
}

object Layouts {
    const val SIDEBAR = "sidebar"
    const val BOTTOM = "bottom"
    const val FULLSCREEN = "fullscreen"
}

val DefaultPalette = PaletteSpec(
    primary = Color(0xFFDF5340),
    dark = Color(0xFFB53A2A),
    soft = Color(0xFFFDE9E5),
    ink = Color(0xFF2B1A18),
)

private fun hex(value: String, fallback: Color): Color = try {
    Color(android.graphics.Color.parseColor(value))
} catch (e: IllegalArgumentException) {
    fallback
}

private fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    val out = ArrayList<JSONObject>(length())
    for (i in 0 until length()) optJSONObject(i)?.let { out.add(it) }
    return out
}

/** Only a path on the server is ever followed ("/lab/"), never a full address or a "//host" link. */
fun safePath(url: String?, fallback: String = "/"): String {
    val u = url?.trim().orEmpty()
    return if (u.startsWith("/") && !u.startsWith("//")) u else fallback
}

fun parseProfile(body: String): AppProfile {
    val j = JSONObject(body)
    val pal = j.optJSONObject("palette")
    val palette = if (pal == null) DefaultPalette else PaletteSpec(
        primary = hex(pal.optString("primary"), DefaultPalette.primary),
        dark = hex(pal.optString("dark"), DefaultPalette.dark),
        soft = hex(pal.optString("soft"), DefaultPalette.soft),
        ink = hex(pal.optString("ink"), DefaultPalette.ink),
    )
    val menu = j.optJSONArray("menu").objects().map {
        MenuItem(it.optString("id"), it.optString("label"), safePath(it.optString("url")), it.optString("icon"))
    }
    val bottom = ArrayList<String>()
    j.optJSONArray("bottom")?.let { a -> for (i in 0 until a.length()) bottom.add(a.optString(i)) }
    return AppProfile(
        key = j.optString("profile", "staff"),
        layout = j.optString("layout", Layouts.SIDEBAR),
        system = j.optString("system"),
        systemName = j.optString("system_name"),
        role = j.optString("role"),
        name = j.optString("name"),
        palette = palette,
        welcome = j.optJSONArray("welcome").objects().map { WelcomePage(it.optString("title"), it.optString("text"), it.optString("icon")) },
        menu = menu,
        bottom = bottom,
        home = safePath(j.optString("home"), menu.firstOrNull()?.url ?: "/"),
        sos = j.optString("sos").let { if (it.isEmpty()) "" else safePath(it, "") },
        logout = safePath(j.optString("logout"), "/logout/"),
        csrf = j.optString("csrf"),
        emergencyNumber = j.optString("emergency_number"),
        alertsUrl = safePath(j.optString("alerts"), "/app/alerts/"),
    )
}

data class AlertItem(val id: Long, val message: String, val url: String)

data class AlertPage(val unread: Int, val latest: Long, val items: List<AlertItem>)

fun parseAlerts(body: String): AlertPage {
    val j = JSONObject(body)
    return AlertPage(
        unread = j.optInt("unread", 0),
        latest = j.optLong("latest", 0L),
        items = j.optJSONArray("items").objects().map {
            AlertItem(it.optLong("id"), it.optString("message"), safePath(it.optString("url"), "/notifications/"))
        },
    )
}
