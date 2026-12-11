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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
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
import com.roomcare.app.core.ui.NhpAccentCard
import com.roomcare.app.core.ui.NhpCard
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
    var tabIndex by remember { mutableIntStateOf(if (initialRoomId.isNullOrBlank()) 0 else 1) } // 0 = Ghi hàng loạt, 1 = Điện, 2 = Nước
    var rooms by remember { mutableStateOf<List<RoomEntity>>(emptyList()) }
    var selectedRoomId by remember { mutableStateOf(initialRoomId.orEmpty()) }
    var billingPeriod by remember { mutableStateOf(YearMonth.now().toString()) }

    var elecOld by remember { mutableStateOf("0") }
    var elecNew by remember { mutableStateOf("") }
    var waterOld by remember { mutableStateOf("0") }
    var waterNew by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val batchOldReadings = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val batchElecInputs = remember { mutableStateMapOf<String, String>() }
    val batchWaterInputs = remember { mutableStateMapOf<String, String>() }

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
            val loadedRooms = repo.listRooms(session.organizationId, "occupied")
            rooms = loadedRooms
            if (selectedRoomId.isBlank() && loadedRooms.isNotEmpty()) {
                selectedRoomId = loadedRooms.first().id
            }
            loadedRooms.forEach { room ->
                val latest = repo.getLatestMeterReading(session.organizationId, room.id)
                batchOldReadings[room.id] = if (latest != null) {
                    latest.electricityNew to latest.waterNew
                } else {
                    0 to 0
                }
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
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0; statusMessage = null }, text = { Text("Ghi hàng loạt") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1; statusMessage = null }, text = { Text("Điện") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2; statusMessage = null }, text = { Text("Nước") })
            }

            if (rooms.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.WaterDrop,
                    title = "Chưa có phòng đang thuê",
                    subtitle = "Hãy thêm hoặc cho thuê phòng ở mục Phòng trước khi ghi chỉ số."
                )
                return@Column
            }

            if (tabIndex == 0) {
                BatchMeterReadingList(
                    rooms = rooms,
                    billingPeriod = billingPeriod,
                    onBillingPeriodChange = { billingPeriod = it },
                    oldReadings = batchOldReadings,
                    elecInputs = batchElecInputs,
                    waterInputs = batchWaterInputs,
                    statusMessage = statusMessage,
                    isError = isError,
                    isSaving = isSaving,
                    onSaveAll = {
                        val period = billingPeriod.trim()
                        if (period.length != 7) {
                            isError = true
                            statusMessage = "Kỳ hóa đơn phải theo định dạng YYYY-MM"
                            return@BatchMeterReadingList
                        }
                        val entries = mutableListOf<Triple<RoomEntity, Pair<Int, Int>, Pair<Int, Int>>>()
                        for (room in rooms) {
                            val rawE = batchElecInputs[room.id]?.trim().orEmpty()
                            val rawW = batchWaterInputs[room.id]?.trim().orEmpty()
                            if (rawE.isEmpty() && rawW.isEmpty()) continue
                            val (eOld, wOld) = batchOldReadings[room.id] ?: (0 to 0)
                            val eNew = if (rawE.isNotEmpty()) rawE.toIntOrNull() else eOld
                            val wNew = if (rawW.isNotEmpty()) rawW.toIntOrNull() else wOld
                            if (eNew == null || wNew == null || eNew < eOld || wNew < wOld) {
                                isError = true
                                statusMessage = "Phòng ${room.code}: chỉ số mới phải là số và >= chỉ số cũ ($eOld / $wOld)"
                                return@BatchMeterReadingList
                            }
                            entries.add(Triple(room, eOld to eNew, wOld to wNew))
                        }
                        if (entries.isEmpty()) {
                            isError = true
                            statusMessage = "Hãy nhập chỉ số mới cho ít nhất 1 phòng trước khi lưu."
                            return@BatchMeterReadingList
                        }
                        isSaving = true
                        isError = false
                        statusMessage = null
                        scope.launch {
                            var savedCount = 0
                            var failedRoom: String? = null
                            for ((room, elecPair, waterPair) in entries) {
                                try {
                                    repo.recordMeterReading(
                                        orgId = session.organizationId,
                                        roomId = room.id,
                                        billingPeriod = period,
                                        electricityOld = elecPair.first,
                                        electricityNew = elecPair.second,
                                        waterOld = waterPair.first,
                                        waterNew = waterPair.second,
                                        note = "Ghi nhanh hàng loạt"
                                    )
                                    batchOldReadings[room.id] = elecPair.second to waterPair.second
                                    batchElecInputs.remove(room.id)
                                    batchWaterInputs.remove(room.id)
                                    savedCount++
                                } catch (e: Exception) {
                                    failedRoom = "${room.code}: ${toUserFriendlyError(e, "Lỗi lưu")}"
                                    break
                                }
                            }
                            isSaving = false
                            if (failedRoom != null) {
                                isError = true
                                statusMessage = "Đã lưu $savedCount phòng. Dừng tại phòng $failedRoom"
                            } else {
                                isError = false
                                statusMessage = "Đã lưu chỉ số điện nước cho $savedCount phòng!"
                            }
                        }
                    }
                )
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

                val isElec = tabIndex == 1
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

@Composable
private fun BatchMeterReadingList(
    rooms: List<RoomEntity>,
    billingPeriod: String,
    onBillingPeriodChange: (String) -> Unit,
    oldReadings: Map<String, Pair<Int, Int>>,
    elecInputs: MutableMap<String, String>,
    waterInputs: MutableMap<String, String>,
    statusMessage: String?,
    isError: Boolean,
    isSaving: Boolean,
    onSaveAll: () -> Unit
) {
    val enteredCount = rooms.count {
        !elecInputs[it.id].isNullOrBlank() || !waterInputs[it.id].isNullOrBlank()
    }
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = billingPeriod,
                    onValueChange = onBillingPeriodChange,
                    label = { Text("Kỳ ghi chỉ số (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(rooms, key = { it.id }) { room ->
                val (eOld, wOld) = oldReadings[room.id] ?: (0 to 0)
                val eText = elecInputs[room.id].orEmpty()
                val wText = waterInputs[room.id].orEmpty()
                val eDiff = eText.toIntOrNull()?.let { it - eOld }
                val wDiff = wText.toIntOrNull()?.let { it - wOld }

                NhpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Phòng ${room.code}",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = RoomCareColors.NavyHeader
                            )
                            Text(
                                room.tenantName.ifBlank { "Đang thuê" },
                                style = MaterialTheme.typography.bodySmall,
                                color = RoomCareColors.TextSecondary
                            )
                        }
                        HorizontalDivider(color = RoomCareColors.BorderLight)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = eText,
                                onValueChange = { elecInputs[room.id] = it },
                                label = { Text("Điện mới (cũ: $eOld)") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = RoomCareColors.WarningText
                                    )
                                },
                                supportingText = eDiff?.let {
                                    {
                                        Text(
                                            if (it >= 0) "+$it kWh" else "Nhỏ hơn số cũ!",
                                            color = if (it >= 0) RoomCareColors.PrimaryBlue else RoomCareColors.ErrorText
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wText,
                                onValueChange = { waterInputs[room.id] = it },
                                label = { Text("Nước mới (cũ: $wOld)") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.WaterDrop,
                                        contentDescription = null,
                                        tint = RoomCareColors.AccentCyan
                                    )
                                },
                                supportingText = wDiff?.let {
                                    {
                                        Text(
                                            if (it >= 0) "+$it m³" else "Nhỏ hơn số cũ!",
                                            color = if (it >= 0) RoomCareColors.PrimaryBlue else RoomCareColors.ErrorText
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }

        androidx.compose.material3.Surface(
            color = Color.White,
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                if (statusMessage != null) {
                    Text(
                        text = statusMessage,
                        color = if (isError) RoomCareColors.ErrorText else RoomCareColors.SuccessText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Button(
                    onClick = onSaveAll,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoomCareColors.PrimaryBlue),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Filled.DoneAll, contentDescription = null)
                    Text(
                        if (enteredCount > 0) "  Lưu nhanh ($enteredCount phòng đã nhập)" else "  Lưu tất cả chỉ số đã nhập",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
