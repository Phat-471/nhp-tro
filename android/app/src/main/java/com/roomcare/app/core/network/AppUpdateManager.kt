package com.roomcare.app.core.network

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import com.roomcare.app.BuildConfig
import com.roomcare.app.core.ui.BusinessException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class DeviceDiagnostics(
    val deviceId: String = "",
    val locale: String = "vi-VN",
    val networkType: String = "",
    val screenResolution: String = "",
    val totalRamMb: Int = 0,
    val availableRamMb: Int = 0,
    val freeStorageMb: Int = 0,
    val cpuAbi: String = "",
    val hardware: String = "",
    val androidSdk: Int = 0,
    val securityPatch: String = "",
    val batteryLevel: Int = -1,
    val isCharging: Boolean = false,
    val appBuildType: String = "",
    val timezone: String = ""
)

object AppUpdateManager {

    fun isDirectApkDownload(url: String): Boolean {
        val path = url.substringBefore("?").trim().lowercase()
        return path.endsWith(".apk")
    }

    suspend fun checkForUpdate(
        serverUrl: String,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        enforceHttps: Boolean = BuildConfig.ENFORCE_HTTPS,
        apiFactory: (String) -> RoomCareApi = { url -> ApiClient.create(url) }
    ): AppVersionResponse {
        val cleanUrl = ApiClient.normalizeBaseUrl(serverUrl)
        if (cleanUrl.isBlank()) {
            throw BusinessException("Chưa cấu hình địa chỉ máy chủ API.")
        }
        if (enforceHttps && !ApiClient.isHttpsUrl(cleanUrl)) {
            throw BusinessException("Phiên bản phát hành chỉ kiểm tra cập nhật qua HTTPS.")
        }
        return try {
            apiFactory(cleanUrl).checkAppVersion(currentVersionCode)
        } catch (raw: Exception) {
            throw ApiErrorParser.parse(raw, "Không thể kiểm tra cập nhật từ máy chủ.")
        }
    }

