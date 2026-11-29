package id.anargya.veacontrol.core.ssh

import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Adapts the shared [SessionManager] to the [SshConnection] interface so consoles can
 * multiplex on the ONE persistent connection instead of opening their own SSH session.
 * Disconnecting is a no-op: the session owner (Dashboard/Remote/etc.) decides its lifetime.
 */
class SshConnectionRef(
    private val session: SessionManager,
    profile: ServerProfile,
    password: String
) : SshConnection {
    init { session.setActive(profile, password, autoConnect = true) }

    override val state: StateFlow<SshState> = session.state
        .map { it.toSshState() }
        .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), kotlinx.coroutines.flow.SharingStarted.Eagerly, SshState.Connecting)

    override suspend fun connect() { session.ensureConnected() }

    override suspend fun openExec(command: String): ExecChannel = session.openExec(command)

    override suspend fun openShell(term: String, cols: Int, rows: Int): ShellChannel =
        session.openShell(term, cols, rows)

    override suspend fun disconnect() { /* shared connection: owned by SessionManager */ }

    private fun id.anargya.veacontrol.core.session.ConnectionState.toSshState(): SshState = when (this) {
        id.anargya.veacontrol.core.session.ConnectionState.Idle ->
            SshState.Disconnected
        id.anargya.veacontrol.core.session.ConnectionState.Connecting ->
            SshState.Connecting
        is id.anargya.veacontrol.core.session.ConnectionState.Connected ->
            SshState.Connected
        is id.anargya.veacontrol.core.session.ConnectionState.Reconnecting ->
            SshState.Connecting
        is id.anargya.veacontrol.core.session.ConnectionState.HostKeyRequired ->
            SshState.HostKeyConfirmationRequired
        is id.anargya.veacontrol.core.session.ConnectionState.Failed ->
            SshState.Failed(error.message ?: "SSH connection failed")
    }
}
