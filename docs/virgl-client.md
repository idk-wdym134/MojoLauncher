# VirGL stage 2 — Mesa client

The first VirGL 1.3.0 Android API 30 archive was verified to contain AArch64
Android PIE and shared ELF files. The host depends on libvirglrenderer.so.1
and libepoxy.so.0. This stage builds a matching Android Mesa client with the
Virpipe VTest winsys.

Source: https://github.com/whitebelyash/mesa-unified/tree/1f46bee912756baec5650619e094b559ad096376
(Mesa 26.2.2). This is an explicitly pinned public Android port for the
standalone experiment, NOT the inaccessible private Mojo Mesa 26.3 tree.
No launcher code, signing, ControlMap, or existing renderer is changed.
The build does not require MESA_ACTIONS or the permanent APK signing secret.

The port's sw_helper.h recognizes GALLIUM_DRIVER=virpipe and vtest socket
code reads VTEST_SOCKET_NAME. Its Android platform swrast putImage/getImage
callbacks are stubs, so a successful off-screen test does NOT establish
window presentation support. We deliberately do not expose a broken
renderer option or change OpenGL version strings.

## Device test (ADB shell, no root)

Extract the previously built virgl-modern-1.3.0-android-arm64.tar.gz
to a host directory, and the new Mesa artifact tar.gz to a client directory
on a computer with ADB. Push both directories to /data/local/tmp (not shared
storage, which cannot execute native binaries):

    adb shell mkdir -p /data/local/tmp/mjvirgl/host /data/local/tmp/mjvirgl/client
    adb push host/. /data/local/tmp/mjvirgl/host/
    adb push client/. /data/local/tmp/mjvirgl/client/
    adb shell sh /data/local/tmp/mjvirgl/client/run-virpipe-smoke.sh /data/local/tmp/mjvirgl/host

Use a trusted test device. The test creates a private Unix socket, starts
the native GLES host, opens a separate Mesa EGL surfaceless pbuffer and
requests real desktop GL 3.3 core without overrides. It checks the Virgl
renderer string (rejects software fallback), glVertexAttribDivisor and
an actual red pixel readback. It logs host/client separately, stops the
server and deletes the temporary socket directory on exit.

    adb pull /data/local/tmp/mjvirgl/client/virgl-host.log
    adb pull /data/local/tmp/mjvirgl/client/virgl-client.log

A PASS is required before building native-window presentation and launcher
lifecycle integration. CPU copy presentation, if needed, must be tested
for correctness, resize and RAM cost. The final renderer is still not
installable, and no runtime result is claimed from successful CI compilation.
