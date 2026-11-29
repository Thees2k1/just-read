---
trigger: always_on
---

# Android Toolchain & Docs Rules

## Environment Discovery
- When inspecting the active machine's Android toolchain (SDK, `android` CLI, `adb`, `avdmanager`, AVDs, or project build predictions), prefer `ammo android doctor --json` when `ammo` is available; fall back to `.\.script\android-doctor.ps1` (Windows) or `./.script/android-doctor.sh` (Linux/macOS).

## Documentation Boundary
- **Internal engineering & QA docs:** Store in `notes/` (and shared team templates/TES specs in `notes/shared/test-env-specs/`).
- **Public product docs:** Store in `website/src/content/docs/` (Astro site). Never place internal TES files, ADRs, or local AVD configs inside `website/src/content/docs/`.
- **Public screenshots:** Store public app screenshots in `website/public/screenshots/` as the single source of truth shared by Astro (`/screenshots/...`) and `README.md` (`./website/public/screenshots/...`).
- **Public repo sanitization:** Never write local OS usernames, absolute home-directory paths (e.g. `C:\Users\<name>\...` or `/home/<name>/...`), physical device ADB serial numbers, or personal disk usage figures into `notes/` or other tracked files. Use placeholders such as `~/.android/...`, `C:\Users\<user>\...`, and `<device-serial>`.

## Cross-OS Build, Signing & ADB Guardrails
- **Windows PowerShell ADB screenshots:** Never use `adb exec-out screencap -p > file.png` in PowerShell (text redirection corrupts PNG binaries). Always capture via `adb shell screencap -p /sdcard/tmp.png`, `adb pull`, and `adb shell rm`.
- **Gradle wrapper executable bit:** Ensure `gradlew` stays executable (`100755` in Git, `chmod +x gradlew` in Linux CI workflows) when committing from Windows.
- **Keystore properties parsing:** Keep `keystore.properties` parsing as raw UTF-8 `key=value` lines (not `java.util.Properties.load()`) so passwords containing backslashes or special characters are never mangled, and never wrap values in quotes.
