package com.roomcare.app

import com.roomcare.app.core.local.BackupCrypto
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.network.AuthResponse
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
import com.roomcare.app.core.ui.BusinessException
import com.roomcare.app.core.ui.VietnamBanks
import com.roomcare.app.core.ui.toUserFriendlyError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LocalRoomCareRepositoryTest {

    private class InMemoryDao : RoomCareDao {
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
        override suspend fun listContracts(orgId: String) =
            contracts.values.filter { it.organizationId == orgId }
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
        override suspend fun upsertRoomService(item: RoomServiceEntity) {
            roomServices.entries.removeIf { it.value.roomId == item.roomId && it.value.serviceId == item.serviceId }
            roomServices[item.id] = item
        }
        override suspend fun listRoomServices(orgId: String, roomId: String) =
            roomServices.values.filter { it.organizationId == orgId && it.roomId == roomId }
        override suspend fun listAllRoomServices(orgId: String) =
            roomServices.values.filter { it.organizationId == orgId }
        override suspend fun deleteRoomService(orgId: String, roomId: String, serviceId: String) {
            roomServices.entries.removeIf { it.value.roomId == roomId && it.value.serviceId == serviceId }
        }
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

    private suspend fun seedTestOrganization(repo: LocalRoomCareRepository): AuthResponse {
        val auth = repo.registerOwner(
            organizationName = "Khu trọ Test",
            fullName = "Chủ trọ Test",
            phone = "0901234567",
            password = "secret12"
        )
        val propId = repo.listProperties(auth.organizationId).first().id
        repo.createRoom(auth.organizationId, propId, "P101", 1, 15, "Phòng đơn", 4000000, 1000000, "occupied", "Nguyễn Văn A", "0987654321")
        repo.createRoom(auth.organizationId, propId, "P102", 1, 18, "Phòng đơn", 4500000, 2000000, "occupied", "Trần Thị B", "0912345678")
        repo.createRoom(auth.organizationId, propId, "P103", 1, 20, "Phòng rộng", 3800000, 0, "vacant", "", "")
        repo.createRoom(auth.organizationId, propId, "P201", 2, 18, "Phòng đơn", 4500000, 2000000, "occupied", "Lê Văn C", "0933445566")
        val rooms = repo.listRooms(auth.organizationId, "")
        rooms.firstOrNull { it.code == "P101" }?.let { p101 ->
            repo.recordMeterReading(auth.organizationId, p101.id, "2026-12", 1100, 1200, 40, 50)
            val inv = repo.createInvoiceForRoom(auth.organizationId, p101.id, "2026-12", 50000)
            repo.recordPayment(auth.organizationId, inv.id, inv.totalAmount, "bank_transfer")
        }
        rooms.firstOrNull { it.code == "P102" }?.let { p102 ->
            repo.recordMeterReading(auth.organizationId, p102.id, "2026-12", 800, 900, 20, 30)
            repo.createInvoiceForRoom(auth.organizationId, p102.id, "2026-12", 50000)
        }
        return auth
    }

    @Test
    fun fullMvpFeatures_workEndToEnd() = runBlocking<Unit> {
        val dao = InMemoryDao()
        val repo = LocalRoomCareRepository(dao)

        assertFalse(repo.isOrganizationExists("stale-org-id"))
        assertEquals("Vietcombank", VietnamBanks.findByBin("970436")?.shortName)

        val auth = seedTestOrganization(repo)
        assertTrue(repo.isOrganizationExists(auth.organizationId))

        // 1. Property update
        val prop = repo.listProperties(auth.organizationId).first()
        repo.updateProperty(auth.organizationId, prop.id, "Khu Bình An Mới", "99 Nguyễn Trãi")
        assertEquals("Khu Bình An Mới", repo.listProperties(auth.organizationId).first().name)

        // 2. Staff creation, permissions, and login
        repo.createStaff(auth.organizationId, "Nhân viên A", "0911223344", "123456", listOf("meter", "payment"))
        val staffLogin = repo.login("0911223344", "123456")
        assertEquals("staff", staffLogin.auth.role)
        assertTrue(staffLogin.permissions.contains("meter"))

        // 3. Room service, members, and invoice
        repo.saveService(auth.organizationId, "Gửi xe", "per_quantity", 100000)
        val parkingSvc = repo.listServices(auth.organizationId).first()
        val p201 = repo.listRooms(auth.organizationId).first { it.code == "P201" }
        repo.addRoomMember(auth.organizationId, p201.id, "Nguyễn Văn D", "0908887766", "079099001122")
        repo.setRoomService(auth.organizationId, p201.id, parkingSvc.id, enabled = true, quantity = 2)

        val inv = repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-12", 50000)
        assertEquals(4750000L, inv.totalAmount)

        // 4. Two-step transfer: tenant submits -> owner rejects -> resubmits -> owner approves
        val p1 = repo.submitTenantTransfer(auth.organizationId, inv.id, 2000000L, "content://proof1")
        assertEquals("pending_review", repo.listInvoicesForRoom(auth.organizationId, p201.id).first().status)
        repo.rejectPendingPayment(auth.organizationId, p1.id)
        assertEquals("issued", repo.listInvoicesForRoom(auth.organizationId, p201.id).first().status)

        val p2 = repo.submitTenantTransfer(auth.organizationId, inv.id, 2000000L, "content://proof2")
        repo.approvePendingPayment(auth.organizationId, p2.id)
        val afterPartial = repo.listInvoicesForRoom(auth.organizationId, p201.id).first()
        assertEquals("partial", afterPartial.status)
        assertEquals(2000000L, afterPartial.paidAmount)

        // Remaining payment
        repo.recordPayment(auth.organizationId, inv.id, 2750000L, "cash")
        assertEquals("paid", repo.listInvoicesForRoom(auth.organizationId, p201.id).first().status)

        // 5. Maintenance request lifecycle
        repo.createMaintenanceRequest(auth.organizationId, p201.id, p201.code, "Hỏng khóa cửa", "Khóa bị kẹt")
        val mReq = repo.listMaintenanceRequests(auth.organizationId, p201.id).first()
        repo.updateMaintenanceStatus(auth.organizationId, mReq.id, "resolved")
        assertEquals("resolved", repo.listMaintenanceRequests(auth.organizationId, p201.id).first().status)

        // 6. Expense, Profit, and CSV export
        repo.addExpense(auth.organizationId, "Sửa ống nước", "repair", 350000L, "2026-12", "Tầng 1")
        val profit = repo.getProfitSummary(auth.organizationId, "2026-12")
        assertEquals(350000L, profit.totalExpenseVnd)
        val csv = repo.exportMonthlyCsvReport(auth.organizationId, "2026-12")
        assertTrue(csv.contains("P201"))
        assertTrue(csv.contains("Lai rong"))

        // 7. Checkout reconciliation
        val p102 = repo.listRooms(auth.organizationId).first { it.code == "P102" }
        val summary = repo.previewCheckout(auth.organizationId, p102.id)
        val netRefund = repo.checkoutRoom(auth.organizationId, p102.id, 100000L)
        assertEquals(summary.depositHeld - summary.unpaidDebt - 100000L, netRefund)
        assertEquals("vacant", repo.getRoom(auth.organizationId, p102.id)?.status)

        // 8. Backup encrypted export & restore
        val encryptedJson = repo.exportBackupJson(auth.organizationId, "nhpTro2026")
        val restoredOrg = repo.registerOwner("Khu mới", "Owner 2", "0999888777", "123456")
        assertEquals(4, repo.importBackupContent(restoredOrg.organizationId, encryptedJson, "nhpTro2026"))
    }

    private suspend fun expectBusinessError(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected BusinessException to be thrown")
        } catch (_: BusinessException) {
            // Expected domain error
        }
    }

    @Test
    fun duplicatePeriodInvoice_updatesUnpaidButBlocksPaidOrPartial() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        val p201 = repo.listRooms(auth.organizationId).first { it.code == "P201" }

        val first = repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-10", 0)
        val updated = repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-10", 100000)
        assertEquals(first.id, updated.id)
        assertEquals(first.totalAmount + 100000L, updated.totalAmount)

        repo.recordPayment(auth.organizationId, updated.id, 500000L, "cash")
        expectBusinessError {
            repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-10", 200000)
        }

        val current = repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.billingPeriod == "2026-10" }
        assertEquals(updated.totalAmount, current.totalAmount)
        assertEquals(500000L, current.paidAmount)
    }

    @Test
    fun payments_partialOverpaymentAndPaidImmutability() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        val p201 = repo.listRooms(auth.organizationId).first { it.code == "P201" }

        val inv = repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-11", 0)
        val half = inv.totalAmount / 2
        repo.recordPayment(auth.organizationId, inv.id, half, "cash")

        val partial = repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.id == inv.id }
        assertEquals("partial", partial.status)
        assertEquals(half, partial.paidAmount)

        expectBusinessError { repo.recordPayment(auth.organizationId, inv.id, 0L, "cash") }
        expectBusinessError { repo.recordPayment(auth.organizationId, inv.id, inv.totalAmount, "cash") }

        val remaining = inv.totalAmount - half
        repo.recordPayment(auth.organizationId, inv.id, remaining, "bank_transfer")
        val paid = repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.id == inv.id }
        assertEquals("paid", paid.status)
        assertEquals(inv.totalAmount, paid.paidAmount)

        expectBusinessError { repo.recordPayment(auth.organizationId, inv.id, 1000L, "cash") }
        expectBusinessError { repo.submitTenantTransfer(auth.organizationId, inv.id, 1000L, "uri://proof") }
    }

    @Test
    fun twoStepTransfer_rejectRestoresPartialAndApproveSettles() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        val p201 = repo.listRooms(auth.organizationId).first { it.code == "P201" }
        val inv = repo.createInvoiceForRoom(auth.organizationId, p201.id, "2026-09", 0)

        repo.recordPayment(auth.organizationId, inv.id, 1000000L, "cash")
        val remaining = inv.totalAmount - 1000000L

        val pending = repo.submitTenantTransfer(auth.organizationId, inv.id, remaining, "uri://bad")
        assertEquals("pending_review", repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.id == inv.id }.status)

        repo.rejectPendingPayment(auth.organizationId, pending.id)
        val afterReject = repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.id == inv.id }
        assertEquals("partial", afterReject.status)
        assertEquals(1000000L, afterReject.paidAmount)

        val approved = repo.submitTenantTransfer(auth.organizationId, inv.id, remaining, "uri://good")
        repo.approvePendingPayment(auth.organizationId, approved.id)
        val settled = repo.listInvoicesForRoom(auth.organizationId, p201.id).first { it.id == inv.id }
        assertEquals("paid", settled.status)
        assertEquals(inv.totalAmount, settled.paidAmount)
    }

    @Test
    fun meterReading_rejectsNegativeOrDecreasingReadings() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        val p201 = repo.listRooms(auth.organizationId).first { it.code == "P201" }

        expectBusinessError {
            repo.recordMeterReading(auth.organizationId, p201.id, "2026-12", -1, 10, 0, 5)
        }
        expectBusinessError {
            repo.recordMeterReading(auth.organizationId, p201.id, "2026-12", 120, 100, 0, 5)
        }
        expectBusinessError {
            repo.recordMeterReading(auth.organizationId, p201.id, "2026-12", 100, 120, 15, 10)
        }
    }

    @Test
    fun checkout_calculatesRefundAndDebtAndRejectsNegativeDamage() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        val p102 = repo.listRooms(auth.organizationId).first { it.code == "P102" }

        repo.createInvoiceForRoom(auth.organizationId, p102.id, "2026-12", 0)
        expectBusinessError {
            repo.checkoutRoom(auth.organizationId, p102.id, -50000L)
        }

        val summary = repo.previewCheckout(auth.organizationId, p102.id)
        val netRefund = repo.checkoutRoom(auth.organizationId, p102.id, 200000L)
        assertEquals(summary.depositHeld - summary.unpaidDebt - 200000L, netRefund)
        assertEquals("vacant", repo.getRoom(auth.organizationId, p102.id)?.status)
        assertTrue(repo.listInvoicesForRoom(auth.organizationId, p102.id).all { it.status == "paid" })
    }

    @Test
    fun staffPermissionsAndAccountLock_enforced() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val auth = seedTestOrganization(repo)
        repo.createStaff(auth.organizationId, "NV Kho", "0905112233", "secret12", listOf("meter", "room"))

        val staffRes = repo.login("0905112233", "secret12")
        val staffSession = UserSession(
            accessToken = staffRes.auth.accessToken,
            organizationId = staffRes.auth.organizationId,
            role = staffRes.auth.role,
            permissions = staffRes.permissions
        )
        assertTrue(staffSession.hasPermission("meter"))
        assertTrue(staffSession.hasPermission("room"))
        assertFalse(staffSession.hasPermission("payment"))
        assertFalse(staffSession.hasPermission("maintenance"))

        val ownerSession = UserSession(accessToken = "owner-tok", organizationId = auth.organizationId, role = "owner")
        assertTrue(ownerSession.hasPermission("payment"))
        assertTrue(ownerSession.hasPermission("maintenance"))

        val tenantSession = UserSession(accessToken = "tenant-tok", organizationId = auth.organizationId, role = "tenant")
        assertFalse(tenantSession.hasPermission("room"))
        assertFalse(tenantSession.hasPermission("meter"))
        assertFalse(tenantSession.hasPermission("payment"))
        assertFalse(tenantSession.hasPermission("maintenance"))

        val restrictedStaff = UserSession(accessToken = "staff-tok", organizationId = auth.organizationId, role = "staff", permissions = "")
        assertFalse(restrictedStaff.hasPermission("room"))
        assertFalse(restrictedStaff.hasPermission("meter"))
        assertFalse(restrictedStaff.hasPermission("payment"))
        assertFalse(restrictedStaff.hasPermission("maintenance"))

        val staffId = repo.listStaff(auth.organizationId).first().id
        repo.updateStaff(auth.organizationId, staffId, listOf("meter"), isActive = false)
        expectBusinessError {
            repo.login("0905112233", "secret12")
        }
    }

    @Test
    fun encryptedBackup_roundTripAndWrongPasswordLeavesTargetUntouched() = runBlocking<Unit> {
        val repo = LocalRoomCareRepository(InMemoryDao())
        val sourceAuth = seedTestOrganization(repo)
        val encrypted = repo.exportBackupContent(sourceAuth.organizationId, "nhpTro1234")
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))

        val targetAuth = repo.registerOwner("Khu Gốc", "Owner B", "0988777666", "123456")

        expectBusinessError {
            repo.inspectBackupContent(encrypted, "wrongpass1")
        }
        expectBusinessError {
            repo.importBackupContent(targetAuth.organizationId, encrypted, "wrongpass1")
        }
        // Target org remains unchanged after failed restore
        assertEquals("Khu Gốc", repo.getSettings(targetAuth.organizationId).name)
        assertEquals(0, repo.listRooms(targetAuth.organizationId).size)

        val preview = repo.inspectBackupContent(encrypted, "nhpTro1234")
        assertTrue(preview.isEncrypted)
        assertEquals(4, preview.roomCount)

        val restoredCount = repo.importBackupContent(targetAuth.organizationId, encrypted, "nhpTro1234")
        assertEquals(4, restoredCount)
    }

    @Test
    fun userFriendlyError_hidesTechnicalExceptionMessages() {
        val msg = toUserFriendlyError(RuntimeException("SQLITE_CONSTRAINT_UNIQUE code 2067"), "Không thể lưu thông tin.")
        assertEquals("Không thể lưu thông tin.", msg)

        val safeMsg = toUserFriendlyError(BusinessException("Số tiền không hợp lệ"), "Không thể lưu thông tin.")
        assertEquals("Số tiền không hợp lệ", safeMsg)
    }
}
