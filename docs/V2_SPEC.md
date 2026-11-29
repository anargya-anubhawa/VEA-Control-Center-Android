# VEA Control Center v2 — PRD, Desain, Infrastruktur & Prompt

Dokumen ini menggantikan PRD.md, DESIGN.md, dan CODE\_OVERVIEW.md versi lama. Isinya: (0) diagnosis masalah v1, (1) PRD baru, (2) desain UX/visual baru, (3) arsitektur & infrastruktur baru, (4) rencana fase, dan (5) prompt siap tempel untuk opencode.

## 0. Diagnosis v1 — apa yang kurang user friendly

| # | Masalah di v1 | Akar masalah | Solusi v2 |
| --- | --- | --- | --- |
| 1 | `ECONNREFUSED` karena socket path default beda dengan bot | User harus tahu path socket & transport | **Auto-detect bot** saat onboarding + tes koneksi bertahap |
| 2 | Fitur utama terkubur di tab Servers (Logs, Management, Bot control lewat tombol FlowRow) | IA berbasis objek (server), bukan tugas | **IA berbasis tugas**: Beranda, Bot, Log, Alat |
| 3 | Tab Console vs Remote membingungkan | Dua tab terminal-like dengan tujuan tumpang tindih | Console → **Bot** (UI ala chat), Remote → **Alat** |
| 4 | 5 tab dengan label penuh sempit; toolbar Console menumpuk | Terlalu banyak aksi sejajar | 4 tab, 1 aksi primer per layar, aksi sekunder di menu |
| 5 | Bot control = 16 tab | Daftar datar tanpa prioritas | Dikelompokkan 4 bagian + pencarian |
| 6 | Status pill + error + Unavailable berulang | Tidak ada satu sumber status | **Satu status bar koneksi** + banner offline tunggal |
| 7 | Harus tekan Connect manual; setiap operasi membuat koneksi SSH baru | Tidak ada session manager | **Auto-connect** + satu koneksi SSH persisten dengan reconnect |
| 8 | Hanya password; jargon teknis (transport, socket) | MVP | Auth **SSH key** + biometrik; bahasa manusia, detail teknis di Advanced |
| 9 | Tidak ada notifikasi saat bot mati | Hanya pull manual | Health check berkala + notifikasi (opsional) |
| 10 | Aksi destruktif hanya dialog Ya/Tidak | Mudah salah tekan | Konfirmasi bertingkat + biometrik + riwayat aksi lokal |

## 1. PRD v2

### 1.1 Ringkasan produk

**VEA Control Center** adalah aplikasi Android untuk mengelola bot WhatsApp di VPS lewat **SSH saja** (tanpa membuka port publik). Versi 2 fokus pada: *setup 2 menit tanpa tahu jargon, dashboard yang langsung menjawab 'bot saya sehat?', dan aksi aman satu tangan.*

### 1.2 Tujuan & metrik keberhasilan

| Tujuan | Metrik |
| --- | --- |
| Onboarding mudah | Waktu dari buka app sampai Beranda terisi ≤ 2 menit; ≥ 90% setup sukses tanpa mengedit socket path manual |
| Cepat cek kondisi | Beranda menampilkan status bot dalam ≤ 3 detik setelah app dibuka (server tersimpan) |
| Aman | 0 jalur untuk melewati host key berubah; semua aksi destruktif butuh konfirmasi + autentikasi perangkat |
| Andal | Reconnect otomatis dalam ≤ 10 detik setelah jaringan kembali; tidak ada data palsu (selalu nilai nyata atau status eksplisit) |

### 1.3 Non-goals

- Bukan SSH client serba guna (tanpa SFTP, port forwarding, multi-pane).
- Bukan implementasi bot; tetap **bot-agnostic** lewat adapter.
- Tidak ada daemon server wajib. Helper remote bersifat opsional dan di-install oleh app lewat SSH.

### 1.4 Persona

1. **Operator solo** — punya 1–3 VPS, ingin cek & restart cepat dari HP.
2. **Admin tim** — mengelola banyak bot, butuh pindah server cepat dan jejak audit.
3. **Pemula teknis** — baru belajar VPS, butuh panduan dan pesan error yang bisa dipahami.

### 1.5 Alur utama

**A. Onboarding (wizard 4 langkah)**

1. *Server*: nama, host, port, user. Tombol **Tempel dari clipboard** (parsing `user@host:port`).
2. *Login*: pilih **SSH Key** (impor / buat baru, disimpan di Keystore) atau **Password**. Opsi 'Ingat di perangkat ini'.
3. *Verifikasi server*: tampilkan fingerprint SHA256 besar dan mudah dibandingkan, tombol **Percaya & Pin**. Jika sudah pernah dipin dan berubah → layar peringatan merah, tidak ada tombol lanjut.
4. *Temukan bot*: app memindai VPS (cari `*.sock` di /tmp & /run, proses node/tmux, env `CONSOLE_PIPE`) lalu menampilkan kandidat. User memilih satu. Tes bertahap ditampilkan sebagai checklist: SSH ✓ → Bot terdeteksi ✓ → Console ✓ → Log ✓.

