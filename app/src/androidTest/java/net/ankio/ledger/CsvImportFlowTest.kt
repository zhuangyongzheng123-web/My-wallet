package net.ankio.ledger

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.core.*
import net.ankio.ledger.data.*
import net.ankio.ledger.ui.MainActivity
import net.ankio.ledger.ui.MintDialog
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** A document result must show preview before writing, then confirm through the real native sheet. */
@RunWith(AndroidJUnit4::class)
class CsvImportFlowTest {
    private fun views(view:View):List<View> = listOf(view)+(if(view is ViewGroup)(0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList())
    private fun select(scenario:ActivityScenario<MainActivity>,uri:Uri):MintDialog {
        scenario.onActivity { activity -> MainActivity::class.java.getDeclaredMethod("onActivityResult",Int::class.javaPrimitiveType,Int::class.javaPrimitiveType,Intent::class.java)
            .apply { isAccessible=true }.invoke(activity,MainActivity.CSV_IMPORT_REQUEST,Activity.RESULT_OK,Intent().setData(uri)) }
        var preview:MintDialog?=null
        val deadline=SystemClock.elapsedRealtime()+10000
        while(preview==null && SystemClock.elapsedRealtime()<deadline) {
            scenario.onActivity { activity -> preview=MainActivity::class.java.getDeclaredField("csvPreviewSheet").apply { isAccessible=true }.get(activity) as MintDialog? }
            if(preview==null)SystemClock.sleep(30)
        }
        return requireNotNull(preview)
    }
    @Test fun chosenCsvWaitsForConfirmationAndRepeatedImportShowsDuplicateCount() {
        val app=ApplicationProvider.getApplicationContext<LedgerApp>()
        val at=System.currentTimeMillis()/1000*1000
        val original=LedgerRecord(capture=Capture(Source.MANUAL,"test","",at),
            bill=ParsedBill(9876,Direction.INCOME,"CSV流程验证","工资",at,null,true,"",true),state=RecordState.POSTED)
        val uri=app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,"zhiyu-import-test-${UUID.randomUUID()}.csv")
            put(MediaStore.MediaColumns.MIME_TYPE,"text/csv")
        })!!
        try {
            app.contentResolver.openOutputStream(uri)!!.use { LedgerCsvExport.write(listOf(original),LedgerCsvExport.Format.GENERAL,it) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web=WebUiProbe(scenario);web.ready()
                web.run("window.__importMessage='';window.__originalNotify=notify;notify=(message)=>{window.__importMessage=message;window.__originalNotify(message)}")
                val preview=select(scenario,uri)
                assertFalse(app.store.all().any { it.uid==original.uid })
                scenario.onActivity {
                    assertTrue(views(preview.content).filterIsInstance<TextView>().any { "可入账 1 笔" in it.text })
                    views(preview.content).filterIsInstance<Button>().single { it.text.toString()=="确认导入 1 笔" }.performClick()
                }
                web.await("window.__importMessage.startsWith('已导入 1 笔')")
                assertEquals(9876L,app.store.all().single { it.uid==original.uid }.bill.amountCents)
                val repeated=select(scenario,uri)
                scenario.onActivity {
                    assertTrue(views(repeated.content).filterIsInstance<TextView>().any { "重复 1 笔" in it.text })
                    assertFalse(views(repeated.content).filterIsInstance<Button>().any { it.text.startsWith("确认导入") })
                    repeated.dismiss()
                }
            }
        } finally {
            app.store.all().filter { it.uid==original.uid }.forEach { app.store.delete(it.id) };app.changed()
            app.contentResolver.delete(uri,null,null)
        }
    }

    @Test fun officialStatementShowsReviewAndSkippedReasonsBeforeAtomicConfirmation() {
        val app=ApplicationProvider.getApplicationContext<LedgerApp>()
        val prefix="ui-statement-${UUID.randomUUID()}"
        val header="交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注,"
        fun row(id:String,kind:String,product:String,direction:String,amount:String="10.00",status:String="交易成功")=
            "2026-12-01 12:00:00,$kind,导入界面测试商户,test@example.invalid,$product,$direction,$amount,余额,$status,$prefix-$id,merchant-$id,,,"
        val text=listOf("支付宝交易明细说明",header,row("posted","日用百货","普通商品","支出"),
            row("refund","退款","退款商品","不计收支","3.00","退款成功"),row("invest","投资理财","普通理财","收入"),
            row("pending","日用百货","状态待核对","支出",status="等待付款"),
            row("skip","账户存取","充值","不计收支"),row("invalid","日用百货","无效金额","支出","1.001")).joinToString("\r\n")
        val uri=app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,"$prefix.csv");put(MediaStore.MediaColumns.MIME_TYPE,"text/csv")
        })!!
        try {
            app.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray(java.nio.charset.Charset.forName("GB18030"))) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web=WebUiProbe(scenario);web.ready()
                val preview=select(scenario,uri)
                assertFalse(app.store.all().any { it.bill.transactionId?.startsWith(prefix)==true })
                scenario.onActivity {
                    val labels=views(preview.content).filterIsInstance<TextView>().map { it.text.toString() }
                    assertTrue(labels.any { "共 6 笔 · 可入账 3 笔" in it })
                    assertTrue(labels.any { "待确认 1 笔" in it && "跳过 1 笔" in it && "无效 1 笔" in it })
                    views(preview.content).filterIsInstance<Button>().single { it.text.startsWith("查看处理明细") }.performClick()
                    val windows=android.view.inspector.WindowInspector.getGlobalWindowViews().flatMap(::views)
                    val detailLabels=windows.filterIsInstance<TextView>().map { it.text.toString() }
                    assertTrue(detailLabels.any { "等待付款" in it })
                    assertTrue(detailLabels.any { "跳过：" in it && "不计收支" in it })
                    windows.filterIsInstance<Button>().single { it.text.toString()=="返回预览" }.performClick()
                }
                val bitmap=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                java.io.File(app.cacheDir,"statement-import-preview.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                scenario.onActivity { views(preview.content).filterIsInstance<Button>().single { it.text.startsWith("确认导入 4 笔") }.performClick() }
                val deadline=SystemClock.elapsedRealtime()+10000
                while(app.store.all().count { it.bill.transactionId?.startsWith(prefix)==true }<4 && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(30)
                val imported=app.store.all().filter { it.bill.transactionId?.startsWith(prefix)==true }
                assertEquals(4,imported.size);assertEquals(1,imported.count { it.state==RecordState.REVIEW })
                assertEquals(3,imported.count { it.state==RecordState.POSTED })
                val refund=imported.single { it.bill.transactionId=="$prefix-refund" }
                assertEquals(Direction.INCOME,refund.bill.direction);assertEquals(300L,refund.bill.amountCents)
            }
        } finally {
            app.store.all().filter { it.bill.transactionId?.startsWith(prefix)==true }.forEach { app.store.delete(it.id) };app.changed()
            app.contentResolver.delete(uri,null,null)
        }
    }
}
