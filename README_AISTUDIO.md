# Termux AI Studio (Patch Overlay untuk zhakejs/termux-app)

Arsip ini berisi seluruh file modifikasi final untuk mengubah fork `termux-app` menjadi **Termux AI Studio** (`com.termux.aistudio`) tanpa merusak inti terminal Termux.

## Fitur Final yang Dikunci
1. **Identitas & Isolasi Paket (`com.termux.aistudio`)**:
   - Bisa diinstal berdampingan dengan Termux resmi tanpa bentrok.
   - `namespace "com.termux"` tetap dipertahankan agar referensi `com.termux.R` bebas error Gradle.
   - Mendukung kompilasi bootstrap kustom `com.termux.aistudio` via `.github/workflows/build_custom_bootstrap.yml`.
2. **Layar Belah Internal dalam 1 APK (45% Atas / 55% Bawah)**:
   - Bekerja mulus di HP yang tidak mendukung split-screen bawaan Android.
   - **1 Jendela Percakapan Gabungan** (mirip grup chat) untuk melihat semua pesan Boss, rencana, dan koreksi lintas-AI tanpa loncat-loncat tab.
   - Tombol **Web/Login** untuk login akun web resmi (Google/DeepSeek/Claude/ChatGPT) tanpa API key/token, dengan penyamaran User-Agent Chrome Android & `CookieManager` permanen.
3. **Mode Sidang AI Gantian & Hemat RAM (< 1 GB)**:
   - Auto-Sleep 3-tingkat: hanya 1 AI yang aktif pada gilirannya; tab lain otomatis *pause* & *deep sleep* (`about:blank`).
   - Saklar cepat **Sidang: ON** (semua AI pengaudit yang dicentang ikut berkomentar & mengoreksi bergantian sebelum dieksekusi) vs **Mode Cepat** (langsung estafet Perencana -> Eksekutor).
   - **Auto-Detect Model** sesuai akun yang login (Gemini Neon Tinggi, Gemini Neon Tugas, DeepSeek DeepThink R1, dll.).
4. **Quick-Trigger Bar Sinkron Otomatis**:
   - Pintasan sekali tap (`hzsmart`, `UUpdate`, `MVupdate`, skrip `~/bin`, `$HOME`, & pin kustom).
   - Terikat langsung ke file/folder asli di Termux; jika dihapus dari Termux, tombol otomatis hilang.
5. **Kesadaran Konteks Termux, Auto-Typing, & Self-Healing 5x**:
   - Otomatis membaca direktori aktif, riwayat perintah terakhir, dan daftar paket terinstal agar AI tahu apa yang sudah ada.
   - `@JavascriptInterface` dengan pemblokir perintah destruktif (`rm -rf`, `mkfs`, `dd`, fork bomb), pelacak `EXIT_CODE:$?`, perbaikan mandiri hingga 5x lintas-AI, tombol **STOP** (Kill Switch `Ctrl+C`), dan tombol **Clip** untuk menjalankan kode salinan dari APK AI luar.

## Cara Pasang & Push ke GitHub (dari Termux)
```bash
git clone https://github.com/zhakejs/termux-app.git
cd termux-app
git checkout -b aistudio
unzip -o /sdcard/Download/termux-ai-studio-v1.zip -d .
chmod +x scripts/setup_aistudio_isolation.sh
git add .
git commit -m "feat: add Termux AI Studio split-UI, Sidang AI, Quick-Trigger Bar, and CI workflows"
git push -u origin aistudio
```

## Urutan Build di GitHub Actions
1. **(Wajib untuk side-by-side penuh):** Jalankan workflow **Build Custom Termux Bootstrap (com.termux.aistudio)** dulu (pilih `target_arch: aarch64`) hingga Release `bootstrap-aistudio-v1` selesai dibuat.
2. Jalankan workflow **Build Termux AI Studio APK** (pilih `use_custom_bootstrap: true` untuk side-by-side dengan bootstrap kustom, atau `isolate_package: false` untuk uji cepat dengan bootstrap resmi).
3. Unduh file `.apk` dari bagian **Artifacts** lalu instal di HP.
