# MobileGL Android Plugin

MobileGL renderer plugin for FCL / ZalithLauncher2 / Pojav-style launchers.

## Features

- ColorOS 16-inspired adaptive UI with three tabs: 首页 / 设置 / 信息.
- Shared design tokens and spring-based motion for page transitions, floating navigation,
  segmented controls, switches, staged content reveals and expandable diagnostics.
- KernelSU-inspired navigation-bar-driven pager, rounded subpage sheet transitions, and
  grouped preference surfaces, adapted independently under the project's existing
  LGPL-3.0 license.
- Runtime renderer dispatcher (`libRendererProxy.so`) that loads MobileGL from the plugin APK without relying on the launcher's linker search path.
- Configurable backend: DirectVulkan (`Magma`), DirectGLES (`Espryt`), optional ANGLE for DirectGLES.
- Optional SimpleFPEWrapper (SFPEW) for Minecraft 1.16.5 and older; off by default.
- Runtime configuration file at `/sdcard/MobileGL/runtime.conf`, shared by the plugin, proxy and MobileGL.
- Import multiple external `libMobileGL.so` / SFPEW builds; each file is validated as an
  AArch64 shared object and shown with version, import time, size and SHA-256 metadata.
- Driver POST self-test with checks, known driver bugs, format capability matrix and a summary.
- Full device information from EGL and Vulkan (GPU name, GL version, Vulkan API, driver version).
- First-launch all-files permission prompt with automatic restart after granting.

## Launcher-facing metadata

- App label: `MobileGL_UI` (the launcher displays the plugin as `来自 MobileGL_UI`).
- Renderer display name: `MobileGL`.
- No Minecraft version bounds are declared.

## Build

The build packages the prebuilt native libraries from `prebuilt/arm64-v8a`:
`libMobileGL.so`, `libMobileGLServer.so`, `libSfpew_real.so`, and
`libRendererProxy.so`.

Use the checked-in Gradle wrapper from `android-plugin`:

```powershell
cd android-plugin
.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" :app:testMagmaPluginDebugUnitTest
.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" :app:assembleMagmaPluginDebug
```

On Linux/macOS, use `./gradlew` instead of `.\gradlew.bat`. The APK is written to
`android-plugin/app/build/outputs/apk/magmaPlugin/debug/MobileGL-MagmaPlugin-debug.apk`.

The GitHub Actions workflow `.github/workflows/build-plugin.yml` also runs the unit tests
and uploads the APK from each main-branch build.

## Bundled native versions

- MobileGL core: official Actions build `26.11.c2b6105`
  (`c2b610546156d26f9b8201d395faf71c6e6f44c3`)
- SimpleFPEWrapper: official Actions build `26.11.e78ea33`
  (`e78ea3398a73b372715235aa09d9912aca2f966e`)
- Renderer proxy: built from this repository

## Configuration

`/sdcard/MobileGL/runtime.conf` is read by the proxy before loading the renderer:

- `RENDERER_MODE=direct` / `SFPEW_ENABLED=0`: load MobileGL directly; SFPEW is not touched.
- `RENDERER_MODE=sfpew` / `SFPEW_ENABLED=1`: load SimpleFPEWrapper backed by MobileGL.
- Default is direct / SFPEW off.

The plugin also exports `MOBILEGL_*` / `LIBGL_*` keys from the file and points `MOBILEGL_CONFIG_FILE` at it.

## License

GNU Lesser General Public License v3.0. See [LICENSE](LICENSE).

Upstream projects:

- https://github.com/MobileGL-Dev/MobileGL
- https://github.com/MobileGL-Dev/SimpleFPEWrapper
