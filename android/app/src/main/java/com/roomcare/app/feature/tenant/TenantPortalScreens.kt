package com.roomcare.app.feature.tenant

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.ContractEntity
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.NotificationEntity
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.StatusBadge
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.ui.theme.RoomCareColors

@Composable
fun TenantHomeScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onOpenInvoices: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMaintenance: () -> Unit
) {
    var room by remember { mutableStateOf<RoomEntity?>(null) }
    var contract by remember { mutableStateOf<ContractEntity?>(null) }
    var recentInvoices by remember { mutableStateOf<List<InvoiceEntity>>(emptyList()) }
    var showContractDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val found = repo.getRoomForTenant(session.organizationId, session.phone)
        room = found
        if (found != null) {
            contract = repo.getLatestContractForRoom(session.organizationId, found.id)
            recentInvoices = repo.listInvoicesForRoom(session.organizationId, found.id)
        } else {
            recentInvoices = emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RoomCareColors.Background)
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RoomCareColors.NavyHeader)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("NHP Trọ", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("Xin chào, ${session.fullName}", color = Color.White.copy(alpha = 0.85f))
                }
                IconButton(onClick = onOpenNotifications) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Thông báo", tint = Color.White)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = RoomCareColors.Surface)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Phòng của bạn", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                        Text(
                            room?.code ?: "Chưa gắn phòng",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = RoomCareColors.NavyHeader
                        )
                    }
                    StatusBadge(text = "Đang thuê", isSuccess = true)
                }
            }
        }
        HorizontalDivider(
            thickness = 1.5.dp,
            color = RoomCareColors.AccentCyan.copy(alpha = 0.75f)
        )

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickActionTile(Icons.AutoMirrored.Filled.ReceiptLong, "Hóa đơn của tôi", Modifier.weight(1f)) { onOpenInvoices() }
                QuickActionTile(Icons.Filled.Description, "Hợp đồng", Modifier.weight(1f)) { showContractDialog = true }
                QuickActionTile(Icons.Filled.Build, "Sửa chữa", Modifier.weight(1f)) { onOpenMaintenance() }
                QuickActionTile(Icons.Filled.Notifications, "Thông báo", Modifier.weight(1f)) { onOpenNotifications() }
            }

            Text(
                "Hóa đơn gần đây",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = RoomCareColors.NavyHeader
            )
            if (recentInvoices.isEmpty()) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Chưa có hóa đơn.", modifier = Modifier.padding(16.dp), color = RoomCareColors.TextSecondary)
                }
            } else {
                recentInvoices.forEach { inv ->
                    NhpCard(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenInvoices() }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Kỳ ${inv.billingPeriod}", fontWeight = FontWeight.Bold)
                                Text(formatVnd(inv.totalAmount), color = RoomCareColors.PrimaryBlue)
                            }
                            StatusBadge(
                                text = if (inv.status == "paid") "Đã thanh toán" else "Chờ thanh toán",
                                isSuccess = inv.status == "paid"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showContractDialog) {
        AlertDialog(
            onDismissRequest = { showContractDialog = false },
            title = { Text("Hợp đồng của tôi", fontWeight = FontWeight.Bold) },
            text = {
                val c = contract
                if (c == null) {
                    Text("Phòng chưa có thông tin hợp đồng.", color = RoomCareColors.TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Mã HĐ: ${c.contractCode}", fontWeight = FontWeight.SemiBold)
                        Text("Phòng: ${c.roomCode}")
                        Text("Thời hạn: ${c.startDate} - ${c.endDate}")
                        Text("Giá thuê: ${formatVnd(c.monthlyRent)}/tháng")
                        Text("Tiền cọc: ${formatVnd(c.depositAmount)}")
                        if (c.notes.isNotBlank()) {
                            HorizontalDivider(color = RoomCareColors.BorderLight)
                            Text("Ghi chú: ${c.notes}", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContractDialog = false }) { Text("Đóng") }
            }
        )
    }
}

@Composable
fun NotificationsScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: (() -> Unit)? = null
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<NotificationEntity>>(emptyList()) }

    val category = when (tabIndex) {
        1 -> "system"
        2 -> "payment"
        else -> ""
    }

    LaunchedEffect(category) {
        items = repo.listNotifications(session.organizationId, category)
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Thông báo", onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tabIndex, containerColor = Color.White) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Tất cả") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Hệ thống") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Thanh toán") })
            }

            if (items.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Notifications,
                    title = "Chưa có thông báo",
                    subtitle = "Các cập nhật về hóa đơn và hệ thống sẽ hiển thị tại đây."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { n ->
                        NhpCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (n.category == "payment") Icons.Filled.CheckCircle else Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = if (n.category == "payment") RoomCareColors.SuccessText else RoomCareColors.PrimaryBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(n.title, fontWeight = FontWeight.Bold)
                                    Text(n.message, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                    Text(n.timeLabel, style = MaterialTheme.typography.labelSmall, color = RoomCareColors.TextSecondary)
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
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NhpCard(modifier = modifier.clickable { onClick() }) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2)
        }
    }
}
