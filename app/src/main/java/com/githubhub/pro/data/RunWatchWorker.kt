package com.githubhub.pro.data

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.githubhub.pro.App
import java.util.concurrent.TimeUnit

/** Low-frequency watcher: one check per minute only while a run is unfinished, then analyzes and notifies once. */
class RunWatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val o = inputData.getString("o") ?: return Result.failure()
        val r = inputData.getString("r") ?: return Result.failure()
        val id = inputData.getLong("id", 0); val tries = inputData.getInt("tries", 0)
        val app = applicationContext as App
        return try {
            val run = app.repo.ok(app.repo.api.run(o, r, id), "run")
            if (run.status != "completed") {
                if (tries < 120) schedule(applicationContext, o, r, id, tries + 1, 60)
                return Result.success()
            }
            val a = app.build.analyze(o, r, run)
            notify(app, "$r build #${run.runNumber}: ${run.conclusion}", a.report.rootTitle ?: "Open Builds for details")
            Result.success()
        } catch (e: Exception) { if (runAttemptCount < 3) Result.retry() else Result.failure() }
    }
    private fun notify(c: Context, title: String, text: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(c, "builds").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle(title).setContentText(text).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(System.currentTimeMillis().toInt(), n)
    }
    companion object {
        fun schedule(c: Context, o: String, r: String, id: Long, tries: Int = 0, delaySec: Long = 15) {
            val req = OneTimeWorkRequestBuilder<RunWatchWorker>().setInitialDelay(delaySec, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf("o" to o, "r" to r, "id" to id, "tries" to tries)).build()
            WorkManager.getInstance(c).enqueueUniqueWork("watch_$id", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
