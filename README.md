# Gemini CLIM (Mobile)

**Gemini CLIM** is a lightweight, standalone Android application that wraps Google's official **Gemini CLI** inside a clean, mobile-friendly chat interface. Built on a stripped-down `termux-app` base, it lets you read, edit, and manage local Android project files directly from your phone — without manual terminal commands or API keys.

> **Status:** 🚧 Active Development (Phase 1 — Base Build & UI)

---

## Key Features

- **No API Keys Required:** Authenticates directly via **Sign in with Google (OAuth)** using your existing Gemini Code Assist / Gemini Pro limits.
- **Native-Style Mobile UI:** Replaces the raw black terminal with a clean, dark-themed chat interface featuring code blocks and one-tap file-change approvals.
- **Direct Local File Access:** Select any project folder in `/sdcard` and let Gemini inspect, edit, and organize files locally.
- **Model Switcher & Stats:** Switch between available models (Pro, Flash, Preview) and check session usage (`/stats`) from the top bar.
- **Lightweight Footprint:** Strips out unnecessary Linux toolchains (`proot`, compilers, docs, caches) to keep storage (~300–400 MB) and RAM usage minimal.
- **Fallback Terminal:** Includes a hidden toggle in settings to access the underlying terminal whenever needed for debugging.

---

## Architecture

1. **Core Base:** Forked and stripped-down `termux-app` (`arm64-v8a`) providing a native Android environment for Node.js.
2. **Backend Engine:** Auto-installs `nodejs-lts` and `@google/gemini-cli` on first launch, connected via a lightweight local `bridge.js` server.
3. **Frontend UI:** Custom HTML/CSS/JS interface rendered in an Android `WebView` (`app/src/main/assets/ui/`).

---

## Development Roadmap

- [x] Repository setup & app rebranding (`Gemini CLIM`)
- [ ] Phase 1: Automated GitHub Actions APK build (`arm64-v8a`)
- [ ] Phase 2: Auto-setup script (`setup.sh`) & local CLI bridge (`bridge.js`)
- [ ] Phase 3: Custom mobile Chat UI, Folder Picker & Model Switcher
- [ ] Phase 4: On-device testing & memory optimization

---

## Building

APKs are built automatically via **GitHub Actions** (`.github/workflows/build-clim.yml`). Every push generates a debug `arm64-v8a` APK under the **Actions → Artifacts** tab.

---

## License

This project is a fork of [termux/termux-app](https://github.com/termux/termux-app) and is licensed under the **GNU General Public License v3.0 (GPLv3)**.
