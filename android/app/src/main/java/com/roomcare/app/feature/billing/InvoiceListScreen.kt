package com.roomcare.app.feature.billing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import com.roomcare.app.core.network.ImageUploadHelper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.InvoicePreview
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.PendingPaymentItem
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.PaymentEntity
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.network.OrgSettingsDto
import com.roomcare.app.core.ui.BadgeTone
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.InvoiceShareHelper
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpAccentCard
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.QrCodeImage
import com.roomcare.app.core.ui.ScreenSkeletonList
import com.roomcare.app.core.ui.StatusBadge
import com.roomcare.app.core.ui.VietnamBanks
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch
import java.time.YearMonth

@Composable
fun InvoiceListScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onOpenCreateInvoice: () -> Unit,
    onOpenPayment: (InvoiceEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var invoices by remember { mutableStateOf<List<InvoiceEntity>>(emptyList()) }
    var pendingPayments by remember { mutableStateOf<List<PendingPaymentItem>>(emptyList()) }
    var settings by remember { mutableStateOf<OrgSettingsDto?>(null) }
    var selectedForDetail by remember { mutableStateOf<InvoiceEntity?>(null) }
    var detailPayments by remember { mutableStateOf<List<PaymentEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = Tất cả, 1 = Chưa thu, 2 = Đã thu
    var searchQuery by remember { mutableStateOf("") }
    var previewProofUri by remember { mutableStateOf<String?>(null) }
    var adjustingInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }

    fun copyReminder(inv: InvoiceEntity) {
        val msg = InvoiceShareHelper.buildReminderMessage(inv, settings)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NHP Nhắc tiền phòng", msg))
        Toast.makeText(context, "Đã copy tin nhắn nhắc phòng ${inv.roomCode}", Toast.LENGTH_SHORT).show()
    }

    fun load() {
        scope.launch {
            isLoading = true
            loadError = null
            try {
                val all = repo.listInvoices(session.organizationId)
                invoices = if (session.role == "tenant") {
                    val room = repo.getRoomForTenant(session.organizationId, session.phone)
                    if (room != null) all.filter { it.roomId == room.id } else emptyList()
                } else {
                    all
                }
                if (session.hasPermission("payment")) {
                    pendingPayments = repo.listPendingPayments(session.organizationId)
                }
                settings = runCatching { repo.getSettings(session.organizationId) }.getOrNull()
            } catch (e: Exception) {
                loadError = toUserFriendlyError(e, "Không thể tải danh sách hóa đơn. Vui lòng thử lại.")
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    LaunchedEffect(selectedForDetail?.id) {
        val inv = selectedForDetail
        detailPayments = if (inv != null) repo.listPaymentsForInvoice(session.organizationId, inv.id) else emptyList()
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Hóa đơn & Thu tiền") },
        floatingActionButton = {
            if (session.role != "tenant" && session.hasPermission("payment")) {
                FloatingActionButton(
                    onClick = onOpenCreateInvoice,
                    containerColor = RoomCareColors.PrimaryBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Lập hóa đơn")
                }
            }
        }
    ) { innerPadding ->
        if (isLoading) {
            ScreenSkeletonList(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        if (loadError != null) {
            ErrorStateView(
                message = loadError!!,
                modifier = Modifier.padding(innerPadding),
                onRetry = { load() }
            )
            return@Scaffold
        }

        if (invoices.isEmpty()) {
            EmptyStateView(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                title = "Chưa có hóa đơn nào",
                subtitle = if (session.role != "tenant" && session.hasPermission("payment")) {
                    "Bấm nút bên dưới để lập hóa đơn cho kỳ này."
                } else {
                    "Khi chủ trọ phát hành hóa đơn, thông tin sẽ hiển thị tại đây."
                },
                modifier = Modifier.padding(innerPadding),
                actionLabel = if (session.role != "tenant" && session.hasPermission("payment")) "Lập hóa đơn" else null,
                onAction = if (session.role != "tenant" && session.hasPermission("payment")) onOpenCreateInvoice else null
            )
            return@Scaffold
        }

        val tabFiltered = when (filterTab) {
            1 -> invoices.filter { it.status != "paid" }
            2 -> invoices.filter { it.status == "paid" }
            else -> invoices
        }
        val normalizedQuery = searchQuery.trim().lowercase()
        val filteredInvoices = if (normalizedQuery.isBlank()) {
            tabFiltered
        } else {
            tabFiltered.filter {
                it.roomCode.lowercase().contains(normalizedQuery) ||
                    it.billingPeriod.lowercase().contains(normalizedQuery) ||
                    it.tenantName.lowercase().contains(normalizedQuery)
            }
        }
        val totalRemainingVnd = invoices.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0L) }

        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm phòng, kỳ (2026-12) hoặc tên khách...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                FilterChip(
                    selected = filterTab == 0,
                    onClick = { filterTab = 0 },
                    label = { Text("Tất cả (${invoices.size})") }
                )
                FilterChip(
                    selected = filterTab == 1,
                    onClick = { filterTab = 1 },
                    label = { Text("Còn nợ (${invoices.count { it.status != "paid" }})") }
                )
                FilterChip(
                    selected = filterTab == 2,
                    onClick = { filterTab = 2 },
                    label = { Text("Đã thu (${invoices.count { it.status == "paid" }})") }
                )
                }
            }
            if (totalRemainingVnd > 0 && session.role != "tenant") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RoomCareColors.PrimarySoft)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Tổng công nợ cần thu: ${formatVnd(totalRemainingVnd)}",
                        color = RoomCareColors.NavyHeader,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (actionError != null) {
                item {
                    Text(actionError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (pendingPayments.isNotEmpty() && session.hasPermission("payment")) {
                item {
                    Text(
                        "Chờ duyệt chuyển khoản (${pendingPayments.size})",
                        fontWeight = FontWeight.Bold,
                        color = RoomCareColors.WarningText
                    )
                }
                items(pendingPayments, key = { it.payment.id }) { item ->
                    NhpCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Phòng ${item.roomCode} (${item.billingPeriod}) · ${formatVnd(item.payment.amount)}", fontWeight = FontWeight.Bold)
                            if (item.payment.proofImageUri.isNotBlank()) {
                                TextButton(
                                    onClick = { previewProofUri = item.payment.proofImageUri },
                                    modifier = Modifier.padding(0.dp)
                                ) {
                                    Text("Xem ảnh biên lai đính kèm", color = RoomCareColors.PrimaryBlue)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            actionError = null
                                            try {
                                                repo.approvePendingPayment(session.organizationId, item.payment.id)
                                                load()
                                            } catch (e: Exception) {
                                                actionError = toUserFriendlyError(e, "Không thể duyệt thanh toán. Vui lòng thử lại.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Duyệt") }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            actionError = null
                                            try {
                                                repo.rejectPendingPayment(session.organizationId, item.payment.id)
                                                load()
                                            } catch (e: Exception) {
                                                actionError = toUserFriendlyError(e, "Không thể từ chối thanh toán. Vui lòng thử lại.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Từ chối", color = RoomCareColors.ErrorText) }
                            }
                        }
                    }
                }
            }

            items(filteredInvoices, key = { it.id }) { inv ->
                val remaining = (inv.totalAmount - inv.paidAmount).coerceAtLeast(0)
                val (badgeLabel, badgeTone) = when (inv.status) {
                    "paid" -> "Đã thanh toán" to BadgeTone.SUCCESS
                    "partial" -> "Trả một phần" to BadgeTone.INFO
                    "pending_review" -> "Chờ duyệt CK" to BadgeTone.WARNING
                    else -> "Chờ thanh toán" to BadgeTone.WARNING
                }
                NhpCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedForDetail = inv }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Phòng ${inv.roomCode} · ${inv.billingPeriod}", fontWeight = FontWeight.Bold)
                            StatusBadge(text = badgeLabel, tone = badgeTone)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Tổng: ${formatVnd(inv.totalAmount)}  ·  Còn nợ: ${formatVnd(remaining)}",
                            color = RoomCareColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { InvoiceShareHelper.shareInvoiceImage(context, inv, settings) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Chia sẻ hóa đơn", modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gửi Zalo")
                            }
                            if (inv.status != "paid" && (session.role == "tenant" || session.hasPermission("payment"))) {
                                Button(
                                    onClick = { onOpenPayment(inv) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (session.role == "tenant") "Báo chuyển khoản" else "Thanh toán")
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (selectedForDetail != null) {
        val inv = selectedForDetail!!
        val remaining = (inv.totalAmount - inv.paidAmount).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = { selectedForDetail = null },
            title = { Text("Chi tiết hóa đơn ${inv.roomCode} (${inv.billingPeriod})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    InvoiceDetailTextRow("Tiền phòng", formatVnd(inv.rentAmount))
                    InvoiceDetailTextRow("Điện (${inv.electricityUsage} kWh)", formatVnd(inv.electricityAmount))
                    InvoiceDetailTextRow("Nước (${inv.waterUsage})", formatVnd(inv.waterAmount))
                    if (inv.serviceBreakdown.isNotBlank()) {
                        inv.serviceBreakdown.lines().forEach { line ->
                            val parts = line.split(":")
                            if (parts.size == 2) InvoiceDetailTextRow(parts[0].trim(), parts[1].trim())
                        }
                    } else if (inv.otherServiceAmount > 0) {
                        InvoiceDetailTextRow("Dịch vụ & phụ phí", formatVnd(inv.otherServiceAmount))
                    }
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    InvoiceDetailTextRow("Tổng cộng", formatVnd(inv.totalAmount))
                    InvoiceDetailTextRow("Đã thanh toán", formatVnd(inv.paidAmount))
                    InvoiceDetailTextRow("Còn nợ", formatVnd(remaining))

                    if (detailPayments.isNotEmpty()) {
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        Text("Lịch sử thu (${detailPayments.size} lần)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                        detailPayments.forEach { p ->
                            val methodStr = if (p.method == "cash") "Tiền mặt" else "Chuyển khoản"
                            Text("• ${formatVnd(p.amount)} ($methodStr)", style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                        }
                    }
                    if (session.role != "tenant" && remaining > 0) {
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { copyReminder(inv) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy nhắc")
                            }
                            OutlinedButton(
                                onClick = { InvoiceShareHelper.shareReminderText(context, inv, settings) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Nhắn Zalo")
                            }
                        }
                    }
                    if (session.role != "tenant" && session.hasPermission("payment") && inv.status != "cancelled") {
                        OutlinedButton(
                            onClick = {
                                adjustingInvoice = inv
                                selectedForDetail = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Điều chỉnh hóa đơn (+/-)")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    InvoiceShareHelper.shareInvoiceImage(context, inv, settings)
                }) {
                    Text("Gửi ảnh/QR")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedForDetail = null }) { Text("Đóng") }
            }
        )
    }

    if (adjustingInvoice != null) {
        val targetInv = adjustingInvoice!!
        var isAddition by remember { mutableStateOf(false) }
        var amountText by remember { mutableStateOf("") }
        var reasonText by remember { mutableStateOf("") }
        var adjError by remember { mutableStateOf<String?>(null) }
        var isSubmittingAdj by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { adjustingInvoice = null },
            title = { Text("Điều chỉnh hóa đơn ${targetInv.roomCode}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isAddition,
                            onClick = { isAddition = false },
                            label = { Text("Giảm trừ (-)") }
                        )
                        FilterChip(
                            selected = isAddition,
                            onClick = { isAddition = true },
                            label = { Text("Cộng thêm (+)") }
                        )
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Số tiền (VND)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text("Lý do điều chỉnh *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (adjError != null) {
                        Text(adjError!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmittingAdj,
                    onClick = {
                        val absVal = amountText.toLongOrNull() ?: 0L
                        if (absVal <= 0 || reasonText.isBlank()) {
                            adjError = "Nhập số tiền > 0 và lý do điều chỉnh"
                            return@Button
                        }
                        val delta = if (isAddition) absVal else -absVal
                        isSubmittingAdj = true
                        scope.launch {
                            try {
                                repo.adjustInvoice(session.organizationId, targetInv.id, delta, reasonText)
                                adjustingInvoice = null
                                load()
                            } catch (e: Exception) {
                                adjError = toUserFriendlyError(e, "Không thể điều chỉnh hóa đơn.")
                            } finally {
                                isSubmittingAdj = false
                            }
                        }
                    }
                ) { Text(if (isSubmittingAdj) "Đang lưu..." else "Lưu điều chỉnh") }
            },
            dismissButton = {
                TextButton(onClick = { adjustingInvoice = null }) { Text("Hủy") }
            }
        )
    }

    if (previewProofUri != null) {
        var bitmap by remember(previewProofUri) { mutableStateOf<ImageBitmap?>(null) }
        var loadingImg by remember(previewProofUri) { mutableStateOf(true) }
        LaunchedEffect(previewProofUri) {
            loadingImg = true
            bitmap = ImageUploadHelper.loadBitmap(context, previewProofUri!!)?.asImageBitmap()
            loadingImg = false
        }
        AlertDialog(
            onDismissRequest = { previewProofUri = null },
            title = { Text("Ảnh biên lai chuyển khoản", fontWeight = FontWeight.Bold) },
            text = {
                if (loadingImg) {
                    Text("Đang tải ảnh...", color = RoomCareColors.TextSecondary)
                } else if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = "Ảnh biên lai chuyển khoản",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Text(
                        "Không thể tải ảnh từ đường dẫn (${previewProofUri}). Vui lòng kiểm tra lại kết nối hoặc yêu cầu gửi ảnh qua Zalo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoomCareColors.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewProofUri = null }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun InvoiceDetailTextRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = RoomCareColors.TextSecondary)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CreateInvoiceScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    initialRoomId: String? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onCreated: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var rooms by remember { mutableStateOf<List<RoomEntity>>(emptyList()) }
    var selectedRoomId by remember { mutableStateOf(initialRoomId.orEmpty()) }
    val currentMonth = remember { YearMonth.now() }
    val periodOptions = remember {
        listOf(
            currentMonth.minusMonths(1).toString(),
            currentMonth.toString(),
            currentMonth.plusMonths(1).toString()
        )
    }
    var billingPeriod by remember { mutableStateOf(currentMonth.toString()) }
    var otherFeeText by remember { mutableStateOf("0") }
    var preview by remember { mutableStateOf<InvoicePreview?>(null) }
    var hasActiveContract by remember { mutableStateOf(true) }
    var zeroUtilityWarning by remember { mutableStateOf(false) }
    var quickTenantName by remember { mutableStateOf("") }
    var quickTenantPhone by remember { mutableStateOf("") }
    var quickDepositText by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoadingRooms by remember { mutableStateOf(true) }
    var modeTab by remember { mutableIntStateOf(if (initialRoomId.isNullOrBlank()) 1 else 0) } // 0 = Từng phòng, 1 = Hàng loạt
    var batchPreviews by remember { mutableStateOf<List<InvoicePreview>>(emptyList()) }
    val batchChecked = remember { mutableStateMapOf<String, Boolean>() }
    var batchStatusMessage by remember { mutableStateOf<String?>(null) }
    var batchLoading by remember { mutableStateOf(false) }

    LaunchedEffect(modeTab, billingPeriod, rooms) {
        if (modeTab == 1 && billingPeriod.trim().length == 7 && rooms.isNotEmpty()) {
            batchLoading = true
            batchStatusMessage = null
            try {
                val period = billingPeriod.trim()
                val existingInvoices = repo.listInvoices(session.organizationId)
                    .filter { it.billingPeriod == period }
                    .map { it.roomId }
                    .toSet()
                val candidates = mutableListOf<InvoicePreview>()
                for (room in rooms.filter { it.status == "occupied" && !existingInvoices.contains(it.id) }) {
                    val contract = repo.getLatestContractForRoom(session.organizationId, room.id)
                    if (contract != null && contract.status == "active") {
                        val prev = runCatching {
                            repo.previewInvoice(session.organizationId, room.id, period, 0L)
                        }.getOrNull()
                        if (prev != null) {
                            candidates.add(prev)
                            if (!batchChecked.containsKey(room.id)) {
                                batchChecked[room.id] = true
                            }
                        }
                    }
                }
                batchPreviews = candidates
            } catch (e: Exception) {
                batchStatusMessage = toUserFriendlyError(e, "Không thể tải danh sách lập hàng loạt.")
            } finally {
                batchLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        isLoadingRooms = true
        val all = repo.listRooms(session.organizationId, "")
        rooms = all.sortedByDescending { it.status == "occupied" }
        if (selectedRoomId.isBlank() && rooms.isNotEmpty()) {
            selectedRoomId = rooms.first().id
        }
        val settings = runCatching { repo.getSettings(session.organizationId) }.getOrNull()
        zeroUtilityWarning = settings != null && (settings.electricityUnitPrice == 0L || settings.waterUnitPrice == 0L)
        isLoadingRooms = false
    }

    LaunchedEffect(selectedRoomId, billingPeriod, otherFeeText) {
        if (selectedRoomId.isNotBlank() && billingPeriod.length == 7) {
            try {
                val p = repo.previewInvoice(
                    orgId = session.organizationId,
                    roomId = selectedRoomId,
                    billingPeriod = billingPeriod,
                    otherServiceAmount = otherFeeText.toLongOrNull() ?: 0L
                )
                preview = p
                val activeContract = repo.getLatestContractForRoom(session.organizationId, selectedRoomId)
                    ?.takeIf { it.status == "active" }
                hasActiveContract = activeContract != null || p.room.tenantPhone.isNotBlank()
                if (!hasActiveContract) {
                    quickTenantName = p.room.tenantName
                    quickTenantPhone = p.room.tenantPhone
                    quickDepositText = p.room.basePrice.toString()
                }
                errorMessage = null
            } catch (e: Exception) {
                preview = null
                errorMessage = toUserFriendlyError(e, "Không thể tính tạm tính hóa đơn. Vui lòng thử lại.")
            }
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Lập hóa đơn", onBack = onBack) }
    ) { innerPadding ->
        if (isLoadingRooms) {
            ScreenSkeletonList(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        if (rooms.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.Home,
                title = "Chưa có phòng nào",
                subtitle = "Hãy thêm phòng ở mục Phòng trước khi lập hóa đơn.",
                modifier = Modifier.padding(innerPadding),
                actionLabel = "Quay lại",
                onAction = onBack
            )
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = modeTab, containerColor = Color.White) {
                Tab(selected = modeTab == 0, onClick = { modeTab = 0 }, text = { Text("Từng phòng") })
                Tab(selected = modeTab == 1, onClick = { modeTab = 1 }, text = { Text("Lập hàng loạt") })
            }

            if (modeTab == 1) {
                val selectedPreviews = batchPreviews.filter { batchChecked[it.room.id] == true }
                val batchTotalVnd = selectedPreviews.sumOf { it.totalAmount }
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("Kỳ hóa đơn", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(periodOptions) { p ->
                                    FilterChip(
                                        selected = billingPeriod == p,
                                        onClick = { billingPeriod = p },
                                        label = { Text(p) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = billingPeriod,
                                onValueChange = { billingPeriod = it },
                                label = { Text("Hoặc nhập kỳ khác (YYYY-MM)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (batchLoading) {
                            item {
                                Text("Đang tính tạm tính các phòng...", color = RoomCareColors.TextSecondary)
                            }
                        } else if (batchPreviews.isEmpty()) {
                            item {
                                NhpCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "Tất cả phòng đang có hợp đồng đều đã lập hóa đơn kỳ ${billingPeriod.trim()}, hoặc chưa có phòng nào đang thuê có hợp đồng.",
                                        modifier = Modifier.padding(16.dp),
                                        color = RoomCareColors.TextSecondary
                                    )
                                }
                            }
                        } else {
                            items(batchPreviews, key = { it.room.id }) { p ->
                                val isSelected = batchChecked[p.room.id] == true
                                NhpCard(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        batchChecked[p.room.id] = !isSelected
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { batchChecked[p.room.id] = it }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Phòng ${p.room.code} · ${p.room.tenantName.ifBlank { "Đang thuê" }}",
                                                fontWeight = FontWeight.Bold,
                                                color = RoomCareColors.NavyHeader
                                            )
                                            Text(
                                                "Phòng ${formatVnd(p.rentAmount)} + Điện ${p.electricityUsage} kWh + Nước ${if (p.waterIsFixed) "cố định" else "${p.waterUsage} m³"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = RoomCareColors.TextSecondary
                                            )
                                        }
                                        Text(
                                            formatVnd(p.totalAmount),
                                            fontWeight = FontWeight.Bold,
                                            color = RoomCareColors.PrimaryBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                    androidx.compose.material3.Surface(color = Color.White, shadowElevation = 4.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            if (batchStatusMessage != null) {
                                Text(batchStatusMessage!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Đã chọn ${selectedPreviews.size} phòng", color = RoomCareColors.TextSecondary)
                                Text(
                                    "Tổng dự thu: ${formatVnd(batchTotalVnd)}",
                                    fontWeight = FontWeight.Bold,
                                    color = RoomCareColors.NavyHeader
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        isSubmitting = true
                                        batchStatusMessage = null
                                        var createdCount = 0
                                        var failMsg: String? = null
                                        for (item in selectedPreviews) {
                                            try {
                                                repo.createInvoiceForRoom(
                                                    orgId = session.organizationId,
                                                    roomId = item.room.id,
                                                    billingPeriod = billingPeriod.trim(),
                                                    otherServiceAmount = 0L
                                                )
                                                createdCount++
                                            } catch (e: Exception) {
                                                failMsg = "Phòng ${item.room.code}: ${toUserFriendlyError(e, "Lỗi tạo hóa đơn")}"
                                                break
                                            }
                                        }
                                        isSubmitting = false
                                        if (failMsg != null) {
                                            batchStatusMessage = "Đã tạo $createdCount hóa đơn. Dừng tại $failMsg"
                                        } else {
                                            onCreated()
                                        }
                                    }
                                },
                                enabled = selectedPreviews.isNotEmpty() && !isSubmitting,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RoomCareColors.PrimaryBlue),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Icon(Icons.Filled.DoneAll, contentDescription = null)
                                Text(
                                    if (isSubmitting) "  Đang chốt hóa đơn..." else "  Chốt ${selectedPreviews.size} hóa đơn đã chọn",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

            Text("Chọn phòng", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rooms, key = { it.id }) { room ->
                    FilterChip(
                        selected = selectedRoomId == room.id,
                        onClick = { selectedRoomId = room.id },
                        label = { Text(room.code) }
                    )
                }
            }

            Text("Kỳ hóa đơn", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(periodOptions) { p ->
                    FilterChip(
                        selected = billingPeriod == p,
                        onClick = { billingPeriod = p },
                        label = { Text(p) }
                    )
                }
            }

            OutlinedTextField(
                value = billingPeriod,
                onValueChange = { billingPeriod = it },
                label = { Text("Hoặc nhập kỳ khác (YYYY-MM)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = otherFeeText,
                onValueChange = { otherFeeText = it },
                label = { Text("Phụ phí phát sinh thêm (VND)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (preview != null) {
                val p = preview!!
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InvoiceLineRow(Icons.Filled.Home, RoomCareColors.PrimaryBlue, "Tiền phòng", formatVnd(p.rentAmount))
                        InvoiceLineRow(Icons.Filled.Bolt, RoomCareColors.WarningText, "Điện (${p.electricityUsage} kWh)", formatVnd(p.electricityAmount))
                        InvoiceLineRow(
                            Icons.Filled.WaterDrop,
                            RoomCareColors.AccentCyan,
                            if (p.waterIsFixed) "Nước (cố định)" else "Nước (${p.waterUsage} m³)",
                            formatVnd(p.waterAmount)
                        )
                        if (p.configuredServiceAmount > 0) {
                            InvoiceLineRow(Icons.Filled.Build, RoomCareColors.SuccessText, "Dịch vụ phòng", formatVnd(p.configuredServiceAmount))
                            if (p.serviceBreakdown.isNotBlank()) {
                                Text(p.serviceBreakdown, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                            }
                        }
                        if (p.otherServiceAmount > 0) {
                            InvoiceLineRow(Icons.Filled.Build, RoomCareColors.PurpleText, "Phụ phí thêm", formatVnd(p.otherServiceAmount))
                        }
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tổng cộng", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                formatVnd(p.totalAmount),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge,
                                color = RoomCareColors.PrimaryBlue
                            )
                        }
                    }
                }
            }

            if (zeroUtilityWarning) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = RoomCareColors.WarningText)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Đơn giá điện/nước hiện đang là 0đ",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RoomCareColors.WarningText
                            )
                            Text(
                                "Vào Cài đặt để nhập giá điện (kWh) và nước nếu muốn tính tiền tự động.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoomCareColors.TextSecondary
                            )
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("Cài đặt")
                        }
                    }
                }
            }

            if (preview != null && !hasActiveContract) {
                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Phòng ${preview!!.room.code} chưa có hợp đồng",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = RoomCareColors.NavyHeader
                        )
                        Text(
                            "Nhập nhanh thông tin khách thuê để tạo hợp đồng và chốt hóa đơn ngay:",
                            style = MaterialTheme.typography.bodySmall,
                            color = RoomCareColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = quickTenantName,
                            onValueChange = { quickTenantName = it },
                            label = { Text("Tên người thuê") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = quickTenantPhone,
                            onValueChange = { quickTenantPhone = it },
                            label = { Text("SĐT người thuê *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = quickDepositText,
                            onValueChange = { quickDepositText = it },
                            label = { Text("Tiền cọc (VND)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Text(errorMessage!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    scope.launch {
                        isSubmitting = true
                        errorMessage = null
                        try {
                            if (!hasActiveContract) {
                                if (quickTenantPhone.isBlank()) {
                                    errorMessage = "Vui lòng nhập SĐT người thuê để tạo hợp đồng cho phòng ${preview?.room?.code.orEmpty()}"
                                    isSubmitting = false
                                    return@launch
                                }
                                repo.createContractForRoom(
                                    orgId = session.organizationId,
                                    roomId = selectedRoomId,
                                    tenantName = quickTenantName,
                                    tenantPhone = quickTenantPhone,
                                    depositAmount = quickDepositText.toLongOrNull() ?: (preview?.room?.basePrice ?: 0L)
                                )
                                hasActiveContract = true
                            }
                            repo.createInvoiceForRoom(
                                orgId = session.organizationId,
                                roomId = selectedRoomId,
                                billingPeriod = billingPeriod.trim(),
                                otherServiceAmount = otherFeeText.toLongOrNull() ?: 0L
                            )
                            onCreated()
                        } catch (e: Exception) {
                            errorMessage = toUserFriendlyError(e, "Không thể tạo hóa đơn. Vui lòng thử lại.")
                        } finally {
                            isSubmitting = false
                        }
                    }
                },
                enabled = preview != null && !isSubmitting,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(
                    when {
                        isSubmitting -> "Đang xử lý..."
                        !hasActiveContract -> "Tạo hợp đồng & Lập hóa đơn"
                        else -> "Tạo hóa đơn"
                    }
                )
            }
        }
        }
    }
}

@Composable
fun PaymentScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    invoice: InvoiceEntity,
    onBack: () -> Unit,
    onPaid: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTenant = session.role == "tenant"
    val remaining = (invoice.totalAmount - invoice.paidAmount).coerceAtLeast(0)
    var payAmountText by remember { mutableStateOf(remaining.toString()) }
    var selectedMethod by remember { mutableStateOf("bank_transfer") }
    var proofImageUri by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf<OrgSettingsDto?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val proofPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            proofImageUri = uri.toString()
        }
    }

    LaunchedEffect(Unit) {
        try {
            settings = repo.getSettings(session.organizationId)
        } catch (_: Exception) {
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Thanh toán", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(RoomCareColors.NavyHeader)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Còn cần thanh toán", color = Color.White.copy(alpha = 0.9f))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        formatVnd(remaining),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedTextField(
                value = payAmountText,
                onValueChange = { payAmountText = it },
                label = { Text("Số tiền thu lần này (VND)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = payAmountText == (remaining / 2).toString(),
                    onClick = { payAmountText = (remaining / 2).coerceAtLeast(1).toString() },
                    label = { Text("Trả 50%") }
                )
                FilterChip(
                    selected = payAmountText == remaining.toString(),
                    onClick = { payAmountText = remaining.toString() },
                    label = { Text("Trả đủ (${formatVnd(remaining)})") }
                )
            }

            Text("Phương thức thanh toán", fontWeight = FontWeight.Bold)
            NhpCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    PaymentOptionRow(
                        icon = Icons.Filled.Payments,
                        iconTint = RoomCareColors.SuccessText,
                        iconBg = RoomCareColors.SuccessBg,
                        label = "Tiền mặt",
                        selected = selectedMethod == "cash"
                    ) { selectedMethod = "cash" }
                    HorizontalDivider(color = RoomCareColors.BorderLight)
                    PaymentOptionRow(
                        icon = Icons.Filled.AccountBalance,
                        iconTint = RoomCareColors.PrimaryBlue,
                        iconBg = RoomCareColors.PrimarySoft,
                        label = "Chuyển khoản (Mã QR VietQR)",
                        selected = selectedMethod == "bank_transfer"
                    ) { selectedMethod = "bank_transfer" }
                }
            }

            if (selectedMethod == "bank_transfer") {
                NhpAccentCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RoomCareColors.SilverBorder
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Quét mã VietQR để chuyển đúng số tiền",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RoomCareColors.NavyHeader
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (invoice.qrPayload.isNotBlank()) {
                            QrCodeImage(payload = invoice.qrPayload, size = 200.dp)
                            settings?.let { s ->
                                val bankName = VietnamBanks.findByBin(s.bankBin)?.shortName ?: s.bankBin
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("$bankName · ${s.bankAccountNo}", fontWeight = FontWeight.SemiBold, color = RoomCareColors.NavyHeader)
                                if (s.bankAccountName.isNotBlank()) {
                                    Text(s.bankAccountName, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { InvoiceShareHelper.shareInvoiceImage(context, invoice, settings) },
                                border = androidx.compose.foundation.BorderStroke(1.dp, RoomCareColors.PrimaryBlue)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Chia sẻ hóa đơn và QR", tint = RoomCareColors.PrimaryBlue, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gửi hóa đơn & QR qua Zalo", color = RoomCareColors.PrimaryBlue)
                            }
                        } else {
                            Text(
                                "Chưa cấu hình tài khoản ngân hàng. Hãy vào Cài đặt -> Ngân hàng nhận chuyển khoản để chọn ngân hàng.",
                                color = RoomCareColors.WarningText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (isTenant) {
                OutlinedButton(
                    onClick = { proofPicker.launch("image/*") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (proofImageUri.isBlank()) "Đính kèm ảnh biên lai chuyển khoản"
                        else "Đã chọn ảnh biên lai (chạm để đổi)"
                    )
                }
            }

            if (errorMessage != null) {
                Text(errorMessage!!, color = RoomCareColors.ErrorText, style = MaterialTheme.typography.bodySmall)
            }

            var isSubmittingPay by remember { mutableStateOf(false) }

            Button(
                enabled = !isSubmittingPay,
                onClick = {
                    val payAmt = payAmountText.toLongOrNull()
                    if (payAmt == null || payAmt <= 0 || payAmt > remaining) {
                        errorMessage = "Số tiền phải từ 1đ đến ${formatVnd(remaining)}"
                        return@Button
                    }
                    isSubmittingPay = true
                    scope.launch {
                        try {
                            if (isTenant) {
                                val uploadedProofUrl = if (proofImageUri.isNotBlank()) {
                                    repo.uploadImageIfConnected(context, proofImageUri)
                                } else ""
                                repo.submitTenantTransfer(session.organizationId, invoice.id, payAmt, uploadedProofUrl)
                            } else {
                                repo.recordPayment(session.organizationId, invoice.id, payAmt, selectedMethod)
                            }
                            onPaid()
                        } catch (e: Exception) {
                            errorMessage = toUserFriendlyError(e, "Không thể ghi nhận thanh toán. Vui lòng thử lại.")
                        } finally {
                            isSubmittingPay = false
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(
                    if (isSubmittingPay) "Đang gửi..."
                    else if (isTenant) "Gửi xác nhận đã chuyển khoản"
                    else "Xác nhận thanh toán"
                )
            }
        }
    }
}

@Composable
private fun InvoiceLineRow(icon: ImageVector, tint: Color, label: String, amount: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text("  $label")
        }
        Text(amount, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PaymentOptionRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Box(
            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(label, fontWeight = FontWeight.Medium)
    }
}
