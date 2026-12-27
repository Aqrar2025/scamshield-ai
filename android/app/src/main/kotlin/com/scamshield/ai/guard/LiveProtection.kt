package com.scamshield.ai.guard

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scamshield.ai.data.ScanRepository
import com.scamshield.ai.data.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Turns live protection on and off. It never runs before the terms are accepted, or without the visible notice. */
@Singleton
class Guard @Inject constructor(@ApplicationContext private val ctx: Context, private val store: SettingsStore) {
    suspend fun set(on: Boolean) { store.update { it.copy(guard = on) }; apply(on) }
    suspend fun restore() = apply(store.settings.first().guarding)
    private fun apply(on: Boolean) {
        val i = Intent(ctx, LiveProtectionService::class.java)
        if (!on) { ctx.stopService(i); return }
        try { ContextCompat.startForegroundService(ctx, i) } catch (e: IllegalStateException) {
            // Android refuses a start from the background in some states. The next time the app opens, it starts.
            if (Build.VERSION.SDK_INT >= 31 && e !is ForegroundServiceStartNotAllowedException) throw e
        }
    }
    /** Android's own switch for reading notifications. Only the person can turn it on, in system settings. */
    fun canReadNotifications() = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)
}

/** Watches the state of the phone while it is in use: new apps, open Wi-Fi, risky settings. Works offline and uploads nothing. */
@AndroidEntryPoint
class LiveProtectionService : Service() {
    @Inject lateinit var check: PhoneCheck
    @Inject lateinit var alerts: Alerts
    @Inject lateinit var store: SettingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val last = AtomicLong(0)
    private var wifiWarned: Network? = null

    private val apps = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val pkg = i.data?.schemeSpecificPart ?: return
            val new = i.action == Intent.ACTION_PACKAGE_ADDED && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            scope.launch { if (new && store.settings.first().guarding) check.inspect(pkg)?.let { alerts.app(it) }; look() }
        }
    }
    /** Unlocking means the phone is being used again, so look once, at most every ten minutes. */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (System.currentTimeMillis() - last.get() > 10 * 60_000) scope.launch { look() } }
    }
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
            if (n == wifiWarned || check.openWifi() != true) return
            wifiWarned = n; scope.launch { if (store.settings.first().guarding) alerts.wifi(); look() }
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        show(0)
        ContextCompat.registerReceiver(this, apps, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") }, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        scope.launch { while (true) { look(); delay(6 * 3600_000L) } }
        scope.launch { store.settings.map { it.guarding }.distinctUntilChanged().collect { if (!it) stopSelf() } }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int { show(check.state.value?.problems?.size ?: 0); return START_STICKY }

    private suspend fun look() { last.set(System.currentTimeMillis()); show(check.refresh().problems.size); alerts.purge() }
    private fun show(problems: Int) = ServiceCompat.startForeground(this, Alerts.ONGOING_ID, alerts.ongoing(problems), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)

    override fun onDestroy() {
        scope.cancel(); unregisterReceiver(apps); unregisterReceiver(unlocked)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
        super.onDestroy()
    }
}

/** What counts as a message, kept free of Android services so it can be tested. */
object MessageFilter {
    private val CHAT = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram", "com.facebook.orca", "com.instagram.android", "com.tencent.mm", "jp.naver.line.android",
        "org.thoughtcrime.securesms", "com.viber.voip", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.google.android.gm", "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail", "com.discord", "com.zing.zalo")
    fun isMessage(pkg: String, category: String?, smsApp: String?) = pkg in CHAT || pkg == smsApp || category == Notification.CATEGORY_MESSAGE || category == Notification.CATEGORY_EMAIL
    /** Too short to judge: "ok", "2 new messages". */
    fun worthChecking(t: String) = t.length in 16..10_000 && t.count { it == ' ' } >= 2
}

/**
 * Checks incoming messages as their notifications arrive, on this phone only. Android binds this service only after the person
 * allows it in system settings. Messages that look ordinary are forgotten at once; nothing is ever sent anywhere.
 */
@AndroidEntryPoint
class MessageGuard : NotificationListenerService() {
    @Inject lateinit var scans: ScanRepository
    @Inject lateinit var alerts: Alerts
    @Inject lateinit var store: SettingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val seen = object : LinkedHashMap<Int, Unit>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Unit>?) = size > 300 }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification
        if (sbn.packageName == packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val chat = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) != null   // how Android marks a conversation, whatever the app
        if (!chat && !MessageFilter.isMessage(sbn.packageName, n.category, Telephony.Sms.getDefaultSmsPackage(this))) return
        val text = text(n)
        if (!MessageFilter.worthChecking(text)) return
        synchronized(seen) { if (seen.put((sbn.packageName + text).hashCode(), Unit) != null) return }
        scope.launch {
            val s = store.settings.first()
            if (!s.guarding || !s.guardMessages || sbn.packageName in s.trustedApps) return@launch
            scans.guard(text)?.let { alerts.message(label(sbn.packageName), it) }
        }
    }

    private fun text(n: Notification): String {
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages?.lastOrNull()?.text?.let { return it.toString().trim() }
        val e = n.extras
        return (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString().trim()
    }
    private fun label(pkg: String) = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object { fun component(c: Context) = ComponentName(c, MessageGuard::class.java) }
}

/** Starts live protection again after a restart or an app update, if it was on. */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var guard: Guard
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val wait = goAsync(); CoroutineScope(Dispatchers.Default).launch { try { guard.restore() } finally { wait.finish() } }
    }
}
