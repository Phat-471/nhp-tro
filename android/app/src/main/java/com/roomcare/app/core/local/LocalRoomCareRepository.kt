package com.roomcare.app.core.local

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.roomcare.app.core.local.db.ContractEntity
import com.roomcare.app.core.local.db.ExpenseEntity
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.MaintenanceRequestEntity
import com.roomcare.app.core.local.db.MeterReadingEntity
import com.roomcare.app.core.local.db.NotificationEntity
import com.roomcare.app.core.local.db.OrganizationEntity
import com.roomcare.app.core.local.db.PaymentEntity
import com.roomcare.app.core.local.db.PropertyEntity
import com.roomcare.app.core.local.db.RoomCareDao
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.local.db.RoomMemberEntity
import com.roomcare.app.core.local.db.RoomServiceEntity
import com.roomcare.app.core.local.db.ServiceEntity
import com.roomcare.app.core.local.db.UserEntity
import com.roomcare.app.core.network.ApiClient
import com.roomcare.app.core.network.ApiErrorParser
import com.roomcare.app.core.network.ApiHttpException
import com.roomcare.app.core.network.AuthResponse
import com.roomcare.app.core.network.CreateInvoiceRequest
import com.roomcare.app.core.network.CreateServiceRequest
import com.roomcare.app.core.network.LoginRequest
import com.roomcare.app.core.network.MeterReadingRequest
import com.roomcare.app.core.network.OrgSettingsDto
import com.roomcare.app.core.network.OutboxExpensePayload
import com.roomcare.app.core.network.OutboxMaintenancePayload
import com.roomcare.app.core.network.OutboxPropertyPayload
import com.roomcare.app.core.network.OutboxRoomPayload
import com.roomcare.app.core.network.PaymentRequest
import com.roomcare.app.core.network.PaymentResponse
import com.roomcare.app.core.network.RegisterOwnerRequest
import com.roomcare.app.core.network.RoomCareApi
import com.roomcare.app.core.network.RoomSyncEngine
import com.roomcare.app.core.network.SyncReport
import com.roomcare.app.core.ui.BusinessException
import com.roomcare.app.core.ui.VietQrGenerator
import com.roomcare.app.core.ui.formatVnd
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

data class DashboardSummary(
    val totalExpectedVnd: Long,
    val totalCollectedVnd: Long,
    val roomCount: Int,
    val occupiedRoomCount: Int,
    val tenantCount: Int,
    val monthInvoiceCount: Int,
    val recentActivities: List<NotificationEntity>
)

data class PropertyItem(
    val id: String,
    val name: String,
    val address: String,
    val buildingCount: Int,
    val roomCount: Int
)

data class LocalAuthResult(
    val auth: AuthResponse,
    val permissions: String
)

data class PendingPaymentItem(
    val payment: PaymentEntity,
    val roomCode: String,
    val billingPeriod: String
)

data class RoomServiceConfigItem(
    val service: ServiceEntity,
    val enabled: Boolean,
    val quantity: Int
)

data class CheckoutSummary(
    val room: RoomEntity,
    val depositHeld: Long,
    val unpaidDebt: Long
)

data class ProfitSummary(
    val period: String,
    val totalCollectedVnd: Long,
    val totalExpenseVnd: Long,
    val netProfitVnd: Long,
    val expenses: List<ExpenseEntity>
)

data class BackupPayload(
    val version: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val organization: OrganizationEntity,
    val properties: List<PropertyEntity>,
    val rooms: List<RoomEntity>,
    val contracts: List<ContractEntity>,
    val services: List<ServiceEntity>,
    val roomServices: List<RoomServiceEntity>,
    val roomMembers: List<RoomMemberEntity>,
    val meterReadings: List<MeterReadingEntity>,
    val invoices: List<InvoiceEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity> = emptyList()
)

data class BackupPreview(
    val orgName: String,
    val roomCount: Int,
    val invoiceCount: Int,
    val isEncrypted: Boolean
)

data class InvoicePreview(
    val room: RoomEntity,
    val billingPeriod: String,
    val rentAmount: Long,
    val electricityUsage: Int,
    val electricityAmount: Long,
    val waterUsage: Int,
    val waterAmount: Long,
    val waterIsFixed: Boolean,
    val configuredServiceAmount: Long,
    val serviceBreakdown: String,
    val otherServiceAmount: Long,
    val totalAmount: Long
)