Jika deteksi gagal: fallback ke **Pengaturan lanjutan** (socket path manual, transport) dengan penjelasan satu kalimat per field.

**B. Cek harian**: buka app → langsung Beranda server aktif → status, sumber daya, aksi cepat.

**C. Kirim pesan/broadcast**: tab Bot → pilih target (pencarian) → tulis pesan → Kirim.

**D. Debugging**: tab Log (live) → ketuk baris untuk salin/bagikan; tab Alat → shell/eval dengan snippet tersimpan.

**E. Aksi destruktif**: ketuk Restart/Stop → bottom sheet ringkasan dampak → (Stop: ketik nama bot) → biometrik → eksekusi → hasil + masuk riwayat aksi.

### 1.6 Kebutuhan fungsional

| ID | Kebutuhan | Prioritas |
| --- | --- | --- |
| FR-1 | Multi-profil server; pindah cepat lewat switcher di top bar | P0 |
| FR-2 | Host key pinning (TOFU) + hard-fail jika berubah; UI fingerprint yang jelas | P0 |
| FR-3 | Auth password **dan SSH key** (ed25519/RSA; impor & generate), disimpan terenkripsi Keystore | P0 |
| FR-4 | **Auto-discovery** bot & socket; validasi versi protokol (`hello` + capabilities) | P0 |
| FR-5 | **Session manager**: satu koneksi SSH persisten per server aktif, multiplex channel, auto-reconnect dengan backoff, status koneksi tunggal | P0 |
| FR-6 | Beranda: status bot, CPU/RAM/disk, uptime, load, aksi cepat | P0 |
| FR-7 | Bot: status, daftar target (cari/filter), kirim pesan, broadcast, media | P0 |
| FR-8 | Restart/Stop dengan konfirmasi bertingkat + biometrik + riwayat aksi lokal | P0 |
| FR-9 | Log live (tmux/file/journal/custom), filter level & teks, jeda, salin, bagikan; streaming (tail -f) bila memungkinkan, polling sebagai fallback | P0 |
| FR-10 | Alat: shell command & eval JS dengan riwayat dan snippet favorit | P1 |
| FR-11 | Manajemen: aksi allowlist per profil, pola destruktif diblokir | P1 |
| FR-12 | Bot control 16 area dikelompokkan jadi 4 bagian + pencarian global | P1 |
| FR-13 | Notifikasi: health check berkala (WorkManager) → notifikasi saat bot/SSH down atau RAM/disk kritis | P1 |
| FR-14 | Widget layar utama / Quick Settings tile: status + tombol restart (dengan konfirmasi) | P2 |
| FR-15 | Pengaturan: tema (sistem/terang/gelap), font, ukuran, interval, timeout, keep-awake, server default, kunci app (biometrik) | P1 |
| FR-16 | Ekspor/impor profil (tanpa rahasia) untuk pindah HP | P2 |
| FR-17 | Bahasa: Indonesia (default) + English; semua string di resources | P1 |
| FR-18 | Aksesibilitas: target sentuh ≥ 48dp, kontras AA, TalkBack label, dukungan font scale 200% | P0 |

### 1.7 Non-fungsional

- **Keamanan**: SSH saja; socket tetap lokal di VPS; pinning; kredensial AES-256-GCM via Keystore; redaksi rahasia di UI/log; `allowBackup=false`; `FLAG_SECURE` opsional; tidak ada telemetri tanpa persetujuan.
- **Keandalan**: data nyata atau status eksplisit; semua kegagalan dipetakan ke pesan manusiawi + tindakan perbaikan (lihat 2.7).
- **Performa**: cold start ≤ 1,5 dtk (UI dari cache dulu, lalu refresh); streaming log hanya saat layar aktif; buffer log dibatasi (5.000 baris).
- **Platform**: Android 8.0+ (minSdk 26), target SDK terbaru stabil, Kotlin + Compose.

### 1.8 Risiko

| Risiko | Mitigasi |
| --- | --- |
| Auto-discovery salah deteksi | Selalu minta konfirmasi user; tampilkan bukti (path, proses) |
| Koneksi SSH putus di background | Reconnect saat resume; health check via WorkManager, bukan koneksi permanen di background |
| Helper remote tidak ada/versi lama | `hello` + capabilities; degradasi fitur dengan penjelasan |
| Notifikasi memboroskan baterai | Interval minimum 15 menit, bisa dimatikan per server |

## 2. Desain v2

### 2.1 Prinsip

1. **Jawab dulu, konfigurasi kemudian** — layar pertama menjawab 'apakah bot sehat?'.
2. **Satu aksi primer per layar.**
3. **Bahasa manusia** — jargon teknis hanya di Advanced.
4. **Aman secara default** — aksi berbahaya selalu lewat konfirmasi.
5. **Tidak ada data palsu** — skeleton saat memuat, banner jelas saat offline.
6. **Satu tangan** — aksi penting di bawah layar, dalam jangkauan jempol.

