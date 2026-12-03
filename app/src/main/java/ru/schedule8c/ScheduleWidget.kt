package ru.schedule8c

import android.content.Context
import java.util.Calendar

const val SHIFT = -5
const val FIRST = 8 * 60 + 45
const val LAST = 15 * 60 + 45
private const val RETAKE_LEN = 45
private const val RETAKE_GAP = 5
private const val PREFS = "sched8c"

data class Lesson(
    val s: Int, val e: Int, val subj: String, val room: String, val retake: Boolean = false
)

data class WState(
    val nowMin: Int,
    val cur: Lesson?,
    val shown: Lesson?,
    val list: List<Lesson>,
    val tomorrow: List<Lesson>,
    val holiday: Boolean,
    val tomorrowHoliday: Boolean,
    val listIsTomorrow: Boolean,
    val listGray: Boolean,
)

val SCHED: Map<Int, List<String>> = mapOf(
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

val SUBJECTS: List<String> = SCHED.values.flatten().map { it.split("|")[2] }.distinct().sorted()

private val STYLE: Map<String, Pair<String, String>> = mapOf(
    "История" to ("🏛️" to "#8a5a2b"),
    "Физика" to ("⚛️" to "#2c5a86"),
    "Физ-ра" to ("🏃" to "#3a7d44"),
    "Алгебра" to ("➗" to "#5a4aa0"),
    "Геометрия" to ("📐" to "#5a4aa0"),
    "ВиС" to ("📊" to "#4a5a96"),
    "Химия" to ("🧪" to "#2f7a62"),
    "Биология" to ("🌿" to "#4a7a35"),
    "Русский язык" to ("📖" to "#8f4a4a"),
    "Литература" to ("📚" to "#8f4a63"),
    "Англ.яз" to ("🇬🇧" to "#8f6a2a"),
    "Информатика" to ("💻" to "#2f6f8f"),
    "География" to ("🌍" to "#2f7a58"),
    "ОБЗР" to ("🛡️" to "#8f4530"),
)

fun styleFor(l: Lesson): Pair<String, String> =
    if (l.retake) "✍️" to "#7a3a6a" else STYLE[l.subj] ?: ("📘" to "#5a5f75")

fun toMin(hm: String): Int {
    val (h, m) = hm.split(":").map { it.toInt() }
    return h * 60 + m
}

fun fmt(min: Int) = "%02d:%02d".format(min / 60, min % 60)

fun dateKey(c: Calendar) =
    "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

fun schedPrefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

fun holidays(ctx: Context): Set<String> = schedPrefs(ctx).getStringSet("hol", emptySet()) ?: emptySet()

fun isHoliday(ctx: Context, key: String) = holidays(ctx).contains(key)

fun retakeFor(ctx: Context, key: String): String? = schedPrefs(ctx).getString("ret_$key", null)

fun lessonsFor(ctx: Context, day: Calendar): List<Lesson> {
    val list = (SCHED[day.get(Calendar.DAY_OF_WEEK)] ?: emptyList()).map { row ->
        val p = row.split("|")
        var s = toMin(p[0])
        var e = toMin(p[1])
        if (s != FIRST && e != LAST) { s += SHIFT; e += SHIFT }
        Lesson(s, e, p[2], p[3])
    }.sortedBy { it.s }.toMutableList()

    retakeFor(ctx, dateKey(day))?.let { subj ->
        val start = if (list.isNotEmpty()) list.last().e + RETAKE_GAP else 9 * 60
        list.add(Lesson(start, start + RETAKE_LEN, "Пересдача: $subj", "", true))
    }
    return list
}

fun widgetState(ctx: Context): WState {
    val now = Calendar.getInstance()
    val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val today = lessonsFor(ctx, now)
    val cur = today.firstOrNull { nowMin >= it.s && nowMin < it.e }
    val shown = cur ?: today.firstOrNull { it.s > nowMin }

    val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val tomorrow = lessonsFor(ctx, tomorrowCal)
    val todayHoliday = isHoliday(ctx, dateKey(now))
    val tomorrowHoliday = isHoliday(ctx, dateKey(tomorrowCal))

    val upcoming = today.filter { it.s > nowMin }
    val listIsTomorrow = shown == null
    val list = when {
        listIsTomorrow -> tomorrow
        cur != null -> upcoming
        else -> upcoming.drop(1)
    }
    return WState(
        nowMin, cur, shown, list, tomorrow, todayHoliday, tomorrowHoliday,
        listIsTomorrow, if (listIsTomorrow) tomorrowHoliday else todayHoliday
    )
}
