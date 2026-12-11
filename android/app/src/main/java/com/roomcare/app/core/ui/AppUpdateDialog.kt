package com.roomcare.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.roomcare.app.BuildConfig
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.network.AppUpdateManager
import com.roomcare.app.core.network.AppVersionResponse
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
    release: AppVersionResponse,
    sessionStore: SessionStore,
    serverUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!release.isMandatory && !isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !release.isMandatory && !isDownloading,
            dismissOnClickOutside = !release.isMandatory && !isDownloading
        ),
        title = {
            Text("Có phiên bản mới (${release.latestVersionName})", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = release.releaseNotes.ifBlank { "Cải thiện hiệu năng, bảo mật và sửa lỗi vận hành." },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (release.isMandatory) {
                    Text(
                        text = "Đây là bản cập nhật bắt buộc để tiếp tục sử dụng ổn định.",
                        color = RoomCareColors.WarningText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isDownloading) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Đang tải gói cài đặt: ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isDownloading,
                onClick = {
                    errorMsg = null
                    scope.launch {
                        val installId = sessionStore.getOrCreateInstallId()
                        AppUpdateManager.sendAnonymousTelemetry(
                            serverUrl = serverUrl,
                            installId = installId,
                            eventType = "download_apk",
                            detail = "target=${release.latestVersionCode}",
                            context = context
                        )
                        if (AppUpdateManager.isDirectApkDownload(release.downloadUrl)) {
                            isDownloading = true
                            try {
                                val cached = AppUpdateManager.getCachedValidApk(context, release.sha256)
                                val file = cached ?: AppUpdateManager.downloadApkAndVerify(
                                    context = context,
                                    downloadUrl = release.downloadUrl,
                                    expectedSha256 = release.sha256,
                                    enforceHttps = BuildConfig.ENFORCE_HTTPS,
                                    onProgress = { progress = it }
                                )
                                AppUpdateManager.sendAnonymousTelemetry(
                                    serverUrl = serverUrl,
                                    installId = installId,
                                    eventType = "update_started",
                                    detail = "target=${release.latestVersionCode}",
                                    context = context
                                )
                                AppUpdateManager.launchUpdateAction(context, apkFile = file)
                            } catch (e: Exception) {
                                errorMsg = toUserFriendlyError(e, "Không thể tải bản cập nhật. Vui lòng thử lại.")
                                AppUpdateManager.reportAnonymousError(
                                    serverUrl = serverUrl,
                                    installId = installId,
                                    source = "AppUpdateDialog",
                                    error = e,
                                    context = context
                                )
                            } finally {
                                isDownloading = false
                            }
                        } else {
                            AppUpdateManager.launchUpdateAction(context, externalUrl = release.downloadUrl)
                            if (!release.isMandatory) onDismiss()
                        }
                    }
                }
            ) {
                Text(if (isDownloading) "Đang tải..." else "Cập nhật ngay")
            }
        },
        dismissButton = {
            if (!release.isMandatory && !isDownloading) {
                TextButton(onClick = onDismiss) { Text("Để sau") }
            }
        }
    )
}
