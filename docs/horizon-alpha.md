# Minecraft Rust integration — Alpha 1

Experimental embedded Horizon Android / Starling v0.7.7. Unofficial, not affiliated with Mojang or Microsoft.

- Upstream source: https://github.com/starling-client/starling/tree/v0.7.7
- Release: https://github.com/starling-client/starling/releases/tag/v0.7.7
- License: MIT at that tag; upstream license and third-party notices are staged into APK assets.
- Pinned ARM64 public release SHA-256: f4e180bb8b48f7a5af309ab16becb7c733c8c5d8282f4946f2c5ad5cbce81133
- This branch downloads that specific official APK at build time, verifies its SHA-256 and extracts only the Rust engine, generated engine data and license notices (optional upstream control asset if present).
- The existing Java launch path, JVM runtimes, LTW, Mesa, plugins and signing configuration are unchanged. No separate Horizon APK is required.
- Launch via the main menu **Minecraft Rust (Alpha 1)**. The original Play button still launches Java Edition.
- NativeActivity runs in the app's private :rust process. Its files and cache use horizon-alpha subdirectories and no Java account tokens are transferred. Rust accounts are managed separately.
- Android 9+ / ARM64 only for this alpha; the other Java Edition ABIs remain packaged as before. GPU compatibility is not established.
- Use your legally obtained Minecraft: Java Edition game resources; the engine prepares resources on the phone.
- The Rust engine owns touch, mouse, keyboard, logging and settings. No Legacy ControlMap adapter or Java mod compatibility in this alpha.
- v0.7.7 is deliberately pinned because it is the MIT-licensed baseline documented by Hyper Launcher; it is not the newest Starling.

## Build and smoke tests

```sh
./gradlew :app_mojo:prepareHorizonAlpha :app_mojo:assembleFullDebug
```

Check the built APK contains lib/arm64-v8a/libhorizon_android.so, assets/engine-data.zip and upstream notices. On an ARM64 Android device test Java first, then Rust launch, preparation, offline test world, keyboard and mouse, exit/relaunch, and Java launch again. Do not import existing Java worlds or use the production server until these tests pass. Collect logcat (Horizon, AndroidRuntime, HorizonAlpha) and the native engine diagnostics when reporting failures. Test Mali-G57 with stock graphics drivers and no shaders before changing settings.

This branch is an experimental port, not a completed or device-validated release.
