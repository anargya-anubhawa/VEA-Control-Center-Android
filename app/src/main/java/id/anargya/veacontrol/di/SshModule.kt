package id.anargya.veacontrol.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import id.anargya.veacontrol.core.ssh.SshClient
import id.anargya.veacontrol.core.ssh.createSshClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SshModule {
    @Provides
    @Singleton
    fun provideSshClient(): SshClient = createSshClient()
}
