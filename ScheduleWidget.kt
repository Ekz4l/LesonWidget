package com.example.lessonswidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, manager, it) }
        scheduleNext(context)
    }

    // Размер виджета изменили — переключаем обычный / компактный вид
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        update(context, manager, id)
        manager.notifyAppWidgetViewDataChanged(id, R.id.list)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TODAY -> { Store.setDay(context, 0); refresh(context) }
            ACTION_TOMORROW -> { Store.setDay(context, 1); refresh(context) }
            ACTION_TICK,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refresh(context)
        }
    }

    companion object {
        const val ACTION_TODAY = "com.example.lessonswidget.TODAY"
        const val ACTION_TOMORROW = "com.example.lessonswidget.TOMORROW"
        const val ACTION_TICK = "com.example.lessonswidget.TICK"

        // Если высота виджета меньше этого значения (в dp) — компактный вид: текущий урок и 2 следующих
        private const val COMPACT_MAX_DP = 150

        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun isCompact(context: Context, mgr: AppWidgetManager, id: Int): Boolean {
            val o = mgr.getAppWidgetOptions(id)
            val land = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val key = if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
            val h = o.getInt(key, 0)
            return h in 1 until COMPACT_MAX_DP
        }

        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            ids.forEach { update(context, mgr, it) }
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.list)
            scheduleNext(context)
        }

        private fun broadcast(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, ScheduleWidget::class.java).setAction(action),
                FLAGS
            )

        private fun update(context: Context, mgr: AppWidgetManager, id: Int) {
            val compact = isCompact(context, mgr, id)
            val rv = RemoteViews(context.packageName, R.layout.widget)

            val svc = Intent(context, WidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            rv.setRemoteAdapter(R.id.list, svc)
            rv.setEmptyView(R.id.list, R.id.empty)

            // В компактном виде всегда «сегодня», без вкладок и кнопки «+»
            val day = if (compact) 0 else Store.getDay(context)
            val selectedColor = 0xFFFFFFFF.toInt()
            val idleColor = 0xFF9E9E9E.toInt()
            rv.setTextColor(R.id.tab_today, if (day == 0) selectedColor else idleColor)
            rv.setTextColor(R.id.tab_tomorrow, if (day == 1) selectedColor else idleColor)
            rv.setInt(R.id.tab_today, "setBackgroundResource", if (day == 0) R.drawable.tab_selected else 0)
            rv.setInt(R.id.tab_tomorrow, "setBackgroundResource", if (day == 1) R.drawable.tab_selected else 0)

            val vis = if (compact) View.GONE else View.VISIBLE
            rv.setViewVisibility(R.id.tab_today, vis)
            rv.setViewVisibility(R.id.tab_tomorrow, vis)
            rv.setViewVisibility(R.id.btn_add, vis)

            val pad = ((if (compact) 8 else 12) * context.resources.displayMetrics.density).toInt()
            rv.setViewPadding(R.id.root, pad, pad, pad, pad)

            rv.setTextViewText(
                R.id.empty,
                if (compact) "Уроков больше нет" else "Уроков нет.\nНажмите «+», чтобы добавить"
            )

            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, day) }
            val dateText = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(cal.time)
            rv.setTextViewText(R.id.date, if (compact) "Дальше · $dateText" else dateText)

            rv.setOnClickPendingIntent(R.id.tab_today, broadcast(context, ACTION_TODAY, 1))
            rv.setOnClickPendingIntent(R.id.tab_tomorrow, broadcast(context, ACTION_TOMORROW, 2))

            val open = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), FLAGS)
            rv.setOnClickPendingIntent(R.id.btn_add, open)
            rv.setOnClickPendingIntent(R.id.empty, open)
            rv.setOnClickPendingIntent(R.id.date, open)

            mgr.updateAppWidget(id, rv)
        }

        // Следующее обновление — в ближайшую границу урока/перемены или после полуночи
        private fun scheduleNext(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = Calendar.getInstance()
            val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

            val next = Store.lessonsFor(context, 0)
                .flatMap { listOf(it.startMin, it.endMin) }
                .filter { it > nowMin }
                .minOrNull()

            val c = Calendar.getInstance().apply { set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            if (next != null) {
                c.set(Calendar.HOUR_OF_DAY, next / 60)
                c.set(Calendar.MINUTE, next % 60)
            } else {
                c.add(Calendar.DAY_OF_YEAR, 1)
                c.set(Calendar.HOUR_OF_DAY, 0)
                c.set(Calendar.MINUTE, 1)
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC, c.timeInMillis, broadcast(context, ACTION_TICK, 3))
        }
    }
}
