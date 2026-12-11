package com.roomcare.app.feature.property

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.CheckoutSummary
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.PropertyItem
import com.roomcare.app.core.local.RoomServiceConfigItem
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.ContractEntity
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.local.db.RoomMemberEntity
import com.roomcare.app.core.ui.BadgeTone
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.ScreenSkeletonList
import com.roomcare.app.core.ui.StatusBadge
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch

@Composable
fun ManagePropertiesAndRoomsScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onOpenRoomDetail: (String) -> Unit,
    onAddRoom: () -> Unit,
    onEditRoom: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var properties by remember { mutableStateOf<List<PropertyItem>>(emptyList()) }
    var selectedPropertyId by remember { mutableStateOf("") }
    var allRooms by remember { mutableStateOf<List<RoomEntity>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var tabIndex by remember { mutableIntStateOf(0) } // 0: Tất cả, 1: Đang thuê, 2: Trống
    var isLoading by remember { mutableStateOf(true) }
    var roomToDelete by remember { mutableStateOf<RoomEntity?>(null) }
    var showManageProperties by remember { mutableStateOf(false) }
    var showAddProperty by remember { mutableStateOf(false) }
    var editingProperty by remember { mutableStateOf<PropertyItem?>(null) }
    var propError by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            isLoading = true
            loadError = null
            try {
                properties = repo.listProperties(session.organizationId)
                allRooms = repo.listRooms(session.organizationId, "")
            } catch (e: Exception) {
                loadError = toUserFriendlyError(e, "Không thể tải danh sách phòng. Vui lòng thử lại.")
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    val propRooms = if (selectedPropertyId.isBlank()) {
        allRooms
    } else {
        allRooms.filter { it.propertyId == selectedPropertyId }
    }

    val occupiedCount = propRooms.count { it.status == "occupied" }
    val vacantCount = propRooms.count { it.status == "vacant" }

    val filteredRooms = propRooms.filter { room ->
        val matchesTab = when (tabIndex) {
            1 -> room.status == "occupied"
            2 -> room.status == "vacant"
            else -> true
        }
        val q = searchQuery.trim().lowercase()
        val matchesSearch = q.isEmpty() ||
            room.code.lowercase().contains(q) ||
            room.tenantName.lowercase().contains(q)
        matchesTab && matchesSearch
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = {
            NavyTopBar(
                title = "Danh sách phòng",
                actions = {
                    TextButton(onClick = { propError = null; showManageProperties = true }) {
                        Text("Khu trọ", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddRoom,
                shape = CircleShape,
                containerColor = RoomCareColors.PrimaryBlue,
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Thêm phòng")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm phòng...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (properties.size > 1) {
                    val chipColors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RoomCareColors.PrimarySoft,
                        selectedLabelColor = RoomCareColors.PrimaryBlue
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedPropertyId.isEmpty(),
                                onClick = { selectedPropertyId = "" },
                                colors = chipColors,
                                label = { Text("Tất cả khu") }
                            )
                        }
                        items(properties, key = { it.id }) { prop ->
                            FilterChip(
                                selected = selectedPropertyId == prop.id,
                                onClick = { selectedPropertyId = prop.id },
                                colors = chipColors,
                                label = { Text("${prop.name} (${prop.roomCount})") }
                            )
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = tabIndex, containerColor = Color.White) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Tất cả (${propRooms.size})") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Đang thuê ($occupiedCount)") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Trống ($vacantCount)") })
            }

            if (isLoading) {
                ScreenSkeletonList()
            } else if (loadError != null) {
                ErrorStateView(message = loadError!!, onRetry = { reload() })
            } else if (filteredRooms.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Apartment,
                    title = "Chưa có phòng phù hợp",
                    subtitle = "Hãy đổi bộ lọc tìm kiếm hoặc bấm + để thêm phòng mới.",
                    actionLabel = "Thêm phòng",
                    onAction = onAddRoom
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRooms, key = { it.id }) { room ->
                        var menuExpanded by remember { mutableStateOf(false) }
                        NhpCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRoomDetail(room.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val roomToneBg = when (room.status) {
                                    "occupied" -> RoomCareColors.SuccessBg
                                    "vacant" -> RoomCareColors.InfoBg
                                    else -> RoomCareColors.WarningBg
                                }
                                val roomToneFg = when (room.status) {
                                    "occupied" -> RoomCareColors.SuccessText
                                    "vacant" -> RoomCareColors.PrimaryBlue
                                    else -> RoomCareColors.WarningText
                                }
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(roomToneBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Apartment,
                                        contentDescription = null,
                                        tint = roomToneFg,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(room.code, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    val occupantText = if (room.status == "occupied" && room.tenantName.isNotBlank()) {
                                        " · ${room.tenantName}"
                                    } else ""
                                    Text(
                                        "Tầng ${room.floorNumber} · ${room.areaSqm}m²$occupantText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RoomCareColors.TextSecondary
                                    )
                                    Text(
                                        "${formatVnd(room.basePrice)}/tháng",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RoomCareColors.PrimaryBlue
                                    )
                                }
                                StatusBadge(
                                    text = when (room.status) {
                                        "occupied" -> "Đang thuê"
                                        "vacant" -> "Trống"
                                        else -> "Bảo trì"
                                    },
                                    tone = when (room.status) {
                                        "occupied" -> BadgeTone.SUCCESS
                                        "vacant" -> BadgeTone.INFO
                                        else -> BadgeTone.WARNING
                                    }
                                )
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn", tint = RoomCareColors.TextSecondary)
                                    }
                                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Sửa phòng") },
                                            onClick = { menuExpanded = false; onEditRoom(room.id) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Xóa phòng", color = RoomCareColors.ErrorText) },
                                            onClick = { menuExpanded = false; roomToDelete = room }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (roomToDelete != null) {
        DeleteRoomConfirmDialog(
            roomCode = roomToDelete!!.code,
            onDismiss = { roomToDelete = null },
            onConfirm = {
                val target = roomToDelete!!
                scope.launch {
                    repo.deleteRoom(session.organizationId, target.id)
                    roomToDelete = null
                    reload()
                }
            }
        )
    }

    if (showManageProperties) {
        AlertDialog(
            onDismissRequest = { showManageProperties = false },
            title = { Text("Quản lý Khu trọ (${properties.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    properties.forEach { prop ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prop.name, fontWeight = FontWeight.SemiBold)
                                Text("${prop.address} · ${prop.roomCount} phòng", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                            }
                            IconButton(onClick = { editingProperty = prop }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Sửa", tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    try {
                                        repo.deleteProperty(session.organizationId, prop.id)
                                        propError = null
                                        reload()
                                    } catch (e: Exception) {
                                        propError = toUserFriendlyError(e, "Không thể xóa khu trọ. Vui lòng thử lại.")
                                    }
                                }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Xóa", tint = RoomCareColors.ErrorText, modifier = Modifier.size(18.dp))
                            }
                        }
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                    }
                    if (propError != null) {
                        Text(propError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAddProperty = true }) { Text("+ Thêm khu") }
            },
            dismissButton = {
                TextButton(onClick = { showManageProperties = false }) { Text("Đóng") }
            }
        )
    }

    if (editingProperty != null) {
        val target = editingProperty!!
        var eName by remember { mutableStateOf(target.name) }
        var eAddr by remember { mutableStateOf(target.address) }
        AlertDialog(
            onDismissRequest = { editingProperty = null },
            title = { Text("Sửa khu trọ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = eName, onValueChange = { eName = it }, label = { Text("Tên khu trọ *") }, singleLine = true)
                    OutlinedTextField(value = eAddr, onValueChange = { eAddr = it }, label = { Text("Địa chỉ") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (eName.isNotBlank()) {
                        scope.launch {
                            repo.updateProperty(session.organizationId, target.id, eName, eAddr)
                            editingProperty = null
                            reload()
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editingProperty = null }) { Text("Hủy") } }
        )
    }

    if (showAddProperty) {
        var pName by remember { mutableStateOf("") }
        var pAddr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProperty = false },
            title = { Text("Thêm khu trọ mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pName, onValueChange = { pName = it }, label = { Text("Tên khu trọ *") }, singleLine = true)
                    OutlinedTextField(value = pAddr, onValueChange = { pAddr = it }, label = { Text("Địa chỉ") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pName.isNotBlank()) {
                        scope.launch {
                            repo.createProperty(session.organizationId, pName, pAddr)
                            showAddProperty = false
                            reload()
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAddProperty = false }) { Text("Hủy") } }
        )
    }
}

@Composable
fun RoomDetailScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    roomId: String,
    onBack: () -> Unit,
    onEditRoom: (String) -> Unit,
    onOpenContract: (String) -> Unit,
    onGoMeterReading: (String) -> Unit,
    onGoCreateInvoice: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var room by remember { mutableStateOf<RoomEntity?>(null) }
    var contract by remember { mutableStateOf<ContractEntity?>(null) }
    var contractHistory by remember { mutableStateOf<List<ContractEntity>>(emptyList()) }
    var members by remember { mutableStateOf<List<RoomMemberEntity>>(emptyList()) }
    var serviceConfigs by remember { mutableStateOf<List<RoomServiceConfigItem>>(emptyList()) }
    var showAddMember by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var checkoutSummary by remember { mutableStateOf<CheckoutSummary?>(null) }
    var checkoutFeedback by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    fun reloadExtras() {
        scope.launch {
            try {
                members = repo.listRoomMembers(session.organizationId, roomId)
                serviceConfigs = repo.listRoomServiceConfigs(session.organizationId, roomId)
            } catch (e: Exception) {
                actionError = toUserFriendlyError(e, "Không thể tải thông tin phòng.")
            }
        }
    }

    LaunchedEffect(roomId) {
        room = repo.getRoom(session.organizationId, roomId)
        contract = repo.getLatestContractForRoom(session.organizationId, roomId)
        contractHistory = repo.listContractsForRoom(session.organizationId, roomId)
        reloadExtras()
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Chi tiết phòng", onBack = onBack) }
    ) { innerPadding ->
        val r = room
        if (r == null) {
            ScreenSkeletonList(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(r.code, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        StatusBadge(
                            text = when (r.status) {
                                "occupied" -> "Đang thuê"
                                "vacant" -> "Trống"
                                else -> "Bảo trì"
                            },
                            tone = when (r.status) {
                                "occupied" -> BadgeTone.SUCCESS
                                "vacant" -> BadgeTone.INFO
                                else -> BadgeTone.WARNING
                            }
                        )
                    }
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    DetailInfoRow(Icons.Filled.AttachMoney, "Giá thuê", "${formatVnd(r.basePrice)}/tháng")
                    DetailInfoRow(Icons.Filled.SquareFoot, "Diện tích", "${r.areaSqm} m²")
                    DetailInfoRow(Icons.Filled.Layers, "Tầng", "${r.floorNumber}")
                }
            }

            if (r.tenantName.isNotBlank()) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(RoomCareColors.PrimarySoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = RoomCareColors.PrimaryBlue)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Người thuê", style = MaterialTheme.typography.labelMedium, color = RoomCareColors.TextSecondary)
                            Text(r.tenantName, fontWeight = FontWeight.Bold)
                            if (r.tenantPhone.isNotBlank()) {
                                Text("SĐT: ${r.tenantPhone}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                            }
                        }
                    }
                }
            }

            // Large Sửa / Xóa buttons matching reference
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onEditRoom(r.id) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RoomCareColors.PrimaryBlue)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sửa", color = RoomCareColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RoomCareColors.ErrorText.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RoomCareColors.ErrorBg)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = RoomCareColors.ErrorText, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xóa", color = RoomCareColors.ErrorText, fontWeight = FontWeight.SemiBold)
                }
            }

            if (contract != null) {
                val c = contract!!
                NhpCard(modifier = Modifier.fillMaxWidth().clickable { onOpenContract(r.id) }) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = RoomCareColors.PrimaryBlue)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Hợp đồng ${c.contractCode}", fontWeight = FontWeight.Bold)
                                Text("${c.startDate} - ${c.endDate}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                            }
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Mở hợp đồng", tint = RoomCareColors.TextSecondary)
                    }
                }
            }

            val pastContracts = contractHistory.filter { it.id != contract?.id || it.status != "active" }
            if (pastContracts.isNotEmpty()) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Lịch sử hợp đồng (${pastContracts.size})",
                            fontWeight = FontWeight.Bold,
                            color = RoomCareColors.NavyHeader
                        )
                        pastContracts.forEach { old ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(old.contractCode, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${old.startDate} - ${old.endDate} · Giá ${formatVnd(old.monthlyRent)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RoomCareColors.TextSecondary
                                    )
                                }
                                StatusBadge(
                                    text = if (old.status == "active") "Hiệu lực" else "Đã thanh lý",
                                    isSuccess = old.status == "active"
                                )
                            }
                        }
                    }
                }
            }

            // Roommates / Members with CCCD
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Group, contentDescription = null, tint = RoomCareColors.PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Thành viên ở cùng (${members.size})", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { showAddMember = true }) { Text("+ Thêm") }
                    }
                    if (members.isEmpty()) {
                        Text("Chưa có thành viên ở cùng. Bấm + Thêm để lưu CCCD.", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                    } else {
                        members.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.fullName, fontWeight = FontWeight.Medium)
                                    val sub = listOfNotNull(
                                        m.phone.takeIf { it.isNotBlank() }?.let { "SĐT: $it" },
                                        m.idNumber.takeIf { it.isNotBlank() }?.let { "CCCD: $it" }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        repo.deleteRoomMember(session.organizationId, m.id)
                                        reloadExtras()
                                    }
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Xóa", tint = RoomCareColors.ErrorText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Per-room Service configuration
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Build, contentDescription = null, tint = RoomCareColors.SuccessText)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Dịch vụ riêng của phòng", fontWeight = FontWeight.Bold)
                    }
                    if (serviceConfigs.isEmpty()) {
                        Text("Chưa có dịch vụ nào. Hãy tạo trong Cài đặt -> Dịch vụ & đơn giá.", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                    } else {
                        serviceConfigs.forEach { cfg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cfg.service.name, fontWeight = FontWeight.Medium)
                                    Text("${formatVnd(cfg.service.unitPrice)} x ${cfg.quantity}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.PrimaryBlue)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (cfg.enabled) {
                                        TextButton(onClick = {
                                            if (cfg.quantity > 1) {
                                                scope.launch {
                                                    repo.setRoomService(session.organizationId, r.id, cfg.service.id, true, cfg.quantity - 1)
                                                    reloadExtras()
                                                }
                                            }
                                        }) { Text("-") }
                                        Text("${cfg.quantity}", fontWeight = FontWeight.Bold)
                                        TextButton(onClick = {
                                            scope.launch {
                                                repo.setRoomService(session.organizationId, r.id, cfg.service.id, true, cfg.quantity + 1)
                                                reloadExtras()
                                            }
                                        }) { Text("+") }
                                    }
                                    Switch(
                                        checked = cfg.enabled,
                                        onCheckedChange = { checked ->
                                            scope.launch {
                                                repo.setRoomService(session.organizationId, r.id, cfg.service.id, checked, cfg.quantity)
                                                reloadExtras()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onGoMeterReading(r.id) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.WaterDrop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nhập chỉ số")
                }
                OutlinedButton(
                    onClick = { onGoCreateInvoice(r.id) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tạo hóa đơn")
                }
            }

            if (r.status == "occupied") {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            checkoutSummary = repo.previewCheckout(session.organizationId, r.id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RoomCareColors.WarningText),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RoomCareColors.WarningBg)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = RoomCareColors.WarningText, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Trả phòng & Tất toán tiền cọc", color = RoomCareColors.WarningText, fontWeight = FontWeight.SemiBold)
                }
            }

            if (checkoutFeedback != null) {
                Text(checkoutFeedback!!, color = RoomCareColors.SuccessText, fontWeight = FontWeight.Medium)
            }
            if (actionError != null) {
                Text(actionError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showAddMember && room != null) {
        var mName by remember { mutableStateOf("") }
        var mPhone by remember { mutableStateOf("") }
        var mCccd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMember = false },
            title = { Text("Thêm thành viên ở cùng") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mName, onValueChange = { mName = it }, label = { Text("Họ và tên *") }, singleLine = true)
                    OutlinedTextField(value = mPhone, onValueChange = { mPhone = it }, label = { Text("Số điện thoại") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(value = mCccd, onValueChange = { mCccd = it }, label = { Text("Số CCCD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (mName.isNotBlank()) {
                        scope.launch {
                            repo.addRoomMember(session.organizationId, room!!.id, mName, mPhone, mCccd)
                            showAddMember = false
                            reloadExtras()
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAddMember = false }) { Text("Hủy") } }
        )
    }

    if (checkoutSummary != null) {
        val cs = checkoutSummary!!
        var damageText by remember { mutableStateOf("0") }
        val damage = damageText.toLongOrNull() ?: 0L
        val netRefund = cs.depositHeld - cs.unpaidDebt - damage
        AlertDialog(
            onDismissRequest = { checkoutSummary = null },
            title = { Text("Trả phòng ${cs.room.code}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailInfoRow(Icons.Filled.AttachMoney, "Tiền cọc đang giữ", formatVnd(cs.depositHeld))
                    DetailInfoRow(Icons.Filled.Receipt, "Công nợ hóa đơn", formatVnd(cs.unpaidDebt))
                    OutlinedTextField(
                        value = damageText,
                        onValueChange = { damageText = it },
                        label = { Text("Phí hư hỏng / dọn dẹp (VND)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    Text(
                        text = if (netRefund >= 0) "Hoàn trả lại khách: ${formatVnd(netRefund)}" else "Khách cần trả thêm: ${formatVnd(-netRefund)}",
                        fontWeight = FontWeight.Bold,
                        color = if (netRefund >= 0) RoomCareColors.SuccessText else RoomCareColors.ErrorText
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        try {
                            actionError = null
                            val result = repo.checkoutRoom(session.organizationId, cs.room.id, damage)
                            checkoutSummary = null
                            room = repo.getRoom(session.organizationId, cs.room.id)
                            contract = repo.getLatestContractForRoom(session.organizationId, cs.room.id)
                            checkoutFeedback = if (result >= 0) {
                                "Đã trả phòng. Hoàn cọc ${formatVnd(result)}."
                            } else {
                                "Đã trả phòng. Đã tất toán thu thêm ${formatVnd(-result)}."
                            }
                        } catch (e: Exception) {
                            checkoutSummary = null
                            actionError = toUserFriendlyError(e, "Không thể trả phòng. Vui lòng thử lại.")
                        }
                    }
                }) { Text("Xác nhận trả phòng") }
            },
            dismissButton = {
                TextButton(onClick = { checkoutSummary = null }) { Text("Hủy") }
            }
        )
    }

    if (showDeleteConfirm && room != null) {
        DeleteRoomConfirmDialog(
            roomCode = room!!.code,
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                scope.launch {
                    try {
                        actionError = null
                        repo.deleteRoom(session.organizationId, room!!.id)
                        showDeleteConfirm = false
                        onBack()
                    } catch (e: Exception) {
                        showDeleteConfirm = false
                        actionError = toUserFriendlyError(e, "Không thể xóa phòng. Vui lòng thử lại.")
                    }
                }
            }
        )
    }
}

@Composable
fun EditRoomScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    roomId: String?, // null = add new
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isEdit = roomId != null
    var properties by remember { mutableStateOf<List<PropertyItem>>(emptyList()) }
    var selectedPropertyId by remember { mutableStateOf("") }
    var showPropMenu by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var roomType by remember { mutableStateOf("Phòng đơn") }
    var priceText by remember { mutableStateOf("4000000") }
    var areaText by remember { mutableStateOf("15") }
    var floorText by remember { mutableStateOf("1") }
    var status by remember { mutableStateOf("occupied") }
    var tenantName by remember { mutableStateOf("") }
    var tenantPhone by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showTypeMenu by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }

    LaunchedEffect(roomId) {
        properties = repo.listProperties(session.organizationId)
        if (roomId != null) {
            repo.getRoom(session.organizationId, roomId)?.let { r ->
                selectedPropertyId = r.propertyId
                code = r.code
                roomType = r.roomTypeLabel
                priceText = r.basePrice.toString()
                areaText = r.areaSqm.toString()
                floorText = r.floorNumber.toString()
                status = r.status
                tenantName = r.tenantName
                tenantPhone = r.tenantPhone
            }
        }
        if (selectedPropertyId.isBlank() && properties.isNotEmpty()) {
            selectedPropertyId = properties.first().id
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = if (isEdit) "Sửa phòng" else "Thêm phòng", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Mã phòng *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            val disabledFieldColors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = RoomCareColors.TextPrimary,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = RoomCareColors.TextSecondary,
                disabledTrailingIconColor = RoomCareColors.TextSecondary
            )

            if (!isEdit && properties.size > 1) {
                val propName = properties.firstOrNull { it.id == selectedPropertyId }?.name ?: "Chọn khu trọ"
                Box(modifier = Modifier.fillMaxWidth().clickable { showPropMenu = true }) {
                    OutlinedTextField(
                        value = propName,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        colors = disabledFieldColors,
                        label = { Text("Khu trọ") },
                        trailingIcon = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = showPropMenu, onDismissRequest = { showPropMenu = false }) {
                        properties.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = { selectedPropertyId = p.id; showPropMenu = false })
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().clickable { showTypeMenu = true }) {
                OutlinedTextField(
                    value = roomType,
                    onValueChange = {},
                    enabled = false,
                    readOnly = true,
                    colors = disabledFieldColors,
                    label = { Text("Loại phòng") },
                    trailingIcon = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                    listOf("Phòng đơn", "Phòng đôi", "Phòng rộng", "Studio").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { roomType = option; showTypeMenu = false })
                    }
                }
            }

            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Giá thuê (đ/tháng) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = areaText,
                    onValueChange = { areaText = it },
                    label = { Text("Diện tích (m²) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = floorText,
                    onValueChange = { floorText = it },
                    label = { Text("Tầng") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            val statusDisplay = when (status) {
                "occupied" -> "Đang thuê"
                "vacant" -> "Trống"
                else -> "Bảo trì"
            }
            Box(modifier = Modifier.fillMaxWidth().clickable { showStatusMenu = true }) {
                OutlinedTextField(
                    value = statusDisplay,
                    onValueChange = {},
                    enabled = false,
                    readOnly = true,
                    colors = disabledFieldColors,
                    label = { Text("Trạng thái") },
                    trailingIcon = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(expanded = showStatusMenu, onDismissRequest = { showStatusMenu = false }) {
                    listOf("occupied" to "Đang thuê", "vacant" to "Trống", "maintenance" to "Bảo trì").forEach { (k, v) ->
                        DropdownMenuItem(text = { Text(v) }, onClick = { status = k; showStatusMenu = false })
                    }
                }
            }

            if (status == "occupied") {
                OutlinedTextField(
                    value = tenantName,
                    onValueChange = { tenantName = it },
                    label = { Text("Tên người thuê") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tenantPhone,
                    onValueChange = { tenantPhone = it },
                    label = { Text("SĐT người thuê *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMessage != null) {
                Text(errorMessage!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    val price = priceText.toLongOrNull()
                    val area = areaText.toIntOrNull()
                    val floor = floorText.toIntOrNull() ?: 1
                    if (code.isBlank() || price == null || price < 0 || area == null || area <= 0) {
                        errorMessage = "Vui lòng nhập đủ mã phòng, giá thuê và diện tích hợp lệ"
                        return@Button
                    }
                    if (status == "occupied" && tenantPhone.isBlank()) {
                        errorMessage = "Khi phòng đang thuê, vui lòng nhập SĐT người thuê để tạo hợp đồng"
                        return@Button
                    }
                    scope.launch {
                        try {
                            if (roomId == null) {
                                val propId = selectedPropertyId.ifBlank { properties.firstOrNull()?.id.orEmpty() }
                                repo.createRoom(
                                    orgId = session.organizationId,
                                    propertyId = propId,
                                    code = code,
                                    floorNumber = floor,
                                    areaSqm = area,
                                    roomTypeLabel = roomType,
                                    basePrice = price,
                                    depositAmount = price,
                                    status = status,
                                    tenantName = tenantName,
                                    tenantPhone = tenantPhone
                                )
                            } else {
                                repo.updateRoomFull(
                                    orgId = session.organizationId,
                                    roomId = roomId,
                                    code = code,
                                    roomTypeLabel = roomType,
                                    basePrice = price,
                                    areaSqm = area,
                                    floorNumber = floor,
                                    status = status,
                                    tenantName = tenantName,
                                    tenantPhone = tenantPhone
                                )
                            }
                            onSaved()
                        } catch (e: Exception) {
                            errorMessage = toUserFriendlyError(e, "Không thể lưu thông tin phòng. Vui lòng thử lại.")
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(if (isEdit) "Lưu thay đổi" else "Thêm phòng")
            }
        }
    }
}

@Composable
fun ContractDetailScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    roomId: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableIntStateOf(0) }
    var contract by remember { mutableStateOf<ContractEntity?>(null) }
    var invoices by remember { mutableStateOf<List<InvoiceEntity>>(emptyList()) }

    var contractCode by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf("") }
    var endDate by remember { mutableStateOf("") }
    var depositText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(roomId) {
        val c = repo.getLatestContractForRoom(session.organizationId, roomId)
        contract = c
        if (c != null) {
            contractCode = c.contractCode
            startDate = c.startDate
            endDate = c.endDate
            depositText = c.depositAmount.toString()
            notes = c.notes
        }
        invoices = repo.listInvoicesForRoom(session.organizationId, roomId)
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Chỉnh sửa hợp đồng", onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tabIndex, containerColor = Color.White) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Thông tin") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Lịch sử (${invoices.size})") })
            }

            val c = contract
            if (c == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Phòng này chưa có hợp đồng.", color = RoomCareColors.TextSecondary)
                }
                return@Scaffold
            }

            if (tabIndex == 0) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = contractCode,
                        onValueChange = { contractCode = it },
                        label = { Text("Số hợp đồng *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Ngày bắt đầu *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Ngày kết thúc *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = depositText,
                        onValueChange = { depositText = it },
                        label = { Text("Tiền cọc (đ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Ghi chú") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (feedback != null) {
                        Text(feedback!!, color = RoomCareColors.SuccessText, style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = {
                            val dep = depositText.toLongOrNull() ?: 0L
                            scope.launch {
                                repo.updateContract(session.organizationId, c.id, contractCode, startDate, endDate, dep, notes)
                                feedback = "Đã lưu hợp đồng"
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Lưu hợp đồng")
                    }
                }
            } else {
                if (invoices.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Chưa có lịch sử hóa đơn cho phòng này.", color = RoomCareColors.TextSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(invoices, key = { it.id }) { inv ->
                            NhpCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Hóa đơn kỳ ${inv.billingPeriod}", fontWeight = FontWeight.Bold)
                                        Text(formatVnd(inv.totalAmount), color = RoomCareColors.PrimaryBlue)
                                    }
                                    StatusBadge(
                                        text = if (inv.status == "paid") "Đã thanh toán" else "Chờ thu",
                                        isSuccess = inv.status == "paid"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteRoomConfirmDialog(
    roomCode: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(RoomCareColors.WarningBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = RoomCareColors.WarningText, modifier = Modifier.size(28.dp))
            }
        },
        title = { Text("Xác nhận xóa phòng $roomCode?", fontWeight = FontWeight.Bold) },
        text = { Text("Lưu ý: Không thể khôi phục sau khi xóa.", color = RoomCareColors.TextSecondary) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = RoomCareColors.ErrorText)
            ) {
                Text("Xóa")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun DetailInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = RoomCareColors.TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = RoomCareColors.TextSecondary)
        }
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}
