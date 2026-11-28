package et.digihealth.app

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

/** Which full-screen state the app is in. */
sealed interface Screen {
    data object Splash : Screen
    data object Intro : Screen
    data class Login(val startPath: String) : Screen
    data object Offline : Screen
    data class Shell(val profile: AppProfile, val showWelcome: Boolean) : Screen
}

class SessionViewModel(private val app: Application) : AndroidViewModel(app) {
    var screen by mutableStateOf<Screen>(Screen.Splash)
        private set
    var notice by mutableStateOf<String?>(null)
    var unread by mutableIntStateOf(0)
        private set
    var newAlert by mutableStateOf<AlertItem?>(null)
    /** A page to open as soon as the shell is showing (set when a notification is tapped). */
    var pendingUrl by mutableStateOf<String?>(null)
    var server by mutableStateOf(Prefs.server(app))
        private set

    private var checking = false

    init {
        if (Prefs.introSeen(app)) check() else screen = Screen.Intro
    }

    fun introDone() {
        Prefs.setIntroSeen(app)
        screen = Screen.Splash
        check()
    }

    /**
     * Asks the server who is signed in. Called at start and after every page the sign-in WebView finishes loading,
     * so the app moves on by itself the moment the website's own sign-in (with two-factor and consent) is complete.
     */
    fun check() {
        if (checking) return
        checking = true
        viewModelScope.launch {
            try {
                when (val reply = Http.get(app, "/app/profile/")) {
                    is Reply.Ok -> enter(reply.body)
                    Reply.SignedOut -> if (screen !is Screen.Login) screen = Screen.Login(Http.LOGIN_PATH)
                    // Signed in but a step is pending (two-factor, new password, consent): the website shows that step.
                    is Reply.Gate -> if (screen !is Screen.Login) screen = Screen.Login("/")
                    is Reply.Failed -> if (screen is Screen.Splash) screen = Screen.Offline
                }
            } finally {
                checking = false
            }
        }
    }

    private fun enter(body: String) {
        val profile = try {
            parseProfile(body)
        } catch (e: Exception) {
            if (screen is Screen.Splash) screen = Screen.Offline
            return
        }
        val current = screen
        if (current is Screen.Shell && current.profile.key == profile.key) {
            // Same person: keep the shell (and its page) as it is, but take the fresh CSRF token.
            screen = current.copy(profile = profile)
            return
        }
        notice = null
        screen = Screen.Shell(profile, showWelcome = profile.welcome.isNotEmpty() && !Prefs.roleSeen(app, profile.key))
        Alerts.schedule(app)
    }

    fun welcomeDone() {
        val s = screen
        if (s is Screen.Shell) {
            Prefs.setRoleSeen(app, s.profile.key)
            screen = s.copy(showWelcome = false)
        }
    }

    /** While the app is open: refresh the badge and show a banner for anything new. */
    suspend fun pollAlerts(profile: AppProfile) {
        val last = Prefs.lastAlert(app)
        when (val reply = Http.get(app, "${profile.alertsUrl}?after=${maxOf(last, 0L)}")) {
            is Reply.Ok -> {
                val page = try {
                    parseAlerts(reply.body)
                } catch (e: Exception) {
                    return
                }
                unread = page.unread
                if (last >= 0) page.items.lastOrNull()?.let { newAlert = it }
                if (page.latest > last) Prefs.setLastAlert(app, page.latest)
            }
            Reply.SignedOut -> endedBySession()
            is Reply.Gate -> Unit
            is Reply.Failed -> Unit
        }
    }

    fun signOut(profile: AppProfile) {
        viewModelScope.launch {
            Http.post(app, profile.logout, profile.csrf)
            wipe()
            notice = null
            screen = Screen.Login(Http.LOGIN_PATH)
        }
    }

    /** The server ended the session (idle timeout, administrator action): clear the phone and show sign-in. */
    private fun endedBySession() {
        wipe()
        notice = app.getString(R.string.signed_out_notice)
        screen = Screen.Login(Http.LOGIN_PATH)
    }

    fun changeServer(newServer: String?) {
        wipe()
        if (newServer == null) Prefs.resetServer(app) else Prefs.setServer(app, newServer)
        server = Prefs.server(app)
        notice = null
        screen = Screen.Splash
        check()
    }

    fun retry() {
        screen = Screen.Splash
        check()
    }

    /** Forget the person on this phone: cookies, page storage, pending alerts. */
    private fun wipe() {
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies(null)
        cookies.flush()
        WebStorage.getInstance().deleteAllData()
        Alerts.cancel(app)
        Notifier.cancelAll(app)
        Prefs.setLastAlert(app, -1L)
        unread = 0
        newAlert = null
    }
}