### 2.2 Struktur navigasi

```
Top bar: [Switcher server ▾]   [status koneksi ●]   [⚙]

  Beranda  |  Bot  |  Log  |  Alat
```

- **Switcher server** (bottom sheet): daftar server, status tiap server, tambah server, kelola. Menggantikan tab Servers.
- **⚙ Pengaturan** di top bar (bukan tab) — tab berkurang dari 5 ke 4.
- Label tab pendek, ikon + label selalu tampil (4 item muat nyaman di layar kecil).
- Layar detail memakai back navigation standar; deep link ke tiap tab.

### 2.3 Sistem visual (evolusi, bukan ganti total)

Pertahankan identitas **graphite + emerald**, perbaiki konsistensi:

| Token | Gelap | Terang |
| --- | --- | --- |
| Background | `#0B0D10` | `#F6F7F9` |
| Surface | `#12161C` | `#FFFFFF` |
| Elevated | `#191F27` | `#F0F2F5` |
| Border | `#252D38` | `#DCE1E8` |
| Accent (OK) | `#39D98A` | `#139A5C` |
| Warning | `#F5B942` | `#B7791F` |
| Error | `#F06464` | `#C63B3B` |
| Info (baru) | `#5AA9F0` | `#2B6CB0` |
| Text primer / sekunder | `#F1F5F9` / `#8994A3` | `#0F172A` / `#5B6675` |

Catatan: tambahkan **Info** biru agar 'Neutral' tidak dipakai ganda; pastikan kontras teks sekunder ≥ 4.5:1. Dynamic color (Material You) opsional, default tetap tema VEA. Semua warna lewat `VeaColors/VeaTone`; larang `colorScheme.error` mentah (lint rule).

- Tipografi: Inter (UI), JetBrains Mono (log/terminal). Skala: Display 28, Title 20, Body 15, Label 12.
- Bentuk: panel radius 16dp + hairline; pill penuh; spacing grid 4dp (8/12/16/24).
- Motion: transisi 150–250 ms, hormati 'reduce animations'; haptic ringan pada sukses/gagal.

### 2.4 Komponen baru/diperbarui

- `ConnectionBar` — satu baris status (titik + 'Terhubung · 42 ms'), ketuk untuk detail/reconnect. Menggantikan pill + error bertumpuk.
- `StatusHero` — kartu besar di Beranda: ikon bot, nama, status (Berjalan / Berhenti / Tidak diketahui), uptime, tombol Restart.
- `MetricTile` — tambah sparkline 5 menit terakhir (data nyata dari polling).
- `EmptyState` — ilustrasi sederhana + 1 kalimat + 1 CTA.
- `ErrorCard` — judul manusiawi, penyebab, tombol perbaikan, 'Lihat detail teknis' (collapsible).
- `ConfirmSheet` — ringkasan dampak, ketik nama (untuk Stop), biometrik.
- `ChatBubble` + `MessageComposer` — untuk tab Bot.
- `ServerSwitcherSheet`, `FingerprintCard`, `StepIndicator` (wizard), `SnippetChip`.

### 2.5 Anatomi layar

**Beranda**

```
+----------------------------------------+
| VPS-Utama v      * Terhubung      (gear)|
+----------------------------------------+
| [StatusHero]                           |
|  Bot Utama   * Berjalan - 3h 12m       |
|  [ Restart ]   [ Lihat log ]           |
| -- Sumber daya --                      |
|  CPU 23%  RAM 61%  Disk 48% (sparkline)|
| -- Info server -- (collapsed default)  |
|  Hostname - OS - Kernel - Cores - Load |
| -- Aktivitas terakhir --               |
|  Restart bot - 10:21 - berhasil        |
+----------------------------------------+
| Beranda | Bot | Log | Alat             |
+----------------------------------------+
```

- Offline: satu `ErrorCard` 'Server tidak terjangkau' (Coba lagi / Cek jaringan / Lihat detail); konten di bawah tampil abu-abu dengan data terakhir + cap waktu, bukan 6× 'Unavailable'.
- Pull-to-refresh; auto-refresh tiap N detik hanya saat layar terlihat.

**Bot (pengganti Console)**

- Atas: ringkasan (bot, grup, ping, RAM), dapat dilipat.
- Tengah: daftar **target** dengan kolom cari, chip filter (Semua/Grup/Pribadi), multi-select untuk broadcast.
- Bawah: `MessageComposer` (teks, lampirkan media, tombol Kirim; ikon Broadcast bila >1 target dipilih), dengan `imePadding()`.
- Event `incoming` / `broadcast-progress` tampil sebagai feed ala chat, bukan transkrip mentah.
- Menu ⋮: Clear, Copy, Restart, Stop, **Mode terminal mentah** (untuk byte bridge), **Kontrol lanjutan**.
- Auto-connect saat tab dibuka; empty state bila bot belum terdeteksi → tombol 'Deteksi ulang'.

**Kontrol lanjutan** (dulu 16 tab) — daftar bergrup dengan pencarian:

