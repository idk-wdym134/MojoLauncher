# Alpha 1.6: on-device VirGL diagnostic

Settings → Experimental Settings → VirGL Modern diagnostic → Run VirGL test.
Close Minecraft first. Requires ARM64 Android API 30+. Copy/share the report.

The CI workflow downloads two public artifacts from this repository (host
run 49950677409, client run 49951887363) and verifies the exact archive SHA-256
against the copies supplied by the tester. Only allowlisted ELF files and
notices are staged. The APK is still signed with the existing permanent
experimental key. PIE executables are named libmjvirgl_*.so so Android's
legacy native library extraction installs them under nativeLibraryDir.
They are never loaded as JNI libraries. The host and client libraries are
isolated in separate asset/private cache directories; neither replaces an
existing Mesa or GLES library. No root, ADB, or manually imported binaries.

The explicit test starts VTest over a private filesystem Unix socket and
requests real desktop GL 3.3, checks the renderer string, instancing
and pixel readback. It captures both child processes' output, applies
startup and client timeouts, stops them and cleans the temporary directory.
The last report stays in app-private files; copy/share is user-controlled.

A PASS establishes off-screen compatibility only. Android's executable
and linker restrictions, vendor EGL implementation, Mesa's private
Android library dependencies, and VTest capabilities may still cause
the diagnostic to fail. Do not spoof GL versions or add a normal
renderer option until window presentation and lifecycle are implemented.
Krypton is retained as-is; its 3.1 native abort was reproduced in 1.5.
OpenLTW, MobileGL, ControlMap, and normal game launch are unchanged.

Pinned artifact retention is seven days. If a build is retried after
expiration, rebuild the pinned upstream sources and independently review
and update the verified artifact run IDs and archive digests.
