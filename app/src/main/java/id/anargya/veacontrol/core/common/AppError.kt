package id.anargya.veacontrol.core.common

/**
 * Human-facing error taxonomy. Every failure is mapped here so the UI never shows a raw
 * stack trace or an SSH message. See PRD v2 §3.7.
 */
sealed class AppError(
    /** Short, human title. */
    val title: String,
    /** One-sentence cause in plain language. */
    val message: String,
    /** Suggested next steps shown as buttons. */
    val fixes: List<FixAction> = emptyList(),
    /** Raw technical detail, shown only behind "Lihat detail teknis". */
    val technical: String? = null
) {
    /** The server did not respond in time. */
    class Network(technical: String? = null) : AppError(
        title = "Server tidak merespons",
        message = "Tidak ada balasan dari server. Periksa jaringan lalu coba lagi.",
        fixes = listOf(FixAction.Retry, FixAction.CheckNetwork),
        technical = technical
    )

    /** Username or credential rejected. */
    class Auth(technical: String? = null) : AppError(
        title = "Login ditolak",
        message = "Username atau kredensial salah.",
        fixes = listOf(FixAction.EditLogin),
        technical = technical
    )

    /** Pinned host key no longer matches. Never offer a bypass. */
    class HostKey(val changed: Boolean, technical: String? = null) : AppError(
        title = if (changed) "Kunci server berubah" else "Kunci server belum dikonfirmasi",
        message = if (changed)
            "Kunci server berbeda dari yang tersimpan. Server mungkin diinstal ulang, atau ada penyadapan."
        else "Konfirmasi fingerprint server untuk pertama kali terhubung.",
        fixes = if (changed) listOf(FixAction.ViewFingerprint)
        else listOf(FixAction.ViewFingerprint),
        technical = technical
    )

    /** Protocol/version mismatch with the bot helper. */
    class Protocol(technical: String? = null) : AppError(
        title = "Versi helper tidak cocok",
        message = "Helper bot di server terlalu lama atau formatnya berbeda.",
        fixes = listOf(FixAction.UpdateHelper),
        technical = technical
    )

    /** SSH worked but the bot socket is not reachable. */
    class BotUnreachable(technical: String? = null) : AppError(
        title = "Bot tidak terjangkau",
        message = "Bot tidak mendengarkan di jalur yang dipilih.",
        fixes = listOf(FixAction.Redetect, FixAction.ChangePath),
        technical = technical
    )

    /** Input/validation problem. */
    class Validation(detail: String, technical: String? = null) : AppError(
        title = "Data tidak valid",
        message = detail,
        fixes = emptyList(),
        technical = technical
    )

    /** Anything else. */
    class Unknown(technical: String? = null) : AppError(
        title = "Terjadi kesalahan",
        message = "Ada masalah yang tidak terduga.",
        fixes = listOf(FixAction.Retry),
        technical = technical
    )
}

/** Concrete remediation the user can trigger from an error card/sheet. */
enum class FixAction(val label: String) {
    Retry("Coba lagi"),
    CheckNetwork("Cek jaringan"),
    EditLogin("Edit login"),
    ViewFingerprint("Lihat fingerprint"),
    UpdateHelper("Perbarui helper"),
    Redetect("Deteksi ulang"),
    ChangePath("Ubah jalur")
}
