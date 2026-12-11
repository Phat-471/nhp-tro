package com.roomcare.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.room.withTransaction
import com.roomcare.app.core.local.LocalRoomCareRepository
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.local.UserSession
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.local.db.RoomCareDatabase
import com.roomcare.app.core.network.AppUpdateManager
import com.roomcare.app.core.network.AppVersionResponse
import com.roomcare.app.core.ui.AppUpdateDialog
import com.roomcare.app.core.ui.BiometricHelper
import com.roomcare.app.core.worker.AppUpdateWorker
import com.roomcare.app.core.worker.BillingReminderWorker
import com.roomcare.app.core.worker.SyncOutboxWorker
import com.roomcare.app.feature.auth.LoginScreen
import com.roomcare.app.feature.billing.CreateInvoiceScreen
import com.roomcare.app.feature.billing.InvoiceListScreen
import com.roomcare.app.feature.billing.MeterReadingScreen
import com.roomcare.app.feature.billing.PaymentScreen
import com.roomcare.app.feature.expense.ExpenseScreen
import com.roomcare.app.feature.home.OwnerHomeScreen
import com.roomcare.app.feature.operations.MaintenanceRequestsScreen
import com.roomcare.app.feature.operations.StaffManagementScreen
import com.roomcare.app.feature.property.ContractDetailScreen
import com.roomcare.app.feature.property.EditRoomScreen
import com.roomcare.app.feature.property.ManagePropertiesAndRoomsScreen
import com.roomcare.app.feature.property.RoomDetailScreen
import com.roomcare.app.feature.settings.SettingsScreen
import com.roomcare.app.feature.tenant.NotificationsScreen
import com.roomcare.app.feature.tenant.TenantHomeScreen
import com.roomcare.app.ui.theme.RoomCareColors
import com.roomcare.app.ui.theme.RoomCareTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private sealed class AppRoute {
    data object Home : AppRoute()
    data object Rooms : AppRoute()
    data object Invoices : AppRoute()
    data object Notifications : AppRoute()
    data object Settings : AppRoute()
    data class RoomDetail(val roomId: String) : AppRoute()
    data class EditRoom(val roomId: String?) : AppRoute()
    data class ContractDetail(val roomId: String) : AppRoute()
    data class MeterReading(val roomId: String? = null) : AppRoute()
    data class CreateInvoice(val roomId: String? = null) : AppRoute()
    data class Payment(val invoice: InvoiceEntity) : AppRoute()
    data object Expenses : AppRoute()
    data object StaffManagement : AppRoute()
    data object MaintenanceRequests : AppRoute()
}

class MainActivity : FragmentActivity() {

    private val updateCheckTick = androidx.compose.runtime.mutableIntStateOf(0)
    private var lastAutoUpdateCheckMs: Long = 0L

