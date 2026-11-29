# VEA Control Center
## Product Requirements Document (PRD)

**Product:** VEA Control Center  
**Platform:** Android  
**Language:** Kotlin  
**UI Framework:** Jetpack Compose  
**Architecture:** Native Android + SSH  
**Design Direction:** Modern Server Management Console

---

## 1. Product Overview

VEA Control Center adalah aplikasi Android untuk mengelola VPS, server Linux, dan proses aplikasi yang berjalan di dalamnya melalui koneksi SSH.

Aplikasi dirancang sebagai remote management console yang memungkinkan pengguna memantau server, mengelola beberapa bot, membaca log, dan menjalankan perintah secara langsung dari perangkat Android.

Aplikasi harus bersifat generic dan tidak dikunci pada satu bot, satu VPS, maupun satu jenis aplikasi.

VEA merupakan salah satu contoh penggunaan, bukan identitas yang harus ditanam permanen dalam sistem.

## 2. Product Goals

- Mengelola beberapa server melalui satu aplikasi.
- Memantau status koneksi SSH dan layanan di server.
- Mengontrol proses aplikasi menggunakan tmux.
- Mendukung interactive console melalui Unix Domain Socket.
- Melihat log server secara praktis.
- Mengirim perintah ke console jarak jauh.
- Menyediakan antarmuka yang modern dan mudah digunakan.
- Menyimpan kredensial dengan aman.

## 3. Target Users

- Developer yang mengelola VPS.
- Administrator Linux.
- Pengelola bot WhatsApp berbasis Baileys.
- Pengguna yang menjalankan aplikasi Node.js atau Python pada VPS.
- Pengguna yang membutuhkan remote monitoring melalui Android.

## 4. Core Features

### 4.1 Server Management

Pengguna dapat menambahkan beberapa server dengan konfigurasi:

- Server name
- Hostname / IP address
- SSH port
- Username
- Authentication method
- Password atau private key
- SSH host fingerprint
- Default working directory

Fitur:
- Add, edit, delete server.
- Test SSH connection.
- Connect / disconnect.
- Connection status.
- Last connected timestamp.
- Per-server configuration.

### 4.2 Server Dashboard

Menampilkan ringkasan kondisi server:

- SSH connection status.
- CPU utilization.
- RAM usage.
- Disk usage.
- System uptime.
- Operating system.
- Hostname.
- Network information jika tersedia.

Informasi resource harus diambil dari server melalui perintah Linux yang sesuai.

Jika informasi belum tersedia, tampilkan unavailable, bukan angka simulasi.

### 4.3 Application / Bot Management

Sistem pengelolaan aplikasi harus generic.

Setiap aplikasi dapat dikonfigurasi dengan:

- Application name.
- Server reference.
- tmux session name.
- Process name atau PID detection command.
- Working directory.
- Start command.
- Stop command.
- Restart command.
- Status detection command.
- Optional health-check command.

Contoh konfigurasi:

Application: VEA  
tmux session: vea  
Working directory: /home/user/vea  
Process: node  
Console socket: /tmp/vea-console.sock

Fitur:
- View application status.
- Start / stop / restart.
- Attach ke tmux session jika diperlukan.
- Melihat uptime proses.
- Melihat status console.
- Menambahkan beberapa aplikasi dalam satu server.

### 4.4 Interactive Console

Fitur utama aplikasi.

Console menggunakan Unix Domain Socket yang tersedia pada server.

Contoh:
`/tmp/vea-console.sock`

Aplikasi Android harus dapat mengirim input dan menerima output dari console tersebut.

Persyaratan:
- Interactive input.
- Streaming output.
- Auto-scroll.
- Command history.
- Copy output.
- Clear terminal view.
- Connection state.
- Reconnect handling.
- Terminal-like monospace interface.

Gunakan SSH Exec channel sebagai transport untuk menjalankan remote socket proxy jika diperlukan.

Jangan mengasumsikan Unix Domain Socket dapat diakses langsung melalui SSH tanpa mekanisme proxy.

### 4.5 Logs Viewer

Sumber log dapat dikonfigurasi berdasarkan:
- tmux capture-pane.
- Log file.
- systemd journal.
- Custom command.

Fitur:
- Live log streaming atau polling.
- Pause / resume.
- Auto-scroll.
- Search log.
- Filter berdasarkan level.
- Copy log.
- Clear tampilan lokal.

Warna:
- INFO: neutral.
- SUCCESS: green.
- WARNING: amber.
- ERROR: red.
- DEBUG: muted.

Log viewer harus tetap berfungsi tanpa mengganggu sesi console interaktif.

### 4.6 SSH Connection Manager

Gunakan library SSH yang mendukung:
- SSH authentication.
- Exec channel.
- PTY jika diperlukan.
- SFTP jika diperlukan.
- Host key verification.
- Connection timeout.
- Reconnection handling.

