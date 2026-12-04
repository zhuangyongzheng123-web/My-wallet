package net.ankio.ledger.core

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PaymentStatementsTest {
    private val wxHeader=listOf("交易时间","交易类型","交易对方","商品","收/支","金额(元)","支付方式","当前状态","交易单号","商户单号","备注")
    private val aliHeader=listOf("交易时间","交易分类","交易对方","对方账号","商品说明","收/支","金额","收/付款方式","交易状态","交易订单号","商家订单号","备注","")
    private fun wx(id:String="wx-original-12345",type:String="商户消费",direction:String="支出",amount:String="100.00",status:String="支付成功",date:String="2026-12-01 12:34:56")=
        listOf(date,type,"测试商户","测试商品",direction,amount,"零钱",status,id,"merchant-12345","/")
    private fun ali(id:String="ali-original-12345",type:String="日用百货",product:String="测试商品",direction:String="支出",amount:String="100.00",status:String="交易成功")=
        listOf("2026-12-01 12:34:56",type,"测试商户","test@example.invalid",product,direction,amount,"余额",status,"$id\t","merchant-12345\t","","")
    private fun csv(header:List<String>,rows:List<List<String>>,preamble:Int=0,charset:Charset=Charsets.UTF_8):ByteArray =
        ((List(preamble) { "账单导出说明" }+listOf(header)+rows).joinToString("\r\n") { row ->
            if(row is String)row else (row as List<*>).joinToString(",") { "\"${it.toString().replace("\"","\"\"")}\"" }
        }+"\r\n").toByteArray(charset)
    private fun read(bytes:ByteArray)=requireNotNull(PaymentStatements.read(bytes))
    private fun reject(bytes:ByteArray) {
        try { PaymentStatements.read(bytes);fail("unsafe input accepted") } catch(_:IllegalArgumentException) { }
    }
    private fun xlsx(rows:List<List<String>>,date1904:Boolean=false,shared:Boolean=false,extra:String="",formula:Boolean=false):ByteArray {
        fun escape(s:String)=s.replace("&","&amp;").replace("<","&lt;").replace("\"","&quot;")
        val strings=rows.flatten().distinct()
        val sheet=rows.mapIndexed { r,row -> "<row r=\"${r+1}\">"+row.mapIndexed { c,v ->
            val numeric=v.matches(Regex("[0-9]+(?:\\.[0-9]+)?")) && c in setOf(0,5)
            val body=when { numeric -> "<v>$v</v>";shared -> "<v>${strings.indexOf(v)}</v>";else -> "<is><t>${escape(v)}</t></is>" }
            "<c r=\"${('A'.code+c).toChar()}${r+1}\" t=\"${if(numeric)"n" else if(shared)"s" else "inlineStr"}\">${if(formula && r>0 && c==5)"<f>1+1</f>" else ""}$body</c>"
        }.joinToString("")+"</row>" }.joinToString("")
        val files=mapOf(
            "xl/workbook.xml" to "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><workbookPr date1904=\"${if(date1904)1 else 0}\"/><sheets><sheet name=\"账单\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels" to "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
            "xl/sharedStrings.xml" to "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">${strings.joinToString("") { "<si><t>${escape(it)}</t></si>" }}</sst>",
            "xl/worksheets/sheet1.xml" to "$extra<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>$sheet</sheetData></worksheet>")
        return ByteArrayOutputStream().also { output -> ZipOutputStream(output).use { zip ->
            files.forEach { (name,body) -> zip.putNextEntry(ZipEntry(name));zip.write(body.toByteArray());zip.closeEntry() }
        } }.toByteArray()
    }

    @Test fun alipayChineseEncodingPreambleTrailingColumnAndTextOrderAreSupported() {
        val id="202612012200000000000000000000001234567890123456789012345678901234567"
        val result=read(csv(aliHeader,listOf(ali(id=id,product="多行\n商品，含\"引号\"")),23,Charset.forName("GB18030")))
        assertEquals("alipay",result.provider);assertEquals(1,result.total);assertTrue(result.errors.isEmpty())
        assertEquals(25,result.entries.single().row);assertEquals(id,result.entries.single().order)
        assertEquals(10000L,result.entries.single().bill.amountCents)
        assertTrue(result.entries.single().note.contains("多行\n商品"))
    }

    @Test fun wechatWorkbookSupportsSharedStringsSerialDatesAndExactCents() {
        val result=read(xlsx(List(17) { listOf("账单说明") }+listOf(wxHeader,wx(amount="0.01",date="46357.52425925926")),shared=true))
        assertEquals("wechat",result.provider);assertEquals(19,result.entries.single().row)
        assertEquals(1L,result.entries.single().bill.amountCents)
        val at=LocalDateTime.of(2026,12,1,12,34,56).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(at,result.entries.single().bill.occurredAt)
    }

    @Test fun workbook1904DateSystemAndInlineStringsAreSupported() {
        val base=java.time.LocalDate.of(1904,1,1)
        val serial=java.time.temporal.ChronoUnit.DAYS.between(base,java.time.LocalDate.of(2026,12,1)).toString()
        val result=read(xlsx(listOf(wxHeader,wx(date=serial)),date1904=true))
        assertEquals(LocalDateTime.of(2026,12,1,0,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),result.entries.single().bill.occurredAt)
    }

    @Test fun wechatFullAndPartialRefundsUseNetExpense() {
        val result=read(csv(wxHeader,listOf(wx(status="已全额退款"),wx(id="wx-partial-1234",status="已退款(¥30.50)"))))
        assertTrue(result.errors.isEmpty());assertEquals(listOf(0L,6950L),result.entries.map { it.bill.amountCents })
        assertEquals(listOf(10000L,3050L),result.entries.map { it.bill.refund!!.refundedCents })
    }

    @Test fun alipayRefundNeedsBothFullOrderAndMerchantOrderAndIsNotIncome() {
        val result=read(csv(aliHeader,listOf(ali(status="交易关闭"),
            ali(id="refund-ali-original-12345-01",type="退款",direction="不计收支",amount="100.00",status="退款成功"))))
        assertEquals(1,result.entries.size);assertEquals(0L,result.entries.single().bill.amountCents)
        assertEquals(10000L,result.entries.single().bill.refund!!.refundedCents)
        assertEquals(1,result.skipped.size);assertTrue(result.skipped.single().message.contains("并入"))
    }

    @Test fun unrelatedCompletedRefundsPostAsIncomeWithoutOriginalOrder() {
        val result=read(csv(aliHeader,listOf(ali(),ali(id="unrelated-refund-9876",type="退款",direction="不计收支",amount="10.00",status="退款成功"))))
        assertEquals(2,result.entries.size)
        val refund=result.entries.last()
        assertFalse(refund.review);assertEquals(1000L,refund.bill.amountCents)
        assertEquals(Direction.INCOME,refund.bill.direction);assertNull(refund.bill.refund)
        assertTrue(refund.note.contains("退款金额：¥10"));assertTrue(refund.note.contains("未抵扣原支出"))
        assertEquals(10000L,result.entries.first().bill.amountCents)
        val wechat=read(csv(wxHeader,listOf(wx(id="wx-unlinked-1234",type="商户退款",direction="收入",amount="3.45",status="退款成功")))).entries.single()
        assertFalse(wechat.review);assertEquals(345L,wechat.bill.amountCents)
        assertEquals(Direction.INCOME,wechat.bill.direction);assertNull(wechat.bill.refund)
    }

    @Test fun duplicateRefundEvidenceCannotBeSubtractedTwice() {
        val refund=ali(id="refund-ali-original-12345-01",type="退款",direction="不计收支",amount="30.00",status="退款成功")
        val result=read(csv(aliHeader,listOf(ali(),refund,refund)))
        assertEquals(7000L,result.entries.single().bill.amountCents);assertEquals(2,result.skipped.size)
    }

    @Test fun movementsStayExcludedAndOtherInvestmentsUseStatementDirection() {
        val result=read(csv(aliHeader,listOf(
            ali(id="ali-yield-1234",type="投资理财",product="余额宝收益发放",direction="收入"),
            ali(id="ali-principal-1234",type="投资理财",product="基金卖出",direction="收入"),
            ali(id="ali-unknown-1234",type="投资理财",product="其他理财产品",direction="收入"),
            ali(id="ali-invest-expense-1234",type="投资理财",product="其他理财扣款",direction="支出"),
            ali(id="ali-invest-excluded-1234",type="投资理财",product="其他理财产品",direction="不计收支"),
            ali(id="ali-repay-1234",type="信用借还",direction="不计收支",status="还款成功"))))
        assertEquals(3,result.entries.size);assertEquals(3,result.skipped.size)
        assertEquals(listOf(Direction.INCOME,Direction.INCOME,Direction.EXPENSE),result.entries.map { it.bill.direction })
        assertTrue(result.entries.none { it.review });assertTrue(result.entries.all { it.bill.amountCents==10000L })
        assertTrue(read(csv(aliHeader,listOf(ali(type="投资理财",direction="收入",status="处理中")))).entries.single().review)
        assertTrue(read(csv(aliHeader,listOf(ali(type="投资理财",direction="/")))).entries.single().review)
        val wx=read(csv(wxHeader,listOf(wx(type="零钱提现",direction="/",status="提现已到账"))))
        assertEquals(1,wx.skipped.size);assertTrue(wx.entries.isEmpty())
    }

    @Test fun paidAwaitingDeliveryIsExpenseButUnconfirmedTransferNeedsReview() {
        assertFalse(read(csv(aliHeader,listOf(ali(status="等待确认收货")))).entries.single().review)
        assertTrue(read(csv(wxHeader,listOf(wx(status="等待对方确认收钱")))).entries.single().review)
        assertTrue(read(csv(aliHeader,listOf(ali(status="交易关闭")))).entries.isEmpty())
    }

    @Test fun badDatesMoneyAndOrderIdsAreRowErrorsAndOtherRowsSurvive() {
        val result=read(csv(wxHeader,listOf(wx(date="2026-02-30 12:00:00"),wx(id="wx-precision-1234",amount="1.001"),
            wx(id="1.23456E+20"),wx(id="wx-good-1234"))))
        assertEquals(4,result.total);assertEquals(3,result.errors.size);assertEquals(1,result.entries.size)
    }

    @Test fun excessiveRefundDoesNotChangeOriginalAndCompletedCreditPostsIndependently() {
        val result=read(csv(aliHeader,listOf(ali(amount="5.00"),
            ali(id="refund-ali-original-12345-01",type="退款",direction="不计收支",amount="6.00",status="退款成功"))))
        assertEquals(1,result.errors.size);assertFalse(result.entries.single().review)
        assertEquals(600L,result.entries.single().bill.amountCents)
        assertEquals(Direction.INCOME,result.entries.single().bill.direction)
    }

    @Test fun zeroTransactionsAreSkippedAndFailedRefundCannotReduceAnExpense() {
        val result=read(csv(aliHeader,listOf(ali(amount="0.00"),ali(id="ali-good-12345"),
            ali(id="refund-ali-good-12345-01",type="退款",direction="不计收支",amount="20.00",status="退款处理中"))))
        assertEquals(1,result.skipped.size);assertEquals(1,result.entries.count { it.review })
        assertEquals(10000L,result.entries.single { !it.review }.bill.amountCents)
        val wechat=read(csv(wxHeader,listOf(wx(),wx(id="refund-wx-original-12345-01",type="商户退款",direction="收入",amount="20.00",status="已退款处理中"))))
        assertEquals(10000L,wechat.entries.single { !it.review }.bill.amountCents)
        assertTrue(wechat.entries.single { it.review }.bill.amountCents==null)
    }

    @Test fun duplicateOriginalRowsShareRefundEvidenceWithoutDuplicatingRefundAccounting() {
        val original=ali()
        val result=read(csv(aliHeader,listOf(original,original,
            ali(id="refund-ali-original-12345-01",type="退款",direction="不计收支",amount="30.00",status="退款成功"))))
        assertEquals(listOf(7000L,7000L),result.entries.map { it.bill.amountCents })
        assertEquals(1,result.skipped.size);assertEquals(3,result.total)
        val conflicting=read(csv(aliHeader,listOf(ali(),ali(amount="20.00"))))
        assertEquals(2,conflicting.errors.size);assertTrue(conflicting.entries.isEmpty())
    }

    @Test fun legacyUtf8IsLeftToExistingImporterAndUnknownLegacyEncodingIsRejected() {
        assertNull(PaymentStatements.read("时间,分类,金额\n".toByteArray()))
        reject("未知表头\n".toByteArray(Charset.forName("GB18030")))
        reject(byteArrayOf(0xc3.toByte(),0x28))
    }

    @Test fun malformedCsvAndWorkbookExternalEntitiesAreRejected() {
        reject(("\"交易时间\"X,金额\n").toByteArray())
        reject(xlsx(listOf(wxHeader,wx()),extra="<!DOCTYPE worksheet [<!ENTITY secret SYSTEM \"file:///private\">]>"))
        reject(xlsx(listOf(wxHeader,wx())).copyOfRange(0,100))
    }

    @Test fun formulasAreRowErrorsAndHighlyCompressedOversizedWorkbooksAreRejected() {
        val document=read(xlsx(listOf(wxHeader,wx()),formula=true))
        assertEquals(1,document.errors.size);assertTrue(document.entries.isEmpty())
        val bomb=ByteArrayOutputStream().also { output -> ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"));zip.write(ByteArray(17*1024*1024));zip.closeEntry()
        } }.toByteArray()
        reject(bomb)
    }
}
