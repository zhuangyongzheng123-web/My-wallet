package net.ankio.ledger.capture

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import net.ankio.ledger.core.BankMessages
import net.ankio.ledger.core.Source
import org.json.JSONArray
import org.json.JSONObject

/** Separate opt-in consent; restoring a ledger backup never grants message access. */
class BankCaptureSettings(private val context:Context) {
    private val preferences=context.getSharedPreferences("bank_capture",Context.MODE_PRIVATE)
    @Volatile var generation:Long=0L;private set
    fun enabled(source:Source):Boolean=key(source)?.let { preferences.getBoolean(it,false) }?:false
    fun permitted(source:Source):Boolean=when(source) {
        Source.SMS->context.checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED
        Source.NOTIFICATION->context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context,BankNotificationService::class.java))
        else->false
    }
    fun selected():Set<String> = preferences.getStringSet("banks",setOf("icbc","abc","boc","ccb","bocom","psbc","cmb"))
        .orEmpty().intersect(BankMessages.banks.map { it.id }.toSet())
    @Synchronized fun setEnabled(source:Source,enabled:Boolean) {
        val key=requireNotNull(key(source))
        generation++
        preferences.edit().putBoolean(key,enabled).apply()
    }
    @Synchronized fun select(id:String,enabled:Boolean) {
        require(BankMessages.banks.any { it.id==id }) { "不支持的银行" }
        val selected=selected().toMutableSet()
        if(enabled)selected.add(id) else selected.remove(id)
        generation++;preferences.edit().putStringSet("banks",selected).apply()
    }
    fun allowed(source:Source,bankId:String)=enabled(source) && permitted(source) && bankId in selected()
    fun status(message:String) { preferences.edit().putString("last_status",message).apply() }
    fun snapshot():JSONObject=JSONObject().apply {
        for(source in listOf(Source.NOTIFICATION,Source.SMS))put(requireNotNull(key(source)),JSONObject()
            .put("enabled",enabled(source)).put("permitted",permitted(source)))
        put("connected",BankNotificationService.connected)
        put("banks",JSONArray().apply { val selected=selected();BankMessages.banks.forEach {
            put(JSONObject().put("id",it.id).put("name",it.name).put("selected",it.id in selected))
        } })
        put("lastStatus",preferences.getString("last_status",""))
    }
    private fun key(source:Source)=when(source) { Source.SMS->"sms";Source.NOTIFICATION->"notification";else->null }
}
