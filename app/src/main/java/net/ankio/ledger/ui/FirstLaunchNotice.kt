package net.ankio.ledger.ui

import android.content.Context

/** Initialize before startup creates the ledger, so existing installations skip the notice. */
internal object FirstLaunchNotice {
    private fun preferences(context:Context)=context.getSharedPreferences("first_launch_notice",Context.MODE_PRIVATE)

    fun initialize(context:Context) {
        val preferences=preferences(context)
        if(!preferences.contains("pending")) {
            preferences.edit().putBoolean("pending",!context.getDatabasePath("ledger.db").exists()).apply()
        }
    }

    fun consume(context:Context):Boolean {
        val preferences=preferences(context)
        if(!preferences.getBoolean("pending",false))return false
        // Showing this explanation never grants consent; even closing it counts as the one display.
        preferences.edit().putBoolean("pending",false).apply()
        return true
    }
}
