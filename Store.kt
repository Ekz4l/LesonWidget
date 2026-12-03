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

/** Строка из вставленного списка: название и (необязательно) время. */
data class Parsed(val name: String, val start: Int?, val end: Int?)

object Store {
    private const val PREFS = "lessons_prefs"
    private const val KEY_LIST = "weekly"
    private const val KEY_DAY = "widget_day" // 0 = сегодня, 1 = завтра
    private const val KEY_FIRST = "first_start"
    private const val KEY_LEN = "lesson_len"
    private const val KEY_BREAKS = "breaks"

    val DAY_NAMES = arrayOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    private val TIME_RE = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*[-–—]\s*(\d{1,2})[:.](\d{2})\s*[.)\-–—:]?\s*(.*)$""")
    private val NUM_RE = Regex("""^\s*\d+\s*[.)]\s*""")
    private val SINGLE_TIME_RE = Regex("""^(\d{1,2})[:.](\d{2})$""")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Индекс дня недели (0 = Пн ... 6 = Вс) для «сегодня + offsetDays». */
    fun dayIndex(offsetDays: Int): Int {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, offsetDays)
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    fun fmt(min: Int): String =
        (min / 60).toString().padStart(2, '0') + ":" + (min % 60).toString().padStart(2, '0')

    fun duration(min: Int): String =
        if (min < 60) "$min мин"
        else if (min % 60 == 0) "${min / 60} ч"
        else "${min / 60} ч ${min % 60} мин"

    // ---------- Настройки времени ----------

    fun getFirstStart(ctx: Context): Int = prefs(ctx).getInt(KEY_FIRST, 8 * 60 + 30)
    fun getLessonLen(ctx: Context): Int = prefs(ctx).getInt(KEY_LEN, 45)
    fun getBreaksText(ctx: Context): String = prefs(ctx).getString(KEY_BREAKS, "10") ?: "10"

    fun saveSettings(ctx: Context, firstStart: Int, lessonLen: Int, breaksText: String) {
        prefs(ctx).edit()
            .putInt(KEY_FIRST, firstStart)
            .putInt(KEY_LEN, lessonLen)
            .putString(KEY_BREAKS, breaksText)
            .apply()
    }

    /** "08:30" или "8.30" -> минуты от полуночи, иначе null. */
    fun parseTime(text: String): Int? {
        val m = SINGLE_TIME_RE.find(text.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val mi = m.groupValues[2].toInt()
        if (h > 23 || mi > 59) return null
        return h * 60 + mi
    }

    /** "10, 10, 15" -> [10, 10, 15]; при ошибке null. */
    fun parseBreaks(text: String): List<Int>? {
        val parts = text.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val nums = ArrayList<Int>()
        for (p in parts) {
            val v = p.toIntOrNull() ?: return null
            if (v < 0 || v > 240) return null
            nums.add(v)
        }
        return nums
    }

    private fun breaksList(ctx: Context): List<Int> = parseBreaks(getBreaksText(ctx)) ?: listOf(10)

    /** Перемена после урока с номером [lessonIdx] (с 0). Если не задана — берётся последнее значение. */
    fun breakAfter(ctx: Context, lessonIdx: Int): Int {
        val l = breaksList(ctx)
        return if (lessonIdx < l.size) l[lessonIdx] else l.last()
    }

    private fun autoStart(ctx: Context, prevEnd: Int?, idx: Int): Int {
        val s = if (prevEnd == null) getFirstStart(ctx) else prevEnd + breakAfter(ctx, idx - 1)
        return minOf(s, 1438)
    }

    // ---------- Хранение уроков ----------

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

    /** Разбор вставленного текста: каждая непустая строка — урок. Можно с временем «08:30-09:15 Математика» и с номером «1. Математика». */
    fun parseLines(text: String): List<Parsed> {
        val out = ArrayList<Parsed>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val m = TIME_RE.find(line)
            if (m != null) {
                val h1 = m.groupValues[1].toInt()
                val m1 = m.groupValues[2].toInt()
                val h2 = m.groupValues[3].toInt()
                val m2 = m.groupValues[4].toInt()
                val s = h1 * 60 + m1
                val e = h2 * 60 + m2
                val name = m.groupValues[5].trim()
                if (h1 <= 23 && h2 <= 23 && m1 <= 59 && m2 <= 59 && e > s && name.isNotEmpty()) {
                    out.add(Parsed(name, s, e))
                    continue
                }
            }
            val name = line.replace(NUM_RE, "").trim()
            if (name.isNotEmpty()) out.add(Parsed(name, null, null))
        }
        return out
    }

    /** Добавляет уроки в конец дня. Без указанного времени оно считается по настройкам (начало, длительность, перемены). */
    fun addParsed(ctx: Context, day: Int, items: List<Parsed>) {
        val all = loadAll(ctx).toMutableList()
        val existing = all.filter { it.day == day }.sortedBy { it.startMin }
        var idx = existing.size
        var prevEnd: Int? = existing.lastOrNull()?.endMin
        val len = getLessonLen(ctx)
        val base = System.currentTimeMillis()
        items.forEachIndexed { n, p ->
            val start: Int
            val end: Int
            val ps = p.start
            val pe = p.end
            if (ps != null && pe != null) {
                start = ps
                end = pe
            } else {
                start = autoStart(ctx, prevEnd, idx)
                end = minOf(start + len, 1439)
            }
            all.add(Lesson(base + n, day, p.name, start, end))
            prevEnd = end
            idx++
        }
        save(ctx, all)
    }

    /** Изменяет только один выбранный урок. */
    fun update(ctx: Context, id: Long, name: String, startMin: Int, endMin: Int) {
        save(ctx, loadAll(ctx).map {
            if (it.id == id) it.copy(name = name, startMin = startMin, endMin = endMin) else it
        })
    }

    fun remove(ctx: Context, id: Long) = save(ctx, loadAll(ctx).filter { it.id != id })

    fun clearDay(ctx: Context, day: Int) = save(ctx, loadAll(ctx).filter { it.day != day })

    /** Пересчитывает время всех уроков дня по настройкам: начало 1-го урока, длительность, перемены. */
    fun recalcDay(ctx: Context, day: Int) {
        val all = loadAll(ctx)
        val dayLessons = all.filter { it.day == day }.sortedBy { it.startMin }
        if (dayLessons.isEmpty()) return
        val len = getLessonLen(ctx)
        val updated = HashMap<Long, Lesson>()
        var prevEnd: Int? = null
        dayLessons.forEachIndexed { i, l ->
            val s = autoStart(ctx, prevEnd, i)
            val e = minOf(s + len, 1439)
            updated[l.id] = l.copy(startMin = s, endMin = e)
            prevEnd = e
        }
        save(ctx, all.map { updated[it.id] ?: it })
    }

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
