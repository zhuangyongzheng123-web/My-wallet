package net.ankio.ledger

import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.core.AppUpdateSpec
import net.ankio.ledger.ui.MainActivity
import net.ankio.ledger.update.AppUpdates
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assume.assumeTrue
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppUpdateTest {
    private val app get() = ApplicationProvider.getApplicationContext<LedgerApp>()
    private fun spec() = AppUpdateSpec(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong(), 1,
        "a".repeat(64), "${AppUpdateSpec.RELEASE_BASE}/download/v${BuildConfig.VERSION_NAME}/My-wallet-${BuildConfig.VERSION_NAME}-arm64-v8a.apk",
        "更新测试", 30, app.packageName, "arm64-v8a")
    private fun installed() = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)

    @Test fun archiveMustMatchPackageVersionAndInstalledSigner() {
        val manager = AppUpdates(app)
        manager.verifyArchive(installed(), spec())
        assertThrows(IllegalArgumentException::class.java) { manager.verifyArchive(installed().apply { packageName = "other.app" }, spec()) }
        assertThrows(IllegalArgumentException::class.java) { manager.verifyArchive(installed().apply { versionName = "9.9.9" }, spec()) }
        assertThrows(IllegalArgumentException::class.java) { manager.verifyArchive(installed().apply { signingInfo = SigningInfo() }, spec()) }
        assertThrows(IllegalArgumentException::class.java) { manager.verifyArchive(installed().apply { applicationInfo!!.minSdkVersion = 999 }, spec()) }
    }

    @Test fun rejectsOldVersionIncompleteOrCorruptFiles() {
        val manager = AppUpdates(app)
        val file = File(app.cacheDir, "update-integrity-test.apk")
        try {
            file.writeText("bad apk")
            assertThrows(IllegalArgumentException::class.java) { manager.verify(file, spec()) }
            val next = spec().copy(versionName = "1.0.2", versionCode = 123,
                apkUrl = "${AppUpdateSpec.RELEASE_BASE}/download/v1.0.2/My-wallet-1.0.2-arm64-v8a.apk")
            assertThrows(IllegalArgumentException::class.java) { manager.verify(file, next) }
            assertThrows(IllegalArgumentException::class.java) { manager.verify(file, next.copy(bytes = file.length())) }
        } finally { file.delete() }
    }

    @Test fun automaticPreferencePersistsAcrossManagerAndActivityRecreation() {
        val manager = AppUpdates(app)
        val old = JSONObject(manager.snapshot()).getBoolean("autoCheck")
        try {
            manager.setAutomatic(false)
            assertFalse(JSONObject(AppUpdates(app).snapshot()).getBoolean("autoCheck"))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web = WebUiProbe(scenario); web.ready()
                web.run("go('settings')")
                web.await("document.getElementById('app-update-auto').getAttribute('aria-checked')==='false'")
                scenario.recreate()
                val recreated = WebUiProbe(scenario); recreated.ready()
                recreated.run("go('settings')")
                recreated.await("document.getElementById('app-update-auto').getAttribute('aria-checked')==='false'")
            }
        } finally { manager.setAutomatic(old) }
    }

    /** Opt in on an emulator build older than the public release; never changes real ledger data. */
    @Test fun publicDownloadAndSystemInstallHandoff() {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        assumeTrue(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("updateNetworkTest") == "true")
        val manager = app.updates
        manager.check()
        awaitStatus(manager, setOf("available", "ready", "latest", "error"), 60000)
        val found = JSONObject(manager.snapshot()).getString("status")
        assertTrue("Use an emulator test build older than the public release: ${manager.snapshot()}", found in setOf("available", "ready"))
        if (found != "ready") manager.download()
        awaitStatus(manager, setOf("ready", "downloadError"), 240000)
        assertEquals(manager.snapshot(), "ready", JSONObject(manager.snapshot()).getString("status"))
        var launched: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES || intent.type == "application/vnd.android.package-archive") {
                    launched = intent
                    return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
                }
                return null
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val web = WebUiProbe(scenario); web.ready()
                val permitted = app.packageManager.canRequestPackageInstalls()
                SystemClock.sleep(200)
                scenario.onActivity { manager.install(it) }
                awaitStatus(manager, setOf(if (permitted) "ready" else "permission", "downloadError"), 15000)
                assertEquals(manager.snapshot(), if (permitted) "ready" else "permission", JSONObject(manager.snapshot()).getString("status"))
                if (!permitted) assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, launched?.action)
                else {
                    assertEquals("application/vnd.android.package-archive", launched?.type)
                    assertTrue(launched!!.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                    app.contentResolver.openInputStream(launched!!.data!!)!!.use { input ->
                        assertEquals('P'.code, input.read()); assertEquals('K'.code, input.read())
                    }
                }
            }
        } finally { instrumentation.removeMonitor(monitor) }
    }

    private fun awaitStatus(manager: AppUpdates, accepted: Set<String>, timeout: Long) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < deadline) {
            if (JSONObject(manager.snapshot()).getString("status") in accepted) { SystemClock.sleep(200); return }
            SystemClock.sleep(50)
        }
        error("Update timed out: ${manager.snapshot()}")
    }
}
