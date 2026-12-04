package net.ankio.ledger.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import net.ankio.ledger.BuildConfig
import net.ankio.ledger.LedgerApp
import net.ankio.ledger.core.AppUpdateSpec
import net.ankio.ledger.ui.MainActivity
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Application-owned jobs survive page changes and removal from recent tasks. */
class AppUpdates(private val app: LedgerApp) {
    private val prefs = app.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val directory = File(app.cacheDir, "app-updates").apply { mkdirs() }
    private val apk = File(directory, "update.apk")
    @Volatile private var spec: AppUpdateSpec? = null
    private var job: Job? = null
    private var lastAutomaticAttempt = 0L
    val state = MutableStateFlow(JSONObject().put("status", "idle").toString())

    init {
        // Changing unknown-app install permission can kill the process before returning.
        val saved = prefs.getString("pending_update", null)
        if (saved != null) {
            val pending = runCatching { parse(JSONObject(saved)).validate(Build.VERSION.SDK_INT) }.getOrNull()
            if (pending != null && pending.newerThan(BuildConfig.VERSION_CODE.toLong())) {
                spec = pending
                job = app.scope.launch {
                    publish("verifying")
                    if (runCatching { verify(apk, pending) }.isSuccess) publish("ready")
                    else publish("downloadError", "更新文件需要重新下载")
                }
            } else {
                prefs.edit().remove("pending_update").apply()
            }
        }
    }

    fun snapshot(): String = JSONObject(state.value)
        .put("currentVersion", BuildConfig.VERSION_NAME)
        .put("autoCheck", prefs.getBoolean("auto_check", true)).toString()

    fun setAutomatic(enabled: Boolean) {
        prefs.edit().putBoolean("auto_check", enabled).apply()
        state.value = JSONObject(state.value).put("autoCheck", enabled).toString()
    }

