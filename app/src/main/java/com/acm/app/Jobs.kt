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
        if (p.reviewMonths > 0)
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
        if (p.reviewMonths <= 0) return Result.success()
        val now = System.currentTimeMillis()
        if (now - p.lastNotify < 7 * 86_400_000L) return Result.success()
        val limit = p.reviewMonths * 30L * 86_400_000L
        val due = AppDb.get(ctx).dao().accountsOnce().count { !it.archived && now - lastTouch(it) > limit }
        if (due > 0 && NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("review", "Review reminders", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, "review").setSmallIcon(R.drawable.ic_notif).setContentTitle("Accora")
                .setContentText("$due accounts have not been checked in ${p.reviewMonths} months")
                .setContentIntent(pi).setAutoCancel(true).build()
            nm.notify(1001, n)
            p.updateLastNotify(now)
        }
        return Result.success()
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
        p.updateLastBackup(System.currentTimeMillis())
        return "Backed up: ${f.name}"
    }
}
