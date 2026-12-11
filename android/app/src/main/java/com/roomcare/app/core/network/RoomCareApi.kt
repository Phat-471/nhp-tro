package com.roomcare.app.core.network

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.roomcare.app.core.ui.BusinessException
import okhttp3.Interceptor
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

data class LoginRequest(
    val phone: String,
    val password: String,
    @SerializedName("device_name") val deviceName: String = ""
)

data class RegisterOwnerRequest(
    @SerializedName("organization_name") val organizationName: String,
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val password: String,
    @SerializedName("device_name") val deviceName: String = ""
)

data class AuthResponse(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("organization_id") val organizationId: String,
    val role: String,
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val permissions: List<String>? = emptyList()
)

data class MeResponse(
    @SerializedName("user_id") val userId: String,
    @SerializedName("organization_id") val organizationId: String,
    val role: String
)

data class StaffDto(
    @SerializedName("user_id") val userId: String,
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val permissions: List<String> = emptyList(),
    @SerializedName("is_active") val isActive: Boolean = true
)

data class StaffListResponse(
    val items: List<StaffDto> = emptyList()
)

data class CreateStaffRequest(
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val password: String,
    val permissions: List<String>
)

data class UpdateStaffPermissionsRequest(
    val permissions: List<String>,
    @SerializedName("is_active") val isActive: Boolean
)

data class PropertyDto(
    val id: String,
    val name: String,
    val address: String
)

data class PropertyListResponse(
    val items: List<PropertyDto> = emptyList()
)

data class CreatePropertyRequest(
    val name: String,
    val address: String
)

data class RoomDto(
    val id: String,
    @SerializedName("property_id") val propertyId: String,
    val code: String,
    @SerializedName("base_price") val basePrice: Long,
    val status: String,
    val notes: String = ""
)

data class RoomListResponse(
    val items: List<RoomDto> = emptyList()
)

data class CreateRoomRequest(
    @SerializedName("property_id") val propertyId: String,
    val code: String,
    @SerializedName("base_price") val basePrice: Long,
    val notes: String = ""
)

data class UpdateRoomRequest(
    val code: String,
    @SerializedName("base_price") val basePrice: Long,
    val status: String,
    val notes: String = ""
)

data class OrgSettingsDto(
    @SerializedName("organization_id") val organizationId: String = "",
    val name: String,
    @SerializedName("billing_day") val billingDay: Int,
    @SerializedName("electricity_unit_price") val electricityUnitPrice: Long,
    @SerializedName("water_billing_mode") val waterBillingMode: String,
    @SerializedName("water_unit_price") val waterUnitPrice: Long,
    @SerializedName("bank_bin") val bankBin: String,
    @SerializedName("bank_account_no") val bankAccountNo: String,
    @SerializedName("bank_account_name") val bankAccountName: String
)

data class UpdateOrgSettingsRequest(
    val name: String,
    @SerializedName("billing_day") val billingDay: Int,
    @SerializedName("electricity_unit_price") val electricityUnitPrice: Long,
    @SerializedName("water_billing_mode") val waterBillingMode: String,
    @SerializedName("water_unit_price") val waterUnitPrice: Long,
    @SerializedName("bank_bin") val bankBin: String,
    @SerializedName("bank_account_no") val bankAccountNo: String,
    @SerializedName("bank_account_name") val bankAccountName: String
) {
    companion object {
        fun fromDto(dto: OrgSettingsDto) = UpdateOrgSettingsRequest(
            name = dto.name,
            billingDay = dto.billingDay,
            electricityUnitPrice = dto.electricityUnitPrice,
            waterBillingMode = dto.waterBillingMode,
            waterUnitPrice = dto.waterUnitPrice,
            bankBin = dto.bankBin,
            bankAccountNo = dto.bankAccountNo,
            bankAccountName = dto.bankAccountName
        )
    }
}

data class ServiceDto(
    val id: String,
    val name: String,
    @SerializedName("pricing_mode") val pricingMode: String,
    @SerializedName("unit_price") val unitPrice: Long
)

data class ServiceListResponse(
    val items: List<ServiceDto> = emptyList()
)

data class CreateServiceRequest(
    val name: String,
    @SerializedName("pricing_mode") val pricingMode: String,
    @SerializedName("unit_price") val unitPrice: Long
)

