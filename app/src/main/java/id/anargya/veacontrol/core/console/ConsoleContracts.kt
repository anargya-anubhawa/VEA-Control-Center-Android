package id.anargya.veacontrol.core.console

import kotlinx.coroutines.flow.Flow

sealed interface ConsoleState {
    data object Idle : ConsoleState
    data object Connecting : ConsoleState
    data object Connected : ConsoleState
    data class Failed(val reason: String) : ConsoleState
}

interface InteractiveConsole {
    val state: Flow<ConsoleState>
    val output: Flow<ByteArray>
    suspend fun connect()
    suspend fun sendInput(bytes: ByteArray)
    suspend fun disconnect()
}
