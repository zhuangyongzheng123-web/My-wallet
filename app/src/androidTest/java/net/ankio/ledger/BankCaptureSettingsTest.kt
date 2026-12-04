package net.ankio.ledger

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.ankio.ledger.capture.BankCaptureSettings
import net.ankio.ledger.core.Source
import net.ankio.ledger.ui.MainActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankCaptureSettingsTest {
    private val app get()=ApplicationProvider.getApplicationContext<LedgerApp>()
    @Test fun switchesAndBankSelectionPersistIndependentlyOfScreenshotConsent() {
        val settings=app.bankCapture
        val sms=settings.enabled(Source.SMS);val notice=settings.enabled(Source.NOTIFICATION);val selected=settings.selected()
        val screenshot=app.channels.captureEnabled()
        try {
            settings.setEnabled(Source.SMS,true);settings.setEnabled(Source.NOTIFICATION,false);settings.select("icbc",false)
            val restored=BankCaptureSettings(app)
            assertTrue(restored.enabled(Source.SMS));assertFalse(restored.enabled(Source.NOTIFICATION));assertFalse("icbc" in restored.selected())
            assertEquals(screenshot,app.channels.captureEnabled())
            val epoch=settings.generation;settings.setEnabled(Source.SMS,false);assertTrue(settings.generation>epoch)
            assertFalse(settings.allowed(Source.SMS,"icbc"))
        } finally {
            settings.setEnabled(Source.SMS,sms);settings.setEnabled(Source.NOTIFICATION,notice)
            net.ankio.ledger.core.BankMessages.banks.forEach { settings.select(it.id,it.id in selected) };app.changed()
        }
    }
    @Test fun settingsExposeIndependentControlsAndConsentCanBeCanceled() {
        val sms=app.bankCapture.enabled(Source.SMS);val notice=app.bankCapture.enabled(Source.NOTIFICATION)
        try {
            app.bankCapture.setEnabled(Source.SMS,false);app.bankCapture.setEnabled(Source.NOTIFICATION,false);app.changed()
            ActivityScenario.launch(MainActivity::class.java).use { scenario->
                val web=WebUiProbe(scenario);web.ready();web.run("go('settings')")
                web.await("document.querySelector('#settings').classList.contains('mobile-active') && document.querySelector('#bank-capture-open')")
                web.run("document.querySelector('#bank-capture-open').click()")
                web.await("document.querySelector('#sheet').open && document.querySelectorAll('[data-bank-channel]').length===2 && document.querySelector('#bank-capture-configure')")
                val instrumentation=InstrumentationRegistry.getInstrumentation()
                instrumentation.waitForIdleSync()
                android.os.SystemClock.sleep(600)
                instrumentation.uiAutomation.takeScreenshot()?.let { bitmap->
                    java.io.File(app.getExternalFilesDir(null),"bank-capture-settings.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                }
                web.run("document.querySelector('[data-bank-channel=sms]').click()")
                instrumentation.waitForIdleSync()
                assertTrue(instrumentation.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText("开启银行消费短信识别").isNotEmpty())
                assertFalse(app.bankCapture.enabled(Source.SMS))
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync()
                web.run("document.querySelector('#bank-capture-configure').click()")
                instrumentation.waitForIdleSync();android.os.SystemClock.sleep(400)
                assertTrue(instrumentation.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText("只处理勾选银行的新通知和短信").isNotEmpty())
                instrumentation.uiAutomation.takeScreenshot()?.let { bitmap->
                    java.io.File(app.getExternalFilesDir(null),"bank-capture-banks.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                }
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            }
            assertFalse(app.bankCapture.enabled(Source.SMS));assertFalse(app.bankCapture.enabled(Source.NOTIFICATION))
        } finally { app.bankCapture.setEnabled(Source.SMS,sms);app.bankCapture.setEnabled(Source.NOTIFICATION,notice);app.changed() }
    }
}
