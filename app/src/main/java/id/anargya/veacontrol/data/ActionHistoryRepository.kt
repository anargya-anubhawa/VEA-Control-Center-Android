package id.anargya.veacontrol.data

import id.anargya.veacontrol.data.db.ActionHistoryDao
import id.anargya.veacontrol.data.db.ActionHistoryEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Local audit trail of actions; never stores secrets (PRD v2 §3.8). */
@Singleton
class ActionHistoryRepository @Inject constructor(
    private val dao: ActionHistoryDao
) {
    suspend fun record(
        profile: ServerProfile,
        action: String,
        success: Boolean,
        durationMs: Long
    ) {
        dao.insert(
            ActionHistoryEntity(
                profileId = profile.id,
                profileName = profile.displayName,
                action = action,
                success = success,
                durationMs = durationMs,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    fun observeRecent(limit: Int = 20): Flow<List<ActionHistoryEntity>> = dao.observeRecent(limit)

    suspend fun recentFor(profileId: String, limit: Int = 20): List<ActionHistoryEntity> =
        dao.recentFor(profileId, limit)
}
