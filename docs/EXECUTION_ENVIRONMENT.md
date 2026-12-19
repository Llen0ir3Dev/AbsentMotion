# AbsentMotion AI — Execution Environment

## Environment verification (Task 003, Phase A)

This document records the actual execution environment discovered during Task 003.

## Detection

OpenCode runs inside an **Alpine Linux PRoot distribution on Termux (Android)**, NOT in a remote cloud container.

### Evidence

| Command | Result |
|---------|--------|
| `uname -a` | `Linux localhost 6.17.0-PRoot-Distro #1 SMP PREEMPT_DYNAMIC ... aarch64 Linux` |
| `cat /etc/os-release` | `NAME="Alpine Linux"`, `VERSION_ID="3.24.4"`, `PRETTY_NAME="Alpine Linux v3.24"` |
| `whoami` / `id` | `root`, groups include Android AIDs (`aid_u0_a371_cache`, `aid_all_a371`) |
| `command -v termux-info` | `/data/data/com.termux/files/usr/bin/termux-info` |
| `command -v proot` | `/data/data/com.termux/files/usr/bin/proot` |
| `command -v proot-distro` | `/data/data/com.termux/files/usr/bin/proot-distro` |
| `HOME` | `/root` |
| `PREFIX` | (empty) |

The presence of `termux-info`, `proot`, and `proot-distro` in `/data/data/com.termux/files/usr/bin/`, combined with Android AID groups in `id` output and the `PRoot-Distro` kernel string, confirms execution inside a PRoot Linux distribution hosted by Termux on an Android device.

## Android storage access

Shared storage **is accessible** from the PRoot distribution via Termux storage bindings:

| Path | Status |
|------|--------|
| `/sdcard` | Accessible (`drwxrws--- 25 1023 1023`) |
| `/sdcard/Download` | Accessible |
| `/storage/emulated/0` | Accessible (bind target of `/sdcard`) |
| `/storage/emulated/0/Download` | Accessible |
| `/data/data/com.termux/files/home/storage/downloads` | Symlink → `/storage/emulated/0/Download` |
| `/data/data/com.termux/files/home/storage/shared` | Symlink → `/storage/emulated/0` |

Termux storage setup (`termux-setup-storage`) has already been performed; the symlinks exist. No additional permission grant is required for the APK delivery performed in Task 003 Phase A4.

## APK delivery

| Field | Value |
|-------|-------|
| Source APK | `/tmp/opencode/apk-download/app-foss-debug.apk` |
| Destination APK | `/sdcard/Download/AbsentMotion-AI-foss-debug.apk` |
| Source size | 104 646 662 bytes |
| Destination size | 104 646 662 bytes |
| Source SHA-256 | `23e6305a0933b803c7e4020a7937f47f0247211bd95015eb5bf28c86fd9d35dd` |
| Destination SHA-256 | `23e6305a0933b803c7e4020a7937f47f0247211bd95015eb5bf28c86fd9d35dd` |
| Checksum match | ✅ Identical |
| Status | ✅ Delivered and verified |

The user can install the APK manually from the Android Downloads folder. Installation was intentionally left to the user (no silent install).

## Implications for Task 003

- Gradle/Java builds **cannot run locally** in this environment (JVM fails with `Failed to mark memory page is executable - grsecurity/PaX` on the host kernel seen from within PRoot).
- All Android compilation, testing, and APK assembly must go through **GitHub Actions** (the `android-ai-validation.yml` workflow).
- File operations on Android shared storage (`/sdcard/`, `/storage/emulated/0/`) are possible from within the PRoot.
