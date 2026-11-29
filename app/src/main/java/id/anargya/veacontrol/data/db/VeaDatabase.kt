package id.anargya.veacontrol.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ServerProfileEntity::class,
        HostKeyPinEntity::class,
        ActionHistoryEntity::class,
        SnippetEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class VeaDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun hostKeyPinDao(): HostKeyPinDao
    abstract fun actionHistoryDao(): ActionHistoryDao
    abstract fun snippetDao(): SnippetDao
}
