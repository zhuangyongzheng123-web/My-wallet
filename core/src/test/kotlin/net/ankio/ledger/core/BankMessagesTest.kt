package net.ankio.ledger.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Synthetic formats, not private bank messages or verified production coverage. */
class BankMessagesTest {
    private val at=LocalDateTime.of(2026,12,4,14,30,30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun sms(text:String,sender:String="95588")=BankMessages.parse(Capture(Source.SMS,sender,text,at))
    private fun expense(tail:String="1234",amount:String="25.10")="【工商银行】您尾号${tail}账户12月04日14:30消费人民币${amount}元，余额5000.00元。"

    @Test fun extractsIntegerCentsTailAndTime() {
        val result=requireNotNull(sms(expense()))
        assertEquals("icbc",result.bank.id);assertEquals("1234",result.tail)
        assertEquals(2510L,result.bill.amountCents);assertEquals(Direction.EXPENSE,result.bill.direction)
        assertTrue(result.bill.reliable);assertTrue(result.bill.timeExplicit)
        assertEquals(at-30_000,result.bill.occurredAt)
    }
    @Test fun balanceBeforeTransactionIsNotTheTransactionAmount() {
        val result=requireNotNull(sms("【工商银行】尾号1234账户余额9999.00元，消费人民币0.29元。"))
        assertEquals(29L,result.bill.amountCents);assertTrue(result.bill.reliable)
    }
    @Test fun preservesCommaGroupingAndDoesNotUseFloatingPoint() {
        assertEquals(123456L,sms(expense(amount="1,234.56"))!!.bill.amountCents)
        assertEquals(1L,sms(expense(amount="0.01"))!!.bill.amountCents)
        assertEquals(29L,sms(expense(amount="0.29"))!!.bill.amountCents)
    }
    @Test fun allConfiguredBanksHaveSmsAndNotificationEntrypoints() {
        BankMessages.banks.forEach { bank->
            val text="【${bank.name}】您尾号1234账户消费人民币25.10元，余额500.00元。"
            val sms=requireNotNull(sms(text,bank.senders.first()))
            assertEquals(bank.id,sms.bank.id);assertTrue(sms.bill.reliable)
            val notice=BankMessages.parse(Capture(Source.NOTIFICATION,bank.packages.first(),text,at))!!
            assertEquals(bank.id,notice.bank.id);assertEquals(sms.bill.amountCents,notice.bill.amountCents)
        }
    }
    @Test fun acceptsOnlyKnownSendersAndExactPackages() {
        assertNull(sms(expense(),"10086"));assertNull(sms(expense(),"139000095588"))
        assertNotNull(sms(expense(),"+8695588"))
        assertNull(BankMessages.parse(Capture(Source.NOTIFICATION,"com.fake.icbc",expense(),at)))
        assertNull(BankMessages.parse(Capture(Source.MANUAL,"95588",expense(),at)))
    }
    @Test fun ignoresOtpMarketingFailuresAndFutureReminders() {
        listOf("验证码123456，支付人民币25.10元","消费人民币25.10元失败，交易失败", "将于明天扣款人民币25.10元",
            "信用卡还款提醒，应还款人民币25.10元", "优惠券满减，消费人民币25.10元").forEach {
            assertNull(it,sms("【工商银行】尾号1234，$it"))
        }
    }
    @Test fun supportsStructuredLedgerNotificationsAndWalletHints() {
        val parsed=BankMessages.parse(Capture(Source.NOTIFICATION,"com.icbc","动账通知\n尾号1234 支出(财付通-合成商户)35.50元，余额100元",at))!!
        assertEquals(3550L,parsed.bill.amountCents);assertEquals("wechat",parsed.wallet);assertTrue(parsed.bill.reliable)
    }
    @Test fun salaryIsIncome() {
        val result=sms("【建设银行】尾号5678账户12月04日14:30工资到账人民币8,000.00元", "95533")!!
        assertEquals(800000L,result.bill.amountCents);assertEquals(Direction.INCOME,result.bill.direction);assertTrue(result.bill.reliable)
    }
    @Test fun refundAndOwnTransfersNeedReview() {
        for(action in listOf("退款","转入","转出","还款","提现")) {
            val parsed=sms("【工商银行】尾号1234账户${action}人民币100.00元")!!
            assertFalse(action,parsed.bill.reliable)
        }
    }
    @Test fun missingOrMultipleTailsNeedReview() {
        assertFalse(sms("【工商银行】消费人民币25.10元")!!.bill.reliable)
        val result=sms("【工商银行】尾号1234支出人民币25.10元，转至尾号5678")!!
        assertNull(result.tail);assertFalse(result.bill.reliable)
    }
    @Test fun conflictingDirectionsAndMultipleTransactionsNeedReview() {
        val parsed=sms("【工商银行】尾号1234收入人民币100元，支出人民币10元")!!
        assertNull(parsed.bill.amountCents);assertNull(parsed.bill.direction);assertFalse(parsed.bill.reliable)
    }
    @Test fun malformedAmountsAreNeverRoundedOrPartiallyParsed() {
        for(amount in listOf("1.999","1,23.45","-20.00","1e3","0.00"))assertNull(amount,sms(expense(amount=amount)))
    }
    @Test fun unknownAmountStructureNeedsReview() {
        val parsed=sms("【工商银行】尾号1234交易支出，金额人民币25.10元")!!
        assertEquals(2510L,parsed.bill.amountCents);assertFalse(parsed.bill.reliable)
    }
    @Test fun accountMatchingRequiresBankAndUniqueTail() {
        val bank=BankMessages.banks.first()
        fun account(id:String,name:String,kind:String="bank",description:String="")=BankAccountMatcher.Account(id,name,description,kind)
        val matching=account("a","工行 1234","bank_icbc")
        assertEquals("a",BankAccountMatcher.match(bank,"1234",listOf(matching,account("b","建行 1234","bank_ccb"))))
        assertEquals("a",BankAccountMatcher.match(bank,"1234",listOf(account("a","我的工资卡","bank_icbc","尾号1234"))))
        assertNull(BankAccountMatcher.match(bank,null,listOf(matching)))
        assertNull(BankAccountMatcher.match(bank,"1234",listOf(matching,matching.copy(uid="b"))))
        assertNull(BankAccountMatcher.match(bank,"1234",listOf(account("c","零钱1234","wechat"))))
        assertNull(BankAccountMatcher.match(bank,"1234",listOf(account("d","工行 5678","bank_icbc"))))
    }
    @Test fun bankSmsAndWalletArePossibleDuplicatesOnly() {
        val capture=Capture(Source.SMS,"95588",expense()+"财付通",at)
        val bill=BankMessages.parse(capture)!!.bill
        val old=ExistingBill(7,Source.OCR,PaymentApps.WECHAT,"付款成功",2510,Direction.EXPENSE,"合成商户",at-1000,null,false)
        assertEquals(Duplicate.Possible(7),DuplicateDetector.find(capture,bill,listOf(old)))
        assertEquals(Duplicate.Possible(7),DuplicateDetector.find(Capture(old.source,old.origin,old.text,at),bill.copy(timeExplicit=false),
            listOf(old.copy(source=Source.SMS,origin="95588",text=capture.text))))
        assertEquals(Duplicate.None,DuplicateDetector.find(capture,bill,listOf(old.copy(origin=PaymentApps.ALIPAY))))
    }
    @Test fun distinctBankCardsOrExplicitIdsRemainSeparate() {
        val capture=Capture(Source.SMS,"95588",expense(),at)
        val bill=BankMessages.parse(capture)!!.bill
        val old=ExistingBill(7,Source.NOTIFICATION,"com.icbc",expense(tail="5678"),2510,Direction.EXPENSE,"工商银行",at,null,true)
        assertEquals(Duplicate.None,DuplicateDetector.find(capture,bill,listOf(old)))
        assertEquals(Duplicate.None,DuplicateDetector.find(capture,bill.copy(transactionId="SYNTH-B"),listOf(old.copy(text=expense(),transactionId="SYNTH-A"))))
    }
}
