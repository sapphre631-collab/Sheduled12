package ru.schedule8c

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

private const val TICK = "ru.schedule8c.TICK"
private const val NEXT = "ru.schedule8c.NEXT"
private const val MAIN_ALPHA = 0xB3   // прозрачность виджета (0..255)
private const val CARD_ALPHA = 0xD9   // прозрачность карточки урока справа

private val DAYS_SHORT = listOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")
private val MONTHS_SHORT = listOf(
    "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
    "июл.", "авг.", "сент.", "окт.", "нояб.", "дек."
)
private val DAYS = listOf(
    "Воскресенье", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота"
)

// Полупрозрачный скруглённый фон: картинка рисуется кодом, без setColorFilter/setImageAlpha
private fun roundBitmap(hex: String, alpha: Int, w: Int, h: Int, r: Float): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val base = Color.parseColor(hex)
    paint.color = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
    return bmp
}

private fun paintBg(views: RemoteViews, id: Int, hex: String, alpha: Int, w: Int, h: Int, r: Float) {
    views.setImageViewBitmap(id, roundBitmap(hex, alpha, w, h, r))
}

// Живой обратный отсчёт до targetMin: идёт сам, с минутами и секундами
private fun setCountdown(views: RemoteViews, targetMin: Int) {
    val target = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, targetMin / 60)
        set(Calendar.MINUTE, targetMin % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val delta = target.timeInMillis - System.currentTimeMillis()
    views.setChronometerCountDown(R.id.tvCount, true)
    views.setChronometer(R.id.tvCount, SystemClock.elapsedRealtime() + delta, null, true)
}

// Номер карточки в блоке «ДАЛЬШЕ» (сбрасывается, когда список меняется)
private fun stackIndex(ctx: Context, st: WState): Int {
    val p = schedPrefs(ctx)
    val first = st.list.firstOrNull()
    val key = "${st.listIsTomorrow}|${first?.s}|${first?.subj}|${st.list.size}"
    if (p.getString("stackKey", "") != key) {
        p.edit().putString("stackKey", key).putInt("stackIdx", 0).apply()
        return 0
    }
    return if (st.list.isEmpty()) 0 else p.getInt("stackIdx", 0) % st.list.size
}

private fun flipStack(ctx: Context) {
    val st = widgetState(ctx)
    if (st.list.size > 1) {
        val idx = (stackIndex(ctx, st) + 1) % st.list.size
        schedPrefs(ctx).edit().putInt("stackIdx", idx).apply()
    }
    refreshAll(ctx)
}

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
        views.setTextViewText(R.id.tvCountLabel, if (cur != null) "до конца урока" else "до начала урока")
        setCountdown(views, cur?.e ?: shown.s)
        views.setViewVisibility(R.id.tvCount, View.VISIBLE)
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
        views.setViewVisibility(R.id.tvCount, View.GONE)
    }

    // Панель «СЕЙЧАС»
    views.setTextViewText(R.id.tvNowName, cur?.subj ?: "Свободное время")
    views.setTextViewText(
        R.id.tvNowSub,
        if (cur != null && cur.room.isNotEmpty()) "Кабинет ${cur.room}" else "Занятий сейчас нет"
    )

    // Карточка «ДАЛЬШЕ» + точки
    val idx = stackIndex(ctx, st)
    val next = st.list.getOrNull(idx)
    var cardColor = "#3a3f55"
    if (next != null) {
        val (e2, c2) = styleFor(next)
        cardColor = if (st.listGray) "#5a5a5a" else c2
        views.setTextViewText(R.id.tvNextTitle, "$e2 ${next.subj}")
        views.setTextViewText(R.id.tvNextTime, "${fmt(next.s)} — ${fmt(next.e)}")
        views.setTextViewText(R.id.tvNextRoom, if (next.room.isNotEmpty()) "Кабинет ${next.room}" else "Пересдача")
        views.setTextViewText(R.id.tvNextEta, if (st.listIsTomorrow) "" else "через ${next.s - st.nowMin} мин")
    } else {
        views.setTextViewText(R.id.tvNextTitle, "Больше уроков нет")
        views.setTextViewText(R.id.tvNextTime, "")
        views.setTextViewText(R.id.tvNextRoom, "")
        views.setTextViewText(R.id.tvNextEta, "")
    }
    views.setTextViewText(
        R.id.tvListTitle,
        if (st.listIsTomorrow) "ЗАВТРА · ${tomorrowName.uppercase()}" else "ДАЛЬШЕ"
    )
    views.setTextViewText(
        R.id.tvDots,
        List(minOf(st.list.size, 8)) { if (it == idx) "●" else "○" }.joinToString(" ")
    )

    if (st.holiday) bg = "#5a5a5a"
    paintBg(views, R.id.bgMain, bg, MAIN_ALPHA, 420, 210, 56f)
    paintBg(views, R.id.bgCard, cardColor, CARD_ALPHA, 240, 120, 30f)

    // Нажатие на карточку: следующий урок. На остальной виджет: календарь.
    val flip = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, ScheduleWidget::class.java).setAction(NEXT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    views.setOnClickPendingIntent(R.id.nextCard, flip)
    views.setOnClickPendingIntent(R.id.tvDots, flip)
    views.setOnClickPendingIntent(
        R.id.root,
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
    )
    return views
}

// Обновить все виджеты (вызывается из календаря и при листании)
fun refreshAll(ctx: Context) {
    val mgr = AppWidgetManager.getInstance(ctx)
    val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
    for (id in ids) {
        try { mgr.updateAppWidget(id, buildViews(ctx)) } catch (e: Exception) { }
    }
}

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        // Сначала ставим следующий будильник: даже если дальше будет ошибка, цепочка не оборвётся
        scheduleTick(ctx)
        for (id in ids) {
            try { mgr.updateAppWidget(id, buildViews(ctx)) } catch (e: Exception) { }
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            NEXT -> flipStack(ctx)
            TICK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
                onUpdate(ctx, mgr, ids)
            }
        }
    }

    override fun onEnabled(ctx: Context) = scheduleTick(ctx)

    override fun onDisabled(ctx: Context) {
        alarm(ctx).cancel(tickIntent(ctx))
    }

    // Обновление на начало каждой минуты. Точный будильник, если разрешён, иначе «почти точный».
    private fun scheduleTick(ctx: Context) {
        val am = alarm(ctx)
        val at = System.currentTimeMillis() / 60_000 * 60_000 + 60_000
        val pi = tickIntent(ctx)
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun alarm(ctx: Context) =
        ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ScheduleWidget::class.java).setAction(TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
