package id.anargya.veacontrol

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dagger.hilt.android.AndroidEntryPoint
import id.anargya.veacontrol.core.designsystem.VeaTheme
import id.anargya.veacontrol.core.security.EncryptedCredentialStore
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.data.ProfileRepository
import id.anargya.veacontrol.data.SettingsRepository
import id.anargya.veacontrol.ui.AppSettingsViewModel
import id.anargya.veacontrol.ui.VeaAppShell
import id.anargya.veacontrol.ui.ServerSessionViewModel
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var credentialStore: EncryptedCredentialStore
    @Inject lateinit var sessionManager: SessionManager

    private val settingsViewModel: AppSettingsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppSettingsViewModel(settingsRepository) as T
        }
    }

    private val sessionViewModel: ServerSessionViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ServerSessionViewModel(profileRepository, credentialStore) as T
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        setContent {
            val settings by settingsViewModel.settings.collectAsState()
            DisposableEffect(settings.keepScreenAwake) {
                if (settings.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { }
            }
            VeaTheme(darkTheme = settings.darkTheme) {
                LaunchedEffect(Unit) { sessionViewModel.reload() }

                // Keep the single persistent session pointed at the active profile.
                val activeProfile = sessionViewModel.activeProfile
                val activePassword = sessionViewModel.passwordFor(activeProfile)
                LaunchedEffect(activeProfile?.id, activePassword) {
                    if (activeProfile != null && activePassword != null) {
                        sessionManager.setActive(activeProfile, activePassword)
                    } else {
                        sessionManager.clear()
                    }
                }

                val connectionState by sessionManager.state.collectAsState()
                val openServers = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                VeaAppShell(
                    connectionState = connectionState,
                    onReconnect = { sessionManager.reconnectNow() },
                    profiles = sessionViewModel.profileList,
                    activeProfileId = sessionViewModel.activeProfileId,
                    onSelectProfile = { sessionViewModel.selectServer(it) },
                    onManageServers = { openServers.value = true },
                    onOpenSettings = { }
                ) { route, navigateTab, openDetail ->
                    if (openServers.value) {
                        openDetail("servers")
                        openServers.value = false
                    }
                    RouteContent(route, sessionViewModel, settingsViewModel, navigateTab, openDetail)
                }
            }
        }
    }

    /** Logs uncaught errors without altering the default crash behaviour. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val file = java.io.File(filesDir, "last_crash.txt")
                file.writeText("thread=${thread.name}\n${throwable.stackTraceToString()}")
            } catch (_: Exception) {
                // best effort only
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
