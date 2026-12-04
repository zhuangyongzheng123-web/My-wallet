package net.ankio.ledger

import android.os.Bundle
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.ankio.ledger.core.Source
import net.ankio.ledger.core.RecordState
import net.ankio.ledger.data.LedgerAccount
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in emulator test: host sends a synthetic bank message after each READY status. */
@RunWith(AndroidJUnit4::class)
class BankCaptureLiveSmsTest {
    @Test fun newMessageArrivesThroughSystemAndDisabledSwitchStopsCollection() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("bankLiveSms")=="true")
        val app=ApplicationProvider.getApplicationContext<LedgerApp>()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val settings=app.bankCapture
        val source=if(InstrumentationRegistry.getArguments().getString("bankLiveSource")=="notification")Source.NOTIFICATION else Source.SMS
        val oldEnabled=settings.enabled(source);val oldSelected=settings.selected()
        assumeTrue("Grant the source permission on the emulator before this test",settings.permitted(source))
        val existing=app.store.all().map { it.id }.toSet()
        val account=app.store.saveAccount(LedgerAccount(name="工行 4321 监听测试",kind="bank_icbc",amountCents=10000))
        try {
            settings.select("icbc",true);settings.setEnabled(source,true)
            if(source==Source.NOTIFICATION) {
                android.service.notification.NotificationListenerService.requestRebind(
                    android.content.ComponentName(app,net.ankio.ledger.capture.BankNotificationService::class.java))
                val connectionDeadline=SystemClock.elapsedRealtime()+15_000
                while(!net.ankio.ledger.capture.BankNotificationService.connected && SystemClock.elapsedRealtime()<connectionDeadline)SystemClock.sleep(100)
                assertTrue("The notification listener must connect before posting the synthetic message",net.ankio.ledger.capture.BankNotificationService.connected)
            }
            instrumentation.sendStatus(0,Bundle().apply { putString("stream","READY_FOR_BANK_MESSAGE\n") })
            val deadline=SystemClock.elapsedRealtime()+40_000
            var recorded:net.ankio.ledger.data.LedgerRecord?=null
            while(SystemClock.elapsedRealtime()<deadline) {
                recorded=app.store.all().firstOrNull { it.id !in existing && it.capture.text.contains("SYNTHETIC-BANK-LIVE") }
                if(recorded!=null)break
                SystemClock.sleep(100)
            }
            assertNotNull("No bank message was received through the Android source",recorded)
            assertEquals(source,recorded!!.capture.source)
            assertEquals(17L,recorded!!.bill.amountCents);assertEquals(RecordState.POSTED,recorded.state)
            assertEquals(account.uid,recorded.accountUid);assertEquals(9983L,app.store.getAccount(account.id)!!.amountCents)
            settings.setEnabled(source,false)
            instrumentation.sendStatus(0,Bundle().apply { putString("stream","READY_FOR_DISABLED_BANK_MESSAGE\n") })
            SystemClock.sleep(20_000)
            assertEquals(1,app.store.all().count { it.id !in existing && it.capture.text.contains("SYNTHETIC-BANK-LIVE") })
            assertEquals(9983L,app.store.getAccount(account.id)!!.amountCents)
        } finally {
            settings.setEnabled(source,oldEnabled);settings.select("icbc","icbc" in oldSelected)
            app.store.all().filter { it.id !in existing && it.capture.text.contains("SYNTHETIC-BANK-LIVE") }.forEach { app.store.delete(it.id) }
            app.store.deleteAccount(account.id)
            app.changed()
        }
    }
}
