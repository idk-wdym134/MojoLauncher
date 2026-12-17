# VirGL Modern: Android ARM64 bring-up

Target: MJLauncher Experimental, OPPO CPH2321 / Mali-G57 MC2, Android 12 (API 31), Minecraft 26.3. This stage compiles native components only, separately from the signed launcher.

## Pinned sources

- Android virglrenderer 1.3.0: https://github.com/Container-On-Android/virglrenderer/tree/30b31117cffe52f73d3520abe67c5a1c2f2ef3a0
- libepoxy Android development bundle: https://github.com/DreamConnected/libepoxy-dev/releases/tag/2025-12-31 (SHA-256 pinned in workflow).
- NDK r28c, API 30, AArch64, EGL/GLES, no Venus and no DRM native contexts.

The legacy Pojav implementation is a reference for client/server startup and presentation only. ARCVM's virtio GPU path is not an Android handset backend.

## Acceptance gates

1. Native cross-build: verify AArch64 ELF outputs, dependency list, and VTest server.
2. Host runtime: verify EGL/GLES context and renderer capabilities on the target Android device, using an app-private Unix socket (not a public TCP listener).
3. Mesa client: verify the chosen Android Mesa build actually contains the Virpipe/VTest winsys and supports the intended EGL platform. The existing launcher CI prints non-authoritative string probes. If no compatible client is present, obtain/build a reviewed Mesa client from source rather than overriding the GL version.
4. Presentation: verify native-window swap/presentation, resize and lifecycle, and clean socket/server shutdown. A functioning surfaceless server is not sufficient.
5. Register a separate opt-in RenderSpec only once the previous gates pass; validate actual OpenGL capabilities and run vanilla Minecraft first, then Fabric/Sodium. Record FPS, memory pressure and crash diagnostics.

The workflow produces a native tar.gz, not a plugin APK. Do not install it as a Java runtime or manually replace a launcher library. No UI renderer entry is added at this stage. Existing renderer selections and ControlMap are unchanged.
