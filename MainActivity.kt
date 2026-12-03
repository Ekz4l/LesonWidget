package com.example.lessonswidget

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var spDay: Spinner
    private lateinit var llList: LinearLayout
    private lateinit var etNames: EditText
    private var shown: List<Lesson> = emptyList()

    private val dayIdx get() = spDay.selectedItemPosition

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spDay = findViewById(R.id.sp_day)
        llList = findViewById(R.id.ll_list)
        etNames = findViewById(R.id.et_names)

        spDay.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Store.DAY_NAMES)
        spDay.setSelection(Store.dayIndex(0))
        spDay.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = refreshList()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btn_add).setOnClickListener { addLessons() }
        findViewById<Button>(R.id.btn_clear).setOnClickListener { confirmClear() }
        findViewById<Button>(R.id.btn_settings).setOnClickListener { showSettingsDialog() }
        findViewById<Button>(R.id.btn_recalc).setOnClickListener { confirmRecalc() }
        findViewById<Button>(R.id.btn_copy).setOnClickListener { showCopyDialog() }

        refreshList()
    }

    // ---------- Добавление ----------

    private fun addLessons() {
        val items = Store.parseLines(etNames.text.toString())
        if (items.isEmpty()) {
            toast("Введите название урока или вставьте список")
            return
        }
        Store.addParsed(this, dayIdx, items)
        etNames.text.clear()
        refreshList()
        ScheduleWidget.refresh(this)
        toast("Добавлено уроков: ${items.size}")
    }

    private fun confirmClear() {
        if (shown.isEmpty()) {
            toast("В этом дне пока нет уроков")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Очистить день?")
            .setMessage("Будут удалены все уроки: ${Store.DAY_NAMES[dayIdx]}")
            .setPositiveButton("Очистить") { _, _ ->
                Store.clearDay(this, dayIdx)
                refreshList()
                ScheduleWidget.refresh(this)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun confirmRecalc() {
        if (shown.isEmpty()) {
            toast("В этом дне пока нет уроков")
            return
        }
        val info = "Начало: ${Store.fmt(Store.getFirstStart(this))}\n" +
            "Урок: ${Store.getLessonLen(this)} мин\n" +
            "Перемены: ${Store.getBreaksText(this)}"
        AlertDialog.Builder(this)
            .setTitle("Пересчитать время уроков?")
            .setMessage("${Store.DAY_NAMES[dayIdx]}: время всех уроков будет заменено по настройкам.\n\n$info")
            .setPositiveButton("Пересчитать") { _, _ ->
                Store.recalcDay(this, dayIdx)
                refreshList()
                ScheduleWidget.refresh(this)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ---------- Изменение выбранного урока ----------

    private fun showEditDialog(number: Int, l: Lesson) {
        var s = l.startMin
        var e = l.endMin

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)

        val et = EditText(this)
        et.setText(l.name)
        et.setSingleLine(true)
        et.setSelection(et.text.length)

        val bs = Button(this)
        val be = Button(this)
        fun upd() {
            bs.text = "Начало: ${Store.fmt(s)}"
            be.text = "Конец: ${Store.fmt(e)}"
        }
        upd()
        bs.setOnClickListener {
            pickTime(s) {
                s = it
                if (e <= s) e = minOf(s + Store.getLessonLen(this), 1439)
                upd()
            }
        }
        be.setOnClickListener { pickTime(e) { e = it; upd() } }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(bs, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(be, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        box.addView(et, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        AlertDialog.Builder(this)
            .setTitle("Урок $number")
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isEmpty()) {
                    toast("Название пустое — не сохранено")
                } else if (e <= s) {
                    toast("Конец должен быть позже начала — не сохранено")
                } else {
                    Store.update(this, l.id, name, s, e)
                    refreshList()
                    ScheduleWidget.refresh(this)
                }
            }
            .setNeutralButton("Удалить") { _, _ ->
                Store.remove(this, l.id)
                refreshList()
                ScheduleWidget.refresh(this)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ---------- Настройки времени и перемен ----------

    private fun showSettingsDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)

        val etFirst = EditText(this)
        etFirst.setSingleLine(true)
        etFirst.setText(Store.fmt(Store.getFirstStart(this)))

        val etLen = EditText(this)
        etLen.setSingleLine(true)
        etLen.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        etLen.setText(Store.getLessonLen(this).toString())

        val etBreaks = EditText(this)
        etBreaks.setSingleLine(true)
        etBreaks.setText(Store.getBreaksText(this))

        box.addView(label("Начало 1-го урока (например 08:30)", 12f, 0xFF757575.toInt(), 0))
        box.addView(etFirst)
        box.addView(label("Длительность урока, минут", 12f, 0xFF757575.toInt(), 0))
        box.addView(etLen)
        box.addView(label("Перемены в минутах: после 1-го урока, после 2-го, после 3-го… Например: 10, 10, 15. Последнее число повторяется для остальных.", 12f, 0xFF757575.toInt(), 0))
        box.addView(etBreaks)

        AlertDialog.Builder(this)
            .setTitle("Время и перемены")
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ ->
                val first = Store.parseTime(etFirst.text.toString())
                val len = etLen.text.toString().trim().toIntOrNull()
                val breaks = Store.parseBreaks(etBreaks.text.toString())
                if (first == null) {
                    toast("Неверное время начала, нужно например 08:30")
                } else if (len == null || len < 5 || len > 240) {
                    toast("Длительность урока: от 5 до 240 минут")
                } else if (breaks == null) {
                    toast("Перемены: числа через запятую, например 10, 10, 15")
                } else {
                    Store.saveSettings(this, first, len, breaks.joinToString(", "))
                    toast("Сохранено. Новые уроки будут считаться по этим настройкам. Для уже добавленных нажмите «Пересчитать день»")
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ---------- Копирование дня ----------

    private fun showCopyDialog() {
        val from = dayIdx
        if (shown.isEmpty()) {
            toast("В этом дне пока нет уроков")
            return
        }
        val targets = (0..6).filter { it != from }
        val checked = BooleanArray(targets.size)
        AlertDialog.Builder(this)
            .setTitle("Скопировать «${Store.DAY_NAMES[from]}» на (заменит уроки в выбранных днях)")
            .setMultiChoiceItems(targets.map { Store.DAY_NAMES[it] }.toTypedArray(), checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("Копировать") { _, _ ->
                val chosen = targets.filterIndexed { i, _ -> checked[i] }
                if (chosen.isEmpty()) {
                    toast("Дни не выбраны")
                } else {
                    Store.copyDay(this, from, chosen)
                    toast("Скопировано")
                    ScheduleWidget.refresh(this)
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ---------- Список уроков ----------

    private fun refreshList() {
        shown = Store.lessonsForDay(this, dayIdx)
        llList.removeAllViews()
        if (shown.isEmpty()) {
            llList.addView(label("В этом дне пока нет уроков", 14f, 0xFF757575.toInt(), 8))
            return
        }
        shown.forEachIndexed { i, l ->
            val row = TextView(this)
            row.text = "${i + 1}. ${Store.fmt(l.startMin)}–${Store.fmt(l.endMin)}   ${l.name}"
            row.textSize = 17f
            row.setPadding(dp(8), dp(12), dp(8), dp(12))
            row.setBackgroundResource(android.R.drawable.list_selector_background)
            row.isClickable = true
            row.setOnClickListener { showEditDialog(i + 1, l) }
            llList.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            val next = shown.getOrNull(i + 1)
            if (next != null) {
                val gap = next.startMin - l.endMin
                if (gap > 0) {
                    val text = (if (gap > 30) "Окно" else "Перемена") + " · " + Store.duration(gap)
                    llList.addView(label(text, 12f, 0xFF9E9E9E.toInt(), 28))
                }
            }
        }
    }

    private fun label(text: String, size: Float, color: Int, startPadDp: Int): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = size
        tv.setTextColor(color)
        tv.setPadding(dp(startPadDp), dp(2), dp(8), dp(2))
        return tv
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, true).show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
