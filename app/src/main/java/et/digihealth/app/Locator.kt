package et.digihealth.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build

/** Finds the phone's position once, for the SOS "share my location" button. Nothing is stored or sent except what the person submits. */
object Locator {
    @SuppressLint("MissingPermission")
    private fun lastKnown(ctx: Context): Location? {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        return lm.getProviders(true).mapNotNull {
            try {
                lm.getLastKnownLocation(it)
            } catch (e: SecurityException) {
                null
            }
        }.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    fun find(ctx: Context, done: (Location?) -> Unit) {
        val lm = ctx.getSystemService(LocationManager::class.java)
        val fallback = lastKnown(ctx)
        if (lm == null || Build.VERSION.SDK_INT < 30) {
            done(fallback)
            return
        }
        val enabled = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter {
            try {
                lm.isProviderEnabled(it)
            } catch (e: Exception) {
                false
            }
        }
        if (enabled.isEmpty()) {
            done(fallback)
            return
        }
        try {
            lm.getCurrentLocation(enabled.first(), null, ctx.mainExecutor) { loc -> done(loc ?: fallback) }
        } catch (e: SecurityException) {
            done(fallback)
        }
    }

    /** The text put in the ambulance form's address box. */
    fun describe(loc: Location): String {
        val lat = String.format(java.util.Locale.US, "%.5f", loc.latitude)
        val lon = String.format(java.util.Locale.US, "%.5f", loc.longitude)
        val acc = if (loc.hasAccuracy()) " (about ${loc.accuracy.toInt()} m)" else ""
        return "GPS $lat, $lon$acc https://maps.google.com/?q=$lat,$lon"
    }
}
