package com.roomcare.app

import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.ContractEntity
import com.roomcare.app.core.local.db.ExpenseEntity
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.MaintenanceRequestEntity
import com.roomcare.app.core.local.db.MeterReadingEntity
import com.roomcare.app.core.local.db.NotificationEntity
import com.roomcare.app.core.local.db.OrganizationEntity
import com.roomcare.app.core.local.db.PaymentEntity
import com.roomcare.app.core.local.db.PendingSyncOpEntity
import com.roomcare.app.core.local.db.PropertyEntity
import com.roomcare.app.core.local.db.RoomCareDao
import com.roomcare.app.core.local.db.RoomEntity
import com.roomcare.app.core.local.db.RoomMemberEntity
import com.roomcare.app.core.local.db.RoomServiceEntity
import com.roomcare.app.core.local.db.ServiceEntity
import com.roomcare.app.core.local.db.UserEntity
import com.roomcare.app.core.network.ApiClient
import com.roomcare.app.core.network.ApiHttpException
import com.roomcare.app.core.ui.BusinessException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class RemoteAuthAndSyncTest {

    private class SyncMemoryDao : RoomCareDao {
        val orgs = mutableMapOf<String, OrganizationEntity>()
        val users = mutableMapOf<String, UserEntity>()
        val properties = mutableMapOf<String, PropertyEntity>()
        val rooms = mutableMapOf<String, RoomEntity>()
        val contracts = mutableMapOf<String, ContractEntity>()
        val meters = mutableMapOf<String, MeterReadingEntity>()
        val invoices = mutableMapOf<String, InvoiceEntity>()
        val payments = mutableMapOf<String, PaymentEntity>()
        val services = mutableMapOf<String, ServiceEntity>()
        val roomServices = mutableMapOf<String, RoomServiceEntity>()
        val roomMembers = mutableMapOf<String, RoomMemberEntity>()
        val expenses = mutableMapOf<String, ExpenseEntity>()
        val maintenance = mutableMapOf<String, MaintenanceRequestEntity>()
        val notifications = mutableListOf<NotificationEntity>()
        val syncOutbox = mutableMapOf<String, PendingSyncOpEntity>()

        override suspend fun upsertOrganization(org: OrganizationEntity) { orgs[org.id] = org }
        override suspend fun insertOrganization(org: OrganizationEntity) { orgs[org.id] = org }
        override suspend fun getOrganization(orgId: String) = orgs[orgId]
        override suspend fun updateOrganization(org: OrganizationEntity) { orgs[org.id] = org }
        override suspend fun insertUser(user: UserEntity) { users[user.id] = user }
        override suspend fun findUserByPhone(phone: String) = users.values.firstOrNull { it.phone == phone }
        override suspend fun listStaff(orgId: String) = users.values.filter { it.organizationId == orgId && it.role == "staff" }
        override suspend fun updateUser(user: UserEntity) { users[user.id] = user }
        override suspend fun deleteStaff(orgId: String, userId: String) { users.remove(userId) }
        override suspend fun insertProperty(property: PropertyEntity) { properties[property.id] = property }
        override suspend fun upsertProperty(property: PropertyEntity) { properties[property.id] = property }
        override suspend fun updateProperty(property: PropertyEntity) { properties[property.id] = property }
        override suspend fun listProperties(orgId: String) = properties.values.filter { it.organizationId == orgId }
        override suspend fun insertRoom(room: RoomEntity) { rooms[room.id] = room }
        override suspend fun upsertRoom(room: RoomEntity) { rooms[room.id] = room }
        override suspend fun listRooms(orgId: String, status: String) =
            rooms.values.filter { it.organizationId == orgId && (status.isEmpty() || it.status == status) }
        override suspend fun listRoomsByProperty(orgId: String, propertyId: String) =
            rooms.values.filter { it.organizationId == orgId && it.propertyId == propertyId }
        override suspend fun getRoom(orgId: String, roomId: String) =
            rooms[roomId]?.takeIf { it.organizationId == orgId }
        override suspend fun findRoomByTenantPhone(orgId: String, phone: String) =
            rooms.values.firstOrNull { it.organizationId == orgId && it.tenantPhone == phone }
        override suspend fun updateRoom(room: RoomEntity) { rooms[room.id] = room }
        override suspend fun deleteRoom(orgId: String, roomId: String) { rooms.remove(roomId) }
        override suspend fun insertContract(contract: ContractEntity) { contracts[contract.id] = contract }
        override suspend fun upsertContract(contract: ContractEntity) { contracts[contract.id] = contract }
        override suspend fun updateContract(contract: ContractEntity) { contracts[contract.id] = contract }
        override suspend fun getLatestContractForRoom(orgId: String, roomId: String) =
            contracts.values.firstOrNull { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun listContracts(orgId: String) = contracts.values.filter { it.organizationId == orgId }
        override suspend fun upsertMeterReading(reading: MeterReadingEntity) { meters[reading.id] = reading }
        override suspend fun getMeterReading(orgId: String, roomId: String, period: String) =
            meters.values.firstOrNull { it.organizationId == orgId && it.roomId == roomId && it.billingPeriod == period }
        override suspend fun getLatestMeterReading(orgId: String, roomId: String) =
            meters.values.lastOrNull { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun insertInvoice(invoice: InvoiceEntity) { invoices[invoice.id] = invoice }
        override suspend fun upsertInvoice(invoice: InvoiceEntity) { invoices[invoice.id] = invoice }
        override suspend fun listInvoices(orgId: String) = invoices.values.filter { it.organizationId == orgId }
        override suspend fun getInvoiceByRoomAndPeriod(orgId: String, roomId: String, period: String) =
            invoices.values.firstOrNull { it.organizationId == orgId && it.roomId == roomId && it.billingPeriod == period }
        override suspend fun listInvoicesByRoom(orgId: String, roomId: String) =
            invoices.values.filter { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun getInvoice(orgId: String, invoiceId: String) =
            invoices[invoiceId]?.takeIf { it.organizationId == orgId }
        override suspend fun updateInvoice(invoice: InvoiceEntity) { invoices[invoice.id] = invoice }
        override suspend fun insertPayment(payment: PaymentEntity) { payments[payment.id] = payment }
        override suspend fun upsertPayment(payment: PaymentEntity) { payments[payment.id] = payment }
        override suspend fun listAllPayments(orgId: String) = payments.values.filter { it.organizationId == orgId }
        override suspend fun listPaymentsForInvoice(orgId: String, invoiceId: String) =
            payments.values.filter { it.organizationId == orgId && it.invoiceId == invoiceId }
        override suspend fun listPendingPayments(orgId: String) =
            payments.values.filter { it.organizationId == orgId && it.status == "pending_review" }
        override suspend fun getPayment(orgId: String, paymentId: String) =
            payments[paymentId]?.takeIf { it.organizationId == orgId }
        override suspend fun upsertService(service: ServiceEntity) { services[service.id] = service }
        override suspend fun listServices(orgId: String) =
            services.values.filter { it.organizationId == orgId && it.isActive }
        override suspend fun deleteService(orgId: String, serviceId: String) { services.remove(serviceId) }
        override suspend fun upsertRoomService(item: RoomServiceEntity) { roomServices[item.id] = item }
        override suspend fun listRoomServices(orgId: String, roomId: String) =
            roomServices.values.filter { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun listAllRoomServices(orgId: String) =
            roomServices.values.filter { it.organizationId == orgId }
        override suspend fun deleteRoomService(orgId: String, roomId: String, serviceId: String) {}
        override suspend fun insertRoomMember(member: RoomMemberEntity) { roomMembers[member.id] = member }
        override suspend fun listRoomMembers(orgId: String, roomId: String) =
            roomMembers.values.filter { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun listAllRoomMembers(orgId: String) =
            roomMembers.values.filter { it.organizationId == orgId }
        override suspend fun deleteRoomMember(orgId: String, memberId: String) { roomMembers.remove(memberId) }
        override suspend fun listAllMeterReadings(orgId: String) = meters.values.filter { it.organizationId == orgId }
        override suspend fun insertNotification(notification: NotificationEntity) { notifications.add(notification) }
        override suspend fun listNotifications(orgId: String, category: String) =
            notifications.filter { it.organizationId == orgId && (category.isEmpty() || it.category == category) }
        override suspend fun insertExpense(expense: ExpenseEntity) { expenses[expense.id] = expense }
        override suspend fun listExpenses(orgId: String, period: String) =
            expenses.values.filter { it.organizationId == orgId && (period.isEmpty() || it.billingPeriod == period) }
        override suspend fun deleteExpense(orgId: String, expenseId: String) { expenses.remove(expenseId) }
        override suspend fun deleteProperty(orgId: String, propertyId: String) { properties.remove(propertyId) }
        override suspend fun insertMaintenanceRequest(req: MaintenanceRequestEntity) { maintenance[req.id] = req }
        override suspend fun listMaintenanceRequests(orgId: String, roomId: String) =
            maintenance.values.filter { it.organizationId == orgId && (roomId.isEmpty() || it.roomId == roomId) }
        override suspend fun updateMaintenanceStatus(orgId: String, reqId: String, status: String) {
            maintenance[reqId]?.let { maintenance[reqId] = it.copy(status = status) }
        }
        override suspend fun enqueueSyncOp(op: PendingSyncOpEntity) { syncOutbox[op.id] = op }
        override suspend fun listSyncOps(orgId: String) =
            syncOutbox.values.filter { it.organizationId == orgId }.sortedBy { it.createdAtMillis }
        override suspend fun countSyncOps(orgId: String) =
            syncOutbox.values.count { it.organizationId == orgId }
        override suspend fun updateSyncOp(op: PendingSyncOpEntity) { syncOutbox[op.id] = op }
        override suspend fun deleteSyncOp(orgId: String, opId: String) { syncOutbox.remove(opId) }
    }

    private fun jsonResponse(req: Request, code: Int, json: String): Response {
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    private fun buildTestRepo(
        dao: SyncMemoryDao,
        sessionRef: AtomicReference<UserSession>,
        enforceRemote: Boolean = true,
        onUnauthorized: () -> Unit = {},
        handler: (Request) -> Response
    ): LocalRoomCareRepository {
        return LocalRoomCareRepository(
            dao = dao,
            sessionProvider = { sessionRef.get() },
            enableRemoteNetwork = true,
            enforceRemoteCriticalOps = enforceRemote,
            onSessionUnauthorized = onUnauthorized,
            apiFactory = { url, tokenProvider, unauth ->
                val mockClient = OkHttpClient.Builder()
                    .addInterceptor(Interceptor { chain ->
                        val orig = chain.request()
                        val token = tokenProvider().trim()
                        val authedReq = if (token.isNotBlank() && orig.header("Authorization") == null) {
                            orig.newBuilder().header("Authorization", "Bearer $token").build()
                        } else {
                            orig
                        }
                        val resp = handler(authedReq)
                        if (resp.code == 401 && token.isNotBlank()) {
                            unauth()
                        }
                        resp
                    })
                    .build()
                ApiClient.create(url, tokenProvider, unauth, customClient = mockClient)
            }
        )
    }

    @Test
    fun loginAndSync_attachesJwtTokenAndPopulatesRoomFromBackend() = runBlocking<Unit> {
        val dao = SyncMemoryDao()
        val sessionRef = AtomicReference(UserSession(serverUrl = "https://api.nhptro.vn/"))
        val capturedAuthHeaders = mutableListOf<String>()

        val repo = buildTestRepo(dao, sessionRef) { req ->
            req.header("Authorization")?.let { capturedAuthHeaders.add(it) }
            when (req.url.encodedPath) {
                "/api/v1/auth/login" -> jsonResponse(
                    req, 200,
                    """{"access_token":"jwt-real-123","user_id":"u1","organization_id":"org1","role":"owner","full_name":"Anh Tuấn","phone":"0901234567"}"""
                )
                "/api/v1/sync/bootstrap" -> jsonResponse(
                    req, 200,
                    """{"settings":{"organization_id":"org1","name":"Nhà Trọ Trung Tâm","billing_day":5,"electricity_unit_price":3800,"water_billing_mode":"per_cubic_meter","water_unit_price":18000,"bank_bin":"970436","bank_account_no":"0123456","bank_account_name":"NGUYEN VAN A"},"properties":[{"id":"prop1","name":"Khu A","address":"12 Lê Lợi"}],"rooms":[{"id":"room1","property_id":"prop1","code":"P101","base_price":3500000,"status":"occupied","notes":""}],"services":[],"invoices":[{"id":"inv1","contract_id":"c1","room_id":"room1","room_code":"P101","billing_period":"2026-12","total_amount":3900000,"paid_amount":0,"status":"issued","qr_payload":"QR1"}],"expenses":[],"maintenance_requests":[]}"""
                )
                else -> jsonResponse(req, 404, """{"error":{"code":"NOT_FOUND","message":"Not found"}}""")
            }
        }

        val result = repo.login("0901234567", "secret123")
        assertEquals("jwt-real-123", result.auth.accessToken)
        assertTrue(capturedAuthHeaders.any { it == "Bearer jwt-real-123" })
        assertEquals("Nhà Trọ Trung Tâm", repo.getSettings("org1").name)
        assertEquals(1, repo.listRooms("org1").size)
        assertEquals(1, repo.listInvoices("org1").size)
    }

    @Test
    fun outboxRetryAndConflict_handlesOfflineThenServerWinsAnd401SessionExpiry() = runBlocking<Unit> {
        val dao = SyncMemoryDao()
        val sessionRef = AtomicReference(
            UserSession(
                accessToken = "jwt-abc",
                userId = "u1",
                organizationId = "org1",
                role = "owner",
                serverUrl = "https://api.nhptro.vn/"
            )
        )
        dao.insertOrganization(OrganizationEntity(id = "org1", name = "Nhà Trọ A"))
        val offline = AtomicBoolean(true)
        val return409 = AtomicBoolean(false)
        val return401 = AtomicBoolean(false)
        val unauthCalled = AtomicBoolean(false)

        val repo = buildTestRepo(dao, sessionRef, onUnauthorized = { unauthCalled.set(true) }) { req ->
            if (return401.get()) {
                return@buildTestRepo jsonResponse(req, 401, """{"error":{"code":"UNAUTHORIZED","message":"Hết phiên"}}""")
            }
            if (offline.get()) {
                throw IOException("Simulated offline network")
            }
            if (return409.get() && req.method == "POST" && req.url.encodedPath == "/api/v1/expenses") {
                return@buildTestRepo jsonResponse(req, 409, """{"error":{"code":"CONFLICT","message":"Dữ liệu đã thay đổi trên server"}}""")
            }
            when (req.url.encodedPath) {
                "/api/v1/organization/settings" -> jsonResponse(
                    req, 200,
                    """{"organization_id":"org1","name":"Nhà Trọ A","billing_day":1,"electricity_unit_price":3500,"water_billing_mode":"per_cubic_meter","water_unit_price":15000,"bank_bin":"","bank_account_no":"","bank_account_name":""}"""
                )
                "/api/v1/expenses" -> jsonResponse(req, 201, """{"id":"exp-s","title":"Sửa khóa","category":"repair","amount":120000,"billing_period":"2026-12","note":""}""")
                "/api/v1/properties", "/api/v1/rooms", "/api/v1/services", "/api/v1/invoices", "/api/v1/maintenance-requests" ->
                    jsonResponse(req, 200, """{"items":[]}""")
                else -> jsonResponse(req, 404, """{"error":{"code":"NOT_FOUND","message":"Not found"}}""")
            }
        }

        // Enqueue local expense while offline
        repo.addExpense("org1", "Sửa khóa", "repair", 120000L, "2026-12")
        assertEquals(1, repo.pendingSyncCount("org1"))

        // 1st sync attempt while offline fails pull & keeps outbox for retry
        try {
            repo.syncNow()
            fail("Expected network failure")
        } catch (_: BusinessException) {
            assertEquals(1, repo.pendingSyncCount("org1"))
            assertEquals(1, dao.listSyncOps("org1").first().attemptCount)
        }

        // 2nd sync attempt gets HTTP 409 conflict -> server wins, resolves outbox cleanly
        offline.set(false)
        return409.set(true)
        val conflictReport = repo.syncNow()
        assertEquals(1, conflictReport.conflictsResolved)
        assertEquals(0, conflictReport.remainingOutbox)
        assertTrue(dao.listNotifications("org1", "system").any { it.title.contains("xung đột") })

        // 401 expires token and triggers onUnauthorized
        return401.set(true)
        try {
            repo.syncNow()
            fail("Expected 401")
        } catch (e: ApiHttpException) {
            assertEquals(401, e.statusCode)
            assertTrue(unauthCalled.get())
        }
    }

    @Test
    fun criticalPaymentAndInvoice_doNotCompleteLocallyWhenOfflineOrNonHttpsInReleaseMode() = runBlocking<Unit> {
        val dao = SyncMemoryDao()
        val sessionRef = AtomicReference(
            UserSession(
                accessToken = "jwt-abc",
                userId = "u1",
                organizationId = "org1",
                role = "owner",
                serverUrl = "https://api.nhptro.vn/"
            )
        )
        dao.insertOrganization(OrganizationEntity(id = "org1", name = "Nhà Trọ A"))
        dao.insertRoom(RoomEntity(id = "r1", organizationId = "org1", code = "P101", basePrice = 3000000L, status = "occupied"))
        dao.insertContract(ContractEntity(id = "c1", organizationId = "org1", roomId = "r1", roomCode = "P101", contractCode = "HĐ-01", tenantName = "A", tenantPhone = "0901", monthlyRent = 3000000L, depositAmount = 3000000L, startDate = "01/01/2026", endDate = "31/12/2026"))
        dao.insertInvoice(InvoiceEntity(id = "inv1", organizationId = "org1", roomId = "r1", roomCode = "P101", billingPeriod = "2026-12", totalAmount = 3000000L, paidAmount = 0L, status = "issued", qrPayload = ""))

        val repo = buildTestRepo(dao, sessionRef, enforceRemote = true) { _ ->
            throw IOException("No internet connection")
        }

        try {
            repo.recordPayment("org1", "inv1", 3000000L, "cash")
            fail("Expected offline payment to be rejected")
        } catch (_: BusinessException) {
            val inv = dao.getInvoice("org1", "inv1")!!
            assertEquals("issued", inv.status)
            assertEquals(0L, inv.paidAmount)
            assertEquals(0, dao.listPaymentsForInvoice("org1", "inv1").size)
        }

        // Non-HTTPS URL in release mode is also blocked immediately
        sessionRef.set(sessionRef.get().copy(serverUrl = "http://127.0.0.1:8080/"))
        try {
            repo.createInvoiceForRoom("org1", "r1", "2026-11", 0L)
            fail("Expected non-HTTPS invoice creation to fail in release mode")
        } catch (_: BusinessException) {
            assertEquals(1, dao.listInvoices("org1").size)
        }
    }
}