data class MeterReadingRequest(
    @SerializedName("room_id") val roomId: String,
    @SerializedName("billing_period") val billingPeriod: String,
    @SerializedName("electricity_old") val electricityOld: Int,
    @SerializedName("electricity_new") val electricityNew: Int,
    @SerializedName("water_old") val waterOld: Int,
    @SerializedName("water_new") val waterNew: Int
)

data class CreateInvoiceRequest(
    @SerializedName("contract_id") val contractId: String,
    @SerializedName("billing_period") val billingPeriod: String,
    @SerializedName("idempotency_key") val idempotencyKey: String
)

data class InvoiceDto(
    val id: String,
    @SerializedName("contract_id") val contractId: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("room_code") val roomCode: String,
    @SerializedName("billing_period") val billingPeriod: String,
    @SerializedName("total_amount") val totalAmount: Long,
    @SerializedName("paid_amount") val paidAmount: Long,
    val status: String,
    @SerializedName("qr_payload") val qrPayload: String
)

data class InvoiceListResponse(
    val items: List<InvoiceDto> = emptyList()
)

data class PaymentRequest(
    @SerializedName("invoice_id") val invoiceId: String,
    val amount: Long,
    val method: String,
    @SerializedName("proof_image_url") val proofImageUrl: String = "",
    val note: String = "",
    @SerializedName("idempotency_key") val idempotencyKey: String
)

data class PaymentResponse(
    val id: String,
    val status: String
)

data class ApproveRejectResponse(
    val id: String,
    val status: String,
    @SerializedName("invoice_status") val invoiceStatus: String = ""
)

data class ExpenseDto(
    val id: String,
    val title: String,
    val category: String,
    val amount: Long,
    @SerializedName("billing_period") val billingPeriod: String,
    val note: String = ""
)

data class ExpenseListResponse(
    val items: List<ExpenseDto> = emptyList()
)

data class CreateExpenseRequest(
    val title: String,
    val category: String,
    val amount: Long,
    @SerializedName("billing_period") val billingPeriod: String,
    val note: String = ""
)

data class MaintenanceDto(
    val id: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("room_code") val roomCode: String,
    val title: String,
    val description: String = "",
    @SerializedName("photo_url") val photoUrl: String = "",
    val status: String
)

data class MaintenanceListResponse(
    val items: List<MaintenanceDto> = emptyList()
)

data class CreateMaintenanceRequest(
    @SerializedName("room_id") val roomId: String,
    val title: String,
    val description: String = "",
    @SerializedName("photo_url") val photoUrl: String = ""
)

data class ImageUploadResponse(
    val filename: String = "",
    val path: String = "",
    val url: String = "",
    @SerializedName("size_bytes") val sizeBytes: Long = 0
)

data class AdjustInvoiceRequest(
    @SerializedName("delta_amount") val deltaAmount: Long,
    val reason: String
)

data class AdjustInvoiceResponse(
    @SerializedName("invoice_id") val invoiceId: String,
    @SerializedName("total_amount") val totalAmount: Long,
    @SerializedName("paid_amount") val paidAmount: Long,
    val status: String
)

data class UpdateMaintenanceStatusRequest(
    val status: String
)

data class TenantDto(
    val id: String,
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    @SerializedName("id_number") val idNumber: String = "",
    val notes: String = ""
)

data class TenantListResponse(
    val items: List<TenantDto> = emptyList()
)

data class CreateTenantRequest(
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    @SerializedName("id_number") val idNumber: String = "",
    val notes: String = ""
)

data class CreateContractRequest(
    @SerializedName("room_id") val roomId: String,
    @SerializedName("tenant_id") val tenantId: String,
    @SerializedName("monthly_rent") val monthlyRent: Long,
    @SerializedName("deposit_amount") val depositAmount: Long,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date") val endDate: String? = null
)

data class ContractDto(
    val id: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("tenant_id") val tenantId: String,
    @SerializedName("monthly_rent") val monthlyRent: Long,
    @SerializedName("deposit_amount") val depositAmount: Long,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date") val endDate: String? = null,
    val status: String
)

data class RoomMemberDto(
    val id: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("full_name") val fullName: String,
    val phone: String = "",
    @SerializedName("id_number") val idNumber: String = ""
)

data class RoomMemberListResponse(
    val items: List<RoomMemberDto> = emptyList()
)

