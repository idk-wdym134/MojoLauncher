# Alpha 1.1 — Isolated experimental installation

Experimental package: `git.artdeell.mjlaunch.experimental`. Home-screen label: MJLauncher Experimental.
The application and document provider authority are separated from the original MJLauncher.
The Java namespace, renderers, runtime, controls, launcher preferences and other existing features are unchanged.
On modern Android the experimental package has its own app-specific storage; import/copy personal instances
and control maps explicitly if desired. Never uninstall the original to install this fork.

The fork workflow signs both APKs with its dedicated permanent key, checks the pinned certificate,
package ID, provider authority and application label before artifact upload. It requires the repository
Actions secret `MJ_EXPERIMENTAL_SIGNING_BUNDLE` (JSON with keystore_b64 and password).
Never commit the signing bundle, and retain an offline backup. No upstream signing keys, publishing,
or unsigned/debug-signed APK artifacts are used in this branch workflow. Future updates must retain
the experimental package ID, signing certificate and increasing version code. Device verification remains required.

# Experimental Advanced Diagnostics — Alpha 1

This fork branch adds an opt-in diagnostics screen in the existing launcher settings.
It does not replace MojoLauncher, modify renderers, Java runtimes, input, instances, controls,
accounts, original logs, native code. Upstream licensing and credit remain intact.

- Capture is OFF by default. Enable it before launching Minecraft, and close/restart an already-running game to start capturing that process.
- Capture is scoped to the launcher and game PIDs using Android's own Logcat permissions, on Android 8+.
- Two rotating 512 KiB files per process, at most 2 MiB of log files total, stored in the app-private no-backup directory.
- No foreground service, wake lock, memory polling, root, ADB or extra permission. Disable capture to stop it; existing files remain local.
- Memory callbacks, available system RAM and Android 11+ historical process exit reasons are included as available. They do not prove an exact phantom-process or OEM kill cause.
- Settings -> Advanced Diagnostics -> Refresh log preview / Export diagnostic ZIP. Export is explicit via Android's file picker; review for private information before sharing.
- Existing latestlog.txt and latestcrash.txt are not replaced or cleared.
- Test using the experimental signed APK workflow. Keep the original installed app/data. This branch is experimental and requires CI and on-device verification.

## Test checklist
1. With capture OFF, confirm normal launcher, account, instance, renderer, controlmap and game launch behavior.
2. Enable capture, launch a game, then exit normally and refresh the diagnostics preview.
3. Force-close a game process and relaunch the launcher; verify Android exit history if available.
4. Disable capture and verify new capture stops; export the local ZIP.
5. Check long sessions for RAM overhead, rotation and crash behavior. No exact cause is guaranteed if Android does not expose it.