Jangan menonaktifkan pemeriksaan host key.

### 4.7 Settings

Pengaturan:
- Theme.
- Terminal font size.
- Terminal font family.
- Auto-scroll.
- Log refresh interval.
- Connection timeout.
- Keep screen awake.
- Default server.
- Security settings.

## 5. Navigation Structure

Bottom navigation:

1. Dashboard
2. Servers
3. Applications
4. Console
5. Settings

Logs dapat diakses dari halaman detail server atau aplikasi.

Setiap halaman detail harus memiliki navigasi yang konsisten dan tidak membuat pengguna kehilangan konteks server yang sedang dipilih.

## 6. UI / UX Design Requirements

Design philosophy: Modern Server Management Console.

Visual direction:
- Dark-first interface.
- Graphite background.
- Subtle surface elevation.
- Thin borders.
- Emerald accent.
- Clear status indicators.
- Minimal gradients.
- No excessive glassmorphism.
- No oversized decorative cards.
- No generic Material 3 default appearance.

Typography:
- Inter / Geist Sans untuk UI.
- JetBrains Mono untuk terminal dan log.

Color tokens:
- Background: #0B0D10
- Surface: #12161C
- Elevated Surface: #191F27
- Border: #252D38
- Primary Accent: #39D98A
- Warning: #F5B942
- Error: #F06464
- Primary Text: #F1F5F9
- Secondary Text: #8994A3

Design harus mendukung light theme sebagai opsi tambahan, tetapi dark theme menjadi default.

## 7. Security Requirements

- Gunakan Android Keystore untuk perlindungan credential.
- Hindari menyimpan password dalam plaintext.
- Jangan menampilkan password di UI atau log.
- Validasi SSH host fingerprint.
- Sediakan disconnect dan credential deletion.
- Jangan mengirim credential ke layanan eksternal.
- Hindari command injection pada command builder.
- Jangan menjalankan perintah destruktif tanpa konfirmasi pengguna.

## 8. Technical Architecture

Platform:
- Kotlin
- Jetpack Compose
- Material 3 sebagai fondasi komponen, bukan batasan visual.
- Android Keystore.
- Room untuk konfigurasi lokal.
- DataStore untuk preferensi aplikasi.
- Coroutine dan Flow untuk operasi asynchronous.
- SSH library yang sesuai dan terpelihara.

Architecture:
- MVVM.
- Repository pattern.
- Dependency injection.
- Feature-based package structure.

Suggested modules:
- core/designsystem
- core/ssh
- core/security
- core/database
- feature/dashboard
- feature/servers
- feature/applications
- feature/console
- feature/logs
- feature/settings

## 9. Connection States

Pisahkan status berikut:
- SSH: Connected / Disconnected / Connecting.
- Socket: Connected / Disconnected / Error.
- tmux: Running / Missing / Unknown.
- Process: Running / Stopped / Unknown.
- Application health: Healthy / Degraded / Unknown.

Jangan menyimpulkan status bot hanya dari koneksi SSH.

## 10. MVP Scope

Prioritas tahap pertama:

1. Server configuration.
2. SSH password authentication.
3. SSH host key verification.
4. Server connection dashboard.
5. tmux session status.
6. Application process status.
7. Interactive socket console.
8. tmux log viewer.
9. Secure credential storage.

Tahap selanjutnya:
- Private key authentication.
- Live resource monitoring.
- Multiple application profiles.
- Advanced log filtering.
- SFTP file browser.
- Push notifications.
- Background monitoring.

## 11. Non-Goals

Untuk versi awal, aplikasi tidak perlu:
- Menjadi full Linux desktop environment.
- Menggantikan terminal emulator profesional.
- Menjadi Docker orchestration platform.
- Mengelola seluruh konfigurasi Linux.
- Memiliki cloud backend sendiri.
- Mengharuskan server menjalankan agent khusus untuk fitur SSH dasar.

## 12. Acceptance Criteria

Aplikasi dianggap memenuhi MVP apabila:

- Pengguna dapat menambahkan dan menghapus server.
- Pengguna dapat terhubung menggunakan SSH.
- Host key diverifikasi.
- Status server ditampilkan berdasarkan data aktual.
- Pengguna dapat melihat status tmux dan proses aplikasi.
- Pengguna dapat berinteraksi dengan Unix Domain Socket melalui SSH.
- Pengguna dapat membaca log.
- Aplikasi dapat menangani koneksi terputus.
- Credential tidak disimpan dalam plaintext.
- UI tetap responsif ketika operasi SSH berjalan.
- Tidak ada data monitoring palsu atau hardcoded.

---

**Product principle:** VEA Control Center should feel like a professional infrastructure control panel, not a generic SSH terminal wrapped in an Android application.