1. *Akses & keamanan*: Owners, Access, Banned, Blacklist, Security, Federation
2. *Konten & otomasi*: Filters, Notes, Registry, Schedule, Plugins
3. *Grup*: Groups
4. *Sistem*: Settings, Env, Stats, Log

**Log**

- Chip sumber (tmux / File / Journal / Custom); kolom cari + chip level (Error, Warn, Info).
- Baris log berwarna per level; ketuk baris → sheet (Salin, Bagikan, Filter dari baris ini).
- FAB 'Ke bawah' muncul saat user scroll ke atas (auto-scroll berhenti otomatis).
- Indikator Live, Jeda/Lanjut; interval/stream diatur di Pengaturan.

**Alat**

- Segmented: **Shell | Eval JS | Aksi** (Management allowlist).
- Input multiline mono + Jalankan; chip snippet favorit dan riwayat (bottom sheet).
- Output per perintah sebagai kartu lipat: perintah, durasi, exit code berwarna, salin.
- Terminal PTY penuh tersedia lewat 'Buka terminal interaktif'.

**Pengaturan** (dikelompokkan): Tampilan · Keamanan (kunci app, biometrik aksi destruktif, FLAG\_SECURE) · Konsol & Log · Notifikasi · Server default · Tentang & Diagnostik (ekspor log crash, redaksi otomatis).

### 2.6 Prinsip interaksi

- Primer = FilledButton, sekunder = Tonal/Outlined, utilitas = TextButton; maksimal 1 primer terlihat per layar.
- Destruktif: merah, di belakang `ConfirmSheet`, tidak berdekatan dengan tombol primer biasa.
- Status selalu ikon/pill **plus label** (tidak hanya warna).
- Snackbar dengan **Undo** untuk aksi reversibel (hapus snippet/profil).
- Draft form tersimpan otomatis agar tidak hilang saat rotasi/keyboard.

### 2.7 Pesan error manusiawi (contoh)

| Teknis | Pesan untuk user | Tombol |
| --- | --- | --- |
| `ECONNREFUSED /tmp/x.sock` | Bot tidak mendengarkan di jalur yang dipilih. | Deteksi ulang · Ubah jalur |
| Host key mismatch | **Kunci server berubah.** Bisa jadi server diinstal ulang, atau ada penyadapan. | Lihat fingerprint · Batal (tanpa 'abaikan') |
| Auth failed | Username atau kredensial salah. | Edit login |
| Timeout | Server tidak merespons dalam {n} dtk. | Coba lagi · Cek jaringan |
| Protokol tidak cocok | Versi helper bot terlalu lama. | Perbarui helper |

## 3. Arsitektur & Infrastruktur v2

### 3.1 Tech stack

- Kotlin 2.x, Jetpack Compose Material 3, Navigation Compose (type-safe routes), Lifecycle/StateFlow.
- **DI: Hilt** (menggantikan wiring manual di MainActivity/RouteContent).
- **Persistensi: Room** untuk profil (menggantikan blob Base64 satu-baris), **DataStore** untuk pengaturan, `EncryptedCredentialStore` (Keystore AES-256-GCM) untuk rahasia.
- SSH: sshj + BouncyCastle (tetap), dibungkus di modul sendiri.
- Konkurensi: Coroutines + Flow; WorkManager untuk health check.
- Lainnya: Biometric, kotlinx.serialization (ganti org.json), Timber (log dengan redaksi).
- Build: Gradle version catalog, JDK 17, R8 aktif di release, baseline profile.

### 3.2 Struktur modul

```
:app                     # MainActivity, NavHost, DI graph, tema
:core:designsystem       # tokens, Vea* components, ConnectionBar, ConfirmSheet
:core:common             # Result/AppError, dispatcher, redaksi, util waktu
:core:ssh                # SshClient, SshSession, ExecChannel, ShellChannel, HostKeyStore, SshjAdapter
:core:security           # CredentialStore, KeyManager (SSH key), BiometricGate
:core:data               # Room (ServerProfile, ActionHistory, Snippet), DataStore, repositories
:core:bot                # BotAdapter, JsonControlClient, SocketBridgeClient, BotDiscovery
:core:system             # SystemProbe, MetricsRepository
:feature:onboarding      # wizard + FingerprintCard
:feature:home            # Beranda
:feature:bot             # Bot + Kontrol lanjutan
:feature:logs            # Log
:feature:tools           # Shell, Eval, Aksi, Terminal PTY
:feature:settings        # Pengaturan, switcher server, kelola profil
:work                    # HealthCheckWorker, notifikasi
```

Aturan dependensi: `feature:*` → `core:*` saja; `feature` tidak saling impor; **hanya `core:ssh` yang mengimpor sshj**; `core:bot` tidak tahu UI.

### 3.3 Layering per fitur

```
UI (Compose) --events--> ViewModel --> UseCase --> Repository/Client
      ^                      |                         |
      +---- UiState (StateFlow, sealed) <--------------+
```

