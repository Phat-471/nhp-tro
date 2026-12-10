package com.roomcare.app.core.network

import com.google.gson.Gson
import com.roomcare.app.core.local.db.ExpenseEntity
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.MaintenanceRequestEntity
import com.roomcare.app.core.local.db.NotificationEntity
import com.roomcare.app.core.local.db.OrganizationEntity
import com.roomcare.app.core.local.db.PendingSyncOpEntity
import com.roomcare.app.core.local.db.PropertyEntity
import com.roomcare.app.core.local.db.RoomCareDao
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.local.db.ServiceEntity
import com.roomcare.app.core.ui.BusinessException
import java.io.IOException
import java.util.UUID

data class SyncReport(
    val pushedCount: Int,
    val pulledRooms: Int,
    val pulledInvoices: Int,
    val conflictsResolved: Int,
    val remainingOutbox: Int,
    val networkPending: Boolean
)

/**
 * Coordinates outbox push (with retry/conflict handling) and authoritative server-to-Room pull.
 */
class RoomSyncEngine(
    private val dao: RoomCareDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
    private val apiFactory: (String, () -> String, () -> Unit) -> RoomCareApi = { url, tokenProvider, onUnauthorized ->
        ApiClient.create(url, tokenProvider, onUnauthorized)
    }
) {
    private val gson = Gson()

    suspend fun enqueueOp(
        orgId: String,
        entityType: String,
        operation: String,
        payload: Any,
        idempotencyKey: String = UUID.randomUUID().toString()
    ) {
        dao.enqueueSyncOp(
            PendingSyncOpEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                entityType = entityType,
                operation = operation,
                payloadJson = gson.toJson(payload),
                idempotencyKey = idempotencyKey
            )
        )
    }

    suspend fun pendingOutboxCount(orgId: String): Int = dao.countSyncOps(orgId)

    suspend fun syncAll(
        orgId: String,
        serverUrl: String,
        accessToken: String,
        enforceHttps: Boolean = false,
        onUnauthorized: () -> Unit = {}
    ): SyncReport {
        val cleanUrl = ApiClient.normalizeBaseUrl(serverUrl)
        if (cleanUrl.isBlank()) {
            throw BusinessException("Chưa cấu hình địa chỉ máy chủ API.")
        }
        if (enforceHttps && !ApiClient.isHttpsUrl(cleanUrl)) {
            throw BusinessException("Phiên bản phát hành chỉ hỗ trợ máy chủ HTTPS.")
        }
        if (accessToken.isBlank() || accessToken.startsWith("local-")) {
            throw BusinessException("Phiên hiện tại là cục bộ. Hãy đăng nhập bằng tài khoản máy chủ để đồng bộ.")
        }

        val api = apiFactory(cleanUrl, { accessToken }, onUnauthorized)
        var pushedCount = 0
        var conflictsResolved = 0
        var networkPending = false

        val pendingOps = dao.listSyncOps(orgId)
        for (op in pendingOps) {
            try {
                dispatchOp(api, op)
                dao.deleteSyncOp(orgId, op.id)
                pushedCount += 1
            } catch (raw: Exception) {
                val parsed = ApiErrorParser.parse(raw)
                if (parsed is ApiHttpException) {
                    if (parsed.statusCode == 401) {
                        onUnauthorized()
                        throw parsed
                    }
                    if (parsed.statusCode in listOf(400, 404, 409, 422)) {
                        // Server wins on validation/conflict mismatch so queue does not deadlock.
                        dao.deleteSyncOp(orgId, op.id)
                        conflictsResolved += 1
                        dao.insertNotification(
                            NotificationEntity(
                                id = UUID.randomUUID().toString(),
                                organizationId = orgId,
                                category = "system",
                                title = "Xử lý xung đột đồng bộ (${op.entityType})",
                                message = "Đã ưu tiên dữ liệu máy chủ: ${parsed.message}",
                                timeLabel = "Vừa xong",
                                createdAtMillis = System.currentTimeMillis()
                            )
                        )
                    } else {
                        dao.updateSyncOp(op.copy(attemptCount = op.attemptCount + 1, lastError = parsed.message.orEmpty()))
                        networkPending = true
                    }
                } else {
                    val isRetryable = raw is IOException || parsed is BusinessException
                    dao.updateSyncOp(op.copy(attemptCount = op.attemptCount + 1, lastError = parsed.message.orEmpty()))
                    if (isRetryable) {
                        networkPending = true
                    } else {
                        throw parsed
                    }
                }
            }
        }

        val snapshot = try {
            fetchServerSnapshot(api)
        } catch (raw: Exception) {
            val parsed = ApiErrorParser.parse(raw)
            if (parsed is ApiHttpException && parsed.statusCode == 401) {
                onUnauthorized()
            }
            throw parsed
        }

        applySnapshotToRoom(orgId, snapshot)

        return SyncReport(
            pushedCount = pushedCount,
            pulledRooms = snapshot.rooms.size,
            pulledInvoices = snapshot.invoices.size,
            conflictsResolved = conflictsResolved,
            remainingOutbox = dao.countSyncOps(orgId),
            networkPending = networkPending
        )
    }

    private suspend fun fetchServerSnapshot(api: RoomCareApi): ServerSnapshot {
        return try {
            val boot = api.syncBootstrap()
            val settings = boot.settings ?: api.getSettings()
            ServerSnapshot(
                settings = settings,
                properties = boot.properties,
                rooms = boot.rooms,
                services = boot.services,
                invoices = boot.invoices,
                expenses = boot.expenses,
                maintenance = boot.maintenanceRequests
            )
        } catch (e: retrofit2.HttpException) {
            if (e.code() != 404) throw e
            // Fallback for older servers that do not expose /api/v1/sync/bootstrap yet.
            ServerSnapshot(
                settings = api.getSettings(),
                properties = api.listProperties().items,
                rooms = api.listRooms().items,
                services = api.listServices().items,
                invoices = api.listInvoices().items,
                expenses = api.listExpenses().items,
                maintenance = api.listMaintenanceRequests().items
            )
        }
    }

    private suspend fun dispatchOp(api: RoomCareApi, op: PendingSyncOpEntity) {
        when (op.entityType) {
            "settings" -> {
                val req = gson.fromJson(op.payloadJson, OrgSettingsDto::class.java)
                api.updateSettings(request = req)
            }
            "property" -> {
                val p = gson.fromJson(op.payloadJson, OutboxPropertyPayload::class.java)
                when (op.operation) {
                    "create" -> api.createProperty(CreatePropertyRequest(p.name, p.address))
                    "update" -> api.updateProperty(p.id, CreatePropertyRequest(p.name, p.address))
                    "delete" -> api.deleteProperty(p.id)
                }
            }
            "room" -> {
                val r = gson.fromJson(op.payloadJson, OutboxRoomPayload::class.java)
                when (op.operation) {
                    "create" -> api.createRoom(CreateRoomRequest(r.propertyId, r.code, r.basePrice, r.notes))
                    "update" -> api.updateRoom(r.id, UpdateRoomRequest(r.code, r.basePrice, r.status, r.notes))
                    "delete" -> api.deleteRoom(r.id)
                }
            }
            "meter_reading" -> {
                val m = gson.fromJson(op.payloadJson, MeterReadingRequest::class.java)
                api.recordMeterReading(request = m)
            }
            "service" -> {
                val s = gson.fromJson(op.payloadJson, CreateServiceRequest::class.java)
                api.createService(s)
            }
            "expense" -> {
                val e = gson.fromJson(op.payloadJson, OutboxExpensePayload::class.java)
                when (op.operation) {
                    "create" -> api.createExpense(CreateExpenseRequest(e.title, e.category, e.amount, e.billingPeriod, e.note))
                    "delete" -> api.deleteExpense(e.id)
                }
            }
            "maintenance" -> {
                val m = gson.fromJson(op.payloadJson, OutboxMaintenancePayload::class.java)
                when (op.operation) {
                    "create" -> api.createMaintenanceRequest(CreateMaintenanceRequest(m.roomId, m.title, m.description))
                    "status" -> api.updateMaintenanceStatus(m.id, UpdateMaintenanceStatusRequest(m.status))
                }
            }
        }
    }

    private suspend fun applySnapshotToRoom(orgId: String, snapshot: ServerSnapshot) {
        val existingRooms = dao.listRooms(orgId, "").associateBy { it.id }
        val existingInvoices = dao.listInvoices(orgId).associateBy { it.id }

        runInTransaction {
            val s = snapshot.settings
            dao.upsertOrganization(
                OrganizationEntity(
                    id = orgId,
                    name = s.name,
                    billingDay = s.billingDay,
                    electricityUnitPrice = s.electricityUnitPrice,
                    waterBillingMode = s.waterBillingMode,
                    waterUnitPrice = s.waterUnitPrice,
                    bankBin = s.bankBin,
                    bankAccountNo = s.bankAccountNo,
                    bankAccountName = s.bankAccountName
                )
            )

            snapshot.properties.forEach { prop ->
                dao.upsertProperty(
                    PropertyEntity(
                        id = prop.id,
                        organizationId = orgId,
                        name = prop.name,
                        address = prop.address
                    )
                )
            }

            snapshot.rooms.forEach { r ->
                val local = existingRooms[r.id]
                dao.upsertRoom(
                    RoomEntity(
                        id = r.id,
                        organizationId = orgId,
                        propertyId = r.propertyId,
                        floorLabel = local?.floorLabel ?: "Tầng 1",
                        floorNumber = local?.floorNumber ?: 1,
                        areaSqm = local?.areaSqm ?: 15,
                        roomTypeLabel = local?.roomTypeLabel ?: "Phòng đơn",
                        code = r.code,
                        basePrice = r.basePrice,
                        status = r.status,
                        tenantName = local?.tenantName.orEmpty(),
                        tenantPhone = local?.tenantPhone.orEmpty(),
                        notes = r.notes
                    )
                )
            }

            snapshot.services.forEach { svc ->
                dao.upsertService(
                    ServiceEntity(
                        id = svc.id,
                        organizationId = orgId,
                        name = svc.name,
                        pricingMode = svc.pricingMode,
                        unitPrice = svc.unitPrice,
                        isActive = true
                    )
                )
            }

            snapshot.invoices.forEach { inv ->
                val local = existingInvoices[inv.id]
                dao.upsertInvoice(
                    InvoiceEntity(
                        id = inv.id,
                        organizationId = orgId,
                        roomId = inv.roomId,
                        roomCode = inv.roomCode,
                        tenantName = local?.tenantName.orEmpty(),
                        billingPeriod = inv.billingPeriod,
                        rentAmount = local?.rentAmount ?: inv.totalAmount,
                        electricityUsage = local?.electricityUsage ?: 0,
                        electricityAmount = local?.electricityAmount ?: 0,
                        waterUsage = local?.waterUsage ?: 0,
                        waterAmount = local?.waterAmount ?: 0,
                        otherServiceAmount = local?.otherServiceAmount ?: 0,
                        serviceBreakdown = local?.serviceBreakdown.orEmpty(),
                        totalAmount = inv.totalAmount,
                        paidAmount = inv.paidAmount,
                        status = inv.status,
                        qrPayload = inv.qrPayload
                    )
                )
            }

            snapshot.expenses.forEach { exp ->
                dao.insertExpense(
                    ExpenseEntity(
                        id = exp.id,
                        organizationId = orgId,
                        title = exp.title,
                        category = exp.category,
                        amount = exp.amount,
                        billingPeriod = exp.billingPeriod,
                        note = exp.note,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            }

            snapshot.maintenance.forEach { mr ->
                dao.insertMaintenanceRequest(
                    MaintenanceRequestEntity(
                        id = mr.id,
                        organizationId = orgId,
                        roomId = mr.roomId,
                        roomCode = mr.roomCode,
                        title = mr.title,
                        description = mr.description,
                        status = mr.status,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private data class ServerSnapshot(
        val settings: OrgSettingsDto,
        val properties: List<PropertyDto>,
        val rooms: List<RoomDto>,
        val services: List<ServiceDto>,
        val invoices: List<InvoiceDto>,
        val expenses: List<ExpenseDto>,
        val maintenance: List<MaintenanceDto>
    )
}

data class OutboxPropertyPayload(val id: String, val name: String, val address: String)
data class OutboxRoomPayload(val id: String, val propertyId: String, val code: String, val basePrice: Long, val status: String, val notes: String)
data class OutboxExpensePayload(val id: String, val title: String = "", val category: String = "other", val amount: Long = 0, val billingPeriod: String = "", val note: String = "")
data class OutboxMaintenancePayload(val id: String = "", val roomId: String = "", val title: String = "", val description: String = "", val status: String = "")
