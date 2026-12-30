// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import gg.neighbor.musedive.R
import gg.neighbor.musedive.museDive
import gg.neighbor.musedive.talk.TalkTrigger

/** Home-screen widget: link state, Muse's last answer, and Open/Talk shortcuts. */
class MuseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> manager.updateAppWidget(id, views(context)) }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, MuseWidgetProvider::class.java))
        ids.forEach { id -> manager.updateAppWidget(id, views(context)) }
    }

    companion object {
        /** Redraw every placed widget, e.g. when a reply arrives. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MuseWidgetProvider::class.java))
            if (ids.isEmpty()) return
            runCatching { ids.forEach { id -> manager.updateAppWidget(id, views(context)) } }
        }

        private fun views(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_musedive)
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val talk = PendingIntent.getActivity(
                context, 1,
                TalkTrigger.intent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.muse_widget_root, open)
            views.setOnClickPendingIntent(R.id.muse_widget_open, open)
            views.setOnClickPendingIntent(R.id.muse_widget_talk, talk)
            val on = runCatching { context.museDive.prefs.shouldRun }.getOrDefault(false)
            views.setTextViewText(
                R.id.muse_widget_state,
                context.getString(if (on) R.string.widget_state_on else R.string.widget_state_off),
            )
            val reply = runCatching { context.museDive.prefs.lastReply }.getOrNull().orEmpty().trim()
            if (reply.isNotEmpty()) {
                views.setViewVisibility(R.id.muse_widget_reply, View.VISIBLE)
                views.setTextViewText(R.id.muse_widget_reply, "“" + reply.replace('\n', ' ').take(80) + "”")
            } else {
                views.setViewVisibility(R.id.muse_widget_reply, View.GONE)
            }
            return views
        }
    }
}
