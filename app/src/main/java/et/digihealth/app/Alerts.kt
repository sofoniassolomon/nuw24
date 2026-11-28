package et.digihealth.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Native alerts. There is no push service (that needs a Firebase project owned by the operator), so while the person is signed in
 * Android wakes the app about every 15 minutes (the shortest interval it allows) to ask the server for new notifications.
 * While the app is open it asks every 30 seconds instead and shows a badge.
 * The check never counts as activity for the server's idle timeout, so it cannot keep a session open on its own.
 */
object Alerts {
    private const val WORK = "digihealth-alerts"

    fun schedule(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(WORK)
    }
}

class AlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val last = Prefs.lastAlert(ctx)
        return when (val reply = Http.get(ctx, "/app/alerts/?after=${maxOf(last, 0L)}")) {
            is Reply.Ok -> {
                val page = try {
                    parseAlerts(reply.body)
                } catch (e: Exception) {
                    return Result.success()
                }
                if (last < 0) {
                    // First check on this phone: start from now rather than announcing everything that is already waiting.
                    Prefs.setLastAlert(ctx, page.latest)
                } else {
                    page.items.forEach { Notifier.show(ctx, it) }
                    if (page.latest > last) Prefs.setLastAlert(ctx, page.latest)
                }
                Result.success()
            }
            Reply.SignedOut -> {
                Alerts.cancel(ctx)
                Result.success()
            }
            is Reply.Gate -> Result.success()
            is Reply.Failed -> Result.retry()
        }
    }
}

object Notifier {
    const val CHANNEL = "alerts"
    const val EXTRA_URL = "et.digihealth.app.URL"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, ctx.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.alert_channel_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun show(ctx: Context, item: AlertItem) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_URL, item.url)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(ctx, item.id.toInt(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Messages can name patients, so the lock screen shows only a generic line.
        val publicVersion = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(ctx.getString(R.string.app_name))
            .setContentText(ctx.getString(R.string.alert_public))
            .build()
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(ctx.getString(R.string.app_name))
            .setContentText(item.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(item.id.toInt(), n)
        } catch (e: SecurityException) {
            // permission withdrawn between the check and the call: nothing to do
        }
    }

    fun cancelAll(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancelAll()
    }
}
