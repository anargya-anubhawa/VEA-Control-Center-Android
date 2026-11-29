package id.anargya.veacontrol.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import id.anargya.veacontrol.data.ProfileRepository
import id.anargya.veacontrol.work.HealthProbe
import id.anargya.veacontrol.work.NoopHealthProbe
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WorkModule {
    @Provides
    @Singleton
    fun provideHealthProbe(profiles: ProfileRepository): HealthProbe = NoopHealthProbe(profiles)
}
