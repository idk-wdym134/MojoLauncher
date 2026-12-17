# Alpha 1.7: VirGL context diagnostic

Use Settings → Experimental Settings → VirGL Modern diagnostic → Run VirGL context matrix. Close Minecraft first. ARM64, API 30+.

Alpha 1.6 reproduced EGL_BAD_MATCH (0x3009) when the single desktop GL 3.3 core smoke test failed. Its combined error check could not distinguish pbuffer, context creation, and make-current failures.

Alpha 1.7 retains the exact pinned host and Mesa client libraries and original smoke executable. A new ARM64 PIE probe is compiled in Android CI with the pinned NDK, recorded in SHA256SUMS, installed by PackageManager, and checked by the existing APK integrity verification. It first probes Android vendor EGL and GLES 2.0/3.0/3.1/3.2 directly, then starts the original isolated VTest GLES host and probes guest desktop GL 2.1/3.0/3.1/3.2/3.3 (core and compatibility for 3.2+), followed by guest GLES requests. The pinned Mesa build had gles2 disabled; unavailable guest GLES configs are expected and do not prove the Android GPU lacks GLES. Native EGL results do not constitute VTest capset results.

Each case reports EGL config and individual pbuffer, context, and make-current outcomes, actual GL vendor/renderer/version, selected extensions and render/readback. Only a real Virpipe GL 3.3 core context with correct profile, instancing, and red pixel readback yields overall PASS. Lower-version success is useful but not Minecraft compatibility. No GL version spoofing. The LIBGL_ALWAYS_SOFTWARE flag selects Mesa's surfaceless Gallium loader; GALLIUM_DRIVER=virpipe selects VTest rather than softpipe. Recognizable software renderer strings are rejected, but this cannot prove all VTest host work is hardware accelerated.

Separate processes, private directories, bounded timeouts, capture, cleanup and copy/share remain. No game renderer, ControlMap, package ID or signing key changes. The diagnostic remains off-screen only; runtime verification on the OPPO is required. If guest GLES investigation is needed, rebuild Mesa with GLES2 enabled separately.
