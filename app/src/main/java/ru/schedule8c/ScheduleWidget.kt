package ru.schedule8c

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews

private const val TICK = "ru.schedule8c.TICK"

fun buildViews(ctx: Context): RemoteViews {
    val views = RemoteViews(ctx.packageName, R.layout.widget_schedule)
    val st = widgetState(ctx)
    val cur = st.cur
    val shown = st.shown
    var bg = "#2a2e44"

    if (shown != null) {
        val (emoji, color) = styleFor(shown)
        bg = color
        val prefix = if (st.holiday) "КАНИКУЛЫ · " else ""
        views.setTextViewText(R.id.tvLabel, prefix + if (cur != null) "СЕЙЧАС ИДЁТ" else "СЛЕДУЮЩИЙ УРОК")
        views.setTextViewText(R.id.tvSubject, "$emoji ${shown.subj}")
        views.setTextViewText(R.id.tvRoom, if (shown.room.isNotEmpty()) "Кабинет ${shown.room}" else "Пересдача")
        views.setTextViewText(R.id.tvTime, "${fmt(shown.s)} – ${fmt(shown.e)}")
        views.setTextViewText(
            R.id.tvLeft,
            if (cur != null) "до конца: ${cur.e - st.nowMin} мин" else "до начала: ${shown.s - st.nowMin} мин"
        )
    } else {
        views.setTextViewText(R.id.tvLabel, if (st.holiday) "КАНИКУЛЫ · СЕГОДНЯ" else "СЕГОДНЯ")
        views.setTextViewText(R.id.tvSubject, "Уроков больше нет")
        views.setTextViewText(R.id.tvRoom, "")
        views.setTextViewText(R.id.tvTime, "")
        views.setTextViewText(
            R.id.tvLeft,
            if (st.tomorrow.isEmpty()) "Завтра уроков нет"
            else "Завтра: ${st.tomorrow.size} ур., с ${fmt(st.tomorrow[0].s)}"
        )
    }

    if (st.holiday) bg = "#5a5a5a"
    views.setInt(R.id.root, "setBackgroundColor", Color.parseColor(bg))
    views.setTextViewText(R.id.tvListTitle, if (st.listIsTomorrow) "ЗАВТРА" else "ДАЛЬШЕ")
    views.setRemoteAdapter(R.id.lvNext, Intent(ctx, ScheduleListService::class.java))
    views.setOnClickPendingIntent(
        R.id.leftCol,
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
    )
    return views
}

// Обновить все виджеты (вызывается из календаря после изменений)
fun refreshAll(ctx: Context) {
    val mgr = AppWidgetManager.getInstance(ctx)
    val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
    mgr.notifyAppWidgetViewDataChanged(ids, R.id.lvNext)
    for (id in ids) mgr.updateAppWidget(id, buildViews(ctx))
}

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.lvNext)
        for (id in ids) mgr.updateAppWidget(id, buildViews(ctx))
        scheduleTick(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == TICK) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
            onUpdate(ctx, mgr, ids)
        }
    }

    override fun onEnabled(ctx: Context) = scheduleTick(ctx)

    override fun onDisabled(ctx: Context) {
        alarm(ctx).cancel(tickIntent(ctx))
    }

    // Обновляем виджет каждую минуту
    private fun scheduleTick(ctx: Context) {
        val nextMinute = System.currentTimeMillis() / 60_000 * 60_000 + 60_000
        alarm(ctx).set(AlarmManager.RTC, nextMinute, tickIntent(ctx))
    }

    private fun alarm(ctx: Context) =
        ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ScheduleWidget::class.java).setAction(TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
