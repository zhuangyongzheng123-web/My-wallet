package net.ankio.ledger.core

import java.net.URI

/** Public update metadata is untrusted, including when a download mirror supplies it. */
data class AppUpdateSpec(
    val versionName: String,
    val versionCode: Long,
    val bytes: Long,
    val sha256: String,
    val apkUrl: String,
    val notes: String,
    val minSdk: Int,
    val packageName: String,
    val abi: String,
) {
    fun validate(deviceSdk: Int): AppUpdateSpec = apply {
        require(Regex("[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}").matches(versionName)) { "更新版本格式无效" }
        require(versionCode > 0 && versionCode <= Int.MAX_VALUE) { "更新版本号无效" }
        require(packageName == "net.ankio.ledger" && abi == "arm64-v8a") { "更新包不适用于此应用" }
        require(minSdk in 30..deviceSdk) { "新版本不支持当前 Android 系统" }
        require(bytes in 1..MAX_APK_BYTES && Regex("[a-f0-9]{64}").matches(sha256)) { "更新文件校验信息无效" }
        require(notes.length <= 16000) { "更新说明过长" }
        val expected = "$RELEASE_BASE/download/v$versionName/My-wallet-$versionName-arm64-v8a.apk"
        require(apkUrl == expected && URI(apkUrl).scheme == "https") { "更新下载地址无效" }
    }

    fun newerThan(installedCode: Long) = versionCode > installedCode

    companion object {
        const val REPOSITORY = "zhuangyongzheng123-web/My-wallet-releases"
        const val RELEASE_BASE = "https://github.com/$REPOSITORY/releases"
        const val MAX_APK_BYTES = 100L * 1024 * 1024

        fun sources(canonical: String): List<String> = listOf(
            "https://gh-proxy.com/$canonical", "https://ghfast.top/$canonical", canonical,
        )
    }
}
