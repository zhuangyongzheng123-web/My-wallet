package net.ankio.ledger.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BankMessageIngestTest {
    private val at=System.currentTimeMillis()
    private fun withStore(test:(LedgerStore)->Unit) {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val name="bank-message-${UUID.randomUUID()}.db"
        val store=LedgerStore(context,name)
        try { test(store) } finally { store.close();context.deleteDatabase(name) }
    }
    private fun capture(source:Source=Source.SMS,origin:String="95588",text:String="【工商银行】尾号1234消费人民币25.10元，余额9999.00元")=Capture(source,origin,text,at)
    private fun ingest(store:LedgerStore,capture:Capture=capture(),key:String=UUID.randomUUID().toString()):IngestResult =
        store.ingest(capture,BankMessages.parse(capture)!!.bill,eventKey=key)
    private fun account(store:LedgerStore)=store.saveAccount(LedgerAccount(name="工行 1234",amountCents=10000,kind="bank_icbc"))

    @Test fun matchingAccountIsDebitedInsteadOfTheDefaultAndReplayIsIdempotent()=withStore { store->
        val bank=account(store)
        val cash=store.saveAccount(LedgerAccount(name="现金",amountCents=20000,kind="cash"));store.setDefaultAccount(cash.uid)
        val record=(ingest(store,key="SYNTHETIC-EVENT-A") as IngestResult.Saved).record
        assertEquals(RecordState.POSTED,record.state);assertEquals(bank.uid,record.accountUid)
        assertEquals(7490L,store.getAccount(bank.id)!!.amountCents);assertEquals(20000L,store.getAccount(cash.id)!!.amountCents)
        assertEquals(IngestResult.DuplicateSkipped,ingest(store,key="SYNTHETIC-EVENT-A"))
        assertEquals(1,store.all().size);assertEquals(7490L,store.getAccount(bank.id)!!.amountCents)
    }
    @Test fun missingAccountNeedsReviewAndNeverUsesCashAsFallback()=withStore { store->
        val cash=store.saveAccount(LedgerAccount(name="现金",amountCents=10000,kind="cash"));store.setDefaultAccount(cash.uid)
        val record=(ingest(store) as IngestResult.Saved).record
        assertEquals(RecordState.REVIEW,record.state);assertNull(record.accountUid)
        assertEquals(10000L,store.getAccount(cash.id)!!.amountCents)
        assertTrue(record.reason.contains("四位尾号"))
    }
    @Test fun notificationAndSmsAreReviewCandidatesWithoutAnOrderId()=withStore { store->
        val bank=account(store)
        val first=(ingest(store) as IngestResult.Saved).record
        val second=(ingest(store,capture(Source.NOTIFICATION,"com.icbc")) as IngestResult.Saved).record
        assertEquals(RecordState.REVIEW,second.state);assertEquals(first.id,second.duplicateId)
        assertEquals(7490L,store.getAccount(bank.id)!!.amountCents)
    }
    @Test fun explicitBankTransactionIdMergesAcrossNotificationAndSms()=withStore { store->
        val bank=account(store)
        val text=capture().text+"，交易流水号：SYNTHETIC000001"
        ingest(store,capture(text=text))
        ingest(store,capture(Source.NOTIFICATION,"com.icbc",text))
        assertEquals(1,store.all().size);assertEquals(7490L,store.getAccount(bank.id)!!.amountCents)
    }
    private fun wallet(store:LedgerStore):IngestResult=store.ingest(Capture(Source.OCR,PaymentApps.WECHAT,"合成支付成功页",at),
        ParsedBill(2510,Direction.EXPENSE,"合成商户","其他",at,null,true,"已识别即时支付成功页",false))
    @Test fun bankFirstWalletSecondDoesNotDebitTwice()=withStore { store->
        val bank=account(store);ingest(store)
        val wallet=(wallet(store) as IngestResult.Saved).record
        assertEquals(RecordState.REVIEW,wallet.state);assertNotNull(wallet.duplicateId)
        assertEquals(7490L,store.getAccount(bank.id)!!.amountCents)
    }
    @Test fun walletFirstBankSecondDoesNotDebitTwice()=withStore { store->
        val bank=account(store);wallet(store)
        val record=(ingest(store) as IngestResult.Saved).record
        assertEquals(RecordState.REVIEW,record.state);assertNotNull(record.duplicateId)
        assertEquals(7490L,store.getAccount(bank.id)!!.amountCents)
    }
    @Test fun refundAndRepaymentDoNotAffectBalancesUntilConfirmed()=withStore { store->
        val bank=account(store)
        for(action in listOf("退款","还款")) {
            val record=(ingest(store,capture(text="【工商银行】尾号1234${action}人民币25.10元")) as IngestResult.Saved).record
            assertEquals(RecordState.REVIEW,record.state)
        }
        assertEquals(10000L,store.getAccount(bank.id)!!.amountCents)
    }
    @Test fun differentCardsHaveSeparatePostings()=withStore { store->
        val a=account(store)
        val b=store.saveAccount(LedgerAccount(name="工行 5678",amountCents=20000,kind="bank_icbc"))
        ingest(store);ingest(store,capture(text=capture().text.replace("1234","5678")))
        assertEquals(2,store.all().count { it.state==RecordState.POSTED })
        assertEquals(7490L,store.getAccount(a.id)!!.amountCents);assertEquals(17490L,store.getAccount(b.id)!!.amountCents)
    }
    @Test fun explicitAccountChangesSurviveReplayedMessages()=withStore { store->
        val bank=account(store)
        val cash=store.saveAccount(LedgerAccount(name="现金",amountCents=10000,kind="cash"))
        val record=(ingest(store,key="SYNTHETIC-REPLAY") as IngestResult.Saved).record
        store.setRecordAccount(record.id,record.uid,cash.uid)
        ingest(store,key="SYNTHETIC-REPLAY")
        assertEquals(cash.uid,store.get(record.id)!!.accountUid)
        assertEquals(10000L,store.getAccount(bank.id)!!.amountCents);assertEquals(7490L,store.getAccount(cash.id)!!.amountCents)
    }
}