- Unidirectional data flow; `UiState` sealed (`Loading` / `Content` / `Error(AppError)` / `Offline(lastKnown)`).
- Efek satu kali (snackbar, navigasi) lewat `Channel`/`SharedFlow`.
- ViewModel tidak mengakses SSH langsung; selalu lewat use case/repository.

### 3.4 Session manager (inti perubahan)

```
SessionManager (singleton, per server aktif)
 |- state: StateFlow<ConnectionState>
 |    Idle, Connecting, Connected(latency), Reconnecting(attempt),
 |    Failed(AppError), HostKeyRequired(fingerprint)
 |- connect() / disconnect() / ensureConnected()
 |- openExec(cmd): ExecChannel      // multiplex di satu koneksi
 |- openShell(): ShellChannel
 +- keep-alive + backoff 1s>2s>5s>10s>30s, reset saat sukses
```

- Semua fitur (Beranda, Bot, Log, Alat) berbagi satu koneksi; tidak ada lagi koneksi singkat per operasi.
- `ConnectionBar` hanya mengamati `state` ini → satu sumber kebenaran status.
- Di background: tutup channel interaktif, putus koneksi setelah beberapa menit; `HealthCheckWorker` memakai koneksi singkat sendiri.

### 3.5 Subsistem Bot

```kotlin
interface BotAdapter {
  suspend fun hello(): BotInfo               // nama, versi protokol, capabilities
  suspend fun status(): BotStatus
  suspend fun targets(query: String?): List<Target>
  suspend fun send(target: TargetId, text: String)
  suspend fun broadcast(targets: List<TargetId>, text: String): Flow<Progress>
  suspend fun restart(); suspend fun stop()
  val events: Flow<BotEvent>
}
```

- Implementasi: `VeaJsonAdapter` (JSON control socket) dan `RawBridgeAdapter` (byte bridge). Transport dipilih otomatis dari capabilities; user hanya memilih manual di Advanced.
- **BotDiscovery**: perintah baca-saja lewat SSH → kumpulkan kandidat (`ls /tmp/*.sock /run/*.sock`, `ps` node, tmux sessions, env `CONSOLE_PIPE`) → beri skor → tampilkan untuk dikonfirmasi user. Hasil disimpan di profil (`botEndpoint`) dan divalidasi ulang saat gagal.
- **Versioning protokol**: handshake `hello` membawa `protocol: n` dan `capabilities[]`; UI menyembunyikan fitur yang tidak didukung dan menjelaskan alasannya.
- **Helper remote opsional**: app dapat meng-upload satu skrip (`socket-proxy.js`, checksum diverifikasi) ke `~/.vea/` lewat SSH setelah persetujuan user; tidak ada daemon.

### 3.6 Log engine

- `LogSource` (tmux, file, journal, custom) menghasilkan `Flow<LogLine>`; mode **stream** (`tail -F`, `journalctl -f`) bila didukung, fallback **poll**.
- Parser level (regex per sumber) → `LogLine(ts, level, text)`; ring buffer 5.000 baris; filter berjalan di Flow (debounce 200 ms).
- Perintah custom divalidasi `CommandValidator` (allowlist + blok pola destruktif) dan diredaksi sebelum tampil.

### 3.7 Penanganan error

- Hierarki `AppError` (Network, Auth, HostKey, Protocol, BotUnreachable, Validation, Unknown) dengan `userMessage`, `fixActions`, `technicalDetail` (disamarkan).
- Satu `ErrorMapper` di `core:common`; UI tidak pernah menampilkan stack trace mentah.

### 3.8 Data & keamanan

- Room: `ServerProfile`, `BotEndpoint`, `ActionHistory`, `Snippet`, `HostKeyPin`. Migrasi dari blob v1 lewat migrator sekali jalan.
- Rahasia: password & private key terenkripsi AES-256-GCM (Keystore); opsi `setUserAuthenticationRequired(true)` + `BiometricPrompt` untuk membuka kredensial.
- Pin disimpan terpisah dari profil; mengubah pin butuh biometrik & konfirmasi eksplisit.
- `SecretRedactor` dipakai pada semua output UI, log crash, dan ekspor.
- `allowBackup=false`, `networkSecurityConfig` ketat (app tidak butuh HTTP).

### 3.9 Pengujian & CI

- Unit: codec JSON, ANSI, validator, fingerprint, redaksi, ErrorMapper, parser BotDiscovery, parser log.
- Integrasi: **Apache MINA SSHD** sebagai server SSH palsu untuk SessionManager (connect, host key mismatch, reconnect, multiplex).
- UI: Compose preview + screenshot test (Paparazzi/Roborazzi); uji font 200% dan layar 360dp; a11y checks.
- CI (GitHub Actions): lint, detekt/ktlint, unit test, assembleDebug; release manual dengan keystore dari secret.

## 4. Rencana fase

