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
import java.util.Calendar

private const val TICK = "ru.schedule8c.TICK"
private val DAYS_SHORT = listOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")
private val MONTHS_SHORT = listOf(
    "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
    "июл.", "авг.", "сент.", "окт.", "нояб.", "дек."
)
private val DAYS = listOf(
    "Воскресенье", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота"
)

fun buildViews(ctx: Context): RemoteViews {
    val views = RemoteViews(ctx.packageName, R.layout.widget_schedule)
    val st = widgetState(ctx)
    val cur = st.cur
    val shown = st.shown
    val now = Calendar.getInstance()
    val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val tomorrowName = DAYS[tomorrowCal.get(Calendar.DAY_OF_WEEK) - 1]
    var bg = "#2a2e44"

    views.setTextViewText(
        R.id.tvDate,
        "${DAYS_SHORT[now.get(Calendar.DAY_OF_WEEK) - 1]} · ${now.get(Calendar.DAY_OF_MONTH)} " +
            "${MONTHS_SHORT[now.get(Calendar.MONTH)]} · ${fmt(st.nowMin)}"
    )
    views.setInt(R.id.tvIcon, "setBackgroundColor", Color.parseColor("#33FFFFFF"))
    views.setInt(R.id.rightCol, "setBackgroundColor", Color.parseColor("#33FFFFFF"))

    if (shown != null) {
        val (emoji, color) = styleFor(shown)
        bg = color
        val prefix = if (st.holiday) "КАНИКУЛЫ · " else ""
        views.setTextViewText(R.id.tvLabel, prefix + if (cur != null) "СЕЙЧАС ИДЁТ" else "СЛЕДУЮЩИЙ УРОК")
        views.setTextViewText(R.id.tvIcon, emoji)
        views.setTextViewText(R.id.tvSubject, shown.subj)
        views.setTextViewText(
            R.id.tvRoom,
            if (shown.room.isNotEmpty()) "Кабинет ${shown.room}" else "Пересдача"
        )
        views.setTextViewText(R.id.tvTime, "${fmt(shown.s)} — ${fmt(shown.e)}")
        views.setTextViewText(
            R.id.tvCountLabel,
            if (cur != null) "до конца ${cur.e - st.nowMin} мин" else "через ${shown.s - st.nowMin} мин"
        )
    } else {
        views.setTextViewText(R.id.tvLabel, if (st.holiday) "КАНИКУЛЫ · СЕГОДНЯ" else "СЕГОДНЯ")
        views.setTextViewText(R.id.tvIcon, "🌙")
        views.setTextViewText(R.id.tvSubject, "Уроков больше нет")
        views.setTextViewText(R.id.tvRoom, "")
        views.setTextViewText(R.id.tvTime, "")
        views.setTextViewText(
            R.id.tvCountLabel,
            if (st.tomorrow.isEmpty()) "Завтра уроков нет"
            else "Завтра: $tomorrowName, ${st.tomorrow.size} ур."
        )
    }

    // Панель «СЕЙЧАС»
    views.setTextViewText(R.id.tvNowName, cur?.subj ?: "Свободное время")
    views.setTextViewText(
        R.id.tvNowSub,
        if (cur != null && cur.room.isNotEmpty()) "Кабинет ${cur.room}" else "Занятий сейчас нет"
    )

    if (st.holiday) bg = "#5a5a5a"
    views.setInt(R.id.root, "setBackgroundColor", Color.parseColor(bg))

    views.setTextViewText(
        R.id.tvListTitle,
        if (st.listIsTomorrow) "ЗАВТРА · ${tomorrowName.uppercase()}" else "ДАЛЬШЕ"
    )
    views.setRemoteAdapter(R.id.stackNext, Intent(ctx, ScheduleListService::class.java))
    views.setOnClickPendingIntent(
        R.id.root,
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
    mgr.notifyAppWidgetViewDataChanged(ids, R.id.stackNext)
    for (id in ids) mgr.updateAppWidget(id, buildViews(ctx))
}

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.stackNext)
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

    // Обновляем виджет на начало каждой минуты
    private fun scheduleTick(ctx: Context) {
        val nextMinute = System.currentTimeMillis() / 60_000 * 60_000 + 60_000
        alarm(ctx).set(AlarmManager.RTC_WAKEUP, nextMinute, tickIntent(ctx))
    }

    private fun alarm(ctx: Context) =
        ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ScheduleWidget::class.java).setAction(TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
