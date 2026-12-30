package com.scamshield.ai.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.scamshield.ai.data.ActivitySync
import com.scamshield.ai.data.IntelRepository
import com.scamshield.ai.data.Later
import com.scamshield.ai.data.ReportRepository
import com.scamshield.ai.data.Rules
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.remote.OfficialList
import com.scamshield.ai.guard.Alerts
import com.scamshield.ai.guard.Updates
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

/** Refreshes both official lists and the scam rules once a day, so that they are fresh when there is no internet. One failing does not stop the others. */
@HiltWorker
class AlertListWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val intel: IntelRepository, private val store: SettingsStore, private val alerts: Alerts, private val rules: Rules) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val s = store.settings.first(); if (!s.accepted) return Result.success()
        val before = intel.sources.first(); var added = 0; var failed = false
        for (l in OfficialList.entries) try { val n = intel.sync(l); before[l]?.let { added += (n - it.names).coerceAtLeast(0) } }
            catch (_: IOException) { failed = true } catch (_: HttpException) { failed = true } catch (_: SerializationException) { failed = true }
        if (!rules.update()) failed = true
        if (added > 0 && s.notifications) alerts.list(added)
        return if (failed) Result.retry() else Result.success()
    }
}

@HiltWorker
class ReportUploadWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val reports: ReportRepository) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = if (reports.upload()) Result.success() else Result.retry()
}

/** Asks once a day whether a newer app exists, so the notice also comes when the app is not opened. */
@HiltWorker
class UpdateWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val updates: Updates) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = if (updates.check()) Result.success() else Result.retry()
}

/** Sends what the account has not heard about yet, for example checks made without internet. */
@HiltWorker
class ActivityWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val sync: ActivitySync) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = if (sync.flush()) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.failure()
}

/** Sends what the person asked for while there was no internet, and says when a second opinion has come. */
@HiltWorker
class LaterWorker @AssistedInject constructor(@Assisted ctx: Context, @Assisted p: WorkerParameters, private val later: Later, private val alerts: Alerts) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = if (later.flush { alerts.opinion(it) }) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.failure()
}

@Singleton
class WorkScheduler @Inject constructor(@ApplicationContext private val ctx: Context, private val store: SettingsStore) {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private val wm get() = WorkManager.getInstance(ctx)
    /** Nothing is scheduled before the terms are accepted. */
    suspend fun restore() = store.settings.first().let { setAlertSync(it.accepted && it.alertSync); setUpdateCheck(it.accepted && it.updateNotices) }
    fun setAlertSync(on: Boolean) {
        if (on) wm.enqueueUniquePeriodicWork("alert-list", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<AlertListWorker>(1, TimeUnit.DAYS).setConstraints(online).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build())
        else wm.cancelUniqueWork("alert-list")
    }
    fun setUpdateCheck(on: Boolean) {
        if (on) wm.enqueueUniquePeriodicWork("app-update", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setConstraints(online).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build())
        else wm.cancelUniqueWork("app-update")
    }
    fun sendActivity() { wm.enqueueUniqueWork("activity", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ActivityWorker>().setConstraints(online).build()) }
    fun sendLater() { wm.enqueueUniqueWork("later", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<LaterWorker>().setConstraints(online).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build()) }
    fun uploadReports() { wm.enqueueUniqueWork("reports", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<ReportUploadWorker>().setConstraints(online).build()) }
}
