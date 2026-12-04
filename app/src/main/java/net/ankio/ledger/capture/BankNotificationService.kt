package net.ankio.ledger.capture

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.launch
import net.ankio.ledger.core.BankMessages
import net.ankio.ledger.core.Capture
import net.ankio.ledger.core.Source
import net.ankio.ledger.ledger

class BankNotificationService:NotificationListenerService() {
    override fun onListenerConnected() { connected=true;ledger.changed() }
    override fun onListenerDisconnected() {
        connected=false;ledger.changed()
        if(ledger.bankCapture.enabled(Source.NOTIFICATION))runCatching { requestRebind(ComponentName(this,BankNotificationService::class.java)) }
    }
    override fun onDestroy() { connected=false;super.onDestroy() }
    override fun onNotificationPosted(sbn:StatusBarNotification) {
        val bank=BankMessages.packageBank(sbn.packageName)?:return
        if(!ledger.bankCapture.allowed(Source.NOTIFICATION,bank.id))return
        // Parse child notifications; a summary can replay every older transaction in a group.
        if(sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY!=0) {
            runCatching { activeNotifications }.getOrNull().orEmpty().filter {
                it.packageName==sbn.packageName && it.groupKey==sbn.groupKey &&
                    it.notification.flags and Notification.FLAG_GROUP_SUMMARY==0 &&
                    kotlin.math.abs(sbn.postTime-it.postTime)<=30_000
            }.take(16).forEach(::accept)
        } else accept(sbn)
    }
    private fun accept(sbn:StatusBarNotification) {
        val text=runCatching {
            val extras=sbn.notification.extras
            val title=extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body=extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf(String::isNotBlank)
                ?:extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n")
                ?:extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            "$title\n$body".trim()
        }.getOrNull()?:return
        if(text.length !in 1..8192)return
        val app=ledger
        val generation=app.bankCapture.generation
        val arrivedAt=System.currentTimeMillis()
        val eventTime=sbn.notification.`when`.takeIf { it>0 && it<=sbn.postTime+60_000 }?:sbn.postTime
        // Do not book a stale child revived by a summary or system reconnect.
        if(eventTime<arrivedAt-10*60_000 || eventTime>arrivedAt+60_000)return
        val capture=Capture(Source.NOTIFICATION,sbn.packageName,text,eventTime)
        val key=BankCaptureProcessor.fingerprint("notification",sbn.packageName,sbn.key,eventTime.toString(),text)
        app.scope.launch {
            try { app.taskRecovery.await();BankCaptureProcessor.accept(app,capture,key,generation) }
            catch(_:Exception) { app.bankCapture.status("通知处理未完成，请检查首页账单后补录");app.changed() }
        }
    }
    companion object { @Volatile var connected=false;private set }
}
