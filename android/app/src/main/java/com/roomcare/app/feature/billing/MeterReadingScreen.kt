package com.roomcare.app.feature.billing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.ScreenSkeletonList
import com.roomcare.app.core.ui.toUserFriendlyError
import com.roomcare.app.ui.theme.RoomCareColors
import kotlinx.coroutines.launch
import java.time.YearMonth

@Composable
fun MeterReadingScreen(
    repo: LocalRoomCareRepository,
    session: UserSession,
    initialRoomId: String? = null,
    onBack: (() -> Unit)? = null,
    onGoCreateInvoice: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Điện, 1 = Nước
    var rooms by remember { mutableStateOf<List<RoomEntity>>(emptyList()) }
    var selectedRoomId by remember { mutableStateOf(initialRoomId.orEmpty()) }
    var billingPeriod by remember { mutableStateOf(YearMonth.now().toString()) }

    var elecOld by remember { mutableStateOf("0") }
    var elecNew by remember { mutableStateOf("") }
    var waterOld by remember { mutableStateOf("0") }
    var waterNew by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(session.organizationId, reloadKey) {
        isLoading = true
        loadError = null
        try {
            rooms = repo.listRooms(session.organizationId, "occupied")
            if (selectedRoomId.isBlank() && rooms.isNotEmpty()) {
                selectedRoomId = rooms.first().id
            }
        } catch (e: Exception) {
            loadError = toUserFriendlyError(e, "Không thể tải danh sách phòng. Vui lòng thử lại.")
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(selectedRoomId) {
        if (selectedRoomId.isNotBlank()) {
            val latest = repo.getLatestMeterReading(session.organizationId, selectedRoomId)
            if (latest != null) {
                elecOld = latest.electricityNew.toString()
                waterOld = latest.waterNew.toString()
            } else {
                elecOld = "0"
                waterOld = "0"
            }
        }
    }

    Scaffold(
        containerColor = RoomCareColors.Background,
        topBar = { NavyTopBar(title = "Nhập chỉ số điện nước", onBack = onBack) }
    ) { innerPadding ->
        if (isLoading) {
            ScreenSkeletonList(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        if (loadError != null) {
            ErrorStateView(
                message = loadError!!,
                modifier = Modifier.padding(innerPadding),
                onRetry = { reloadKey += 1 }
            )
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tabIndex, containerColor = Color.White) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Điện") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Nước") })
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (rooms.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.WaterDrop,
                        title = "Chưa có phòng đang thuê",
                        subtitle = "Hãy thêm hoặc cho thuê phòng ở mục Phòng trước khi ghi chỉ số."
                    )
                    return@Column
                }

                Text("Chọn phòng", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rooms, key = { it.id }) { room ->
                        FilterChip(
                            selected = selectedRoomId == room.id,
                            onClick = { selectedRoomId = room.id },
                            label = { Text("P.${room.code}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = billingPeriod,
                    onValueChange = { billingPeriod = it },
                    label = { Text("Kỳ hóa đơn (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val isElec = tabIndex == 0
                val oldVal = if (isElec) elecOld else waterOld
                val newVal = if (isElec) elecNew else waterNew
                val unit = if (isElec) "kWh" else "m³"
                val usage = ((newVal.toIntOrNull() ?: 0) - (oldVal.toIntOrNull() ?: 0)).coerceAtLeast(0)

                com.roomcare.app.core.ui.NhpAccentCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RoomCareColors.SilverBorder
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isElec) "Chỉ số điện hiện tại" else "Chỉ số nước hiện tại",
                            fontWeight = FontWeight.Bold,
                            color = RoomCareColors.NavyHeader
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = oldVal,
                                onValueChange = { if (isElec) elecOld = it else waterOld = it },
                                label = { Text("Kỳ trước ($unit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newVal,
                                onValueChange = { if (isElec) elecNew = it else waterNew = it },
                                label = { Text("Hiện tại ($unit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Tiêu thụ: $usage $unit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RoomCareColors.PrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Ghi chú (tùy chọn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (statusMessage != null) {
                    Text(
                        text = statusMessage!!,
                        color = if (isError) RoomCareColors.ErrorText else RoomCareColors.SuccessText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        val eOld = elecOld.toIntOrNull() ?: 0
                        val eNew = elecNew.toIntOrNull() ?: eOld
                        val wOld = waterOld.toIntOrNull() ?: 0
                        val wNew = waterNew.toIntOrNull() ?: wOld
                        if (selectedRoomId.isBlank() || billingPeriod.length != 7 || eOld < 0 || wOld < 0 || eNew < eOld || wNew < wOld) {
                            isError = true
                            statusMessage = "Kiểm tra kỳ (YYYY-MM) và chỉ số không âm, chỉ số mới >= chỉ số cũ"
                            return@Button
                        }
                        isSaving = true
                        isError = false
                        scope.launch {
                            try {
                                repo.recordMeterReading(
                                    orgId = session.organizationId,
                                    roomId = selectedRoomId,
                                    billingPeriod = billingPeriod.trim(),
                                    electricityOld = eOld,
                                    electricityNew = eNew,
                                    waterOld = wOld,
                                    waterNew = wNew,
                                    note = note
                                )
                                statusMessage = "Đã lưu thông tin chỉ số"
                            } catch (e: Exception) {
                                isError = true
                                statusMessage = toUserFriendlyError(e, "Không thể lưu thông tin. Vui lòng thử lại.")
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Text("  Lưu thông tin")
                }

                OutlinedButton(
                    onClick = { if (selectedRoomId.isNotBlank()) onGoCreateInvoice(selectedRoomId) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Chuyển sang Lập hóa đơn")
                }
            }
        }
    }
}
