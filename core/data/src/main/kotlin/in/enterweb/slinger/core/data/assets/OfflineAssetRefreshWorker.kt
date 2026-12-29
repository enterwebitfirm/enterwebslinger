package `in`.enterweb.slinger.core.data.assets

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class OfflineAssetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Scheduled background refresh for IEEE OUI and CVE feeds
        return Result.success()
    }
}
