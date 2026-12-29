package com.scamshield.ai

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home screen widget with two buttons: check a message, or scan a QR code. It shows no results and reads nothing. */
class CheckWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_check).apply { setOnClickPendingIntent(R.id.widget_check, open(ctx, "scan/message", 1)); setOnClickPendingIntent(R.id.widget_qr, open(ctx, "qr", 2)) }
        ids.forEach { m.updateAppWidget(it, v) }
    }
    private fun open(ctx: Context, route: String, code: Int) = PendingIntent.getActivity(ctx, 7000 + code, Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
