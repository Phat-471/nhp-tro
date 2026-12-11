package com.roomcare.app.feature.operations

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.MaintenanceRequestEntity
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.local.db.UserEntity
import com.roomcare.app.core.network.ImageUploadHelper
import com.roomcare.app.core.ui.BadgeTone
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.StatusBadge
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch

private val allStaffPermissions = listOf(
    "room" to "Quản lý phòng",
    "meter" to "Nhập điện nước",
    "payment" to "Thu tiền & Hóa đơn",
    "maintenance" to "Xử lý sửa chữa"
)

@Composable
fun StaffManagementScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var staffList by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            try {
                actionError = null
                staffList = repo.listStaff(session.organizationId)
            } catch (e: Exception) {
                actionError = toUserFriendlyError(e, "Không thể tải danh sách nhân viên.")
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Nhân viên & Phân quyền", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAdd = true },
                shape = CircleShape,
                containerColor = RoomCareColors.PrimaryBlue,
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Thêm nhân viên")
            }
        }
    ) { innerPadding ->
        if (staffList.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                if (actionError != null) {
                    Text(actionError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text("Chưa có nhân viên nào. Bấm + để tạo tài khoản nhân viên.", color = RoomCareColors.TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (actionError != null) {
                    item {
                        Text(actionError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
                items(staffList, key = { it.id }) { staff ->
                    val currentPerms = staff.permissions.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    NhpCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(staff.fullName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text("SĐT: ${staff.phone}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = staff.isActive,
                                        onCheckedChange = { active ->
                                            scope.launch {
                                                try {
                                                    repo.updateStaff(session.organizationId, staff.id, currentPerms.toList(), active)
                                                    load()
                                                } catch (e: Exception) {
                                                    actionError = toUserFriendlyError(e, "Không thể cập nhật trạng thái nhân viên.")
                                                }
                                            }
                                        }
                                    )
                                    IconButton(onClick = {
                                        scope.launch {
                                            try {
                                                repo.deleteStaff(session.organizationId, staff.id)
                                                load()
                                            } catch (e: Exception) {
                                                actionError = toUserFriendlyError(e, "Không thể xóa nhân viên.")
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Xóa", tint = RoomCareColors.ErrorText)
                                    }
                                }
                            }
                            allStaffPermissions.forEach { (key, label) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = currentPerms.contains(key),
                                        onCheckedChange = { checked ->
                                            val updated = if (checked) currentPerms + key else currentPerms - key
                                            scope.launch {
                                                try {
                                                    repo.updateStaff(session.organizationId, staff.id, updated.toList(), staff.isActive)
                                                    load()
                                                } catch (e: Exception) {
                                                    actionError = toUserFriendlyError(e, "Không thể cập nhật quyền nhân viên.")
                                                }
                                            }
                                        }
                                    )
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var selectedPerms by remember { mutableStateOf(setOf("meter", "payment")) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Thêm tài khoản nhân viên", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Họ và tên *") }, singleLine = true)
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Số điện thoại *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu (>= 6 ký tự) *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Text("Quyền được cấp:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    allStaffPermissions.forEach { (key, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedPerms.contains(key),
                                onCheckedChange = { c ->
                                    selectedPerms = if (c) selectedPerms + key else selectedPerms - key
                                }
                            )
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (err != null) {
                        Text(err!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        try {
                            repo.createStaff(session.organizationId, name, phone, password, selectedPerms.toList())
                            showAdd = false
                            load()
                        } catch (e: Exception) {
                            err = toUserFriendlyError(e, "Không thể tạo nhân viên. Vui lòng thử lại.")
                        }
                    }
                }) { Text("Tạo") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Hủy") } }
        )
    }
}

@Composable
fun MaintenanceRequestsScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTenant = session.role == "tenant"
    var tenantRoom by remember { mutableStateOf<RoomEntity?>(null) }
    var requests by remember { mutableStateOf<List<MaintenanceRequestEntity>>(emptyList()) }
    var statusFilter by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            if (isTenant) {
                val room = repo.getRoomForTenant(session.organizationId, session.phone)
                tenantRoom = room
                requests = if (room != null) repo.listMaintenanceRequests(session.organizationId, room.id) else emptyList()
            } else {
                requests = repo.listMaintenanceRequests(session.organizationId, "")
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    val filtered = requests.filter { statusFilter.isEmpty() || it.status == statusFilter }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Yêu cầu sửa chữa", onBack = onBack) },
        floatingActionButton = {
            if (isTenant && tenantRoom != null) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    shape = CircleShape,
                    containerColor = RoomCareColors.PrimaryBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Gửi yêu cầu")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf("" to "Tất cả", "pending" to "Chờ xử lý", "in_progress" to "Đang sửa", "resolved" to "Đã xong")
                items(filters) { (key, label) ->
                    FilterChip(selected = statusFilter == key, onClick = { statusFilter = key }, label = { Text(label) })
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Build,
                    title = "Chưa có yêu cầu sửa chữa",
                    subtitle = "Các yêu cầu bảo trì từ người thuê sẽ hiển thị tại đây."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.id }) { req ->
                        val (statusLabel, tone) = when (req.status) {
                            "resolved" -> "Đã xong" to BadgeTone.SUCCESS
                            "in_progress" -> "Đang sửa" to BadgeTone.INFO
                            else -> "Chờ xử lý" to BadgeTone.WARNING
                        }
                        NhpCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${req.roomCode} · ${req.title}", fontWeight = FontWeight.Bold)
                                    StatusBadge(text = statusLabel, tone = tone)
                                }
                                if (req.description.isNotBlank()) {
                                    Text(req.description, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                }
                                if (req.photoUrl.isNotBlank()) {
                                    TextButton(onClick = { previewPhotoUrl = req.photoUrl }) {
                                        Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                                        Text("  Xem ảnh sự cố")
                                    }
                                }
                                if (!isTenant && session.hasPermission("maintenance") && req.status != "resolved") {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (req.status == "pending") {
                                            OutlinedButton(onClick = {
                                                scope.launch {
                                                    repo.updateMaintenanceStatus(session.organizationId, req.id, "in_progress")
                                                    load()
                                                }
                                            }) { Text("Nhận xử lý") }
                                        }
                                        Button(onClick = {
                                            scope.launch {
                                                repo.updateMaintenanceStatus(session.organizationId, req.id, "resolved")
                                                load()
                                            }
                                        }) { Text("Đánh dấu đã xong") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && tenantRoom != null) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var localPhotoUri by remember { mutableStateOf("") }
        var isSubmitting by remember { mutableStateOf(false) }
        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) localPhotoUri = uri.toString()
        }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showCreateDialog = false },
            title = { Text("Gửi yêu cầu sửa chữa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Sự cố (VD: Hỏng vòi nước) *") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Mô tả chi tiết") })
                    OutlinedButton(onClick = { photoPicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                        Text(if (localPhotoUri.isBlank()) "  Đính kèm ảnh sự cố (tùy chọn)" else "  Đã chọn ảnh (chạm để đổi)")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        if (title.isNotBlank()) {
                            isSubmitting = true
                            scope.launch {
                                try {
                                    val uploadedUrl = if (localPhotoUri.isNotBlank()) {
                                        repo.uploadImageIfConnected(context, localPhotoUri)
                                    } else ""
                                    repo.createMaintenanceRequest(
                                        orgId = session.organizationId,
                                        roomId = tenantRoom!!.id,
                                        roomCode = tenantRoom!!.code,
                                        title = title,
                                        description = desc,
                                        photoUrl = uploadedUrl
                                    )
                                    showCreateDialog = false
                                    load()
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        }
                    }
                ) { Text(if (isSubmitting) "Đang gửi..." else "Gửi") }
            },
            dismissButton = { TextButton(enabled = !isSubmitting, onClick = { showCreateDialog = false }) { Text("Hủy") } }
        )
    }

    if (previewPhotoUrl != null) {
        var bitmap by remember(previewPhotoUrl) { mutableStateOf<ImageBitmap?>(null) }
        var loading by remember(previewPhotoUrl) { mutableStateOf(true) }
        LaunchedEffect(previewPhotoUrl) {
            loading = true
            bitmap = ImageUploadHelper.loadBitmap(context, previewPhotoUrl!!)?.asImageBitmap()
            loading = false
        }
        AlertDialog(
            onDismissRequest = { previewPhotoUrl = null },
            title = { Text("Ảnh sự cố", fontWeight = FontWeight.Bold) },
            text = {
                if (loading) {
                    Text("Đang tải ảnh...", color = RoomCareColors.TextSecondary)
                } else if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = "Ảnh sự cố",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Text("Không thể tải ảnh.", color = RoomCareColors.TextSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPhotoUrl = null }) { Text("Đóng") }
            }
        )
    }
}
