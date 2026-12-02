package com.example.lessonswidget

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Spinner
import android.widget.Toast

class MainActivity : Activity() {

    private var startMin = 8 * 60 + 30
    private var endMin = 9 * 60 + 15
    private var shown: List<Lesson> = emptyList()

    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var btnStart: Button
    private lateinit var btnEnd: Button
    private lateinit var spDay: Spinner

    private val dayIdx get() = spDay.selectedItemPosition

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spDay = findViewById(R.id.sp_day)
        btnStart = findViewById(R.id.btn_start)
        btnEnd = findViewById(R.id.btn_end)
        val etName = findViewById<EditText>(R.id.et_name)
        val lv = findViewById<ListView>(R.id.lv)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        lv.adapter = adapter

        spDay.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Store.DAY_NAMES)
        spDay.setSelection(Store.dayIndex(0))
        spDay.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = refreshList()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        updateButtons()
        refreshList()

        btnStart.setOnClickListener {
            pickTime(startMin) {
                startMin = it
                if (endMin <= startMin) endMin = minOf(startMin + 45, 1439)
                updateButtons()
            }
        }
        btnEnd.setOnClickListener { pickTime(endMin) { endMin = it; updateButtons() } }

        findViewById<Button>(R.id.btn_add).setOnClickListener {
            val name = etName.text.toString().trim()
            when {
                name.isEmpty() -> toast("Введите название урока")
                endMin <= startMin -> toast("Конец должен быть позже начала")
                else -> {
                    Store.add(this, dayIdx, name, startMin, endMin)
                    etName.text.clear()
                    // Следующий урок — через 10 минут перемены
                    startMin = minOf(endMin + 10, 1380)
                    endMin = minOf(startMin + 45, 1439)
                    updateButtons()
                    refreshList()
                    ScheduleWidget.refresh(this)
                }
            }
        }

        findViewById<Button>(R.id.btn_copy).setOnClickListener { showCopyDialog() }

        lv.setOnItemClickListener { _, _, pos, _ ->
            val l = shown[pos]
            AlertDialog.Builder(this)
                .setTitle("Удалить урок?")
                .setMessage("${l.name} (${Store.fmt(l.startMin)}–${Store.fmt(l.endMin)})")
                .setPositiveButton("Удалить") { _, _ ->
                    Store.remove(this, l.id)
                    refreshList()
                    ScheduleWidget.refresh(this)
                }
                .setNegativeButton("Отмена", null)
                .show()
        }
    }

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

    private fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, true).show()
    }

    private fun updateButtons() {
        btnStart.text = "Начало: ${Store.fmt(startMin)}"
        btnEnd.text = "Конец: ${Store.fmt(endMin)}"
    }

    private fun refreshList() {
        shown = Store.lessonsForDay(this, dayIdx)
        adapter.clear()
        adapter.addAll(shown.mapIndexed { i, l ->
            "${i + 1}. ${Store.fmt(l.startMin)}–${Store.fmt(l.endMin)}   ${l.name}"
        })
        adapter.notifyDataSetChanged()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
