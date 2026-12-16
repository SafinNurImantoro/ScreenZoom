# PLAN.md — ScreenZoom Overlay (Android)

> Single source of truth untuk arsitektur, keputusan desain hasil `/grill-me`, dan checklist milestone **ScreenZoom Overlay** (`com.safin.screenzoom`).

---

## Ringkasan Keputusan Desain

| Aspek | Keputusan |
| :--- | :--- |
| **Distribusi** | Sideload APK (pribadi / teman) |
| **Engine Zoom** | `AccessibilityService` + `MagnificationController` (`canControlMagnification="true"`) |
| **Tipe Window Overlay** | `TYPE_ACCESSIBILITY_OVERLAY` (1x tajam di atas game fullscreen, tanpa `SYSTEM_ALERT_WINDOW`) |
| **Izin** | Accessibility Service (+ panduan *Allow restricted settings* Android 13+), `POST_NOTIFICATIONS` (API 33+), `FOREGROUND_SERVICE_SPECIAL_USE` (API 34+), Battery Optimization *Unrestricted* (anjuran) |
| **UX Zoom** | Fullscreen Zoom (`1.5x`–`5.0x`, default masuk `2.0x`, step `0.5x`), floating bubble *auto-snap* + *auto-fade* 3s, **1-Finger Pan Lock + Pinch-to-Zoom + Double-Tap Reset** |
| **Tech Stack** | Full Kotlin + Android XML (ViewBinding + Material 3), `minSdk 26`, `compileSdk/targetSdk 35`, Gradle Kotlin DSL + JDK 17 |

## Diagram Arsitektur

![ScreenZoom Overlay Architecture](docs/architecture/screenzoom-stack-diagram.png)

- Versi interaktif HTML: `docs/architecture/screenzoom-stack-diagram.html`
- Versi PNG Dark: `docs/architecture/screenzoom-stack-diagram-dark.png`

---

## Checklist Milestone (1 Milestone = 1 Chat)

### Milestone 1 — Project Scaffold, Permission Wizard & Foreground Keep-Alive
- [x] Setup Gradle Kotlin DSL (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `local.properties`, `.gitignore`) dengan JDK 17 & Android SDK 35
- [x] Konfigurasi `AndroidManifest.xml` & `res/xml/accessibility_service_config.xml` (`canControlMagnification="true"`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`)
- [x] Implementasi `ScreenZoomApp.kt`, `ServiceBus.kt`, `KeepAliveService.kt` (Foreground Service + notifikasi kontrol cepat *Show/Hide* & *Stop*)
- [x] Implementasi `PermissionHelper.kt`, `MainActivity.kt`, dan `activity_main.xml` (Setup Wizard izin real-time + kartu panduan *Allow restricted settings* Android 13+ + tombol Mulai/Berhenti)
- [x] Stub awal `ZoomAccessibilityService.kt` agar layanan langsung terdeteksi di Pengaturan Aksesibilitas
- [x] Verifikasi `gradlew.bat testDebugUnitTest assembleDebug` lulus 100%

### Milestone 2 — Core Zoom Engine & Floating Bubble (`TYPE_ACCESSIBILITY_OVERLAY`)
- [x] Implementasi `data/ZoomState.kt` & `domain/ZoomMath.kt` (clamp skala/pusat, pan 1:1, *edge snap*)
- [x] Implementasi penuh `service/ZoomAccessibilityService.kt` (`MagnificationController` API 26–32 & `MagnificationConfig` API 33+, adaptif Portrait <-> Landscape, auto-reset `1.0x` saat unbind/destroy)
- [x] Implementasi `overlay/OverlayController.kt`, `overlay/FloatingBubbleView.kt` (drag, *auto-snap* tepi, *auto-fade* 3 detik), dan `overlay/ZoomControlBarView.kt` (`-`, badge level zoom, `+`, `Reset/Tutup`)
- [x] Verifikasi build & unit test `ZoomMathTest` awal

### Milestone 3 — 1-Finger Pan Lock, Pinch-to-Zoom & Gaming Edge-Case Hardening
- [x] Implementasi `overlay/PanLockOverlayView.kt` (1-finger smooth pan tanpa animasi lag, 2-finger `ScaleGestureDetector`, double-tap reset `1.0x`, indikator tepi tipis aktif)
- [x] Sinkronisasi penuh tombol notifikasi `KeepAliveService` (*Show/Hide Bubble* & *Stop*) <-> `OverlayController`
- [x] BroadcastReceiver `ACTION_SCREEN_OFF` untuk auto-reset zoom saat layar mati
- [x] Uji rotasi layar Portrait <-> Landscape & *display cutout*

### Milestone 4 — Unit Tests, Device QA & Release Sideload APK
- [x] Lengkapi `ZoomMathTest.kt` (50 test) & `ServiceBusTest.kt` (7 test) untuk seluruh kasus batas (*portrait/landscape*, *reverse-landscape cutout*, clamping, pan/pinch berantai, snap & control bar, presisi floating-point)
- [x] Build & verifikasi `app-debug.apk` & `app-release.apk` (`v1.0.0`, R8 minified + shrunk, signed siap sideload) serta susun checklist QA perangkat di atas game *landscape fullscreen* pada `README.md` (`adb devices` kosong saat build)
- [x] Audit konsumsi RAM/CPU, *hot-path* 60fps, potensi *leak*, ProGuard/R8, & ukuran APK (`app-debug.apk` 5,77 MB vs `app-release.apk` 1,65 MB)
- [x] Tulis `README.md` panduan instalasi sideload untuk teman (termasuk *Allow restricted settings* & *Battery Unrestricted*)
