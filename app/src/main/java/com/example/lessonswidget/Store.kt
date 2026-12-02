package com.example.lessonswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Lesson(
    val id: Long,
    val day: Int,       // 0 = понедельник ... 6 = воскресенье
    val name: String,
    val startMin: Int,  // минуты от полуночи
    val endMin: Int
)

object Store {
    private const val PREFS = "lessons_prefs"
    private const val KEY_LIST = "weekly"
    private const val KEY_DAY = "widget_day" // 0 = сегодня, 1 = завтра

    val DAY_NAMES = arrayOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Индекс дня недели (0 = Пн ... 6 = Вс) для «сегодня + offsetDays». */
    fun dayIndex(offsetDays: Int): Int {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, offsetDays)
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    fun fmt(min: Int): String =
        (min / 60).toString().padStart(2, '0') + ":" + (min % 60).toString().padStart(2, '0')

    private fun loadAll(ctx: Context): List<Lesson> {
        val arr = JSONArray(prefs(ctx).getString(KEY_LIST, "[]") ?: "[]")
        val result = ArrayList<Lesson>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            result.add(Lesson(o.getLong("id"), o.getInt("d"), o.getString("name"), o.getInt("s"), o.getInt("e")))
        }
        return result
    }

    private fun save(ctx: Context, list: List<Lesson>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("d", it.day).put("name", it.name).put("s", it.startMin).put("e", it.endMin))
        }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun lessonsForDay(ctx: Context, dayIdx: Int): List<Lesson> =
        loadAll(ctx).filter { it.day == dayIdx }.sortedBy { it.startMin }

    /** Уроки на «сегодня» (0) или «завтра» (1) — берутся из недельного расписания. */
    fun lessonsFor(ctx: Context, offsetDays: Int): List<Lesson> = lessonsForDay(ctx, dayIndex(offsetDays))

    fun add(ctx: Context, dayIdx: Int, name: String, startMin: Int, endMin: Int) {
        val all = loadAll(ctx).toMutableList()
        all.add(Lesson(System.currentTimeMillis(), dayIdx, name, startMin, endMin))
        save(ctx, all)
    }

    fun remove(ctx: Context, id: Long) = save(ctx, loadAll(ctx).filter { it.id != id })

    /** Копирует уроки дня [from] в дни [targets]; прежние уроки в этих днях заменяются. */
    fun copyDay(ctx: Context, from: Int, targets: List<Int>) {
        val all = loadAll(ctx)
        val source = all.filter { it.day == from }
        val result = all.filter { it.day !in targets }.toMutableList()
        var n = 0L
        val base = System.currentTimeMillis()
        for (t in targets) {
            for (l in source) {
                result.add(Lesson(base + n++, t, l.name, l.startMin, l.endMin))
            }
        }
        save(ctx, result)
    }

    fun getDay(ctx: Context): Int = prefs(ctx).getInt(KEY_DAY, 0)
    fun setDay(ctx: Context, day: Int) = prefs(ctx).edit().putInt(KEY_DAY, day).apply()
}
