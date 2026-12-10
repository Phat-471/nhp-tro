package com.roomcare.app

import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.OrganizationEntity
import com.roomcare.app.core.local.db.RoomCareDatabase
import com.roomcare.app.core.ui.BadgeTone
import com.roomcare.app.core.ui.EmptyStateView
import com.roomcare.app.core.ui.ErrorStateView
import com.roomcare.app.core.ui.NavyTopBar
import com.roomcare.app.core.ui.StatusBadge
import com.roomcare.app.feature.home.OwnerHomeScreen
import com.roomcare.app.ui.theme.RoomCareTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccessibilityAndNavigationUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: RoomCareDatabase

    @Before
    fun setUp() {
        composeRule.activityRule.scenario.onActivity { activity ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                activity.setShowWhenLocked(true)
                activity.setTurnScreenOn(true)
            }
        }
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
    fun topBarEmptyErrorAndBadge_exposeAccessibleLabelsAndActions() {
        var backClicked = false
        var retryClicked = false

        composeRule.setContent {
            RoomCareTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    NavyTopBar(title = "Chi tiết", onBack = { backClicked = true })
                    StatusBadge(text = "Đã thanh toán", tone = BadgeTone.SUCCESS)
                    ErrorStateView(
                        message = "Không thể tải dữ liệu",
                        modifier = Modifier.weight(1f),
                        onRetry = { retryClicked = true }
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Quay lại").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Đã thanh toán").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").assertIsDisplayed().performClick()

        assertTrue(backClicked)
        assertTrue(retryClicked)
    }

    @Test
    fun emptyStateView_displaysAndFiresAction() {
        var actionFired = false
        composeRule.setContent {
            RoomCareTheme {
                EmptyStateView(
                    icon = Icons.Filled.Build,
                    title = "Chưa có yêu cầu",
                    subtitle = "Danh sách trống",
                    actionLabel = "Tạo mới",
                    onAction = { actionFired = true }
                )
            }
        }

        composeRule.onNodeWithText("Chưa có yêu cầu").assertIsDisplayed()
        composeRule.onNodeWithText("Tạo mới").performClick()
        assertTrue(actionFired)
    }

    @Test
    fun ownerHomeScreen_showsOwnerQuickActionsAndNotificationAccessibility() = runBlocking {
        db.dao().insertOrganization(OrganizationEntity(id = "org1", name = "Nhà trọ A"))
        val repo = LocalRoomCareRepository(db.dao())
        var maintenanceOpened = false
        var staffOpened = false
        var notificationsOpened = false

        composeRule.setContent {
            RoomCareTheme {
                OwnerHomeScreen(
                    repo = repo,
                    session = UserSession(accessToken = "tok", organizationId = "org1", fullName = "Tuấn", role = "owner"),
                    onOpenNotifications = { notificationsOpened = true },
                    onOpenRooms = {},
                    onQuickAddRoom = {},
                    onQuickCreateInvoice = {},
                    onQuickMeterReading = {},
                    onOpenInvoices = {},
                    onOpenExpenses = {},
                    onOpenMaintenance = { maintenanceOpened = true },
                    onOpenStaff = { staffOpened = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Thông báo").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Sửa chữa").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Nhân viên").assertIsDisplayed().performClick()

        assertTrue(notificationsOpened)
        assertTrue(maintenanceOpened)
        assertTrue(staffOpened)
    }
}
