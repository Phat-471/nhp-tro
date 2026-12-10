package com.roomcare.app.core.worker

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.roomcare.app.BuildConfig
import com.roomcare.app.core.local.SessionStore
import com.roomcare.app.core.local.db.RoomCareDatabase
import com.roomcare.app.core.network.ApiHttpException
import com.roomcare.app.core.network.RoomSyncEngine
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Retries pending local outbox operations and pulls updates whenever network becomes available.
 */
class SyncOutboxWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sessionStore = SessionStore(applicationContext)
        val session = sessionStore.sessionFlow.first()
        if (!session.isLoggedIn || session.accessToken.startsWith("local-")) {
            return Result.success()
        }

        val db = RoomCareDatabase.getInstance(applicationContext)
        val syncEngine = RoomSyncEngine(db.dao(), { block -> db.withTransaction { block() } })

        return try {
            val report = syncEngine.syncAll(
                orgId = session.organizationId,
                serverUrl = session.serverUrl,
                accessToken = session.accessToken,
                enforceHttps = BuildConfig.ENFORCE_HTTPS,
                onUnauthorized = {}
            )
            if (report.networkPending || report.remainingOutbox > 0) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: ApiHttpException) {
            if (e.statusCode == 401) {
                sessionStore.clear()
                Result.failure()
            } else {
                Result.retry()
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "nhp_tro_outbox_sync"

        fun enqueueWhenOnline(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val req = OneTimeWorkRequestBuilder<SyncOutboxWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
