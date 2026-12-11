package com.roomcare.app.feature.expense

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.ProfitSummary
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.NhpCard
import com.roomcare.app.core.ui.ScreenSkeletonList
import com.roomcare.app.core.ui.formatVnd
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch
import java.io.File
import java.time.YearMonth

@Composable
fun ExpenseScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentMonth = remember { YearMonth.now() }
    val periods = remember {
        listOf(
            currentMonth.minusMonths(1).toString() to currentMonth.minusMonths(1).toString(),
            currentMonth.toString() to "Tháng này (${currentMonth})",
            "" to "Tất cả"
        )
    }
    var selectedPeriod by remember { mutableStateOf(currentMonth.toString()) }
    var summary by remember { mutableStateOf<ProfitSummary?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var exportFeedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val csv = repo.exportMonthlyCsvReport(session.organizationId, selectedPeriod)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    feedbackIsError = false
                    exportFeedback = "Đã xuất báo cáo Excel (.csv)!"
                } catch (e: Exception) {
                    feedbackIsError = true
                    exportFeedback = toUserFriendlyError(e, "Không thể xuất báo cáo. Vui lòng thử lại.")
                }
            }
        }
    }

    fun load() {
        scope.launch {
            loadError = null
            try {
                summary = repo.getProfitSummary(session.organizationId, selectedPeriod)
            } catch (e: Exception) {
                loadError = toUserFriendlyError(e, "Không thể tải dữ liệu thu chi. Vui lòng thử lại.")
            }
        }
    }

    LaunchedEffect(selectedPeriod) { load() }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = {
            NavyTopBar(
                title = "Sổ Thu – Chi & Lợi nhuận",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            try {
                                val csv = repo.exportMonthlyCsvReport(session.organizationId, selectedPeriod)
                                val dir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
                                val file = File(dir, "baocao_nhp_tro_${selectedPeriod.ifBlank { "tatca" }}.csv")
                                file.writeBytes(csv.toByteArray(Charsets.UTF_8))
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo Thu - Chi (.csv)"))
                            } catch (e: Exception) {
                                feedbackIsError = true
                                exportFeedback = toUserFriendlyError(e, "Không thể chia sẻ báo cáo.")
                            }
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Chia sẻ báo cáo CSV", tint = Color.White)
                    }
                    IconButton(onClick = { csvLauncher.launch("baocao_nhp_tro_${selectedPeriod.ifBlank { "tatca" }}.csv") }) {
                        Icon(Icons.Filled.Download, contentDescription = "Xuất Excel CSV", tint = Color.White)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                shape = CircleShape,
                containerColor = RoomCareColors.PrimaryBlue,
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Thêm khoản chi")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(periods) { (value, label) ->
                    FilterChip(
                        selected = selectedPeriod == value,
                        onClick = { selectedPeriod = value },
                        label = { Text(label) }
                    )
                }
            }
            if (exportFeedback != null) {
                Text(
                    exportFeedback!!,
                    color = if (feedbackIsError) RoomCareColors.ErrorText else RoomCareColors.SuccessText,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (loadError != null && summary == null) {
                ErrorStateView(message = loadError!!, onRetry = { load() })
                return@Column
            }

            val data = summary
            if (data == null) {
                ScreenSkeletonList(itemCount = 3)
                return@Column
            }

            // Profit Summary Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RoomCareColors.NavyHeader)
                    .padding(18.dp)
            ) {
                Column {
                    Text("Lãi ròng", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatVnd(data.netProfitVnd),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Tổng đã thu", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                            Text(formatVnd(data.totalCollectedVnd), color = RoomCareColors.CyanSoft, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Tổng chi phí", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                            Text(formatVnd(data.totalExpenseVnd), color = RoomCareColors.WarningBg, fontWeight = FontWeight.Bold)
                        }
                    }
                    val totalVolume = (data.totalCollectedVnd + data.totalExpenseVnd).coerceAtLeast(1L)
                    val collectRatio = (data.totalCollectedVnd.toFloat() / totalVolume.toFloat()).coerceIn(0f, 1f)
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { collectRatio },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = RoomCareColors.AccentCyan,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tỷ lệ thu: ${(collectRatio * 100).toInt()}% tổng dòng tiền",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Text("Danh sách khoản chi (${data.expenses.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

            if (data.expenses.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Receipt,
                    title = "Chưa có khoản chi nào",
                    subtitle = "Bấm + để ghi phiếu chi trong kỳ này."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(data.expenses, key = { it.id }) { exp ->
                        val (icon, tint, bg) = when (exp.category) {
                            "repair" -> Triple(Icons.Filled.Build, RoomCareColors.WarningText, RoomCareColors.WarningBg)
                            "utility" -> Triple(Icons.Filled.Bolt, RoomCareColors.PrimaryBlue, RoomCareColors.PrimarySoft)
                            else -> Triple(Icons.Filled.Receipt, RoomCareColors.PurpleText, RoomCareColors.PurpleBg)
                        }
                        NhpCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${formatVnd(exp.amount)} · Kỳ ${exp.billingPeriod}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RoomCareColors.ErrorText,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (exp.note.isNotBlank()) {
                                        Text(exp.note, style = MaterialTheme.typography.bodySmall, color = RoomCareColors.TextSecondary)
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        try {
                                            repo.deleteExpense(session.organizationId, exp.id)
                                            load()
                                        } catch (e: Exception) {
                                            feedbackIsError = true
                                            exportFeedback = toUserFriendlyError(e, "Không thể xóa khoản chi. Vui lòng thử lại.")
                                        }
                                    }
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Xóa khoản chi", tint = RoomCareColors.TextSecondary, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("repair") }
        var note by remember { mutableStateOf("") }
        val periodToSave = selectedPeriod.ifBlank { currentMonth.toString() }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Thêm khoản chi", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nội dung (VD: Sửa ống nước)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Số tiền (VND)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = category == "repair", onClick = { category = "repair" }, label = { Text("Sửa chữa") })
                        FilterChip(selected = category == "utility", onClick = { category = "utility" }, label = { Text("Điện/Net chung") })
                        FilterChip(selected = category == "other", onClick = { category = "other" }, label = { Text("Khác") })
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Ghi chú (tùy chọn)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    if (title.isNotBlank() && amt > 0) {
                        scope.launch {
                            try {
                                repo.addExpense(session.organizationId, title, category, amt, periodToSave, note)
                                showAddDialog = false
                                load()
                            } catch (e: Exception) {
                                feedbackIsError = true
                                exportFeedback = toUserFriendlyError(e, "Không thể thêm khoản chi. Vui lòng thử lại.")
                            }
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Hủy") }
            }
        )
    }
}
