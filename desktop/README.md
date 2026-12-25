# Vidensa for Windows (preview)

This is a separate Windows desktop client; it does not convert the Android APK into an EXE. The current preview is a native WPF app for **Windows 10 22H2 or later, x64**.

## Current preview scope

- Add individual videos or scan a folder recursively into an in-memory queue.
- Encode to MP4 with original, 720p, 480p, 360p, or 240p maximum long edge.
- Choose fastest, balanced, or smaller/slower H.264 encoding.
- Set an output directory; monitor progress; cancel the active encode; use Persian or English UI.
- The Android app is unchanged and remains the reference product.

The initial Windows preview does **not** yet provide feature parity: queue persistence/recovery, preview and side-by-side comparison, custom file-size targets, metadata/audio controls, per-item retry, and device/media-library integration are not implemented. A queue is lost if the desktop app closes.

## Single-file EXE

The Windows CI job downloads one pinned FFmpeg GPL x64 build, verifies its SHA-256, embeds `ffmpeg.exe` and `ffprobe.exe` as resources, then publishes a self-contained `Vidensa.exe`. The app extracts those tools to a versioned temporary directory when first used. The EXE is expected to be very large (hundreds of megabytes); the downloadable CI artifact is retained for 14 days and also contains a checksum and license notice.

The bundle includes GPL components. This preview is for evaluation only; the notice and corresponding-source obligations must be reviewed and met before redistribution. See [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

## Build

The build requires Windows and .NET 8 Desktop SDK. In the repository, use the **Windows desktop build** workflow; it creates the single-file x64 EXE and uploads it as an Actions artifact. Local `dotnet publish` requires the pinned FFmpeg executables in `Vidensa.Desktop/assets/` (the CI downloads these; they are intentionally not checked into Git).
