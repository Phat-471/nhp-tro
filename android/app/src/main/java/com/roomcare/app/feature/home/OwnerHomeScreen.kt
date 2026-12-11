package com.roomcare.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.DashboardSummary
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.NhpSectionHeader
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors

private data class QuickActionSpec(
    val icon: ImageVector,
    val label: String,
    val iconBg: Color,
    val iconTint: Color,
    val onClick: () -> Unit
)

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
    onOpenStaff: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<DashboardSummary?>(null) }
    var pendingSyncCount by remember { mutableIntStateOf(0) }
    var isSyncingNow by remember { mutableStateOf(false) }
    var syncNotice by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(session.organizationId, reloadKey) {
        loadError = null
        try {
            summary = repo.getDashboardSummary(session.organizationId)
            pendingSyncCount = repo.pendingSyncCount(session.organizationId)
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
        val actionTotal = (summary?.pendingPaymentCount ?: 0) + (summary?.openMaintenanceCount ?: 0)
        HomeHeader(
            name = session.fullName.ifBlank { "Chủ trọ" },
            orgName = summary?.organizationName.orEmpty(),
            hasAlerts = actionTotal > 0 || (summary?.hasMissingUtilityPrices == true),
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
        val remainingVnd = (data.totalExpectedVnd - data.totalCollectedVnd).coerceAtLeast(0L)
        val occupancyRate = if (data.roomCount > 0) (data.occupiedRoomCount * 100) / data.roomCount else 0

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (pendingSyncCount > 0 || !syncNotice.isNullOrBlank()) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Filled.CloudSync,
                                contentDescription = "Trạng thái đồng bộ",
                                tint = RoomCareColors.PrimaryBlue
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = syncNotice ?: "Có $pendingSyncCount thay đổi offline chờ đồng bộ",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoomCareColors.NavyHeader,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (pendingSyncCount > 0) {
                            TextButton(
                                enabled = !isSyncingNow,
                                onClick = {
                                    isSyncingNow = true
                                    syncNotice = null
                                    scope.launch {
                                        repo.syncNow()
                                        pendingSyncCount = repo.pendingSyncCount(session.organizationId)
                                        syncNotice = if (pendingSyncCount == 0) {
                                            "Đã đồng bộ xong dữ liệu lên máy chủ!"
                                        } else {
                                            "Còn $pendingSyncCount mục chờ mạng ổn định."
                                        }
                                        isSyncingNow = false
                                        reloadKey += 1
                                    }
                                }
                            ) {
                                Text(if (isSyncingNow) "Đang gửi..." else "Đồng bộ")
                            }
                        }
                    }
                }
            }

            CollectionSummary(
                expected = data.totalExpectedVnd,
                collected = data.totalCollectedVnd,
                remaining = remainingVnd,
                progress = progress,
                onClick = onOpenInvoices
            )

            NhpSectionHeader(title = "Tình hình vận hành")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OverviewTile(
                    icon = Icons.Filled.MeetingRoom,
                    iconBg = RoomCareColors.InfoBg,
                    iconTint = RoomCareColors.PrimaryBlue,
                    value = "${data.occupiedRoomCount}/${data.roomCount}",
                    label = "Đang thuê ($occupancyRate%)",
                    modifier = Modifier.weight(1f).clickable { onOpenRooms() }
                )
                OverviewTile(
                    icon = Icons.Filled.Home,
                    iconBg = RoomCareColors.TealBg,
                    iconTint = RoomCareColors.TealText,
                    value = data.vacantRoomCount.toString(),
                    label = "Phòng còn trống",
                    modifier = Modifier.weight(1f).clickable { onOpenRooms() }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OverviewTile(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    iconBg = RoomCareColors.WarningBg,
                    iconTint = RoomCareColors.WarningText,
                    value = data.unpaidInvoiceCount.toString(),
                    label = "Hóa đơn chưa thu",
                    modifier = Modifier.weight(1f).clickable { onOpenInvoices() }
                )
                OverviewTile(
                    icon = Icons.Filled.AssignmentLate,
                    iconBg = if (actionTotal > 0) RoomCareColors.PurpleBg else RoomCareColors.SuccessBg,
                    iconTint = if (actionTotal > 0) RoomCareColors.PurpleText else RoomCareColors.SuccessText,
                    value = actionTotal.toString(),
                    label = "Duyệt thu & Sửa chữa",
                    modifier = Modifier.weight(1f).clickable {
                        if (data.pendingPaymentCount > 0) onOpenInvoices() else onOpenMaintenance()
                    }
                )
            }

            NhpSectionHeader(title = "Thao tác nhanh")
            val quickActions = buildList {
                if (session.hasPermission("room")) {
                    add(QuickActionSpec(Icons.Filled.AddHome, "Thêm phòng", RoomCareColors.InfoBg, RoomCareColors.PrimaryBlue, onQuickAddRoom))
                }
                if (session.hasPermission("meter")) {
                    add(QuickActionSpec(Icons.Filled.WaterDrop, "Điện nước", RoomCareColors.TealBg, RoomCareColors.TealText, onQuickMeterReading))
                }
                if (session.hasPermission("payment")) {
                    add(QuickActionSpec(Icons.AutoMirrored.Filled.ReceiptLong, "Lập hóa đơn", RoomCareColors.SuccessBg, RoomCareColors.SuccessText, onQuickCreateInvoice))
                }
                add(QuickActionSpec(Icons.Filled.EditNote, "Thu – Chi", RoomCareColors.PurpleBg, RoomCareColors.PurpleText, onOpenExpenses))
                if (session.hasPermission("maintenance")) {
                    add(QuickActionSpec(Icons.Filled.Build, "Sửa chữa", RoomCareColors.WarningBg, RoomCareColors.WarningText, onOpenMaintenance))
                }
                if (session.role == "owner") {
                    add(QuickActionSpec(Icons.Filled.Group, "Nhân viên", RoomCareColors.IndigoBg, RoomCareColors.IndigoText, onOpenStaff))
                }
            }
            quickActions.chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEach { item ->
                        QuickActionTile(item, Modifier.weight(1f))
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            NhpSectionHeader(title = "Việc cần xử lý")
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val hasAnyTask = data.pendingPaymentCount > 0 ||
                        data.unpaidInvoiceCount > 0 ||
                        data.openMaintenanceCount > 0 ||
                        data.hasMissingUtilityPrices

                    if (data.hasMissingUtilityPrices) {
                        ActionRow(
                            icon = Icons.Filled.Tune,
                            iconBg = RoomCareColors.WarningBg,
                            iconTint = RoomCareColors.WarningText,
                            title = "Chưa cấu hình đơn giá điện hoặc nước",
                            subtitle = "Thiết lập giá điện/nước để lập hóa đơn tự động",
                            badgeCount = null,
                            onClick = onOpenSettings
                        )
                    }
                    if (data.pendingPaymentCount > 0) {
                        ActionRow(
                            icon = Icons.Filled.Payments,
                            iconBg = RoomCareColors.PurpleBg,
                            iconTint = RoomCareColors.PurpleText,
                            title = "Chuyển khoản chờ duyệt",
                            subtitle = "Kiểm tra biên lai và xác nhận thu tiền",
                            badgeCount = data.pendingPaymentCount,
                            onClick = onOpenInvoices
                        )
                    }
                    if (data.unpaidInvoiceCount > 0) {
                        ActionRow(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            iconBg = RoomCareColors.InfoBg,
                            iconTint = RoomCareColors.PrimaryBlue,
                            title = "Hóa đơn còn nợ (${formatVnd(remainingVnd)})",
                            subtitle = "Theo dõi và ghi nhận thanh toán",
                            badgeCount = data.unpaidInvoiceCount,
                            onClick = onOpenInvoices
                        )
                    }
                    if (data.openMaintenanceCount > 0) {
                        ActionRow(
                            icon = Icons.Filled.Build,
                            iconBg = RoomCareColors.ErrorBg,
                            iconTint = RoomCareColors.ErrorText,
                            title = "Yêu cầu sửa chữa chưa xong",
                            subtitle = "Cập nhật tiến độ xử lý sự cố phòng trọ",
                            badgeCount = data.openMaintenanceCount,
                            onClick = onOpenMaintenance
                        )
                    }
                    if (!hasAnyTask) {
                        ActionRow(
                            icon = Icons.Filled.CheckCircle,
                            iconBg = RoomCareColors.SuccessBg,
                            iconTint = RoomCareColors.SuccessText,
                            title = "Vận hành đang ổn định",
                            subtitle = "Nhấn để nhập chỉ số điện nước kỳ mới",
                            badgeCount = null,
                            onClick = onQuickMeterReading
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    name: String,
    orgName: String,
    hasAlerts: Boolean,
    onOpenNotifications: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = RoomCareColors.NavyHeader
    ) {
        Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "N"
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(RoomCareColors.AccentCyan)
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = orgName.ifBlank { "NHP Trọ" },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Xin chào, $name",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onOpenNotifications) {
                Box {
                    Icon(Icons.Filled.Notifications, contentDescription = "Thông báo", tint = Color.White)
                    if (hasAlerts) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(RoomCareColors.WarningText)
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.5.dp,
            color = RoomCareColors.AccentCyan.copy(alpha = 0.75f)
        )
        }
    }
}

