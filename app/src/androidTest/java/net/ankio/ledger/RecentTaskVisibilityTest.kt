package net.ankio.ledger

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.ui.MainActivity
import net.ankio.ledger.ui.RecentTaskVisibility
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecentTaskVisibilityTest {
    private fun shell(command: String) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            .executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val end = android.os.SystemClock.elapsedRealtime() + 8000
        while (!condition() && android.os.SystemClock.elapsedRealtime() < end) android.os.SystemClock.sleep(100)
        assertTrue(message, condition())
    }

    @Test fun removingUiTaskKeepsAutomaticAccessibilitySessionRunning() {
        val app = ApplicationProvider.getApplicationContext<LedgerApp>()
        val policy = RecentTaskVisibility(app); val original = policy.hidden()
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val resolver = app.contentResolver
        val oldServices = android.provider.Settings.Secure.getString(resolver, "enabled_accessibility_services")
        val oldEnabled = android.provider.Settings.Secure.getInt(resolver, "accessibility_enabled", 0)
        val channels = app.getSharedPreferences("channels", 0)
        val oldChannels = channels.all.toMap()
        automation.adoptShellPermissionIdentity("android.permission.WRITE_SECURE_SETTINGS")
        try {
            app.channels.setAutoPackage("com.tencent.mm", true); app.channels.setAutomaticEnabled(true)
            android.provider.Settings.Secure.putString(resolver, "enabled_accessibility_services", net.ankio.ledger.capture.captureServiceComponent(app).flattenToString())
            android.provider.Settings.Secure.putInt(resolver, "accessibility_enabled", 1)
            waitUntil("Automatic accessibility session should start") {
                net.ankio.ledger.capture.ScreenCaptureService.current != null && net.ankio.ledger.capture.CaptureRuntime.running
            }
            val service = net.ankio.ledger.capture.ScreenCaptureService.current
            val configured = channels.all.toMap()
            val finishFile = kotlinx.coroutines.CompletableDeferred<Unit>()
            val fileFinished = java.util.concurrent.CountDownLatch(1)
            lateinit var removedActivity: MainActivity
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                WebUiProbe(scenario).ready()
                scenario.onActivity {
                    policy.setHidden(it, true)
                    removedActivity = it
                    it.launchFileOperation { finishFile.await(); fileFinished.countDown() }
                }
                shell("input keyevent KEYCODE_APP_SWITCH")
                waitUntil("UI task should be removed") { app.getSystemService(ActivityManager::class.java).appTasks.isEmpty() }
                // Task removal can defer destruction until the launcher finishes its transition.
                // Complete Activity teardown explicitly before asserting the file job outlives it.
                scenario.close()
                assertTrue(removedActivity.isDestroyed)
                assertSame(service, net.ankio.ledger.capture.ScreenCaptureService.current)
                assertTrue(net.ankio.ledger.capture.CaptureRuntime.running)
                assertEquals(configured, channels.all.toMap())
                finishFile.complete(Unit)
                assertTrue("In-progress file work must survive UI removal", fileFinished.await(5, java.util.concurrent.TimeUnit.SECONDS))
            }
        } finally {
            net.ankio.ledger.capture.CaptureRuntime.stopSafely()
            android.provider.Settings.Secure.putString(resolver, "enabled_accessibility_services", oldServices)
            android.provider.Settings.Secure.putInt(resolver, "accessibility_enabled", oldEnabled)
            channels.edit().clear().apply {
                oldChannels.forEach { (key, value) -> when(value) {
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                } }
            }.commit()
            automation.dropShellPermissionIdentity()
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { policy.setHidden(it, original); policy.clearReturnState() }
            }
        }
    }

    @Test fun realOverviewRemovesHiddenTaskRestoresDraftAndOffKeepsTask() {
        val app = ApplicationProvider.getApplicationContext<LedgerApp>()
        val policy = RecentTaskVisibility(app)
        val original = policy.hidden()
        val manager = app.getSystemService(ActivityManager::class.java)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web = WebUiProbe(scenario); web.ready()
                scenario.onActivity { policy.setHidden(it, true) }
                web.run("beginManual();document.querySelector('#manual-amount').value='12.34';document.querySelector('#manual-merchant').value='Recents draft';document.querySelector('#manual-note').value='restore me';remember()")
                shell("input swipe 540 2380 540 1000 1300")
                waitUntil("Actual Overview must remove the wallet task") { manager.appTasks.isEmpty() }
                assertNotNull("Save return state before removing task", policy.returnState())
            }
            val launcher = Intent.makeMainActivity(ComponentName(app, MainActivity::class.java))
            ActivityScenario.launch<MainActivity>(launcher).use { scenario ->
                val web = WebUiProbe(scenario); web.ready()
                web.await("LedgerUI.getState().manualPanel && document.querySelector('#manual-amount').value==='12.34' && document.querySelector('#manual-merchant').value==='Recents draft' && document.querySelector('#manual-note').value==='restore me'")
                scenario.onActivity { policy.setHidden(it, false) }
                var id = -1
                scenario.onActivity { id = it.taskId }
                shell("input keyevent KEYCODE_APP_SWITCH")
                android.os.SystemClock.sleep(1200)
                assertTrue("Disabled switch must retain current task", manager.appTasks.any { it.taskInfo.taskId == id })
                assertEquals(0, manager.appTasks.first { it.taskInfo.taskId == id }.taskInfo.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                manager.appTasks.first { it.taskInfo.taskId == id }.moveToFront()
                web.ready()
            }
        } finally {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { policy.setHidden(it, original); policy.clearReturnState() }
            }
        }
    }

    @Test fun notificationShadeAndDocumentPickerDoNotRemoveHiddenTask() {
        val app = ApplicationProvider.getApplicationContext<LedgerApp>()
        val policy = RecentTaskVisibility(app)
        val original = policy.hidden()
        val manager = app.getSystemService(ActivityManager::class.java)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web = WebUiProbe(scenario); web.ready()
                var id = -1
                scenario.onActivity { policy.setHidden(it, true); id = it.taskId }
                shell("cmd statusbar expand-notifications")
                android.os.SystemClock.sleep(700)
                assertTrue(manager.appTasks.any { it.taskInfo.taskId == id })
                shell("cmd statusbar collapse")
                web.ready()
                scenario.onActivity { it.importImage() }
                android.os.SystemClock.sleep(800)
                // Even opening Overview while the picker owns foreground must preserve its caller.
                shell("input keyevent KEYCODE_APP_SWITCH")
                android.os.SystemClock.sleep(500)
                assertTrue(manager.appTasks.any { it.taskInfo.taskId == id })
                manager.appTasks.first { it.taskInfo.taskId == id }.moveToFront()
                android.os.SystemClock.sleep(500)
                shell("input keyevent KEYCODE_BACK")
                web.ready()
                assertTrue(manager.appTasks.any { it.taskInfo.taskId == id })
            }
        } finally {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { policy.setHidden(it, original) }
            }
        }
    }

    @Test fun newDocumentTaskUsesSavedPolicyAndSwitchRestoresEveryAppTask() {
        val app = ApplicationProvider.getApplicationContext<LedgerApp>()
        val policy = RecentTaskVisibility(app)
        val original = policy.hidden()
        val manager = app.getSystemService(ActivityManager::class.java)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { first ->
                first.onActivity { policy.setHidden(it, true) }
                val document = Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                ActivityScenario.launch<MainActivity>(document).use { second ->
                    second.onActivity { activity ->
                        assertTrue(manager.appTasks.size >= 2)
                        manager.appTasks.forEach {
                            assertTrue(it.taskInfo.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS != 0)
                        }
                        policy.setHidden(activity, false)
                        manager.appTasks.forEach {
                            assertEquals(0, it.taskInfo.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                        }
                    }
                }
            }
        } finally {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { policy.setHidden(it, original); app.changed() }
            }
        }
    }

    @Test fun switchUpdatesCurrentTasksAndSurvivesRecreationAndLauncherRestart() {
        val app = ApplicationProvider.getApplicationContext<LedgerApp>()
        val policy = RecentTaskVisibility(app)
        val original = policy.hidden()
        val channelsBefore = app.getSharedPreferences("channels", 0).all.toMap()
        fun assertTasks(hidden: Boolean) {
            val tasks = app.getSystemService(ActivityManager::class.java).appTasks
            assertTrue(tasks.isNotEmpty())
            tasks.forEach {
                assertEquals(hidden, it.taskInfo.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS != 0)
            }
        }
        fun launcher() = Intent.makeMainActivity(ComponentName(app, MainActivity::class.java))
        try {
            ActivityScenario.launch<MainActivity>(launcher()).use { scenario ->
                val web = WebUiProbe(scenario)
                web.ready()
                scenario.onActivity { policy.setHidden(it, false); app.changed(); it.refresh() }
                web.run("go('settings')")
                web.await("document.querySelector('#hide-from-recents').getAttribute('aria-checked')==='false'")
                web.run("document.querySelector('#hide-from-recents').click()")
                web.await("document.querySelector('#hide-from-recents').getAttribute('aria-checked')==='true' && !document.querySelector('#hide-from-recents').disabled")
                assertTrue(RecentTaskVisibility(app).hidden())
                assertTasks(true)
                scenario.recreate()
                web.ready()
                web.await("document.querySelector('#hide-from-recents').getAttribute('aria-checked')==='true'")
                assertTasks(true)
            }
            ActivityScenario.launch<MainActivity>(launcher()).use { scenario ->
                val web = WebUiProbe(scenario)
                web.ready()
                assertTasks(true)
                web.run("go('settings');document.querySelector('#hide-from-recents').click()")
                web.await("document.querySelector('#hide-from-recents').getAttribute('aria-checked')==='false' && !document.querySelector('#hide-from-recents').disabled")
                assertFalse(RecentTaskVisibility(app).hidden())
                assertTasks(false)
                scenario.recreate()
                web.ready()
                assertTasks(false)
                val resolved = app.packageManager.resolveActivity(launcher(), 0)
                assertNotNull(resolved)
                assertTrue(resolved!!.activityInfo.enabled)
                assertEquals(channelsBefore, app.getSharedPreferences("channels", 0).all.toMap())
            }
        } finally {
            ActivityScenario.launch<MainActivity>(launcher()).use { scenario ->
                scenario.onActivity { policy.setHidden(it, original); app.changed() }
            }
        }
    }
}
