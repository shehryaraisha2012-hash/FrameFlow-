package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.FrameFlowRepository
import com.example.data.LOCAL_CREATOR_ID
import com.example.ui.account.NotificationsScreen
import com.example.ui.account.ProfileScreen
import com.example.ui.account.SettingsScreen
import com.example.ui.assets.AssetLibraryScreen
import com.example.ui.explore.ExploreCommunityScreen
import com.example.ui.home.HomeDashboardScreen
import com.example.ui.projects.CreateProjectScreen
import com.example.ui.projects.ProjectsScreen
import com.example.ui.prompts.PromptLibraryScreen
import com.example.ui.studio.AnimationStudioScreen
import com.example.ui.theme.FrameFlowTheme
import com.example.viewmodel.CloudState
import com.example.viewmodel.FrameFlowViewModel

enum class AppRoute(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    STUDIO("Studio", Icons.Filled.Brush),
    CREATE_PROJECT("New", Icons.Filled.Brush),
    ASSETS("Assets", Icons.Filled.Collections),
    PROMPTS("Prompts", Icons.Filled.MenuBook),
    PROJECTS("Projects", Icons.Filled.FolderOpen),
    EXPLORE("Explore", Icons.Filled.Explore),
    NOTIFICATIONS("Alerts", Icons.Filled.Notifications),
    PROFILE("Profile", Icons.Filled.Person),
    SETTINGS("Settings", Icons.Filled.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check for Firebase AI Logic before UI / ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FrameFlowApp()
        }
    }
}