@Composable
private fun CollectionSummary(
    expected: Long,
    collected: Long,
    remaining: Long,
    progress: Float,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = RoomCareColors.PrimaryBlue,
        border = BorderStroke(1.dp, RoomCareColors.AccentCyan.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Doanh thu hóa đơn",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "${(progress * 100).toInt()}% đã thu",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                formatVnd(collected),
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                color = RoomCareColors.AccentCyan,
                trackColor = Color.White.copy(alpha = 0.24f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Tổng lập: ${formatVnd(expected)}",
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Còn lại: ${formatVnd(remaining)}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun OverviewTile(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    NhpCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
        }
    }
}

@Composable
private fun QuickActionTile(spec: QuickActionSpec, modifier: Modifier) {
    NhpCard(modifier = modifier.clickable { spec.onClick() }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(spec.iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(spec.icon, contentDescription = null, tint = spec.iconTint, modifier = Modifier.size(22.dp))
            }
            Text(
                text = spec.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeCount: Int?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = RoomCareColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
        }
        if (badgeCount != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconBg
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = iconTint,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        } else {
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = RoomCareColors.TextSecondary)
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(162.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SkeletonBlock(108.dp, Modifier.weight(1f))
            SkeletonBlock(108.dp, Modifier.weight(1f))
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
