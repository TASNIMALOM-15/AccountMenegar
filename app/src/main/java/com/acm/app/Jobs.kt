package com.acm.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Jobs {
    /** Schedules or cancels background work to match current preferences. */
    fun sync(ctx: Context) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        val p = Prefs.get(ctx)
        if (p.reviewMonths > 0 || p.dueAlerts)
            wm.enqueueUniquePeriodicWork("review", ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<ReviewWorker>(1, TimeUnit.DAYS).build())
        else wm.cancelUniqueWork("review")
        if (p.backupFreq > 0 && p.backupUri.isNotEmpty())
            wm.enqueueUniquePeriodicWork("backup", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(if (p.backupFreq == 1) 1L else 7L, TimeUnit.DAYS).build())
        else wm.cancelUniqueWork("backup")
    }
}

class ReviewWorker(c: Context, w: WorkerParameters) : CoroutineWorker(c, w) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val p = Prefs.get(ctx)
        val now = System.currentTimeMillis()
        val dao = AppDb.get(ctx).dao()
        val active = dao.accountsOnce().filter { !it.archived }
        if (p.reviewMonths > 0 && now - p.lastNotify >= 7 * 86_400_000L) {
            val limit = p.reviewMonths * 30L * 86_400_000L
            val due = active.count { now - lastTouch(it) > limit }
            if (due > 0 && notify(ctx, 1001, "$due accounts have not been checked in ${p.reviewMonths} months")) p.putLastNotify(now)
        }
        if (p.dueAlerts) {
            val ids = active.map { it.id }.toHashSet()
            val today = epochDay(dateAfter(0, now)) ?: return Result.success()
            fun days(card: Long, values: List<FieldValue>) =
                values.filter { it.cardId == card && it.accountId in ids }.mapNotNull { epochDay(it.value) }.map { it - today }
            val all = dao.valuesOnce()
            val reminders = days(REMIND_CARD, all).count { it <= 0 }
            val expiring = days(EXPIRY_CARD, all).count { it in 0..7 }
            val parts = listOfNotNull(
                if (reminders > 0) "$reminders reminders due" else null,
                if (expiring > 0) "$expiring expiring this week" else null
            )
            if (parts.isNotEmpty()) notify(ctx, 1002, parts.joinToString(" • "))
        }
        return Result.success()
    }

    private fun notify(ctx: Context, id: Int, text: String): Boolean {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("review", "Review reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, "review").setSmallIcon(R.drawable.ic_notif).setContentTitle("Accora")
            .setContentText(text).setContentIntent(pi).setAutoCancel(true).build()
        nm.notify(id, n)
        return true
    }
}

class BackupWorker(c: Context, w: WorkerParameters) : CoroutineWorker(c, w) {
    override suspend fun doWork(): Result {
        runCatching { BackupJob.run(applicationContext) }
        return Result.success()
    }
}

object BackupJob {
    suspend fun run(ctx: Context): String {
        val p = Prefs.get(ctx)
        val dir = DocumentFile.fromTreeUri(ctx, Uri.parse(p.backupUri)) ?: error("Folder unavailable")
        val dao = AppDb.get(ctx).dao()
        val json = Backup.encode(dao.typesOnce(), dao.cardsOnce(), dao.accountsOnce(), dao.valuesOnce(), dao.presetsOnce())
        val name = "accora-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val f = dir.createFile("application/json", name) ?: error("Cannot create file")
        ctx.contentResolver.openOutputStream(f.uri)!!.use { it.write(json.toByteArray()) }
        dir.listFiles().filter { it.name?.startsWith("accora-backup-") == true }
            .sortedByDescending { it.lastModified() }.drop(7).forEach { it.delete() }
        p.putLastBackup(System.currentTimeMillis())
        return "Backed up: ${f.name}"
    }
}