    @Synchronized fun check(automatic: Boolean = false) {
        if (job?.isActive == true) return
        val now = System.currentTimeMillis()
        if (automatic) {
            if (!prefs.getBoolean("auto_check", true) || spec != null) return
            // A failed launch check retries on a later visit, at most once per hour.
            if (now - lastAutomaticAttempt in 0 until 60 * 60 * 1000L) return
            if (now - prefs.getLong("last_success", 0) in 0 until 24 * 60 * 60 * 1000L) return
            lastAutomaticAttempt = now
        }
        job = app.scope.launch {
            publish("checking")
            try {
                var failure: Exception? = null
                var found: AppUpdateSpec? = null
                for (url in AppUpdateSpec.sources("${AppUpdateSpec.RELEASE_BASE}/latest/download/latest.json")) {
                    try {
                        val connection = connect(url, 7000)
                        val text = try {
                            connection.inputStream.use { input ->
                                val output = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(4096)
                                while (output.size() <= 65536) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                }
                                val data = output.toByteArray()
                                require(data.size <= 65536) { "更新清单过大" }
                                data.toString(Charsets.UTF_8)
                            }
                        } finally { connection.disconnect() }
                        found = parse(JSONObject(text)).validate(Build.VERSION.SDK_INT)
                        break
                    } catch (error: Exception) { failure = error }
                }
                val available = found ?: throw (failure ?: IllegalStateException("无法获取更新清单"))
                prefs.edit().putLong("last_success", System.currentTimeMillis()).apply()
                spec = available.takeIf { it.newerThan(BuildConfig.VERSION_CODE.toLong()) }
                publish(if (spec == null) "latest" else "available")
            } catch (_: Exception) {
                publish("error", "暂时无法检查更新，请检查网络后重试")
            }
        }
    }

    @Synchronized fun download() {
        if (job?.isActive == true) return
        val update = spec ?: return
        job = app.scope.launch {
            val partial = File(directory, "update.part")
            publish("downloading", progress = 0)
            try {
                if (apk.isFile && runCatching { verify(apk, update) }.isSuccess) {
                    remember(update)
                    publish("ready"); return@launch
                }
                var complete = false
                for (url in AppUpdateSpec.sources(update.apkUrl)) {
                    try {
                        val connection = connect(url, 25000)
                        try {
                            val length = connection.contentLengthLong
                            require(length == -1L || length == update.bytes) { "下载文件大小不符" }
                            connection.inputStream.use { input ->
                                partial.outputStream().use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    var received = 0L
                                    var shown = -1
                                    val started = android.os.SystemClock.elapsedRealtime()
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        check(android.os.SystemClock.elapsedRealtime() - started < 10 * 60 * 1000L) { "下载超时" }
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        received += count
                                        require(received <= update.bytes) { "下载文件超出预期大小" }
                                        output.write(buffer, 0, count)
                                        val percent = (received * 100 / update.bytes).toInt()
                                        if (percent != shown) { shown = percent; publish("downloading", progress = percent) }
                                    }
                                }
                            }
                        } finally { connection.disconnect() }
                        publish("verifying")
                        verify(partial, update)
                        check(!apk.exists() || apk.delete()) { "无法替换旧更新文件" }
                        check(partial.renameTo(apk)) { "无法保存更新文件" }
                        remember(update)
                        complete = true
                        break
                    } catch (error: CancellationException) { throw error }
                    catch (_: Exception) { partial.delete(); publish("downloading", progress = 0) }
                }
                check(complete) { "下载或校验失败，请更换网络后重试" }
                publish("ready")
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { publish("downloadError", "下载或校验失败，请更换网络后重试") }
            finally { partial.delete() }
        }
    }

    @Synchronized fun install(activity: MainActivity) {
        if (job?.isActive == true) return
        val update = spec ?: return
        job = app.scope.launch {
            publish("verifying")
            try {
                verify(apk, update)
                withContext(Dispatchers.Main) {
                    if (activity.isDestroyed || activity.isFinishing) { publish("ready"); return@withContext }
                    if (!app.packageManager.canRequestPackageInstalls()) {
                        publish("permission", "请允许 My wallet 安装应用，返回后点击“继续安装”")
                        activity.startActivityForResult(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${app.packageName}")), 713)
                    } else {
                        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", apk)
                        activity.startActivityForResult(Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), 714)
                        publish("ready", "已打开系统安装界面；取消后可再次安装")
                    }
                }
            } catch (_: Exception) { publish("downloadError", "无法安装更新，请重新下载或检查安装权限") }
        }
    }

    internal fun verify(file: File, update: AppUpdateSpec) {
        update.validate(Build.VERSION.SDK_INT)
        require(update.newerThan(BuildConfig.VERSION_CODE.toLong())) { "禁止安装旧版本" }
        require(file.isFile && file.length() == update.bytes) { "更新文件不完整" }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        require(digest.digest().joinToString("") { "%02x".format(it) } == update.sha256) { "更新文件校验失败" }
        val pm = app.packageManager
        val downloaded = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: error("无效的 Android 安装包")
        verifyArchive(downloaded, update)
    }

    internal fun verifyArchive(downloaded: android.content.pm.PackageInfo, update: AppUpdateSpec) {
        val pm = app.packageManager
        val installed = pm.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        require(downloaded.packageName == app.packageName && downloaded.longVersionCode == update.versionCode &&
            downloaded.versionName == update.versionName && downloaded.applicationInfo!!.minSdkVersion <= Build.VERSION.SDK_INT) {
            "安装包版本或包名不符"
        }
        val trusted = installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        val received = downloaded.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        require(!trusted.isNullOrEmpty() && trusted == received) { "更新包签名不匹配" }
    }

    private fun publish(status: String, message: String = "", progress: Int = 0) {
        state.value = JSONObject().put("status", status).put("message", message).put("progress", progress).apply {
            spec?.let { put("version", it.versionName); put("notes", it.notes); put("bytes", it.bytes) }
        }.toString()
    }

    private fun remember(update: AppUpdateSpec) {
        val metadata = JSONObject().put("schemaVersion", 1).put("versionName", update.versionName)
            .put("versionCode", update.versionCode).put("bytes", update.bytes).put("sha256", update.sha256)
            .put("apkUrl", update.apkUrl).put("notes", update.notes).put("minSdk", update.minSdk)
            .put("packageName", update.packageName).put("abi", update.abi)
        check(prefs.edit().putString("pending_update", metadata.toString()).commit()) { "无法保存更新状态" }
    }

    private fun connect(address: String, readTimeout: Int): HttpURLConnection {
        var url = URL(address)
        repeat(6) {
            require(url.protocol == "https" && url.userInfo == null) { "更新连接不安全" }
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 4000
            connection.readTimeout = readTimeout
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "My-wallet/${BuildConfig.VERSION_NAME}")
            try {
                val code = connection.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val next = connection.getHeaderField("Location") ?: error("更新地址重定向失败")
                    url = URL(url, next)
                    connection.disconnect()
                } else {
                    require(code == 200) { "更新服务暂时不可用" }
                    return connection
                }
            } catch (error: Exception) { connection.disconnect(); throw error }
        }
        error("更新地址重定向过多")
    }

    internal companion object {
        fun parse(json: JSONObject): AppUpdateSpec {
            require(json.getInt("schemaVersion") == 1) { "不支持的更新清单" }
            return AppUpdateSpec(json.getString("versionName"), json.getLong("versionCode"), json.getLong("bytes"),
                json.getString("sha256"), json.getString("apkUrl"), json.getString("notes"),
                json.getInt("minSdk"), json.getString("packageName"), json.getString("abi"))
        }
    }
}