@Composable
private fun FrameFlowApp() {
    val context = LocalContext.current

    val vm: FrameFlowViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                FrameFlowViewModel(
                    repository = FrameFlowRepository(app.applicationContext),
                    currentUserId = LOCAL_CREATOR_ID,
                    userDisplayName = "Animator",
                    userPhotoUrl = null
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val projectsState by vm.projectsState.collectAsStateWithLifecycle()
    val assetsState by vm.assetsState.collectAsStateWithLifecycle()
    val notificationsState by vm.notificationsState.collectAsStateWithLifecycle()
    val showcasesState by vm.showcasesState.collectAsStateWithLifecycle()
    val studioState by vm.studio.collectAsStateWithLifecycle()
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val assetBitmaps by vm.assetBitmaps.collectAsStateWithLifecycle()
    val likedIds by vm.likedShowcaseIds.collectAsStateWithLifecycle()
    val allVersions by vm.allVersionsState.collectAsStateWithLifecycle()
    val favoritePromptIds by vm.favoritePromptIds.collectAsStateWithLifecycle()
    val pendingAiPrompt by vm.pendingAiPrompt.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? CloudState.Success)?.data
    val darkTheme = profile?.darkTheme ?: true
    val userProjects = (projectsState as? CloudState.Success)?.data.orEmpty()
    val userAssetRecords = (assetsState as? CloudState.Success)?.data.orEmpty()
    val libraryAssets = vm.mergeLibraryAssets(userAssetRecords)

    var route by remember { mutableStateOf(AppRoute.HOME) }
    var lastBrowseRoute by remember { mutableStateOf(AppRoute.HOME) }
    var openAiInStudio by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMsg) {
        val m = toastMsg
        if (!m.isNullOrBlank()) {
            snackbarHostState.showSnackbar(m)
            vm.clearToast()
        }
    }

    // Remove Studio & modal CREATE_PROJECT from bottom nav tabs and rail
    val primaryTabs = listOf(AppRoute.HOME, AppRoute.PROJECTS, AppRoute.ASSETS, AppRoute.EXPLORE)
    val railTabs = remember {
        AppRoute.entries.filter { it != AppRoute.STUDIO && it != AppRoute.CREATE_PROJECT }
    }

    if (route != AppRoute.HOME && route != AppRoute.STUDIO && route != AppRoute.CREATE_PROJECT) {
        BackHandler { route = AppRoute.HOME }
    }

    FrameFlowTheme(darkTheme = darkTheme) {
        if (route == AppRoute.CREATE_PROJECT) {
            Box(modifier = Modifier.fillMaxSize()) {
                CreateProjectScreen(
                    defaultFps = (profile?.preferredFps ?: 12L).toInt(),
                    onBack = { route = lastBrowseRoute },
                    onCreate = { title, desc, cat, preset, fps, bgArgb, openInStudio ->
                        vm.createProjectFromDashboard(
                            title = title,
                            category = cat,
                            preset = preset,
                            fps = fps,
                            description = desc,
                            backgroundColorArgb = bgArgb,
                            openInStudio = openInStudio
                        ) {
                            route = AppRoute.STUDIO
                        }
                        if (!openInStudio) {
                            route = AppRoute.PROJECTS
                        }
                    }
                )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp)
                )
            }
        } else if (route == AppRoute.STUDIO) {
            Box(modifier = Modifier.fillMaxSize()) {
                AnimationStudioScreen(
                    state = studioState,
                    aiState = aiState,
                    libraryAssets = libraryAssets,
                    bitmapCache = assetBitmaps,
                    openAiInitially = openAiInStudio,
                    onConsumedOpenAi = { openAiInStudio = false },
                    pendingAiPrompt = pendingAiPrompt,
                    onConsumedPendingAiPrompt = vm::consumePendingAiPrompt,
                    favoritePromptIds = favoritePromptIds,
                    onTogglePromptFavorite = vm::togglePromptFavorite,
                    onShowMessage = vm::showMessage,
                    onBack = { vm.stopPlayback(); route = lastBrowseRoute },
                    onUpdateTitle = vm::updateStudioTitle,
                    onSave = vm::saveCurrentProject,
                    onUndo = vm::undo,
                    onRedo = vm::redo,
                    onSelectTool = vm::selectTool,
                    onSelectColor = vm::selectColor,
                    onStrokeWidthChange = vm::setStrokeWidth,
                    onEraserWidthChange = vm::setEraserWidth,
                    onEraseAllLayersChange = vm::setEraseAllLayers,
                    onEraseAlongPath = vm::eraseAlongPath,
                    onToggleOnionSkin = vm::toggleOnionSkin,
                    onZoomChange = vm::setZoom,
                    onFpsChange = vm::setFps,
                    onResizeCanvas = vm::resizeCanvas,
                    onChangeBackground = vm::setCanvasBackground,
                    onCommitStroke = vm::commitStroke,
                    onClearActiveLayer = vm::clearActiveLayer,
                    onSelectLayer = vm::selectLayer,
                    onAddLayer = vm::addLayer,
                    onDeleteLayer = vm::deleteLayer,
                    onToggleLayerVisibility = vm::toggleLayerVisibility,
                    onToggleLayerLock = vm::toggleLayerLock,
                    onSetLayerOpacity = vm::setLayerOpacity,
                    onMoveLayer = vm::moveLayer,
                    onSelectFrame = vm::selectFrame,
                    onStepFrame = vm::stepFrame,
                    onAddBlankFrame = vm::addBlankFrame,
                    onDuplicateFrame = vm::duplicateCurrentFrame,
                    onDeleteFrame = vm::deleteCurrentFrame,
                    onTogglePlay = vm::togglePlayback,
                    onRestartPlay = vm::restartPlaybackFromStart,
                    onImportImageUri = { uri -> vm.importImageIntoStudio(context, uri) },
                    onAddAsset = vm::addAssetToCurrentFrame,
                    onImportPreset = vm::importPresetIntoProject,
                    onToggleAssetFavorite = vm::toggleAssetFavorite,
                    onSelectAssetInstance = vm::selectAssetInstance,
                    onSelectAssetAtPoint = vm::selectAssetAtPoint,
                    onTransformSelectedAsset = { dx, dy, scale, rot, flip ->
                        vm.updateSelectedAssetInstance { inst ->
                            inst.copy(
                                x = (inst.x + dx).coerceIn(0f, 1f),
                                y = (inst.y + dy).coerceIn(0f, 1f),
                                scale = scale ?: inst.scale,
                                rotationDeg = rot ?: inst.rotationDeg,
                                flipX = flip ?: inst.flipX
                            )
                        }
                    },
                    onTransformSelectedAssetExtended = { sx, sy, op ->
                        vm.updateSelectedAssetInstance { inst ->
                            inst.copy(
                                scaleX = sx ?: inst.scaleX,
                                scaleY = sy ?: inst.scaleY,
                                opacity = op ?: inst.opacity
                            )
                        }
                    },
                    onDuplicateSelectedAsset = vm::duplicateSelectedAssetInstance,
                    onReorderSelectedAsset = vm::reorderSelectedAsset,
                    onMoveSelectedAssetLayer = vm::moveSelectedAssetToLayer,
                    onRemoveSelectedAsset = vm::removeSelectedAssetInstance,
                    onReverseTimeline = vm::reverseTimeline,
                    onGenerateAi = vm::generateAiAnimation,
                    onAcceptAi = vm::acceptAiPreview,
                    onRejectAi = vm::rejectAiPreview,
                    onExportFrame = { vm.exportCurrentFrame(context) },
                    onExportStoryboard = { vm.exportStoryboard(context) },
                    versions = allVersions.filter { it.projectId == studioState.activeProjectId },
                    onSaveVersionSnapshot = vm::saveManualSnapshot,
                    onRestoreVersion = vm::restoreProjectVersion,
                    onDeleteVersion = vm::deleteProjectVersion,
                    onEnsureRig = vm::ensureDefaultRig,
                    onCreateRigPart = vm::createRigPart,
                    onRenameRigPart = vm::renameRigPart,
                    onDuplicateRigPart = vm::duplicateRigPart,
                    onDeleteRigPart = vm::deleteRigPart,
                    onReattachRigPart = vm::reattachRigPart,
                    onUpdateRigPartPivot = vm::updateRigPartPivot,
                    onToggleRigPartVisibility = vm::toggleRigPartVisibility,
                    onToggleRigPartLock = vm::toggleRigPartLock,
                    onSaveRigPose = vm::saveCurrentRigPose,
                    onApplyRigPose = vm::applyRigPoseToCurrentFrame,
                    onAddEffect = vm::addEffect,
                    onToggleEffect = vm::toggleEffect,
                    onUpdateEffect = vm::updateEffect,
                    onDeleteEffect = vm::deleteEffect
                )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp)
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                primaryTabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = route == tab,
                                        onClick = { route = tab },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                        if (useRail) {
                            NavigationRail {
                                railTabs.forEach { tab ->
                                    NavigationRailItem(
                                        selected = route == tab,
                                        onClick = { route = tab },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (route) {
                                AppRoute.HOME -> HomeDashboardScreen(
                                    profileState = profileState,
                                    projectsState = projectsState,
                                    notificationsState = notificationsState,
                                    assetCount = libraryAssets.size,
                                    onOpenNewProject = {
                                        lastBrowseRoute = AppRoute.HOME
                                        route = AppRoute.CREATE_PROJECT
                                    },
                                    onOpenStudioWithAi = {
                                        lastBrowseRoute = AppRoute.HOME
                                        vm.startNewBlankProject()
                                        openAiInStudio = true
                                        route = AppRoute.STUDIO
                                    },
                                    onOpenProject = { p ->
                                        lastBrowseRoute = AppRoute.HOME
                                        vm.openProjectInStudio(p)
                                        route = AppRoute.STUDIO
                                    },
                                    onNavigateProjects = { route = AppRoute.PROJECTS },
                                    onNavigateAssets = { route = AppRoute.ASSETS },
                                    onNavigatePrompts = { route = AppRoute.PROMPTS },
                                    onNavigateNotifications = { route = AppRoute.NOTIFICATIONS },
                                    onNavigateProfile = { route = AppRoute.PROFILE }
                                )
                                AppRoute.PROMPTS -> PromptLibraryScreen(
                                    favoriteIds = favoritePromptIds,
                                    onToggleFavorite = vm::togglePromptFavorite,
                                    onUsePrompt = { tpl ->
                                        lastBrowseRoute = AppRoute.PROMPTS
                                        vm.queuePromptForAi(tpl)
                                        openAiInStudio = true
                                        route = AppRoute.STUDIO
                                    },
                                    onBack = { route = AppRoute.HOME },
                                    onShowMessage = vm::showMessage
                                )
                                AppRoute.ASSETS -> AssetLibraryScreen(
                                    assets = libraryAssets,
                                    bitmapCache = assetBitmaps,
                                    onAddToStudio = { asset ->
                                        lastBrowseRoute = AppRoute.ASSETS
                                        if (asset.isAnimatedPreset) {
                                            vm.importPresetIntoProject(asset, replaceExisting = false)
                                        } else {
                                            vm.addAssetToCurrentFrame(asset)
                                        }
                                        route = AppRoute.STUDIO
                                    },
                                    onToggleFavorite = vm::toggleAssetFavorite,
                                    onUploadImage = { uri, name, cat, kw, cb ->
                                        vm.uploadImageAsset(context, uri, name, cat, kw, cb)
                                    },
                                    onRenameAsset = vm::renameUserAsset,
                                    onDeleteAsset = vm::deleteUserAsset
                                )
                                AppRoute.PROJECTS -> ProjectsScreen(
                                    projectsState = projectsState,
                                    onOpenProject = { p ->
                                        lastBrowseRoute = AppRoute.PROJECTS
                                        vm.openProjectInStudio(p)
                                        route = AppRoute.STUDIO
                                    },
                                    onOpenNewProject = {
                                        lastBrowseRoute = AppRoute.PROJECTS
                                        route = AppRoute.CREATE_PROJECT
                                    },
                                    onRenameProject = vm::renameProject,
                                    onDuplicateProject = vm::duplicateProject,
                                    onToggleFavorite = vm::toggleProjectFavorite,
                                    onDeleteProject = vm::deleteProject,
                                    onPublishProject = { proj ->
                                        vm.publishProjectToCommunity(proj, profile?.displayName ?: "Animator")
                                    }
                                )
                                AppRoute.EXPLORE -> ExploreCommunityScreen(
                                    showcasesState = showcasesState,
                                    userProjects = userProjects,
                                    likedIds = likedIds,
                                    onToggleLike = vm::toggleLikeShowcase,
                                    onRemix = { sc ->
                                        lastBrowseRoute = AppRoute.EXPLORE
                                        vm.remixShowcase(sc) { route = AppRoute.STUDIO }
                                    },
                                    onPublishProject = { proj ->
                                        vm.publishProjectToCommunity(proj, profile?.displayName ?: "Animator")
                                    },
                                    onStartStarter = {
                                        lastBrowseRoute = AppRoute.EXPLORE
                                        vm.startNewBlankProject()
                                        route = AppRoute.STUDIO
                                    },
                                    onOpenExploreScene = { title, scene ->
                                        lastBrowseRoute = AppRoute.EXPLORE
                                        vm.openSceneInStudio(title, scene)
                                        route = AppRoute.STUDIO
                                    }
                                )
                                AppRoute.NOTIFICATIONS -> NotificationsScreen(
                                    notificationsState = notificationsState,
                                    onMarkRead = vm::markNotificationRead,
                                    onDelete = vm::deleteNotification,
                                    onMarkAllRead = vm::markAllNotificationsRead
                                )
                                AppRoute.PROFILE -> ProfileScreen(
                                    profileState = profileState,
                                    projectCount = userProjects.size,
                                    assetCount = libraryAssets.size,
                                    onSaveProfile = vm::updateProfile,
                                    onNavigateSettings = { route = AppRoute.SETTINGS }
                                )
                                AppRoute.SETTINGS -> SettingsScreen(
                                    profileState = profileState,
                                    darkTheme = darkTheme,
                                    onSavePreferences = vm::updatePreferences
                                )
                                AppRoute.STUDIO, AppRoute.CREATE_PROJECT -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}