| Fase | Isi | Hasil |
| --- | --- | --- |
| 0 | Refactor fondasi: Hilt, Room + migrator, version catalog, modularisasi bertahap, `AppError` | Basis kode bersih, tanpa perubahan visual besar |
| 1 | `SessionManager` + `ConnectionBar` + auto-connect | Satu koneksi, satu status |
| 2 | Onboarding wizard + `BotDiscovery` + SSH key + FingerprintCard | Setup ≤ 2 menit, bug socket hilang |
| 3 | Navigasi baru (4 tab, switcher, gear) + Beranda baru | Pengalaman inti selesai |
| 4 | Tab Bot (chat UI) + Kontrol lanjutan bergrup | Console jadi ramah |
| 5 | Log engine (stream, chip filter, sheet baris) + Alat (snippet, kartu output) | Debugging nyaman |
| 6 | Keamanan: ConfirmSheet, biometrik, riwayat aksi | Aksi destruktif aman |
| 7 | Notifikasi health check, widget/tile, i18n, a11y pass, polish | Rilis v2 |

## 5. Prompt untuk opencode

Cara pakai: tempel **Prompt Master** dulu agar agen memahami konteks, lalu jalankan **Prompt Fase** satu per satu (jangan sekaligus). Simpan dokumen ini di repo sebagai `docs/V2_SPEC.md` agar agen bisa merujuknya.

### 5.1 Prompt Master

```
Kamu adalah senior Android engineer (Kotlin, Jetpack Compose, arsitektur modular).

KONTEKS
Repo ini adalah app Android 'VEA Control Center' (package id.anargya.veacontrol): mengelola bot WhatsApp di VPS lewat SSH saja. Baca dulu seluruh docs/V2_SPEC.md (PRD v2, Desain v2, Arsitektur v2) dan kode yang ada, lalu pahami perbedaan antara kondisi sekarang (v1) dan target (v2).

ATURAN KERJA
1. Kerjakan HANYA fase yang saya minta. Jangan loncat fase.
2. Sebelum menulis kode, tulis rencana singkat: file yang dibuat/diubah/dihapus, dan risiko. Tunggu konfirmasi saya jika perubahan menyentuh lebih dari 15 file.
3. Pertahankan perilaku yang sudah jalan (host key pinning, enkripsi kredensial, validator perintah, redaksi rahasia). Jangan melemahkan keamanan.
4. sshj hanya boleh diimpor di modul core:ssh. UI/domain tidak boleh tahu sshj.
5. Semua warna lewat VeaColors/VeaTone; semua string UI lewat strings.xml (Indonesia default, English tersedia); tidak ada hardcode.
6. Tidak ada data palsu: tampilkan nilai nyata, skeleton, atau status eksplisit.
7. Setiap ViewModel mengekspos satu UiState sealed (Loading/Content/Error/Offline) dan efek sekali-jalan lewat Channel.
8. Error ditampilkan lewat AppError + ErrorMapper dengan pesan manusiawi; tidak ada stack trace mentah di UI.
9. Tambah/perbarui unit test untuk setiap logika baru. Jalankan ./gradlew :app:testDebugUnitTest dan :app:assembleDebug (atau modul terkait) sebelum menyatakan selesai; laporkan hasilnya jujur, termasuk yang gagal.
10. Commit kecil per langkah logis dengan pesan jelas. Jangan commit keystore/rahasia.
11. Jika spesifikasi ambigu atau bertentangan dengan kode, tanyakan satu pertanyaan ringkas daripada menebak.

FORMAT LAPORAN AKHIR TIAP FASE
- Ringkasan perubahan (poin)
- Daftar file penting yang berubah
- Cara menguji manual (langkah singkat)
- Hasil test/build
- Hal yang belum selesai / risiko

Balas 'SIAP' setelah selesai membaca, beserta ringkasan 5 baris pemahamanmu tentang v1 vs v2.
```

### 5.2 Prompt Fase 0 — Fondasi

```
FASE 0: Refactor fondasi (tanpa perubahan visual besar).

Tugas:
1. Pindahkan dependensi ke Gradle version catalog (libs.versions.toml).
2. Tambahkan Hilt; hapus wiring manual ViewModel di MainActivity/RouteContent, ganti dengan @HiltViewModel dan modul DI.
3. Ganti penyimpanan profil blob Base64 satu-baris dengan Room (entity ServerProfile, HostKeyPin). Buat migrator sekali-jalan yang membaca blob v1 lalu menulis ke Room tanpa kehilangan credentialRef dan pin.
4. Buat modul :core:common berisi AppError (Network, Auth, HostKey, Protocol, BotUnreachable, Validation, Unknown), ErrorMapper, dan dispatcher provider.
5. Mulai modularisasi: pindahkan core/ssh ke :core:ssh dan designsystem ke :core:designsystem (modul lain bertahap di fase berikutnya).
6. Ganti org.json dengan kotlinx.serialization di kode produksi.

Kriteria selesai: semua test lama lulus; app berjalan identik; migrasi data v1 ke Room teruji dengan unit test; tidak ada import sshj di luar :core:ssh.
```

### 5.3 Prompt Fase 1 — SessionManager

