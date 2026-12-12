cmake_minimum_required(VERSION 3.22)
project(RendererProxy C ASM)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(RENDERER_PROXY_STUBS stubs.S)
elseif(ANDROID_ABI STREQUAL "x86_64")
    set(RENDERER_PROXY_STUBS stubs_x86_64.S)
else()
    message(FATAL_ERROR "Unsupported RendererProxy ABI: ${ANDROID_ABI}")
endif()

add_library(RendererProxy SHARED proxy.c sha256.c ${RENDERER_PROXY_STUBS})
target_link_libraries(RendererProxy log dl)
target_link_options(RendererProxy PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,common-page-size=16384")
set_target_properties(RendererProxy PROPERTIES OUTPUT_NAME RendererProxy)
target_compile_options(RendererProxy PRIVATE -fvisibility=hidden -O2)
