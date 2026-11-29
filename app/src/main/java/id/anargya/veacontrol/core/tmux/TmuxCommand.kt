package id.anargya.veacontrol.core.tmux

/** Builds and validates the fixed `tmux capture-pane` argv. Extracted for unit tests. */
object TmuxCommand {
    private val SESSION_PATTERN = Regex("^[A-Za-z0-9_.-]{1,64}$")

    val CAPTURE_LINES_RANGE = 1..5000

    /** tmux session names may not contain whitespace/shell metacharacters we rely on. */
    fun isValidSessionName(name: String): Boolean = name.matches(SESSION_PATTERN)

    /**
     * Returns the exact command run over one SSH exec channel. Values are single-quoted
     * as argv, never interpolated loosely into a shell string.
     */
    fun capturePane(sessionName: String, lines: Int): String {
        require(isValidSessionName(sessionName)) { "Invalid tmux session name." }
        require(lines in CAPTURE_LINES_RANGE) { "Capture line count out of range." }
        return buildString {
            append("tmux capture-pane -p -J -t ")
            append(quote(sessionName))
            append(" -S -")
            append(lines)
        }
    }

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