    fun collectDeviceDiagnostics(context: Context): DeviceDiagnostics {
        val metrics = context.resources.displayMetrics
        val resolution = "${metrics.widthPixels}x${metrics.heightPixels}"
        var totalRamMb = 0
        var availableRamMb = 0
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(0)
            availableRamMb = (memInfo.availMem / (1024L * 1024L)).toInt().coerceAtLeast(0)
        }
        val freeStorageMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBytes / (1024L * 1024L)).toInt().coerceAtLeast(0)
        }.getOrDefault(0)
        val networkType = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            when {
                caps == null -> "offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        }.getOrDefault("")
        val deviceId = runCatching {
            val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty().trim()
            if (raw.isBlank() || raw == "9774d56d682e549c") "" else {
                val bytes = MessageDigest.getInstance("SHA-256").digest("dev:$raw".toByteArray(Charsets.UTF_8))
                bytes.joinToString("") { "%02x".format(it) }.take(32)
            }
        }.getOrDefault("")
        var batteryLevel = -1
        var isCharging = false
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            if (bm != null) {
                val cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (cap in 0..100) batteryLevel = cap
                isCharging = bm.isCharging
            }
        }
        val abi = runCatching { (Build.SUPPORTED_ABIS as Array<String>?)?.firstOrNull().orEmpty() }.getOrDefault("").take(32)
        val hardware = runCatching { "${Build.BRAND.orEmpty()} ${Build.HARDWARE.orEmpty()}".trim() }.getOrDefault("").take(64)
        val sdk = Build.VERSION.SDK_INT
        val patch = runCatching { (Build.VERSION.SECURITY_PATCH as String?).orEmpty() }.getOrDefault("").take(24)
        val buildType = if (BuildConfig.DEBUG) "debug" else "release"
        val timezone = runCatching { TimeZone.getDefault().id }.getOrDefault("").take(48)
        val locale = runCatching { Locale.getDefault().toLanguageTag() }.getOrDefault("vi-VN").ifBlank { "vi-VN" }.take(20)
        return DeviceDiagnostics(
            deviceId = deviceId,
            locale = locale,
            networkType = networkType,
            screenResolution = resolution,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeStorageMb = freeStorageMb,
            cpuAbi = abi,
            hardware = hardware,
            androidSdk = sdk,
            securityPatch = patch,
            batteryLevel = batteryLevel,
            isCharging = isCharging,
            appBuildType = buildType,
            timezone = timezone
        )
    }

    suspend fun sendAnonymousTelemetry(
        serverUrl: String,
        installId: String,
        eventType: String,
        detail: String = "",
        context: Context? = null,
        enforceHttps: Boolean = BuildConfig.ENFORCE_HTTPS,
        apiFactory: (String) -> RoomCareApi = { url -> ApiClient.create(url) }
    ) {
        val cleanUrl = ApiClient.normalizeBaseUrl(serverUrl)
        if (cleanUrl.isBlank()) return
        if (enforceHttps && !ApiClient.isHttpsUrl(cleanUrl)) return

        val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80)
        val osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})".trim().take(40)
        val diag = context?.let { collectDeviceDiagnostics(it) } ?: DeviceDiagnostics(
            locale = runCatching { Locale.getDefault().toLanguageTag() }.getOrDefault("vi-VN").ifBlank { "vi-VN" }.take(20),
            cpuAbi = runCatching { (Build.SUPPORTED_ABIS as Array<String>?)?.firstOrNull().orEmpty() }.getOrDefault("").take(32),
            androidSdk = Build.VERSION.SDK_INT,
            appBuildType = if (BuildConfig.DEBUG) "debug" else "release",
            timezone = runCatching { TimeZone.getDefault().id }.getOrDefault("").take(48)
        )

        runCatching {
            apiFactory(cleanUrl).recordTelemetry(
                TelemetryRequest(
                    installId = installId,
                    deviceId = diag.deviceId,
                    eventType = eventType,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    appVersionName = BuildConfig.VERSION_NAME,
                    deviceModel = deviceModel,
                    osVersion = osVersion,
                    locale = diag.locale,
                    networkType = diag.networkType,
                    screenResolution = diag.screenResolution,
                    totalRamMb = diag.totalRamMb,
                    availableRamMb = diag.availableRamMb,
                    freeStorageMb = diag.freeStorageMb,
                    cpuAbi = diag.cpuAbi,
                    hardware = diag.hardware,
                    androidSdk = diag.androidSdk,
                    securityPatch = diag.securityPatch,
                    batteryLevel = diag.batteryLevel,
                    isCharging = diag.isCharging,
                    appBuildType = diag.appBuildType,
                    timezone = diag.timezone,
                    detail = detail.take(240)
                )
            )
        }
    }

    suspend fun reportAnonymousError(
        serverUrl: String,
        installId: String,
        source: String,
        error: Throwable,
        context: Context? = null
    ) {
        val codePart = if (error is ApiHttpException) {
            "HTTP_${error.statusCode}_${error.errorCode.ifBlank { "ERR" }}"
        } else {
            error::class.java.simpleName.ifBlank { "Exception" }
        }
        val cleanSource = source.trim().take(48)
        sendAnonymousTelemetry(
            serverUrl = serverUrl,
            installId = installId,
            eventType = "error",
            detail = "[$cleanSource] $codePart",
            context = context
        )
    }

    suspend fun downloadApkAndVerify(
        context: Context,
        downloadUrl: String,
        expectedSha256: String,
        enforceHttps: Boolean = BuildConfig.ENFORCE_HTTPS,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (enforceHttps && !ApiClient.isHttpsUrl(downloadUrl)) {
            throw BusinessException("Liên kết tải bản cập nhật phải dùng HTTPS.")
        }

        val updatesDir = File(context.cacheDir, "apk_updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "nhptro_update.apk")

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        val req = Request.Builder().url(downloadUrl).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw BusinessException("Không tải được file cập nhật (HTTP ${resp.code}).")
            }
            val body = resp.body ?: throw BusinessException("File cập nhật trống.")
            val totalBytes = body.contentLength()
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8192)
            var downloaded = 0L

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }

            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            val cleanExpected = expectedSha256.trim().lowercase()
            if (cleanExpected.isNotBlank() && actualHex != cleanExpected) {
                targetFile.delete()
                throw BusinessException("File cập nhật không khớp mã kiểm tra SHA-256.")
            }
        }
        targetFile
    }

    suspend fun getCachedValidApk(
        context: Context,
        expectedSha256: String
    ): File? = withContext(Dispatchers.IO) {
        val targetFile = File(File(context.cacheDir, "apk_updates"), "nhptro_update.apk")
        if (!targetFile.exists() || targetFile.length() == 0L) return@withContext null
        val cleanExpected = expectedSha256.trim().lowercase()
        if (cleanExpected.isBlank()) return@withContext targetFile

        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        targetFile.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
        if (actualHex == cleanExpected) targetFile else null
    }

    fun launchUpdateAction(
        context: Context,
        apkFile: File? = null,
        externalUrl: String = ""
    ) {
        if (apkFile != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            return
        }

        if (externalUrl.isNotBlank()) {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(viewIntent)
        }
    }
}
