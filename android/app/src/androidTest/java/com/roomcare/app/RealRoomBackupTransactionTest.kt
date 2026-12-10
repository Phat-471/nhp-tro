package com.roomcare.app

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.Gson
import com.roomcare.app.core.local.BackupPayload
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.db.OrganizationEntity
import com.roomcare.app.core.local.db.PropertyEntity
import com.roomcare.app.core.local.db.RoomCareDao
import com.roomcare.app.core.local.db.RoomCareDatabase
import com.roomcare.app.core.local.db.RoomEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RealRoomBackupTransactionTest {

    private lateinit var db: RoomCareDatabase

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, RoomCareDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun restoreFailureMidTransaction_rollsBackRealRoomDatabaseCleanly() = runBlocking {
        val realDao = db.dao()
        val seedRepo = LocalRoomCareRepository(realDao, { block -> db.withTransaction { block() } })
        val owner = seedRepo.registerOwner("Nhà Trọ Gốc", "Chủ Trọ", "0901112233", "secret123")
        val propId = seedRepo.listProperties(owner.organizationId).first().id
        seedRepo.createRoom(owner.organizationId, propId, "P101", 1, 18, "Phòng đơn", 3500000L, 0L, "vacant", "", "")

        // Wrap realDao so it fails mid-restore AFTER updateOrganization & upsertProperty have written
        val failingMidRestoreDao = object : RoomCareDao by realDao {
            override suspend fun upsertRoom(room: RoomEntity) {
                throw IllegalStateException("Simulated I/O failure during restore")
            }
        }
        val failingRepo = LocalRoomCareRepository(failingMidRestoreDao, { block -> db.withTransaction { block() } })

        val badBackupPayload = BackupPayload(
            organization = OrganizationEntity(id = owner.organizationId, name = "Nhà Trọ Bị Ghi Đè"),
            properties = listOf(PropertyEntity(id = "prop-new", organizationId = owner.organizationId, name = "Khu Mới")),
            rooms = listOf(RoomEntity(id = "room-new", organizationId = owner.organizationId, propertyId = "prop-new", code = "P999", basePrice = 5000000L, status = "vacant")),
            contracts = emptyList(),
            services = emptyList(),
            roomServices = emptyList(),
            roomMembers = emptyList(),
            meterReadings = emptyList(),
            invoices = emptyList(),
            payments = emptyList()
        )

        try {
            failingRepo.importBackupContent(owner.organizationId, Gson().toJson(badBackupPayload))
            fail("Expected simulated mid-restore failure")
        } catch (_: IllegalStateException) {
            // Expected rollback
        }

        // Verify SQLite transaction rolled back organization, property, and room completely
        assertEquals("Nhà Trọ Gốc", realDao.getOrganization(owner.organizationId)?.name)
        assertEquals(1, realDao.listProperties(owner.organizationId).size)
        val rooms = realDao.listRooms(owner.organizationId, "")
        assertEquals(1, rooms.size)
        assertEquals("P101", rooms.first().code)
    }
}