data class CreateRoomMemberRequest(
    @SerializedName("full_name") val fullName: String,
    val phone: String = "",
    @SerializedName("id_number") val idNumber: String = ""
)

data class CheckoutRoomRequest(
    @SerializedName("extra_damage_fee") val extraDamageFee: Long
)

data class CheckoutRoomResponse(
    @SerializedName("room_id") val roomId: String,
    @SerializedName("deposit_held") val depositHeld: Long,
    @SerializedName("unpaid_debt") val unpaidDebt: Long,
    @SerializedName("extra_damage_fee") val extraDamageFee: Long,
    @SerializedName("net_refund") val netRefund: Long
)

data class AppVersionResponse(
    @SerializedName("update_available") val updateAvailable: Boolean = false,
    @SerializedName("latest_version_code") val latestVersionCode: Int = 0,
    @SerializedName("latest_version_name") val latestVersionName: String = "",
    @SerializedName("download_url") val downloadUrl: String = "",
    val sha256: String = "",
    @SerializedName("release_notes") val releaseNotes: String = "",
    @SerializedName("is_mandatory") val isMandatory: Boolean = false
)

data class TelemetryRequest(
    @SerializedName("install_id") val installId: String,
    @SerializedName("device_id") val deviceId: String = "",
    @SerializedName("event_type") val eventType: String,
    @SerializedName("app_version_code") val appVersionCode: Int,
    @SerializedName("app_version_name") val appVersionName: String,
    @SerializedName("device_model") val deviceModel: String = "",
    @SerializedName("os_version") val osVersion: String = "",
    val locale: String = "vi-VN",
    @SerializedName("network_type") val networkType: String = "",
    @SerializedName("screen_resolution") val screenResolution: String = "",
    @SerializedName("total_ram_mb") val totalRamMb: Int = 0,
    @SerializedName("available_ram_mb") val availableRamMb: Int = 0,
    @SerializedName("free_storage_mb") val freeStorageMb: Int = 0,
    @SerializedName("cpu_abi") val cpuAbi: String = "",
    val hardware: String = "",
    @SerializedName("android_sdk") val androidSdk: Int = 0,
    @SerializedName("security_patch") val securityPatch: String = "",
    @SerializedName("battery_level") val batteryLevel: Int = -1,
    @SerializedName("is_charging") val isCharging: Boolean = false,
    @SerializedName("app_build_type") val appBuildType: String = "",
    val timezone: String = "",
    val detail: String = ""
)

data class BootstrapContractDto(
    val id: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("tenant_id") val tenantId: String = "",
    @SerializedName("tenant_name") val tenantName: String = "",
    @SerializedName("tenant_phone") val tenantPhone: String = "",
    @SerializedName("tenant_id_number") val tenantIdNumber: String = "",
    @SerializedName("monthly_rent") val monthlyRent: Long = 0L,
    @SerializedName("deposit_amount") val depositAmount: Long = 0L,
    @SerializedName("start_date") val startDate: String = "",
    @SerializedName("end_date") val endDate: String = "",
    val status: String = "active"
)

data class BootstrapMeterReadingDto(
    val id: String,
    @SerializedName("room_id") val roomId: String,
    @SerializedName("billing_period") val billingPeriod: String,
    @SerializedName("electricity_old") val electricityOld: Int,
    @SerializedName("electricity_new") val electricityNew: Int,
    @SerializedName("water_old") val waterOld: Int,
    @SerializedName("water_new") val waterNew: Int
)

data class SyncBootstrapResponse(
    val settings: OrgSettingsDto? = null,
    val properties: List<PropertyDto>? = emptyList(),
    val rooms: List<RoomDto>? = emptyList(),
    val contracts: List<BootstrapContractDto>? = emptyList(),
    @SerializedName("room_members") val roomMembers: List<RoomMemberDto>? = emptyList(),
    val staff: List<StaffDto>? = emptyList(),
    val services: List<ServiceDto>? = emptyList(),
    @SerializedName("meter_readings") val meterReadings: List<BootstrapMeterReadingDto>? = emptyList(),
    val invoices: List<InvoiceDto>? = emptyList(),
    val expenses: List<ExpenseDto>? = emptyList(),
    @SerializedName("maintenance_requests") val maintenanceRequests: List<MaintenanceDto>? = emptyList()
)

