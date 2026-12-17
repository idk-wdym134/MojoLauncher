<H1 align="center">MojoLauncher (a.k.a. MJLauncher)</H1>

<a href="./README_RU.md">Readme на русском</a>

<img src="./app_mojo/src/main/assets/mojo.png" align="left" width="150" height="150" alt="MojoLauncher logo">

[![Android CI](https://github.com/MojoLauncher/MojoLauncher/workflows/Android%20CI/badge.svg)](https://github.com/MojoLauncher/MojoLauncher/actions)
[![GitHub commit activity](https://img.shields.io/github/commit-activity/m/MojoLauncher/MojoLauncher)](https://github.com/MojoLauncher/MojoLauncher/actions)
[![Discord](https://img.shields.io/discord/1365346109131722753.svg?label=&logo=discord&logoColor=ffffff&color=7389D8&labelColor=6A7EC2)](https://discord.gg/VHdwQFsaGX)

* MojoLauncher is a launcher, based on [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher), that allows you to play Minecraft: Java Edition on your Android device!

* It can run almost every version of Minecraft, allowing you to use .jar only installers to install modloaders such as [Forge](https://files.minecraftforge.net/) and [Fabric](http://fabricmc.net/) and mods like [OptiFine](https://optifine.net).

## Navigation
- [Introduction](#introduction)
- [Getting MojoLauncher](#getting-mojolauncher)
- [Building](#building) 
- [Current roadmap](#current-roadmap) 
- [License](#license) 
- [Contributing](#contributing) 
- [Credits & Third party components and their licenses](#credits--third-party-components-and-their-licenses-if-available)

## Introduction 
* MojoLauncher is a Minecraft: Java Edition launcher for Android based on [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher)
* This launcher can launch almost all available Minecraft versions ranging from rd-132211 to 26.x snapshots (including Combat Test versions). 
* Modding via Forge and Fabric are also supported. 

## Getting MojoLauncher

You can get MojoLauncher via four methods:

1. You can get the prebuilt app from the [releases section](http://github.com/mojolauncher/mojolauncher/releases).

2. You can get it from Google Play by clicking on this badge:
[![Google Play](https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png)](https://play.google.com/store/apps/details?id=git.artdeell.mjlaunch)

3. You can get early builds from [Github Actions](http://github.com/mojolauncher/mojolauncher/actions).

4. You can [build](#building) from source.
## Building   
* Build the launcher (it will automatically download all required components)
```
./gradlew :app_mojo:assembleDebug
```
If you are building on Windows:
* Replace `./gradlew` with `.\gradlew.bat`
* Make sure `mojoexec`, `sdl`, `glfw` are symlinked into `app_mojo/src/main/jni/`

## Current roadmap
- [x] Instance system in favor of profiles
- [x] Out-of-the box 1.21.5 support
- [x] mrpack/CurseForge zip import
- [x] LTW: enable compute shader/image extensions
- [x] LTW: resolve issues with Create
- [ ] LTW: switch to a color-renderable format for framebuffers
- [ ] Modpack/mod management tool
- [ ] MMC-compatible instance import
- [ ] Vintage Story support
- [ ] Implement common native library standard

## Known Issues
- Some physical mice may have very slow mouse speed
- On Holy GL4ES, large texture atlases may be distorted (resulting in stretched/blocky textures in modpacks)
- Probably more, that's why we have a bug tracker ;) 

## License
- MojoLauncher is licensed under [GNU LGPLv3](https://github.com/MojoLauncher/MojoLauncher/blob/v3_openjdk/LICENSE).

## Contributing
Contributions are welcome! We appreciate any type of contribution, not only code. For example, you can help the wiki shape up. You can help the [translation](https://mojolauncher.ru/translate/translator.html) too!


Any code change to this repository should be submitted as a pull request. The description should explain what the code does and give steps to execute it.

## Third party components, licenses and sources (when applicable)
- [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher): [GNU LGPLv3 License](https://github.com/PojavLauncherTeam/PojavLauncher/blob/v3_openjdk/LICENSE)
- Android Support Libraries: [Apache License 2.0](https://android.googlesource.com/platform/prebuilts/maven_repo/android/+/master/NOTICE.txt).
- [Holy GL4ES](https://github.com/artdeell/gl4es_extra_extra/): [MIT License](https://github.com/ptitSeb/gl4es/blob/master/LICENSE).
- [OpenJDK](https://github.com/PojavLauncherTeam/openjdk-multiarch-jdk8u): [GNU GPLv2 License](https://openjdk.java.net/legal/gplv2+ce.html).
- [GLFW](https://github.com/MojoLauncher/glfw): [zlib license](https://github.com/MojoLauncher/glfw/blob/glfw34/LICENSE.md)
- [SDL](https://github.com/MojoLauncher/MojoSDL): [zlib license](https://github.com/MojoLauncher/MojoSDL/blob/main/LICENSE.txt)
- [LWJGL2-GLFW](https://github.com/MojoLauncher/lwjgl2-glfw): 3-Clause BSD license
- [LWJGL3](https://github.com/LWJGL/lwjgl3): [BSD-3 License](https://github.com/LWJGL/lwjgl3/blob/master/LICENSE.md).
- [mojoexec](https://github.com/MojoLauncher/mojoexec): [MIT License](https://github.com/MojoLauncher/mojoexec/blob/master/LICENSE)
- [Mesa 3D Graphics Library](https://gitlab.freedesktop.org/mesa/mesa): [MIT License](https://docs.mesa3d.org/license.html).
- [pro-grade](https://github.com/pro-grade/pro-grade) (Java sandboxing security manager): [Apache License 2.0](https://github.com/pro-grade/pro-grade/blob/master/LICENSE.txt).
- [Authlib-Injector](https://github.com/yushijinhun/authlib-injector) (Used for authorisation via ely.by): [AGPL-3.0](https://github.com/yushijinhun/authlib-injector/blob/develop/LICENSE).
- [alsoft](https://github.com/kcat/openal-soft/) (Audio output library): [GNU Library General Public License](https://github.com/kcat/openal-soft/blob/master/COPYING) and [Modified PFFFT](https://github.com/kcat/openal-soft/blob/master/LICENSE-pffft).
- [oboe](https://github.com/google/oboe): [Apache License 2.0](https://github.com/google/oboe/blob/main/LICENSE).
- Thanks to [Mineskin](https://mineskin.eu/) for providing Minecraft avatars.


## Experimental Alpha 1.2: External renderer adapter

This fork adds an opt-in MobileGlues renderer to the existing renderer menu. Install the official [MobileGlues APK](https://github.com/MobileGL-Dev/MobileGlues-release/releases) separately. Only the documented official signing certificate, ARM64 ELF library, Android 8+ and a GLES 3 capable device are accepted. The launcher does not bundle MobileGlues binaries or replace OpenLTW, GL4ES, Mesa, ANGLE or Zink. The external adapter uses the existing MojoExec EGL bridge. Native loading and game rendering still require device testing.

MobileGlues settings/cache use `MobileGlues/` under the launcher's game home; the exact directory is recorded in `latestlog.txt`. Shared `/sdcard/MG/config.json` settings from the plugin UI are **not automatically synchronized** in this first adapter. No broad storage permission is added. You can copy an exported `config.json` to the logged directory manually. If the plugin is removed or fails to load, choose a built-in renderer and relaunch. The launcher preserves the experimental application ID and existing signing workflow. No upstream pull request is opened.


## Experimental Alpha 1.3: MobileGL (English Edition)

Adds MobileGL as a distinct renderer alongside MobileGlues. Install the [English Edition debug APK](https://github.com/idk-wdym134/MobileGL-Android-Plugin/actions/runs/49763138964), open its UI, select Magma (DirectVulkan) or Espryt (DirectGLES), and ensure its runtime configuration is written to the shared path. In MJLauncher settings choose **Link MobileGL folder**, select Internal storage / MobileGL, then select **MobileGL (external, experimental)** in the instance renderer list. Fully restart the game after editing MobileGL settings. The launcher reads a validated snapshot of runtime.conf each launch; no all-files permission is requested. ANGLE and SFPEW are controlled by MobileGL UI, not the launcher's ANGLE switch. Old Minecraft versions require SFPEW and remain experimental.

This build accepts only the four ARM64 native payloads pinned by SHA-256 from English Edition CI run 49763138964 (artifact 16983080767), because the debug signing key is public. Imported arbitrary renderer libraries are not supported. New plugin native versions require updating the reviewed hashes. The proxy uses the existing MojoExec EGL route; successful preload is not proof of functional game rendering. The private renderer-status.json is included in advanced diagnostic exports when available. The application ID, signing verification, MobileGlues and built-in renderers remain unchanged. No upstream pull request is opened.


## Experimental Alpha 1.4: Krypton Wrapper

Install [Krypton Wrapper Release 0.4.5](https://github.com/BZLZHH/NGG-FCLRendererPlugin/releases/tag/R0.4.5) separately. Restart MJLauncher and select **Krypton Wrapper (external, experimental)** in the instance renderer list. The adapter accepts the ARM64 native library and signing certificate from the inspected Release 0.4.5 APK only. It uses the system EGL/GLES driver through a dedicated EGL bridge; ANGLE is not enabled. The APK and wrapper binary are not redistributed in this repository. Native loading can fail on some Android devices and successful preload does not establish compatibility with Minecraft, Sodium or shaders. Test vanilla first. The renderer log is in `Krypton/latest.log` under the launcher game home if the wrapper creates it. If loading fails, choose another renderer and fully restart the game. Existing renderers, ControlMap, signing and application ID are unchanged. This is a fork-only experiment; no upstream pull request is opened.


## Experimental Alpha 1.5: Krypton native fix

Krypton: forwards only the exact `glVertexAttribDivisor` entry point from the existing approved Krypton plugin to system GLES3 if the wrapper does not export it. Exposes the shim through EGL/GLX lookup and the shared library's symbol table; checks for a current EGL context. Logs the resolved route in Android logcat (tag `KryptonBridge`). No OpenGL version spoofing, signing changes, arbitrary desktop GL fallback or changes to OpenLTW/MobileGL/ControlMap. This is an experimental candidate fix for the Minecraft 26.3 GUI startup abort, not a tested compatibility guarantee.

## Experimental Alpha 1.10: renderer cleanup

The standalone VirGL Modern experiment has been discontinued after Alpha 1.9. Its renderer, diagnostics, native build jobs and bundled diagnostic binaries have been removed. Previously saved VirGL renderer IDs resolve to OpenLTW; select and save another renderer if desired. MobileGlues, MobileGL, Krypton, built-in renderers, advanced diagnostics, ControlMap, application ID and permanent signing remain unchanged. Update using the same experimental APK variant; no reinstall or game data reset is required solely for this change. Experimental history is retained in Git.

## Experimental Alpha 1.11: Basalt Vulkan driver

Install the separately distributed [Basalt Driver v0.2.0](https://github.com/PlazasCristofher/Basalt-Driver/releases) (PanVK-kbase v26.3.1), then enable **Settings → Experimental Settings → Basalt Vulkan driver (experimental)**. This is a Vulkan loader option, not an OpenGL renderer. Use Zink (if available) or a native Vulkan-capable game backend that obtains its Vulkan handle through MojoExec. Other backends can use their own Vulkan loader; the option alone does not prove the game uses Basalt. Turn the switch off and fully restart the game to return to the normal driver route.

The plugin is not bundled. Package ID `com.d4urw.basaltdriver`, version 0.2.0, ARM64 and the APK's reviewed signing certificate plus the exact SHA-256 digests of both extracted native libraries are required at launch. The certificate is an Android debug certificate, not a sufficient trust boundary by itself. APK SHA-256 (user-supplied file): `18bc72f059e6da52c2fc0d0e0dab45473ca46b4b83356af2c4d663e4733ea2ff`. The native loader uses a separate MojoExec namespace, calls the shim directly instead of treating an ICD as Android HAL, and checks both Vulkan loader symbols and instance-extension enumeration before launching the JVM. Look for `[Basalt]` and `BasaltVulkan` log entries; the actual MojoExec acquisition message and game GPU/driver output are required to confirm use. No Vulkan instance or swapchain is created by the preflight. Zink GL version overrides are removed only during this opt-in test. The Mali-G57/Android 12 combination, Mesa/SDL routing, artifacts, performance and window presentation have not been validated. No promise of hardware compatibility, no root requirement added, and no change to ControlMap, signing key, existing renderer choices or package ID.

## Experimental Alpha 1.12: external Zink restoration

Alpha 1.11 CI successfully built APKs but skipped the private Mesa AAR because `MESA_ACTIONS` was unavailable; the built-in Zink option requires the bundled `libEGL_mesa.so`. Alpha 1.12 preserves built-in Zink, Legacy Zink and Mesa DRM, and adds a distinct **Zink (external, experimental)** option using the already supported `git.mojo.mesa` plugin discovery and its `libEGL_mesa.so`. It does not include or redistribute a different Mesa binary. The option appears on Vulkan-capable Android 10+ devices with that plugin's EGL library present; this does not certify that the installed Mesa version actually supports Zink.

Install the compatible Mesa plugin and restart MJLauncher. Select the new renderer in the instance's renderer menu. For Basalt testing, separately enable the Basalt Vulkan driver switch in Experimental Settings. External Zink configures the existing Mesa Zink driver override and logs its selected library; normal non-Basalt use retains the upstream compatibility overrides. When Basalt is enabled, desktop GL/GLSL version overrides are removed before renderer setup. Missing libraries or native renderer preload failure do not silently switch to GL4ES. Successful preload alone is not a rendering test; confirm the game log reports the actual Zink and PanVK driver, and check for artifacts. The Basalt shim routing of this particular external Mesa build and actual Android rendering are not yet verified.

CI explicitly warns when private Mesa access is unavailable, reports whether the local AAR and signed APK contain ARM64 Mesa EGL, and still supports building with the optional external Mesa route. Existing plugin discovery policy, signing, ControlMap, instance data and other renderer options remain unchanged.
