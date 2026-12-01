// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

internal sealed interface ConfigItem {
    data class Heading(val title: String) : ConfigItem

    data class Toggle(
        val label: String,
        val key: String,
        val defaultValue: String = "0",
    ) : ConfigItem

    data class Text(
        val label: String,
        val key: String,
        val defaultValue: String = "",
    ) : ConfigItem

    data class Select(
        val label: String,
        val key: String,
        val options: List<String>,
        val defaultValue: String,
    ) : ConfigItem
}

internal data class ConfigSection(
    val title: String,
    val note: String? = null,
    val items: List<ConfigItem>,
)

internal object ConfigOptions {
    val sections = listOf(
        ConfigSection(
            title = "通用配置",
            note = "通用项；点选后仍要点“保存配置”写入文件。",
            items = listOf(
                ConfigItem.Toggle("禁用 GPU 计时器查询", "MOBILEGL_DISABLE_TIMERQUERY"),
                ConfigItem.Select(
                    label = "Vulkan subgroup 模拟",
                    key = "MOBILEGL_SUBGROUP_EMULATION",
                    options = listOf("Auto", "ForceOn", "ForceOff"),
                    defaultValue = "Auto",
                ),
                ConfigItem.Toggle("Coherent AS flush", "MOBILEGL_COHERENT_AS_FLUSH"),
                ConfigItem.Toggle("宽松语义", "MOBILEGL_RELAXED_SEMANTICS"),
                ConfigItem.Toggle("禁用大缓冲复用", "MOBILEGL_DISABLE_LARGE_BUFFER_ADOPTION"),
                ConfigItem.Select(
                    "异步着色器编译",
                    "MOBILEGL_ASYNC_SHADER_COMPILE",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Text("异步编译线程数", "MOBILEGL_ASYNC_SHADER_COMPILE_THREADS", "0"),
                ConfigItem.Text("帧在途数", "MOBILEGL_FRAMES_IN_FLIGHT", "3"),
                ConfigItem.Text("GPU 挂起预算 (ms)", "MOBILEGL_GPU_HANG_BUDGET_MS", "2000"),
                ConfigItem.Select(
                    "Shader cache",
                    "MOBILEGL_SHADER_CACHE",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Toggle("SPIR-V 校验", "MOBILEGL_ENABLE_SPIRV_VALIDATION"),
                ConfigItem.Heading("诊断"),
                ConfigItem.Toggle("管道统计", "MOBILEGL_PIPE_STATS"),
                ConfigItem.Toggle("FPS 日志", "MOBILEGL_FPS_LOG"),
                ConfigItem.Text("统计周期 (帧)", "MOBILEGL_PIPE_STATS_PERIOD", "120"),
            ),
        ),
        ConfigSection(
            title = "按后端配置",
            items = listOf(
                ConfigItem.Select(
                    label = "渲染后端",
                    key = "MOBILEGL_BACKEND_TYPE",
                    options = listOf("DirectVulkan", "DirectGLES"),
                    defaultValue = "DirectVulkan",
                ),
                ConfigItem.Heading("DirectVulkan / Magma"),
                ConfigItem.Toggle(
                    "R11G11B10F 回退格式",
                    "MOBILEGL_MAGMA_R11G11B10F_FALLBACK",
                ),
                ConfigItem.Text(
                    "额外交换链图像",
                    "MOBILEGL_MAGMA_EXTRA_SWAPCHAIN_IMAGES",
                    "0",
                ),
                ConfigItem.Select(
                    "分片拷贝",
                    "MOBILEGL_MAGMA_SPLIT_SLICE_COPIES",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Select(
                    "Pass 缓存",
                    "MOBILEGL_MAGMA_PASS_CACHE",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Select(
                    "丢弃后重发状态（兼容）",
                    "MOBILEGL_MAGMA_REEMIT_STATE_AFTER_DISCARD",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Select(
                    "禁用混合深度写入",
                    "MOBILEGL_MAGMA_DISABLE_BLENDED_DEPTH_WRITE",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Select(
                    "E5 raw reads",
                    "MOBILEGL_MAGMA_E5_RAW_READS",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Heading("DirectGLES / Espryt"),
                ConfigItem.Toggle(
                    "启用 texture view",
                    "MOBILEGL_ESPRYT_ENABLE_TEXTURE_VIEW",
                ),
                ConfigItem.Toggle("使用 ANGLE", "MOBILEGL_ESPRYT_USE_ANGLE"),
                ConfigItem.Toggle("禁用上传环", "MOBILEGL_ESPRYT_DISABLE_UPLOAD_RING"),
                ConfigItem.Toggle(
                    "避免 sampler mipmap min filter",
                    "MOBILEGL_ESPRYT_AVOID_SAMPLER_MIPMAP_MIN_FILTER",
                ),
                ConfigItem.Select(
                    "VAO shadow",
                    "MOBILEGL_ESPRYT_VAO_SHADOW",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Select(
                    "延迟 geometry emits",
                    "MOBILEGL_ESPRYT_DEFER_GEOMETRY_EMITS",
                    listOf("Auto", "ForceOn", "ForceOff"),
                    "Auto",
                ),
                ConfigItem.Text("上传环大小 (MiB)", "MOBILEGL_PIPE_INDEX_MIRROR_MB", "64"),
            ),
        ),
        ConfigSection(
            title = "SFPEW 后端",
            items = listOf(
                ConfigItem.Select(
                    label = "SFPEW 后端",
                    key = "SFPEW_EGL",
                    options = listOf("libMobileGL.so", "libEGL.so"),
                    defaultValue = "libMobileGL.so",
                ),
                ConfigItem.Toggle("SFPEW 宽松上下文", "SFPEW_RELAXED_CONTEXT"),
                ConfigItem.Toggle(
                    "SFPEW 关闭 MultiDrawArrays",
                    "SFPEW_NO_MULTIDRAWARRAYS",
                ),
                ConfigItem.Toggle(
                    "SFPEW 手动 mip 生成",
                    "SFPEW_MANUAL_MIPGEN",
                    defaultValue = "1",
                ),
            ),
        ),
    )
}