data class ApiErrorDetail(
    val code: String = "",
    val message: String = ""
)

data class ApiErrorEnvelope(
    val error: ApiErrorDetail? = null
)

class ApiHttpException(
    val statusCode: Int,
    val errorCode: String,
    message: String
) : BusinessException(message)

object ApiErrorParser {
    private val gson = Gson()

    fun parse(error: Throwable, networkFallback: String = "Không thể kết nối máy chủ. Vui lòng kiểm tra mạng và thử lại."): Throwable {
        if (error is BusinessException) return error
        if (error is IOException) {
            return BusinessException(networkFallback)
        }
        if (error is HttpException) {
            val code = error.code()
            val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull().orEmpty()
            val parsed = runCatching { gson.fromJson(body, ApiErrorEnvelope::class.java) }.getOrNull()
            val serverMessage = parsed?.error?.message?.takeIf { it.isNotBlank() }
            val serverCode = parsed?.error?.code.orEmpty()
            val message = when {
                code == 401 -> serverMessage ?: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
                code == 403 -> serverMessage ?: "Bạn không có quyền thực hiện thao tác này."
                serverMessage != null -> serverMessage
                else -> "Máy chủ trả về lỗi (HTTP $code). Vui lòng thử lại."
            }
            return ApiHttpException(statusCode = code, errorCode = serverCode, message = message)
        }
        return error
    }
}

interface RoomCareApi {
    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/v1/auth/register-owner")
    suspend fun registerOwner(@Body request: RegisterOwnerRequest): AuthResponse

    @GET("api/v1/me")
    suspend fun me(): MeResponse

    @GET("api/v1/organization/settings")
    suspend fun getSettings(
        @Header("Authorization") bearerToken: String? = null
    ): OrgSettingsDto

    @PUT("api/v1/organization/settings")
    suspend fun updateSettings(
        @Header("Authorization") bearerToken: String? = null,
        @Body request: UpdateOrgSettingsRequest
    ): OrgSettingsDto

    @GET("api/v1/staff")
    suspend fun listStaff(): StaffListResponse

    @POST("api/v1/staff")
    suspend fun createStaff(@Body request: CreateStaffRequest): StaffDto

    @PUT("api/v1/staff/{id}/permissions")
    suspend fun updateStaffPermissions(
        @Path("id") staffId: String,
        @Body request: UpdateStaffPermissionsRequest
    ): StaffDto

    @DELETE("api/v1/staff/{id}")
    suspend fun deleteStaff(@Path("id") staffId: String): Map<String, String>

    @GET("api/v1/properties")
    suspend fun listProperties(): PropertyListResponse

    @POST("api/v1/properties")
    suspend fun createProperty(@Body request: CreatePropertyRequest): PropertyDto

    @PUT("api/v1/properties/{id}")
    suspend fun updateProperty(@Path("id") propertyId: String, @Body request: CreatePropertyRequest): PropertyDto

    @DELETE("api/v1/properties/{id}")
    suspend fun deleteProperty(@Path("id") propertyId: String): Map<String, String>

    @GET("api/v1/rooms")
    suspend fun listRooms(
        @Header("Authorization") bearerToken: String? = null,
        @Query("status") status: String? = null
    ): RoomListResponse

    @POST("api/v1/rooms")
    suspend fun createRoom(@Body request: CreateRoomRequest): RoomDto

    @PUT("api/v1/rooms/{id}")
    suspend fun updateRoom(@Path("id") roomId: String, @Body request: UpdateRoomRequest): RoomDto

    @DELETE("api/v1/rooms/{id}")
    suspend fun deleteRoom(@Path("id") roomId: String): Map<String, String>

    @GET("api/v1/rooms/{id}/members")
    suspend fun listRoomMembers(@Path("id") roomId: String): RoomMemberListResponse

    @POST("api/v1/rooms/{id}/members")
    suspend fun addRoomMember(@Path("id") roomId: String, @Body request: CreateRoomMemberRequest): RoomMemberDto

    @DELETE("api/v1/rooms/{id}/members/{memberId}")
    suspend fun deleteRoomMember(@Path("id") roomId: String, @Path("memberId") memberId: String): Map<String, String>

    @POST("api/v1/rooms/{id}/checkout")
    suspend fun checkoutRoom(@Path("id") roomId: String, @Body request: CheckoutRoomRequest): CheckoutRoomResponse

