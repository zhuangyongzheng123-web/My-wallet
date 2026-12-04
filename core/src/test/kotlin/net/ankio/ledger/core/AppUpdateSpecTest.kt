package net.ankio.ledger.core

import org.junit.Assert.*
import org.junit.Test

class AppUpdateSpecTest {
    private val valid = AppUpdateSpec("1.0.2", 123, 21000000, "a".repeat(64),
        "${AppUpdateSpec.RELEASE_BASE}/download/v1.0.2/My-wallet-1.0.2-arm64-v8a.apk",
        "修复更新入口", 30, "net.ankio.ledger", "arm64-v8a")

    @Test fun internalCodeDeterminesUpgrade() {
        valid.validate(36)
        assertTrue(valid.newerThan(122))
        assertFalse(valid.newerThan(123))
        assertFalse(valid.newerThan(124))
    }

    @Test fun acceptsOnlyCanonicalReleaseAsset() {
        listOf("http://github.com/a.apk", "https://evil.example/a.apk", valid.apkUrl + "?redirect=evil",
            valid.apkUrl.replace("1.0.2", "1.0.3"), valid.apkUrl.replace("/My-wallet/releases/", "/My-wallet-releases/releases/"))
            .forEach { rejected(valid.copy(apkUrl = it)) }
    }

    @Test fun rejectsWrongPackageAbiAndUnsupportedAndroid() {
        rejected(valid.copy(packageName = "other.app"))
        rejected(valid.copy(abi = "x86_64"))
        rejected(valid.copy(minSdk = 37))
        rejected(valid.copy(minSdk = -1))
    }

    @Test fun rejectsInvalidSizeChecksumAndVersion() {
        listOf(0L, -1L, AppUpdateSpec.MAX_APK_BYTES + 1).forEach { rejected(valid.copy(bytes = it)) }
        listOf("", "not-a-sha", "g".repeat(64)).forEach { rejected(valid.copy(sha256 = it)) }
        listOf("../1.0", "1.0.1-beta", "1.2").forEach { rejected(valid.copy(versionName = it)) }
        rejected(valid.copy(versionCode = 0))
        rejected(valid.copy(versionCode = Long.MAX_VALUE))
        rejected(valid.copy(notes = "x".repeat(16001)))
    }

    @Test fun mirrorsWrapSameCanonicalUrlAndKeepDirectFallback() {
        val urls = AppUpdateSpec.sources(valid.apkUrl)
        assertEquals(3, urls.size)
        assertEquals(valid.apkUrl, urls.last())
        assertTrue(urls.take(2).all { it.endsWith(valid.apkUrl) && it.startsWith("https://") })
    }

    private fun rejected(value: AppUpdateSpec) {
        assertThrows(IllegalArgumentException::class.java) { value.validate(36) }
    }
}