```
FASE 1: SessionManager + ConnectionBar + auto-connect.

Tugas:
1. Buat SessionManager singleton untuk server aktif dengan StateFlow<ConnectionState>: Idle, Connecting, Connected(latencyMs), Reconnecting(attempt), Failed(AppError), HostKeyRequired(fingerprint).
2. Semua operasi (exec, shell, bot bridge, probe sistem, log) memakai SATU koneksi SSH dan membuka channel baru di atasnya. Hapus pola 'koneksi baru per operasi' di RemoteViewModel dan tempat lain.
3. Auto-reconnect dengan backoff 1s,2s,5s,10s,30s; reset saat sukses; berhenti saat app di background lebih dari 2 menit.
4. Komponen ConnectionBar (Compose) di top bar: titik status + label + latensi; ketuk membuka sheet detail dengan tombol Sambungkan ulang.
5. Auto-connect saat app dibuka bila kredensial tersimpan; jika host key belum dipin, arahkan ke layar konfirmasi fingerprint (tetap hard-fail bila berubah).
6. Tes integrasi memakai Apache MINA SSHD: connect, host key belum dipin, host key berubah (harus gagal), reconnect setelah server dimatikan, multiplex 3 channel bersamaan.

Kriteria selesai: tidak ada pembuatan koneksi SSH di luar SessionManager; semua layar membaca status koneksi dari satu sumber.
```

### 5.4 Prompt Fase 2 — Onboarding & Discovery

```
FASE 2: Onboarding wizard + BotDiscovery + SSH key.

Tugas:
1. Modul :feature:onboarding dengan wizard 4 langkah (Server, Login, Verifikasi server, Temukan bot) memakai StepIndicator. Dukungan tempel 'user@host:port' dari clipboard.
2. Auth SSH key: impor key (OpenSSH/PEM, passphrase opsional) dan generate ed25519; simpan terenkripsi Keystore lewat KeyManager. Password tetap didukung.
3. FingerprintCard: tampilkan SHA256 fingerprint besar, dikelompokkan agar mudah dibandingkan, tombol 'Percaya & Pin'. Fingerprint berubah = layar peringatan merah tanpa opsi bypass.
4. BotDiscovery di :core:bot: jalankan perintah baca-saja via SSH (ls /tmp/*.sock /run/*.sock, ps proses node, tmux ls, env CONSOLE_PIPE), parse, beri skor, tampilkan kandidat. User memilih/konfirmasi. Simpan sebagai botEndpoint di profil.
5. Setelah memilih, tampilkan checklist tes bertahap: SSH, Bot terdeteksi, Console (hello+capabilities), Log. Transport dipilih otomatis dari capabilities.
6. Pengaturan lanjutan (socket path manual, transport) hanya sebagai fallback dengan penjelasan satu kalimat per field.
7. Unit test untuk parser discovery (fixture output nyata dan edge case: tidak ada socket, banyak socket, permission denied).

Kriteria selesai: pada VPS dengan bot default, user selesai setup tanpa mengetik socket path; error ECONNREFUSED lama tidak muncul pada alur normal.
```

### 5.5 Prompt Fase 3 — Navigasi & Beranda

```
FASE 3: Navigasi baru + Beranda.

Tugas:
1. NavigationBar 4 tab: Beranda, Bot, Log, Alat (ikon + label selalu tampil). Hapus tab Servers & Settings dari bottom bar.
2. Top bar: ServerSwitcher (bottom sheet berisi daftar server + status + tambah/kelola), ConnectionBar, ikon Pengaturan.
3. Beranda: StatusHero (status bot, uptime, tombol Restart & Lihat log), kartu Sumber daya (MetricTile + sparkline dari polling nyata 5 menit), Info server (collapsible), Aktivitas terakhir (dari ActionHistory).
4. Offline: satu ErrorCard dengan aksi (Coba lagi/Cek jaringan/Detail); konten tampil abu-abu dengan data terakhir + cap waktu. Hapus pola 'Unavailable' berulang.
5. Pull-to-refresh + auto-refresh sesuai pengaturan, hanya saat layar terlihat.
6. Tambah komponen EmptyState, ErrorCard, StatusHero. Perbarui token (tambah Info biru), cek kontras AA, tambahkan lint/detekt rule yang melarang colorScheme.error mentah.
7. Semua string ke strings.xml; uji 360dp dan font scale 200%.

Kriteria selesai: pengguna dengan server tersimpan melihat status bot di Beranda tanpa menekan tombol apa pun.
```

### 5.6 Prompt Fase 4 — Tab Bot