class LocalRoomCareRepository(
    private val dao: RoomCareDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
    private val sessionProvider: () -> UserSession = { UserSession(serverUrl = "") },
    private val enableRemoteNetwork: Boolean = false,
    private val enforceRemoteCriticalOps: Boolean = false,
    private val onSessionUnauthorized: () -> Unit = {},
    private val onOutboxEnqueued: () -> Unit = {},
    private val apiFactory: (String, () -> String, () -> Unit) -> RoomCareApi = { url, tokenProvider, onUnauthorized ->
        ApiClient.create(url, tokenProvider, onUnauthorized)
    }
) {
    private val syncEngine = RoomSyncEngine(dao, runInTransaction, apiFactory)

    suspend fun pendingSyncCount(orgId: String): Int = syncEngine.pendingOutboxCount(orgId)

    suspend fun syncNow(): SyncReport {
        val session = sessionProvider()
        return syncEngine.syncAll(
            orgId = session.organizationId,
            serverUrl = session.serverUrl,
            accessToken = session.accessToken,
            enforceHttps = enforceRemoteCriticalOps,
            onUnauthorized = onSessionUnauthorized
        )
    }

    private fun createApiForUrl(serverUrl: String, token: String = ""): RoomCareApi {
        val cleanUrl = ApiClient.normalizeBaseUrl(serverUrl)
        if (cleanUrl.isBlank()) {
            throw BusinessException("Chưa cấu hình địa chỉ máy chủ API.")
        }
        if (enforceRemoteCriticalOps && !ApiClient.isHttpsUrl(cleanUrl)) {
            throw BusinessException("Bản phát hành yêu cầu địa chỉ máy chủ HTTPS.")
        }
        return apiFactory(cleanUrl, { token }, onSessionUnauthorized)
    }

    private fun resolveRemoteCriticalSession(): UserSession? {
        val session = sessionProvider()
        if (enforceRemoteCriticalOps) {
            if (!enableRemoteNetwork || !session.isRemoteSession || !ApiClient.isHttpsUrl(session.serverUrl)) {
                throw BusinessException("Bản phát hành yêu cầu đăng nhập qua máy chủ HTTPS trước khi tạo hóa đơn hoặc thanh toán.")
            }
            return session
        }
        return if (enableRemoteNetwork && session.isRemoteSession && session.serverUrl.isNotBlank()) session else null
    }

    private suspend fun enqueueOutboxIfRemote(
        orgId: String,
        entityType: String,
        operation: String,
        payload: Any
    ) {
        val session = sessionProvider()
        if (enableRemoteNetwork && session.isRemoteSession) {
            syncEngine.enqueueOp(orgId, entityType, operation, payload)
            onOutboxEnqueued()
        }
    }

    private suspend fun persistRemoteAuthLocalCopy(auth: AuthResponse, phone: String, password: String) {
        if (dao.getOrganization(auth.organizationId) == null) {
            dao.insertOrganization(OrganizationEntity(id = auth.organizationId, name = auth.fullName))
        }
        val existingUser = dao.findUserByPhone(phone)
        val userEntity = UserEntity(
            id = auth.userId,
            organizationId = auth.organizationId,
            phone = auth.phone.ifBlank { phone },
            passwordHash = hashPassword(password),
            fullName = auth.fullName,
            role = auth.role,
            permissions = existingUser?.permissions.orEmpty(),
            isActive = true
        )
        if (existingUser == null) {
            dao.insertUser(userEntity)
        } else {
            dao.updateUser(userEntity)
        }
    }

    suspend fun registerOwner(
        organizationName: String,
        fullName: String,
        phone: String,
        password: String
    ): AuthResponse {
        val cleanOrg = organizationName.trim()
        val cleanName = fullName.trim()
        val cleanPhone = phone.trim()

        val session = sessionProvider()
        if (enableRemoteNetwork && session.serverUrl.isNotBlank()) {
            try {
                val api = createApiForUrl(session.serverUrl)
                val auth = api.registerOwner(
                    RegisterOwnerRequest(
                        organizationName = cleanOrg,
                        fullName = cleanName,
                        phone = cleanPhone,
                        password = password
                    )
                )
                persistRemoteAuthLocalCopy(auth, cleanPhone, password)
                runCatching {
                    syncEngine.syncAll(
                        orgId = auth.organizationId,
                        serverUrl = session.serverUrl,
                        accessToken = auth.accessToken,
                        enforceHttps = enforceRemoteCriticalOps,
                        onUnauthorized = onSessionUnauthorized
                    )
                }
                return auth
            } catch (raw: Exception) {
                val parsed = ApiErrorParser.parse(raw, "Không thể kết nối máy chủ để đăng ký.")
                if (enforceRemoteCriticalOps || raw !is IOException) {
                    throw parsed
                }
            }
        } else if (enforceRemoteCriticalOps) {
            throw BusinessException("Bản phát hành yêu cầu kết nối máy chủ HTTPS để đăng ký.")
        }

        val existing = dao.findUserByPhone(cleanPhone)
        if (existing != null) {
            throw BusinessException("Số điện thoại đã tồn tại")
        }

        val orgId = UUID.randomUUID().toString()
        val userId = UUID.randomUUID().toString()
        val propId = UUID.randomUUID().toString()

        dao.insertOrganization(OrganizationEntity(id = orgId, name = cleanOrg))
        dao.insertUser(
            UserEntity(
                id = userId,
                organizationId = orgId,
                phone = phone,
                passwordHash = hashPassword(password),
                fullName = fullName,
                role = "owner"
            )
        )
        dao.insertProperty(
            PropertyEntity(
                id = propId,
                organizationId = orgId,
                name = organizationName,
                address = "Chưa cập nhật địa chỉ",
                buildingCount = 1
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "system",
                title = "Chào mừng đến với NHP Trọ",
                message = "Bắt đầu thêm phòng trọ và cấu hình đơn giá điện nước.",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )

        return AuthResponse(
            accessToken = "local-$userId",
            userId = userId,
            organizationId = orgId,
            role = "owner",
            fullName = fullName,
            phone = phone
        )
    }

    suspend fun login(phone: String, password: String): LocalAuthResult {
        val cleanPhone = phone.trim()
        val session = sessionProvider()
        if (enableRemoteNetwork && session.serverUrl.isNotBlank()) {
            try {
                val api = createApiForUrl(session.serverUrl)
                val auth = api.login(LoginRequest(phone = cleanPhone, password = password))
                persistRemoteAuthLocalCopy(auth, cleanPhone, password)
                var permissions = ""
                if (auth.role == "staff") {
                    val authedApi = createApiForUrl(session.serverUrl, auth.accessToken)
                    permissions = runCatching {
                        authedApi.listStaff().items.firstOrNull { it.userId == auth.userId }?.permissions?.joinToString(",").orEmpty()
                    }.getOrDefault("")
                }
                runCatching {
                    syncEngine.syncAll(
                        orgId = auth.organizationId,
                        serverUrl = session.serverUrl,
                        accessToken = auth.accessToken,
                        enforceHttps = enforceRemoteCriticalOps,
                        onUnauthorized = onSessionUnauthorized
                    )
                }
                return LocalAuthResult(auth = auth, permissions = permissions)
            } catch (raw: Exception) {
                val parsed = ApiErrorParser.parse(raw, "Không thể kết nối máy chủ để đăng nhập.")
                if (enforceRemoteCriticalOps || raw !is IOException) {
                    throw parsed
                }
            }
        } else if (enforceRemoteCriticalOps) {
            throw BusinessException("Bản phát hành yêu cầu kết nối máy chủ HTTPS để đăng nhập.")
        }

        val user = dao.findUserByPhone(cleanPhone)
            ?: throw BusinessException("Số điện thoại hoặc mật khẩu không đúng")
        if (!user.isActive) {
            throw BusinessException("Tài khoản đã bị khóa")
        }
        if (user.passwordHash != hashPassword(password)) {
            throw BusinessException("Số điện thoại hoặc mật khẩu không đúng")
        }
        return LocalAuthResult(
            auth = AuthResponse(
                accessToken = "local-${user.id}",
                userId = user.id,
                organizationId = user.organizationId,
                role = user.role,
                fullName = user.fullName,
                phone = user.phone
            ),
            permissions = user.permissions
        )
    }

    suspend fun listStaff(orgId: String): List<UserEntity> {
        return dao.listStaff(orgId)
    }

    suspend fun createStaff(
        orgId: String,
        fullName: String,
        phone: String,
        password: String,
        permissions: List<String>
    ) {
        val cleanName = fullName.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty() || password.length < 6) {
            throw BusinessException("Cần nhập họ tên, SĐT và mật khẩu tối thiểu 6 ký tự")
        }
        if (dao.findUserByPhone(cleanPhone) != null) {
            throw BusinessException("Số điện thoại đã tồn tại")
        }
        dao.insertUser(
            UserEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                phone = cleanPhone,
                passwordHash = hashPassword(password),
                fullName = cleanName,
                role = "staff",
                permissions = permissions.joinToString(","),
                isActive = true
            )
        )
    }

    suspend fun updateStaff(
        orgId: String,
        staffId: String,
        permissions: List<String>,
        isActive: Boolean
    ) {
        val staff = dao.listStaff(orgId).firstOrNull { it.id == staffId }
            ?: throw BusinessException("Không tìm thấy nhân viên")
        dao.updateUser(
            staff.copy(
                permissions = permissions.joinToString(","),
                isActive = isActive
            )
        )
    }

    suspend fun deleteStaff(orgId: String, staffId: String) {
        dao.deleteStaff(orgId, staffId)
    }

    suspend fun getDashboardSummary(orgId: String): DashboardSummary {
        val rooms = dao.listRooms(orgId, "")
        val invoices = dao.listInvoices(orgId)
        val notifications = dao.listNotifications(orgId, "").take(4)

        val occupiedCount = rooms.count { it.status == "occupied" }
        val totalExpected = invoices.sumOf { it.totalAmount }
        val totalCollected = invoices.sumOf { it.paidAmount }

        return DashboardSummary(
            totalExpectedVnd = totalExpected,
            totalCollectedVnd = totalCollected,
            roomCount = rooms.size,
            occupiedRoomCount = occupiedCount,
            tenantCount = occupiedCount,
            monthInvoiceCount = invoices.size,
            recentActivities = notifications
        )
    }

    suspend fun listProperties(orgId: String): List<PropertyItem> {
        val props = dao.listProperties(orgId)
        val allRooms = dao.listRooms(orgId, "")
        return props.map { p ->
            val count = allRooms.count { it.propertyId == p.id || (props.size == 1 && it.propertyId.isBlank()) }
            PropertyItem(
                id = p.id,
                name = p.name,
                address = p.address,
                buildingCount = p.buildingCount,
                roomCount = count
            )
        }
    }

    suspend fun createProperty(orgId: String, name: String, address: String, buildingCount: Int = 1) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) throw BusinessException("Tên khu trọ không được để trống")
        val propId = UUID.randomUUID().toString()
        val cleanAddress = address.trim().ifBlank { "Chưa cập nhật địa chỉ" }
        dao.insertProperty(
            PropertyEntity(
                id = propId,
                organizationId = orgId,
                name = cleanName,
                address = cleanAddress,
                buildingCount = buildingCount.coerceAtLeast(1)
            )
        )
        enqueueOutboxIfRemote(orgId, "property", "create", OutboxPropertyPayload(propId, cleanName, cleanAddress))
    }

    suspend fun updateProperty(orgId: String, propertyId: String, name: String, address: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) throw BusinessException("Tên khu trọ không được để trống")
        val existing = dao.listProperties(orgId).firstOrNull { it.id == propertyId }
            ?: throw BusinessException("Không tìm thấy khu trọ")
        val cleanAddress = address.trim().ifBlank { "Chưa cập nhật địa chỉ" }
        dao.updateProperty(
            existing.copy(
                name = cleanName,
                address = cleanAddress
            )
        )
        enqueueOutboxIfRemote(orgId, "property", "update", OutboxPropertyPayload(propertyId, cleanName, cleanAddress))
    }

    suspend fun deleteProperty(orgId: String, propertyId: String) {
        val assigned = dao.listRoomsByProperty(orgId, propertyId)
        if (assigned.isNotEmpty()) {
            throw BusinessException("Khu trọ vẫn còn ${assigned.size} phòng, hãy chuyển hoặc xóa phòng trước")
        }
        dao.deleteProperty(orgId, propertyId)
        enqueueOutboxIfRemote(orgId, "property", "delete", OutboxPropertyPayload(propertyId, "", ""))
    }

    suspend fun isOrganizationExists(orgId: String): Boolean {
        if (orgId.isBlank()) return false
        return dao.getOrganization(orgId) != null
    }

    suspend fun getSettings(orgId: String): OrgSettingsDto {
        val org = dao.getOrganization(orgId)
            ?: throw BusinessException("Không tìm thấy thông tin tổ chức")
        return OrgSettingsDto(
            organizationId = org.id,
            name = org.name,
            billingDay = org.billingDay,
            electricityUnitPrice = org.electricityUnitPrice,
            waterBillingMode = org.waterBillingMode,
            waterUnitPrice = org.waterUnitPrice,
            bankBin = org.bankBin,
            bankAccountNo = org.bankAccountNo,
            bankAccountName = org.bankAccountName
        )
    }

    suspend fun updateSettings(orgId: String, req: OrgSettingsDto): OrgSettingsDto {
        val updated = OrganizationEntity(
            id = orgId,
            name = req.name,
            billingDay = req.billingDay,
            electricityUnitPrice = req.electricityUnitPrice,
            waterBillingMode = req.waterBillingMode,
            waterUnitPrice = req.waterUnitPrice,
            bankBin = req.bankBin,
            bankAccountNo = req.bankAccountNo,
            bankAccountName = req.bankAccountName
        )
        if (dao.getOrganization(orgId) == null) {
            dao.insertOrganization(updated)
        } else {
            dao.updateOrganization(updated)
        }
        enqueueOutboxIfRemote(orgId, "settings", "upsert", req.copy(organizationId = orgId))
        return req.copy(organizationId = orgId)
    }

    suspend fun listRooms(orgId: String, statusFilter: String? = null): List<RoomEntity> {
        return dao.listRooms(orgId, statusFilter.orEmpty())
    }

    suspend fun getRoom(orgId: String, roomId: String): RoomEntity? {
        return dao.getRoom(orgId, roomId)
    }

    suspend fun getRoomForTenant(orgId: String, phone: String): RoomEntity? {
        return dao.findRoomByTenantPhone(orgId, phone)
    }

    suspend fun createRoom(
        orgId: String,
        propertyId: String,
        code: String,
        floorNumber: Int,
        areaSqm: Int,
        roomTypeLabel: String,
        basePrice: Long,
        depositAmount: Long,
        status: String,
        tenantName: String,
        tenantPhone: String
    ) {
        val roomId = UUID.randomUUID().toString()
        val cleanCode = code.trim()
        val cleanTenant = tenantName.trim()
        val cleanPhone = tenantPhone.trim()

        if (dao.getOrganization(orgId) == null) {
            throw BusinessException("Phiên tổ chức không còn hợp lệ, vui lòng đăng xuất và đăng nhập lại")
        }

        dao.insertRoom(
            RoomEntity(
                id = roomId,
                organizationId = orgId,
                propertyId = propertyId,
                floorLabel = "Tầng $floorNumber",
                floorNumber = floorNumber,
                areaSqm = areaSqm,
                roomTypeLabel = roomTypeLabel.ifBlank { "Phòng đơn" },
                code = cleanCode,
                basePrice = basePrice,
                status = status,
                tenantName = cleanTenant,
                tenantPhone = cleanPhone
            )
        )

        if (status == "occupied") {
            dao.insertContract(
                ContractEntity(
                    id = UUID.randomUUID().toString(),
                    organizationId = orgId,
                    roomId = roomId,
                    roomCode = cleanCode,
                    contractCode = "HĐ-$cleanCode",
                    tenantName = cleanTenant.ifBlank { "Người thuê P.$cleanCode" },
                    tenantPhone = cleanPhone,
                    monthlyRent = basePrice,
                    depositAmount = depositAmount,
                    startDate = "01/01/2026",
                    endDate = "31/12/2026",
                    notes = "Hợp đồng 12 tháng",
                    status = "active"
                )
            )
            if (cleanPhone.isNotBlank() && dao.findUserByPhone(cleanPhone) == null) {
                dao.insertUser(
                    UserEntity(
                        id = UUID.randomUUID().toString(),
                        organizationId = orgId,
                        phone = cleanPhone,
                    passwordHash = hashPassword(cleanPhone),
                    fullName = cleanTenant.ifBlank { "Người thuê P.$cleanCode" },
                    role = "tenant"
                )
            )
        }
    }
        enqueueOutboxIfRemote(orgId, "room", "create", OutboxRoomPayload(roomId, propertyId, cleanCode, basePrice, status, ""))
    }

    suspend fun updateRoomFull(
        orgId: String,
        roomId: String,
        code: String,
        roomTypeLabel: String,
        basePrice: Long,
        areaSqm: Int,
        floorNumber: Int,
        status: String,
        tenantName: String,
        tenantPhone: String
    ) {
        val existing = dao.getRoom(orgId, roomId) ?: throw BusinessException("Không tìm thấy phòng")
        val cleanCode = code.trim()
        val cleanTenant = tenantName.trim()
        val cleanPhone = tenantPhone.trim()

        dao.updateRoom(
            existing.copy(
                code = cleanCode,
                roomTypeLabel = roomTypeLabel,
                basePrice = basePrice,
                areaSqm = areaSqm,
                floorNumber = floorNumber,
                floorLabel = "Tầng $floorNumber",
                status = status,
                tenantName = cleanTenant,
                tenantPhone = cleanPhone
            )
        )
        enqueueOutboxIfRemote(orgId, "room", "update", OutboxRoomPayload(roomId, existing.propertyId, cleanCode, basePrice, status, existing.notes))

        val contract = dao.getLatestContractForRoom(orgId, roomId)
        if (contract != null) {
            dao.updateContract(
                contract.copy(
                    roomCode = cleanCode,
                    monthlyRent = basePrice,
                    tenantName = cleanTenant.ifBlank { contract.tenantName },
                    tenantPhone = cleanPhone,
                    status = if (status == "occupied") "active" else "ended"
                )
            )
        } else if (status == "occupied") {
            dao.insertContract(
                ContractEntity(
                    id = UUID.randomUUID().toString(),
                    organizationId = orgId,
                    roomId = roomId,
                    roomCode = cleanCode,
                    contractCode = "HĐ-$cleanCode",
                    tenantName = cleanTenant.ifBlank { "Người thuê $cleanCode" },
                    tenantPhone = cleanPhone,
                    monthlyRent = basePrice,
                    depositAmount = basePrice,
                    startDate = "01/01/2026",
                    endDate = "31/12/2026",
                    notes = "Hợp đồng 12 tháng",
                    status = "active"
                )
            )
        }
    }

    suspend fun updateContract(
        orgId: String,
        contractId: String,
        contractCode: String,
        startDate: String,
        endDate: String,
        depositAmount: Long,
        notes: String
    ) {
        val all = dao.listContracts(orgId)
        val existing = all.firstOrNull { it.id == contractId }
            ?: throw BusinessException("Không tìm thấy hợp đồng")
        dao.updateContract(
            existing.copy(
                contractCode = contractCode.trim(),
                startDate = startDate.trim(),
                endDate = endDate.trim(),
                depositAmount = depositAmount,
                notes = notes.trim()
            )
        )
    }

    suspend fun deleteRoom(orgId: String, roomId: String) {
        dao.deleteRoom(orgId, roomId)
        enqueueOutboxIfRemote(orgId, "room", "delete", OutboxRoomPayload(roomId, "", "", 0, "", ""))
    }

    suspend fun previewCheckout(orgId: String, roomId: String): CheckoutSummary {
        val room = dao.getRoom(orgId, roomId) ?: throw BusinessException("Không tìm thấy phòng")
        val contract = dao.getLatestContractForRoom(orgId, roomId)
        val invoices = dao.listInvoicesByRoom(orgId, roomId)
        val unpaid = invoices.filter { it.status != "paid" }.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0) }
        return CheckoutSummary(
            room = room,
            depositHeld = contract?.depositAmount ?: 0L,
            unpaidDebt = unpaid
        )
    }

    suspend fun checkoutRoom(orgId: String, roomId: String, extraDamageFee: Long): Long {
        if (extraDamageFee < 0) throw BusinessException("Chi phí phát sinh không được âm")
        val summary = previewCheckout(orgId, roomId)
        val room = summary.room

        // Settle unpaid invoices as paid upon final checkout reconciliation
        val invoices = dao.listInvoicesByRoom(orgId, roomId)
        for (inv in invoices) {
            if (inv.status != "paid") {
                dao.updateInvoice(inv.copy(paidAmount = inv.totalAmount, status = "paid"))
            }
        }

        // End active contract
        val contract = dao.getLatestContractForRoom(orgId, roomId)
        if (contract != null && contract.status == "active") {
            dao.updateContract(contract.copy(status = "ended"))
        }

        // Clear room occupant and mark vacant
        dao.updateRoom(
            room.copy(
                status = "vacant",
                tenantName = "",
                tenantPhone = ""
            )
        )

        val netRefund = summary.depositHeld - summary.unpaidDebt - extraDamageFee
        val resultLabel = if (netRefund >= 0) {
            "Hoàn trả cọc ${formatVnd(netRefund)}"
        } else {
            "Khách thanh toán thêm ${formatVnd(-netRefund)}"
        }

        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "system",
                title = "Trả phòng ${room.code}",
                message = "Đã tất toán hợp đồng. $resultLabel.",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return netRefund
    }

    suspend fun getProfitSummary(orgId: String, period: String): ProfitSummary {
        val invoices = dao.listInvoices(orgId)
            .filter { period.isBlank() || it.billingPeriod == period }
        val expenses = dao.listExpenses(orgId, period)
        val totalCollected = invoices.sumOf { it.paidAmount }
        val totalExpense = expenses.sumOf { it.amount }
        return ProfitSummary(
            period = period,
            totalCollectedVnd = totalCollected,
            totalExpenseVnd = totalExpense,
            netProfitVnd = totalCollected - totalExpense,
            expenses = expenses
        )
    }

    suspend fun addExpense(
        orgId: String,
        title: String,
        category: String,
        amount: Long,
        billingPeriod: String,
        note: String = ""
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || amount <= 0) {
            throw BusinessException("Nội dung và số tiền chi phải lớn hơn 0")
        }
        val expId = UUID.randomUUID().toString()
        dao.insertExpense(
            ExpenseEntity(
                id = expId,
                organizationId = orgId,
                title = cleanTitle,
                category = category,
                amount = amount,
                billingPeriod = billingPeriod,
                note = note.trim(),
                createdAtMillis = System.currentTimeMillis()
            )
        )
        enqueueOutboxIfRemote(orgId, "expense", "create", OutboxExpensePayload(expId, cleanTitle, category, amount, billingPeriod, note.trim()))
    }

    suspend fun deleteExpense(orgId: String, expenseId: String) {
        dao.deleteExpense(orgId, expenseId)
        enqueueOutboxIfRemote(orgId, "expense", "delete", OutboxExpensePayload(id = expenseId))
    }

    suspend fun loginOrSeedDemo(): AuthResponse {
        val demoPhone = "0901234567"
        val existing = dao.findUserByPhone(demoPhone)
        if (existing != null) {
            return AuthResponse(
                accessToken = "local-${existing.id}",
                userId = existing.id,
                organizationId = existing.organizationId,
                role = existing.role,
                fullName = existing.fullName,
                phone = existing.phone
            )
        }

        val auth = registerOwner(
            organizationName = "Khu trọ Bình An",
            fullName = "Anh Tuấn",
            phone = demoPhone,
            password = "123456"
        )
        val props = dao.listProperties(auth.organizationId)
        val prop1Id = props.first().id

        createRoom(auth.organizationId, prop1Id, "P101", 1, 15, "Phòng đơn", 4000000, 1000000, "occupied", "Nguyễn Văn Nam", "0987654321")
        createRoom(auth.organizationId, prop1Id, "P102", 1, 18, "Phòng đơn", 4500000, 2000000, "occupied", "Trần Thị B", "0912345678")
        createRoom(auth.organizationId, prop1Id, "P103", 1, 20, "Phòng rộng", 3800000, 0, "vacant", "", "")
        createRoom(auth.organizationId, prop1Id, "P201", 2, 18, "Phòng đơn", 4500000, 2000000, "occupied", "Lê Văn C", "0933445566")

        val rooms = dao.listRooms(auth.organizationId, "")
        rooms.firstOrNull { it.code == "P101" }?.let { p101 ->
            recordMeterReading(auth.organizationId, p101.id, "2026-12", 1100, 1200, 40, 50, "Chốt kỳ tháng 12")
            val inv = createInvoiceForRoom(auth.organizationId, p101.id, "2026-12", 50000)
            recordPayment(auth.organizationId, inv.id, inv.totalAmount, "bank_transfer")
        }
        rooms.firstOrNull { it.code == "P102" }?.let { p102 ->
            recordMeterReading(auth.organizationId, p102.id, "2026-12", 800, 900, 20, 30, "Chốt kỳ tháng 12")
            createInvoiceForRoom(auth.organizationId, p102.id, "2026-12", 50000)
        }
        return auth
    }

    suspend fun getLatestContractForRoom(orgId: String, roomId: String): ContractEntity? {
        return dao.getLatestContractForRoom(orgId, roomId)
    }

    suspend fun getLatestMeterReading(orgId: String, roomId: String): MeterReadingEntity? {
        return dao.getLatestMeterReading(orgId, roomId)
    }

    suspend fun recordMeterReading(
        orgId: String,
        roomId: String,
        billingPeriod: String,
        electricityOld: Int,
        electricityNew: Int,
        waterOld: Int,
        waterNew: Int,
        note: String = ""
    ) {
        if (billingPeriod.trim().length != 7) {
            throw BusinessException("Kỳ hóa đơn phải theo định dạng YYYY-MM")
        }
        if (electricityOld < 0 || waterOld < 0 || electricityNew < electricityOld || waterNew < waterOld) {
            throw BusinessException("Chỉ số điện/nước không hợp lệ (không được âm và chỉ số mới phải >= chỉ số cũ)")
        }
        val existing = dao.getMeterReading(orgId, roomId, billingPeriod)
        dao.upsertMeterReading(
            MeterReadingEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                organizationId = orgId,
                roomId = roomId,
                billingPeriod = billingPeriod,
                electricityOld = electricityOld,
                electricityNew = electricityNew,
                waterOld = waterOld,
                waterNew = waterNew,
                note = note.trim()
            )
        )
        val room = dao.getRoom(orgId, roomId)
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "system",
                title = "Nhập chỉ số điện nước ${room?.code.orEmpty()}",
                message = "Kỳ $billingPeriod: Điện ${electricityNew - electricityOld} kWh",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        enqueueOutboxIfRemote(
            orgId,
            "meter_reading",
            "upsert",
            MeterReadingRequest(roomId, billingPeriod, electricityOld, electricityNew, waterOld, waterNew)
        )
    }

    suspend fun listServices(orgId: String): List<ServiceEntity> {
        return dao.listServices(orgId)
    }

    suspend fun saveService(orgId: String, name: String, pricingMode: String, unitPrice: Long) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || unitPrice < 0) {
            throw BusinessException("Tên dịch vụ và đơn giá không hợp lệ")
        }
        dao.upsertService(
            ServiceEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                name = cleanName,
                pricingMode = pricingMode,
                unitPrice = unitPrice,
                isActive = true
            )
        )
        enqueueOutboxIfRemote(orgId, "service", "create", CreateServiceRequest(cleanName, pricingMode, unitPrice))
    }

    suspend fun deleteService(orgId: String, serviceId: String) {
        dao.deleteService(orgId, serviceId)
    }

    suspend fun listRoomMembers(orgId: String, roomId: String): List<RoomMemberEntity> {
        return dao.listRoomMembers(orgId, roomId)
    }

    suspend fun addRoomMember(orgId: String, roomId: String, fullName: String, phone: String, idNumber: String) {
        val cleanName = fullName.trim()
        if (cleanName.isEmpty()) throw BusinessException("Họ tên thành viên không được để trống")
        dao.insertRoomMember(
            RoomMemberEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                roomId = roomId,
                fullName = cleanName,
                phone = phone.trim(),
                idNumber = idNumber.trim()
            )
        )
    }

    suspend fun deleteRoomMember(orgId: String, memberId: String) {
        dao.deleteRoomMember(orgId, memberId)
    }

    suspend fun listRoomServiceConfigs(orgId: String, roomId: String): List<RoomServiceConfigItem> {
        val allServices = dao.listServices(orgId)
        val roomAssignments = dao.listRoomServices(orgId, roomId).associateBy { it.serviceId }
        return allServices.map { svc ->
            val assigned = roomAssignments[svc.id]
            RoomServiceConfigItem(
                service = svc,
                enabled = assigned != null,
                quantity = assigned?.quantity ?: 1
            )
        }
    }

    suspend fun setRoomService(orgId: String, roomId: String, serviceId: String, enabled: Boolean, quantity: Int) {
        if (!enabled || quantity <= 0) {
            dao.deleteRoomService(orgId, roomId, serviceId)
        } else {
            dao.upsertRoomService(
                RoomServiceEntity(
                    id = UUID.randomUUID().toString(),
                    organizationId = orgId,
                    roomId = roomId,
                    serviceId = serviceId,
                    quantity = quantity
                )
            )
        }
    }

    suspend fun previewInvoice(
        orgId: String,
        roomId: String,
        billingPeriod: String,
        otherServiceAmount: Long
    ): InvoicePreview {
        val room = dao.getRoom(orgId, roomId)
            ?: throw BusinessException("Không tìm thấy phòng")
        val org = dao.getOrganization(orgId)
            ?: throw BusinessException("Không tìm thấy cài đặt tổ chức")
        val meter = dao.getMeterReading(orgId, roomId, billingPeriod)
        val allServices = dao.listServices(orgId)
        val roomServices = dao.listRoomServices(orgId, roomId)

        val elecUsage = (meter?.let { it.electricityNew - it.electricityOld } ?: 0).coerceAtLeast(0)
        val elecAmount = elecUsage.toLong() * org.electricityUnitPrice

        val waterIsFixed = org.waterBillingMode == "fixed_per_room"
        val waterUsage = if (waterIsFixed) 1 else (meter?.let { it.waterNew - it.waterOld } ?: 0).coerceAtLeast(0)
        val waterAmount = if (waterIsFixed) org.waterUnitPrice else waterUsage.toLong() * org.waterUnitPrice

        val breakdownLines = mutableListOf<String>()
        var configuredSvcAmount = 0L

        if (roomServices.isNotEmpty()) {
            val svcMap = allServices.associateBy { it.id }
            for (rs in roomServices) {
                val svc = svcMap[rs.serviceId] ?: continue
                val lineAmount = svc.unitPrice * rs.quantity
                configuredSvcAmount += lineAmount
                breakdownLines.add("${svc.name} (x${rs.quantity}): ${formatVnd(lineAmount)}")
            }
        } else {
            val membersCount = (dao.listRoomMembers(orgId, roomId).size + if (room.tenantName.isNotBlank()) 1 else 0).coerceAtLeast(1)
            for (svc in allServices) {
                val qty = if (svc.pricingMode == "per_person") membersCount else 1
                val lineAmount = svc.unitPrice * qty
                configuredSvcAmount += lineAmount
                breakdownLines.add("${svc.name} (x$qty): ${formatVnd(lineAmount)}")
            }
        }

        val total = room.basePrice + elecAmount + waterAmount + configuredSvcAmount + otherServiceAmount
        return InvoicePreview(
            room = room,
            billingPeriod = billingPeriod,
            rentAmount = room.basePrice,
            electricityUsage = elecUsage,
            electricityAmount = elecAmount,
            waterUsage = waterUsage,
            waterAmount = waterAmount,
            waterIsFixed = waterIsFixed,
            configuredServiceAmount = configuredSvcAmount,
            serviceBreakdown = breakdownLines.joinToString("\n"),
            otherServiceAmount = otherServiceAmount,
            totalAmount = total
        )
    }

    suspend fun createInvoiceForRoom(
        orgId: String,
        roomId: String,
        billingPeriod: String,
        otherServiceAmount: Long
    ): InvoiceEntity {
        val preview = previewInvoice(orgId, roomId, billingPeriod, otherServiceAmount)
        val org = dao.getOrganization(orgId)!!
        val qrPayload = VietQrGenerator.buildPayload(
            bankBin = org.bankBin,
            accountNo = org.bankAccountNo,
            amountVnd = preview.totalAmount,
            purpose = "${preview.room.code} $billingPeriod"
        )

        val existing = dao.getInvoiceByRoomAndPeriod(orgId, roomId, billingPeriod)
        if (existing != null) {
            if (existing.status == "paid" || existing.status == "partial" || existing.status == "pending_review") {
                throw BusinessException(
                    "Phòng ${preview.room.code} đã phát sinh thanh toán cho kỳ $billingPeriod. Vui lòng chọn kỳ khác."
                )
            }
        }

        val remoteSession = resolveRemoteCriticalSession()
        if (remoteSession != null) {
            val contract = dao.getLatestContractForRoom(orgId, roomId)
                ?: throw BusinessException("Phòng ${preview.room.code} chưa có hợp đồng hiệu lực để chốt hóa đơn trên máy chủ.")
            val remoteDto = try {
                val api = createApiForUrl(remoteSession.serverUrl, remoteSession.accessToken)
                api.createInvoice(
                    CreateInvoiceRequest(
                        contractId = contract.id,
                        billingPeriod = billingPeriod,
                        idempotencyKey = "inv-$roomId-$billingPeriod"
                    )
                )
            } catch (raw: Exception) {
                throw ApiErrorParser.parse(raw, "Cần kết nối máy chủ để lập hóa đơn. Hóa đơn chưa được tạo.")
            }
            val syncedEntity = InvoiceEntity(
                id = remoteDto.id,
                organizationId = orgId,
                roomId = remoteDto.roomId.ifBlank { roomId },
                roomCode = remoteDto.roomCode.ifBlank { preview.room.code },
                tenantName = preview.room.tenantName,
                billingPeriod = remoteDto.billingPeriod.ifBlank { billingPeriod },
                rentAmount = preview.rentAmount,
                electricityUsage = preview.electricityUsage,
                electricityAmount = preview.electricityAmount,
                waterUsage = preview.waterUsage,
                waterAmount = preview.waterAmount,
                otherServiceAmount = preview.configuredServiceAmount + preview.otherServiceAmount,
                serviceBreakdown = preview.serviceBreakdown,
                totalAmount = remoteDto.totalAmount,
                paidAmount = remoteDto.paidAmount,
                status = remoteDto.status,
                qrPayload = remoteDto.qrPayload.ifBlank { qrPayload }
            )
            dao.upsertInvoice(syncedEntity)
            return syncedEntity
        }

        if (existing != null) {
            val updated = existing.copy(
                roomCode = preview.room.code,
                tenantName = preview.room.tenantName,
                rentAmount = preview.rentAmount,
                electricityUsage = preview.electricityUsage,
                electricityAmount = preview.electricityAmount,
                waterUsage = preview.waterUsage,
                waterAmount = preview.waterAmount,
                otherServiceAmount = preview.configuredServiceAmount + preview.otherServiceAmount,
                serviceBreakdown = preview.serviceBreakdown,
                totalAmount = preview.totalAmount,
                qrPayload = qrPayload
            )
            dao.updateInvoice(updated)
            return updated
        }

        val entity = InvoiceEntity(
            id = UUID.randomUUID().toString(),
            organizationId = orgId,
            roomId = roomId,
            roomCode = preview.room.code,
            tenantName = preview.room.tenantName,
            billingPeriod = billingPeriod,
            rentAmount = preview.rentAmount,
            electricityUsage = preview.electricityUsage,
            electricityAmount = preview.electricityAmount,
            waterUsage = preview.waterUsage,
            waterAmount = preview.waterAmount,
            otherServiceAmount = preview.configuredServiceAmount + preview.otherServiceAmount,
            serviceBreakdown = preview.serviceBreakdown,
            totalAmount = preview.totalAmount,
            paidAmount = 0L,
            status = "issued",
            qrPayload = qrPayload
        )
        dao.insertInvoice(entity)
        return entity
    }

    suspend fun listInvoices(orgId: String): List<InvoiceEntity> {
        return dao.listInvoices(orgId)
    }

    suspend fun listInvoicesForRoom(orgId: String, roomId: String): List<InvoiceEntity> {
        return dao.listInvoicesByRoom(orgId, roomId)
    }

    suspend fun listPaymentsForInvoice(orgId: String, invoiceId: String): List<PaymentEntity> {
        return dao.listPaymentsForInvoice(orgId, invoiceId)
    }

    suspend fun recordPayment(
        orgId: String,
        invoiceId: String,
        amount: Long,
        method: String
    ): PaymentResponse {
        val inv = dao.getInvoice(orgId, invoiceId)
            ?: throw BusinessException("Không tìm thấy hóa đơn")
        if (inv.status == "paid") {
            throw BusinessException("Hóa đơn đã thanh toán đủ")
        }
        val remaining = (inv.totalAmount - inv.paidAmount).coerceAtLeast(0)
        if (amount <= 0) {
            throw BusinessException("Số tiền thanh toán phải lớn hơn 0")
        }
        if (amount > remaining) {
            throw BusinessException("Số tiền thanh toán vượt quá công nợ còn lại (${formatVnd(remaining)})")
        }

        val remoteSession = resolveRemoteCriticalSession()
        val payId: String
        val remoteStatus: String
        if (remoteSession != null) {
            val resp = try {
                val api = createApiForUrl(remoteSession.serverUrl, remoteSession.accessToken)
                api.createPayment(
                    request = PaymentRequest(
                        invoiceId = invoiceId,
                        amount = amount,
                        method = method,
                        idempotencyKey = UUID.randomUUID().toString()
                    )
                )
            } catch (raw: Exception) {
                throw ApiErrorParser.parse(raw, "Cần kết nối máy chủ để hoàn tất thanh toán. Giao dịch chưa được ghi nhận.")
            }
            payId = resp.id
            remoteStatus = resp.status
        } else {
            payId = UUID.randomUUID().toString()
            remoteStatus = "approved"
        }

        dao.insertPayment(
            PaymentEntity(
                id = payId,
                organizationId = orgId,
                invoiceId = invoiceId,
                amount = amount,
                method = method,
                status = remoteStatus,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        val newPaid = if (remoteStatus == "approved") inv.paidAmount + amount else inv.paidAmount
        val newStatus = when {
            remoteStatus != "approved" -> "pending_review"
            newPaid >= inv.totalAmount -> "paid"
            else -> "partial"
        }
        val updatedRemaining = (inv.totalAmount - newPaid).coerceAtLeast(0)
        val org = dao.getOrganization(orgId)
        val updatedQr = if (updatedRemaining > 0 && org != null) {
            VietQrGenerator.buildPayload(org.bankBin, org.bankAccountNo, updatedRemaining, "${inv.roomCode} ${inv.billingPeriod}")
        } else {
            inv.qrPayload
        }
        dao.updateInvoice(inv.copy(paidAmount = newPaid, status = newStatus, qrPayload = updatedQr))

        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "payment",
                title = if (newStatus == "paid") "Thanh toán đủ phòng ${inv.roomCode}" else "Trả một phần phòng ${inv.roomCode}",
                message = "Đã thu ${formatVnd(amount)} kỳ ${inv.billingPeriod}.",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return PaymentResponse(id = payId, status = remoteStatus)
    }

    suspend fun exportBackupJson(orgId: String, password: String): String {
        return exportBackupContent(orgId, password = password)
    }

    suspend fun exportBackupContent(orgId: String, password: String): String {
        BackupCrypto.validateBackupPassword(password)
        val org = dao.getOrganization(orgId) ?: throw BusinessException("Không tìm thấy dữ liệu tổ chức")
        val payload = BackupPayload(
            organization = org,
            properties = dao.listProperties(orgId),
            rooms = dao.listRooms(orgId, ""),
            contracts = dao.listContracts(orgId),
            services = dao.listServices(orgId),
            roomServices = dao.listAllRoomServices(orgId),
            roomMembers = dao.listAllRoomMembers(orgId),
            meterReadings = dao.listAllMeterReadings(orgId),
            invoices = dao.listInvoices(orgId),
            payments = dao.listAllPayments(orgId),
            expenses = dao.listExpenses(orgId, "")
        )
        val plainJson = GsonBuilder().setPrettyPrinting().create().toJson(payload)
        return BackupCrypto.encryptJson(plainJson, password.trim())
    }

    private fun parseBackupPayload(rawContent: String, password: String = ""): BackupPayload {
        if (rawContent.isBlank()) {
            throw BusinessException("File sao lưu trống hoặc không hợp lệ")
        }
        val plainJson = BackupCrypto.decryptJson(rawContent.trim(), password.trim())
        val parsed = try {
            Gson().fromJson(plainJson, BackupPayload::class.java)
        } catch (_: Exception) {
            null
        } ?: throw BusinessException("Định dạng file sao lưu không hợp lệ")

        if (parsed.version < 1 || parsed.organization.name.isBlank()) {
            throw BusinessException("File sao lưu thiếu thông tin tổ chức hợp lệ")
        }
        return parsed
    }

    fun inspectBackupContent(rawContent: String, password: String = ""): BackupPreview {
        val encrypted = BackupCrypto.isEncryptedBackup(rawContent.trim())
        val parsed = parseBackupPayload(rawContent, password)
        return BackupPreview(
            orgName = parsed.organization.name,
            roomCount = parsed.rooms.size,
            invoiceCount = parsed.invoices.size,
            isEncrypted = encrypted
        )
    }

    suspend fun importBackupJson(targetOrgId: String, json: String): Int {
        return importBackupContent(targetOrgId, json, password = "")
    }

    suspend fun importBackupContent(targetOrgId: String, rawContent: String, password: String = ""): Int {
        val parsed = parseBackupPayload(rawContent, password)
        if (dao.getOrganization(targetOrgId) == null) {
            throw BusinessException("Phiên tổ chức hiện tại không hợp lệ")
        }

        runInTransaction {
            dao.updateOrganization(parsed.organization.copy(id = targetOrgId))
            parsed.properties.forEach { dao.upsertProperty(it.copy(organizationId = targetOrgId)) }
            parsed.rooms.forEach { dao.upsertRoom(it.copy(organizationId = targetOrgId)) }
            parsed.contracts.forEach { dao.upsertContract(it.copy(organizationId = targetOrgId)) }
            parsed.services.forEach { dao.upsertService(it.copy(organizationId = targetOrgId)) }
            parsed.roomServices.forEach { dao.upsertRoomService(it.copy(organizationId = targetOrgId)) }
            parsed.roomMembers.forEach { dao.insertRoomMember(it.copy(organizationId = targetOrgId)) }
            parsed.meterReadings.forEach { dao.upsertMeterReading(it.copy(organizationId = targetOrgId)) }
            parsed.invoices.forEach { dao.upsertInvoice(it.copy(organizationId = targetOrgId)) }
            parsed.payments.forEach { dao.upsertPayment(it.copy(organizationId = targetOrgId)) }
            parsed.expenses.orEmpty().forEach { dao.insertExpense(it.copy(organizationId = targetOrgId)) }
        }
        return parsed.rooms.size
    }

    suspend fun listNotifications(orgId: String, category: String = ""): List<NotificationEntity> {
        return dao.listNotifications(orgId, category)
    }

    suspend fun submitTenantTransfer(
        orgId: String,
        invoiceId: String,
        amount: Long,
        proofImageUri: String
    ): PaymentResponse {
        val inv = dao.getInvoice(orgId, invoiceId) ?: throw BusinessException("Không tìm thấy hóa đơn")
        if (inv.status == "paid") throw BusinessException("Hóa đơn đã thanh toán đủ")
        val remaining = (inv.totalAmount - inv.paidAmount).coerceAtLeast(0)
        if (amount <= 0 || amount > remaining) {
            throw BusinessException("Số tiền phải từ 1đ đến ${formatVnd(remaining)}")
        }
        val remoteSession = resolveRemoteCriticalSession()
        val payId = if (remoteSession != null) {
            try {
                val api = createApiForUrl(remoteSession.serverUrl, remoteSession.accessToken)
                api.createPayment(
                    request = PaymentRequest(
                        invoiceId = invoiceId,
                        amount = amount,
                        method = "bank_transfer",
                        proofImageUrl = proofImageUri,
                        idempotencyKey = UUID.randomUUID().toString()
                    )
                ).id
            } catch (raw: Exception) {
                throw ApiErrorParser.parse(raw, "Cần kết nối máy chủ để gửi xác nhận chuyển khoản.")
            }
        } else {
            UUID.randomUUID().toString()
        }
        dao.insertPayment(
            PaymentEntity(
                id = payId,
                organizationId = orgId,
                invoiceId = invoiceId,
                amount = amount,
                method = "bank_transfer",
                status = "pending_review",
                proofImageUri = proofImageUri,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        dao.updateInvoice(inv.copy(status = "pending_review"))
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "payment",
                title = "Chờ duyệt CK phòng ${inv.roomCode}",
                message = "Người thuê báo đã chuyển ${formatVnd(amount)} kỳ ${inv.billingPeriod}.",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return PaymentResponse(id = payId, status = "pending_review")
    }

    suspend fun listPendingPayments(orgId: String): List<PendingPaymentItem> {
        val payments = dao.listPendingPayments(orgId)
        val invoiceMap = dao.listInvoices(orgId).associateBy { it.id }
        return payments.mapNotNull { p ->
            val inv = invoiceMap[p.invoiceId] ?: return@mapNotNull null
            PendingPaymentItem(payment = p, roomCode = inv.roomCode, billingPeriod = inv.billingPeriod)
        }
    }

    suspend fun approvePendingPayment(orgId: String, paymentId: String) {
        val pay = dao.getPayment(orgId, paymentId) ?: throw BusinessException("Không tìm thấy phiếu thanh toán")
        if (pay.status != "pending_review") throw BusinessException("Phiếu thanh toán đã xử lý")
        val inv = dao.getInvoice(orgId, pay.invoiceId) ?: throw BusinessException("Không tìm thấy hóa đơn")

        val remoteSession = resolveRemoteCriticalSession()
        if (remoteSession != null) {
            try {
                createApiForUrl(remoteSession.serverUrl, remoteSession.accessToken).approvePayment(paymentId)
            } catch (raw: Exception) {
                throw ApiErrorParser.parse(raw, "Cần kết nối máy chủ để duyệt thanh toán.")
            }
        }

        dao.upsertPayment(pay.copy(status = "approved"))
        val newPaid = (inv.paidAmount + pay.amount).coerceAtMost(inv.totalAmount)
        val newStatus = if (newPaid >= inv.totalAmount) "paid" else "partial"
        val updatedRemaining = (inv.totalAmount - newPaid).coerceAtLeast(0)
        val org = dao.getOrganization(orgId)
        val updatedQr = if (updatedRemaining > 0 && org != null) {
            VietQrGenerator.buildPayload(org.bankBin, org.bankAccountNo, updatedRemaining, "${inv.roomCode} ${inv.billingPeriod}")
        } else {
            inv.qrPayload
        }
        dao.updateInvoice(inv.copy(paidAmount = newPaid, status = newStatus, qrPayload = updatedQr))
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "payment",
                title = "Đã duyệt CK phòng ${inv.roomCode}",
                message = "Xác nhận thu ${formatVnd(pay.amount)} kỳ ${inv.billingPeriod}.",
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun rejectPendingPayment(orgId: String, paymentId: String) {
        val pay = dao.getPayment(orgId, paymentId) ?: throw BusinessException("Không tìm thấy phiếu thanh toán")
        if (pay.status != "pending_review") throw BusinessException("Phiếu thanh toán đã xử lý")
        val inv = dao.getInvoice(orgId, pay.invoiceId) ?: throw BusinessException("Không tìm thấy hóa đơn")

        val remoteSession = resolveRemoteCriticalSession()
        if (remoteSession != null) {
            try {
                createApiForUrl(remoteSession.serverUrl, remoteSession.accessToken).rejectPayment(paymentId)
            } catch (raw: Exception) {
                throw ApiErrorParser.parse(raw, "Cần kết nối máy chủ để từ chối thanh toán.")
            }
        }

        dao.upsertPayment(pay.copy(status = "rejected"))
        val restoredStatus = if (inv.paidAmount > 0) "partial" else "issued"
        dao.updateInvoice(inv.copy(status = restoredStatus))
    }

    suspend fun listMaintenanceRequests(orgId: String, roomIdFilter: String = ""): List<MaintenanceRequestEntity> {
        return dao.listMaintenanceRequests(orgId, roomIdFilter)
    }

    suspend fun createMaintenanceRequest(
        orgId: String,
        roomId: String,
        roomCode: String,
        title: String,
        description: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) throw BusinessException("Tiêu đề sự cố không được để trống")
        val reqId = UUID.randomUUID().toString()
        dao.insertMaintenanceRequest(
            MaintenanceRequestEntity(
                id = reqId,
                organizationId = orgId,
                roomId = roomId,
                roomCode = roomCode,
                title = cleanTitle,
                description = description.trim(),
                status = "pending",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "system",
                title = "Yêu cầu sửa chữa $roomCode",
                message = cleanTitle,
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        enqueueOutboxIfRemote(
            orgId,
            "maintenance",
            "create",
            OutboxMaintenancePayload(id = reqId, roomId = roomId, title = cleanTitle, description = description.trim())
        )
    }

    suspend fun updateMaintenanceStatus(orgId: String, reqId: String, status: String) {
        dao.updateMaintenanceStatus(orgId, reqId, status)
        enqueueOutboxIfRemote(orgId, "maintenance", "status", OutboxMaintenancePayload(id = reqId, status = status))
    }

    suspend fun exportMonthlyCsvReport(orgId: String, period: String): String {
        val invoices = dao.listInvoices(orgId).filter { period.isBlank() || it.billingPeriod == period }
        val expenses = dao.listExpenses(orgId, period)
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for clean Vietnamese Excel rendering
        sb.appendLine("Phong,Ky,Tien phong,Dien (VND),Nuoc (VND),Dich vu (VND),Tong hoa don,Da thu,Con no,Trang thai")
        for (inv in invoices) {
            val remaining = (inv.totalAmount - inv.paidAmount).coerceAtLeast(0)
            sb.appendLine(
                "${inv.roomCode},${inv.billingPeriod},${inv.rentAmount},${inv.electricityAmount},${inv.waterAmount},${inv.otherServiceAmount},${inv.totalAmount},${inv.paidAmount},$remaining,${inv.status}"
            )
        }
        sb.appendLine()
        sb.appendLine("Khoan chi,Phan loai,Ky,So tien,Ghi chu")
        for (exp in expenses) {
            sb.appendLine("\"${exp.title.replace("\"", "\"\"")}\",${exp.category},${exp.billingPeriod},${exp.amount},\"${exp.note.replace("\"", "\"\"")}\"")
        }
        val totalIncome = invoices.sumOf { it.paidAmount }
        val totalExpense = expenses.sumOf { it.amount }
        sb.appendLine()
        sb.appendLine("Tong da thu,$totalIncome")
        sb.appendLine("Tong chi phi,$totalExpense")
        sb.appendLine("Lai rong,${totalIncome - totalExpense}")
        return sb.toString()
    }

    suspend fun submitRepairRequest(orgId: String, roomCode: String, content: String) {
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                category = "system",
                title = "Yêu cầu sửa chữa $roomCode",
                message = content.trim(),
                timeLabel = "Vừa xong",
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    private fun hashPassword(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
