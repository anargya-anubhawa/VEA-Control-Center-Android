package id.anargya.veacontrol.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM server_profiles ORDER BY displayName")
    suspend fun all(): List<ServerProfileEntity>

    @Query("SELECT * FROM server_profiles ORDER BY displayName")
    fun observeAll(): Flow<List<ServerProfileEntity>>

    @Query("SELECT * FROM server_profiles WHERE id = :id")
    suspend fun byId(id: String): ServerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ServerProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(profiles: List<ServerProfileEntity>)

    @Query("DELETE FROM server_profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM server_profiles")
    suspend fun count(): Int
}

@Dao
interface HostKeyPinDao {
    @Query("SELECT * FROM host_key_pins WHERE profileId = :profileId")
    suspend fun byProfile(profileId: String): HostKeyPinEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pin: HostKeyPinEntity)

    @Query("DELETE FROM host_key_pins WHERE profileId = :profileId")
    suspend fun delete(profileId: String)
}

@Dao
interface ActionHistoryDao {
    @Insert
    suspend fun insert(entry: ActionHistoryEntity)

    @Query("SELECT * FROM action_history ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<ActionHistoryEntity>>

    @Query("SELECT * FROM action_history WHERE profileId = :profileId ORDER BY timestampMillis DESC LIMIT :limit")
    suspend fun recentFor(profileId: String, limit: Int = 20): List<ActionHistoryEntity>
}

@Dao
interface SnippetDao {
    @Query("SELECT * FROM snippets ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<SnippetEntity>>

    @Insert
    suspend fun insert(snippet: SnippetEntity): Long

    @Query("DELETE FROM snippets WHERE id = :id")
    suspend fun delete(id: Long)
}
