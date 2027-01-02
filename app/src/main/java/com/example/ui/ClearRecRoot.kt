package com.example.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.RecordingSessionState
import com.example.data.ToolType
import com.example.service.RecordingService
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PermissionsGateScreen
import com.example.ui.screens.RecordScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.ExitConfirmDialog
import com.example.ui.screens.readPermissionSnapshot
import com.example.ui.theme.ClearRecTheme
import com.example.ui.theme.ThemeMode
import com.example.util.LocaleHelper
import com.example.util.UpdateState
import com.example.util.safeStartActivity
import com.example.viewmodel.ClearRecViewModel
import kotlinx.coroutines.delay

private data class NavTab(
    val index: Int,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun ClearRecRoot(
    viewModel: ClearRecViewModel,
    onRequestScreenCapture: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestCamPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val storageFree by viewModel.storageFreeBytes.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val showTrash by viewModel.showTrash.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()
    val toolJob by viewModel.toolJob.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val autoPromptUpdate by viewModel.autoPromptUpdate.collectAsStateWithLifecycle()
    val hasUpdateBadge = updateState is UpdateState.UpdateAvailable

    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, config.languageTag) {
        LocaleHelper.wrapContext(baseContext, config.languageTag)
    }
    val layoutDirection = remember(config.languageTag) {
        if (LocaleHelper.isRtl(config.languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    var visitedTabs by remember { mutableStateOf(setOf(0, currentTab)) }
    val selectTab: (Int) -> Unit = remember {
        { idx ->
            if (idx !in visitedTabs) {
                visitedTabs = visitedTabs + idx
            }
            currentTab = idx
        }
    }
    var pendingToolUri by remember { mutableStateOf<Uri?>(null) }
    var pendingToolType by remember { mutableStateOf<ToolType?>(null) }
    var showExitDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var permTick by remember { mutableIntStateOf(0) }
    var gateCompleted by rememberSaveable { mutableStateOf(readPermissionSnapshot(baseContext).allGranted) }

    // Auto-dismiss "Recording saved" banner after 4 seconds
    LaunchedEffect(sessionState) {
        if (sessionState is RecordingSessionState.Completed) {
            delay(4000L)
            viewModel.clearCompletedBanner()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permSnapshot = remember(permTick, baseContext) { readPermissionSnapshot(baseContext) }
    val showGate = !gateCompleted && !permSnapshot.allGranted

    val tabs = listOf(
        NavTab(0, R.string.nav_record, Icons.Rounded.RadioButtonChecked, Icons.Outlined.RadioButtonChecked),
        NavTab(1, R.string.nav_library, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
        NavTab(2, R.string.nav_tools, Icons.Rounded.Handyman, Icons.Outlined.Handyman),
        NavTab(3, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
    )

    val hostActivityResultOwner = LocalActivityResultRegistryOwner.current
    val hostBackPressedOwner = LocalOnBackPressedDispatcherOwner.current
    val hostViewModelStoreOwner = LocalViewModelStoreOwner.current

    val providedLocals = remember(
        localizedContext,
        layoutDirection,
        hostActivityResultOwner,
        hostBackPressedOwner,
        hostViewModelStoreOwner,
        lifecycleOwner
    ) {
        buildList {
            add(LocalContext provides localizedContext)
            add(LocalLayoutDirection provides layoutDirection)
            add(LocalLifecycleOwner provides lifecycleOwner)
            hostActivityResultOwner?.let { add(LocalActivityResultRegistryOwner provides it) }
            hostBackPressedOwner?.let { add(LocalOnBackPressedDispatcherOwner provides it) }
            hostViewModelStoreOwner?.let { add(LocalViewModelStoreOwner provides it) }
        }.toTypedArray()
    }

    CompositionLocalProvider(*providedLocals) {
        ClearRecTheme(themeMode = config.themeMode) {
            val cs = MaterialTheme.colorScheme
            if (showGate) {
                Scaffold(
                    containerColor = cs.background,
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    PermissionsGateScreen(
                        onAllGranted = { gateCompleted = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            } else {
            BackHandler(enabled = !showExitDialog) {
                if (currentTab != 0) {
                    currentTab = 0
                } else {
                    showExitDialog = true
                }
            }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val tabsToCompose = remember(visitedTabs, currentTab) {
                    if (currentTab in visitedTabs) visitedTabs else visitedTabs + currentTab
                }
                val contentBlock: @Composable (Modifier) -> Unit = { mod ->
                    Layout(
                        modifier = mod,
                        content = {
                            tabsToCompose.forEach { tabIdx ->
                                key(tabIdx) {
                                    Box(modifier = Modifier.layoutId(tabIdx)) {
                                        val isActive = tabIdx == currentTab
                                        when (tabIdx) {
                                            0 -> RecordScreen(
                                                config = config,
                                                sessionState = sessionState,
                                                storageFreeBytes = storageFree,
                                                isActive = isActive,
                                                onStartClick = onRequestScreenCapture,
                                                onCancelCountdown = viewModel::cancelCountdown,
                                                onPauseResume = { viewModel.sendServiceAction(RecordingService.ACTION_PAUSE_RESUME) },
                                                onStop = { viewModel.sendServiceAction(RecordingService.ACTION_STOP) },
                                                onSnapshot = { viewModel.sendServiceAction(RecordingService.ACTION_SNAPSHOT) },
                                                onToggleBrushLive = { viewModel.sendServiceAction(RecordingService.ACTION_TOGGLE_BRUSH) },
                                                onToggleFacecamLive = { viewModel.sendServiceAction(RecordingService.ACTION_TOGGLE_FACECAM) },
                                                onPresetSelected = viewModel::applyPreset,
                                                onCycleAudio = {
                                                    val modes = AudioSourceMode.entries
                                                    val next = modes[(modes.indexOf(config.audioSource) + 1) % modes.size]
                                                    viewModel.setAudioSource(next)
                                                },
                                                onToggleFloating = { viewModel.setFloatingEnabled(!config.floatingEnabled) },
                                                onToggleFacecam = { viewModel.setFacecamEnabled(!config.facecamEnabled) },
                                                onToggleBrush = { viewModel.setBrushEnabled(!config.brushEnabled) },
                                                onCycleCountdown = {
                                                    val opts = listOf(0, 3, 5, 10)
                                                    val next = opts[(opts.indexOf(config.countdownSec).coerceAtLeast(0) + 1) % opts.size]
                                                    viewModel.setCountdown(next)
                                                },
                                                onToggleWatermark = {},
                                                onToggleThemeQuick = {
                                                    val modes = ThemeMode.entries
                                                    val next = modes[(modes.indexOf(config.themeMode) + 1) % modes.size]
                                                    viewModel.setThemeMode(next)
                                                },
                                                onOpenLibrary = { selectTab(1) },
                                                onDismissBanner = viewModel::clearCompletedBanner,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            1 -> LibraryScreen(
                                                allMedia = allMedia,
                                                filter = libraryFilter,
                                                showTrash = showTrash,
                                                searchQuery = searchQuery,
                                                sortOrder = sortOrder,
                                                isGridView = isGridView,
                                                isActive = isActive,
                                                onFilterSelected = viewModel::setLibraryFilter,
                                                onOpenTrash = viewModel::openTrash,
                                                onSearchChanged = viewModel::setSearchQuery,
                                                onSortChanged = viewModel::setSortOrder,
                                                onToggleGrid = viewModel::toggleGridView,
                                                onToggleFavorite = viewModel::toggleFavorite,
                                                onMoveToTrash = { items ->
                                                    viewModel.moveToTrash(items)
                                                    Toast.makeText(
                                                        localizedContext,
                                                        localizedContext.getString(R.string.library_moved_trash),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onRestore = viewModel::restoreFromTrash,
                                                onDeleteForever = { items ->
                                                    viewModel.deleteForever(items)
                                                    Toast.makeText(
                                                        localizedContext,
                                                        localizedContext.getString(R.string.library_deleted),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onEmptyTrash = {
                                                    viewModel.emptyTrash()
                                                    Toast.makeText(
                                                        localizedContext,
                                                        localizedContext.getString(R.string.library_deleted),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onRename = viewModel::renameItem,
                                                onShare = { viewModel.shareItem(it, localizedContext.getString(R.string.library_share)) },
                                                onShareMultiple = { viewModel.shareMultiple(it, localizedContext.getString(R.string.library_share)) },
                                                onOpenInTool = { item, tool ->
                                                    pendingToolUri = item.uri
                                                    pendingToolType = tool
                                                    selectTab(2)
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            2 -> ToolsScreen(
                                                mediaProcessor = viewModel.mediaProcessor,
                                                toolJob = toolJob,
                                                preselectedUri = pendingToolUri,
                                                preselectedTool = pendingToolType,
                                                onConsumePreselection = {
                                                    pendingToolUri = null
                                                    pendingToolType = null
                                                },
                                                onRunTrim = viewModel::runTrim,
                                                onRunGif = viewModel::runGif,
                                                onRunCompress = viewModel::runCompress,
                                                onRunExtractAudio = viewModel::runExtractAudio,
                                                onRunExtractFrame = viewModel::runExtractFrame,
                                                onCancelJob = viewModel::cancelToolJob,
                                                onClearJob = viewModel::clearToolJob,
                                                onShareUri = { uri, mime ->
                                                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                        type = mime
                                                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    localizedContext.safeStartActivity(
                                                        android.content.Intent.createChooser(
                                                            shareIntent,
                                                            localizedContext.getString(R.string.library_share)
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            else -> SettingsScreen(
                                                config = config,
                                                isActive = isActive,
                                                onSetResolution = viewModel::setResolution,
                                                onSetFps = viewModel::setFps,
                                                onSetBitrate = viewModel::setBitrate,
                                                onSetUseHevc = viewModel::setUseHevc,
                                                onSetOrientation = viewModel::setOrientation,
                                                onSetAudioSource = viewModel::setAudioSource,
                                                onSetAudioBitrate = viewModel::setAudioBitrate,
                                                onSetFloatingEnabled = viewModel::setFloatingEnabled,
                                                onSetHideFloating = viewModel::setHideFloating,
                                                onSetFloatingOpacity = viewModel::setFloatingOpacity,
                                                onSetShakeStop = viewModel::setShakeToStop,
                                                onSetStopScreenOff = viewModel::setStopOnScreenOff,
                                                onSetCountdown = viewModel::setCountdown,
                                                onSetFacecamShape = viewModel::setFacecamShape,
                                                onSetWatermarkText = viewModel::setWatermarkText,
                                                onSetFilePrefix = viewModel::setFilePrefix,
                                                onSetThemeMode = viewModel::setThemeMode,
                                                onSetLanguageTag = viewModel::setLanguageTag,
                                                onRequestMicPermission = onRequestMicPermission,
                                                onRequestCamPermission = onRequestCamPermission,
                                                onRequestNotifPermission = onRequestNotifPermission,
                                                updateState = updateState,
                                                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                                onDownloadInstallUpdate = viewModel::downloadAndInstallUpdate,
                                                onCancelUpdateDownload = viewModel::cancelUpdateDownload,
                                                onSkipUpdateVersion = viewModel::skipUpdateVersion,
                                                onInstallDownloadedApk = viewModel::installDownloadedApk,
                                                onResetUpdateState = viewModel::resetUpdateState,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { measurables, constraints ->
                        val activeMeasurable = measurables.firstOrNull { it.layoutId == currentTab }
                        val placeable = activeMeasurable?.measure(constraints)
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable?.place(0, 0)
                        }
                    }
                }
                // Unused legacy branch placeholder removed

                if (useRail) {
                    Scaffold(
                        containerColor = cs.background,
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavigationRail(containerColor = cs.surface) {
                                tabs.forEach { tab ->
                                    val selected = currentTab == tab.index
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { selectTab(tab.index) },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (tab.index == 3 && hasUpdateBadge) {
                                                        Badge(containerColor = cs.primary)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(tab.labelRes)) }
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                contentBlock(Modifier.fillMaxSize())
                            }
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = cs.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            NavigationBar(
                                containerColor = cs.surface,
                                tonalElevation = 0.dp
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentTab == tab.index
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { selectTab(tab.index) },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (tab.index == 3 && hasUpdateBadge) {
                                                        Badge(containerColor = cs.primary)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = if (tab.index == 0) cs.primary else cs.secondary,
                                            selectedTextColor = if (tab.index == 0) cs.primary else cs.secondary,
                                            indicatorColor = if (tab.index == 0) cs.primaryContainer else cs.secondaryContainer
                                        )
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        contentBlock(
                            Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )
                    }
                }
            }
            }
            if (!showGate && autoPromptUpdate && (
                updateState is UpdateState.Checking ||
                updateState is UpdateState.UpdateAvailable ||
                updateState is UpdateState.Downloading ||
                updateState is UpdateState.ReadyToInstall ||
                updateState is UpdateState.Error
            )) {
                AppUpdateDialog(
                    state = updateState,
                    onCheck = { viewModel.checkForUpdates(silent = false) },
                    onDownloadInstall = viewModel::downloadAndInstallUpdate,
                    onCancelDownload = viewModel::cancelUpdateDownload,
                    onSkipVersion = viewModel::skipUpdateVersion,
                    onInstallNow = viewModel::installDownloadedApk,
                    onDismiss = viewModel::dismissAutoUpdatePrompt
                )
            }
            if (showExitDialog) {
                ExitConfirmDialog(
                    onCancel = { showExitDialog = false },
                    onConfirmExit = {
                        showExitDialog = false
                        (baseContext as? Activity)?.finish()
                    }
                )
            }
        }
    }
}
