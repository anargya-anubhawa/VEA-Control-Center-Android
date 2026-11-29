package id.anargya.veacontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import id.anargya.veacontrol.core.designsystem.LocalVeaTokens

/** Wires the active profile + credential to [RemoteScreen]. */
@Composable
fun RemoteHost(session: ServerSessionViewModel, modifier: Modifier = Modifier) {
    val vm: RemoteViewModel = hiltViewModel()
    val profile = session.activeProfile
    val password = profile?.let { session.passwordFor(it) }
    val tokens = LocalVeaTokens.current

    if (profile == null || password == null) {
        Column(
            modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No active server", style = MaterialTheme.typography.titleLarge)
            Text(
                "Select a server with a saved password in Servers.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }
        return
    }

    RemoteScreen(
        profileName = profile.displayName,
        log = vm.log,
        busy = vm.busy,
        onEval = { vm.evalJs(profile, password, it) },
        onCommand = { vm.runCommand(profile, password, it) },
        onClear = vm::clear
    )
}
