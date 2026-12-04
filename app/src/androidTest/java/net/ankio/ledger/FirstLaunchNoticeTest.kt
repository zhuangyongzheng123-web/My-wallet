package net.ankio.ledger

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.ankio.ledger.ui.FirstLaunchNotice
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FirstLaunchNoticeTest {
    private fun isolated(block:(Context,File)->Unit) {
        val app=ApplicationProvider.getApplicationContext<Context>()
        val namespace="first-launch-test-${java.util.UUID.randomUUID()}"
        val ledger=File(app.cacheDir,"$namespace.db")
        val context=object:ContextWrapper(app) {
            override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences("$namespace-$name",mode)
            override fun getDatabasePath(name:String)=ledger
        }
        try { block(context,ledger) }
        finally { app.deleteSharedPreferences("$namespace-first_launch_notice");ledger.delete() }
    }

    @Test fun freshInstallShowsOnceAcrossLaunchesAndUpdates()=isolated { context,ledger->
        FirstLaunchNotice.initialize(context)
        ledger.createNewFile()
        // Startup may restart before the user opens the launcher for the first time.
        FirstLaunchNotice.initialize(context)
        assertTrue(FirstLaunchNotice.consume(context))
        FirstLaunchNotice.initialize(context)
        assertFalse(FirstLaunchNotice.consume(context))
        // No version-based key: subsequent launches and updates retain the same decision.
        FirstLaunchNotice.initialize(context)
        assertFalse(FirstLaunchNotice.consume(context))
    }

    @Test fun existingInstallSkipsNoticeOnUpgrade()=isolated { context,ledger->
        ledger.createNewFile()
        FirstLaunchNotice.initialize(context)
        assertFalse(FirstLaunchNotice.consume(context))
        FirstLaunchNotice.initialize(context)
        assertFalse(FirstLaunchNotice.consume(context))
    }

    @Test fun clearingApplicationDataAllowsNoticeAgain()=isolated { context,ledger->
        FirstLaunchNotice.initialize(context)
        assertTrue(FirstLaunchNotice.consume(context))
        context.getSharedPreferences("first_launch_notice",Context.MODE_PRIVATE).edit().clear().commit()
        ledger.delete()
        FirstLaunchNotice.initialize(context)
        assertTrue(FirstLaunchNotice.consume(context))
    }
}
