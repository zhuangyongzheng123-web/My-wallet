package net.ankio.ledger.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WechatIncomingTransferTest {
    private val transfer="2026年11月20日 12:30:01"
    private val receipt="2026年11月20日 12:31:02"
    private val now=LocalDateTime.of(2026,11,20,13,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val accepted=listOf("你已收款，资金已存入零钱","￥0.10","零钱余额","转账时间",transfer,"收款时间",receipt,
        "零钱通 七日年化0.84%","给小金库再添一笔","转入","账单详情")
    private fun page(texts:List<String>)=PaymentPage(PaymentApps.WECHAT,7,"com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI",texts)
    private fun parse(texts:List<String>)=LocalOcrBillParser.parse(texts.map(::LocalOcrLine),1080,2400,now,origin=PaymentApps.WECHAT)

    @Test fun waitingReceiptNeverRecords() {
        val texts=listOf("待你收款","￥0.10","转账时间",transfer,"收款")
        assertNull(PaymentPageDetector.detect(page(texts)))
        assertNull(parse(texts))
    }
    @Test fun acceptedReceiptIsIncomeAtReceiptTimeAndDoesNotUseAdvertisements() {
        val bill=requireNotNull(parse(accepted))
        assertEquals(Direction.INCOME,bill.direction);assertEquals(10L,bill.amountCents)
        assertEquals("微信收入",bill.merchant);assertTrue(bill.reliable);assertTrue(bill.timeExplicit)
        assertEquals(LocalDateTime.of(2026,11,20,12,31,2).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),bill.occurredAt)
        assertEquals("微信收入",LocalOcrBillParser.parse(accepted.map(::LocalOcrLine),1080,2400,now,origin="import")?.merchant)
    }
    @Test fun detailIsIncomeAndPreservesSenderAndTransactionId() {
        val bill=requireNotNull(parse(listOf("全部账单","转账-来自合成亲友","+0.10","当前状态","已存入零钱",
            "转账说明","微信转账","转账时间",transfer,"收款时间",receipt,"转账单号","1000050001202611200012345678901","账单服务")))
        assertEquals(Direction.INCOME,bill.direction);assertEquals("合成亲友",bill.merchant)
        assertEquals(10L,bill.amountCents);assertEquals("1000050001202611200012345678901",bill.transactionId)
        assertEquals(parse(accepted)?.occurredAt,bill.occurredAt)
    }
    @Test fun nativeReceiptIdentitySurvivesReopenButDistinguishesAnotherTransfer() {
        val first=requireNotNull(PaymentPageDetector.detect(page(accepted)))
        val reopened=requireNotNull(PaymentPageDetector.detect(page(accepted+"推荐").copy(windowId=99),"new-visit"))
        assertEquals(Direction.INCOME,first.direction)
        assertEquals(first.eventIdentity,reopened.eventIdentity);assertNotEquals(first.signature,reopened.signature)
        assertNotEquals(first.eventIdentity,PaymentPageDetector.detect(page(accepted.map { if(it==receipt)"2026年11月20日 12:31:03" else it }))?.eventIdentity)
        assertNull(PaymentPageDetector.detect(page(accepted).copy(packageName=PaymentApps.ALIPAY)))
        assertNull(PaymentPageDetector.detect(page(accepted).copy(editable=true)))
        assertNull(PaymentPageDetector.detect(page(accepted+"请输入支付密码")))
        assertNull(PaymentPageDetector.detect(page(accepted+"全部账单")))
        assertNull(PaymentPageDetector.detect(page(accepted.filterNot { it==receipt })))
    }
    @Test fun outgoingRecipientStatusStillMeansExpense() {
        val bill=requireNotNull(parse(listOf("转账成功","对方已收款","￥0.10","转账给合成亲友","转账时间",transfer)))
        assertEquals(Direction.EXPENSE,bill.direction)
    }
    @Test fun receiptIdentityRejectsMissingConflictingAndInvalidTimes() {
        val text=accepted.joinToString("\n")
        assertNotNull(WechatIncomingTransfer.identity(text,10))
        assertNull(WechatIncomingTransfer.identity(text,0))
        assertNull(WechatIncomingTransfer.identity(text.replace(receipt,"2026年11月20日 12:29:00"),10))
        assertNull(WechatIncomingTransfer.identity(text.replace(receipt,"2026年11月32日 12:31:02"),10))
        assertNull(WechatIncomingTransfer.identity(text+"\n收款时间 2026年11月20日 12:32:02",10))
        assertEquals("Synthetic Sender",WechatIncomingTransfer.sender("转账-来自Synthetic Sender"))
    }
}
