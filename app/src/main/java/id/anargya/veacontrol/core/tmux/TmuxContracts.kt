package id.anargya.veacontrol.core.tmux

interface TmuxLogRepository {
    suspend fun capturePane(
        sessionName: String,
        lines: Int
    ): Result<String>
}
