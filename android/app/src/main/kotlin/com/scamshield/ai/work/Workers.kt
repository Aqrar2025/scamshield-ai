package com.scamshield.ai.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.scamshield.ai.MainActivity
import com.scamshield.ai.R
import com.scamshield.ai.data.IntelRepository
import com.scamshield.ai.data.ReportRepository
import com.scamshield.ai.data.SettingsStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Refreshes the Bank Negara list once a day while the user has that switched on. */
@HiltWorker
class AlertListWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val intel: IntelRepository, private val store: SettingsStore) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val before = intel.count.first()
        val n = try { intel.syncBnm() } catch (_: IOException) { return Result.retry() } catch (_: HttpException) { return Result.retry() } catch (_: SerializationException) { return Result.failure() }
        if (before in 1 until n && store.settings.first().notifications) notify(n - before)
        return Result.success()
    }

    private fun notify(added: Int) {
        val c = applicationContext
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("alerts", c.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        NotificationManagerCompat.from(c).notify(1, NotificationCompat.Builder(c, "alerts").setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(c.getString(R.string.notif_title)).setContentText(c.resources.getQuantityString(R.plurals.notif_body, added, added)).setContentIntent(open).setAutoCancel(true).build())
    }
}

@HiltWorker
class ReportUploadWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val reports: ReportRepository) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = if (reports.upload()) Result.success() else Result.retry()
}

@Singleton
class WorkScheduler @Inject constructor(@ApplicationContext private val ctx: Context, private val store: SettingsStore) {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private val wm get() = WorkManager.getInstance(ctx)
    suspend fun restore() = setAlertSync(store.settings.first().alertSync)
    fun setAlertSync(on: Boolean) {
        if (on) wm.enqueueUniquePeriodicWork("alert-list", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<AlertListWorker>(1, TimeUnit.DAYS).setConstraints(online).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build())
        else wm.cancelUniqueWork("alert-list")
    }
    fun uploadReports() { wm.enqueueUniqueWork("reports", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<ReportUploadWorker>().setConstraints(online).build()) }
}
