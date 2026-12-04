package net.ankio.ledger.capture

import net.ankio.ledger.LedgerApp
import net.ankio.ledger.core.BankMessages
import net.ankio.ledger.core.Capture
import net.ankio.ledger.core.RecordState
import net.ankio.ledger.data.IngestResult
import java.security.MessageDigest

internal object BankCaptureProcessor {
    fun fingerprint(vararg parts:String):String {
        val digest=MessageDigest.getInstance("SHA-256")
        parts.forEach { val bytes=it.toByteArray(Charsets.UTF_8);digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array());digest.update(bytes) }
        return "bank:"+digest.digest().joinToString("") { "%02x".format(it) }
    }
    fun accept(app:LedgerApp,capture:Capture,eventKey:String,generation:Long) {
        val settings=app.bankCapture
        val bank=BankMessages.bank(capture)?:return
        if(settings.generation!=generation || !settings.allowed(capture.source,bank.id))return
        val parsed=BankMessages.parse(capture)?:return
        synchronized(settings) {
            if(settings.generation!=generation || !settings.allowed(capture.source,bank.id))return
            val result=app.store.ingest(capture,parsed.bill,eventKey=eventKey)
            if(result is IngestResult.Saved) {
                settings.status("${bank.name} · "+if(result.record.state==RecordState.POSTED)"已记账" else "待确认，请到首页核对")
                app.changed()
            }
        }
    }
}
