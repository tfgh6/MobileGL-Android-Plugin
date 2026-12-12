# MobileGL UI

MobileGL UI is an Android renderer plugin for FCL, ZalithLauncher2 and Pojav-style
launchers. It packages MobileGL and SimpleFPEWrapper with a runtime renderer dispatcher,
then exposes a complete configuration, device inspection and Driver POST diagnostic UI.

Current release: **v26.0.28**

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
- First-launch shared-storage permission flow with automatic restart after access is granted.

## Downloads

GitHub Releases: <https://github.com/tfgh6/MobileGL-Android-Plugin/releases/latest>

- `MobileGL_UI.apk`: formal release containing every current feature.
- `MobileGL_UI_Debug.apk`: debug build distributed through the
  **GitHub Actions artifact** from each main-branch build.

Requirements:

- Android 8.0 or newer.
- `arm64-v8a`.
- A compatible FCL / ZalithLauncher2 / Pojav-style launcher.

## 特别声明

如果使用此渲染器出现性能问题，请首先尝试降级启动器版本。

Storage access is requested according to the device release:

- Android 11 and newer: the **All files access** special permission is used for
  `/sdcard/MobileGL`.
- Android 8.0 through Android 10: the legacy storage permission and, on Android 10,
  `requestLegacyExternalStorage` are used instead.

## Launcher-facing metadata

- App label: `MobileGL_UI`
- Package ID: `top.mobilegl.plugin.ui`
- Renderer display name: `MobileGL`
- No Minecraft version bounds are declared. Use SFPEW for 1.16.5 and older.

## Configuration

The plugin writes `/sdcard/MobileGL/runtime.conf`, read by the renderer proxy before
loading MobileGL:

- `RENDERER_MODE=direct`: load MobileGL directly.
- `RENDERER_MODE=sfpew`: load SimpleFPEWrapper backed by MobileGL.
- `RENDERER_SO` optionally selects an imported external MobileGL build.
- `RENDERER_SHA256` pins the selected shared library; the proxy recalculates it while
  copying the file into a private memfd and refuses a mismatch.
- External renderer loading is fail-closed by default. Only an explicit
  `RENDERER_ALLOW_FALLBACK=1` permits continuing with the bundled renderer after a
  validation/load failure.

Every renderer initialization writes `/sdcard/MobileGL/renderer-status.json`. The Home tab
shows the last game process result, including whether the requested external library was
actually loaded, whether fallback occurred, and any verification/loading error.

The same values are exported as `MOBILEGL_*` / `LIBGL_*` environment variables and the
native renderer receives `MOBILEGL_CONFIG_FILE` pointing at the shared file.

Configuration option metadata lives in
`android-plugin/config/config-schema.json`. Gradle validates it and generates the matching
Kotlin schema, defaults and launcher JSON. New configurations materialize the bundled
MobileGL and SimpleFPEWrapper defaults into the persisted environment so the UI, runtime
configuration file and native loader all resolve the same values.

## Build

The build compiles `libRendererProxy.so` from
`android-plugin/app/src/main/cpp/renderer_proxy` and packages the prebuilt files:

- `libMobileGL.so`
- `libMobileGLServer.so`
- `libSfpew_real.so`

Required environment:

- Android SDK Platform 37 / Build Tools `37.0.0`
- Android SDK CMake `3.22.1`
- NDK `27.3.13750724`
- JDK 21

From `android-plugin`:

```powershell
.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" `
  :app:testDebugUnitTest :app:assembleDebugAndroidTest

.\gradlew.bat "-Pmobilegl.prebuiltLibsDir=..\prebuilt" "-Pmobilegl.sfpew=true" `
  :app:verifyDebugApk :app:verifyReleaseApk
```

Outputs:

- `app/build/outputs/apk/debug/MobileGL_UI_Debug.apk`
- `app/build/outputs/apk/release/MobileGL_UI.apk`

The verify tasks fail if any required ABI-specific native library is missing from an APK.
`android-plugin/scripts/check-native-alignment.sh` verifies that the source-built renderer proxy
uses 16 KB ELF alignment and reports any remaining 4 KB-aligned prebuilt dependency. CI also
runs Android's `zipalign -P 16` check on the debug APK and the release APK when signing is
configured.
The GitHub Actions workflow runs unit tests, Android Lint, builds the unified Debug and Release
variants,
verifies native payloads, runs instrumentation tests on an Android 17 16 KB-page emulator
image, and uploads the Debug artifact.

## Release signing

Release builds now require a production key. Locally, from `android-plugin`, copy
`signing.properties.example` to `signing.properties` and point it at the private
repository-level `keystore.jks`; both files are ignored by Git. In GitHub Actions, configure
`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and
`SIGNING_KEY_PASSWORD`. `PRODUCTION_CERT_SHA256` is optional but recommended so CI can
reject an unexpected certificate.

The public `debug.keystore` is never used for release unless the build explicitly opts into
the migration-only switch:

```text
-Pmobilegl.allowCompatibilitySigning=true
```

Without a production key, release packaging fails before an insecure APK can be produced.
Existing users still require a planned signing-key migration because the old sideloaded
release used the public compatibility certificate.

## Bundled native versions

- MobileGL core: `26.12-dev.7a04609`
  (`7a04609972a2886a55eab98e358f738dc37706ef`)
- SimpleFPEWrapper: `566fb5f`
  (`566fb5f1eafea84af5ede4938de87b886862b076`)
- Renderer proxy: built from this repository during every APK build

The renderer proxy, MobileGL, MobileGLServer and SimpleFPEWrapper payloads are all linked
with 16 KB ELF alignment. Exact build commands and toolchain versions are recorded in
[`prebuilt/BUILD-INFO.md`](prebuilt/BUILD-INFO.md).

## License

GNU Lesser General Public License v3.0. See [LICENSE](LICENSE).

Upstream projects:

- <https://github.com/MobileGL-Dev/MobileGL>
- <https://github.com/MobileGL-Dev/SimpleFPEWrapper>
