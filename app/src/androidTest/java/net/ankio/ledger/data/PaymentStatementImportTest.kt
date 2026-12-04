package net.ankio.ledger.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.core.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class PaymentStatementImportTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val names=mutableListOf<Pair<String,LedgerStore>>()
    private fun store():LedgerStore {
        val name="statement-${UUID.randomUUID()}.db"
        return LedgerStore(context,name).also { names.add(name to it) }
    }
    @After fun close() { names.forEach { (name,store) -> store.all().forEach { store.delete(it.id) };store.close();context.deleteDatabase(name) } }
    private val header="交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注,"
    private fun row(id:String="test-order-1234",amount:String="10.00",status:String="交易成功",kind:String="日用百货",direction:String="支出",product:String="测试商品")=
        "2026-12-01 12:00:00,$kind,测试商户,test@example.invalid,$product,$direction,$amount,余额,$status,$id\t,merchant-1234\t,,"
    private fun document(vararg rows:String)=LedgerCsvImport.read(("账单说明\r\n$header\r\n"+rows.joinToString("\r\n")+"\r\n").toByteArray(Charset.forName("GB18030")).inputStream())

    @Test fun officialImportPostsInvestmentsWithoutChangingBalancesAndReimportIsIdempotent() {
        val target=store()
        val account=target.saveAccount(LedgerAccount(name="导入前余额",amountCents=123456,kind="alipay"))
        target.setDefaultAccount(account.uid);target.setChannelDefaultAccount("alipay",account.uid)
        val document=document(row(),row(id="test-yield-1234",kind="投资理财",direction="收入",product="其他理财"),
            row(id="test-withdraw-1234",kind="账户存取",direction="不计收支"))
        val balances=target.accounts()
        val preview=LedgerCsvImport.preview(target,document)
        assertEquals(3,preview.total);assertEquals(2,preview.ready);assertEquals(0,preview.review);assertEquals(1,preview.skipped.size)
        assertTrue(target.all().isEmpty())
        assertEquals(2,LedgerCsvImport.apply(target,document).imported)
        assertEquals(2,target.all().count { it.state==RecordState.POSTED })
        assertTrue(target.pending().isEmpty());assertEquals(balances,target.accounts())
        assertEquals(2,LedgerCsvImport.preview(target,document).duplicates)
        assertEquals(0,LedgerCsvImport.apply(target,document).imported)
    }

    @Test fun nativeRecognitionAndStatementSharePlatformOrderIdentity() {
        val target=store();val source=document(row()).records.single()
        target.merge(listOf(source.copy(uid=UUID.randomUUID().toString(),capture=source.capture.copy(source=Source.OCR),identities=emptyList(),note="手动修改的备注")))
        assertEquals(1,LedgerCsvImport.preview(target,document(row())).duplicates)
        assertEquals(0,LedgerCsvImport.apply(target,document(row())).imported)
        assertEquals("手动修改的备注",target.all().single().note)
    }

    @Test fun changedAmountAndRefundAreConflictsRatherThanSecondExpenseOrSilentOverwrite() {
        val target=store();LedgerCsvImport.apply(target,document(row()))
        val changed=document(row(amount="8.00"))
        assertEquals(1,LedgerCsvImport.preview(target,changed).conflicts.size)
        val refund=document(row(),row(id="refund-test-order-1234-01",amount="3.00",kind="退款",direction="不计收支",status="退款成功"))
        val preview=LedgerCsvImport.preview(target,refund)
        assertEquals(0,preview.ready);assertEquals(1,preview.conflicts.size)
        assertEquals(0,LedgerCsvImport.apply(target,refund).imported)
        assertEquals(1000L,target.all().single().bill.amountCents)
    }

    @Test fun confirmationRechecksConcurrentRecognitionAndRollsBackWholeBatchOnFailure() {
        val target=store();val input=document(row())
        assertEquals(1,LedgerCsvImport.preview(target,input).ready)
        target.merge(listOf(input.records.single().copy(uid=UUID.randomUUID().toString())))
        assertEquals(0,LedgerCsvImport.apply(target,input).imported)
        val batch=document(row(id="new-order-1234"),row(id="abort-order-1234",product="触发失败"))
        target.writableDatabase.execSQL("CREATE TRIGGER statement_abort BEFORE INSERT ON records WHEN NEW.note LIKE '%触发失败%' BEGIN SELECT RAISE(ABORT,'synthetic'); END")
        try { LedgerCsvImport.apply(target,batch);fail("partial batch committed") } catch(_:Exception) { }
        assertEquals(1,target.all().size)
    }

    @Test fun independentRefundPostsIncomeSurvivesBackupAndReimportDoesNotDuplicate() {
        val target=store()
        val input=document(row(id="orphan-refund-1234",amount="3.00",kind="退款",direction="不计收支",status="退款成功"))
        assertEquals(0,LedgerCsvImport.apply(target,input).review)
        val posted=target.all().single()
        assertEquals(RecordState.POSTED,posted.state);assertEquals(300L,posted.bill.amountCents)
        assertEquals(Direction.INCOME,posted.bill.direction);assertNull(posted.bill.refund)
        assertTrue(posted.note.contains("退款金额"));assertTrue(target.pending().isEmpty())
        assertEquals(1,LedgerCsvImport.preview(target,input).duplicates)
        assertEquals(0,LedgerCsvImport.apply(target,input).imported)
        val backup=LedgerBackup.encode(target,net.ankio.ledger.capture.ChannelSettings(context))
        val decoded=LedgerBackup.decode(backup.byteInputStream())
        val restored=store();assertEquals(1,restored.merge(decoded.records))
        assertEquals(posted.bill,restored.all().single().bill)
        assertEquals(posted.identities,restored.all().single().identities)
        assertEquals(RecordState.POSTED,restored.all().single().state)
    }

    @Test fun xlsxParserRunsOnAndroidAndFullRefundImportsAsZeroNetExpense() {
        val header=listOf("交易时间","交易类型","交易对方","商品","收/支","金额(元)","支付方式","当前状态","交易单号","商户单号","备注")
        val row=listOf("46357.5","商户消费","测试商户","测试商品","支出","10.00","零钱","已全额退款","wechat-test-1234","merchant-1234","/")
        val xml=(listOf(header,row)).mapIndexed { r,cells -> "<row r=\"${r+1}\">"+cells.mapIndexed { c,v ->
            "<c r=\"${('A'.code+c).toChar()}${r+1}\" t=\"inlineStr\"><is><t>$v</t></is></c>"
        }.joinToString("")+"</row>" }.joinToString("")
        val parts=mapOf(
            "xl/workbook.xml" to "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet r:id=\"r1\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels" to "<Relationships><Relationship Id=\"r1\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
            "xl/worksheets/sheet1.xml" to "<worksheet><sheetData>$xml</sheetData></worksheet>")
        val bytes=ByteArrayOutputStream().also { output -> ZipOutputStream(output).use { zip ->
            parts.forEach { (name,data) -> zip.putNextEntry(ZipEntry(name));zip.write(data.toByteArray());zip.closeEntry() }
        } }.toByteArray()
        val input=LedgerCsvImport.read(bytes.inputStream());assertTrue(input.errors.isEmpty())
        val target=store();assertEquals(1,LedgerCsvImport.apply(target,input).imported)
        assertEquals(0L,target.all().single().bill.amountCents)
        assertEquals(1000L,target.all().single().bill.refund!!.refundedCents)
        assertEquals("wechat",target.all().single().identities.single().scope)
    }
}
