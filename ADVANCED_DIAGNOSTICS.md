# Experimental Advanced Diagnostics — Alpha 1

This fork branch adds an opt-in diagnostics screen in the existing launcher settings.
It does not replace MojoLauncher, modify renderers, Java runtimes, input, instances, controls,
accounts, original logs, package IDs, signing or native code. Upstream licensing and credit remain intact.

- Capture is OFF by default. Enable it before launching Minecraft, and close/restart an already-running game to start capturing that process.
- Capture is scoped to the launcher and game PIDs using Android's own Logcat permissions, on Android 8+.
- Two rotating 512 KiB files per process, at most 2 MiB of log files total, stored in the app-private no-backup directory.
- No foreground service, wake lock, memory polling, root, ADB or extra permission. Disable capture to stop it; existing files remain local.
- Memory callbacks, available system RAM and Android 11+ historical process exit reasons are included as available. They do not prove an exact phantom-process or OEM kill cause.
- Settings -> Advanced Diagnostics -> Refresh log preview / Export diagnostic ZIP. Export is explicit via Android's file picker; review for private information before sharing.
- Existing latestlog.txt and latestcrash.txt are not replaced or cleared.
- Test with the existing debug APK workflow. Keep the original installed app/data; debug package and signing behavior are inherited from upstream. This branch is experimental and requires CI and on-device verification.

## Test checklist
1. With capture OFF, confirm normal launcher, account, instance, renderer, controlmap and game launch behavior.
2. Enable capture, launch a game, then exit normally and refresh the diagnostics preview.
3. Force-close a game process and relaunch the launcher; verify Android exit history if available.
4. Disable capture and verify new capture stops; export the local ZIP.
5. Check long sessions for RAM overhead, rotation and crash behavior. No exact cause is guaranteed if Android does not expose it.
