package com.example.lessonswidget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.util.Calendar

class WidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)
}

private data class Row(
    val time: String,
    val title: String,
    val isBreak: Boolean,
    val isCurrent: Boolean,
    val isPast: Boolean
)

private class Factory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<Row> = emptyList()

    override fun onCreate() {}
    override fun onDestroy() {}

    override fun onDataSetChanged() {
        val offset = Store.getDay(ctx)
        val lessons = Store.lessonsFor(ctx, offset)
        val now = Calendar.getInstance()
        // Для «завтра» подсветку текущего урока и «прошедшие» не показываем
        val nowMin = if (offset == 0) now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE) else -1

        val result = ArrayList<Row>()
        lessons.forEachIndexed { i, l ->
            result.add(
                Row(
                    time = "${Store.fmt(l.startMin)}–${Store.fmt(l.endMin)}",
                    title = "${i + 1}. ${l.name}",
                    isBreak = false,
                    isCurrent = nowMin in l.startMin until l.endMin,
                    isPast = nowMin >= l.endMin
                )
            )
            val next = lessons.getOrNull(i + 1)
            if (next != null) {
                val gap = next.startMin - l.endMin
                if (gap > 0) {
                    result.add(
                        Row(
                            time = "${Store.fmt(l.endMin)}–${Store.fmt(next.startMin)}",
                            title = (if (gap > 30) "Окно" else "Перемена") + " · " + duration(gap),
                            isBreak = true,
                            isCurrent = nowMin in l.endMin until next.startMin,
                            isPast = nowMin >= next.startMin
                        )
                    )
                }
            }
        }
        rows = result
    }

    private fun duration(min: Int): String =
        if (min < 60) "$min мин"
        else if (min % 60 == 0) "${min / 60} ч"
        else "${min / 60} ч ${min % 60} мин"

    override fun getCount() = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val r = rows[position]
        val rv = RemoteViews(ctx.packageName, R.layout.widget_item)

        val timeColor: Int
        val titleColor: Int
        when {
            r.isPast -> { timeColor = 0xFF616161.toInt(); titleColor = 0xFF757575.toInt() }
            r.isBreak -> { timeColor = 0xFF9FA8DA.toInt(); titleColor = 0xFF9E9E9E.toInt() }
            else -> { timeColor = 0xFFC5CAE9.toInt(); titleColor = 0xFFFFFFFF.toInt() }
        }

        rv.setTextViewText(R.id.time, r.time)
        rv.setTextViewText(R.id.title, if (r.isCurrent) r.title + "   ← сейчас" else r.title)
        rv.setTextColor(R.id.time, timeColor)
        rv.setTextColor(R.id.title, titleColor)
        rv.setTextViewTextSize(R.id.title, android.util.TypedValue.COMPLEX_UNIT_SP, if (r.isBreak) 13f else 15f)
        rv.setInt(R.id.item_root, "setBackgroundResource", if (r.isCurrent) R.drawable.row_current else 0)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = position.toLong()
    override fun hasStableIds() = false
}
