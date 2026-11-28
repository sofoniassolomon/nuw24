# DigiHealth Android app

See `../docs/ANDROID_APP.md` for what it does, how to build it and its security choices.

Quick start: open this folder in Android Studio, set `digihealthServer` in `gradle.properties`, press Run.

```
app/src/main/java/et/digihealth/app/
  MainActivity.kt   entry point, screen switch
  Session.kt        sign-in state, profile check, alert polling, sign-out
  Http.kt Prefs.kt  native requests (share the WebView's cookies), settings
  Profile.kt        /app/profile/ and /app/alerts/ JSON
  Shell.kt          sidebar, bottom-bar and full-screen layouts
  WebScreen.kt      the WebView (uploads, dialogs, print, external links)
  Files.kt          file chooser, downloads
  Sos.kt Locator.kt emergency sheet, location
  Alerts.kt         background alert checks and notifications
  Welcome.kt Screens.kt Theme.kt Icons.kt Util.kt Locator.kt
```
