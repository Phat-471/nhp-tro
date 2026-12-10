package com.roomcare.app.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.roomcare.app.BuildConfig
import com.roomcare.app.R
import com.roomcare.app.core.local.BiometricCredentials
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.ui.BiometricHelper
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch

private enum class AuthStep {
    WELCOME, LOGIN, REGISTER
}

@Composable
fun LoginScreen(
    repo: LocalRoomCareRepository,
    sessionStore: SessionStore
) {
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? FragmentActivity
    val session by sessionStore.sessionFlow.collectAsState(initial = UserSession())
    var step by remember { mutableStateOf(AuthStep.WELCOME) }
    var orgName by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showServerDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = step != AuthStep.WELCOME) {
        step = AuthStep.WELCOME
        errorMessage = null
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RoomCareColors.Background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.nhp_tro_logo),
                    contentDescription = "Logo NHP Trọ",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(200.dp)
                        .height(110.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "NHP Trọ",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = RoomCareColors.NavyHeader
                )
                Text(
                    text = "Quản lý nhà trọ thông minh",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RoomCareColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(32.dp))

                if (step == AuthStep.WELCOME) {
                    Button(
                        onClick = { step = AuthStep.LOGIN; errorMessage = null },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoomCareColors.PrimaryBlue)
                    ) {
                        Text("Đăng nhập", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { step = AuthStep.REGISTER; errorMessage = null },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, RoomCareColors.PrimaryBlue),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White)
                    ) {
                        Text("Đăng ký", color = RoomCareColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                    }
                    if (session.biometricEnabled && session.hasBiometricEnrolled && activity != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            enabled = !isLoading,
                            onClick = {
                                errorMessage = null
                                BiometricHelper.authenticate(
                                    activity = activity,
                                    title = "Đăng nhập NHP Trọ",
                                    subtitle = "Xác thực vân tay hoặc khuôn mặt để vào tài khoản đã lưu",
                                    onSuccess = {
                                        isLoading = true
                                        scope.launch {
                                            try {
                                                val creds = sessionStore.loadBiometricCredentials()
                                                if (creds == null) {
                                                    errorMessage = "Dữ liệu sinh trắc học không khả dụng. Vui lòng đăng nhập bằng mật khẩu."
                                                } else if (creds.password.isNotBlank() && creds.phone.isNotBlank()) {
                                                    val loginRes = repo.login(creds.phone, creds.password)
                                                    val res = loginRes.auth
                                                    sessionStore.saveSession(
                                                        token = res.accessToken,
                                                        userId = res.userId,
                                                        organizationId = res.organizationId,
                                                        fullName = res.fullName,
                                                        role = res.role,
                                                        phone = res.phone,
                                                        permissions = loginRes.permissions
                                                    )
                                                    sessionStore.saveBiometricCredentials(
                                                        creds.copy(
                                                            accessToken = res.accessToken,
                                                            userId = res.userId,
                                                            organizationId = res.organizationId,
                                                            fullName = res.fullName,
                                                            role = res.role,
                                                            permissions = loginRes.permissions
                                                        )
                                                    )
                                                } else if (creds.accessToken.isNotBlank() && !BuildConfig.REQUIRE_REMOTE_SYNC && repo.isOrganizationExists(creds.organizationId)) {
                                                    sessionStore.saveSession(
                                                        token = creds.accessToken,
                                                        userId = creds.userId,
                                                        organizationId = creds.organizationId,
                                                        fullName = creds.fullName,
                                                        role = creds.role,
                                                        phone = creds.phone,
                                                        permissions = creds.permissions
                                                    )
                                                } else {
                                                    errorMessage = "Phiên sinh trắc học đã cũ. Vui lòng đăng nhập lại bằng SĐT và mật khẩu."
                                                }
                                            } catch (e: Exception) {
                                                errorMessage = toUserFriendlyError(e, "Không thể đăng nhập bằng sinh trắc học.")
                                            } finally {
                                                isLoading = false
                                            }
                                        }
                                    },
                                    onError = { msg -> errorMessage = msg }
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, RoomCareColors.NavyHeader),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White)
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = RoomCareColors.NavyHeader, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đăng nhập bằng Vân tay / Khuôn mặt", color = RoomCareColors.NavyHeader, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!BuildConfig.REQUIRE_REMOTE_SYNC) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            enabled = !isLoading,
                            onClick = {
                                isLoading = true
                                scope.launch {
                                    try {
                                        val res = repo.loginOrSeedDemo()
                                        sessionStore.saveSession(
                                            token = res.accessToken,
                                            userId = res.userId,
                                            organizationId = res.organizationId,
                                            fullName = res.fullName,
                                            role = res.role,
                                            phone = res.phone
                                        )
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            }
                        ) {
                            Text(
                                if (isLoading) "Đang nạp dữ liệu mẫu..." else "Dùng thử nhanh (Dữ liệu mẫu)",
                                color = RoomCareColors.NavyHeader,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    if (!BuildConfig.ENFORCE_HTTPS) {
                        TextButton(onClick = { showServerDialog = true }) {
                            Text("Máy chủ API: ${session.serverUrl}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.PrimaryBlue)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Phiên bản 1.0.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                } else {
                    val isRegister = step == AuthStep.REGISTER
                    if (isRegister) {
                        OutlinedTextField(
                            value = orgName,
                            onValueChange = { orgName = it },
                            label = { Text("Tên khu trọ / tổ chức") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Họ và tên") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Số điện thoại") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage!!,
                            color = RoomCareColors.ErrorText,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            if (phone.isBlank() || password.isBlank()) {
                                errorMessage = "Vui lòng nhập số điện thoại và mật khẩu"
                                return@Button
                            }
                            if (isRegister && (orgName.isBlank() || fullName.isBlank())) {
                                errorMessage = "Vui lòng nhập đầy đủ tên khu trọ và họ tên"
                                return@Button
                            }
                            errorMessage = null
                            isLoading = true
                            scope.launch {
                                try {
                                    if (isRegister) {
                                        val res = repo.registerOwner(
                                            organizationName = orgName.trim(),
                                            fullName = fullName.trim(),
                                            phone = phone.trim(),
                                            password = password
                                        )
                                        sessionStore.saveSession(
                                            token = res.accessToken,
                                            userId = res.userId,
                                            organizationId = res.organizationId,
                                            fullName = res.fullName,
                                            role = res.role,
                                            phone = res.phone,
                                            permissions = ""
                                        )
                                        if (session.biometricEnabled) {
                                            sessionStore.saveBiometricCredentials(
                                                BiometricCredentials(
                                                    phone = phone.trim(),
                                                    password = password,
                                                    accessToken = res.accessToken,
                                                    userId = res.userId,
                                                    organizationId = res.organizationId,
                                                    fullName = res.fullName,
                                                    role = res.role,
                                                    permissions = ""
                                                )
                                            )
                                        }
                                    } else {
                                        val loginRes = repo.login(phone = phone.trim(), password = password)
                                        val res = loginRes.auth
                                        sessionStore.saveSession(
                                            token = res.accessToken,
                                            userId = res.userId,
                                            organizationId = res.organizationId,
                                            fullName = res.fullName,
                                            role = res.role,
                                            phone = res.phone,
                                            permissions = loginRes.permissions
                                        )
                                        if (session.biometricEnabled) {
                                            sessionStore.saveBiometricCredentials(
                                                BiometricCredentials(
                                                    phone = phone.trim(),
                                                    password = password,
                                                    accessToken = res.accessToken,
                                                    userId = res.userId,
                                                    organizationId = res.organizationId,
                                                    fullName = res.fullName,
                                                    role = res.role,
                                                    permissions = loginRes.permissions
                                                )
                                            )
                                        }
                                    }
                                } catch (e: Exception) {
                                    errorMessage = toUserFriendlyError(e, "Không thể đăng nhập. Vui lòng thử lại.")
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(if (isRegister) "Tạo tài khoản Chủ trọ" else "Đăng nhập")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            step = if (isRegister) AuthStep.LOGIN else AuthStep.REGISTER
                            errorMessage = null
                        }
                    ) {
                        Text(if (isRegister) "Đã có tài khoản? Đăng nhập" else "Chủ trọ mới? Đăng ký ngay")
                    }
                    TextButton(onClick = { step = AuthStep.WELCOME; errorMessage = null }) {
                        Text("Quay lại", color = RoomCareColors.TextSecondary)
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        var urlInput by remember(session.serverUrl) { mutableStateOf(session.serverUrl) }
        var urlErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = { Text("Cấu hình máy chủ API", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it; urlErr = null },
                        label = { Text("URL Backend Go") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (urlErr != null) {
                        Text(urlErr!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        try {
                            sessionStore.setServerUrl(urlInput)
                            showServerDialog = false
                        } catch (e: Exception) {
                            urlErr = toUserFriendlyError(e, "Địa chỉ máy chủ không hợp lệ.")
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) { Text("Hủy") }
            }
        )
    }
}
