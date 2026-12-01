# MobileGL UI

MobileGL UI is an Android renderer plugin for FCL, ZalithLauncher2 and Pojav-style
launchers. It packages MobileGL and SimpleFPEWrapper with a runtime renderer dispatcher,
then exposes a complete configuration, device inspection and Driver POST diagnostic UI.

Current release: **v26.0.26**

## Highlights

- ColorOS-inspired adaptive Compose UI with Home, Settings and Info pages.
- DirectVulkan (`Magma`) and DirectGLES (`Espryt`) backends, with optional ANGLE for
  DirectGLES.
- Optional SimpleFPEWrapper for Minecraft 1.16.5 and older.
- Runtime renderer proxy compiled from the checked-in C/assembly sources during the APK
  build, so the shipped dispatcher cannot drift from its source.
- One schema file drives the Compose option list, runtime defaults and RendererPlugin-v2
  launcher JSON.
- Atomic private/public runtime configuration with serialized writes, validation and
  controlled-key filtering.
- External MobileGL/SFPEW library import with AArch64 ELF and symbol checks, SHA-256
  metadata, duplicate detection and launcher-readable shared-copy verification.
- Full Driver POST diagnostics with checks, known driver bugs, format capability matrices
  and backend summaries.
- Device graphics details use the latest Driver POST output, including exact OpenGL ES and
  Vulkan numeric versions, renderer strings and verdicts.
- First-launch all-files permission flow with automatic restart after access is granted.

## Downloads

GitHub Releases: <https://github.com/tfgh6/MobileGL-Android-Plugin/releases/latest>

- `MobileGL-UI-v26.0.26.apk`: formal release containing every current feature.
- `MobileGL-UI-Debug-v26.0.26-Magma.apk`: debug build distributed through the
  **GitHub Actions artifact** from each main-branch build.

Requirements:

- Android 8.0 or newer.
- `arm64-v8a`.
- A compatible FCL / ZalithLauncher2 / Pojav-style launcher.

## Launcher-facing metadata

- App label: `MobileGL_UI`
- Renderer display name: `MobileGL`
- No Minecraft version bounds are declared. Use SFPEW for 1.16.5 and older.

## Configuration

The plugin writes `/sdcard/MobileGL/runtime.conf`, read by the renderer proxy before
loading MobileGL:

- `RENDERER_MODE=direct`: load MobileGL directly.
- `RENDERER_MODE=sfpew`: load SimpleFPEWrapper backed by MobileGL.
- `RENDERER_SO` optionally selects an imported external MobileGL build.

The same values are exported as `MOBILEGL_*` / `LIBGL_*` environment variables and the
native renderer receives `MOBILEGL_CONFIG_FILE` pointing at the shared file.

Configuration option metadata lives in
`android-plugin/config/config-schema.json`. Gradle validates it and generates the matching
Kotlin schema, defaults and launcher JSON.

## Build

The build compiles `libRendererProxy.so` from
`android-plugin/app/src/main/cpp/renderer_proxy` and packages the prebuilt files:

- `libMobileGL.so`
- `libMobileGLServer.so`
- `libSfpew_real.so`

Required environment:

- Android SDK
- Android SDK CMake `3.22.1`
- NDK `27.3.13750724`
- JDK 21

From `android-plugin`:

```powershell
.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" `
  :app:testMagmaPluginDebugUnitTest :app:assembleMagmaPluginDebugAndroidTest

.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" `
  :app:verifyMagmaPluginDebugApk :app:verifyMagmaPluginReleaseApk
```

Outputs:

- `app/build/outputs/apk/magmaPlugin/debug/MobileGL-UI-Debug-v26.0.26-Magma.apk`
- `app/build/outputs/apk/magmaPlugin/release/MobileGL-UI-v26.0.26.apk`

The verify tasks fail if any required ABI-specific native library is missing from an APK.
The GitHub Actions workflow builds both variants and uploads them as one artifact.

## Release signing

Sideloaded releases since v26.0.9 use the fixed certificate in
`android-plugin/debug.keystore`, preserving overwrite-update compatibility. A deployment
that supplies `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`
through CI secrets overrides that compatibility key with `../keystore.jks`.

## Bundled native versions

- MobileGL core: `26.11.c2b6105`
  (`c2b610546156d26f9b8201d395faf71c6e6f44c3`)
- SimpleFPEWrapper: `26.11.e78ea33`
  (`e78ea3398a73b372715235aa09d9912aca2f966e`)
- Renderer proxy: built from this repository during every APK build

## License

GNU Lesser General Public License v3.0. See [LICENSE](LICENSE).

Upstream projects:

- <https://github.com/MobileGL-Dev/MobileGL>
- <https://github.com/MobileGL-Dev/SimpleFPEWrapper>
