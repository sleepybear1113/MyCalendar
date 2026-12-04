package cn.sleepystar.mycalendar.widget

import android.content.Context
import androidx.core.content.edit

/** Keep the last successful image identity across process restarts, without retaining bitmaps. */
internal class WidgetRenderState(context: Context) {
    private val preferences = context.getSharedPreferences("widget_render_state", Context.MODE_PRIVATE)

    fun isUnchanged(id: Int, fingerprint: String): Boolean = preferences.getString(id.toString(), null) == fingerprint

    fun publishIfChanged(id: Int, fingerprint: String, force: Boolean = false, publish: () -> Unit): Boolean {
        if (!force && isUnchanged(id, fingerprint)) return false
        publish()
        preferences.edit { putString(id.toString(), fingerprint) }
        return true
    }

    fun invalidate(ids: IntArray) {
        if (ids.isNotEmpty()) preferences.edit { ids.forEach { remove(it.toString()) } }
    }

    fun retain(ids: Set<Int>) {
        val obsolete = preferences.all.keys.filter { it.toIntOrNull() !in ids }
        if (obsolete.isNotEmpty()) preferences.edit { obsolete.forEach { remove(it) } }
    }
}
