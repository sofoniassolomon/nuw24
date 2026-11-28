package et.digihealth.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** "/lab/orders/?x=1" from a full address (or the same text if it is already a path). */
fun pathOf(url: String): String = Uri.parse(url).path ?: "/"

/** True when [path] is [base] or lies under it ("/lab/orders/5/" is under "/lab/orders/"). */
fun pathUnder(path: String, base: String): Boolean {
    val b = base.trimEnd('/')
    if (b.isEmpty()) return path == "/"   // the home page "/" matches only itself, not every page
    return path == base || path == b || path.startsWith("$b/")
}

/** "Verify a prescription · DigiHealth" -> "Verify a prescription". */
fun cleanTitle(raw: String): String {
    var t = raw.trim()
    for (sep in listOf(" · ", " | ", " - ", " – ", " — ")) {
        val i = t.indexOf(sep)
        if (i > 0) t = t.substring(0, i)
    }
    return t
}

/** Same scheme, host and port as the server: such links stay in the app, everything else opens outside it. */
fun sameOrigin(uri: Uri, base: String): Boolean {
    val b = Uri.parse(base)
    return uri.scheme.equals(b.scheme, ignoreCase = true) &&
        uri.host.equals(b.host, ignoreCase = true) &&
        effectivePort(uri) == effectivePort(b)
}

private fun effectivePort(u: Uri): Int = when {
    u.port > 0 -> u.port
    u.scheme.equals("https", ignoreCase = true) -> 443
    else -> 80
}
