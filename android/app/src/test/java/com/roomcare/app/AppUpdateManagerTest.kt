package com.roomcare.app

import com.roomcare.app.core.network.ApiClient
import com.roomcare.app.core.network.AppUpdateManager
import com.roomcare.app.core.ui.BusinessException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class AppUpdateManagerTest {

    @Test
    fun checkForUpdate_parsesVersionAndRejectsHttpInReleaseMode() = runBlocking<Unit> {
        val capturedPath = AtomicReference("")
        val api = ApiClient.create(
            baseUrl = "https://api.nhptro.vn/",
            customClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    capturedPath.set("${req.url.encodedPath}?${req.url.encodedQuery}")
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"update_available":true,"latest_version_code":2,"latest_version_name":"1.1.0","download_url":"https://api.nhptro.vn/downloads/nhptro-1.1.0.apk","sha256":"abc","release_notes":"Cập nhật mới","is_mandatory":true}"""
                                .toResponseBody("application/json; charset=utf-8".toMediaType())
                        )
                        .build()
                })
                .build()
        )

        val info = AppUpdateManager.checkForUpdate(
            serverUrl = "https://api.nhptro.vn/",
            currentVersionCode = 1,
            enforceHttps = true,
            apiFactory = { api }
        )

        assertTrue(info.updateAvailable)
        assertEquals(2, info.latestVersionCode)
        assertEquals("1.1.0", info.latestVersionName)
        assertTrue(info.isMandatory)
        assertEquals("/api/v1/app/version?current_code=1", capturedPath.get())

        try {
            AppUpdateManager.checkForUpdate(
                serverUrl = "http://127.0.0.1:8080/",
                currentVersionCode = 1,
                enforceHttps = true,
                apiFactory = { api }
            )
            fail("Expected HTTP URL to be rejected when enforceHttps=true")
        } catch (_: BusinessException) {
            // Expected
        }
    }

    @Test
    fun isDirectApkDownload_andTelemetryPayload_workCleanly() = runBlocking<Unit> {
        assertTrue(AppUpdateManager.isDirectApkDownload("https://api.nhptro.vn/releases/nhptro.apk"))
        assertTrue(AppUpdateManager.isDirectApkDownload("https://api.nhptro.vn/releases/nhptro.apk?v=2"))
        assertFalse(AppUpdateManager.isDirectApkDownload("https://play.google.com/store/apps/details?id=com.roomcare.app"))

        val recordedEvent = AtomicReference("")
        val recordedBody = AtomicReference("")
        val api = ApiClient.create(
            baseUrl = "https://api.nhptro.vn/",
            customClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    recordedEvent.set(req.url.encodedPath)
                    val buf = okio.Buffer()
                    req.body?.writeTo(buf)
                    recordedBody.set(buf.readUtf8())
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(201)
                        .message("Created")
                        .body("""{"status":"recorded"}""".toResponseBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                })
                .build()
        )

        AppUpdateManager.sendAnonymousTelemetry(
            serverUrl = "https://api.nhptro.vn/",
            installId = "11111111-1111-1111-1111-111111111111",
            eventType = "app_open",
            enforceHttps = true,
            apiFactory = { api }
        )
        assertEquals("/api/v1/app/telemetry", recordedEvent.get())
        assertTrue(recordedBody.get().contains("\"timezone\""))
        assertTrue(recordedBody.get().contains("\"network_type\""))
    }
}
