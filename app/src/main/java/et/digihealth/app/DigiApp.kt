package et.digihealth.app

import android.app.Application

class DigiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannel(this)
    }
}
