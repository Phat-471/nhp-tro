package com.roomcare.app.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.roomcare.app.BuildConfig
import com.roomcare.app.R
import com.roomcare.app.core.local.BackupCrypto
import com.roomcare.app.core.local.BackupPreview
import com.roomcare.app.core.local.BiometricCredentials
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.ServiceEntity
import com.roomcare.app.core.network.AppUpdateManager
import com.roomcare.app.core.network.AppVersionResponse
import com.roomcare.app.core.network.OrgSettingsDto
import com.roomcare.app.core.ui.AppUpdateDialog
import com.roomcare.app.core.ui.BiometricHelper
import com.roomcare.app.core.ui.BusinessException
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.ScreenSkeletonList
import com.roomcare.app.core.ui.VietnamBanks
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.core.worker.BillingReminderWorker
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private enum class SettingsSubPage {
    MENU, BILLING_UTILITIES, SERVICES, BANK_QR, BACKUP_RESTORE, SECURITY_SYNC, ABOUT
}

@Composable
fun SettingsScreen(
    repo: LocalRoomCareRepository,
    sessionStore: SessionStore,
    session: UserSession,
    onOpenStaff: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenNotifications: () -> Unit,
    onLogout: () -> Unit
) {
    var subPage by remember { mutableStateOf(SettingsSubPage.MENU) }

    BackHandler(enabled = subPage != SettingsSubPage.MENU) {
        subPage = SettingsSubPage.MENU
    }

    AnimatedContent(targetState = subPage, label = "settings_nav") { page ->
        when (page) {
            SettingsSubPage.MENU -> SettingsMenuPage(
                session = session,
                onOpenStaff = onOpenStaff,
                onOpenMaintenance = onOpenMaintenance,
                onOpenUtilities = { subPage = SettingsSubPage.BILLING_UTILITIES },
                onOpenServices = { subPage = SettingsSubPage.SERVICES },
                onOpenBankQr = { subPage = SettingsSubPage.BANK_QR },
                onOpenBackup = { subPage = SettingsSubPage.BACKUP_RESTORE },
                onOpenSecuritySync = { subPage = SettingsSubPage.SECURITY_SYNC },
                onOpenNotifications = onOpenNotifications,
                onOpenAbout = { subPage = SettingsSubPage.ABOUT },
                onLogout = onLogout
            )
            SettingsSubPage.BILLING_UTILITIES, SettingsSubPage.BANK_QR -> SettingsDetailConfigPage(
                repo = repo,
                session = session,
                isBankOnly = page == SettingsSubPage.BANK_QR,
                onBack = { subPage = SettingsSubPage.MENU }
            )
            SettingsSubPage.SERVICES -> ServicesConfigPage(
                repo = repo,
                session = session,
                onBack = { subPage = SettingsSubPage.MENU }
            )
            SettingsSubPage.BACKUP_RESTORE -> BackupRestorePage(
                repo = repo,
                session = session,
                onBack = { subPage = SettingsSubPage.MENU }
            )
            SettingsSubPage.SECURITY_SYNC -> SecurityAndSyncPage(
                repo = repo,
                sessionStore = sessionStore,
                session = session,
                onBack = { subPage = SettingsSubPage.MENU }
            )
            SettingsSubPage.ABOUT -> Scaffold(
                containerColor = RoomCareColors.Background,
                topBar = { NavyTopBar(title = "Giới thiệu ứng dụng", onBack = { subPage = SettingsSubPage.MENU }) }
            ) { innerPadding ->
                val aboutScope = rememberCoroutineScope()
                var checkingUpdate by remember { mutableStateOf(false) }
                var updateMsg by remember { mutableStateOf<String?>(null) }
                var availableRelease by remember { mutableStateOf<AppVersionResponse?>(null) }

                Column(
                    modifier = Modifier.padding(innerPadding).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NhpCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("NHP Trọ — Phiên bản ${BuildConfig.VERSION_NAME} (mã ${BuildConfig.VERSION_CODE})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("Ứng dụng quản lý nhà trọ thuộc hệ sinh thái NHP.", color = RoomCareColors.TextSecondary)
                            Text("Đơn giản · Hiệu quả · Tin cậy", color = RoomCareColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                enabled = !checkingUpdate,
                                onClick = {
                                    checkingUpdate = true
                                    updateMsg = null
                                    aboutScope.launch {
                                        try {
                                            val info = AppUpdateManager.checkForUpdate(session.serverUrl)
                                            if (info.updateAvailable) {
                                                availableRelease = info
                                            } else {
                                                updateMsg = "Bạn đang sử dụng phiên bản mới nhất."
                                            }
                                        } catch (e: Exception) {
                                            updateMsg = toUserFriendlyError(e, "Không thể kiểm tra cập nhật lúc này.")
                                        } finally {
                                            checkingUpdate = false
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (checkingUpdate) "Đang kiểm tra..." else "Kiểm tra cập nhật ứng dụng")
                            }
                            if (updateMsg != null) {
                                Text(updateMsg!!, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                            }
                        }
                    }
                }
                if (availableRelease != null) {
                    AppUpdateDialog(
                        release = availableRelease!!,
                        sessionStore = sessionStore,
                        serverUrl = session.serverUrl,
                        onDismiss = { availableRelease = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuPage(
    session: UserSession,
    onOpenStaff: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenUtilities: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenBankQr: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSecuritySync: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAbout: () -> Unit,
    onLogout: () -> Unit
) {
    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Cài đặt") }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(54.dp).clip(CircleShape).background(RoomCareColors.PrimarySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(session.fullName.ifBlank { "Chủ trọ" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        val roleLabel = when (session.role) {
                            "tenant" -> "Người thuê"
                            "staff" -> "Nhân viên"
                            else -> "Chủ trọ"
                        }
                        Text(
                            "$roleLabel · ${session.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RoomCareColors.TextSecondary
                        )
                    }
                }
            }

            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    if (session.role == "owner") {
                        SettingsMenuItem(
                            icon = Icons.Filled.Group,
                            iconTint = Color(0xFF5E35B1),
                            iconBg = Color(0xFFEDE7F6),
                            label = "Nhân viên & Phân quyền",
                            onClick = onOpenStaff
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        SettingsMenuItem(
                            icon = Icons.Filled.Bolt,
                            iconTint = RoomCareColors.WarningText,
                            iconBg = RoomCareColors.WarningBg,
                            label = "Giá điện, nước & ngày chốt",
                            onClick = onOpenUtilities
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        SettingsMenuItem(
                            icon = Icons.Filled.Build,
                            iconTint = RoomCareColors.SuccessText,
                            iconBg = RoomCareColors.SuccessBg,
                            label = "Dịch vụ & đơn giá (Rác, Wifi, Xe)",
                            onClick = onOpenServices
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        SettingsMenuItem(
                            icon = Icons.Filled.AccountBalance,
                            iconTint = RoomCareColors.PrimaryBlue,
                            iconBg = RoomCareColors.PrimarySoft,
                            label = "Ngân hàng nhận chuyển khoản (QR)",
                            onClick = onOpenBankQr
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        SettingsMenuItem(
                            icon = Icons.Filled.Backup,
                            iconTint = Color(0xFF00796B),
                            iconBg = Color(0xFFE0F2F1),
                            label = "Sao lưu, Khôi phục & Nhắc lịch",
                            onClick = onOpenBackup
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                    }
                    if (session.role == "tenant" || session.hasPermission("maintenance")) {
                        SettingsMenuItem(
                            icon = Icons.Filled.Handyman,
                            iconTint = RoomCareColors.WarningText,
                            iconBg = RoomCareColors.WarningBg,
                            label = "Yêu cầu sửa chữa",
                            onClick = onOpenMaintenance
                        )
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                    }
                    SettingsMenuItem(
                        icon = Icons.Filled.Fingerprint,
                        iconTint = RoomCareColors.PrimaryBlue,
                        iconBg = RoomCareColors.PrimarySoft,
                        label = "Bảo mật sinh trắc học & Máy chủ",
                        onClick = onOpenSecuritySync
                    )
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    SettingsMenuItem(
                        icon = Icons.Filled.Notifications,
                        iconTint = Color(0xFF6A1B9A),
                        iconBg = Color(0xFFF3E5F5),
                        label = "Thông báo",
                        onClick = onOpenNotifications
                    )
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    SettingsMenuItem(
                        icon = Icons.Filled.Info,
                        iconTint = Color(0xFF00838F),
                        iconBg = Color(0xFFE0F7FA),
                        label = "Giới thiệu ứng dụng",
                        onClick = onOpenAbout
                    )
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    SettingsMenuItem(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        iconTint = RoomCareColors.ErrorText,
                        iconBg = RoomCareColors.ErrorBg,
                        label = "Đăng xuất",
                        onClick = onLogout,
                        isDanger = true
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuItem(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    label: String,
    onClick: () -> Unit,
    isDanger: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                color = if (isDanger) RoomCareColors.ErrorText else RoomCareColors.TextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = "Mở $label", tint = RoomCareColors.TextSecondary)
    }
}

@Composable
private fun BackupRestorePage(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }
    var restoreEncrypted by remember { mutableStateOf(false) }
    var restorePreview by remember { mutableStateOf<BackupPreview?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreDialogError by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            BillingReminderWorker.scheduleDaily(context)
            BillingReminderWorker.triggerTestNow(context)
            isError = false
            message = "Đã bật nhắc lịch hàng ngày và gửi thông báo thử!"
        } else {
            isError = true
            message = "Chưa được cấp quyền Thông báo trên Android"
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val content = repo.exportBackupContent(session.organizationId, exportPassword)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    isError = false
                    message = if (exportPassword.isNotBlank()) {
                        "Đã xuất file sao lưu có mã hóa thành công!"
                    } else {
                        "Đã xuất file sao lưu thành công!"
                    }
                } catch (e: Exception) {
                    isError = true
                    message = toUserFriendlyError(e, "Không thể xuất file sao lưu. Vui lòng thử lại.")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw BusinessException("Không thể đọc nội dung file đã chọn")
                    val encrypted = BackupCrypto.isEncryptedBackup(raw.trim())
                    restoreEncrypted = encrypted
                    restorePassword = ""
                    restoreDialogError = null
                    if (encrypted) {
                        restorePreview = null
                        pendingRestoreRaw = raw
                    } else {
                        restorePreview = repo.inspectBackupContent(raw)
                        pendingRestoreRaw = raw
                    }
                } catch (e: Exception) {
                    isError = true
                    message = toUserFriendlyError(e, "File sao lưu không hợp lệ hoặc bị hỏng.")
                }
            }
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Sao lưu & Khôi phục", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Bảo vệ sổ sách nhà trọ", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Xuất toàn bộ phòng, thành viên, hợp đồng, chỉ số và hóa đơn ra file .json được mã hóa AES-256-GCM để bảo vệ CCCD và hợp đồng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text(stringResource(R.string.backup_export_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            try {
                                BackupCrypto.validateBackupPassword(exportPassword)
                                exportLauncher.launch("nhp_tro_backup.json")
                            } catch (e: Exception) {
                                isError = true
                                message = toUserFriendlyError(e, "Mật khẩu sao lưu không đủ mạnh.")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Xuất file sao lưu có mã hóa (.json)")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Khôi phục từ file sao lưu")
                    }
                }
            }
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Nhắc lịch tự động", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tự động nhắc chủ trọ vào ngày chốt hóa đơn hàng tháng hoặc khi có phòng chưa thanh toán.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                BillingReminderWorker.scheduleDaily(context)
                                BillingReminderWorker.triggerTestNow(context)
                                isError = false
                                message = "Đã bật nhắc lịch hàng ngày và gửi thông báo thử!"
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Bật nhắc lịch & Gửi thông báo thử")
                    }
                }
            }
            if (message != null) {
                Text(
                    text = message!!,
                    color = if (isError) RoomCareColors.ErrorText else RoomCareColors.SuccessText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (pendingRestoreRaw != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreRaw = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.backup_restore_warning),
                        color = RoomCareColors.WarningText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    restorePreview?.let { preview ->
                        Text("Tổ chức: ${preview.orgName}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Số phòng: ${preview.roomCount} · Hóa đơn: ${preview.invoiceCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RoomCareColors.TextSecondary
                        )
                    }
                    if (restoreEncrypted) {
                        OutlinedTextField(
                            value = restorePassword,
                            onValueChange = {
                                restorePassword = it
                                restoreDialogError = null
                            },
                            label = { Text("Mật khẩu giải mã *") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (restoreDialogError != null) {
                        Text(restoreDialogError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        try {
                            val count = repo.importBackupContent(
                                targetOrgId = session.organizationId,
                                rawContent = pendingRestoreRaw!!,
                                password = restorePassword
                            )
                            pendingRestoreRaw = null
                            isError = false
                            message = "Đã khôi phục thành công ($count phòng)!"
                        } catch (e: Exception) {
                            restoreDialogError = toUserFriendlyError(e, "Không thể khôi phục từ file sao lưu.")
                        }
                    }
                }) { Text("Xác nhận khôi phục") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreRaw = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun SecurityAndSyncPage(
    repo: LocalRoomCareRepository,
    sessionStore: SessionStore,
    session: UserSession,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? FragmentActivity
    val visibleInitialUrl = remember(session.serverUrl) {
        if (BuildConfig.ENFORCE_HTTPS && !session.serverUrl.startsWith("https://")) "" else session.serverUrl
    }
    var serverUrl by remember(visibleInitialUrl) { mutableStateOf(visibleInitialUrl) }
    var pendingCount by remember { mutableIntStateOf(0) }
    var biometricMsg by remember { mutableStateOf<String?>(null) }
    var serverStatus by remember { mutableStateOf<String?>(null) }
    var isSyncSuccess by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }

    LaunchedEffect(session.organizationId) {
        pendingCount = repo.pendingSyncCount(session.organizationId)
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Bảo mật & Máy chủ", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Khóa & Đăng nhập bằng Vân tay / Khuôn mặt", fontWeight = FontWeight.Bold)
                            Text(
                                "Xác thực sinh trắc học khi mở lại app hoặc đăng nhập nhanh.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoomCareColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = session.biometricEnabled,
                            onCheckedChange = { enabled ->
                                biometricMsg = null
                                if (!enabled) {
                                    scope.launch {
                                        sessionStore.setBiometricEnabled(false)
                                        biometricMsg = "Đã tắt xác thực sinh trắc học."
                                    }
                                    return@Switch
                                }
                                if (activity == null) {
                                    biometricMsg = "Không thể khởi tạo màn hình xác thực."
                                    return@Switch
                                }
                                BiometricHelper.authenticate(
                                    activity = activity,
                                    title = "Kích hoạt Sinh trắc học",
                                    subtitle = "Xác thực vân tay hoặc khuôn mặt để bật tính năng này",
                                    onSuccess = {
                                        scope.launch {
                                            sessionStore.setBiometricEnabled(true)
                                            sessionStore.saveBiometricCredentials(
                                                BiometricCredentials(
                                                    phone = session.phone,
                                                    accessToken = session.accessToken,
                                                    userId = session.userId,
                                                    organizationId = session.organizationId,
                                                    fullName = session.fullName,
                                                    role = session.role,
                                                    permissions = session.permissions
                                                )
                                            )
                                            biometricMsg = "Đã bật sinh trắc học thành công!"
                                        }
                                    },
                                    onError = { err ->
                                        biometricMsg = err
                                    }
                                )
                            }
                        )
                    }
                    if (biometricMsg != null) {
                        Text(
                            text = biometricMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (biometricMsg!!.startsWith("Đã bật")) RoomCareColors.SuccessText else RoomCareColors.ErrorText
                        )
                    }
                }
            }

            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, tint = RoomCareColors.PrimaryBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kết nối Máy chủ Backend Go", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        if (BuildConfig.ENFORCE_HTTPS) {
                            "Chế độ phát hành: bắt buộc HTTPS và xác thực giao dịch qua máy chủ. Hàng đợi chờ đồng bộ: $pendingCount mục."
                        } else {
                            "Hỗ trợ chạy offline SQLite và đồng bộ hai chiều với Go API. Hàng đợi chờ đồng bộ: $pendingCount mục."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text(if (BuildConfig.ENFORCE_HTTPS) "Địa chỉ API Server (HTTPS)" else "Địa chỉ API Server") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isTesting && !isSyncing,
                        onClick = {
                            isSyncing = true
                            serverStatus = null
                            scope.launch {
                                try {
                                    if (serverUrl.isNotBlank()) {
                                        sessionStore.setServerUrl(serverUrl)
                                    }
                                    val report = repo.syncNow()
                                    pendingCount = report.remainingOutbox
                                    isSyncSuccess = true
                                    serverStatus = "Đồng bộ xong: đẩy ${report.pushedCount} thay đổi, tải ${report.pulledRooms} phòng & ${report.pulledInvoices} hóa đơn" +
                                        if (report.conflictsResolved > 0) " (đã xử lý ${report.conflictsResolved} xung đột)" else ""
                                } catch (e: Exception) {
                                    isSyncSuccess = false
                                    serverStatus = toUserFriendlyError(e, "Không thể đồng bộ dữ liệu. Vui lòng thử lại.")
                                    pendingCount = repo.pendingSyncCount(session.organizationId)
                                } finally {
                                    isSyncing = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isSyncing) "Đang đồng bộ dữ liệu..." else "Đồng bộ dữ liệu ngay")
                    }
                    OutlinedButton(
                        enabled = !isTesting && !isSyncing,
                        onClick = {
                            isTesting = true
                            serverStatus = null
                            scope.launch {
                                try {
                                    sessionStore.setServerUrl(serverUrl)
                                    val normalized = if (serverUrl.trim().endsWith("/")) serverUrl.trim() else "${serverUrl.trim()}/"
                                    val msg = checkHealthz(normalized)
                                    isSyncSuccess = msg.startsWith("Kết nối thành công")
                                    serverStatus = msg
                                } catch (e: Exception) {
                                    isSyncSuccess = false
                                    serverStatus = toUserFriendlyError(e, "Địa chỉ máy chủ không hợp lệ.")
                                } finally {
                                    isTesting = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isTesting) "Đang kiểm tra..." else "Lưu & Kiểm tra kết nối (/healthz)")
                    }
                    if (serverStatus != null) {
                        Text(
                            text = serverStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSyncSuccess) RoomCareColors.SuccessText else RoomCareColors.WarningText
                        )
                    }
                }
            }
        }
    }
}

private suspend fun checkHealthz(baseUrl: String): String = withContext(Dispatchers.IO) {
    return@withContext try {
        val client = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).build()
        val req = Request.Builder().url("${baseUrl}healthz").get().build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) "Kết nối thành công (HTTP ${resp.code})"
            else "Server phản hồi mã lỗi HTTP ${resp.code}"
        }
    } catch (e: Exception) {
        toUserFriendlyError(e, "Chưa kết nối được Server. Vui lòng kiểm tra địa chỉ URL hoặc mạng.")
    }
}

