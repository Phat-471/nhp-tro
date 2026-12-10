package com.roomcare.app.feature.home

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.DashboardSummary
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors

@Composable
fun OwnerHomeScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onOpenNotifications: () -> Unit,
    onOpenRooms: () -> Unit,
    onQuickAddRoom: () -> Unit,
    onQuickCreateInvoice: () -> Unit,
    onQuickMeterReading: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenStaff: () -> Unit
) {
    var summary by remember { mutableStateOf<DashboardSummary?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.organizationId, reloadKey) {
        loadError = null
        try {
            summary = repo.getDashboardSummary(session.organizationId)
        } catch (e: Exception) {
            loadError = toUserFriendlyError(e, "Không thể tải tổng quan. Vui lòng thử lại.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RoomCareColors.Background)
            .verticalScroll(rememberScrollState())
    ) {
        HomeHeader(
            name = session.fullName.ifBlank { "Chủ trọ" },
            onOpenNotifications = onOpenNotifications
        )

        if (loadError != null && summary == null) {
            ErrorStateView(
                message = loadError!!,
                onRetry = { reloadKey += 1 }
            )
            return@Column
        }

        if (summary == null) {
            HomeSkeleton()
            return@Column
        }

        val data = summary!!
        val progress = if (data.totalExpectedVnd > 0) {
            (data.totalCollectedVnd.toFloat() / data.totalExpectedVnd.toFloat()).coerceIn(0f, 1f)
        } else 0f

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CollectionSummary(
                expected = data.totalExpectedVnd,
                collected = data.totalCollectedVnd,
                progress = progress,
                onClick = onOpenInvoices
            )

            Text("Tổng quan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OverviewTile(Icons.Filled.Home, data.roomCount.toString(), "Tổng số phòng", Modifier.weight(1f).clickable { onOpenRooms() })
                OverviewTile(Icons.Filled.Home, data.occupiedRoomCount.toString(), "Đang cho thuê", Modifier.weight(1f).clickable { onOpenRooms() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OverviewTile(Icons.Filled.Description, data.tenantCount.toString(), "Người thuê", Modifier.weight(1f).clickable { onOpenRooms() })
                OverviewTile(Icons.AutoMirrored.Filled.ReceiptLong, data.monthInvoiceCount.toString(), "Hóa đơn tháng", Modifier.weight(1f).clickable { onOpenInvoices() })
            }

            Text("Thao tác nhanh", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                QuickAction(Icons.Filled.AddHome, "Thêm phòng", Modifier.weight(1f), onQuickAddRoom)
                QuickAction(Icons.Filled.WaterDrop, "Nhập chỉ số", Modifier.weight(1f), onQuickMeterReading)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                QuickAction(Icons.AutoMirrored.Filled.ReceiptLong, "Tạo hóa đơn", Modifier.weight(1f), onQuickCreateInvoice)
                QuickAction(Icons.Filled.EditNote, "Thu – Chi", Modifier.weight(1f), onOpenExpenses)
            }
            if (session.hasPermission("maintenance") || session.role == "owner") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    if (session.hasPermission("maintenance")) {
                        QuickAction(Icons.Filled.Build, "Sửa chữa", Modifier.weight(1f), onOpenMaintenance)
                    }
                    if (session.role == "owner") {
                        QuickAction(Icons.Filled.Group, "Nhân viên", Modifier.weight(1f), onOpenStaff)
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Text("Việc cần xử lý", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ActionRow(Icons.Filled.AssignmentLate, "${data.monthInvoiceCount} hóa đơn trong tháng cần theo dõi", onOpenInvoices)
                    ActionRow(Icons.Filled.WaterDrop, "Kiểm tra và cập nhật chỉ số điện, nước", onQuickMeterReading)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(name: String, onOpenNotifications: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(RoomCareColors.Surface)
            .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("Xin chào,", style = MaterialTheme.typography.bodyMedium, color = RoomCareColors.TextSecondary)
            Spacer(modifier = Modifier.height(3.dp))
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        IconButton(onClick = onOpenNotifications) {
            Icon(Icons.Filled.Notifications, contentDescription = "Thông báo", tint = RoomCareColors.TextPrimary)
        }
    }
}

@Composable
private fun CollectionSummary(expected: Long, collected: Long, progress: Float, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = RoomCareColors.NavyHeader
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text("Tổng phải thu tháng này", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(formatVnd(expected), color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Đã thu ${formatVnd(collected)} · ${(progress * 100).toInt()}%", color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun OverviewTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    NhpCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = RoomCareColors.Surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(21.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = RoomCareColors.TextPrimary)
    }
}

@Composable
private fun HomeSkeleton() {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(172.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SkeletonBlock(112.dp, Modifier.weight(1f))
            SkeletonBlock(112.dp, Modifier.weight(1f))
        }
        SkeletonBlock(92.dp)
    }
}

@Composable
private fun SkeletonBlock(height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(RoomCareColors.BorderLight.copy(alpha = 0.65f))
    )
}
