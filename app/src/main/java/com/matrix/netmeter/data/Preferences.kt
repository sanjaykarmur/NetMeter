package com.matrix.netmeter.data

import android.content.Context
import androidx.core.content.edit
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.data.dataset.SortOrder

/** Small, local-only user preferences. */
class Preferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("netmeter_prefs", Context.MODE_PRIVATE)

    var archiveEnabled: Boolean
        get() = prefs.getBoolean(KEY_ARCHIVE, true)
        set(value) = prefs.edit { putBoolean(KEY_ARCHIVE, value) }

    fun sortOrder(tab: NetworkFilter): SortOrder =
        prefs.getString(KEY_SORT + tab.name, null)
            ?.let { name -> SortOrder.entries.firstOrNull { it.name == name } }
            ?: SortOrder.HIGHEST_FIRST

    fun setSortOrder(tab: NetworkFilter, order: SortOrder) =
        prefs.edit { putString(KEY_SORT + tab.name, order.name) }

    var includeIdleApps: Boolean
        get() = prefs.getBoolean(KEY_IDLE, false)
        set(value) = prefs.edit { putBoolean(KEY_IDLE, value) }

    private companion object {
        const val KEY_ARCHIVE = "archive_enabled"
        const val KEY_SORT = "sort_"
        const val KEY_IDLE = "include_idle_apps"
    }
}
