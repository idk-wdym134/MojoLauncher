# LTW Optimized external plugin

Initial integration: MJLauncher Experimental Alpha 1.15. The built-in OpenLTW remains the upstream EGL-fix build 4074865. This separate native-only APK has package `git.mojo.ltw.optimized`, ARM64 only, Android 8+ and no launcher icon, permissions, accounts, services or shared UID. The launcher checks the package, private permanent Experimental signer certificate, ABI and ELF header, and passes its absolute library path to MojoExec. The selected renderer retains LTW compatibility checks. If the external plugin is missing or preload fails, select OpenLTW and relaunch; do not preload another renderer into the same process.

## Install and update

1. Install the **permanently signed** Experimental Alpha 1.15 full or noruntime update over the existing matching Experimental APK, without uninstalling.
2. Install `LTW-Optimized-Plugin.apk` from **LTW-Optimized-Plugin-signed** in the separate plugin workflow. Do not install the unsigned build artifact.
3. Fully close/reopen MJLauncher, select **LTW Optimized (external)**, then launch Minecraft. Verify the plugin path, version and EGL preload in latestlog.txt. Keep built-in OpenLTW for A/B comparison and rollback.
4. For future LTW updates, change only `ltw-plugin/source.properties` to a reviewed commit and version in idk-wdym134/LTW. Push to feat/external-renderers. The separate plugin workflow builds that exact source and increments the plugin versionCode using its own workflow run number. The main Android CI ignores plugin-only paths. Update the installed plugin APK directly with Minecraft closed, then restart the launcher/game.

The plugin uses the existing private permanent Experimental signing certificate, not a newly generated key, because the launcher repo already has that secured signing secret. No secret is copied to the LTW repo or committed. The plugin and launcher remain distinct package IDs, with independent app data. Signing occurs in a separate CI job from the native compilation job. If the secret is absent, signing fails rather than falling back to public debug signing.

Source is pinned in source.properties; the plugin embeds the upstream LGPL license and corresponding source link. The current loader is untested on-device; package installation, EGL context creation, actual GPU rendering and performance must be verified on the target device.
