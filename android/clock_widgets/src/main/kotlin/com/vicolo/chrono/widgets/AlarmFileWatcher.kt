package com.vicolo.chrono.widgets

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.FileObserver
import android.os.Handler
import android.os.Looper

/**
 * Redraws alarm widgets when Chrono saves its alarms. Android creates content
 * providers whenever the app's process starts, and only that process changes
 * the alarms, so this sees every change without touching Chrono's own code.
 * It provides no content.
 */
class AlarmFileWatcher : ContentProvider() {
    private var observer: FileObserver? = null

    override fun onCreate(): Boolean {
        val context = context ?: return false
        val directory = ChronoAlarms.directory(context)
        directory.mkdirs()
        val handler = Handler(Looper.getMainLooper())
        val refresh = Runnable {
            ChronoAlarms.load(context)?.let { ChronoAlarms.followEdits(context, it) }
            ClockWidgetProvider.updateAll(context, WidgetKind.ALARM)
        }
        @Suppress("DEPRECATION")
        observer = object : FileObserver(directory.path, CLOSE_WRITE or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path != ChronoAlarms.FILE_NAME) return
                // Chrono often saves several times in a row.
                handler.removeCallbacks(refresh)
                handler.postDelayed(refresh, 300)
            }
        }.also { it.startWatching() }
        return true
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
}
