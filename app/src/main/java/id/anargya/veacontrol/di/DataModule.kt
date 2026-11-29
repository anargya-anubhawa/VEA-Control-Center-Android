package id.anargya.veacontrol.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import id.anargya.veacontrol.core.security.EncryptedCredentialStore
import id.anargya.veacontrol.data.ProfileRepository
import id.anargya.veacontrol.data.SettingsRepository
import id.anargya.veacontrol.data.db.HostKeyPinDao
import id.anargya.veacontrol.data.db.LegacyProfileMigrator
import id.anargya.veacontrol.data.db.ProfileDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideLegacyMigrator(
        @ApplicationContext context: Context,
        profileDao: ProfileDao,
        hostKeyPinDao: HostKeyPinDao
    ): LegacyProfileMigrator = LegacyProfileMigrator(context, profileDao, hostKeyPinDao)

    @Provides
    @Singleton
    fun provideProfileRepository(
        profileDao: ProfileDao,
        hostKeyPinDao: HostKeyPinDao,
        migrator: LegacyProfileMigrator
    ): ProfileRepository = ProfileRepository(profileDao, hostKeyPinDao, migrator)

    @Provides
    @Singleton
    fun provideSettingsRepository(@ApplicationContext context: Context): SettingsRepository =
        SettingsRepository(context)

    @Provides
    @Singleton
    fun provideCredentialStore(@ApplicationContext context: Context): EncryptedCredentialStore =
        EncryptedCredentialStore(context)
}
