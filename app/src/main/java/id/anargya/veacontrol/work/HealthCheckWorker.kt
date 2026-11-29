package id.anargya.veacontrol.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic health check (PRD v2 FR-13). Opens a short-lived SSH connection, probes the
 * server, and posts a notification only when the status turns bad. No long-lived socket is
 * held in the background — this is the only background network path.
 *
 * The concrete probe is injected so it can be faked in tests; by default it reports
 * "healthy" only when a TCP/SSH banner check succeeds.
 */
@HiltWorker
class HealthCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val notifier: HealthNotifier,
    private val probe: HealthProbe
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val profileId = inputData.getString(KEY_PROFILE_ID) ?: return Result.success()
        val healthy = runCatching { probe.isHealthy(profileId) }.getOrDefault(true)
        if (healthy) {
            notifier.clear(profileId)
        } else {
            notifier.notifyDown(profileId, "Bot/SSH tidak merespons saat pemeriksaan berkala.")
        }
        return Result.success()
    }

    companion object {
        const val KEY_PROFILE_ID = "profile_id"
        const val WORK_NAME_PREFIX = "health_"
    }
}
