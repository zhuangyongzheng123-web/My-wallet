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
