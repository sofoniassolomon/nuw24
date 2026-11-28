package et.digihealth.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    private val vm: SessionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The app shows patient data: no screenshots, and a blank preview in the recent-apps list.
        if (BuildConfig.SECURE_SCREEN) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        takeUrl(intent)
        setContent { DigiApp(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeUrl(intent)
    }

    /** A tapped notification carries the page to open. Only a path on our own server is accepted. */
    private fun takeUrl(intent: Intent?) {
        val url = intent?.getStringExtra(Notifier.EXTRA_URL)
        if (!url.isNullOrBlank() && url.startsWith("/") && !url.startsWith("//")) vm.pendingUrl = url
    }
}

@Composable
fun DigiApp(vm: SessionViewModel) {
    val screen = vm.screen
    val palette = (screen as? Screen.Shell)?.profile?.palette ?: DefaultPalette
    DigiTheme(palette) {
        Surface(Modifier.fillMaxSize()) {
            when (screen) {
                Screen.Splash -> SplashScreen()
                Screen.Intro -> WelcomePager(introPages(), onDone = { vm.introDone() })
                is Screen.Login -> LoginScreen(vm, screen.startPath)
                Screen.Offline -> OfflineScreen(vm)
                is Screen.Shell -> if (screen.showWelcome) {
                    WelcomePager(screen.profile.welcome, onDone = { vm.welcomeDone() })
                } else {
                    ShellScreen(vm, screen.profile)
                }
            }
        }
    }
}
