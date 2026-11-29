package id.anargya.veacontrol.ui

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import id.anargya.veacontrol.core.session.ConnectionState
import id.anargya.veacontrol.core.session.SessionManager
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Exposes the single app-wide connection state to any screen. */
@HiltViewModel
class ConnectionViewModel @Inject constructor(
    session: SessionManager
) : ViewModel() {
    val state: StateFlow<ConnectionState> = session.state
}