    @GET("api/v1/tenants")
    suspend fun listTenants(): TenantListResponse

    @POST("api/v1/tenants")
    suspend fun createTenant(@Body request: CreateTenantRequest): TenantDto

    @POST("api/v1/contracts")
    suspend fun createContract(@Body request: CreateContractRequest): ContractDto

    @GET("api/v1/services")
    suspend fun listServices(): ServiceListResponse

    @POST("api/v1/services")
    suspend fun createService(@Body request: CreateServiceRequest): ServiceDto

    @POST("api/v1/meter-readings")
    suspend fun recordMeterReading(
        @Header("Authorization") bearerToken: String? = null,
        @Body request: MeterReadingRequest
    ): Map<String, String>

    @GET("api/v1/invoices")
    suspend fun listInvoices(
        @Header("Authorization") bearerToken: String? = null,
        @Query("billing_period") billingPeriod: String? = null,
        @Query("status") status: String? = null
    ): InvoiceListResponse

    @POST("api/v1/invoices")
    suspend fun createInvoice(@Body request: CreateInvoiceRequest): InvoiceDto

    @POST("api/v1/invoices/{id}/adjust")
    suspend fun adjustInvoice(
        @Path("id") invoiceId: String,
        @Body request: AdjustInvoiceRequest
    ): AdjustInvoiceResponse

    @Multipart
    @POST("api/v1/uploads/image")
    suspend fun uploadImage(@Part image: MultipartBody.Part): ImageUploadResponse

    @POST("api/v1/payments")
    suspend fun createPayment(
        @Header("Authorization") bearerToken: String? = null,
        @Body request: PaymentRequest
    ): PaymentResponse

    @POST("api/v1/payments/{id}/approve")
    suspend fun approvePayment(@Path("id") paymentId: String): ApproveRejectResponse

    @POST("api/v1/payments/{id}/reject")
    suspend fun rejectPayment(@Path("id") paymentId: String): ApproveRejectResponse

    @GET("api/v1/expenses")
    suspend fun listExpenses(@Query("billing_period") billingPeriod: String? = null): ExpenseListResponse

    @POST("api/v1/expenses")
    suspend fun createExpense(@Body request: CreateExpenseRequest): ExpenseDto

    @DELETE("api/v1/expenses/{id}")
    suspend fun deleteExpense(@Path("id") expenseId: String): Map<String, String>

    @GET("api/v1/maintenance-requests")
    suspend fun listMaintenanceRequests(): MaintenanceListResponse

    @POST("api/v1/maintenance-requests")
    suspend fun createMaintenanceRequest(@Body request: CreateMaintenanceRequest): MaintenanceDto

    @PATCH("api/v1/maintenance-requests/{id}")
    suspend fun updateMaintenanceStatus(
        @Path("id") requestId: String,
        @Body request: UpdateMaintenanceStatusRequest
    ): MaintenanceDto

    @GET("api/v1/sync/bootstrap")
    suspend fun syncBootstrap(): SyncBootstrapResponse

    @GET("api/v1/app/version")
    suspend fun checkAppVersion(@Query("current_code") currentCode: Int): AppVersionResponse

    @POST("api/v1/app/telemetry")
    suspend fun recordTelemetry(@Body request: TelemetryRequest): Map<String, String>
}

object ApiClient {
    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun isHttpsUrl(url: String): Boolean {
        return url.trim().lowercase().startsWith("https://")
    }

    fun create(
        baseUrl: String,
        tokenProvider: () -> String = { "" },
        onUnauthorized: () -> Unit = {},
        customClient: OkHttpClient? = null
    ): RoomCareApi {
        val normalized = normalizeBaseUrl(baseUrl)
        val client = customClient ?: OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(Interceptor { chain ->
                val original = chain.request()
                val existingAuth = original.header("Authorization").orEmpty()
                val token = tokenProvider().trim()
                val req = if (existingAuth.isBlank() && token.isNotBlank() && !token.startsWith("local-")) {
                    original.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else if (existingAuth.isBlank()) {
                    original
                } else {
                    original
                }
                val response = chain.proceed(req)
                if (response.code == 401 && token.isNotBlank() && !token.startsWith("local-")) {
                    onUnauthorized()
                }
                response
            })
            .build()

        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RoomCareApi::class.java)
    }
}
