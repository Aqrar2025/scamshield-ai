package com.scamshield.ai.guard

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiInfo
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.scamshield.ai.data.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** OK: nothing to do. LOOK: worth knowing. ACT: scammers use exactly this, deal with it now. */
enum class Severity { OK, LOOK, ACT }
enum class Check { LOCK, UPDATES, DEBUGGING, WIFI, REMOTE_APP, SIDELOADED, SCREEN_READER, ADMIN }
data class Finding(val check: Check, val severity: Severity, val app: String = "", val pkg: String = "", val number: Int = 0)
data class PhoneState(val findings: List<Finding>, val apps: Int, val at: Long) {
    val problems get() = findings.filter { it.severity != Severity.OK }
}

/** The rules, kept free of Android calls so they can be tested. */
object PhoneRules {
    /** App shops that check what they publish. Anything else counts as installed from outside a shop. */
    val STORES = setOf("com.android.vending", "com.google.android.feedback", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.mipicks", "com.xiaomi.market", "com.heytap.market", "com.oppo.market",
        "com.vivo.appstore", "com.bbk.appstore", "com.hihonor.appmarket", "com.realme.market", "com.amazon.venezia", "org.fdroid.fdroid")
    /** Ordinary tools, often abused: a caller who asks for one of these can see the screen. */
    val REMOTE = setOf("com.anydesk.anydeskandroid", "com.teamviewer.quicksupport.market", "com.teamviewer.host.market", "com.teamviewer.teamviewer.market.mobile", "com.carriez.flutter_hbb", "com.sand.airdroid", "com.sand.airmirror",
        "com.sand.remotesupport", "com.splashtop.sos", "com.splashtop.streamer.csrs", "com.logmein.rescuemobile", "com.zoho.assist.agent", "com.rsupport.mobizen.sec", "com.rsupport.rs.activity.rsupport.aas2")
    private val READS_CODES = setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE")

    fun fromStore(installer: String?) = installer in STORES
    /** An app from outside a shop that can read text messages can take a bank code. That is how fake-app scams empty accounts. */
    fun sideloaded(asks: Collection<String>) = if (asks.any { it in READS_CODES }) Severity.ACT else Severity.LOOK
    fun screenReader(fromStore: Boolean) = if (fromStore) Severity.LOOK else Severity.ACT
    fun updates(patch: String?, today: LocalDate): Pair<Severity, Int> {
        val months = try { ChronoUnit.MONTHS.between(LocalDate.parse(patch.orEmpty()), today).toInt() } catch (_: DateTimeParseException) { return Severity.OK to 0 }
        return (if (months >= 12) Severity.LOOK else Severity.OK) to months
    }
}

/**
 * Looks at the state of the phone, on the phone. Nothing found here is ever uploaded.
 * It sees apps that have an icon in the launcher or an accessibility service, which covers what people install, not hidden ones.
 */
@Singleton
class PhoneCheck @Inject constructor(@ApplicationContext private val ctx: Context, private val store: SettingsStore) {
    private val _state = MutableStateFlow<PhoneState?>(null)
    val state = _state.asStateFlow()
    private val pm: PackageManager get() = ctx.packageManager

    suspend fun refresh(): PhoneState = withContext(Dispatchers.Default) {
        val trusted = store.settings.first().trustedApps
        val seen = installed()
        val list = buildList {
            add(Finding(Check.LOCK, if (ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure) Severity.OK else Severity.ACT))
            PhoneRules.updates(Build.VERSION.SECURITY_PATCH, LocalDate.now()).let { (sev, m) -> add(Finding(Check.UPDATES, sev, number = m)) }
            add(Finding(Check.DEBUGGING, if (Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1) Severity.LOOK else Severity.OK))
            openWifi()?.let { add(Finding(Check.WIFI, if (it) Severity.LOOK else Severity.OK)) }
            for (p in seen) if (p.packageName !in trusted) app(p)?.let { add(it) }
            screenReaders().filter { it.pkg !in trusted }.forEach { add(it) }
            admins().filter { it.pkg !in trusted }.forEach { add(it) }
        }
        PhoneState(list.sortedByDescending { it.severity }, seen.size, System.currentTimeMillis()).also { _state.value = it }
    }

    /** What a newly installed app would be flagged for, or null when it came from an app shop. */
    fun inspect(pkg: String): Finding? = info(pkg)?.takeIf { ordinary(it.applicationInfo) }?.let(::app)

    private fun app(p: PackageInfo): Finding? = when {
        p.packageName in PhoneRules.REMOTE -> Finding(Check.REMOTE_APP, Severity.LOOK, name(p.packageName), p.packageName)
        !PhoneRules.fromStore(installer(p.packageName)) -> Finding(Check.SIDELOADED, PhoneRules.sideloaded(p.requestedPermissions?.toList().orEmpty()), name(p.packageName), p.packageName)
        else -> null
    }

    private fun installed(): List<PackageInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val l = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0)) else pm.queryIntentActivities(i, 0)
        return l.map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }.filter(::ordinary).mapNotNull { info(it.packageName) }
    }

    /** Not part of Android itself, and not ScamShield. */
    private fun ordinary(a: ApplicationInfo?) = a != null && a.packageName != ctx.packageName && a.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

    private fun info(pkg: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())) else pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
    } catch (_: PackageManager.NameNotFoundException) { null }

    @Suppress("DEPRECATION")
    private fun installer(pkg: String): String? = try { if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName else pm.getInstallerPackageName(pkg) } catch (_: PackageManager.NameNotFoundException) { null } catch (_: IllegalArgumentException) { null }
    fun name(pkg: String): String = info(pkg)?.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: pkg

    private fun screenReaders(): List<Finding> {
        val m = ctx.getSystemService(AccessibilityManager::class.java) ?: return emptyList()
        return m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).mapNotNull { it.resolveInfo?.serviceInfo?.applicationInfo }.filter(::ordinary).distinctBy { it.packageName }
            .map { Finding(Check.SCREEN_READER, PhoneRules.screenReader(PhoneRules.fromStore(installer(it.packageName))), name(it.packageName), it.packageName) }
    }

    private fun admins(): List<Finding> = ctx.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName }.distinct()
        .mapNotNull { info(it) }.filter { ordinary(it.applicationInfo) }.map { Finding(Check.ADMIN, Severity.LOOK, name(it.packageName), it.packageName) }

    /** null when not on Wi-Fi, or when this Android version does not say. No location permission is needed for the security type. */
    fun openWifi(): Boolean? {
        if (Build.VERSION.SDK_INT < 31) return null
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        val w = cm.getNetworkCapabilities(cm.activeNetwork)?.transportInfo as? WifiInfo ?: return null
        return when (w.currentSecurityType) { WifiInfo.SECURITY_TYPE_OPEN -> true; WifiInfo.SECURITY_TYPE_UNKNOWN -> null; else -> false }
    }
}
