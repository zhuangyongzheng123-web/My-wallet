package net.ankio.ledger

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import net.ankio.ledger.capture.CaptureProcessor
import net.ankio.ledger.capture.PaymentVisits
import net.ankio.ledger.core.*
import net.ankio.ledger.data.*
import net.ankio.ledger.ocr.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WechatIncomingTransferTest {
    private val app get()=ApplicationProvider.getApplicationContext<LedgerApp>()
    private val now=LocalDateTime.of(2026,11,20,13,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val receipt=listOf("你已收款，资金已存入零钱","￥0.10","零钱余额","转账时间","2026年11月20日 12:30:01",
        "收款时间","2026年11月20日 12:31:02","零钱通 七日年化0.84%","账单详情").joinToString("\n")
    private val detail=listOf("全部账单","转账-来自合成亲友","+0.10","当前状态","已存入零钱","转账说明","微信转账",
        "转账时间","2026年11月20日 12:30:01","收款时间","2026年11月20日 12:31:02",
        "转账单号","1000050001202611200012345678901","账单服务").joinToString("\n")
    private fun parse(text:String)=requireNotNull(LocalOcrBillParser.parse(text.lines().map(::LocalOcrLine),1080,2400,now,origin=PaymentApps.WECHAT))

    @Test fun receiptReopenAndDetailCreditTheWechatAccountOnce() {
        val name="incoming-${UUID.randomUUID()}.db"
        val store=LedgerStore(app,name)
        try {
            val account=store.saveAccount(LedgerAccount(name="合成零钱",amountCents=1000))
            store.setChannelDefaultAccount("wechat",account.uid)
            val captured=Capture(Source.OCR,PaymentApps.WECHAT,receipt,now)
            val first=(store.ingest(captured,parse(receipt),eventKey="synthetic-first") as IngestResult.Saved).record
            assertEquals(1010L,store.getAccount(account.id)!!.amountCents)
            assertEquals(IngestResult.DuplicateSkipped,store.ingest(captured,parse(receipt),eventKey="synthetic-after-reboot"))
            val enriched=store.ingest(captured.copy(text=detail),parse(detail)) as IngestResult.Saved
            assertEquals(first.id,enriched.record.id)
            assertEquals("合成亲友",enriched.record.bill.merchant)
            assertEquals(parse(detail).transactionId,enriched.record.bill.transactionId)
            assertEquals(1,store.all().size);assertEquals(1010L,store.getAccount(account.id)!!.amountCents)
            val another=receipt.replace("12:31:02","12:31:03").replace("12:30:01","12:30:02")
            store.ingest(captured.copy(text=another),parse(another),eventKey="synthetic-second")
            assertEquals(2,store.all().size);assertEquals(1020L,store.getAccount(account.id)!!.amountCents)
        } finally { store.close();app.deleteDatabase(name) }
    }

    @Test fun detailEnrichmentPreservesAnEditedName() {
        val name="incoming-edit-${UUID.randomUUID()}.db";val store=LedgerStore(app,name)
        try {
            val first=(store.ingest(Capture(Source.OCR,PaymentApps.WECHAT,receipt,now),parse(receipt)) as IngestResult.Saved).record
            store.saveEdited(first.copy(bill=first.bill.copy(merchant="我写的名称")))
            store.ingest(Capture(Source.IMAGE,PaymentApps.WECHAT,detail,now),parse(detail))
            assertEquals(1,store.all().size);assertEquals("我写的名称",store.get(first.id)!!.bill.merchant)
            assertEquals(parse(detail).transactionId,store.get(first.id)!!.bill.transactionId)
        } finally {store.close();app.deleteDatabase(name)}
    }

    @Test fun distinctIdsRemainSeparateAndAmbiguousReceiptNeverCreditsAgain() {
        val name="incoming-ambiguous-${UUID.randomUUID()}.db";val store=LedgerStore(app,name)
        try {
            val account=store.saveAccount(LedgerAccount(name="合成测试账户",amountCents=1000))
            store.ingest(Capture(Source.IMAGE,PaymentApps.WECHAT,detail,now),parse(detail))
            val other=detail.replace("1000050001202611200012345678901","1000050001202611200012345678902")
            store.ingest(Capture(Source.IMAGE,PaymentApps.WECHAT,other,now),parse(other))
            assertEquals(2,store.all().size);assertEquals(1020L,store.getAccount(account.id)!!.amountCents)
            assertTrue(store.ingest(Capture(Source.OCR,PaymentApps.WECHAT,receipt,now),parse(receipt)) is IngestResult.Skipped)
            assertEquals(2,store.all().size);assertEquals(1020L,store.getAccount(account.id)!!.amountCents)
        } finally {store.close();app.deleteDatabase(name)}
    }

    @Test fun incomingVisitsAndDirectionSurviveRecreation() {
        val name="incoming-visits-${UUID.randomUUID()}"
        val taskName="$name.db";var tasks=RecognitionTasks(app,taskName)
        try {
            val page=PaymentPage(PaymentApps.WECHAT,7,"com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI",receipt.lines())
            val first=PaymentVisits(app,name).detect(page)!!
            val visits=PaymentVisits(app,name)
            visits.detect(PaymentPage(PaymentApps.WECHAT,8,"com.tencent.mm.ui.LauncherUI",emptyList()))
            assertEquals(first.eventIdentity,visits.detect(page.copy(windowId=9))!!.eventIdentity)
            val id=tasks.create(Source.OCR,"payment_auto:${PaymentApps.WECHAT}")
            assertEquals(Direction.EXPENSE,tasks.paymentDirection(id))
            tasks.diagnose(id,"capture_context","payment_success_result:${System.currentTimeMillis()}")
            tasks.diagnose(id,"payment_direction","INCOME")
            tasks.close();tasks=RecognitionTasks(app,taskName)
            assertEquals(Direction.INCOME,tasks.paymentDirection(id))
            val manual=tasks.create(Source.OCR,PaymentApps.WECHAT)
            tasks.diagnose(manual,"payment_direction","INCOME")
            assertEquals(Direction.EXPENSE,tasks.paymentDirection(manual))
        } finally {tasks.close();app.deleteDatabase(taskName);app.deleteSharedPreferences(name)}
    }

    @Test fun nativeIncomingAuthorizationCannotRecordAnOcrExpense()=runBlocking {
        val id=app.tasks.create(Source.OCR,"payment_auto:${PaymentApps.WECHAT}")
        app.tasks.diagnose(id,"capture_context","payment_success_result:${System.currentTimeMillis()}")
        app.tasks.diagnose(id,"payment_direction","INCOME")
        val before=app.store.all().map { it.uid }.toSet()
        try {
            val client=OcrClient(app,RecognitionBackend { _,_,_,_,expenseOnly,_ ->
                assertFalse(expenseOnly)
                RecognitionResult("支付成功",parse(receipt).copy(direction=Direction.EXPENSE))
            })
            val result=CaptureProcessor(app,client).processPrepared(byteArrayOf(1),Source.OCR,PaymentApps.WECHAT,id) { true }
            assertTrue(result is IngestResult.Skipped)
            assertEquals(before,app.store.all().map { it.uid }.toSet())
        } finally {app.tasks.delete(id)}
    }

    @Test fun nativeAuthorizedIncomeUsesTheSharedPersistencePipeline()=runBlocking {
        val text=receipt.replace("0.10","93.57")
        val before=app.store.all().map { it.id }.toSet()
        val id=app.tasks.create(Source.OCR,"payment_auto:${PaymentApps.WECHAT}")
        app.tasks.diagnose(id,"capture_context","payment_success_result:${System.currentTimeMillis()}")
        app.tasks.diagnose(id,"payment_direction","INCOME")
        try {
            val client=OcrClient(app,RecognitionBackend { _,_,_,liveAt,expenseOnly,origin ->
                assertFalse(expenseOnly);assertNotNull(liveAt);assertEquals(PaymentApps.WECHAT,origin)
                RecognitionResult(text,parse(text))
            })
            val result=CaptureProcessor(app,client).processPrepared(byteArrayOf(1),Source.OCR,PaymentApps.WECHAT,id) { true }
            assertTrue(result is IngestResult.Saved)
            val record=(result as IngestResult.Saved).record
            assertEquals(Direction.INCOME,record.bill.direction);assertEquals(9357L,record.bill.amountCents)
            assertEquals(RecordState.POSTED,record.state);assertEquals("SUCCEEDED",app.tasks.status(id))
        } finally {
            app.store.all().filter { it.id !in before }.forEach { app.store.delete(it.id) }
            app.tasks.delete(id);app.recognitionSession.invalidate()
        }
    }

    /** Optional private fixtures stay outside the repository and are never logged. */
    @Test fun privateThreeScreenSequencePassesBundledOcr()=runBlocking {
        val directory=InstrumentationRegistry.getArguments().getString("incomingFixtures")
        assumeTrue(directory!=null)
        val client=LocalRecognitionClient(app)
        val results=(1..3).map { index ->
            val bitmap=requireNotNull(BitmapFactory.decodeFile(File(directory!!,"$index.jpg").path))
            val image=try { app.recognizer.prepareScreenshot(bitmap) } finally { bitmap.recycle() }
            client.recognizePrepared(image,receivedAt=LocalDateTime.of(2026,12,4,0,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),origin=PaymentApps.WECHAT)
        }
        assertNull("Waiting receipt must be skipped",results[0].bill)
        for(index in 1..2) {
            assertEquals("Image ${index+1}: direction",Direction.INCOME,results[index].bill?.direction)
            assertEquals("Image ${index+1}: amount",10L,results[index].bill?.amountCents)
            assertTrue("Image ${index+1}: reliable",results[index].bill?.reliable==true)
            assertTrue("Image ${index+1}: time",results[index].bill?.timeExplicit==true)
        }
        assertEquals("微信收入",results[1].bill?.merchant)
        assertEquals(results[1].bill?.occurredAt,results[2].bill?.occurredAt)
        assertFalse(results[2].bill?.transactionId.isNullOrBlank())
        assertFalse(results[2].bill?.merchant.isNullOrBlank())
        assertNotNull(WechatIncomingTransfer.identity(results[1].rawText,10))
        assertEquals(WechatIncomingTransfer.identity(results[1].rawText,10),WechatIncomingTransfer.identity(results[2].rawText,10))
        val name="private-incoming-${UUID.randomUUID()}.db";val store=LedgerStore(app,name)
        try {
            val account=store.saveAccount(LedgerAccount(name="合成测试账户",amountCents=1000))
            val first=(store.ingest(Capture(Source.IMAGE,"import",results[1].rawText),results[1].bill!!) as IngestResult.Saved).record
            store.ingest(Capture(Source.IMAGE,"import",results[2].rawText),results[2].bill!!)
            store.ingest(Capture(Source.OCR,PaymentApps.WECHAT,results[1].rawText),results[1].bill!!,eventKey="synthetic-reopen")
            assertEquals(1,store.all().size)
            assertEquals(1010L,store.getAccount(account.id)!!.amountCents)
            assertEquals(results[2].bill?.transactionId,store.get(first.id)!!.bill.transactionId)
            assertEquals(results[2].bill?.merchant,store.get(first.id)!!.bill.merchant)
        } finally {store.close();app.deleteDatabase(name)}
    }
}
