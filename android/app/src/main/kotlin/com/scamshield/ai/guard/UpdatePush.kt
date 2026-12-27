package com.scamshield.ai.guard

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.scamshield.ai.data.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Joins the one Firebase topic that carries update notices. Every phone joins the same topic, so the ScamShield server never
 * keeps a list of phones. Google does receive an ID for this installation, so this waits for the terms and can be switched off.
 */
@Singleton
class UpdatePush @Inject constructor(@ApplicationContext private val ctx: Context, private val store: SettingsStore, private val alerts: Alerts) {
    suspend fun restore() {
        if (FirebaseApp.getApps(ctx).isEmpty()) return   // built without google-services.json
        val s = store.settings.first(); val m = FirebaseMessaging.getInstance()
        if (s.accepted && s.updateNotices) { alerts.updateChannel(); m.isAutoInitEnabled = true; m.subscribeToTopic(TOPIC); return }
        if (!m.isAutoInitEnabled) return                  // never joined, so there is nothing to undo and no reason to contact Google
        m.isAutoInitEnabled = false
        try { m.deleteToken().await(); FirebaseInstallations.getInstance().delete().await() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { m.isAutoInitEnabled = true } // probably offline: marks it for another try at the next start
    }
    companion object { const val TOPIC = "updates" }
}

@AndroidEntryPoint
class UpdateMessages : FirebaseMessagingService() {
    @Inject lateinit var updates: Updates
    /** Firebase calls this on its own background thread and expects the work to be finished on return. */
    override fun onMessageReceived(message: RemoteMessage) = runBlocking { updates.pushed(message.data) }
}
