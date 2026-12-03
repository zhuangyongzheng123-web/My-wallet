package net.ankio.ledger.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import org.json.JSONObject

/** Own app task policy and UI return state; launcher/service components stay enabled. */
internal class RecentTaskVisibility(context: Context) {
    private val preferences = context.getSharedPreferences("recent_task_visibility", Context.MODE_PRIVATE)
    fun hidden(): Boolean = preferences.getBoolean("hidden", false)

    fun saveReturnState(state: JSONObject) {
        check(preferences.edit().putString("returnState", state.toString()).commit()) { "界面状态保存失败" }
    }

    fun returnState(): JSONObject? = if (hidden()) preferences.getString("returnState", null)
        ?.let { runCatching { JSONObject(it) }.getOrNull() } else null

    fun clearReturnState() { preferences.edit().remove("returnState").apply() }

    fun apply(activity: Activity, hidden: Boolean = hidden()) {
        val tasks = activity.getSystemService(ActivityManager::class.java).appTasks
        check(tasks.any { it.taskInfo.taskId == activity.taskId }) { "当前任务暂不可用，请重试" }
        tasks.forEach { it.setExcludeFromRecents(hidden) }
    }

    fun setHidden(activity: Activity, hidden: Boolean) {
        val previous = hidden()
        try {
            apply(activity, hidden)
            check(preferences.edit().putBoolean("hidden", hidden).commit()) { "设置保存失败，请重试" }
        } catch (error: Exception) {
            // Restore the saved policy if only some of the platform calls succeeded.
            preferences.edit().putBoolean("hidden", previous).commit()
            runCatching { apply(activity, previous) }
            throw error
        }
    }
}
