package com.roomcare.app.core.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "organizations")
data class OrganizationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val billingDay: Int = 1,
    val electricityUnitPrice: Long = 3500,
    val waterBillingMode: String = "per_cubic_meter", // fixed_per_room | per_cubic_meter
    val waterUnitPrice: Long = 15000,
    val bankBin: String = "",
    val bankAccountNo: String = "",
    val bankAccountName: String = "",
    val prorateMode: String = "full_month"
)

@Entity(
    tableName = "users",
    indices = [Index(value = ["phone"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val phone: String,
    val passwordHash: String,
    val fullName: String,
    val role: String, // owner | staff | tenant
    val permissions: String = "", // comma-separated: room,meter,payment,maintenance
    val isActive: Boolean = true
)

@Entity(tableName = "properties")
data class PropertyEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val name: String,
    val address: String = "",
    val buildingCount: Int = 1
)

@Entity(
    tableName = "rooms",
    indices = [Index(value = ["organizationId", "code"], unique = true)]
)
data class RoomEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val propertyId: String = "",
    val floorLabel: String = "Tầng 1",
    val floorNumber: Int = 1,
    val areaSqm: Int = 15,
    val roomTypeLabel: String = "Phòng đơn",
    val code: String,
    val basePrice: Long,
    val status: String, // vacant | occupied | maintenance
    val tenantName: String = "",
    val tenantPhone: String = "",
    val notes: String = ""
)

@Entity(tableName = "contracts")
data class ContractEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val roomCode: String,
    val contractCode: String,
    val tenantName: String,
    val tenantPhone: String,
    val monthlyRent: Long,
    val depositAmount: Long,
    val startDate: String,
    val endDate: String,
    val notes: String = "",
    val status: String = "active" // active | ended
)

@Entity(
    tableName = "meter_readings",
    indices = [Index(value = ["roomId", "billingPeriod"], unique = true)]
)
data class MeterReadingEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val billingPeriod: String, // YYYY-MM
    val electricityOld: Int,
    val electricityNew: Int,
    val waterOld: Int,
    val waterNew: Int,
    val note: String = ""
)

@Entity(
    tableName = "invoices",
    indices = [Index(value = ["roomId", "billingPeriod"], unique = true)]
)
data class InvoiceEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val roomCode: String,
    val tenantName: String = "",
    val billingPeriod: String,
    val rentAmount: Long = 0,
    val electricityUsage: Int = 0,
    val electricityAmount: Long = 0,
    val waterUsage: Int = 0,
    val waterAmount: Long = 0,
    val otherServiceAmount: Long = 0,
    val serviceBreakdown: String = "",
    val totalAmount: Long,
    val paidAmount: Long,
    val status: String, // issued | pending_review | partial | paid
    val qrPayload: String
)

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val invoiceId: String,
    val amount: Long,
    val method: String, // cash | bank_transfer
    val status: String, // pending_review | approved | rejected
    val proofImageUri: String = "",
    val createdAtMillis: Long
)

@Entity(tableName = "maintenance_requests")
data class MaintenanceRequestEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val roomCode: String,
    val title: String,
    val description: String = "",
    val photoUrl: String = "",
    val status: String = "pending", // pending | in_progress | resolved
    val createdAtMillis: Long
)

@Entity(
    tableName = "services",
    indices = [Index(value = ["organizationId", "name"], unique = true)]
)
data class ServiceEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val name: String,
    val pricingMode: String, // per_room | per_person | per_quantity
    val unitPrice: Long,
    val isActive: Boolean = true
)

@Entity(
    tableName = "room_services",
    indices = [Index(value = ["roomId", "serviceId"], unique = true)]
)
data class RoomServiceEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val serviceId: String,
    val quantity: Int = 1
)

@Entity(tableName = "room_members")
data class RoomMemberEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val roomId: String,
    val fullName: String,
    val phone: String = "",
    val idNumber: String = ""
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val title: String,
    val category: String, // repair | utility | other
    val amount: Long,
    val billingPeriod: String, // YYYY-MM
    val note: String = "",
    val createdAtMillis: Long
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val category: String, // system | payment
    val title: String,
    val message: String,
    val timeLabel: String,
    val createdAtMillis: Long
)

@Entity(tableName = "sync_outbox")
data class PendingSyncOpEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val entityType: String, // settings | property | room | meter_reading | service | expense | maintenance
    val operation: String,  // upsert | delete | create
    val payloadJson: String,
    val idempotencyKey: String,
    val attemptCount: Int = 0,
    val lastError: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