@Composable
private fun ServicesConfigPage(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf<List<ServiceEntity>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }

    fun load() {
        scope.launch { services = repo.listServices(session.organizationId) }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = {
            NavyTopBar(
                title = "Dịch vụ & Đơn giá",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAdd = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Thêm dịch vụ", tint = Color.White)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Các dịch vụ đang bật sẽ được tự động cộng vào hóa đơn khi lập.",
                style = MaterialTheme.typography.bodySmall,
                color = RoomCareColors.TextSecondary
            )
            if (services.isEmpty()) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Chưa có dịch vụ nào (Rác, Wifi, Gửi xe...)", color = RoomCareColors.TextSecondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { showAdd = true }) { Text("Thêm dịch vụ đầu tiên") }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(services, key = { it.id }) { svc ->
                        val modeLabel = when (svc.pricingMode) {
                            "per_person" -> "Theo đầu người"
                            "per_quantity" -> "Theo số lượng"
                            else -> "Cố định phòng"
                        }
                        NhpCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(svc.name, fontWeight = FontWeight.Bold)
                                    Text("${formatVnd(svc.unitPrice)} · $modeLabel", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.PrimaryBlue)
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        repo.deleteService(session.organizationId, svc.id)
                                        load()
                                    }
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Xóa", tint = RoomCareColors.ErrorText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var svcName by remember { mutableStateOf("") }
        var priceText by remember { mutableStateOf("50000") }
        var mode by remember { mutableStateOf("per_room") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Thêm dịch vụ mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = svcName, onValueChange = { svcName = it }, label = { Text("Tên dịch vụ (VD: Wifi, Rác, Gửi xe)") }, singleLine = true)
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Đơn giá (VND)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = mode == "per_room", onClick = { mode = "per_room" }, label = { Text("Phòng") })
                        FilterChip(selected = mode == "per_person", onClick = { mode = "per_person" }, label = { Text("Người") })
                        FilterChip(selected = mode == "per_quantity", onClick = { mode = "per_quantity" }, label = { Text("Số lượng") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = priceText.toLongOrNull() ?: 0L
                    if (svcName.isNotBlank()) {
                        scope.launch {
                            repo.saveService(session.organizationId, svcName, mode, p)
                            showAdd = false
                            load()
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun SettingsDetailConfigPage(
    repo: LocalRoomCareRepository,
    session: UserSession,
    isBankOnly: Boolean,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var billingDay by remember { mutableStateOf("1") }
    var electricityPrice by remember { mutableStateOf("3500") }
    var waterMode by remember { mutableStateOf("per_cubic_meter") }
    var waterPrice by remember { mutableStateOf("15000") }
    var bankBin by remember { mutableStateOf("") }
    var bankAccountNo by remember { mutableStateOf("") }
    var bankAccountName by remember { mutableStateOf("") }

    var showBankPicker by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val s = repo.getSettings(session.organizationId)
            name = s.name
            billingDay = s.billingDay.toString()
            electricityPrice = s.electricityUnitPrice.toString()
            waterMode = s.waterBillingMode
            waterPrice = s.waterUnitPrice.toString()
            bankBin = s.bankBin
            bankAccountNo = s.bankAccountNo
            bankAccountName = s.bankAccountName
        } catch (e: Exception) {
            isError = true
            statusMessage = toUserFriendlyError(e, "Không thể tải cài đặt. Vui lòng thử lại.")
        } finally {
            isLoading = false
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = {
            NavyTopBar(
                title = if (isBankOnly) "Ngân hàng nhận chuyển khoản" else "Điện, nước & ngày chốt",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            ScreenSkeletonList(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isBankOnly) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên khu trọ / tổ chức") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = billingDay,
                    onValueChange = { billingDay = it },
                    label = { Text("Ngày chốt hóa đơn hàng tháng (1 - 28)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = electricityPrice,
                    onValueChange = { electricityPrice = it },
                    label = { Text("Giá điện (VND / kWh)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Cách tính tiền nước", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = waterMode == "per_cubic_meter",
                        onClick = { waterMode = "per_cubic_meter" },
                        label = { Text("Theo giá khối (m³)") }
                    )
                    FilterChip(
                        selected = waterMode == "fixed_per_room",
                        onClick = { waterMode = "fixed_per_room" },
                        label = { Text("Cố định theo phòng") }
                    )
                }

                OutlinedTextField(
                    value = waterPrice,
                    onValueChange = { waterPrice = it },
                    label = {
                        Text(if (waterMode == "per_cubic_meter") "Giá nước (VND / m³)" else "Giá nước cố định (VND / phòng)")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val selectedBank = VietnamBanks.findByBin(bankBin)
                val bankDisplay = if (selectedBank != null) {
                    "${selectedBank.shortName} (${selectedBank.bin})"
                } else if (bankBin.isNotBlank()) {
                    "Mã BIN: $bankBin"
                } else {
                    "Chạm để chọn ngân hàng"
                }

                Box(modifier = Modifier.fillMaxWidth().clickable { showBankPicker = true }) {
                    OutlinedTextField(
                        value = bankDisplay,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        label = { Text("Ngân hàng") },
                        trailingIcon = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = RoomCareColors.TextPrimary,
                            disabledBorderColor = MaterialTheme.colorScheme.outline,
                            disabledLabelColor = RoomCareColors.TextSecondary,
                            disabledTrailingIconColor = RoomCareColors.TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = bankAccountNo,
                    onValueChange = { bankAccountNo = it },
                    label = { Text("Số tài khoản") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankAccountName,
                    onValueChange = { bankAccountName = it },
                    label = { Text("Tên chủ tài khoản") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage!!,
                    color = if (isError) RoomCareColors.ErrorText else RoomCareColors.SuccessText,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    val day = billingDay.toIntOrNull()
                    val elec = electricityPrice.toLongOrNull()
                    val water = waterPrice.toLongOrNull()
                    if (name.isBlank() || day == null || day !in 1..28 || elec == null || elec < 0 || water == null || water < 0) {
                        isError = true
                        statusMessage = "Vui lòng kiểm tra lại ngày chốt (1-28) và đơn giá hợp lệ"
                        return@Button
                    }
                    isSaving = true
                    isError = false
                    statusMessage = null
                    scope.launch {
                        try {
                            repo.updateSettings(
                                orgId = session.organizationId,
                                req = OrgSettingsDto(
                                    name = name.trim(),
                                    billingDay = day,
                                    electricityUnitPrice = elec,
                                    waterBillingMode = waterMode,
                                    waterUnitPrice = water,
                                    bankBin = bankBin.trim(),
                                    bankAccountNo = bankAccountNo.trim(),
                                    bankAccountName = bankAccountName.trim()
                                )
                            )
                            statusMessage = "Đã lưu cài đặt"
                        } catch (e: Exception) {
                            isError = true
                            statusMessage = toUserFriendlyError(e, "Không thể lưu cài đặt. Vui lòng thử lại.")
                        } finally {
                            isSaving = false
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(if (isSaving) "Đang lưu..." else "Lưu thay đổi")
            }
        }
    }

    if (showBankPicker) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(search) {
            val q = search.trim().lowercase()
            if (q.isEmpty()) VietnamBanks.all
            else VietnamBanks.all.filter {
                it.shortName.lowercase().contains(q) ||
                    it.fullName.lowercase().contains(q) ||
                    it.bin.contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showBankPicker = false },
            title = { Text("Chọn ngân hàng", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Tìm VCB, MB, Techcombank...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.bin }) { bank ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        bankBin = bank.bin
                                        showBankPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bank.shortName, fontWeight = FontWeight.Bold)
                                    Text(bank.fullName, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                }
                                Text(bank.bin, style = MaterialTheme.typography.labelMedium, color = RoomCareColors.PrimaryBlue)
                            }
                            HorizontalDivider(color = RoomCareColors.BorderLight)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBankPicker = false }) { Text("Đóng") }
            }
        )
    }
}
