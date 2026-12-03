package ru.schedule8c

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.Calendar

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
)

class MainActivity : Activity() {
    private val month: Calendar = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    private val selected = HashSet<String>()
    private var retakeMode = false
    private lateinit var titleView: TextView
    private lateinit var grid: GridLayout
    private lateinit var actions: LinearLayout

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1a1c28"))
            setPadding(32, 32, 32, 32)
        }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nav.addView(btn("‹") { shiftMonth(-1) })
        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        nav.addView(titleView)
        nav.addView(btn("›") { shiftMonth(1) })

        grid = GridLayout(this).apply { columnCount = 7 }
        actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 24, 0, 0)
        }
        root.addView(nav)
        root.addView(grid)
        root.addView(actions)
        setContentView(ScrollView(this).apply { addView(root) })
        render()
    }

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#33ffffff"))
        setOnClickListener { onClick() }
    }

    private fun cell(text: String, bg: String, fg: String, onClick: (() -> Unit)? = null) =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            textSize = 13f
            setTextColor(Color.parseColor(fg))
            setBackgroundColor(Color.parseColor(bg))
            layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                height = 110
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(4, 4, 4, 4)
            }
            if (onClick != null) setOnClickListener { onClick() }
        }

    private fun render() {
        titleView.text = "${MONTHS[month.get(Calendar.MONTH)]} ${month.get(Calendar.YEAR)}"
        grid.removeAllViews()
        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
            grid.addView(cell(it, "#00000000", "#8affffff"))
        }
        val offset = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7
        repeat(offset) { grid.addView(cell("", "#00000000", "#00000000")) }

        for (d in 1..month.getActualMaximum(Calendar.DAY_OF_MONTH)) {
            val c = (month.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, d) }
            val k = dateKey(c)
            val bg = when {
                selected.contains(k) -> "#ffffff"
                isHoliday(this, k) -> "#4a4a4a"
                retakeFor(this, k) != null -> "#7a3a6a"
                else -> "#2a2d3e"
            }
            val fg = if (selected.contains(k)) "#111111" else "#ffffff"
            grid.addView(cell("$d", bg, fg) { toggle(k) })
        }
        renderActions()
    }

    private fun renderActions() {
        actions.removeAllViews()
        actions.addView(TextView(this).apply {
            setTextColor(Color.parseColor("#B3FFFFFF"))
            textSize = 13f
            text = if (selected.isEmpty()) "Выбери дни, нажимая на них" else "Выбрано дней: ${selected.size}"
        })
        if (selected.isEmpty()) return

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Каникулы") { applyHoliday() })
        row.addView(btn("Пересдача") { retakeMode = true; renderActions() })
        row.addView(btn("Убрать") { clearMarks() })
        actions.addView(row)

        if (retakeMode) {
            val spinner = Spinner(this)
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, SUBJECTS)
            actions.addView(spinner)
            actions.addView(btn("Поставить") { applyRetake(spinner.selectedItem as String) })
        }
    }

    private fun toggle(k: String) {
        if (!selected.add(k)) selected.remove(k)
        retakeMode = false
        render()
    }

    private fun applyHoliday() {
        val hol = HashSet(holidays(this))
        val ed = schedPrefs(this).edit()
        selected.forEach { hol.add(it); ed.remove("ret_$it") }
        ed.putStringSet("hol", hol).apply()
        done()
    }

    private fun applyRetake(subj: String) {
        val ed = schedPrefs(this).edit()
        selected.forEach { ed.putString("ret_$it", subj) }
        ed.apply()
        done()
    }

    private fun clearMarks() {
        val hol = HashSet(holidays(this))
        val ed = schedPrefs(this).edit()
        selected.forEach { hol.remove(it); ed.remove("ret_$it") }
        ed.putStringSet("hol", hol).apply()
        done()
    }

    private fun done() {
        selected.clear()
        retakeMode = false
        render()
        refreshAll(this)
    }

    private fun shiftMonth(n: Int) {
        month.add(Calendar.MONTH, n)
        selected.clear()
        retakeMode = false
        render()
    }
}