```
FASE 4: Tab Bot (pengganti Console) + Kontrol lanjutan.

Tugas:
1. Definisikan interface BotAdapter (hello, status, targets(query), send, broadcast: Flow<Progress>, restart, stop, events) dan implementasi VeaJsonAdapter + RawBridgeAdapter di atas koneksi SessionManager.
2. UI Bot: ringkasan (dapat dilipat), daftar target dengan pencarian + chip filter (Semua/Grup/Pribadi) + multi-select, MessageComposer di bawah dengan imePadding(), lampiran media, broadcast bila lebih dari 1 target dipilih.
3. Event incoming/broadcast-progress tampil sebagai feed ala chat (ChatBubble), bukan transkrip mentah. Mode terminal mentah hanya di menu titik tiga untuk RawBridge.
4. Auto-connect saat tab dibuka; EmptyState bila bot tidak terdeteksi dengan tombol 'Deteksi ulang'.
5. Kontrol lanjutan: 16 area lama dikelompokkan jadi 4 bagian (Akses & keamanan, Konten & otomasi, Grup, Sistem) dengan pencarian global. Sembunyikan area yang tidak didukung capabilities dan jelaskan alasannya.
6. Tes: adapter dengan fake socket, urutan event, timeout RPC, broadcast progress.

Kriteria selesai: kirim pesan ke satu target maksimal 3 ketukan dari Beranda; toolbar lama yang menumpuk sudah hilang.
```

### 5.7 Prompt Fase 5 — Log & Alat

```
FASE 5: Log engine + tab Log + tab Alat.

Tugas:
1. LogSource (tmux, file, journal, custom) menghasilkan Flow<LogLine>; mode stream (tail -F / journalctl -f) bila didukung, fallback poll. Ring buffer 5.000 baris; filter teks dan level berjalan di Flow dengan debounce 200 ms; parser level per sumber.
2. UI Log: chip sumber, kolom cari, chip level, baris berwarna per level, ketuk baris membuka sheet (Salin, Bagikan, Filter dari baris ini), FAB 'Ke bawah' saat user scroll ke atas, indikator Live, Jeda/Lanjut.
3. Tab Alat dengan segmented Shell | Eval JS | Aksi. Output sebagai kartu lipat (perintah, durasi, exit code berwarna, salin). Snippet favorit (Room) sebagai chip dan riwayat sebagai bottom sheet.
4. Aksi = Management allowlist lama; tetap re-validate argv sebelum eksekusi dan blok pola destruktif.
5. Terminal PTY lama tersedia lewat 'Buka terminal interaktif' di tab Alat.
6. Redaksi rahasia pada semua output sebelum tampil/salin/bagikan.

Kriteria selesai: log live tanpa lag pada 5.000 baris; memfilter ERROR dan menyalin satu baris butuh maksimal 3 ketukan.
```

### 5.8 Prompt Fase 6 — Keamanan aksi

```
FASE 6: Konfirmasi bertingkat, biometrik, riwayat aksi.

Tugas:
1. ConfirmSheet reusable: ringkasan dampak; untuk Stop wajib mengetik nama bot; lalu BiometricPrompt (fallback PIN perangkat) bila diaktifkan di Pengaturan.
2. Tabel ActionHistory di Room: waktu, server, aksi, hasil, durasi; tampil di Beranda ('Aktivitas terakhir') dan layar riwayat penuh; tanpa menyimpan rahasia.
3. Opsi kunci app (biometrik saat dibuka) dan FLAG_SECURE di Pengaturan > Keamanan.
4. Mengubah pin host key butuh biometrik + konfirmasi eksplisit.
5. Audit: pastikan tidak ada jalur eksekusi aksi destruktif yang melewati ConfirmSheet (tambahkan test/arsitektur check).

Kriteria selesai: Restart/Stop/aksi allowlist destruktif tidak dapat dijalankan tanpa melewati ConfirmSheet.
```

### 5.9 Prompt Fase 7 — Notifikasi & polish

```
FASE 7: Notifikasi, widget, i18n, aksesibilitas, rilis.

Tugas:
1. HealthCheckWorker (WorkManager, interval minimal 15 menit, dapat dimatikan per server): koneksi SSH singkat, cek bot/SSH/RAM/disk, kirim notifikasi hanya saat status berubah ke buruk (deep link ke Beranda). Minta izin POST_NOTIFICATIONS dengan penjelasan.
2. Quick Settings tile atau widget: status + tombol Restart (tetap melewati ConfirmSheet).
3. i18n: Indonesia (default) + English; audit seluruh string hardcode.
4. Aksesibilitas: target sentuh minimal 48dp, contentDescription, kontras AA, font scale 200%, TalkBack walkthrough.
5. Baseline profile, R8, ukur cold start (target 1,5 dtk atau kurang), CI GitHub Actions (lint, detekt/ktlint, unit test, assembleDebug).
6. Perbarui README + docs/V2_SPEC.md sesuai implementasi akhir.

Kriteria selesai: semua kriteria fase sebelumnya tetap lulus; checklist QA manual dilampirkan di laporan.
```

### 5.10 Tips

- Jika agen mulai melebar, balas: 'Berhenti. Kembali ke ruang lingkup FASE N; hal di luar lingkup simpan sebagai TODO.'
- Minta agen menulis `docs/DECISIONS.md` untuk tiap keputusan arsitektur yang menyimpang dari spesifikasi ini.
- Setelah tiap fase, uji di perangkat nyata (layar kecil + font besar) sebelum lanjut.
