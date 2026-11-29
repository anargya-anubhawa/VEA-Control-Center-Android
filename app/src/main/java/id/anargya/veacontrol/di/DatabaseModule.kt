package id.anargya.veacontrol.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import id.anargya.veacontrol.data.db.ActionHistoryDao
import id.anargya.veacontrol.data.db.HostKeyPinDao
import id.anargya.veacontrol.data.db.ProfileDao
import id.anargya.veacontrol.data.db.SnippetDao
import id.anargya.veacontrol.data.db.VeaDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VeaDatabase =
        Room.databaseBuilder(context, VeaDatabase::class.java, "vea.db")
            .build()

    @Provides fun profileDao(db: VeaDatabase): ProfileDao = db.profileDao()
    @Provides fun hostKeyPinDao(db: VeaDatabase): HostKeyPinDao = db.hostKeyPinDao()
    @Provides fun actionHistoryDao(db: VeaDatabase): ActionHistoryDao = db.actionHistoryDao()
    @Provides fun snippetDao(db: VeaDatabase): SnippetDao = db.snippetDao()
}
