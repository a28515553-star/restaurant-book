package com.ibrahim.restaurantbook.platform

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
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ibrahim.restaurantbook.MainActivity
import com.ibrahim.restaurantbook.R
import com.ibrahim.restaurantbook.data.AppDatabase
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Once a day: adds due fixed expenses and reminds about health cards close to expiry. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        Recurring.apply(db)
        notifyHealthCards(applicationContext, db)
        notifyCleaning(applicationContext, db)
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "health_cards"
        private const val WORK = "daily"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** On a cleaning day, reminds whose turn it is so the message can be sent to the workers. */
        suspend fun notifyCleaning(context: Context, db: AppDatabase) {
            if (!SettingsStore(context).remindersEnabled) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val today = db.cleaningDao().onDay(LocalDate.now().toEpochDay())
            if (today.isEmpty()) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CLEANING_CHANNEL, "تذكير نظافة السكن", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = PendingIntent.getActivity(
                context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CLEANING_CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("اليوم يوم نظافة السكن")
                .setContentText("النظافة على: " + today.joinToString("، ") { it.name })
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(2, notification)
        }

        private const val CLEANING_CHANNEL = "cleaning"

        // Remind on these days before expiry, then weekly once expired, so it never nags daily.
        private val REMIND_DAYS = setOf(30L, 14L, 7L, 3L, 1L, 0L)

        suspend fun notifyHealthCards(context: Context, db: AppDatabase) {
            if (!SettingsStore(context).remindersEnabled) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return

            val today = LocalDate.now().toEpochDay()
            val lines = db.healthCardDao().observeAll().first().flatMap { c ->
                listOfNotNull(
                    c.cardExpiry?.let { Triple(c.name, "الكرت الصحي", it - today) },
                    c.courseExpiry?.let { Triple(c.name, "الدراسة", it - today) },
                )
            }.filter { (_, _, days) -> days in REMIND_DAYS || (days < 0 && -days % 7 == 0L) }
                .map { (name, what, days) ->
                    when {
                        days < 0 -> "$name: $what منتهي منذ ${-days} يوم"
                        days == 0L -> "$name: $what ينتهي اليوم"
                        else -> "$name: $what ينتهي بعد $days يوم"
                    }
                }
            if (lines.isEmpty()) return

            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "تنبيهات الكروت الصحية", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("كروت صحية تحتاج تجديد")
                .setContentText(lines.first())
                .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } })
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(1, notification)
        }
    }
}
