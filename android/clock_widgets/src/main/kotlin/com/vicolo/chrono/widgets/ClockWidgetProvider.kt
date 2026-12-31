package com.vicolo.chrono.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle

open class ClockWidgetProvider(private val kind: WidgetKind) : AppWidgetProvider() {
    constructor() : this(WidgetKind.CLOCK)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_LOCALE_CHANGED -> updateAll(context, kind)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        widgetIds.forEach { update(context, manager, it, kind) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        newOptions: Bundle,
    ) = update(context, manager, widgetId, kind)

    override fun onDeleted(context: Context, widgetIds: IntArray) {
        widgetIds.forEach { ClockWidgetConfig.delete(context, it) }
    }

    companion object {
        fun ids(context: Context, kind: WidgetKind): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, kind.provider))

        fun updateAll(context: Context, kind: WidgetKind) {
            val manager = AppWidgetManager.getInstance(context)
            ids(context, kind).forEach { update(context, manager, it, kind) }
        }

        fun update(context: Context, manager: AppWidgetManager, widgetId: Int, kind: WidgetKind) {
            val config = ClockWidgetConfig.load(context, widgetId)
            val alarm = if (kind == WidgetKind.ALARM) {
                // While Chrono is writing the file, keep what the widget shows. Another update follows.
                val alarms = ChronoAlarms.load(context) ?: return
                alarms.find { it.id == config.alarmId }?.let { saved ->
                    val target = AlarmSwitch.target(saved.id) ?: saved.enabled
                    if (target == saved.enabled) saved else saved.switched(target)
                } ?: AlarmSwitch.adding()?.takeIf { config.alarmId == ChronoAlarms.NEW_ALARM }
            } else {
                null
            }
            val intent = if (kind == WidgetKind.ALARM && alarm == null && config.alarmId != ChronoAlarms.NEW_ALARM) {
                Intent(context, ClockWidgetConfigActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                context.packageManager.getLaunchIntentForPackage(context.packageName)
            }
            val open = intent?.let {
                PendingIntent.getActivity(
                    context,
                    widgetId,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val onSwitch = alarm?.takeIf { it.id != ChronoAlarms.NEW_ALARM }?.let { AlarmSwitch.intent(context, widgetId, it) }
            val options = manager.getAppWidgetOptions(widgetId)
            manager.updateAppWidget(widgetId, ClockWidgetRenderer.render(context, kind, config, options, alarm, open, onSwitch))
        }
    }
}

class DualClockWidgetProvider : ClockWidgetProvider(WidgetKind.DUAL)

class AlarmWidgetProvider : ClockWidgetProvider(WidgetKind.ALARM)
