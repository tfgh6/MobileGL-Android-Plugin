// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.mobilegl.plugin.config.ConfigStore
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.config.RuntimeConfigWriter
import top.mobilegl.plugin.driver.ExternalLibrary
import top.mobilegl.plugin.driver.ExternalLibraryRepository
import top.mobilegl.plugin.selftest.SelfTestRepository
import top.mobilegl.plugin.selftest.SelfTestResult
import top.mobilegl.plugin.selftest.extractMobileGlBuildInfo
import top.mobilegl.plugin.storage.AllFilesAccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val SUB_PAGE_TOP_SPACE = 82
private const val TAB_PAGE_BOTTOM_SPACE = 102

@Composable
fun MobileGlPluginApp() {
    MobileGlTheme {
        MobileGlAppShell()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MobileGlAppShell() {
    val context = LocalContext.current
    val store = remember { ConfigStore(context) }
    val externalRepository = remember { ExternalLibraryRepository(context) }
    val selfTestRepository = remember { SelfTestRepository(context) }
    val runtimeWriter = remember { RuntimeConfigWriter(context) }
    val scope = rememberCoroutineScope()
    val persistenceMutex = remember { Mutex() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val palette = LocalColorOsPalette.current
    val sheetShape = RoundedCornerShape(
        topStart = 34.dp,
        topEnd = 34.dp,
        bottomStart = 34.dp,
        bottomEnd = 34.dp,
    )

    var config by remember { mutableStateOf(store.load()) }
    var externalLibraries by remember { mutableStateOf<List<ExternalLibrary>>(emptyList()) }
    var runtimeStatus by remember { mutableStateOf(runtimeWriter.pendingStatus()) }
    val pagerState = rememberPagerState(pageCount = { MainTabs.size })
    var subDestination by remember { mutableStateOf<PluginDestination?>(null) }
    var lastSubDestination by remember { mutableStateOf<PluginDestination?>(null) }
    var configExitRequested by remember { mutableStateOf(false) }
    var configDirty by remember { mutableStateOf(false) }
    var lastTabIndex by remember { mutableIntStateOf(0) }
    var report by remember { mutableStateOf<SelfTestResult?>(null) }
    var probing by remember { mutableStateOf(true) }

    LaunchedEffect(pagerState.settledPage) {
        lastTabIndex = pagerState.settledPage
    }

    LaunchedEffect(subDestination) {
        if (subDestination != null) {
            lastSubDestination = subDestination
        }
    }

    fun persist(updated: PluginConfig, syncRuntimeFile: Boolean = true) {
        config = updated
        top.mobilegl.plugin.NativeEnv.apply(updated)
        scope.launch {
            persistenceMutex.withLock {
                val snapshot = config
                val status = withContext(Dispatchers.IO) {
                    store.save(snapshot)
                    if (syncRuntimeFile) runtimeWriter.write(snapshot) else null
                }
                if (status != null) runtimeStatus = status
            }
        }
    }

    fun recordSelfTestResult(result: SelfTestResult, testedPath: String?) {
        val currentPath = config.selfTestLibraryPath ?: config.activeRendererLibPath
        if (currentPath == testedPath) {
            report = result
        }
        if (testedPath == null) return

        val build = extractMobileGlBuildInfo(result)
        scope.launch {
            val library = withContext(Dispatchers.IO) {
                externalRepository.list().firstOrNull { it.matchesRuntimePath(testedPath) }
            } ?: return@launch
            val updatedLibrary = withContext(Dispatchers.IO) {
                externalRepository.updateBuildInfo(library, build.version, build.commit)
            }

            val latest = config
            val latestPath = latest.selfTestLibraryPath ?: latest.activeRendererLibPath
            if (latestPath == testedPath) {
                val enriched = latest.copy(
                    activeRendererVersion = build.version ?: updatedLibrary.version,
                    activeRendererCommit = build.commit ?: updatedLibrary.commit,
                )
                if (enriched != latest) {
                    persist(enriched, syncRuntimeFile = false)
                }
            }
            externalLibraries = withContext(Dispatchers.IO) {
                externalRepository.list()
            }
        }
    }

    LaunchedEffect(Unit) {
        persistenceMutex.withLock {
            externalLibraries = withContext(Dispatchers.IO) {
                externalRepository.list()
            }
            runtimeStatus = withContext(Dispatchers.IO) {
                runtimeWriter.write(config)
            }
        }
        val cachedReport = withContext(Dispatchers.IO) {
            selfTestRepository.cached()
        }
        report = cachedReport
        val testedPath = config.selfTestLibraryPath ?: config.activeRendererLibPath
        if (cachedReport == null) {
            val activeReport = selfTestRepository.run(
                config,
                testedPath,
            )
            recordSelfTestResult(activeReport, testedPath)
            probing = false
        } else {
            recordSelfTestResult(cachedReport, testedPath)
            probing = false
        }
    }

    val preferences = remember {
        context.getSharedPreferences("mobilegl_plugin", Context.MODE_PRIVATE)
    }
    var showPermissionDialog by remember {
        mutableStateOf(
            !AllFilesAccess.isGranted(context) &&
                !preferences.getBoolean("permission_prompted", false),
        )
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            shape = RoundedCornerShape(30.dp),
            containerColor = palette.surface,
            title = {
                Text(
                    text = "允许写入共享配置",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
            },
            text = {
                Text(
                    text = "MobileGL 需要“所有文件访问权限”来写入 " +
                        runtimeStatus.sharedPath +
                        "，启动器和游戏进程才能读取配置。授权后应用会自动重启。",
                    color = palette.inkSecondary,
                )
            },
            confirmButton = {
                ColorOsButton(
                    text = "去授权",
                    onClick = {
                        preferences.edit()
                            .putBoolean("permission_prompted", true)
                            .putBoolean("awaiting_restart", true)
                            .apply()
                        showPermissionDialog = false
                        AllFilesAccess.openSettings(context)
                    },
                )
            },
            dismissButton = {
                ColorOsButton(
                    text = "稍后",
                    filled = false,
                    onClick = {
                        preferences.edit().putBoolean("permission_prompted", true).apply()
                        showPermissionDialog = false
                    },
                )
            },
        )
    }

    val selectedTabIndex = pagerState.currentPage.coerceIn(0, MainTabs.lastIndex)
    val selectedPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, MainTabs.lastIndex.toFloat())
    val isSubPage = subDestination != null
    val backgroundScale by animateFloatAsState(
        targetValue = if (isSubPage) 0.975f else 1f,
        animationSpec = tween(560, easing = ColorOsMotionEasing),
        label = "backgroundScale",
    )

    fun navigateToTab(index: Int) {
        val target = index.coerceIn(0, MainTabs.lastIndex)
        subDestination = null
        lastTabIndex = target
        scope.launch {
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = tween(520, easing = ColorOsMotionEasing),
            )
        }
    }

    fun openSubPage(destination: PluginDestination, sourceTab: Int) {
        lastTabIndex = sourceTab
        configExitRequested = false
        configDirty = false
        subDestination = destination
    }

    fun returnToLastTab() {
        configExitRequested = false
        configDirty = false
        subDestination = null
        scope.launch { pagerState.scrollToPage(lastTabIndex.coerceIn(0, MainTabs.lastIndex)) }
    }

    fun requestSubPageBack() {
        if (subDestination == PluginDestination.ConfigFile && configDirty) {
            configExitRequested = true
        } else {
            returnToLastTab()
        }
    }

    BackHandler(enabled = isSubPage, onBack = ::requestSubPageBack)
    BackHandler(
        enabled = !isSubPage && pagerState.currentPage != 0,
        onBack = {
            scope.launch {
                pagerState.animateScrollToPage(
                    page = 0,
                    animationSpec = tween(560, easing = ColorOsMotionEasing),
                )
            }
        },
    )

    ColorOsBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = backgroundScale
                        scaleY = backgroundScale
                    },
                userScrollEnabled = false,
            ) { pageIndex ->
                val target = MainTabs[pageIndex].destination
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = TAB_PAGE_BOTTOM_SPACE.dp),
                ) {
                    saveableStateHolder.SaveableStateProvider(pluginDestinationKey(target)) {
                        when (target) {
                            PluginDestination.Home -> HomeTab(
                                config = config,
                                report = report,
                                probing = probing,
                                externalCount = externalLibraries.size,
                                onOpenSettings = { navigateToTab(1) },
                                onOpenDeviceDetails = {
                                    openSubPage(PluginDestination.DeviceDetails, sourceTab = 0)
                                },
                            )

                            PluginDestination.Settings -> SettingsTab(
                                config = config,
                                runtime = runtimeStatus,
                                externalLibraries = externalLibraries,
                                onSave = ::persist,
                                onOpenConfigFile = {
                                    openSubPage(PluginDestination.ConfigFile, sourceTab = 1)
                                },
                                onOpenExternalLibraries = {
                                    openSubPage(PluginDestination.ExternalLibraries, sourceTab = 1)
                                },
                            )

                            PluginDestination.Info -> InfoTab(
                                config = config,
                                lastReport = report,
                                onOpenSelfTest = {
                                    openSubPage(PluginDestination.SelfTest, sourceTab = 2)
                                },
                                onShareReport = {
                                    shareSelfTestReportFile(
                                        context,
                                        selfTestRepository.cached(),
                                    )
                                },
                            )

                            else -> Unit
                        }
                    }
                }
            }

            ColorOsBottomNavigation(
                selectedIndex = selectedTabIndex,
                selectedPosition = selectedPosition,
                onSelect = ::navigateToTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )

            AnimatedVisibility(
                visible = isSubPage,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(240, easing = ColorOsMotionEasing)),
                exit = fadeOut(tween(300, easing = ColorOsMotionEasing)),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.18f)),
                )
            }

            AnimatedVisibility(
                visible = isSubPage,
                modifier = Modifier.fillMaxSize(),
                enter = slideInHorizontally(
                    animationSpec = tween(560, easing = ColorOsMotionEasing),
                    initialOffsetX = { it },
                ),
                exit = slideOutHorizontally(
                    animationSpec = tween(460, easing = ColorOsMotionEasing),
                    targetOffsetX = { it },
                ),
            ) {
                val target = subDestination ?: lastSubDestination
                if (target != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(1.dp)
                            .colorOsShadow(
                                elevation = 20.dp,
                                cornerRadius = 34.dp,
                                shadowColor = palette.ink,
                            )
                            .clip(sheetShape)
                            .background(palette.canvas),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = SUB_PAGE_TOP_SPACE.dp),
                        ) {
                            saveableStateHolder.SaveableStateProvider(
                                pluginDestinationKey(target),
                            ) {
                                when (target) {
                                    PluginDestination.ExternalLibraries -> ExternalLibraryScreen(
                                        externalRepository = externalRepository,
                                        externalLibraries = externalLibraries,
                                        config = config,
                                        onRefresh = {
                                            scope.launch {
                                                externalLibraries = withContext(Dispatchers.IO) {
                                                    externalRepository.list()
                                                }
                                            }
                                        },
                                        onActivateLibrary = activation@{ library ->
                                            if (library != null && library.gameLoadPath() == null) {
                                                return@activation
                                            }
                                            val updated = config.copy(
                                                activeRendererLibPath = library?.gameLoadPath(),
                                                selfTestLibraryPath = library?.file?.absolutePath,
                                                activeRendererVersion = library?.version,
                                                activeRendererCommit = library?.commit,
                                            )
                                            persist(updated)
                                            if (library != null) {
                                                scope.launch {
                                                    probing = true
                                                    val newReport = selfTestRepository.run(
                                                        updated,
                                                        library.file.absolutePath,
                                                    )
                                                    recordSelfTestResult(
                                                        newReport,
                                                        library.file.absolutePath,
                                                    )
                                                    probing = false
                                                }
                                            }
                                        },
                                    )

                                    PluginDestination.ConfigFile -> ConfigScreen(
                                        config = config,
                                        writer = runtimeWriter,
                                        status = runtimeStatus,
                                        exitRequested = configExitRequested,
                                        onExitRequestDismissed = {
                                            configExitRequested = false
                                        },
                                        onExitConfirmed = ::returnToLastTab,
                                        onDirtyChanged = { configDirty = it },
                                        onConfigSaved = {
                                            persist(it, syncRuntimeFile = false)
                                        },
                                        onStatusChanged = { runtimeStatus = it },
                                    )

                                    PluginDestination.SelfTest -> SelfTestScreen(
                                        repository = selfTestRepository,
                                        config = config,
                                        onResult = { result ->
                                            recordSelfTestResult(
                                                result,
                                                config.selfTestLibraryPath
                                                    ?: config.activeRendererLibPath,
                                            )
                                        },
                                    )

                                    PluginDestination.DeviceDetails -> DeviceDetailsScreen(
                                        config = config,
                                        report = report,
                                        probing = probing,
                                        externalCount = externalLibraries.size,
                                    )

                                    else -> Unit
                                }
                            }
                        }
                        ColorOsTopBar(
                            title = when (target) {
                                PluginDestination.ExternalLibraries -> "外部库"
                                PluginDestination.ConfigFile -> "启动配置"
                                PluginDestination.SelfTest -> "驱动自检"
                                PluginDestination.DeviceDetails -> "设备详情"
                                else -> ""
                            },
                            onBack = ::requestSubPageBack,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
            }

        }
    }
}
