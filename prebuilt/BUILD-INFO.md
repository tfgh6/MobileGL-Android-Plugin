# Native payload build information

Built on 2026-12-12 for `arm64-v8a` (release) and `x86_64` (CI emulator tests),
Android API 26, using:

- Android NDK `27.3.13750724`
- Android SDK CMake `3.22.1`
- Ninja from Android SDK CMake `3.22.1`
- Android STL `c++_static`
- Link flags
  `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`
- `llvm-strip --strip-all`

## MobileGL

- Repository: <https://github.com/MobileGL-Dev/MobileGL>
- Commit: `7a04609972a2886a55eab98e358f738dc37706ef`
- Commit date: 2026-12-07
- Build type: `Release`
- `MOBILEGL_BUILD_DISAGGREGATED=ON`
- `MOBILEGL_BUILD_DISAGGREGATED_INPROC=ON`
- arm64 `libMobileGL.so` rebuilt by GitHub Actions run `48992670624`, targeting
  only `MobileGL`.
- arm64 SHA-256:
  `a3e8af971b1204aa421455625d4770f692346396221861a501a9d6ef5cf05944`
- `libMobileGLServer.so` is retained from the earlier companion payload.
- CMake was given
  `CMAKE_CXX_STANDARD_LIBRARIES=-lc++_static -lc++abi -latomic -lm`
  because the direct NDK legacy toolchain does not inject the C++ runtime when invoked
  outside AGP.

## SimpleFPEWrapper

- Repository: <https://github.com/MobileGL-Dev/SimpleFPEWrapper>
- Commit: `566fb5f1eafea84af5ede4938de87b886862b076`
- Commit date: 2026-12-05
- Local patch: [`patches/SimpleFPEWrapper-android-memfd.patch`](patches/SimpleFPEWrapper-android-memfd.patch)
- Build type: `Release`
- `SFPEW_LTO=ON`
- Android STL `c++_static`
- Built target: `SimpleFPEWrapper`
- Packaged as `libSfpew_real.so`; its internal SONAME remains
  `libSimpleFPEWrapper.so`.

The local patch teaches the upstream backend loader to resolve
`/proc/self/fd/<n>` through `android_dlopen_ext(ANDROID_DLEXT_USE_LIBRARY_FD)`.
Android's linker does not reliably reopen an anonymous memfd by its
`/proc/self/fd` path across supported Android versions. This is required for
the proxy's validated, fail-closed external renderer path. The patch is applied
to both arm64-v8a and x86_64 builds and is intentionally kept separate from the
upstream source commit.

## Verification

- All shipped ELF LOAD segments use `0x4000` alignment.
- Magma and Espryt APKs pass `zipalign -c -P 16 -v 4`.
- The same source commits and flags are used for the x86_64 test payload.
- MobileGL exports `Java_top_mobilegl_plugin_PostActivity_nativeRunDriverPost`,
  `eglGetDisplay` and `glGetString`.
- SimpleFPEWrapper exports `eglGetDisplay`, `glGetString` and the expected `sfpew*`
  marker symbols.

## Official Android build parity

Compared on 2026-12-12 against the official build definitions for the bundled source
commits:

- MobileGL's official workflow builds `:app:assemblePluginRelease` with NDK
  `27.3.13750724`, CMake `3.22.1`, API 26, `MOBILEGL_BUILD_DISAGGREGATED=ON`,
  `MOBILEGL_BUILD_DISAGGREGATED_INPROC=ON`, info logging and its default
  `MOBILEGL_ENABLE_LTO=OFF`.
- AGP maps that release variant to CMake `RelWithDebInfo`, whose NDK defaults use `-O2`.
  This payload uses direct CMake `Release` and its generated compile commands contain
  `-O3 -DNDEBUG`. MobileGL therefore has equal-or-higher compiler optimization than
  the official release, with the same LTO setting.
- SimpleFPEWrapper's official CMake build forces `-O3`, hidden visibility,
  `-fno-semantic-interposition`, `-fno-math-errno`, `-DNDEBUG` and defaults
  `SFPEW_LTO=ON` (ThinLTO with Clang). This payload has the same effective flags and
  ThinLTO.
- The official wrapper module pins NDK `27.0.12077973`; this payload used NDK
  `27.3.13750724`. Both use the same NDK Clang major line. This is a small toolchain
  delta, not an optimization-level downgrade.
- The 16 KB link flags are additional to the official source build. They change ELF
  segment alignment, not generated instructions or hot-path algorithms, and are
  required for NDK r27-built libraries on 16 KB-page Android devices.
- `llvm-strip --strip-all` removes debug/symbol tables only. The memfd loader patch adds
  one resolved once in the wrapper backend loader; it executes during backend opening,
  not per frame.
