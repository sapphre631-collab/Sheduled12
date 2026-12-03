package ru.schedule8c

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import java.util.Calendar

private const val TICK = "ru.schedule8c.TICK"
private const val SITE = "https://delightful-lamington-7e5a98.netlify.app"
private const val SHIFT = -5
private const val FIRST = 8 * 60 + 45
private const val LAST = 15 * 60 + 45

// Уроки по дням недели: начало|конец|предмет|кабинет
private val SCHED: Map<Int, List<String>> = mapOf(
    Calendar.MONDAY to listOf(
        "10:50|11:35|Физ-ра|201", "11:45|12:30|Физ-ра|201",
        "13:00|13:45|Алгебра|333", "14:05|14:50|Алгебра|333",
        "15:00|15:45|История|106"),
    Calendar.TUESDAY to listOf(
        "08:45|09:30|ОБЗР|125", "09:50|10:35|Русский язык|220",
        "10:50|11:35|Русский язык|220", "11:45|12:30|Геометрия|333",
        "13:00|13:45|Геометрия|333", "14:05|14:50|Физика|229с",
        "15:00|15:45|Физика|229с"),
    Calendar.WEDNESDAY to listOf(
        "08:45|09:30|Химия|219", "09:50|10:50|Англ.яз|232",
        "10:50|11:35|Русский язык|204", "11:45|12:30|История|104",
        "13:00|13:45|История|104", "14:05|14:50|Химия|219",
        "15:00|15:45|Физика|333"),
    Calendar.THURSDAY to listOf(
        "09:50|10:50|Геометрия|333", "10:50|11:35|ВиС|333",
        "11:45|12:30|Литература|220", "13:00|13:45|Литература|220",
        "14:05|14:50|Информатика|208", "15:00|15:45|Информатика|208"),
    Calendar.FRIDAY to listOf(
        "08:45|09:30|Алгебра|333", "09:50|10:50|Алгебра|333",
        "10:50|11:35|Англ.яз|232", "11:45|12:30|Англ.яз|232",
        "13:00|13:45|География|324", "14:05|14:50|География|324"),
    Calendar.SATURDAY to listOf(
        "08:45|09:30|Биология|335", "09:50|10:50|Биология|335",
        "10:50|11:35|Физика|333", "11:45|12:30|Физика|333"),
)

private data class Lesson(val s: Int, val e: Int, val subj: String, val room: String)

private fun toMin(hm: String): Int {
    val (h, m) = hm.split(":").map { it.toInt() }
    return h * 60 + m
}

private fun lessonsFor(day: Int): List<Lesson> =
    (SCHED[day] ?: emptyList()).map { row ->
        val p = row.split("|")
        var s = toMin(p[0])
        var e = toMin(p[1])
        if (s != FIRST && e != LAST) { s += SHIFT; e += SHIFT }
        Lesson(s, e, p[2], p[3])
    }.sortedBy { it.s }

private fun buildViews(ctx: Context): RemoteViews {
    val views = RemoteViews(ctx.packageName, R.layout.widget_schedule)
    val cal = Calendar.getInstance()
    val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val list = lessonsFor(cal.get(Calendar.DAY_OF_WEEK))
    val cur = list.firstOrNull { now >= it.s && now < it.e }
    val next = list.firstOrNull { it.s > now }

    if (cur != null) {
        views.setTextViewText(R.id.tvLabel, "СЕЙЧАС ИДЁТ")
        views.setTextViewText(R.id.tvSubject, cur.subj)
        views.setTextViewText(R.id.tvRoom, "Кабинет ${cur.room}")
        views.setTextViewText(R.id.tvTime, "${fmt(cur.s)} – ${fmt(cur.e)}")
        views.setTextViewText(R.id.tvLeft, "до конца: ${cur.e - now} мин")
    } else if (next != null) {
        views.setTextViewText(R.id.tvLabel, "СЛЕДУЮЩИЙ УРОК")
        views.setTextViewText(R.id.tvSubject, next.subj)
        views.setTextViewText(R.id.tvRoom, "Кабинет ${next.room}")
        views.setTextViewText(R.id.tvTime, "${fmt(next.s)} – ${fmt(next.e)}")
        views.setTextViewText(R.id.tvLeft, "до начала: ${next.s - now} мин")
    } else {
        // Уроки на сегодня закончились: показываем завтра
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tList = lessonsFor(tomorrow.get(Calendar.DAY_OF_WEEK))
        views.setTextViewText(R.id.tvLabel, "СЕГОДНЯ")
        views.setTextViewText(R.id.tvSubject, "Уроков больше нет")
        views.setTextViewText(R.id.tvRoom, "")
        views.setTextViewText(R.id.tvTime, "")
        views.setTextViewText(
            R.id.tvLeft,
            if (tList.isEmpty()) "Завтра уроков нет" else "Завтра: ${tList.size} ур., с ${fmt(tList[0].s)}"
        )
    }

    // Нажатие на виджет открывает страницу с полным расписанием
    val open = PendingIntent.getActivity(
        ctx, 0, Intent(Intent.ACTION_VIEW, Uri.parse(SITE)),
        PendingIntent.FLAG_IMMUTABLE
    )
    views.setOnClickPendingIntent(R.id.root, open)
    return views
}

private fun fmt(min: Int) = "%02d:%02d".format(min / 60, min % 60)

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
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

    // Обновляем виджет каждую минуту, на начало следующей минуты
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
