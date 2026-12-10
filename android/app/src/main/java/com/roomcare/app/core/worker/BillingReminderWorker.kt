package com.roomcare.app.core.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.roomcare.app.R
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.local.db.RoomCareDatabase
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class BillingReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val session = SessionStore(applicationContext).sessionFlow.first()
        if (!session.isLoggedIn || session.role == "tenant") {
            return Result.success()
        }

        val dao = RoomCareDatabase.getInstance(applicationContext).dao()
        val org = dao.getOrganization(session.organizationId) ?: return Result.success()
        val invoices = dao.listInvoices(session.organizationId)
        val unpaidCount = invoices.count { it.status != "paid" }
        val today = LocalDate.now().dayOfMonth
        val isBillingDay = today == org.billingDay
        val forceDemo = inputData.getBoolean(KEY_FORCE_NOTIFY, false)

        if (!forceDemo && !isBillingDay && unpaidCount == 0) {
            return Result.success()
        }

        val message = when {
            isBillingDay && unpaidCount > 0 ->
                "Hôm nay là ngày chốt hóa đơn (${org.billingDay}) và còn $unpaidCount hóa đơn chưa thu."
            isBillingDay ->
                "Hôm nay là ngày chốt hóa đơn (${org.billingDay}). Hãy ghi chỉ số điện nước."
            unpaidCount > 0 ->
                "Hiện còn $unpaidCount hóa đơn chưa thanh toán đủ."
            else ->
                "Nhắc lịch đang hoạt động (ngày chốt hàng tháng: ngày ${org.billingDay})."
        }

        postNotification("NHP Trọ — Nhắc vận hành", message)
        return Result.success()
    }

    private fun postNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nhắc lịch thu tiền & chốt điện nước",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "nhp_tro_reminders"
        private const val WORK_NAME = "nhp_tro_daily_reminder"
        private const val KEY_FORCE_NOTIFY = "force_notify"
        private const val NOTIFICATION_ID = 1001

        fun scheduleDaily(context: Context) {
            val req = PeriodicWorkRequestBuilder<BillingReminderWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        fun triggerTestNow(context: Context) {
            val data = androidx.work.workDataOf(KEY_FORCE_NOTIFY to true)
            val req = OneTimeWorkRequestBuilder<BillingReminderWorker>()
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
