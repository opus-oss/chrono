package com.vicolo.chrono.widgets

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import io.flutter.FlutterInjector
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.dart.DartExecutor.DartEntrypoint
import io.flutter.plugin.common.MethodChannel

/**
 * Handles taps on an alarm widget's switch. Chrono's own Dart code changes the
 * alarm (lib/home_widgets/alarm_switch.dart), so it is scheduled and saved the
 * same way as from the app.
 */
class AlarmSwitch : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = intent.getLongExtra(ALARM, 0)
        val enable = intent.getBooleanExtra(ENABLE, false)
        val pending = goAsync()
        var finished = false
        val finish = {
            if (!finished) {
                finished = true
                pending.finish()
            }
        }
        // Android only waits ten seconds for a receiver.
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 9_000)
        waiting += Request(alarm, enable, finish)
        // Shows the new state at once, before Chrono has saved it.
        ClockWidgetProvider.updateAll(context, WidgetKind.ALARM)
        if (waiting.size == 1) runNext(context.applicationContext)
    }

    private class Request(val alarm: Long, val enable: Boolean, val finish: () -> Unit)

    companion object {
        private const val ALARM = "alarm"
        private const val ENABLE = "enable"

        /** One at a time, since each rewrites the whole alarm list. Main thread only. */
        private val waiting = ArrayDeque<Request>()

        /** The state an alarm is being switched to, or null if it is not being switched. */
        fun target(alarm: Long): Boolean? = waiting.lastOrNull { it.alarm == alarm }?.enable

        fun intent(context: Context, widgetId: Int, alarm: ChronoAlarm): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                widgetId,
                Intent(context, AlarmSwitch::class.java)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(ALARM, alarm.id)
                    .putExtra(ENABLE, !alarm.enabled),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun runNext(context: Context) {
            val request = waiting.firstOrNull() ?: return
            val loader = FlutterInjector.instance().flutterLoader()
            loader.startInitialization(context)
            loader.ensureInitializationComplete(context, null)
            val engine = FlutterEngine(context)
            MethodChannel(engine.dartExecutor.binaryMessenger, "com.vicolo.chrono/alarm_switch")
                .setMethodCallHandler { _, result ->
                    result.success(null)
                    // Not from inside the engine's own callback.
                    Handler(Looper.getMainLooper()).post {
                        engine.destroy()
                        waiting.removeFirst()
                        if (waiting.isEmpty()) ClockWidgetProvider.updateAll(context, WidgetKind.ALARM)
                        request.finish()
                        runNext(context)
                    }
                }
            engine.dartExecutor.executeDartEntrypoint(
                DartEntrypoint(
                    loader.findAppBundlePath(),
                    "package:clock_app/home_widgets/alarm_switch.dart",
                    "setAlarmFromWidget",
                ),
                listOf(request.alarm.toString(), request.enable.toString()),
            )
        }
    }
}
