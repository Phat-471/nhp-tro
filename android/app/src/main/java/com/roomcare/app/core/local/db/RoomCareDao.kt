package com.roomcare.app.core.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface RoomCareDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrganization(org: OrganizationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrganization(org: OrganizationEntity)

    @Query("SELECT * FROM organizations WHERE id = :orgId LIMIT 1")
    suspend fun getOrganization(orgId: String): OrganizationEntity?

    @Update
    suspend fun updateOrganization(org: OrganizationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE phone = :phone LIMIT 1")
    suspend fun findUserByPhone(phone: String): UserEntity?

    @Query("SELECT * FROM users WHERE organizationId = :orgId AND role = 'staff' ORDER BY fullName ASC")
    suspend fun listStaff(orgId: String): List<UserEntity>

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("DELETE FROM users WHERE organizationId = :orgId AND id = :userId AND role = 'staff'")
    suspend fun deleteStaff(orgId: String, userId: String)

    @Update
    suspend fun updateProperty(property: PropertyEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProperty(property: PropertyEntity)

    @Query("SELECT * FROM properties WHERE organizationId = :orgId ORDER BY name ASC")
    suspend fun listProperties(orgId: String): List<PropertyEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRoom(room: RoomEntity)

    @Query("SELECT * FROM rooms WHERE organizationId = :orgId AND (:status = '' OR status = :status) ORDER BY code ASC")
    suspend fun listRooms(orgId: String, status: String): List<RoomEntity>

    @Query("SELECT * FROM rooms WHERE organizationId = :orgId AND propertyId = :propertyId ORDER BY code ASC")
    suspend fun listRoomsByProperty(orgId: String, propertyId: String): List<RoomEntity>

    @Query("SELECT * FROM rooms WHERE id = :roomId AND organizationId = :orgId LIMIT 1")
    suspend fun getRoom(orgId: String, roomId: String): RoomEntity?

    @Query("SELECT * FROM rooms WHERE organizationId = :orgId AND tenantPhone = :phone LIMIT 1")
    suspend fun findRoomByTenantPhone(orgId: String, phone: String): RoomEntity?

    @Update
    suspend fun updateRoom(room: RoomEntity)

    @Query("DELETE FROM rooms WHERE id = :roomId AND organizationId = :orgId")
    suspend fun deleteRoom(orgId: String, roomId: String)

    @Update
    suspend fun updateContract(contract: ContractEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertContract(contract: ContractEntity)

    @Query("SELECT * FROM contracts WHERE roomId = :roomId AND organizationId = :orgId ORDER BY startDate DESC LIMIT 1")
    suspend fun getLatestContractForRoom(orgId: String, roomId: String): ContractEntity?

    @Query("SELECT * FROM contracts WHERE organizationId = :orgId ORDER BY startDate DESC")
    suspend fun listContracts(orgId: String): List<ContractEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeterReading(reading: MeterReadingEntity)

    @Query("SELECT * FROM meter_readings WHERE roomId = :roomId AND billingPeriod = :period AND organizationId = :orgId LIMIT 1")
    suspend fun getMeterReading(orgId: String, roomId: String, period: String): MeterReadingEntity?

    @Query("SELECT * FROM meter_readings WHERE roomId = :roomId AND organizationId = :orgId ORDER BY billingPeriod DESC LIMIT 1")
    suspend fun getLatestMeterReading(orgId: String, roomId: String): MeterReadingEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: InvoiceEntity)

    @Query("SELECT * FROM invoices WHERE organizationId = :orgId ORDER BY billingPeriod DESC, roomCode ASC")
    suspend fun listInvoices(orgId: String): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE organizationId = :orgId AND roomId = :roomId AND billingPeriod = :period LIMIT 1")
    suspend fun getInvoiceByRoomAndPeriod(orgId: String, roomId: String, period: String): InvoiceEntity?

    @Query("SELECT * FROM invoices WHERE organizationId = :orgId AND roomId = :roomId ORDER BY billingPeriod DESC")
    suspend fun listInvoicesByRoom(orgId: String, roomId: String): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE id = :invoiceId AND organizationId = :orgId LIMIT 1")
    suspend fun getInvoice(orgId: String, invoiceId: String): InvoiceEntity?

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertService(service: ServiceEntity)

    @Query("SELECT * FROM services WHERE organizationId = :orgId AND isActive = 1 ORDER BY name ASC")
    suspend fun listServices(orgId: String): List<ServiceEntity>

    @Query("DELETE FROM services WHERE id = :serviceId AND organizationId = :orgId")
    suspend fun deleteService(orgId: String, serviceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomService(item: RoomServiceEntity)

    @Query("SELECT * FROM room_services WHERE organizationId = :orgId AND roomId = :roomId")
    suspend fun listRoomServices(orgId: String, roomId: String): List<RoomServiceEntity>

    @Query("DELETE FROM room_services WHERE organizationId = :orgId AND roomId = :roomId AND serviceId = :serviceId")
    suspend fun deleteRoomService(orgId: String, roomId: String, serviceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomMember(member: RoomMemberEntity)

    @Query("SELECT * FROM room_members WHERE organizationId = :orgId AND roomId = :roomId ORDER BY fullName ASC")
    suspend fun listRoomMembers(orgId: String, roomId: String): List<RoomMemberEntity>

    @Query("DELETE FROM room_members WHERE organizationId = :orgId AND id = :memberId")
    suspend fun deleteRoomMember(orgId: String, memberId: String)

    @Query("SELECT * FROM meter_readings WHERE organizationId = :orgId")
    suspend fun listAllMeterReadings(orgId: String): List<MeterReadingEntity>

    @Query("SELECT * FROM payments WHERE organizationId = :orgId ORDER BY createdAtMillis DESC")
    suspend fun listAllPayments(orgId: String): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE organizationId = :orgId AND invoiceId = :invoiceId ORDER BY createdAtMillis DESC")
    suspend fun listPaymentsForInvoice(orgId: String, invoiceId: String): List<PaymentEntity>

    @Query("SELECT * FROM room_services WHERE organizationId = :orgId")
    suspend fun listAllRoomServices(orgId: String): List<RoomServiceEntity>

    @Query("SELECT * FROM room_members WHERE organizationId = :orgId")
    suspend fun listAllRoomMembers(orgId: String): List<RoomMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProperty(property: PropertyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoom(room: RoomEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContract(contract: ContractEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(invoice: InvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM expenses WHERE organizationId = :orgId AND (:period = '' OR billingPeriod = :period) ORDER BY createdAtMillis DESC")
    suspend fun listExpenses(orgId: String, period: String): List<ExpenseEntity>

    @Query("DELETE FROM expenses WHERE organizationId = :orgId AND id = :expenseId")
    suspend fun deleteExpense(orgId: String, expenseId: String)

    @Query("DELETE FROM properties WHERE organizationId = :orgId AND id = :propertyId")
    suspend fun deleteProperty(orgId: String, propertyId: String)

    @Query("SELECT * FROM payments WHERE organizationId = :orgId AND status = 'pending_review' ORDER BY createdAtMillis DESC")
    suspend fun listPendingPayments(orgId: String): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE organizationId = :orgId AND id = :paymentId LIMIT 1")
    suspend fun getPayment(orgId: String, paymentId: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaintenanceRequest(req: MaintenanceRequestEntity)

    @Query("SELECT * FROM maintenance_requests WHERE organizationId = :orgId AND (:roomId = '' OR roomId = :roomId) ORDER BY createdAtMillis DESC")
    suspend fun listMaintenanceRequests(orgId: String, roomId: String): List<MaintenanceRequestEntity>

    @Query("UPDATE maintenance_requests SET status = :status WHERE organizationId = :orgId AND id = :reqId")
    suspend fun updateMaintenanceStatus(orgId: String, reqId: String, status: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("SELECT * FROM notifications WHERE organizationId = :orgId AND (:category = '' OR category = :category) ORDER BY createdAtMillis DESC")
    suspend fun listNotifications(orgId: String, category: String): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSyncOp(op: PendingSyncOpEntity)

    @Query("SELECT * FROM sync_outbox WHERE organizationId = :orgId ORDER BY createdAtMillis ASC")
    suspend fun listSyncOps(orgId: String): List<PendingSyncOpEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE organizationId = :orgId")
    suspend fun countSyncOps(orgId: String): Int

    @Update
    suspend fun updateSyncOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM sync_outbox WHERE id = :opId AND organizationId = :orgId")
    suspend fun deleteSyncOp(orgId: String, opId: String)
}
