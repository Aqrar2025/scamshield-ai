package com.scamshield.ai.guard

import android.Manifest
import android.app.Notification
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
import com.scamshield.ai.MainActivity
import com.scamshield.ai.R
import com.scamshield.ai.data.EventDao
import com.scamshield.ai.data.EventEntity
import com.scamshield.ai.data.Scan
import com.scamshield.engine.Analyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Every notification the app can show, and the list of past warnings. */
@Singleton
class Alerts @Inject constructor(@ApplicationContext private val ctx: Context, private val events: EventDao, private val engine: Analyzer) {
    val recent = events.recent()

    private fun channel(id: String, name: Int, importance: Int) { ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, ctx.getString(name), importance).apply { setShowBadge(id != ONGOING) }) }
    /** Shows it only if the person allowed notifications, and says whether they do. */
    private fun post(tag: String?, id: Int, n: Notification): Boolean {
        val nm = NotificationManagerCompat.from(ctx)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        nm.notify(tag, id, n); return nm.areNotificationsEnabled()
    }
    private fun open(target: String) = PendingIntent.getActivity(ctx, target.hashCode(), Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_ROUTE, target).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private val lang get() = if (ctx.resources.configuration.locales[0].language in setOf("ms", "in", "id")) "ms" else "en"

    /** The permanent notice that live protection is running. Android requires it, and so does fairness. */
    fun ongoing(problems: Int): Notification {
        channel(ONGOING, R.string.ch_ongoing, NotificationManager.IMPORTANCE_LOW)
        val text = if (problems == 0) ctx.getString(R.string.guard_note_ok) else ctx.resources.getQuantityString(R.plurals.guard_note_look, problems, problems)
        return NotificationCompat.Builder(ctx, ONGOING).setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(ctx.getString(R.string.guard_on)).setContentText(text).setOngoing(true).setSilent(true).setShowWhen(false)
            .setContentIntent(open("protection")).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()
    }

    private fun warn(tag: String, title: String, text: String, target: String) {
        channel(WARN, R.string.ch_warn, NotificationManager.IMPORTANCE_HIGH)
        // The message itself is not repeated here: a lock screen is not private.
        post(tag, 2, NotificationCompat.Builder(ctx, WARN).setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open(target)).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    }

    suspend fun message(app: String, s: Scan) {
        val kind = engine.d.categories[s.analysis.category]?.get(lang).orEmpty(); val level = engine.d.levels.getValue(s.analysis.level).get(lang)
        events.put(EventEntity(UUID.randomUUID().toString(), "message", app, s.id, s.analysis.category, s.analysis.level, System.currentTimeMillis()))
        warn(s.id, ctx.getString(R.string.warn_message, app), ctx.getString(R.string.warn_message_b, level, kind), "result/${s.id}")
    }

    suspend fun app(f: Finding) {
        val act = f.severity == Severity.ACT
        events.put(EventEntity(UUID.randomUUID().toString(), "app", f.app, f.pkg, f.check.name, if (act) "critical" else "caution", System.currentTimeMillis()))
        warn(f.pkg, ctx.getString(if (f.check == Check.REMOTE_APP) R.string.warn_remote else R.string.warn_app, f.app), ctx.getString(if (f.check == Check.REMOTE_APP) R.string.f_remote_b else if (act) R.string.f_side_act_b else R.string.f_side_b), "protection")
    }

    suspend fun wifi() {
        events.put(EventEntity(UUID.randomUUID().toString(), "wifi", "", "", Check.WIFI.name, "caution", System.currentTimeMillis()))
        warn("wifi", ctx.getString(R.string.f_wifi), ctx.getString(R.string.f_wifi_b), "protection")
    }

    fun list(added: Int) {
        channel("alerts", R.string.notif_channel, NotificationManager.IMPORTANCE_DEFAULT)
        post(null, 1, NotificationCompat.Builder(ctx, "alerts").setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(ctx.getString(R.string.notif_title)).setContentText(ctx.resources.getQuantityString(R.plurals.notif_body, added, added)).setContentIntent(open("threats")).setAutoCancel(true).build())
    }

    /** The second opinion that was asked for without internet has come. What it is about is not on the lock screen. */
    fun opinion(s: Scan) {
        channel(OPINIONS, R.string.ch_opinions, NotificationManager.IMPORTANCE_DEFAULT)
        post(s.id, 4, NotificationCompat.Builder(ctx, OPINIONS).setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(ctx.getString(R.string.op_came)).setContentText(ctx.getString(R.string.op_came_b)).setContentIntent(open("result/${s.id}")).setAutoCancel(true).build())
    }

    fun updateChannel() = channel(UPDATES, R.string.ch_updates, NotificationManager.IMPORTANCE_DEFAULT)
    /** A newer build is out. Its own channel means the user can silence just this, keeping scam warnings. */
    fun update(url: String): Boolean {
        updateChannel()
        val pi = PendingIntent.getActivity(ctx, "update".hashCode(), Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        return post("update", 3, NotificationCompat.Builder(ctx, UPDATES).setSmallIcon(R.drawable.ic_shield_mono).setContentTitle(ctx.getString(R.string.update_title)).setContentText(ctx.getString(R.string.update_body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(ctx.getString(R.string.update_body))).setContentIntent(pi).setAutoCancel(true).build())
    }

    suspend fun purge() = events.purge(System.currentTimeMillis() - 7 * 24 * 3600_000L)
    suspend fun deleteAll() = events.deleteAll()

    companion object { const val ONGOING = "guard"; const val WARN = "warnings"; const val UPDATES = "updates"; const val OPINIONS = "opinions"; const val ONGOING_ID = 10 }
}
