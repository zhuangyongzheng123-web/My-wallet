package net.ankio.ledger.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import net.ankio.ledger.core.BankMessages
import net.ankio.ledger.core.Capture
import net.ankio.ledger.core.Source
import net.ankio.ledger.ledger

class BankSmsReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action!=Telephony.Sms.Intents.SMS_RECEIVED_ACTION)return
        val app=context.ledger
        if(!app.bankCapture.enabled(Source.SMS) || !app.bankCapture.permitted(Source.SMS))return
        val messages=runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()?:return
        if(messages.size !in 1..32)return
        val generation=app.bankCapture.generation
        val receivedAt=System.currentTimeMillis()
        // Multipart PDUs belong to one transaction; do not parse each fragment as a separate SMS.
        val captures=messages.groupBy { it.displayOriginatingAddress.orEmpty() to it.timestampMillis }.mapNotNull { (identity,parts)->
            val bank=BankMessages.senderBank(identity.first)?:return@mapNotNull null
            if(!app.bankCapture.allowed(Source.SMS,bank.id))return@mapNotNull null
            val body=parts.joinToString("") { it.messageBody.orEmpty() }
            if(body.length !in 1..8192)return@mapNotNull null
            Capture(Source.SMS,identity.first,body,receivedAt) to
                BankCaptureProcessor.fingerprint("sms",identity.first,identity.second.toString(),body)
        }
        if(captures.isEmpty())return
        val pending=goAsync()
        app.scope.launch {
            try {
                withTimeout(8_000) {
                    app.taskRecovery.await()
                    captures.forEach { (capture,key)->BankCaptureProcessor.accept(app,capture,key,generation) }
                }
            } catch(_:Exception) {
                app.bankCapture.status("短信处理未完成，请检查首页账单后补录");app.changed()
            } finally { pending.finish() }
        }
    }
}