    override fun onResume() {
        super.onResume()
        val now = System.currentTimeMillis()
        if (lastAutoUpdateCheckMs > 0L && now - lastAutoUpdateCheckMs >= 60_000L) {
            lastAutoUpdateCheckMs = now
            updateCheckTick.intValue += 1
        } else if (lastAutoUpdateCheckMs == 0L) {
            lastAutoUpdateCheckMs = now
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AppUpdateWorker.EXTRA_OPEN_UPDATE_CHECK, false)) {
            lastAutoUpdateCheckMs = System.currentTimeMillis()
            updateCheckTick.intValue += 1
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit, onError: (String) -> Unit) {
        BiometricHelper.authenticate(
            activity = this,
            title = getString(R.string.biometric_prompt_title),
            subtitle = getString(R.string.biometric_prompt_subtitle),
            onSuccess = onSuccess,
            onError = onError
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        BillingReminderWorker.scheduleDaily(applicationContext)
        AppUpdateWorker.schedulePeriodic(applicationContext)
        val sessionStore = SessionStore(applicationContext)
        val db = RoomCareDatabase.getInstance(applicationContext)
        val currentSessionRef = AtomicReference(UserSession())
        val appScope = CoroutineScope(Dispatchers.IO)
        val repo = LocalRoomCareRepository(
            dao = db.dao(),
            runInTransaction = { block -> db.withTransaction { block() } },
            sessionProvider = { currentSessionRef.get() },
            enableRemoteNetwork = true,
            enforceRemoteCriticalOps = BuildConfig.REQUIRE_REMOTE_SYNC,
            enforceHttps = BuildConfig.ENFORCE_HTTPS,
            onSessionUnauthorized = { appScope.launch { sessionStore.clear() } },
            onOutboxEnqueued = { SyncOutboxWorker.enqueueWhenOnline(applicationContext) }
        )

        setContent {
            RoomCareTheme {
                val loadedSession by sessionStore.sessionFlow.collectAsState(initial = null)
                if (loadedSession == null) {
                    Box(modifier = Modifier.fillMaxSize().background(RoomCareColors.Background))
                    return@RoomCareTheme
                }
                val session = loadedSession!!
                currentSessionRef.set(session)
                val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Home) }
                var isUnlocked by remember { mutableStateOf(false) }
                var wasLoggedIn by remember { mutableStateOf(session.isLoggedIn) }
                var biometricError by remember { mutableStateOf<String?>(null) }
                var pendingUpdate by remember { mutableStateOf<AppVersionResponse?>(null) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    val initialSession = sessionStore.sessionFlow.first()
                    val installId = sessionStore.getOrCreateInstallId()
                    if (sessionStore.consumeFirstInstallFlag()) {
                        AppUpdateManager.sendAnonymousTelemetry(
                            serverUrl = initialSession.serverUrl,
                            installId = installId,
                            eventType = "install",
                            context = applicationContext
                        )
                    }
                    AppUpdateManager.sendAnonymousTelemetry(
                        serverUrl = initialSession.serverUrl,
                        installId = installId,
                        eventType = "app_open",
                        context = applicationContext
                    )
                }

                LaunchedEffect(updateCheckTick.intValue) {
                    val initialSession = sessionStore.sessionFlow.first()
                    val latest = runCatching { AppUpdateManager.checkForUpdate(initialSession.serverUrl) }.getOrNull()
                    if (latest != null && latest.updateAvailable) {
                        pendingUpdate = latest
                    }
                }

                LaunchedEffect(session.organizationId, session.isLoggedIn, session.accessToken, session.biometricEnabled) {
                    if (session.isLoggedIn && BuildConfig.REQUIRE_REMOTE_SYNC && !session.isRemoteSession) {
                        sessionStore.clear()
                        backStack.clear()
                        backStack.add(AppRoute.Home)
                        wasLoggedIn = false
                        isUnlocked = false
                        return@LaunchedEffect
                    }
                    if (session.isLoggedIn && !session.isRemoteSession && !repo.isOrganizationExists(session.organizationId)) {
                        sessionStore.clear()
                        backStack.clear()
                        backStack.add(AppRoute.Home)
                        wasLoggedIn = false
                        isUnlocked = false
                        return@LaunchedEffect
                    }
                    if (session.isLoggedIn && session.isRemoteSession) {
                        runCatching { repo.syncNow() }
                        SyncOutboxWorker.enqueueWhenOnline(applicationContext)
                    }
                    val justSignedIn = !wasLoggedIn && session.isLoggedIn
                    wasLoggedIn = session.isLoggedIn
                    if (!session.isLoggedIn) {
                        isUnlocked = false
                    } else if (!session.biometricEnabled || justSignedIn) {
                        isUnlocked = true
                    } else if (!isUnlocked) {
                        promptBiometric(
                            onSuccess = { isUnlocked = true; biometricError = null },
                            onError = { msg -> biometricError = msg }
                        )
                    }
                }

                fun navigateTo(next: AppRoute) {
                    if (backStack.lastOrNull() != next) {
                        backStack.add(next)
                    }
                }

                fun switchTab(tab: AppRoute) {
                    backStack.clear()
                    backStack.add(AppRoute.Home)
                    if (tab != AppRoute.Home) {
                        backStack.add(tab)
                    }
                }

                fun popBack() {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                }

                if (!session.isLoggedIn) {
                    LoginScreen(repo = repo, sessionStore = sessionStore)
                } else if (session.biometricEnabled && !isUnlocked) {
                    Scaffold(containerColor = RoomCareColors.Background) { padding ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            com.roomcare.app.core.ui.NhpAccentCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = RoomCareColors.SilverBorder
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        stringResource(R.string.app_locked_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = RoomCareColors.NavyHeader
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (biometricError != null) {
                                        Text(
                                            biometricError!!,
                                            color = RoomCareColors.ErrorText,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                    }
                                    com.roomcare.app.core.ui.NhpPrimaryButton(
                                        text = stringResource(R.string.app_locked_unlock_button),
                                        onClick = {
                                            promptBiometric(
                                                onSuccess = { isUnlocked = true; biometricError = null },
                                                onError = { msg -> biometricError = msg }
                                            )
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    androidx.compose.material3.TextButton(onClick = {
                                        scope.launch {
                                            sessionStore.clear()
                                            backStack.clear()
                                            backStack.add(AppRoute.Home)
                                        }
                                    }) {
                                        Text("Đăng xuất tài khoản", color = RoomCareColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val current = backStack.lastOrNull() ?: AppRoute.Home
                    val isTenant = session.role == "tenant"

                    BackHandler(enabled = backStack.size > 1) {
                        popBack()
                    }

                    val showBottomBar = current is AppRoute.Home ||
                        current is AppRoute.Rooms ||
                        current is AppRoute.Invoices ||
                        current is AppRoute.Notifications ||
                        current is AppRoute.Settings

                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = RoomCareColors.PrimaryBlue,
                        selectedTextColor = RoomCareColors.PrimaryBlue,
                        indicatorColor = RoomCareColors.PrimarySoft,
                        unselectedIconColor = RoomCareColors.TextSecondary,
                        unselectedTextColor = RoomCareColors.TextSecondary
                    )

                    Scaffold(
                        bottomBar = {
                            if (showBottomBar) {
                                Column {
                                    HorizontalDivider(color = RoomCareColors.SilverBorder.copy(alpha = 0.7f))
                                    NavigationBar(containerColor = Color.White) {
                                        NavigationBarItem(
                                            selected = current is AppRoute.Home,
                                            onClick = { switchTab(AppRoute.Home) },
                                            colors = navItemColors,
                                            icon = { Icon(Icons.Filled.Home, contentDescription = "Trang chủ") },
                                            label = { Text("Trang chủ", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                        if (!isTenant && session.hasPermission("room")) {
                                            NavigationBarItem(
                                                selected = current is AppRoute.Rooms,
                                                onClick = { switchTab(AppRoute.Rooms) },
                                                colors = navItemColors,
                                                icon = { Icon(Icons.Filled.MeetingRoom, contentDescription = "Phòng") },
                                                label = { Text("Phòng", fontSize = 11.sp, maxLines = 1) }
                                            )
                                        }
                                        NavigationBarItem(
                                            selected = current is AppRoute.Invoices,
                                            onClick = { switchTab(AppRoute.Invoices) },
                                            colors = navItemColors,
                                            icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = "Hóa đơn") },
                                            label = { Text("Hóa đơn", fontSize = 11.sp, maxLines = 1) }
                                        )
                                        NavigationBarItem(
                                            selected = current is AppRoute.Notifications,
                                            onClick = { switchTab(AppRoute.Notifications) },
                                            colors = navItemColors,
                                            icon = { Icon(Icons.Filled.Notifications, contentDescription = "Thông báo") },
                                            label = { Text("Thông báo", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                        NavigationBarItem(
                                            selected = current is AppRoute.Settings,
                                            onClick = { switchTab(AppRoute.Settings) },
                                            colors = navItemColors,
                                            icon = {
                                                Icon(
                                                    if (isTenant) Icons.Filled.Person else Icons.Filled.Settings,
                                                    contentDescription = if (isTenant) "Cá nhân" else "Cài đặt"
                                                )
                                            },
                                            label = { Text(if (isTenant) "Cá nhân" else "Cài đặt", fontSize = 11.sp, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                            },
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding),
                            label = "main_nav_transition"
                        ) { targetRoute ->
                            when (targetRoute) {
                                AppRoute.Home -> if (!isTenant) {
                                    OwnerHomeScreen(
                                        repo = repo,
                                        session = session,
                                        onOpenNotifications = { navigateTo(AppRoute.Notifications) },
                                        onOpenRooms = { if (session.hasPermission("room")) switchTab(AppRoute.Rooms) },
                                        onQuickAddRoom = { if (session.hasPermission("room")) navigateTo(AppRoute.EditRoom(roomId = null)) },
                                        onQuickCreateInvoice = { if (session.hasPermission("payment")) navigateTo(AppRoute.CreateInvoice(null)) },
                                        onQuickMeterReading = { if (session.hasPermission("meter")) navigateTo(AppRoute.MeterReading(null)) },
                                        onOpenInvoices = { switchTab(AppRoute.Invoices) },
                                        onOpenExpenses = { navigateTo(AppRoute.Expenses) },
                                        onOpenMaintenance = { navigateTo(AppRoute.MaintenanceRequests) },
                                        onOpenStaff = { navigateTo(AppRoute.StaffManagement) },
                                        onOpenSettings = { switchTab(AppRoute.Settings) }
                                    )
                                } else {
                                    TenantHomeScreen(
                                        repo = repo,
                                        session = session,
                                        onOpenInvoices = { switchTab(AppRoute.Invoices) },
                                        onOpenNotifications = { switchTab(AppRoute.Notifications) },
                                        onOpenMaintenance = { navigateTo(AppRoute.MaintenanceRequests) }
                                    )
                                }
                                AppRoute.Rooms -> ManagePropertiesAndRoomsScreen(
                                    repo = repo,
                                    session = session,
                                    onOpenRoomDetail = { roomId -> navigateTo(AppRoute.RoomDetail(roomId)) },
                                    onAddRoom = { navigateTo(AppRoute.EditRoom(roomId = null)) },
                                    onEditRoom = { roomId -> navigateTo(AppRoute.EditRoom(roomId = roomId)) }
                                )
                                AppRoute.Invoices -> InvoiceListScreen(
                                    repo = repo,
                                    session = session,
                                    onOpenCreateInvoice = { navigateTo(AppRoute.CreateInvoice(null)) },
                                    onOpenPayment = { inv -> navigateTo(AppRoute.Payment(inv)) }
                                )
                                AppRoute.Notifications -> NotificationsScreen(
                                    repo = repo,
                                    session = session,
                                    onBack = null
                                )
                                AppRoute.Settings -> SettingsScreen(
                                    repo = repo,
                                    sessionStore = sessionStore,
                                    session = session,
                                    onOpenStaff = { navigateTo(AppRoute.StaffManagement) },
                                    onOpenMaintenance = { navigateTo(AppRoute.MaintenanceRequests) },
                                    onOpenNotifications = { navigateTo(AppRoute.Notifications) },
                                    onLogout = {
                                        scope.launch {
                                            sessionStore.clear()
                                            backStack.clear()
                                            backStack.add(AppRoute.Home)
                                        }
                                    }
                                )
                                is AppRoute.RoomDetail -> RoomDetailScreen(
                                    repo = repo,
                                    session = session,
                                    roomId = targetRoute.roomId,
                                    onBack = { popBack() },
                                    onEditRoom = { rid -> navigateTo(AppRoute.EditRoom(roomId = rid)) },
                                    onOpenContract = { rid -> navigateTo(AppRoute.ContractDetail(rid)) },
                                    onGoMeterReading = { rid -> navigateTo(AppRoute.MeterReading(rid)) },
                                    onGoCreateInvoice = { rid -> navigateTo(AppRoute.CreateInvoice(rid)) }
                                )
                                is AppRoute.EditRoom -> EditRoomScreen(
                                    repo = repo,
                                    session = session,
                                    roomId = targetRoute.roomId,
                                    onBack = { popBack() },
                                    onSaved = { popBack() }
                                )
                                is AppRoute.ContractDetail -> ContractDetailScreen(
                                    repo = repo,
                                    session = session,
                                    roomId = targetRoute.roomId,
                                    onBack = { popBack() }
                                )
                                is AppRoute.MeterReading -> MeterReadingScreen(
                                    repo = repo,
                                    session = session,
                                    initialRoomId = targetRoute.roomId,
                                    onBack = { popBack() },
                                    onGoCreateInvoice = { rid -> navigateTo(AppRoute.CreateInvoice(rid)) }
                                )
                                is AppRoute.CreateInvoice -> CreateInvoiceScreen(
                                    repo = repo,
                                    session = session,
                                    initialRoomId = targetRoute.roomId,
                                    onBack = { popBack() },
                                    onOpenSettings = { switchTab(AppRoute.Settings) },
                                    onCreated = {
                                        popBack()
                                        if (backStack.lastOrNull() !is AppRoute.Invoices) {
                                            switchTab(AppRoute.Invoices)
                                        }
                                    }
                                )
                                is AppRoute.Payment -> PaymentScreen(
                                    repo = repo,
                                    session = session,
                                    invoice = targetRoute.invoice,
                                    onBack = { popBack() },
                                    onPaid = { popBack() }
                                )
                                AppRoute.Expenses -> ExpenseScreen(
                                    repo = repo,
                                    session = session,
                                    onBack = { popBack() }
                                )
                                AppRoute.StaffManagement -> StaffManagementScreen(
                                    repo = repo,
                                    session = session,
                                    onBack = { popBack() }
                                )
                                AppRoute.MaintenanceRequests -> MaintenanceRequestsScreen(
                                    repo = repo,
                                    session = session,
                                    onBack = { popBack() }
                                )
                            }
                        }
                    }
                }

                if (pendingUpdate != null) {
                    AppUpdateDialog(
                        release = pendingUpdate!!,
                        sessionStore = sessionStore,
                        serverUrl = session.serverUrl,
                        onDismiss = { pendingUpdate = null }
                    )
                }
            }
        }
    }
}
