package io.github.iammhador.vehicledocsdue.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.iammhador.vehicledocsdue.App
import io.github.iammhador.vehicledocsdue.MainActivity
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.mostUrgent
import io.github.iammhador.vehicledocsdue.data.status
import io.github.iammhador.vehicledocsdue.data.title
import io.github.iammhador.vehicledocsdue.domain.*
import io.github.iammhador.vehicledocsdue.reminders.Reminders
import io.github.iammhador.vehicledocsdue.ui.Say
import kotlinx.coroutines.*
import java.time.LocalDate

/** Also keeps Android from putting the app to sleep, because using a widget counts as using the app. */
class NextPaperWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { refresh(context.applicationContext as App) } finally { done.finish() } }
    }

    companion object {
        suspend fun refresh(app: App) {
            val m = AppWidgetManager.getInstance(app) ?: return
            val ids = m.getAppWidgetIds(ComponentName(app, NextPaperWidget::class.java))
            if (ids.isEmpty()) return
            Reminders.refreshWidgetAtMidnight(app)
            val c = ContextCompat.getContextForLanguage(app)
            val today = LocalDate.now()
            val papers = app.db.dao().papersNow(); val p = papers.mostUrgent(today); val undated = papers.count { !it.finished && it.expiry == null }
            val v = RemoteViews(app.packageName, R.layout.widget_next)
            if (p == null) {
                v.setTextViewText(R.id.title, when {
                    undated > 0 -> c.resources.getQuantityString(R.plurals.papers_no_date, undated, undated)
                    papers.isNotEmpty() -> c.getString(R.string.sign_all_valid)
                    else -> c.getString(R.string.sign_add_first) }); v.setTextViewText(R.id.detail, c.getString(R.string.app_name))
                v.setInt(R.id.root, "setBackgroundResource", R.drawable.widget_blue)
                v.setTextColor(R.id.title, 0xFFFFFFFF.toInt()); v.setTextColor(R.id.detail, 0xFFFFFFFF.toInt()) // the text was dark if the widget was yellow before
            } else {
                val vehicle = app.db.dao().vehiclesNow().firstOrNull { it.id == p.ownerId }
                val driver = app.db.dao().driversNow().firstOrNull { it.id == p.ownerId }
                v.setTextViewText(R.id.title, Reminders.daysText(c, daysLeft(p.expiry!!, today)))
                // The date stays true even if the phone stops the app and the number of days gets old.
                v.setTextViewText(R.id.detail, listOf(Say(c.resources.configuration.locales[0]).date(p.expiry), p.title(app.countries[vehicle?.country ?: driver?.country], c.resources.configuration.locales[0].language),
                    vehicle?.nickname ?: driver?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "))
                v.setInt(R.id.root, "setBackgroundResource", when (listOf(p).status(today)) {
                    PaperStatus.EXPIRED -> R.drawable.widget_red; PaperStatus.SOON -> R.drawable.widget_yellow; else -> R.drawable.widget_green })
                val ink = if (listOf(p).status(today) == PaperStatus.SOON) 0xFF231A05.toInt() else 0xFFFFFFFF.toInt()
                v.setTextColor(R.id.title, ink); v.setTextColor(R.id.detail, ink)
            }
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(app, 6 /* Android keeps the flags of an old link, so new flags need a new number */, Intent(app, MainActivity::class.java).putExtra(Reminders.PLACE, p?.let { "paper/${it.id}" })
                // Without this a second copy of the app opens inside the home screen, and a half-filled form seems lost.
                .addFlags(Reminders.OPEN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(ids, v)
        }
    }
}
